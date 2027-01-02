package com.gboardstudio.keyboard;

import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.inputmethodservice.InputMethodService;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;

public class GboardIME extends InputMethodService implements GboardKeyboardView.Listener, VoiceController.Host {
    private KeyboardPrefs prefs;
    private ClipboardStore clipboardStore;
    private GboardKeyboardView keyboardView;
    private ClipboardManager clipboardManager;
    private VoiceController voiceController;

    private final ClipboardManager.OnPrimaryClipChangedListener clipListener =
            () -> { if (clipboardStore != null) clipboardStore.syncFromSystem(GboardIME.this); };

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = new KeyboardPrefs(this);
        clipboardStore = new ClipboardStore(this);
        voiceController = new VoiceController(this, prefs, this);
        clipboardManager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboardManager != null) {
            clipboardManager.addPrimaryClipChangedListener(clipListener);
        }
        clipboardStore.syncFromSystem(this);
    }

    @Override
    public void onDestroy() {
        if (voiceController != null) voiceController.destroy();
        if (clipboardManager != null) {
            clipboardManager.removePrimaryClipChangedListener(clipListener);
        }
        super.onDestroy();
    }

    @Override
    public View onCreateInputView() {
        keyboardView = new GboardKeyboardView(this, prefs, clipboardStore, this);
        keyboardView.requestApplyInsets();
        return keyboardView;
    }

    @Override
    public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        if (keyboardView != null) {
            int action = info != null ? (info.imeOptions & EditorInfo.IME_MASK_ACTION) : EditorInfo.IME_ACTION_NONE;
            keyboardView.setImeAction(action);
            keyboardView.resetToMainScreen();
            keyboardView.setShiftState(shouldAutoCap(info) ? 1 : 0);
            keyboardView.refreshSuggestions();
            keyboardView.requestApplyInsets();
        }
    }

    private boolean shouldAutoCap(EditorInfo info) {
        if (!prefs.isAutoCap()) return false;
        if (info != null) {
            int cls = info.inputType & InputType.TYPE_MASK_CLASS;
            int var = info.inputType & InputType.TYPE_MASK_VARIATION;
            if (cls == InputType.TYPE_CLASS_TEXT && (
                    var == InputType.TYPE_TEXT_VARIATION_PASSWORD
                    || var == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    || var == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
                    || var == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                    || var == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
                    || var == InputType.TYPE_TEXT_VARIATION_URI)) {
                return false;
            }
        }
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return true;
        CharSequence before = ic.getTextBeforeCursor(40, 0);
        if (before == null || before.length() == 0) return true;
        String s = before.toString();
        if (s.endsWith("\n")) return true;
        String trimmed = s.replaceAll("[ \\t]+$", "");
        if (trimmed.isEmpty()) return true;
        return trimmed.endsWith(".") || trimmed.endsWith("!") || trimmed.endsWith("?");
    }

    @Override
    public void onFinishInputView(boolean finishingInput) {
        if (voiceController != null) voiceController.stop(false);
        if (keyboardView != null) keyboardView.resetToMainScreen();
        super.onFinishInputView(finishingInput);
    }

    @Override
    public void onText(String text) {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) ic.commitText(text, 1);
    }

    @Override
    public void onReplaceWord(int deleteCount, String replacement) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        if (deleteCount > 0) ic.deleteSurroundingText(deleteCount, 0);
        ic.commitText(replacement, 1);
    }

    @Override
    public void onBackspace() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        CharSequence sel = ic.getSelectedText(0);
        if (sel != null && sel.length() > 0) ic.commitText("", 1);
        else ic.deleteSurroundingText(1, 0);
        if (keyboardView != null && shouldAutoCap(getCurrentInputEditorInfo())) {
            keyboardView.setShiftOnceIfEmpty(true);
        }
    }

    @Override
    public void onDeleteWord() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        CharSequence before = ic.getTextBeforeCursor(40, 0);
        if (before == null || before.length() == 0) return;
        String s = before.toString();
        int i = s.length() - 1;
        while (i >= 0 && Character.isWhitespace(s.charAt(i))) i--;
        while (i >= 0 && !Character.isWhitespace(s.charAt(i))) i--;
        int count = s.length() - (i + 1);
        if (count > 0) ic.deleteSurroundingText(count, 0);
    }

    @Override
    public void onEnter() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        EditorInfo info = getCurrentInputEditorInfo();
        int action = info != null ? (info.imeOptions & EditorInfo.IME_MASK_ACTION) : EditorInfo.IME_ACTION_NONE;
        if (action == EditorInfo.IME_ACTION_SEND
                || action == EditorInfo.IME_ACTION_SEARCH
                || action == EditorInfo.IME_ACTION_GO
                || action == EditorInfo.IME_ACTION_DONE) {
            ic.performEditorAction(action);
        } else {
            ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER));
            ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER));
        }
    }

    @Override
    public void onMoveCursor(int steps) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        int code = steps > 0 ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT;
        for (int i = 0; i < Math.abs(steps); i++) {
            ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
            ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
        }
    }

    @Override
    public void onVoiceTyping() {
        if (voiceController != null) voiceController.toggle();
    }

    @Override
    public void onVoiceHoldStart() {
        if (voiceController != null) voiceController.startIfNeeded();
    }

    @Override
    public void onVoiceHoldStop() {
        if (voiceController != null && voiceController.isListening()) voiceController.stop(true);
    }

    @Override
    public void onCommitVoiceText(String text) {
        onText(text);
        if (keyboardView != null) keyboardView.refreshSuggestions();
    }

    @Override
    public void onNeedMicPermission() {
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        i.putExtra("request_mic", true);
        startActivity(i);
    }

    @Override
    public void onVoiceUiState(boolean listening, String status) {
        if (keyboardView != null) keyboardView.setVoiceListening(listening, status);
    }

    @Override
    public void onSendAnimatedEmoji(String codepoint, String fallbackEmoji) {
        android.view.inputmethod.EditorInfo ei = getCurrentInputEditorInfo();
        boolean acceptsGif = false;
        if (ei != null && ei.contentMimeTypes != null) {
            for (String m : ei.contentMimeTypes) {
                if ("image/gif".equalsIgnoreCase(m) || "image/*".equalsIgnoreCase(m) || "*/*".equals(m)) {
                    acceptsGif = true;
                    break;
                }
            }
        }
        if (!acceptsGif) {
            onText(fallbackEmoji);
            return;
        }
        NotoEmojiStore.ensureGifAsync(this, codepoint, file -> {
            InputConnection ic = getCurrentInputConnection();
            if (ic == null) return;
            if (file == null || !file.exists()) {
                ic.commitText(fallbackEmoji, 1);
                return;
            }
            try {
                android.net.Uri uri = UpdateFileProvider.getEmojiUri(file.getName());
                android.content.ClipDescription desc = new android.content.ClipDescription(
                        "Animated Emoji", new String[]{"image/gif"});
                android.view.inputmethod.InputContentInfo info =
                        new android.view.inputmethod.InputContentInfo(uri, desc, null);
                boolean ok = ic.commitContent(info,
                        InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION, null);
                if (!ok) {
                    ic.commitText(fallbackEmoji, 1);
                }
            } catch (Exception e) {
                ic.commitText(fallbackEmoji, 1);
            }
        });
    }

    @Override
    public String getCurrentWord() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return "";
        CharSequence before = ic.getTextBeforeCursor(32, 0);
        if (before == null || before.length() == 0) return "";
        String s = before.toString();
        int i = s.length() - 1;
        while (i >= 0 && (Character.isLetter(s.charAt(i)) || s.charAt(i) == '\'')) i--;
        return s.substring(i + 1);
    }

    @Override
    public void onOpenSettings() {
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(i);
    }

    @Override
    public void onPrefsChanged() {}
}
