package com.gboardstudio.keyboard;

import android.content.Context;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Loads TinyASR's official models.json catalog (fetched from GitHub raw URL with
 * bundled assets/tinyasr_models.json offline fallback) and applies the version rule:
 * per language code, use the highest entry with version <= tinyasr_version().
 */
public class TinyAsrCatalog {
    public static final String CATALOG_URL =
            "https://raw.githubusercontent.com/dkaraush/tinyasr/main/models.json";
    private static final String CACHED_FILE = "models.json";
    private static final String ASSET_FILE = "tinyasr_models.json";

    private static final Set<String> HELPERS = new HashSet<>(Arrays.asList(
            "tinylid", "tinypar", "silero-vad"));

    public static class PackEntry {
        public final String fileName;
        public final String url;
        public final int version;
        public final List<String> codes;
        public final boolean bundled;

        PackEntry(String fileName, String url, int version, List<String> codes, boolean bundled) {
            this.fileName = fileName;
            this.url = url;
            this.version = version;
            this.codes = codes;
            this.bundled = bundled;
        }
    }

    public static class LangItem {
        public final String code;
        public final String displayName;
        public final String subtitle;
        public final PackEntry pack;

        LangItem(String code, String displayName, String subtitle, PackEntry pack) {
            this.code = code;
            this.displayName = displayName;
            this.subtitle = subtitle;
            this.pack = pack;
        }
    }

    public interface RefreshCallback {
        void onDone(boolean updated, String error);
    }

    public static int getLibVersion() {
        try {
            return TinyAsrBridge.isNativeAvailable() ? TinyAsrBridge.nativeVersion() : 10;
        } catch (Throwable t) {
            return 10;
        }
    }

    public static String loadRawJson(Context ctx) {
        // Prefer cached GitHub catalog if present
        File cached = new File(TinyAsrEngine.getModelDir(ctx), CACHED_FILE);
        if (cached.exists() && cached.length() > 100) {
            try {
                return readStream(new FileInputStream(cached));
            } catch (Exception ignored) {}
        }
        // Offline fallback: bundled copy in assets
        try {
            return readStream(ctx.getAssets().open(ASSET_FILE));
        } catch (Exception ignored) {}
        return "[]";
    }

    public static void refreshFromGitHubAsync(final Context ctx, final RefreshCallback cb) {
        final Context appCtx = ctx.getApplicationContext();
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(CATALOG_URL).openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(6000);
                conn.setReadTimeout(8000);
                conn.setRequestProperty("User-Agent", "SuperKeyboard-Android");
                int code = conn.getResponseCode();
                if (code != 200) {
                    cb.onDone(false, "HTTP " + code);
                    return;
                }
                String body = readStream(conn.getInputStream());
                // Validate JSON array before caching
                new JSONArray(body);
                File dest = new File(TinyAsrEngine.getModelDir(appCtx), CACHED_FILE);
                FileOutputStream fos = new FileOutputStream(dest);
                fos.write(body.getBytes("UTF-8"));
                fos.flush();
                fos.close();
                cb.onDone(true, null);
            } catch (Exception e) {
                cb.onDone(false, e.getMessage());
            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

    public static List<LangItem> getLanguages(Context ctx) {
        int libVer = getLibVersion();
        String raw = loadRawJson(ctx);
        Map<String, PackEntry> bestByCode = new LinkedHashMap<>();
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                int ver = o.optInt("version", 0);
                if (ver > libVer) continue;
                String url = o.optString("model", "");
                if (url.isEmpty()) continue;
                String fileName = fileNameFromUrl(url);
                JSONArray langs = o.optJSONArray("languages");
                if (langs == null) continue;
                List<String> codes = new ArrayList<>();
                for (int j = 0; j < langs.length(); j++) {
                    String c = langs.optString(j, "").trim();
                    if (!c.isEmpty() && !HELPERS.contains(c.toLowerCase(Locale.ROOT))) {
                        codes.add(c);
                    }
                }
                if (codes.isEmpty()) continue;
                boolean bundled = TinyAsrEngine.FILE_EN.equals(fileName);
                PackEntry entry = new PackEntry(fileName, url, ver, codes, bundled);
                for (String c : codes) {
                    String key = c.toLowerCase(Locale.ROOT).replace('_', '-');
                    PackEntry prev = bestByCode.get(key);
                    if (prev == null || ver > prev.version) {
                        bestByCode.put(key, entry);
                    }
                }
            }
        } catch (Exception ignored) {}

