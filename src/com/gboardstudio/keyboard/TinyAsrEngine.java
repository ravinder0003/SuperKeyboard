package com.gboardstudio.keyboard;

import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.zip.GZIPInputStream;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Offline on-device speech recognition engine powered by Telegram's TinyASR (INT4 Zipformer).
 * Downloads language packs on-demand from Hugging Face into filesDir/tinyasr/ so the APK stays tiny.
 */
public class TinyAsrEngine {
    public static final String URL_VAD = "https://huggingface.co/TelegramMessenger/TinyASR/resolve/main/models/silero_vad.onnx.gz";
    public static final String URL_HI = "https://huggingface.co/TelegramMessenger/TinyASR/resolve/main/models/hi-mr-ur.tzf.gz";
    public static final String URL_EN = "https://huggingface.co/TelegramMessenger/TinyASR/resolve/main/models/en-ru-uk.tzf.gz";

    public static final String FILE_VAD = "silero_vad.onnx";
    public static final String FILE_HI = "hi-mr-ur.tzf";
    public static final String FILE_EN = "en-ru-uk.tzf";

    public interface DownloadCallback {
        void onProgress(int pct, String label);
        void onDone(boolean ok, String error);
    }

    public interface ListenCallback {
        void onStatus(boolean active, String text);
        void onFinalResult(String text);
        void onError(String error);
    }

    private final Context ctx;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile boolean recording = false;
    private Thread recordThread = null;

    private long loadedModelHandle = 0;
    private String loadedModelFile = null;

    public TinyAsrEngine(Context ctx) {
        this.ctx = ctx.getApplicationContext();
    }

