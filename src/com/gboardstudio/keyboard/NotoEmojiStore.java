package com.gboardstudio.keyboard;

import android.content.Context;
import android.graphics.ImageDecoder;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Fetches, caches, and decodes real Google Noto Animated Emojis from:
 * https://googlefonts.github.io/noto-emoji-animation/
 * CDN: https://fonts.gstatic.com/s/e/notoemoji/latest/<codepoint>/512.{webp,gif}
 *
 * - Animated WebP is decoded via ImageDecoder / AnimatedImageDrawable (API 28+) for smooth live preview.
 * - Animated GIF is served via UpdateFileProvider and sent via InputConnection.commitContent()
 *   so the emoji stays truly animated inside WhatsApp, Telegram, Messages, Gmail, etc.
 */
public class NotoEmojiStore {
    public static class Item {
        public final String codepoint;
        public final String emoji;

        public Item(String codepoint, String emoji) {
            this.codepoint = codepoint;
            this.emoji = emoji;
        }
    }

    public static final Item[] ITEMS = new Item[] {
        new Item("1f600", "😀"), new Item("1f603", "😃"), new Item("1f604", "😄"), new Item("1f601", "😁"),
        new Item("1f606", "😆"), new Item("1f605", "😅"), new Item("1f602", "😂"), new Item("1f923", "🤣"),
        new Item("1f60d", "😍"), new Item("1f970", "🥰"), new Item("1f618", "😘"), new Item("1f60e", "😎"),
        new Item("1f973", "🥳"), new Item("1f92f", "🤯"), new Item("1f62d", "😭"), new Item("1f631", "😱"),
        new Item("1f929", "🤩"), new Item("1f97a", "🥺"), new Item("1f917", "🤗"), new Item("1f61c", "😜"),
        new Item("1f92a", "🤪"), new Item("1f607", "😇"), new Item("1f621", "😡"), new Item("1f92c", "🤬"),
        new Item("1f608", "😈"), new Item("1f480", "💀"), new Item("1f47b", "👻"), new Item("1f921", "🤡"),
        new Item("1f525", "🔥"), new Item("1f4af", "💯"), new Item("2764_fe0f", "❤️"), new Item("1f496", "💖"),
        new Item("1f494", "💔"), new Item("1f44d", "👍"), new Item("1f44e", "👎"), new Item("1f64f", "🙏"),
        new Item("1f44f", "👏"), new Item("1f91d", "🤝"), new Item("1f4aa", "💪"), new Item("1f389", "🎉"),
        new Item("1f680", "🚀"), new Item("2b50", "⭐"), new Item("2728", "✨"), new Item("1f451", "👑")
    };

    private static final String CDN_BASE = "https://fonts.gstatic.com/s/e/notoemoji/latest/";
    private static final ExecutorService POOL = Executors.newFixedThreadPool(4);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<String, Drawable> DRAWABLE_CACHE = new HashMap<>();
    private static final Set<String> IN_FLIGHT_PREVIEW = new HashSet<>();
    private static final Set<String> FAILED_PREVIEW = new HashSet<>();

    public interface ReadyCallback {
        void onReady();
    }

    public interface FileCallback {
        void onFile(File file);
    }

    public static File getCacheDir(Context ctx) {
        File dir = new File(ctx.getCacheDir(), "noto_emoji");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    public static File getGifFile(Context ctx, String codepoint) {
        return new File(getCacheDir(ctx), codepoint + ".gif");
    }

    public static File getWebpFile(Context ctx, String codepoint) {
        return new File(getCacheDir(ctx), codepoint + ".webp");
    }

    public static String getUrl(String codepoint, String ext) {
        return CDN_BASE + codepoint + "/512." + ext;
    }

    /**
     * Returns a live AnimatedImageDrawable if already decoded in memory, otherwise kicks off
     * async disk/network fetch + decode and returns null (placeholder Unicode emoji draws meanwhile).
     */
    public static Drawable getOrLoadPreview(Context ctx, final String codepoint, final ReadyCallback cb) {
        synchronized (DRAWABLE_CACHE) {
            Drawable d = DRAWABLE_CACHE.get(codepoint);
            if (d != null) return d;
            if (FAILED_PREVIEW.contains(codepoint) || IN_FLIGHT_PREVIEW.contains(codepoint)) {
                return null;
            }
            IN_FLIGHT_PREVIEW.add(codepoint);
        }

        final Context appCtx = ctx.getApplicationContext();
        POOL.execute(() -> {
            Drawable decoded = null;
            try {
                File f = getWebpFile(appCtx, codepoint);
                if (!f.exists() || f.length() < 512L) {
                    downloadToFile(getUrl(codepoint, "webp"), f);
                }
                if (f.exists() && f.length() > 512L && Build.VERSION.SDK_INT >= 28) {
                    ImageDecoder.Source src = ImageDecoder.createSource(f);
                    decoded = ImageDecoder.decodeDrawable(src);
                    if (decoded instanceof AnimatedImageDrawable) {
                        ((AnimatedImageDrawable) decoded).setRepeatCount(AnimatedImageDrawable.REPEAT_INFINITE);
                    }
                }
            } catch (Exception ignored) {
            }

            final Drawable finalDrawable = decoded;
            MAIN.post(() -> {
                synchronized (DRAWABLE_CACHE) {
                    IN_FLIGHT_PREVIEW.remove(codepoint);
                    if (finalDrawable != null) {
                        DRAWABLE_CACHE.put(codepoint, finalDrawable);
                    } else {
                        FAILED_PREVIEW.add(codepoint);
                    }
                }
                if (finalDrawable instanceof AnimatedImageDrawable) {
                    ((AnimatedImageDrawable) finalDrawable).start();
                }
                if (cb != null && finalDrawable != null) cb.onReady();
            });
        });
        return null;
    }

    /**
     * Ensures the animated GIF is cached locally (for sending via commitContent to WhatsApp/Telegram/etc.).
     */
    public static void ensureGifAsync(Context ctx, final String codepoint, final FileCallback cb) {
        final File f = getGifFile(ctx, codepoint);
        if (f.exists() && f.length() > 1024L) {
            cb.onFile(f);
            return;
        }
        final Context appCtx = ctx.getApplicationContext();
        POOL.execute(() -> {
            try {
                File dest = getGifFile(appCtx, codepoint);
                downloadToFile(getUrl(codepoint, "gif"), dest);
                final File out = (dest.exists() && dest.length() > 1024L) ? dest : null;
                MAIN.post(() -> cb.onFile(out));
            } catch (Exception e) {
                MAIN.post(() -> cb.onFile(null));
            }
        });
    }

    public static void clearFailed() {
        synchronized (DRAWABLE_CACHE) {
            FAILED_PREVIEW.clear();
        }
    }

    private static void downloadToFile(String urlStr, File dest) throws Exception {
        File tmp = new File(dest.getParentFile(), dest.getName() + ".tmp");
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setInstanceFollowRedirects(true);
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(20000);
            conn.setRequestProperty("User-Agent", "SuperKeyboard-Android");
            int code = conn.getResponseCode();
            if (code != 200) throw new Exception("HTTP " + code);
            InputStream is = conn.getInputStream();
            FileOutputStream fos = new FileOutputStream(tmp);
            byte[] buf = new byte[16384];
            int n;
            while ((n = is.read(buf)) != -1) fos.write(buf, 0, n);
            fos.flush();
            fos.close();
            is.close();
            if (dest.exists()) dest.delete();
            if (!tmp.renameTo(dest)) throw new Exception("Rename failed");
        } catch (Exception e) {
            if (tmp.exists()) tmp.delete();
            throw e;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