        // Build display items
        List<LangItem> items = new ArrayList<>();
        Map<String, String> nameCache = new HashMap<>();
        for (PackEntry p : new HashSet<>(bestByCode.values())) {
            // Skip duplicate entries via per-code lookup below
        }
        Set<String> addedCodes = new HashSet<>();
        for (Map.Entry<String, PackEntry> e : bestByCode.entrySet()) {
            PackEntry p = e.getValue();
            // Find original-cased code
            String origCode = e.getKey();
            for (String c : p.codes) {
                if (c.toLowerCase(Locale.ROOT).replace('_', '-').equals(e.getKey())) {
                    origCode = c;
                    break;
                }
            }
            if (!addedCodes.add(origCode)) continue;

            String label = prettyName(origCode);
            StringBuilder shared = new StringBuilder();
            for (String other : p.codes) {
                if (other.equals(origCode)) continue;
                String oname = nameCache.get(other);
                if (oname == null) {
                    oname = baseLanguageName(other);
                    nameCache.put(other, oname);
                }
                String curBase = baseLanguageName(origCode);
                if (oname.equals(curBase)) continue;
                if (shared.indexOf(oname) >= 0) continue;
                if (shared.length() > 0) shared.append(", ");
                shared.append(oname);
            }
            String sub;
            if (p.bundled) {
                sub = "Bundled · Works offline immediately"
                        + (shared.length() > 0 ? " (includes " + shared + ")" : "");
            } else if (shared.length() > 0) {
                sub = "Shares pack with " + shared;
            } else {
                sub = "Standalone pack · " + p.fileName;
            }
            items.add(new LangItem(origCode, label, sub, p));
        }

        // Priority sort: English, Hindi (hi), Hindi Devanagari (hi-Deva), Indian langs, then alphabetical
        items.sort((a, b) -> {
            int pa = priorityRank(a.code);
            int pb = priorityRank(b.code);
            if (pa != pb) return Integer.compare(pa, pb);
            return a.displayName.compareToIgnoreCase(b.displayName);
        });
        return items;
    }

    public static LangItem findByCode(Context ctx, String code) {
        if (code == null || code.isEmpty()) return null;
        String target = code.toLowerCase(Locale.ROOT).replace('_', '-');
        for (LangItem item : getLanguages(ctx)) {
            if (item.code.toLowerCase(Locale.ROOT).replace('_', '-').equals(target)) return item;
        }
        return null;
    }

    private static int priorityRank(String code) {
        switch (code) {
            case "en": return 0;
            case "hi": return 1;
            case "hi-Deva": return 2;
            case "mr": return 3;
            case "ur": return 4;
            case "bn": return 5;
            case "gu": return 6;
            case "pa": return 7;
            case "ta": return 8;
            case "te": return 9;
            case "kn": return 10;
            case "ml": return 11;
            default: return 50;
        }
    }

    private static String prettyName(String code) {
        if ("hi".equals(code)) return "Hindi / Hinglish (hi)";
        if ("hi-Deva".equals(code)) return "Hindi — Devanagari (hi-Deva)";
        if ("mr".equals(code)) return "Marathi (mr)";
        if ("mr-Deva".equals(code)) return "Marathi — Devanagari (mr-Deva)";
        if ("en".equals(code)) return "English (en)";
        if ("zh-Hans".equals(code)) return "Chinese — Simplified";
        if ("zh-Hant".equals(code)) return "Chinese — Traditional";
        if ("ja-Hira".equals(code)) return "Japanese — Hiragana";
        if ("ja-Kana".equals(code)) return "Japanese — Katakana";
        if ("sr-Latn".equals(code)) return "Serbian — Latin";
        if ("uz-Latn".equals(code)) return "Uzbek — Latin";
        if ("uz-Cyrl".equals(code)) return "Uzbek — Cyrillic";
        if ("uz-Latin-Russian".equals(code)) return "Uzbek — Latin (Russian)";
        String base = baseLanguageName(code);
        int dash = code.indexOf('-');
        if (dash > 0) {
            return base + " (" + code.substring(dash + 1) + ")";
        }
        return base + " (" + code + ")";
    }

    private static String baseLanguageName(String code) {
        int dash = code.indexOf('-');
        String b = dash > 0 ? code.substring(0, dash) : code;
        Locale loc = new Locale(b);
        String name = loc.getDisplayLanguage(Locale.ENGLISH);
        return (name == null || name.isEmpty() || name.equals(b)) ? b.toUpperCase(Locale.ROOT) : name;
    }

    private static String fileNameFromUrl(String url) {
        int slash = url.lastIndexOf('/');
        String name = slash >= 0 ? url.substring(slash + 1) : url;
        if (name.endsWith(".gz")) name = name.substring(0, name.length() - 3);
        return name;
    }

    private static String readStream(InputStream is) throws Exception {
        BufferedReader br = new BufferedReader(new InputStreamReader(is, "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line).append('\n');
        br.close();
        return sb.toString();
    }
}
