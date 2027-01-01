package com.gboardstudio.keyboard;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;

/**
 * Shared inline Voice Typing + Translation controller used identically by BOTH
 * GboardIME and MainActivity so Settings preview and the real keyboard are always 100% in sync.
 * Uses TinyASR (100% offline on-device speech recognition) exclusively; translation & optional
 * AI refinement pipeline remain unchanged.
 */
public class VoiceController {
    public interface Host {
        void onCommitVoiceText(String text);
        void onNeedMicPermission();
        void onVoiceUiState(boolean listening, String status);
    }

    private final Context ctx;
    private final KeyboardPrefs prefs;
    private final Host host;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private TinyAsrEngine tinyAsr;
    private boolean listening = false;

    public VoiceController(Context ctx, KeyboardPrefs prefs, Host host) {
        this.ctx = ctx;
        this.prefs = prefs;
        this.host = host;
        this.tinyAsr = new TinyAsrEngine(ctx);
    }

    public boolean isListening() {
        return listening || (tinyAsr != null && tinyAsr.isRecording());
    }

    public void startIfNeeded() {
        if (!isListening()) {
            toggle();
        }
    }

    public void toggle() {
        if (isListening()) {
            stop(true);
            return;
        }
        if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            host.onNeedMicPermission();
            return;
        }
        listening = true;
        String lang = prefs.getTinyAsrLang();
        if (lang == null || lang.isEmpty()) lang = "en";
        tinyAsr.start(lang, new TinyAsrEngine.ListenCallback() {
            @Override public void onStatus(boolean active, String text) {
                listening = active;
                host.onVoiceUiState(active, text);
            }
            @Override public void onFinalResult(String text) {
                listening = false;
                processAndCommit(text);
            }
            @Override public void onError(String error) {
                listening = false;
                host.onVoiceUiState(true, error);
                mainHandler.postDelayed(() -> host.onVoiceUiState(false, null), 2600);
            }
        });
    }

    public void processAndCommit(String rawText) {
        if (rawText == null || rawText.trim().isEmpty()) {
            stop(false);
            return;
        }
        final String trimmed = rawText.trim();
        final String provider = prefs.getAiProvider();
        final String apiKey = prefs.getAiApiKey();
        final String outPref = prefs.isVoiceToHinglish() ? prefs.getVoiceOutputLang() : "auto";

        // 1. Optional AI cleanup & translation (Gemini / Groq) when user supplies API key
        if (!"none".equals(provider) && !apiKey.isEmpty()) {
            host.onVoiceUiState(true, "AI refining…");
            AiVoiceHelper.refineAsync(trimmed, provider, apiKey, outPref, (result, usedAi) -> {
                if (usedAi) {
                    mainHandler.post(() -> {
                        host.onCommitVoiceText(result + " ");
                        stop(false);
                    });
                } else {
                    mainHandler.post(() -> fallbackProcess(trimmed));
                }
            });
            return;
        }

        fallbackProcess(trimmed);
    }

    private void fallbackProcess(String trimmed) {
        String base = "hi-IN".equals(prefs.getLanguageId())
                ? trimmed
                : DevanagariTransliterator.toHinglish(trimmed);

        if (!prefs.isVoiceToHinglish()) {
            host.onCommitVoiceText(base + " ");
            stop(false);
            return;
        }

        String outPref = prefs.getVoiceOutputLang();
        if ("auto".equals(outPref)) {
            host.onCommitVoiceText(base + " ");
            stop(false);
            return;
        }

        String targetCode = TranslateHelper.targetCodeFromPref(outPref);
        boolean romanize = "hinglish".equals(outPref);
        if (targetCode == null) {
            host.onCommitVoiceText(base + " ");
            stop(false);
            return;
        }

        host.onVoiceUiState(true, "Translating…");
        TranslateHelper.translateAsync(trimmed, targetCode, romanize, translated -> {
            mainHandler.post(() -> {
                String finalTxt = romanize || "en".equals(targetCode)
                        ? DevanagariTransliterator.cleanHinglishTech(translated)
                        : translated;
                host.onCommitVoiceText(finalTxt + " ");
                stop(false);
            });
        });
    }

    public void stop(boolean callStop) {
        listening = false;
        if (tinyAsr != null) tinyAsr.stop();
        host.onVoiceUiState(false, null);
    }

    public void destroy() {
        stop(false);
        if (tinyAsr != null) {
            tinyAsr.destroy();
            tinyAsr = null;
        }
    }
}
