package com.gboardstudio.keyboard;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Optional free-tier AI post-processor for Voice Typing using user-supplied API key
 * (Google AI Studio Gemini API or Groq API). Dramatically improves Hindi/English/Hinglish
 * context, grammar, homophones ("mic" vs "mike"/"mitti"), and natural translation.
 */
public class AiVoiceHelper {
    public static final String[] GEMINI_MODELS = {
        "gemini-3.5-flash-lite",
        "gemini-3.1-flash-lite",
        "gemini-3.8-flash",
        "gemini-2.5-flash"
    };
    public static final String GROQ_MODEL = "llama-3.3-70b-versatile";

    public interface Callback {
        void onResult(String text, boolean usedAi);
    }

    public interface TestCallback {
        void onComplete(boolean ok, int httpCode, String model, String detail);
    }

    private static class ApiResponse {
        final boolean ok;
        final int code;
        final String model;
        final String text;
        final String error;

        ApiResponse(boolean ok, int code, String model, String text, String error) {
            this.ok = ok;
            this.code = code;
            this.model = model;
            this.text = text;
            this.error = error;
        }
    }

    public static void refineAsync(final String rawText, final String provider, final String apiKey,
                                   final String targetMode, final Callback cb) {
        if (rawText == null || rawText.trim().isEmpty()
                || apiKey == null || apiKey.trim().isEmpty()
                || provider == null || "none".equals(provider)) {
            cb.onResult(rawText, false);
            return;
        }
        final String prompt = buildPrompt(rawText.trim(), targetMode);
        new Thread(() -> {
            ApiResponse res = callProvider(provider, apiKey.trim(), prompt);
            if (res.ok && res.text != null && !res.text.trim().isEmpty()) {
                cb.onResult(res.text.trim(), true);
            } else {
                cb.onResult(rawText.trim(), false);
            }
        }).start();
    }

    public static void testAsync(final String provider, final String apiKey,
                                 final String targetMode, final TestCallback cb) {
        final String key = apiKey == null ? "" : apiKey.trim();
        if (key.isEmpty()) {
            cb.onComplete(false, 0, "", "API key is empty. Paste your key first.");
            return;
        }
        if (provider == null || "none".equals(provider)) {
            cb.onComplete(false, 0, "", "Select Gemini API or Groq API first.");
            return;
        }
        final String sample = "bhai theek hai tera mike check";
        final String prompt = buildPrompt(sample, targetMode);
        new Thread(() -> {
            ApiResponse res = callProvider(provider, key, prompt);
            if (res.ok && res.text != null && !res.text.trim().isEmpty()) {
                cb.onComplete(true, res.code, res.model,
                        "Input: \"" + sample + "\"\nOutput: \"" + res.text.trim() + "\"");
            } else {
                cb.onComplete(false, res.code, res.model,
                        res.error != null && !res.error.isEmpty() ? res.error : "Unknown error");
            }
        }).start();
    }

    private static ApiResponse callProvider(String provider, String key, String prompt) {
        if ("gemini".equals(provider)) {
            ApiResponse last = new ApiResponse(false, 0, GEMINI_MODELS[0], null, "No Gemini models available");
            for (String model : GEMINI_MODELS) {
                ApiResponse res = callGeminiModel(key, model, prompt);
                if (res.ok) return res;
                last = res;
                // Only fall through to the next model on 404 (model not found/deprecated)
                if (res.code != 404) return res;
            }
            return last;
        } else if ("groq".equals(provider)) {
            return callGroq(key, prompt);
        }
        return new ApiResponse(false, 0, "", null, "Unsupported provider: " + provider);
    }

    private static String buildPrompt(String raw, String targetMode) {
        String langRule;
        if ("hinglish".equals(targetMode)) {
            langRule = "Output natural Roman Hinglish (Hindi written in English letters, no Devanagari script).";
        } else if ("en-US".equals(targetMode) || "en-IN".equals(targetMode)) {
            langRule = "Translate the meaning into natural, grammatically correct English only.";
        } else if ("hi-IN".equals(targetMode)) {
            langRule = "Translate/output in natural Hindi (Devanagari script).";
        } else if ("es-ES".equals(targetMode)) {
            langRule = "Translate into natural Spanish.";
        } else {
            langRule = "Keep the spoken language(s) naturally, fixing only speech-recognition mistakes and punctuation.";
        }
        return "You are a keyboard voice-typing cleaner. Fix speech-to-text mistakes, context, homophones "
                + "(for example in tech/keyboard context: mike/bike/mitti -> mic), and grammar. "
                + langRule
                + " Reply with ONLY the final text, no quotes or explanations.\n\nInput: " + raw;
    }

