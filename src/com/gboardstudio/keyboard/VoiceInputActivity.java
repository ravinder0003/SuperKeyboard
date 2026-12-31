package com.gboardstudio.keyboard;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import java.util.ArrayList;

/**
 * Reliable translucent fallback Activity for Voice Typing on Android 12-15 devices
 * where direct SpeechRecognizer inside an InputMethodService is restricted or stops early.
 */
public class VoiceInputActivity extends Activity {
    private static final int REQ_VOICE = 777;

    public interface Callback {
        void onResult(String text);
        void onClosed();
    }

    public static Callback activeCallback = null;
    public static volatile boolean isForeground = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        isForeground = true;
        String lang = getIntent().getStringExtra("lang");
        if (lang == null || lang.isEmpty()) lang = "en-US";

        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang);
        i.putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak now…");
        i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false);
        i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 4000L);
        i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 4000L);
        i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 3000L);
        try {
            startActivityForResult(i, REQ_VOICE);
        } catch (Exception e) {
            isForeground = false;
            if (activeCallback != null) activeCallback.onClosed();
            finish();
            overridePendingTransition(0, 0);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        isForeground = false;
        if (requestCode == REQ_VOICE && resultCode == RESULT_OK && data != null) {
            ArrayList<String> res = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (res != null && !res.isEmpty() && activeCallback != null) {
                activeCallback.onResult(res.get(0));
            }
        }
        if (activeCallback != null) activeCallback.onClosed();
        finish();
        overridePendingTransition(0, 0);
    }

    @Override
    protected void onDestroy() {
        isForeground = false;
        super.onDestroy();
    }
}