    public static File getModelDir(Context ctx) {
        File d = new File(ctx.getFilesDir(), "tinyasr");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public static boolean isFileReady(Context ctx, String name) {
        File f = new File(getModelDir(ctx), name);
        return f.exists() && f.length() > 100_000L;
    }

    public static boolean isVadReady(Context ctx) {
        return isFileReady(ctx, FILE_VAD);
    }

    public static boolean isBundledPack(String fileName) {
        return FILE_VAD.equals(fileName) || FILE_EN.equals(fileName);
    }

    public static void ensureBundledAssets(Context ctx) {
        extractAssetIfNeeded(ctx, "tinyasr/" + FILE_VAD, FILE_VAD);
        extractAssetIfNeeded(ctx, "tinyasr/" + FILE_EN, FILE_EN);
    }

    private static void extractAssetIfNeeded(Context ctx, String assetPath, String targetName) {
        File dest = new File(getModelDir(ctx), targetName);
        if (dest.exists() && dest.length() > 100_000L) return;
        File tmp = new File(getModelDir(ctx), targetName + ".tmp");
        try {
            InputStream is = ctx.getAssets().open(assetPath);
            FileOutputStream fos = new FileOutputStream(tmp);
            byte[] buf = new byte[32768];
            int n;
            while ((n = is.read(buf)) != -1) fos.write(buf, 0, n);
            fos.flush();
            fos.close();
            is.close();
            if (dest.exists()) dest.delete();
            tmp.renameTo(dest);
        } catch (Exception ignored) {
            if (tmp.exists()) tmp.delete();
        }
    }

    public static boolean isPackReadyForLang(Context ctx, String langCode) {
        TinyAsrCatalog.LangItem item = TinyAsrCatalog.findByCode(ctx, langCode);
        if (item == null) return isFileReady(ctx, FILE_EN);
        return item.pack.bundled || isFileReady(ctx, item.pack.fileName);
    }

    public static String modelFileForLang(Context ctx, String langCode) {
        TinyAsrCatalog.LangItem item = TinyAsrCatalog.findByCode(ctx, langCode);
        if (item != null) return item.pack.fileName;
        if ("hi".equals(langCode) || "hi-Deva".equals(langCode)) return FILE_HI;
        return FILE_EN;
    }

    public static String sizeMb(Context ctx, String name) {
        File f = new File(getModelDir(ctx), name);
        if (!f.exists()) return "";
        return String.format("%.1f MB", f.length() / (1024f * 1024f));
    }

    public static boolean deletePack(Context ctx, String fileName) {
        if (isBundledPack(fileName)) return false;
        File f = new File(getModelDir(ctx), fileName);
        return f.exists() && f.delete();
    }

    public static void deleteAll(Context ctx) {
        File d = getModelDir(ctx);
        File[] files = d.listFiles();
        if (files != null) {
            for (File f : files) {
                if (!isBundledPack(f.getName())) f.delete();
            }
        }
    }

    public static void downloadGzipAsync(final Context ctx, final String urlStr, final String targetName,
                                         final String label, final DownloadCallback cb) {
        final Handler ui = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            HttpURLConnection conn = null;
            File tmp = new File(getModelDir(ctx), targetName + ".tmp");
            File dest = new File(getModelDir(ctx), targetName);
            try {
                String current = urlStr;
                int redirects = 0;
                while (redirects < 6) {
                    conn = (HttpURLConnection) new URL(current).openConnection();
                    conn.setInstanceFollowRedirects(true);
                    conn.setConnectTimeout(12000);
                    conn.setReadTimeout(30000);
                    conn.setRequestProperty("User-Agent", "SuperKeyboard-TinyASR-Test/1.0");
                    int code = conn.getResponseCode();
                    if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                        String loc = conn.getHeaderField("Location");
                        conn.disconnect();
                        if (loc == null || loc.isEmpty()) throw new Exception("Empty redirect");
                        current = loc;
                        redirects++;
                        continue;
                    }
                    if (code != 200) throw new Exception("HTTP " + code);
                    break;
                }
                long total = conn.getContentLengthLong();
                InputStream raw = conn.getInputStream();
                CountingInputStream cis = new CountingInputStream(raw);
                GZIPInputStream gis = new GZIPInputStream(cis, 32768);
                FileOutputStream fos = new FileOutputStream(tmp);
                byte[] buf = new byte[16384];
                int n;
                int lastPct = -1;
                while ((n = gis.read(buf)) != -1) {
                    fos.write(buf, 0, n);
                    if (total > 0) {
                        int pct = (int) Math.min(99, (cis.count * 100L) / total);
                        if (pct != lastPct) {
                            lastPct = pct;
                            final int p = pct;
                            ui.post(() -> cb.onProgress(p, label));
                        }
                    }
                }
                fos.flush();
                fos.close();
                gis.close();
                if (dest.exists()) dest.delete();
                if (!tmp.renameTo(dest)) throw new Exception("Failed to save unpacked file");
                ui.post(() -> {
                    cb.onProgress(100, label);
                    cb.onDone(true, null);
                });
            } catch (Exception e) {
                if (tmp.exists()) tmp.delete();
                final String msg = e.getClass().getSimpleName() + ": " + e.getMessage();
                ui.post(() -> cb.onDone(false, msg));
            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

    private static class CountingInputStream extends InputStream {
        private final InputStream in;
        long count = 0;
        CountingInputStream(InputStream in) { this.in = in; }
        @Override public int read() throws java.io.IOException {
            int b = in.read();
            if (b >= 0) count++;
            return b;
        }
        @Override public int read(byte[] b, int off, int len) throws java.io.IOException {
            int n = in.read(b, off, len);
            if (n > 0) count += n;
            return n;
        }
        @Override public void close() throws java.io.IOException { in.close(); }
    }

    public boolean isRecording() {
        return recording;
    }

    public void stop() {
        recording = false;
    }

    public synchronized void unloadModel() {
        if (loadedModelHandle != 0) {
            TinyAsrBridge.nativeFreeModel(loadedModelHandle);
            loadedModelHandle = 0;
            loadedModelFile = null;
        }
    }

    public void destroy() {
        recording = false;
        unloadModel();
    }

    public void start(final String langCode, final ListenCallback cb) {
        if (recording) {
            stop();
            return;
        }
        if (!TinyAsrBridge.isNativeAvailable()) {
            cb.onError("TinyASR native library unavailable: " + TinyAsrBridge.getLoadError());
            return;
        }
        final String modelFile = modelFileForLang(ctx, langCode);
        final boolean bundled = isBundledPack(modelFile);
        if (!bundled && !isFileReady(ctx, modelFile)) {
            cb.onError("Download " + langCode + " pack in Settings → Voice Typing first.");
            return;
        }

        recording = true;
        main.post(() -> cb.onStatus(true, "Loading TinyASR (" + langCode + ")…"));

        recordThread = new Thread(() -> {
            AudioRecord ar = null;
            long session = 0;
            StringBuilder committed = new StringBuilder();
            String lastPartial = "";
            try {
                // Ensure bundled Silero VAD & English pack are extracted once
                ensureBundledAssets(ctx);
                if (!isVadReady(ctx)) {
                    throw new Exception("Bundled Silero VAD missing");
                }
                if (!isFileReady(ctx, modelFile)) {
                    throw new Exception("Model pack missing: " + modelFile);
                }

                // Load/reuse model on worker thread
                synchronized (TinyAsrEngine.this) {
                    if (loadedModelHandle == 0 || !modelFile.equals(loadedModelFile)) {
                        if (loadedModelHandle != 0) {
                            TinyAsrBridge.nativeFreeModel(loadedModelHandle);
                            loadedModelHandle = 0;
                        }
                        File mPath = new File(getModelDir(ctx), modelFile);
                        File vPath = new File(getModelDir(ctx), FILE_VAD);
                        long h = TinyAsrBridge.nativeLoad(mPath.getAbsolutePath(), vPath.getAbsolutePath());
                        if (h == 0) {
                            throw new Exception("Model load failed: " + TinyAsrBridge.nativeLastError());
                        }
                        loadedModelHandle = h;
                        loadedModelFile = modelFile;
                    }
                }

                final String apiLang = (langCode == null || langCode.isEmpty()) ? "en" : langCode;
                session = TinyAsrBridge.nativeSessionNew(loadedModelHandle, apiLang);
                if (session == 0) {
                    throw new Exception("Session failed: " + TinyAsrBridge.nativeLastError());
                }

                int sampleRate = 16000;
                int minBuf = AudioRecord.getMinBufferSize(sampleRate,
                        AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
                int bufBytes = Math.max(minBuf, sampleRate * 2 / 4); // ~250ms buffer
                ar = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,
                        sampleRate, AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT, bufBytes);
                if (ar.getState() != AudioRecord.STATE_INITIALIZED) {
                    throw new Exception("AudioRecord failed to initialize");
                }
                ar.startRecording();
                main.post(() -> cb.onStatus(true, "Offline Listening (" + apiLang + ")…"));

                short[] pcm16 = new short[1600]; // 100ms chunks
                float[] pcmF = new float[1600];
                long startMs = System.currentTimeMillis();
                long lastSpeechMs = startMs;
                boolean sawSpeech = false;

                while (recording) {
                    int n = ar.read(pcm16, 0, pcm16.length);
                    if (n <= 0) continue;

                    float maxAmp = 0f;
                    for (int i = 0; i < n; i++) {
                        float v = pcm16[i] / 32768f;
                        pcmF[i] = v;
                        float a = Math.abs(v);
                        if (a > maxAmp) maxAmp = a;
                    }
                    long now = System.currentTimeMillis();
                    if (maxAmp > 0.025f) lastSpeechMs = now;

                    String json = TinyAsrBridge.nativeSessionPush(session, pcmF, n);
                    EventResult er = parseEvents(json, committed);
                    if (er.hasText) {
                        sawSpeech = true;
                        lastSpeechMs = now;
                        lastPartial = er.partial;
                        final String disp = buildDisplay(committed.toString(), lastPartial);
                        main.post(() -> cb.onStatus(true, disp.length() > 30 ? "…" + disp.substring(disp.length() - 30) : disp));
                    }
                    if (sawSpeech && er.eouHigh) {
                        break;
                    }
                    if (sawSpeech && (now - lastSpeechMs > 3000L)) {
                        break;
                    }
                    if (!sawSpeech && (now - startMs > 8000L)) {
                        break;
                    }
                }

                // Flush remaining audio
                String finJson = TinyAsrBridge.nativeSessionFinish(session);
                parseEvents(finJson, committed);
                final String finalOut = committed.toString().trim();
                recording = false;
                if (!finalOut.isEmpty()) {
                    main.post(() -> cb.onFinalResult(finalOut));
                } else {
                    main.post(() -> cb.onStatus(false, null));
                }
            } catch (Exception e) {
                recording = false;
                final String msg = e.getMessage() != null ? e.getMessage() : "TinyASR error";
                main.post(() -> cb.onError(msg));
            } finally {
                if (ar != null) {
                    try { ar.stop(); } catch (Exception ignored) {}
                    try { ar.release(); } catch (Exception ignored) {}
                }
                if (session != 0) {
                    TinyAsrBridge.nativeSessionFree(session);
                }
            }
        }, "TinyAsrWorker");
        recordThread.start();
    }

    private static class EventResult {
        boolean hasText = false;
        boolean eouHigh = false;
        String partial = "";
    }

    private static EventResult parseEvents(String json, StringBuilder committed) {
        EventResult er = new EventResult();
        if (json == null || json.isEmpty()) return er;
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject ev = arr.getJSONObject(i);
                String type = ev.optString("type", "");
                if ("commit".equals(type)) {
                    appendWords(committed, ev.optJSONArray("words"));
                    er.hasText = committed.length() > 0;
                    er.partial = "";
                } else if ("replace".equals(type)) {
                    committed.setLength(0);
                    appendWords(committed, ev.optJSONArray("words"));
                    er.hasText = committed.length() > 0;
                    er.partial = "";
                } else if ("partial".equals(type)) {
                    StringBuilder p = new StringBuilder();
                    appendWords(p, ev.optJSONArray("open"));
                    appendWords(p, ev.optJSONArray("tail"));
                    er.partial = p.toString().trim();
                    if (!er.partial.isEmpty() || committed.length() > 0) er.hasText = true;
                } else if ("eou".equals(type)) {
                    double prob = ev.optDouble("p", 0.0);
                    if (prob > 0.65) er.eouHigh = true;
                }
            }
        } catch (Exception ignored) {}
        return er;
    }

    private static void appendWords(StringBuilder sb, JSONArray words) {
        if (words == null) return;
        for (int i = 0; i < words.length(); i++) {
            JSONObject w = words.optJSONObject(i);
            if (w == null) continue;
            String text = w.optString("text", "");
            boolean join = w.optBoolean("join", false);
            if (text.isEmpty()) continue;
            if (sb.length() > 0 && !join && sb.charAt(sb.length() - 1) != ' ') {
                sb.append(' ');
            }
            sb.append(text);
        }
    }

    private static String buildDisplay(String c, String p) {
        if (c.isEmpty()) return p;
        if (p.isEmpty()) return c;
        return c + " " + p;
    }
}