    private static ApiResponse callGeminiModel(String key, String model, String prompt) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL("https://generativelanguage.googleapis.com/v1beta/models/"
                    + model + ":generateContent?key=" + key);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(7000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json");

            JSONObject part = new JSONObject().put("text", prompt);
            JSONObject content = new JSONObject().put("parts", new JSONArray().put(part));
            JSONObject body = new JSONObject().put("contents", new JSONArray().put(content));

            try (OutputStream os = conn.getOutputStream()) {
                os.write(body.toString().getBytes("UTF-8"));
            }
            int code = conn.getResponseCode();
            if (code == 200) {
                String resp = readStream(conn.getInputStream());
                JSONObject json = new JSONObject(resp);
                JSONArray cands = json.optJSONArray("candidates");
                if (cands != null && cands.length() > 0) {
                    String txt = cands.getJSONObject(0)
                            .getJSONObject("content")
                            .getJSONArray("parts")
                            .getJSONObject(0)
                            .getString("text");
                    return new ApiResponse(true, code, model, txt, null);
                }
                return new ApiResponse(false, code, model, null, "Empty response from Gemini");
            } else {
                String errBody = readStream(conn.getErrorStream());
                return new ApiResponse(false, code, model, null, extractApiError(errBody, code));
            }
        } catch (Exception e) {
            return new ApiResponse(false, 0, model, null, e.getClass().getSimpleName() + ": " + e.getMessage());
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static ApiResponse callGroq(String key, String prompt) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL("https://api.groq.com/openai/v1/chat/completions");
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(7000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("Authorization", "Bearer " + key);

            JSONObject msg = new JSONObject().put("role", "user").put("content", prompt);
            JSONObject body = new JSONObject()
                    .put("model", GROQ_MODEL)
                    .put("temperature", 0.1)
                    .put("messages", new JSONArray().put(msg));

            try (OutputStream os = conn.getOutputStream()) {
                os.write(body.toString().getBytes("UTF-8"));
            }
            int code = conn.getResponseCode();
            if (code == 200) {
                String resp = readStream(conn.getInputStream());
                JSONObject json = new JSONObject(resp);
                JSONArray choices = json.optJSONArray("choices");
                if (choices != null && choices.length() > 0) {
                    String txt = choices.getJSONObject(0)
                            .getJSONObject("message")
                            .getString("content");
                    return new ApiResponse(true, code, GROQ_MODEL, txt, null);
                }
                return new ApiResponse(false, code, GROQ_MODEL, null, "Empty response from Groq");
            } else {
                String errBody = readStream(conn.getErrorStream());
                return new ApiResponse(false, code, GROQ_MODEL, null, extractApiError(errBody, code));
            }
        } catch (Exception e) {
            return new ApiResponse(false, 0, GROQ_MODEL, null, e.getClass().getSimpleName() + ": " + e.getMessage());
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String extractApiError(String body, int code) {
        if (body != null && !body.trim().isEmpty()) {
            try {
                JSONObject json = new JSONObject(body);
                JSONObject err = json.optJSONObject("error");
                if (err != null && err.has("message")) {
                    String msg = err.getString("message");
                    if (msg.length() > 220) msg = msg.substring(0, 220) + "…";
                    return msg;
                }
            } catch (Exception ignored) {}
            String flat = body.trim().replaceAll("\\s+", " ");
            return flat.length() > 220 ? flat.substring(0, 220) + "…" : flat;
        }
        return "HTTP " + code;
    }

    private static String readStream(InputStream is) throws Exception {
        if (is == null) return "";
        BufferedReader br = new BufferedReader(new InputStreamReader(is, "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line);
        br.close();
        return sb.toString();
    }
}
