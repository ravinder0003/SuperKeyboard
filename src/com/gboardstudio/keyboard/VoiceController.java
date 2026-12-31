package com.gboardstudio.keyboard;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import java.util.ArrayList;

/**
 * Shared inline Voice Typing + Translation controller used identically by BOTH
 * GboardIME and MainActivity so Settings preview and the real keyboard are always 100% in sync.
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
    private SpeechRecognizer recognizer;
    private boolean listening = false;

    public VoiceController(Context ctx, KeyboardPrefs prefs, Host host) {
        this.ctx = ctx;
        this.prefs = prefs;
        this.host = host;
    }

    public boolean isListening() {
        return listening;
    }

    public void toggle() {
        if (listening) {
            stop(true);
            return;
        }
        if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            host.onNeedMicPermission();
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) {
            host.onVoiceUiState(true, "Voice recognition unavailable");
            mainHandler.postDelayed(() -> host.onVoiceUiState(false, null), 1800);
            return;
        }
        mainHandler.post(this::startListeningInternal);
    }

    private void startListeningInternal() {
        final String localeTag = LanguageCatalog.byId(prefs.getLanguageId()).localeTag;
        try {
            if (recognizer == null) {
                recognizer = SpeechRecognizer.createSpeechRecognizer(ctx);
                recognizer.setRecognitionListener(new RecognitionListener() {
                    @Override public void onReadyForSpeech(Bundle params) {
                        host.onVoiceUiState(true, "Listening (" + localeTag + ")… speak now");
                    }
                    @Override public void onBeginningOfSpeech() {}
                    @Override public void onRmsChanged(float rmsdB) {}
                    @Override public void onBufferReceived(byte[] buffer) {}
                    @Override public void onEndOfSpeech() {
                        host.onVoiceUiState(true, "Processing…");
                    }
                    @Override public void onError(int error) {
                        listening = false;
                        String msg;
                        if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                            msg = "No speech heard — tap mic again";
                        } else if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) {
                            msg = "Mic busy — tap again";
                        } else if (error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT) {
                            msg = "Network error — check connection";
                        } else {
                            msg = "Voice error (" + error + ") — tap again";
                        }
                        host.onVoiceUiState(true, msg);
                        mainHandler.postDelayed(() -> {
                            if (!listening) host.onVoiceUiState(false, null);
                        }, 2000);
                    }
                    @Override public void onResults(Bundle results) {
                        ArrayList<String> list = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                        if (list != null && !list.isEmpty()) {
                            String best = DevanagariTransliterator.pickBestCandidate(list);
                            processAndCommit(best);
                        } else {
                            stop(false);
                        }
                    }
                    @Override public void onPartialResults(Bundle partialResults) {
                        ArrayList<String> list = partialResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                        if (list != null && !list.isEmpty()) {
                            String s = list.get(0);
                            if (s.length() > 28) s = "…" + s.substring(s.length() - 28);
                            host.onVoiceUiState(true, s);
                        }
                    }
                    @Override public void onEvent(int eventType, Bundle params) {}
                });
            }
            recognizer.cancel();
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag);
            intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false);
            intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5);
            intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
            intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 4000L);
            intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 4000L);
            intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 3000L);
            listening = true;
            host.onVoiceUiState(true, "Listening (" + localeTag + ")…");
            recognizer.startListening(intent);
        } catch (Exception e) {
            listening = false;
            host.onVoiceUiState(false, null);
        }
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
        if (recognizer != null) {
            try {
                if (callStop) recognizer.stopListening();
                else recognizer.cancel();
            } catch (Exception ignored) {}
        }
        host.onVoiceUiState(false, null);
    }

    public void destroy() {
        stop(false);
        if (recognizer != null) {
            try { recognizer.destroy(); } catch (Exception ignored) {}
            recognizer = null;
        }
    }
}
