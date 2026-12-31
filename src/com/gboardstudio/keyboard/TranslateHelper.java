package com.gboardstudio.keyboard;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.regex.Pattern;
import org.json.JSONArray;

/**
 * Context-aware translator for Voice Typing output.
 * Key fix: Google Translate's sl=auto mistakes mixed Hinglish (e.g. "hello kya हाल-चाल hai",
 * "bhai theek hai tera") for English and returns it untranslated. Detecting Devanagari or
 * Hinglish markers and forcing sl=hi gives vastly better grammar & meaning!
 */
public class TranslateHelper {
    public interface Callback {
        void onDone(String translated);
    }

    private static final Pattern HINGLISH_MARKERS = Pattern.compile(
            "(?i)\\b(kya|hai|hain|nahi|nhi|bhai|yaar|theek|thik|haal|chaal|kaise|kaisa|kaisi|"
            + "tera|teri|tere|mera|meri|mere|apna|apni|apne|aaj|kal|abhi|phir|bahut|accha|achha|"
            + "badhiya|badiya|mast|raha|rahe|rahi|hoon|hu|karo|bolo|batao|dekho|suno|sab|main|"
            + "hum|tum|aap|tha|the|thi|gaya|gayi|aaya|aayi|mein|par|aur|lekin|agar|kuch|kyon|"
            + "kaam|ghar|paisa|dost|namaste|shukriya|haan|han|chalo|baat|saath|samajh|matlab|"
            + "milte|rakhna|subah|shaam|raat|din|kahan|wahan|yahan|kaun|kaisa|wala|wali|wale|"
            + "karna|hona|chahiye|nahin|bhi|toh|se|ko|ka|ki|ke|wo|woh|ye|yeh)\\b"
    );

    public static String targetCodeFromPref(String voiceOutputLang) {
        if (voiceOutputLang == null) return "en";
        switch (voiceOutputLang) {
            case "en-US":
            case "en-IN":
                return "en";
            case "hi-IN":
            case "hinglish":
                return "hi";
            case "es-ES":
                return "es";
            case "fr-FR":
                return "fr";
            case "de-DE":
                return "de";
            default:
                return null;
        }
    }

    public static boolean looksHindiOrHinglish(String text) {
        if (text == null || text.isEmpty()) return false;
        if (DevanagariTransliterator.containsDevanagari(text)) return true;
        return HINGLISH_MARKERS.matcher(text).find();
    }

    public static void translateAsync(final String text, final String targetLang, final boolean romanizeHindi, final Callback cb) {
        if (text == null || text.trim().isEmpty() || targetLang == null || targetLang.isEmpty()) {
            cb.onDone(text);
            return;
        }
        new Thread(() -> {
            String sourceInput = text.trim();
            String sl = "auto";
            // Crucial fix: force sl=hi whenever Devanagari or Hinglish markers appear and target is English/other!
            if (looksHindiOrHinglish(sourceInput) && !"hi".equals(targetLang)) {
                sl = "hi";
            }

            String result = sourceInput;
            HttpURLConnection conn = null;
            try {
                String encoded = URLEncoder.encode(sourceInput, "UTF-8");
                String urlStr = "https://translate.googleapis.com/translate_a/single?client=gtx&sl="
                        + URLEncoder.encode(sl, "UTF-8")
                        + "&tl=" + URLEncoder.encode(targetLang, "UTF-8")
                        + "&dt=t&q=" + encoded;
                conn = (HttpURLConnection) new URL(urlStr).openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(4000);
                conn.setReadTimeout(4000);
                conn.setRequestProperty("User-Agent", "Mozilla/5.0");
                if (conn.getResponseCode() == 200) {
                    BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line);
                    br.close();
                    JSONArray root = new JSONArray(sb.toString());
                    JSONArray chunks = root.getJSONArray(0);
                    StringBuilder translated = new StringBuilder();
                    for (int i = 0; i < chunks.length(); i++) {
                        translated.append(chunks.getJSONArray(i).getString(0));
                    }
                    String t = translated.toString().trim();
                    if (!t.isEmpty()) result = t;
                }
            } catch (Exception ignored) {
                // Offline or timeout: keep original
            } finally {
                if (conn != null) conn.disconnect();
            }

            // If target is Hinglish OR English with leftover Devanagari, ensure clean Roman script!
            if (romanizeHindi || ("en".equals(targetLang) && DevanagariTransliterator.containsDevanagari(result))) {
                result = DevanagariTransliterator.toHinglish(result);
            }
            cb.onDone(result);
        }).start();
    }
}
