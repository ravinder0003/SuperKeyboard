package com.gboardstudio.keyboard;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Checks GitHub Releases (ravinder0003/SuperKeyboard) for newer APKs,
 * downloads the release APK with progress, and opens Android's native installer.
 */
public class UpdateChecker {
    public static final String REPO = "ravinder0003/SuperKeyboard";
    public static final String LATEST_API = "https://api.github.com/repos/" + REPO + "/releases/latest";
    public static final String RELEASES_PAGE = "https://github.com/" + REPO + "/releases";

    public static class ReleaseInfo {
        public final String tag;
        public final String version;
        public final String title;
        public final String notes;
        public final String apkUrl;
        public final String pageUrl;
        public final long apkSize;
        public final boolean updateAvailable;

        public ReleaseInfo(String tag, String version, String title, String notes,
                           String apkUrl, String pageUrl, long apkSize, boolean updateAvailable) {
            this.tag = tag;
            this.version = version;
            this.title = title;
            this.notes = notes;
            this.apkUrl = apkUrl;
            this.pageUrl = pageUrl;
            this.apkSize = apkSize;
            this.updateAvailable = updateAvailable;
        }
    }

    public interface CheckCallback {
        void onResult(ReleaseInfo info, String error);
    }

    public interface DownloadCallback {
        void onProgress(int pct);
        void onDone(File apkFile, String error);
    }

    public static String getCurrentVersion(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            return pi.versionName != null ? pi.versionName : "0.0.0";
        } catch (Exception e) {
            return "0.0.0";
        }
    }

    public static boolean isNewerVersion(String remote, String local) {
        String r = cleanVer(remote);
        String l = cleanVer(local);
        String[] rp = r.split("\\.");
        String[] lp = l.split("\\.");
        int len = Math.max(rp.length, lp.length);
        for (int i = 0; i < len; i++) {
            int rv = i < rp.length ? parseIntSafe(rp[i]) : 0;
            int lv = i < lp.length ? parseIntSafe(lp[i]) : 0;
            if (rv > lv) return true;
            if (rv < lv) return false;
        }
        return false;
    }

    private static String cleanVer(String v) {
        if (v == null) return "0";
        v = v.trim();
        if (v.startsWith("v") || v.startsWith("V")) v = v.substring(1);
        int dash = v.indexOf('-');
        if (dash > 0) v = v.substring(0, dash);
        return v;
    }

    private static int parseIntSafe(String s) {
        try { return Integer.parseInt(s.replaceAll("[^0-9]", "")); }
        catch (Exception e) { return 0; }
    }

    public static void checkAsync(final Context ctx, final CheckCallback cb) {
        final String current = getCurrentVersion(ctx);
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(LATEST_API).openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(6000);
                conn.setReadTimeout(7000);
                conn.setRequestProperty("Accept", "application/vnd.github+json");
                conn.setRequestProperty("User-Agent", "SuperKeyboard-Android/" + current);

                int code = conn.getResponseCode();
                if (code == 404) {
                    cb.onResult(null, "No published releases found yet on GitHub.");
                    return;
                }
                if (code != 200) {
                    cb.onResult(null, "GitHub API returned HTTP " + code);
                    return;
                }
                BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
                br.close();

                JSONObject json = new JSONObject(sb.toString());
                String tag = json.optString("tag_name", "");
                String title = json.optString("name", tag);
                String notes = json.optString("body", "").trim();
                String pageUrl = json.optString("html_url", RELEASES_PAGE);
                String apkUrl = "";
                long apkSize = 0L;

                JSONArray assets = json.optJSONArray("assets");
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject a = assets.getJSONObject(i);
                        String name = a.optString("name", "");
                        if (name.toLowerCase().endsWith(".apk")) {
                            apkUrl = a.optString("browser_download_url", "");
                            apkSize = a.optLong("size", 0L);
                            break;
                        }
                    }
                }
                boolean newer = isNewerVersion(tag, current);
                cb.onResult(new ReleaseInfo(tag, cleanVer(tag), title, notes, apkUrl, pageUrl, apkSize, newer), null);
            } catch (Exception e) {
                cb.onResult(null, "Could not check updates: " + e.getMessage());
            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

    public static void downloadApkAsync(final Context ctx, final String downloadUrl, final DownloadCallback cb) {
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                String targetUrl = downloadUrl;
                int redirects = 0;
                while (redirects < 5) {
                    conn = (HttpURLConnection) new URL(targetUrl).openConnection();
                    conn.setInstanceFollowRedirects(true);
                    conn.setConnectTimeout(10000);
                    conn.setReadTimeout(15000);
                    conn.setRequestProperty("User-Agent", "SuperKeyboard-Android/" + getCurrentVersion(ctx));
                    int code = conn.getResponseCode();
                    if (code == HttpURLConnection.HTTP_MOVED_TEMP
                            || code == HttpURLConnection.HTTP_MOVED_PERM
                            || code == 307 || code == 308) {
                        String loc = conn.getHeaderField("Location");
                        conn.disconnect();
                        if (loc == null || loc.isEmpty()) break;
                        targetUrl = loc;
                        redirects++;
                        continue;
                    }
                    if (code != 200) {
                        cb.onDone(null, "Download failed (HTTP " + code + ")");
                        return;
                    }
                    break;
                }
                long total = conn.getContentLengthLong();
                File outFile = UpdateFileProvider.getUpdateApkFile(ctx);
                InputStream is = conn.getInputStream();
                FileOutputStream fos = new FileOutputStream(outFile);
                byte[] buf = new byte[8192];
                int read;
                long downloaded = 0L;
                int lastPct = -1;
                while ((read = is.read(buf)) != -1) {
                    fos.write(buf, 0, read);
                    downloaded += read;
                    if (total > 0) {
                        int pct = (int) Math.min(100, (downloaded * 100L) / total);
                        if (pct != lastPct) {
                            lastPct = pct;
                            cb.onProgress(pct);
                        }
                    }
                }
                fos.flush();
                fos.close();
                is.close();
                cb.onProgress(100);
                cb.onDone(outFile, null);
            } catch (Exception e) {
                cb.onDone(null, "Download error: " + e.getMessage());
            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

    public static void installApk(Activity activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && !activity.getPackageManager().canRequestPackageInstalls()) {
            Intent perm = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + activity.getPackageName()));
            activity.startActivity(perm);
            return;
        }
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(UpdateFileProvider.getUpdateApkUri(),
                "application/vnd.android.package-archive");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        activity.startActivity(intent);
    }
}
