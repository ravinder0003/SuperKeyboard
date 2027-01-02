package com.gboardstudio.keyboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Insets;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PointF;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

public class GboardKeyboardView extends View {
    public interface Listener {
        void onText(String text);
        void onReplaceWord(int deleteCount, String replacement);
        void onBackspace();
        void onDeleteWord();
        void onEnter();
        void onMoveCursor(int steps);
        void onOpenSettings();
        void onVoiceTyping();
        default void onVoiceHoldStart() {}
        default void onVoiceHoldStop() {}
        default void onSendAnimatedEmoji(String codepoint, String fallbackEmoji) {}
        void onPrefsChanged();
        String getCurrentWord();
    }

    private static final int TYPE_SPACER = -1;
    private static final int TYPE_CHAR = 0;
    private static final int TYPE_SHIFT = 1;
    private static final int TYPE_BACKSPACE = 2;
    private static final int TYPE_MODE = 3;
    private static final int TYPE_SPACE = 4;
    private static final int TYPE_ENTER = 5;
    private static final int TYPE_TOOLBAR = 6;
    private static final int TYPE_EMOJI_KEY = 7;
    private static final int TYPE_SUG = 8;

    private static final int PANEL_NONE = 0;
    private static final int PANEL_EMOJI = 1;
    private static final int PANEL_CLIPBOARD = 2;
    private static final int PANEL_THEMES = 3;

    private static class KeyDef {
        final int type;
        final String label;
        final String hint;
        final String target;
        final float weight;
        final boolean isFunc;
        final RectF slot = new RectF();
        final RectF rect = new RectF();

        KeyDef(int type, String label, String hint, String target, float weight, boolean isFunc) {
            this.type = type;
            this.label = label;
            this.hint = hint;
            this.target = target;
            this.weight = weight;
            this.isFunc = isFunc;
        }
    }

    private static class RippleAnim {
        final float cx, cy, maxR;
        final RectF clip;
        final long start;
        final int color;
        RippleAnim(float cx, float cy, float maxR, RectF clip, int color) {
            this.cx = cx; this.cy = cy; this.maxR = maxR;
            this.clip = new RectF(clip);
            this.start = System.currentTimeMillis();
            this.color = color;
        }
    }

    private static class Particle {
        float x, y, vx, vy, r;
        int color;
        long start;
        Particle(float x, float y, float vx, float vy, float r, int color) {
            this.x = x; this.y = y; this.vx = vx; this.vy = vy; this.r = r;
            this.color = color; this.start = System.currentTimeMillis();
        }
    }

    private static class KeyAnim {
        final RectF rect;
        final float radius;
        final long start;
        final String mode;
        KeyAnim(RectF rect, float radius, String mode) {
            this.rect = new RectF(rect);
            this.radius = radius;
            this.start = System.currentTimeMillis();
            this.mode = mode;
        }
    }

    private final List<KeyAnim> keyAnims = new ArrayList<>();
    private KeyDef popupKey = null;
    private long popupReleaseAt = 0L;
    private final Runnable spaceLangRunnable = new Runnable() {
        @Override
        public void run() {
            if (pressedKey != null && pressedKey.type == TYPE_SPACE && !spaceDragging) {
                LanguageCatalog.Lang next = LanguageCatalog.nextEnabled(prefs.getLanguageId(), prefs.getEnabledLanguages());
                if (!next.id.equals(prefs.getLanguageId())) {
                    prefs.setLanguageId(next.id);
                    reload();
                    if (listener != null) listener.onPrefsChanged();
                }
            }
        }
    };

    private final KeyboardPrefs prefs;
    private final ClipboardStore clipboardStore;
    private final Listener listener;
    private final AudioManager audioManager;
    private final Vibrator vibrator;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random rng = new Random();

    private ThemeCatalog.Theme theme;
    private String mode = "abc"; // abc | sym1 | sym2
    private int activePanel = PANEL_NONE;
    private int emojiCat = 0;
    private int shiftState = 1; // 0 off, 1 once, 2 caps lock
    private int imeAction = EditorInfo.IME_ACTION_NONE;
    private boolean resizeMode = false;
    private boolean voiceListening = false;
    private String voiceStatus = "Listening… tap mic to stop";
    private boolean showSuggestions = false;
    private List<String> suggestions = new ArrayList<>();
    private String lastSugWord = "";
    private String lastAutoOrig = null;
    private String lastAutoCorrected = null;
    private String lastAutoSep = null;
    private boolean undoAutoActive = false;

    // Bottom system navigation bar safe inset (fixes Android 15 edge-to-edge overlap!)
    private int navBarBottomInset = 0;

    // Horizontal scroll offset for Themes row carousel
    private float themeScrollX = 0f;
    private float themeMaxScrollX = 0f;
    private float themeDownX = 0f;
    private float themeStartScrollX = 0f;
    private boolean themeDragging = false;

    // Vertical scroll offset for Emoji grid
    private float emojiScrollY = 0f;
    private float emojiMaxScrollY = 0f;
    private float emojiDownY = 0f;
    private float emojiStartScrollY = 0f;
    private boolean emojiDragging = false;

    // Transient toolbar banner (shown briefly when switching translate voice language)
    private String transientBanner = null;
    private final Runnable clearBannerRunnable = () -> {
        transientBanner = null;
        invalidate();
    };

    private long lastShiftTap = 0;
    private long lastSpaceTap = 0;

    private final List<List<KeyDef>> rows = new ArrayList<>();
    private final List<KeyDef> toolbarBtns = new ArrayList<>();
    private final List<KeyDef> sugBtns = new ArrayList<>();
    private final List<KeyDef> panelCells = new ArrayList<>();
    private final List<KeyDef> panelHeaderBtns = new ArrayList<>();
    private KeyDef pressedKey = null;
    private final android.util.SparseArray<KeyDef> pointerKeys = new android.util.SparseArray<>();

    // Animations
    private final List<RippleAnim> ripples = new ArrayList<>();
    private final List<Particle> particles = new ArrayList<>();
    private long animTickLast = 0;

    // Spacebar cursor drag & Backspace swipe-delete-word
    private boolean spaceDragging = false;
    private float spaceLastX = 0f;
    private float bsDownX = 0f;
    private boolean bsSwipedWord = false;

    // On-keyboard resize handles
    private String resizeHandle = null;
    private float resizeStartX, resizeStartY;
    private int resizeStartH, resizeStartW;

    // Glide typing trail
    private final List<PointF> glidePoints = new ArrayList<>();
    private final List<Character> glideKeys = new ArrayList<>();
    private boolean glideActive = false;
    private boolean glideUsed = false;

    // Long-press accent picker
    private PopupWindow popupWindow;
    private TextView popupText;
    private PopupWindow accentWindow;
    private boolean accentShown = false;
    private final Runnable accentRunnable = new Runnable() {
        @Override
        public void run() {
            if (pressedKey != null && pressedKey.type == TYPE_CHAR && !glideUsed && !resizeMode) {
                showAccentPicker(pressedKey);
            }
        }
    };

    private final Runnable repeatBackspace = new Runnable() {
        @Override
        public void run() {
            if (pressedKey != null && pressedKey.type == TYPE_BACKSPACE && !bsSwipedWord) {
                if (listener != null) listener.onBackspace();
                refreshSuggestions();
                handler.postDelayed(this, 65);
            }
        }
    };

    private final Paint paintFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintBorder = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintHint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintIcon = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintGuide = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintGuideStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintGlide = new Paint(Paint.ANTI_ALIAS_FLAG);

    private float density;
    private float spScale;
    private float toolbarH;
    private float boardLeft;
    private float boardWidth;

    public GboardKeyboardView(Context ctx, KeyboardPrefs prefs, ClipboardStore clipboardStore, Listener listener) {
        super(ctx);
        this.prefs = prefs;
        this.clipboardStore = clipboardStore;
        this.listener = listener;
        WordEngine.init(ctx);
        this.audioManager = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        this.vibrator = (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
        this.density = ctx.getResources().getDisplayMetrics().density;
        this.spScale = ctx.getResources().getDisplayMetrics().scaledDensity;
        this.toolbarH = 44f * density;

        paintBorder.setStyle(Paint.Style.STROKE);
        paintText.setTextAlign(Paint.Align.CENTER);
        paintHint.setTextAlign(Paint.Align.RIGHT);
        paintIcon.setStrokeCap(Paint.Cap.ROUND);
        paintIcon.setStrokeJoin(Paint.Join.ROUND);
        paintGuideStroke.setStyle(Paint.Style.STROKE);
        paintGuideStroke.setPathEffect(new DashPathEffect(new float[]{6f, 4f}, 0));
        paintGlide.setStyle(Paint.Style.STROKE);
        paintGlide.setStrokeCap(Paint.Cap.ROUND);
        paintGlide.setStrokeJoin(Paint.Join.ROUND);

        initPopups(ctx);
        reload();
    }

    @Override
    public WindowInsets onApplyWindowInsets(WindowInsets insets) {
        int bottom = 0;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Insets nav = insets.getInsets(WindowInsets.Type.navigationBars());
            bottom = nav.bottom;
        } else {
            bottom = insets.getSystemWindowInsetBottom();
        }
        if (bottom != navBarBottomInset) {
            navBarBottomInset = Math.max(0, bottom);
            requestLayout();
            invalidate();
        }
        return super.onApplyWindowInsets(insets);
    }

    public void setVoiceListening(boolean listening, String status) {
        this.voiceListening = listening;
        if (status != null) this.voiceStatus = status;
        invalidate();
    }

    private void initPopups(Context ctx) {
        popupText = new TextView(ctx);
        popupText.setGravity(Gravity.CENTER);
        popupText.setTextSize(26f);
        popupText.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        popupWindow = new PopupWindow(popupText,
                (int) (54 * density), (int) (60 * density), false);
        popupWindow.setTouchable(false);
        popupWindow.setClippingEnabled(false);

        accentWindow = new PopupWindow(ctx);
        accentWindow.setFocusable(false);
        accentWindow.setOutsideTouchable(true);
        accentWindow.setClippingEnabled(false);
    }

    public void setImeAction(int action) {
        this.imeAction = action;
        invalidate();
    }

    public void reload() {
        theme = ThemeCatalog.byId(prefs.getThemeId());
        buildKeys();
        requestLayout();
        invalidate();
    }

    public void resetToMainScreen() {
        mode = "abc";
        activePanel = PANEL_NONE;
        resizeMode = false;
        showSuggestions = false;
        pressedKey = null;
        undoAutoActive = false;
        shiftState = prefs.isAutoCap() ? 1 : 0;
        reload();
    }

    public void setShiftState(int state) {
        if (shiftState != state) {
            shiftState = state;
            buildKeys();
            invalidate();
        }
    }

    public void refreshSuggestions() {
        if (!prefs.isSuggestions() || listener == null) {
            showSuggestions = false;
            invalidate();
            return;
        }
        String w = listener.getCurrentWord();
        if (w != null && !w.isEmpty()) {
            lastSugWord = w;
            suggestions = WordEngine.suggest(w);
            showSuggestions = true;
        } else {
            lastSugWord = "";
            suggestions.clear();
            showSuggestions = false;
        }
        invalidate();
    }

    public void setShiftOnceIfEmpty(boolean empty) {
        if (prefs.isAutoCap() && empty && shiftState == 0) {
            shiftState = 1;
            buildKeys();
            invalidate();
        }
    }

    private void buildKeys() {
        toolbarBtns.clear();
        toolbarBtns.add(new KeyDef(TYPE_TOOLBAR, "themes", null, "themes", 1f, true));
        toolbarBtns.add(new KeyDef(TYPE_TOOLBAR, "emoji", null, "emoji", 1f, true));
        toolbarBtns.add(new KeyDef(TYPE_TOOLBAR, "clip", null, "clip", 1f, true));
        toolbarBtns.add(new KeyDef(TYPE_TOOLBAR, "dock", null, "dock", 1f, true));
        toolbarBtns.add(new KeyDef(TYPE_TOOLBAR, "resize", null, "resize", 1f, true));
        toolbarBtns.add(new KeyDef(TYPE_TOOLBAR, "settings", null, "settings", 1f, true));
        toolbarBtns.add(new KeyDef(TYPE_TOOLBAR, "vlang", null, "vlang", 1f, true));
        toolbarBtns.add(new KeyDef(TYPE_TOOLBAR, "mic", null, "mic", 1f, true));

        sugBtns.clear();
        sugBtns.add(new KeyDef(TYPE_SUG, "<", null, "back", 0.45f, true));
        sugBtns.add(new KeyDef(TYPE_SUG, "", null, "0", 1f, false));
        sugBtns.add(new KeyDef(TYPE_SUG, "", null, "1", 1.15f, false));
        sugBtns.add(new KeyDef(TYPE_SUG, "", null, "2", 1f, false));

        rows.clear();
        boolean numRow = prefs.isNumRow() && mode.equals("abc");
        boolean hints = prefs.isHints() && !numRow && mode.equals("abc");
        LanguageCatalog.Lang lang = LanguageCatalog.byId(prefs.getLanguageId());
        String spaceLabel = prefs.isSpaceLabel() ? lang.nativeLabel : "";

        if (numRow) {
            rows.add(charRow(new String[]{"1","2","3","4","5","6","7","8","9","0"}));
        }

        if (mode.equals("abc")) {
            String[] r1 = lang.rows[0];
            String[] h1 = {"1","2","3","4","5","6","7","8","9","0"};
            List<KeyDef> row1 = new ArrayList<>();
            for (int i = 0; i < r1.length; i++) {
                String ch = (shiftState > 0 && !lang.id.equals("hi-IN")) ? r1[i].toUpperCase() : r1[i];
                row1.add(new KeyDef(TYPE_CHAR, ch, (hints && i < h1.length) ? h1[i] : null, r1[i], 1f, false));
            }
            rows.add(row1);

            String[] r2 = lang.rows[1];
            List<KeyDef> row2 = new ArrayList<>();
            if (r2.length == 9) row2.add(new KeyDef(TYPE_SPACER, "", null, null, 0.5f, false));
            for (String s : r2) {
                row2.add(new KeyDef(TYPE_CHAR, (shiftState > 0 && !lang.id.equals("hi-IN")) ? s.toUpperCase() : s, null, s, 1f, false));
            }
            if (r2.length == 9) row2.add(new KeyDef(TYPE_SPACER, "", null, null, 0.5f, false));
            rows.add(row2);

            String[] r3 = lang.rows[2];
            List<KeyDef> row3 = new ArrayList<>();
            row3.add(new KeyDef(TYPE_SHIFT, "", null, null, 1.45f, true));
            for (String s : r3) {
                row3.add(new KeyDef(TYPE_CHAR, (shiftState > 0 && !lang.id.equals("hi-IN")) ? s.toUpperCase() : s, null, s, 1f, false));
            }
            row3.add(new KeyDef(TYPE_BACKSPACE, "", null, null, 1.45f, true));
            rows.add(row3);

            List<KeyDef> row4 = new ArrayList<>();
            row4.add(new KeyDef(TYPE_MODE, "?123", null, "sym1", 1.4f, true));
            if (prefs.isShowComma()) row4.add(new KeyDef(TYPE_CHAR, ",", null, ",", 0.95f, true));
            float spaceW = 5.15f + (prefs.isShowComma() ? 0 : 0.95f) + (prefs.isShowPeriod() ? 0 : 0.95f);
            row4.add(new KeyDef(TYPE_SPACE, spaceLabel, null, null, spaceW, false));
            if (prefs.isShowPeriod()) row4.add(new KeyDef(TYPE_CHAR, ".", null, ".", 0.95f, true));
            row4.add(new KeyDef(TYPE_ENTER, "", null, null, 1.55f, true));
            rows.add(row4);
        } else if (mode.equals("sym1")) {
            rows.add(charRow(new String[]{"1","2","3","4","5","6","7","8","9","0"}));
            rows.add(charRow(new String[]{"@","#","₹","_","&","-","+","(",")","/"}));
            List<KeyDef> row3 = new ArrayList<>();
            row3.add(new KeyDef(TYPE_MODE, "=\\<", null, "sym2", 1.45f, true));
            for (String s : new String[]{"*","\"","'",":",";","!","?"}) {
                row3.add(new KeyDef(TYPE_CHAR, s, null, s, 1f, false));
            }
            row3.add(new KeyDef(TYPE_BACKSPACE, "", null, null, 1.45f, true));
            rows.add(row3);
            List<KeyDef> row4 = new ArrayList<>();
            row4.add(new KeyDef(TYPE_MODE, "ABC", null, "abc", 1.45f, true));
            if (prefs.isShowNumpadBtn()) {
                row4.add(new KeyDef(TYPE_MODE, "123", null, "numpad", 1.05f, true));
            } else {
                row4.add(new KeyDef(TYPE_CHAR, ",", null, ",", 0.95f, true));
            }
            row4.add(new KeyDef(TYPE_CHAR, "$", null, "$", 0.95f, true));
            row4.add(new KeyDef(TYPE_SPACE, prefs.isSpaceLabel() ? "Symbols" : "", null, null, prefs.isShowNumpadBtn() ? 4.05f : 4.15f, false));
            row4.add(new KeyDef(TYPE_CHAR, ".", null, ".", 0.95f, true));
            row4.add(new KeyDef(TYPE_ENTER, "", null, null, 1.55f, true));
            rows.add(row4);
        } else if (mode.equals("numpad")) {
            List<KeyDef> r1 = new ArrayList<>();
            r1.add(new KeyDef(TYPE_CHAR, "+", null, "+", 1f, true));
            r1.add(new KeyDef(TYPE_CHAR, "1", null, "1", 1.35f, false));
            r1.add(new KeyDef(TYPE_CHAR, "2", null, "2", 1.35f, false));
            r1.add(new KeyDef(TYPE_CHAR, "3", null, "3", 1.35f, false));
            r1.add(new KeyDef(TYPE_BACKSPACE, "", null, null, 1.15f, true));
            rows.add(r1);

            List<KeyDef> r2 = new ArrayList<>();
            r2.add(new KeyDef(TYPE_CHAR, "-", null, "-", 1f, true));
            r2.add(new KeyDef(TYPE_CHAR, "4", null, "4", 1.35f, false));
            r2.add(new KeyDef(TYPE_CHAR, "5", null, "5", 1.35f, false));
            r2.add(new KeyDef(TYPE_CHAR, "6", null, "6", 1.35f, false));
            r2.add(new KeyDef(TYPE_SPACE, "␣", null, null, 1.15f, true));
            rows.add(r2);

            List<KeyDef> r3 = new ArrayList<>();
            r3.add(new KeyDef(TYPE_CHAR, "*", null, "*", 1f, true));
            r3.add(new KeyDef(TYPE_CHAR, "7", null, "7", 1.35f, false));
            r3.add(new KeyDef(TYPE_CHAR, "8", null, "8", 1.35f, false));
            r3.add(new KeyDef(TYPE_CHAR, "9", null, "9", 1.35f, false));
            r3.add(new KeyDef(TYPE_ENTER, "", null, null, 1.15f, true));
            rows.add(r3);

            List<KeyDef> r4 = new ArrayList<>();
            r4.add(new KeyDef(TYPE_MODE, "ABC", null, "abc", 1.15f, true));
            r4.add(new KeyDef(TYPE_MODE, "?123", null, "sym1", 1.25f, true));
            r4.add(new KeyDef(TYPE_CHAR, "0", null, "0", 1.35f, false));
            r4.add(new KeyDef(TYPE_CHAR, ".", null, ".", 1.25f, true));
            r4.add(new KeyDef(TYPE_CHAR, ",", null, ",", 1.2f, true));
            rows.add(r4);
        } else {
            rows.add(charRow(new String[]{"~","`","|","•","√","π","÷","×","§","Δ"}));
            rows.add(charRow(new String[]{"£","¢","€","¥","^","°","=","{","}","\\"}));
            List<KeyDef> row3 = new ArrayList<>();
            row3.add(new KeyDef(TYPE_MODE, "?123", null, "sym1", 1.45f, true));
            for (String s : new String[]{"%","©","®","™","✓","[","]"}) {
                row3.add(new KeyDef(TYPE_CHAR, s, null, s, 1f, false));
            }
            row3.add(new KeyDef(TYPE_BACKSPACE, "", null, null, 1.45f, true));
            rows.add(row3);
            List<KeyDef> row4 = new ArrayList<>();
            row4.add(new KeyDef(TYPE_MODE, "ABC", null, "abc", 1.45f, true));
            row4.add(new KeyDef(TYPE_CHAR, "<", null, "<", 0.95f, true));
            row4.add(new KeyDef(TYPE_CHAR, ",", null, ",", 0.95f, true));
            row4.add(new KeyDef(TYPE_SPACE, prefs.isSpaceLabel() ? "More" : "", null, null, 4.15f, false));
            row4.add(new KeyDef(TYPE_CHAR, ">", null, ">", 0.95f, true));
            row4.add(new KeyDef(TYPE_ENTER, "", null, null, 1.55f, true));
            rows.add(row4);
        }
        if (getWidth() > 0 && getHeight() > 0) {
            layoutKeys();
        }
    }

    private List<KeyDef> charRow(String[] items) {
        List<KeyDef> r = new ArrayList<>();
        for (String s : items) r.add(new KeyDef(TYPE_CHAR, s, null, s, 1f, false));
        return r;
    }

    private float getEffectiveBottomPadPx() {
        return prefs.getPadBottomDp() * density + navBarBottomInset;
    }

    private float computeTotalKeysHeightPx() {
        float keyH = prefs.getKeyHeightDp() * density;
        float gapTB = (prefs.getGapTopDp() + prefs.getGapBottomDp()) * density;
        // Keep keyboard height rock-solid constant across ABC, ?123, =\<, and Numpad!
        int refRows = prefs.isNumRow() ? 5 : 4;
        float keysH = 0f;
        for (int i = 0; i < refRows; i++) {
            float rh = (i == 0 && refRows == 5) ? keyH * 0.78f : keyH;
            keysH += rh + gapTB;
        }
        return keysH;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        float padTB = prefs.getPadTopDp() * density + getEffectiveBottomPadPx();
        int totalH = Math.round(toolbarH + padTB + computeTotalKeysHeightPx());
        setMeasuredDimension(w, totalH);
    }

    private void layoutKeys() {
        float w = getWidth();
        float pct = prefs.getWidthPct() / 100f;
        boardWidth = w * pct;
        String dock = prefs.getDock();
        if ("left".equals(dock)) boardLeft = 0f;
        else if ("right".equals(dock)) boardLeft = w - boardWidth;
        else boardLeft = (w - boardWidth) * 0.5f;

        float tbBtnW = boardWidth / toolbarBtns.size();
        for (int i = 0; i < toolbarBtns.size(); i++) {
            KeyDef tb = toolbarBtns.get(i);
            float l = boardLeft + i * tbBtnW;
            tb.slot.set(l, 0, l + tbBtnW, toolbarH);
            tb.rect.set(l + 3 * density, 5 * density, l + tbBtnW - 3 * density, toolbarH - 5 * density);
        }

        float totalSugW = 0f;
        for (KeyDef s : sugBtns) totalSugW += s.weight;
        float sx = boardLeft;
        for (KeyDef s : sugBtns) {
            float sw = boardWidth * (s.weight / totalSugW);
            s.slot.set(sx, 0, sx + sw, toolbarH);
            s.rect.set(sx + 3 * density, 5 * density, sx + sw - 3 * density, toolbarH - 5 * density);
            sx += sw;
        }

        float padL = prefs.getPadLeftDp() * density;
        float padR = prefs.getPadRightDp() * density;
        float padT = prefs.getPadTopDp() * density;
        float gapT = prefs.getGapTopDp() * density;
        float gapB = prefs.getGapBottomDp() * density;
        float gapL = prefs.getGapLeftDp() * density;
        float gapR = prefs.getGapRightDp() * density;
        float keyH = prefs.getKeyHeightDp() * density;
        float totalKeysH = computeTotalKeysHeightPx();

        float availW = Math.max(1f, boardWidth - padL - padR);
        float y = toolbarH + padT;

        boolean hasCompactNumRow = (rows.size() == 5);
        for (int ri = 0; ri < rows.size(); ri++) {
            List<KeyDef> row = rows.get(ri);
            float totalWeight = 0f;
            for (KeyDef k : row) totalWeight += k.weight;
            float slotH;
            float rh;
            if (hasCompactNumRow) {
                rh = (ri == 0) ? keyH * 0.78f : keyH;
                slotH = rh + gapT + gapB;
            } else {
                // Evenly fill the exact same total height so bottom padding NEVER shifts!
                slotH = totalKeysH / Math.max(1, rows.size());
                rh = Math.max(16f * density, slotH - gapT - gapB);
            }
            float x = boardLeft + padL;

            for (KeyDef k : row) {
                float slotW = availW * (k.weight / totalWeight);
                k.slot.set(x, y, x + slotW, y + slotH);
                k.rect.set(x + gapL, y + gapT, x + slotW - gapR, y + gapT + rh);
                x += slotW;
            }
            y += slotH;
        }

        layoutActivePanel();
    }

    private void layoutActivePanel() {
        panelHeaderBtns.clear();
        panelCells.clear();
        if (activePanel == PANEL_NONE) return;

        float top = toolbarH + 6 * density;
        float headerH = 32 * density;
        float left = boardLeft + 10 * density;
        float width = boardWidth - 20 * density;
        float bodyTop = top + headerH + 8 * density;
        float safeBottom = getEffectiveBottomPadPx() + 6 * density;
        float bodyH = Math.max(40f * density, getHeight() - bodyTop - safeBottom);

        if (activePanel == PANEL_EMOJI) {
            int nCats = WordEngine.EMOJI_CAT_LABELS.length;
            float closeW = 48 * density;
            float gap = 3 * density;
            float availTabsW = width - closeW - 6 * density;
            float tabW = Math.min(36 * density, (availTabsW - gap * (nCats - 1)) / nCats);
            for (int i = 0; i < nCats; i++) {
                KeyDef kd = new KeyDef(TYPE_TOOLBAR, WordEngine.EMOJI_CAT_LABELS[i], null, "ecat:" + i, 1f, i == emojiCat);
                float tx = left + i * (tabW + gap);
                kd.rect.set(tx, top, tx + tabW, top + headerH);
                kd.slot.set(kd.rect);
                panelHeaderBtns.add(kd);
            }
            KeyDef close = new KeyDef(TYPE_TOOLBAR, "ABC", null, "pclose", 1f, true);
            close.rect.set(left + width - closeW, top, left + width, top + headerH);
            close.slot.set(close.rect);
            panelHeaderBtns.add(close);

            boolean isBig = (emojiCat == WordEngine.BIG_EMOJI_CAT);
            int cols = isBig ? 4 : 8;
            float cw = width / cols;
            float ch = (isBig ? 62f : 36f) * density;
            int totalItems = isBig ? NotoEmojiStore.ITEMS.length : WordEngine.EMOJI_GROUPS[emojiCat].length;
            int totalRows = (totalItems + cols - 1) / cols;
            float contentH = totalRows * ch;
            emojiMaxScrollY = Math.max(0f, contentH - bodyH);
            emojiScrollY = Math.max(0f, Math.min(emojiMaxScrollY, emojiScrollY));
            for (int i = 0; i < totalItems; i++) {
                int r = i / cols, col = i % cols;
                float cyTop = bodyTop + r * ch - emojiScrollY;
                KeyDef kd;
                if (isBig) {
                    NotoEmojiStore.Item ni = NotoEmojiStore.ITEMS[i];
                    kd = new KeyDef(TYPE_CHAR, ni.emoji, null, "noto:" + ni.codepoint + "|" + ni.emoji, 1f, false);
                } else {
                    String em = WordEngine.EMOJI_GROUPS[emojiCat][i];
                    kd = new KeyDef(TYPE_CHAR, em, null, "emoji:" + em, 1f, false);
                }
                kd.rect.set(left + col * cw + 1.5f, cyTop + 1.5f, left + (col + 1) * cw - 1.5f, cyTop + ch - 1.5f);
                kd.slot.set(kd.rect);
                panelCells.add(kd);
            }
        } else if (activePanel == PANEL_CLIPBOARD) {
            KeyDef clear = new KeyDef(TYPE_TOOLBAR, "Clear", null, "clipclear", 1f, true);
            clear.rect.set(left + width - 118 * density, top, left + width - 62 * density, top + headerH);
            clear.slot.set(clear.rect);
            panelHeaderBtns.add(clear);

            KeyDef close = new KeyDef(TYPE_TOOLBAR, "ABC", null, "pclose", 1f, true);
            close.rect.set(left + width - 56 * density, top, left + width, top + headerH);
            close.slot.set(close.rect);
            panelHeaderBtns.add(close);

            List<String> clips = clipboardStore.getItems();
            int cols = 2;
            float cw = width / cols;
            float ch = 44 * density;
            int maxShow = Math.min(clips.size(), cols * Math.max(1, (int) (bodyH / ch)));
            for (int i = 0; i < maxShow; i++) {
                int r = i / cols, col = i % cols;
                String txt = clips.get(i);
                String disp = txt.length() > 26 ? txt.substring(0, 26) + "…" : txt;
                KeyDef kd = new KeyDef(TYPE_CHAR, disp, null, "clip:" + txt, 1f, false);
                kd.rect.set(left + col * cw + 3 * density, bodyTop + r * ch + 3 * density,
                        left + (col + 1) * cw - 3 * density, bodyTop + (r + 1) * ch - 3 * density);
                kd.slot.set(kd.rect);
                panelCells.add(kd);
            }
        } else if (activePanel == PANEL_THEMES) {
            // FIXED: Clean 2-row HORIZONTAL scrollable carousel — ZERO truncated names & respects bottom nav bar!
            KeyDef close = new KeyDef(TYPE_TOOLBAR, "ABC", null, "pclose", 1f, true);
            close.rect.set(left + width - 56 * density, top, left + width, top + headerH);
            close.slot.set(close.rect);
            panelHeaderBtns.add(close);

            int rowCount = 2;
            int n = ThemeCatalog.ALL.size();
            int cols = (int) Math.ceil(n / (float) rowCount);
            float cardW = 132 * density;
            float cardGap = 8 * density;
            float cardH = Math.max(46 * density, (bodyH - cardGap) / rowCount);
            float totalW = cols * (cardW + cardGap) - cardGap;
            themeMaxScrollX = Math.max(0f, totalW - width);
            themeScrollX = Math.max(0f, Math.min(themeMaxScrollX, themeScrollX));

            for (int i = 0; i < n; i++) {
                ThemeCatalog.Theme t = ThemeCatalog.ALL.get(i);
                int r = i % rowCount;
                int col = i / rowCount;
                float cx = left + col * (cardW + cardGap) - themeScrollX;
                float cy = bodyTop + r * (cardH + cardGap);
                KeyDef kd = new KeyDef(TYPE_TOOLBAR, t.name, t.group, "settheme:" + t.id, 1f, t.id.equals(prefs.getThemeId()));
                kd.rect.set(cx, cy, cx + cardW, cy + cardH);
                kd.slot.set(kd.rect);
                panelCells.add(kd);
            }
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        layoutKeys();
        c.drawColor(theme.bg);

        if (prefs.getWidthPct() < 100) {
            paintFill.setColor(theme.divider);
            c.drawRect(boardLeft, 0, boardLeft + 1.5f * density, getHeight(), paintFill);
            c.drawRect(boardLeft + boardWidth - 1.5f * density, 0, boardLeft + boardWidth, getHeight(), paintFill);
        }

        paintFill.setColor(theme.divider);
        c.drawRect(boardLeft, toolbarH - 1f, boardLeft + boardWidth, toolbarH, paintFill);

        if (voiceListening) {
            drawVoiceBanner(c);
        } else if (transientBanner != null) {
            drawTransientBanner(c, transientBanner);
        } else if (showSuggestions && activePanel == PANEL_NONE && !suggestions.isEmpty()) {
            drawSuggestionsStrip(c);
        } else {
            drawToolbarIcons(c);
        }

        if (activePanel != PANEL_NONE) {
            drawActivePanel(c);
        } else {
            drawKeyboardKeys(c);
            drawGlideTrail(c);
            drawTypingEffects(c);
            drawPopupBubble(c);
        }

        if (resizeMode) {
            drawResizeOverlay(c);
        }

        // Schedule next frame if animations, real Noto animated emoji tab, or popup fade-out are active
        if (!ripples.isEmpty() || !particles.isEmpty() || !keyAnims.isEmpty()
                || voiceListening
                || (activePanel == PANEL_EMOJI && emojiCat == WordEngine.BIG_EMOJI_CAT)
                || (popupKey != null && popupReleaseAt > 0)) {
            postInvalidateOnAnimation();
        }
    }

    private void showTransientBanner(String msg) {
        transientBanner = msg;
        handler.removeCallbacks(clearBannerRunnable);
        handler.postDelayed(clearBannerRunnable, 1600);
        invalidate();
    }

    private void drawTransientBanner(Canvas c, String msg) {
        paintFill.setColor(theme.accentSoft);
        c.drawRoundRect(new RectF(boardLeft + 8 * density, 5 * density,
                boardLeft + boardWidth - 8 * density, toolbarH - 5 * density), 999f, 999f, paintFill);
        paintText.setTextSize(13f * spScale);
        paintText.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        paintText.setColor(theme.accent);
        float ty = toolbarH * 0.5f - (paintText.descent() + paintText.ascent()) * 0.5f;
        c.drawText(msg, boardLeft + boardWidth * 0.5f, ty, paintText);
    }

    private void drawVoiceBanner(Canvas c) {
        paintFill.setColor(theme.accentSoft);
        c.drawRoundRect(new RectF(boardLeft + 8 * density, 5 * density,
                boardLeft + boardWidth - 8 * density, toolbarH - 5 * density), 999f, 999f, paintFill);

        float pulse = (float) (0.7 + 0.3 * Math.sin(System.currentTimeMillis() / 160.0));
        paintFill.setColor(theme.accent);
        c.drawCircle(boardLeft + 28 * density, toolbarH * 0.5f, (6 + 4 * pulse) * density, paintFill);

        paintText.setTextSize(13f * spScale);
        paintText.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        paintText.setColor(theme.accent);
        float ty = toolbarH * 0.5f - (paintText.descent() + paintText.ascent()) * 0.5f;
        c.drawText(voiceStatus, boardLeft + boardWidth * 0.5f, ty, paintText);
    }

    private int contrastColor(int preferredFg, int fallbackFg, int bg) {
        int bgLum = (Color.red(bg) * 299 + Color.green(bg) * 587 + Color.blue(bg) * 114) / 1000;
        int fgLum = (Color.red(preferredFg) * 299 + Color.green(preferredFg) * 587 + Color.blue(preferredFg) * 114) / 1000;
        return Math.abs(bgLum - fgLum) >= 70 ? preferredFg : fallbackFg;
    }

    private String getVoiceLangInitials() {
        if (!prefs.isVoiceToHinglish()) return "TR";
        String out = prefs.getVoiceOutputLang();
        if ("hinglish".equals(out)) return "HL";
        if ("en-IN".equals(out)) return "EN";
        if ("en-US".equals(out)) return "US";
        if ("hi-IN".equals(out)) return "HI";
        if ("es-ES".equals(out)) return "ES";
        return "TR";
    }

    private void drawToolbarIcons(Canvas c) {
        int iconFg = contrastColor(theme.funcFg, theme.keyFg, theme.bg);
        for (KeyDef tb : toolbarBtns) {
            boolean active = (tb.target.equals("resize") && resizeMode)
                    || (tb.target.equals("emoji") && activePanel == PANEL_EMOJI)
                    || (tb.target.equals("clip") && activePanel == PANEL_CLIPBOARD)
                    || (tb.target.equals("themes") && activePanel == PANEL_THEMES)
                    || (tb.target.equals("mic") && voiceListening)
                    || (tb.target.equals("dock") && !"center".equals(prefs.getDock()));
            if (active || tb == pressedKey) {
                paintFill.setColor(active ? theme.accentSoft : theme.keyPressed);
                c.drawRoundRect(tb.rect, 999f, 999f, paintFill);
            }
            int col = active ? theme.accent : iconFg;
            drawVectorIcon(c, tb.target, tb.rect.centerX(), tb.rect.centerY(), 8.2f * density, col);
        }
    }

    private void drawSuggestionsStrip(Canvas c) {
        int chevronFg = contrastColor(theme.funcFg, theme.keyFg, theme.bg);
        for (int i = 0; i < sugBtns.size(); i++) {
            KeyDef s = sugBtns.get(i);
            if (i == 0) {
                if (s == pressedKey) {
                    paintFill.setColor(theme.keyPressed);
                    c.drawRoundRect(s.rect, 999f, 999f, paintFill);
                }
                drawVectorIcon(c, "chevron_right", s.rect.centerX(), s.rect.centerY(), 7f * density, chevronFg);
            } else {
                String txt = (i - 1) < suggestions.size() ? suggestions.get(i - 1) : "";
                if (s == pressedKey && !txt.isEmpty()) {
                    paintFill.setColor(theme.keyPressed);
                    c.drawRoundRect(s.rect, 8 * density, 8 * density, paintFill);
                }
                paintText.setTextSize(prefs.getSugFontSizeSp() * spScale);
                paintText.setTypeface(Typeface.create(Typeface.DEFAULT, i == 2 ? Typeface.BOLD : Typeface.NORMAL));
                paintText.setColor(theme.keyFg);
                float cy = s.rect.centerY() - (paintText.descent() + paintText.ascent()) * 0.5f;
                c.drawText(txt, s.rect.centerX(), cy, paintText);
                if (i == 1 || i == 2) {
                    paintFill.setColor(theme.divider);
                    c.drawRect(s.slot.right - 0.8f, 12 * density, s.slot.right, toolbarH - 12 * density, paintFill);
                }
            }
        }
    }

    private void drawKeyboardKeys(Canvas c) {
        float r = prefs.getCornerRadiusDp() * density;
        boolean borders = prefs.isBorders();
        boolean shadows = prefs.isKeyShadow();
        boolean guides = prefs.isGuides();
        String anim = prefs.getAnimation();

        if (guides) {
            float pt = prefs.getPadTopDp() * density;
            float pb = getEffectiveBottomPadPx();
            float pl = prefs.getPadLeftDp() * density;
            float pr = prefs.getPadRightDp() * density;
            paintGuide.setColor(Color.argb(72, 245, 158, 11));
            c.drawRect(boardLeft, toolbarH, boardLeft + boardWidth, toolbarH + pt, paintGuide);
            c.drawRect(boardLeft, getHeight() - pb, boardLeft + boardWidth, getHeight(), paintGuide);
            paintGuide.setColor(Color.argb(66, 244, 63, 94));
            c.drawRect(boardLeft, toolbarH, boardLeft + pl, getHeight(), paintGuide);
            c.drawRect(boardLeft + boardWidth - pr, toolbarH, boardLeft + boardWidth, getHeight(), paintGuide);
        }

        paintBorder.setStrokeWidth(Math.max(1f, 1f * density));
        paintBorder.setColor(theme.border);
        paintHint.setTextSize(Math.max(9f * spScale, prefs.getFontSizeSp() * 0.42f * spScale));
        paintHint.setColor(theme.hintFg);
        paintGuide.setColor(Color.argb(40, 6, 182, 212));
        paintGuideStroke.setColor(Color.argb(135, 6, 182, 212));
        paintGuideStroke.setStrokeWidth(1f * density);

        for (List<KeyDef> row : rows) {
            for (KeyDef k : row) {
                if (k.type == TYPE_SPACER) continue;

                if (guides) {
                    c.drawRect(k.slot, paintGuide);
                    c.drawRect(k.slot, paintGuideStroke);
                }

                String style3d = prefs.getKey3dStyle();
                boolean is3d = !"flat".equals(style3d);
                boolean isPunctKey = ",".equals(k.label) || ".".equals(k.label);
                boolean isDarkBg = (Color.red(theme.bg) * 299 + Color.green(theme.bg) * 587 + Color.blue(theme.bg) * 114) / 1000 < 128;

                float radius = (!is3d && (k.type == TYPE_SPACE || k.type == TYPE_ENTER))
                        ? k.rect.height() * 0.5f
                        : (is3d && (k.type == TYPE_SPACE || k.type == TYPE_ENTER)
                            ? Math.max(r, 8.5f * density)
                            : (k.isFunc && !isPunctKey ? Math.max(r, 7.5f * density) : Math.max(r, 6.5f * density)));

                boolean isDown = (k == pressedKey);
                c.save();
                if (isDown && "scale".equals(anim)) {
                    c.scale(0.92f, 0.92f, k.rect.centerX(), k.rect.centerY());
                } else if (isDown && "pop".equals(anim)) {
                    c.translate(0, -4 * density);
                    c.scale(1.06f, 1.06f, k.rect.centerX(), k.rect.centerY());
                } else if (isDown && "glow".equals(anim)) {
                    paintFill.setColor(Color.argb(90, Color.red(theme.accent), Color.green(theme.accent), Color.blue(theme.accent)));
                    RectF glowR = new RectF(k.rect);
                    glowR.inset(-3.5f * density, -3.5f * density);
                    c.drawRoundRect(glowR, radius + 3 * density, radius + 3 * density, paintFill);
                }

                int baseColor;
                if (isDown) {
                    baseColor = (k.type == TYPE_ENTER || (k.type == TYPE_SHIFT && shiftState > 0))
                            ? shadeColor(theme.accent, -18) : theme.keyPressed;
                } else if (k.type == TYPE_ENTER) {
                    baseColor = theme.accent;
                } else if (k.type == TYPE_SHIFT && shiftState > 0) {
                    baseColor = theme.accent;
                } else if (isPunctKey) {
                    baseColor = theme.keySurface;
                } else if (k.isFunc) {
                    baseColor = (is3d && !isDarkBg) ? shadeColor(theme.funcBg, -18) : theme.funcBg;
                } else {
                    baseColor = theme.keySurface;
                }

                boolean isLightKey = (Color.red(baseColor) * 299 + Color.green(baseColor) * 587 + Color.blue(baseColor) * 114) / 1000 > 180;

                if (!is3d) {
                    // Samsung / Xperia-style raised 2D: every key pops cleanly off the tray
                    if (isDown) {
                        c.translate(0, 1.2f * density);
                    } else if (shadows) {
                        paintFill.setShader(null);
                        paintFill.setColor(Color.argb(isDarkBg ? 52 : 24, 0, 0, 0));
                        RectF amb2 = new RectF(k.rect.left - 0.5f * density, k.rect.top + 2.6f * density,
                                k.rect.right + 0.5f * density, k.rect.bottom + 3.6f * density);
                        c.drawRoundRect(amb2, radius + 0.5f * density, radius + 0.5f * density, paintFill);
                        paintFill.setColor(shadeColor(baseColor, isDarkBg ? -24 : -42));
                        RectF edge = new RectF(k.rect.left, k.rect.top + 1.8f * density,
                                k.rect.right, k.rect.bottom + 1.8f * density);
                        c.drawRoundRect(edge, radius, radius, paintFill);
                    }
                    paintFill.setShader(null);
                    paintFill.setColor(baseColor);
                    c.drawRoundRect(k.rect, radius, radius, paintFill);
                    if (!isDown) {
                        paintBorder.setColor(Color.argb(isDarkBg ? 38 : 130, 255, 255, 255));
                        RectF topRim = new RectF(k.rect.left + 0.6f * density, k.rect.top + 0.6f * density,
                                k.rect.right - 0.6f * density, k.rect.bottom - 0.6f * density);
                        c.drawRoundRect(topRim, radius, radius, paintBorder);
                        paintBorder.setColor(theme.border);
                    }
                    if (borders && k.type != TYPE_ENTER && !(k.type == TYPE_SHIFT && shiftState > 0)) {
                        paintBorder.setColor(isDarkBg ? Color.argb(44, 255, 255, 255) : Color.argb(26, 15, 23, 42));
                        c.drawRoundRect(k.rect, radius, radius, paintBorder);
                        paintBorder.setColor(theme.border);
                    }
                } else {
                    float drawR = radius;
                    if ("glass".equals(style3d)) drawR = Math.max(radius, 9.5f * density);
                    else if ("mech".equals(style3d)) drawR = Math.min(radius, 5.5f * density);
                    else if ("neu".equals(style3d)) drawR = Math.max(radius, 8.5f * density);

                    if ("neu".equals(style3d)) {
                        if (isDown) {
                            c.translate(0, 1.0f * density);
                            paintFill.setShader(null);
                            paintFill.setColor(shadeColor(baseColor, -14));
                            c.drawRoundRect(k.rect, drawR, drawR, paintFill);
                            paintBorder.setColor(Color.argb(65, 0, 0, 0));
                            c.drawRoundRect(k.rect, drawR, drawR, paintBorder);
                            paintBorder.setColor(theme.border);
                        } else {
                            paintFill.setShader(null);
                            paintFill.setColor(Color.argb(isDarkBg ? 36 : 165, 255, 255, 255));
                            RectF hl = new RectF(k.rect.left - 1.8f * density, k.rect.top - 1.8f * density,
                                    k.rect.right - 0.6f * density, k.rect.bottom - 0.6f * density);
                            c.drawRoundRect(hl, drawR, drawR, paintFill);
                            paintFill.setColor(Color.argb(isDarkBg ? 88 : 56, 0, 0, 0));
                            RectF sh = new RectF(k.rect.left + 1.5f * density, k.rect.top + 2.2f * density,
                                    k.rect.right + 2.4f * density, k.rect.bottom + 3.0f * density);
                            c.drawRoundRect(sh, drawR, drawR, paintFill);
                            paintFill.setColor(baseColor);
                            c.drawRoundRect(k.rect, drawR, drawR, paintFill);
                            paintFill.setShader(new LinearGradient(k.rect.left, k.rect.top, k.rect.right, k.rect.bottom,
                                    Color.argb(isLightKey ? 52 : 32, 255, 255, 255),
                                    Color.argb(isLightKey ? 0 : 20, 0, 0, 0), Shader.TileMode.CLAMP));
                            c.drawRoundRect(k.rect, drawR, drawR, paintFill);
                            paintFill.setShader(null);
                        }
                    } else {
                        float lipH = "mech".equals(style3d) ? 3.9f * density : 3.1f * density;
                        float pressDrop = "mech".equals(style3d) ? 2.8f * density : 2.2f * density;
                        float shDrop = "mech".equals(style3d) ? 5.4f * density : 4.6f * density;
                        int lipDelta = isLightKey ? ("mech".equals(style3d) ? -58 : -46) : ("mech".equals(style3d) ? -58 : -44);

                        if (isDown) {
                            c.translate(0, pressDrop);
                            if ("glass".equals(style3d)) {
                                c.scale(0.97f, 0.97f, k.rect.centerX(), k.rect.centerY());
                            }
                            lipH = 0.8f * density;
                        } else {
                            // Soft 2-layer diffused ambient drop shadow matching HD HTML preview
                            paintFill.setShader(null);
                            paintFill.setColor(Color.argb(isDarkBg ? 54 : 26, 0, 0, 0));
                            RectF shOuter = new RectF(k.rect.left - 0.8f * density, k.rect.top + shDrop,
                                    k.rect.right + 0.8f * density, k.rect.bottom + shDrop + 1.4f * density);
                            c.drawRoundRect(shOuter, drawR + 0.8f * density, drawR + 0.8f * density, paintFill);
                            paintFill.setColor(Color.argb(isDarkBg ? 76 : 46, 0, 0, 0));
                            RectF shInner = new RectF(k.rect.left, k.rect.top + lipH + 1.0f * density,
                                    k.rect.right, k.rect.bottom + lipH + 1.5f * density);
                            c.drawRoundRect(shInner, drawR, drawR, paintFill);
                        }

                        // Extruded 3D side/bottom lip (clean cool-silver on white keys, deep skirt on dark keys)
                        paintFill.setShader(null);
                        paintFill.setColor(shadeColor(baseColor, lipDelta));
                        RectF lip = new RectF(k.rect.left, k.rect.top + lipH, k.rect.right, k.rect.bottom + lipH);
                        c.drawRoundRect(lip, drawR, drawR, paintFill);

                        // Pure bright keycap face (never muddy grey!)
                        paintFill.setColor(baseColor);
                        c.drawRoundRect(k.rect, drawR, drawR, paintFill);

                        // Crisp top specular sheen (fades to transparent so light keys stay pure HD white)
                        int topAlpha = "glass".equals(style3d) ? 95 : ("sculpted".equals(style3d) ? 52 : 42);
                        int botAlpha = isLightKey ? 0 : ("glass".equals(style3d) ? 14 : 22);
                        paintFill.setShader(new LinearGradient(0, k.rect.top, 0, k.rect.bottom,
                                Color.argb(topAlpha, 255, 255, 255),
                                Color.argb(botAlpha, 0, 0, 0),
                                Shader.TileMode.CLAMP));
                        c.drawRoundRect(k.rect, drawR, drawR, paintFill);
                        paintFill.setShader(null);

                        // Puffy Glass glossy specular cushion pill
                        if ("glass".equals(style3d) && !isDown) {
                            float padX = k.rect.width() * 0.14f;
                            RectF gloss = new RectF(k.rect.left + padX, k.rect.top + 1.5f * density,
                                    k.rect.right - padX, k.rect.top + k.rect.height() * 0.38f);
                            paintFill.setShader(new LinearGradient(0, gloss.top, 0, gloss.bottom,
                                    Color.argb(isLightKey ? 150 : 95, 255, 255, 255),
                                    Color.argb(0, 255, 255, 255),
                                    Shader.TileMode.CLAMP));
                            c.drawRoundRect(gloss, gloss.height() * 0.5f, gloss.height() * 0.5f, paintFill);
                            paintFill.setShader(null);
                        }

                        // Crisp top/inner rim highlight on all 3D keycaps
                        paintBorder.setColor(Color.argb(isLightKey ? 165 : 68, 255, 255, 255));
                        RectF innerRim = new RectF(k.rect.left + 0.7f * density, k.rect.top + 0.7f * density,
                                k.rect.right - 0.7f * density, k.rect.bottom - 0.7f * density);
                        c.drawRoundRect(innerRim, Math.max(2f, drawR - 0.8f * density), Math.max(2f, drawR - 0.8f * density), paintBorder);
                        paintBorder.setColor(theme.border);

                        // Ultra-subtle hairline edge instead of dark dingy border
                        if (borders && k.type != TYPE_ENTER && !(k.type == TYPE_SHIFT && shiftState > 0) && !"mech".equals(style3d)) {
                            paintBorder.setColor(isDarkBg ? Color.argb(38, 255, 255, 255) : Color.argb(20, 15, 23, 42));
                            c.drawRoundRect(k.rect, drawR, drawR, paintBorder);
                            paintBorder.setColor(theme.border);
                        }
                    }
                }

                float cx = k.rect.centerX();
                float cy = k.rect.centerY();

                if (k.type == TYPE_SHIFT) {
                    drawShiftIcon(c, cx, cy, 9f * density, shiftState > 0 ? theme.accentFg : theme.funcFg);
                } else if (k.type == TYPE_BACKSPACE) {
                    drawVectorIcon(c, "backspace", cx, cy, 9.5f * density, theme.funcFg);
                } else if (k.type == TYPE_EMOJI_KEY) {
                    drawVectorIcon(c, "emoji", cx, cy, 9f * density, theme.funcFg);
                } else if (k.type == TYPE_ENTER) {
                    drawEnterIcon(c, cx, cy, 9.5f * density, theme.accentFg);
                } else {
                    float fs = prefs.getFontSizeSp() * spScale;
                    if (k.type == TYPE_SPACE) {
                        paintText.setTextSize(Math.max(11f * spScale, fs * 0.56f));
                        paintText.setTypeface(Typeface.DEFAULT);
                        paintText.setColor(theme.hintFg);
                    } else if (k.type == TYPE_MODE) {
                        paintText.setTextSize(Math.max(12f * spScale, fs * 0.64f));
                        paintText.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                        paintText.setColor(theme.funcFg);
                    } else {
                        boolean isUpper = k.label != null && k.label.length() == 1 && Character.isUpperCase(k.label.charAt(0));
                        paintText.setTextSize((isUpper ? prefs.getCapFontSizeSp() : prefs.getLowerFontSizeSp()) * spScale);
                        paintText.setTypeface(Typeface.DEFAULT);
                        paintText.setColor(isPunctKey ? theme.keyFg : (k.isFunc ? theme.funcFg : theme.keyFg));
                    }
                    float ty = cy - (paintText.descent() + paintText.ascent()) * 0.5f;
                    c.drawText(k.label, cx, ty, paintText);

                    if (k.hint != null) {
                        c.drawText(k.hint, k.rect.right - 4 * density, k.rect.top + 11 * density, paintHint);
                    }
                }
                c.restore();
            }
        }
    }

    private void drawTypingEffects(Canvas c) {
        long now = System.currentTimeMillis();
        // Persistent key glow / pop / scale ring overlays (visible even on ultra-fast 20ms taps in real IME!)
        Iterator<KeyAnim> kit = keyAnims.iterator();
        while (kit.hasNext()) {
            KeyAnim ka = kit.next();
            float p = (now - ka.start) / 210f;
            if (p >= 1f) { kit.remove(); continue; }
            float inv = 1f - p;
            if ("glow".equals(ka.mode)) {
                paintFill.setColor(theme.accent);
                paintFill.setAlpha((int) (inv * 125));
                RectF gr = new RectF(ka.rect);
                float spread = (2f + p * 6f) * density;
                gr.inset(-spread, -spread);
                c.drawRoundRect(gr, ka.radius + spread * 0.5f, ka.radius + spread * 0.5f, paintFill);
                paintFill.setAlpha(255);
            } else if ("pop".equals(ka.mode)) {
                paintBorder.setColor(theme.accent);
                paintBorder.setStrokeWidth((1.5f + inv * 2.5f) * density);
                paintBorder.setAlpha((int) (inv * 200));
                RectF pr = new RectF(ka.rect);
                float exp = p * 5.5f * density;
                pr.inset(-exp, -exp);
                c.drawRoundRect(pr, ka.radius + exp * 0.4f, ka.radius + exp * 0.4f, paintBorder);
                paintBorder.setAlpha(255);
            } else if ("scale".equals(ka.mode)) {
                paintFill.setColor(theme.accent);
                paintFill.setAlpha((int) (inv * 65));
                c.drawRoundRect(ka.rect, ka.radius, ka.radius, paintFill);
                paintFill.setAlpha(255);
            }
        }
        // Ripples
        Iterator<RippleAnim> rit = ripples.iterator();
        while (rit.hasNext()) {
            RippleAnim rp = rit.next();
            float p = (now - rp.start) / 280f;
            if (p >= 1f) { rit.remove(); continue; }
            c.save();
            c.clipRect(rp.clip);
            paintFill.setColor(rp.color);
            paintFill.setAlpha((int) ((1f - p) * 115));
            c.drawCircle(rp.cx, rp.cy, rp.maxR * (0.3f + 0.9f * p), paintFill);
            paintFill.setAlpha(255);
            c.restore();
        }
        // Confetti particles
        Iterator<Particle> pit = particles.iterator();
        while (pit.hasNext()) {
            Particle pt = pit.next();
            float p = (now - pt.start) / 420f;
            if (p >= 1f) { pit.remove(); continue; }
            float x = pt.x + pt.vx * p * 34f * density;
            float y = pt.y + pt.vy * p * 38f * density + 16f * density * p * p;
            paintFill.setColor(pt.color);
            paintFill.setAlpha((int) ((1f - p) * 235));
            c.drawCircle(x, y, pt.r * (1f - 0.35f * p), paintFill);
            paintFill.setAlpha(255);
        }
    }

    private void triggerTypingAnimation(KeyDef k, float x, float y) {
        String anim = prefs.getAnimation();
        if ("none".equals(anim)) return;
        float r = (k.type == TYPE_SPACE || k.type == TYPE_ENTER) ? k.rect.height() * 0.5f : prefs.getCornerRadiusDp() * density;
        if ("ripple".equals(anim)) {
            ripples.add(new RippleAnim(x, y, Math.max(k.rect.width(), k.rect.height()), k.rect, theme.accent));
        } else if ("confetti".equals(anim)) {
            int[] cols = {theme.accent, Color.parseColor("#F59E0B"), Color.parseColor("#EC4899"), Color.parseColor("#10B981"), Color.parseColor("#8B5CF6")};
            for (int i = 0; i < 8; i++) {
                double a = rng.nextDouble() * Math.PI * 2;
                float spd = 0.5f + rng.nextFloat();
                particles.add(new Particle(k.rect.centerX(), k.rect.centerY(),
                        (float) Math.cos(a) * spd, (float) Math.sin(a) * spd - 0.6f,
                        (2.2f + rng.nextFloat() * 2.2f) * density, cols[rng.nextInt(cols.length)]));
            }
        } else {
            keyAnims.add(new KeyAnim(k.rect, r, anim));
        }
        postInvalidateOnAnimation();
    }

    private void drawActivePanel(Canvas c) {
        paintText.setTextSize(12.5f * spScale);
        paintText.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        if (activePanel == PANEL_THEMES) {
            paintText.setTextAlign(Paint.Align.LEFT);
            paintText.setColor(theme.hintFg);
            float ty = toolbarH + 6 * density + 16 * density - (paintText.descent() + paintText.ascent()) * 0.5f;
            c.drawText("Swipe row →  (" + ThemeCatalog.ALL.size() + " Themes)", boardLeft + 12 * density, ty, paintText);
            paintText.setTextAlign(Paint.Align.CENTER);
        }

        for (KeyDef h : panelHeaderBtns) {
            paintFill.setColor(h.isFunc ? theme.accentSoft : theme.funcBg);
            c.drawRoundRect(h.rect, 999f, 999f, paintFill);
            paintText.setColor(h.isFunc ? theme.accent : theme.funcFg);
            float ty = h.rect.centerY() - (paintText.descent() + paintText.ascent()) * 0.5f;
            c.drawText(h.label, h.rect.centerX(), ty, paintText);
        }

        if (activePanel == PANEL_EMOJI) {
            boolean isBig = (emojiCat == WordEngine.BIG_EMOJI_CAT);
            float clipTop = toolbarH + 42 * density;
            float clipBottom = getHeight() - getEffectiveBottomPadPx() - 2 * density;
            c.save();
            c.clipRect(boardLeft + 6 * density, clipTop, boardLeft + boardWidth - 6 * density, clipBottom);
            paintText.setTextSize((isBig ? 34f : 21f) * spScale);
            paintText.setTypeface(Typeface.DEFAULT);
            for (int idx = 0; idx < panelCells.size(); idx++) {
                KeyDef k = panelCells.get(idx);
                if (k.rect.bottom < clipTop || k.rect.top > clipBottom) continue;
                boolean isPressed = (k == pressedKey);
                if (isPressed) {
                    paintFill.setColor(theme.keyPressed);
                    c.drawRoundRect(k.rect, (isBig ? 14 : 8) * density, (isBig ? 14 : 8) * density, paintFill);
                }
                if (isBig && k.target != null && k.target.startsWith("noto:")) {
                    int sep = k.target.indexOf('|');
                    String cp = sep > 5 ? k.target.substring(5, sep) : k.target.substring(5);
                    android.graphics.drawable.Drawable d = NotoEmojiStore.getOrLoadPreview(
                            getContext(), cp, () -> postInvalidateOnAnimation());
                    if (d != null) {
                        int sz = (int) Math.min(k.rect.width() - 8 * density, k.rect.height() - 6 * density);
                        if (isPressed) sz = (int) (sz * 1.1f);
                        int l = (int) (k.rect.centerX() - sz * 0.5f);
                        int t = (int) (k.rect.centerY() - sz * 0.5f);
                        d.setBounds(l, t, l + sz, t + sz);
                        d.draw(c);
                        continue;
                    }
                }
                float ty = k.rect.centerY() - (paintText.descent() + paintText.ascent()) * 0.5f;
                c.drawText(k.label, k.rect.centerX(), ty, paintText);
            }
            c.restore();
        } else if (activePanel == PANEL_CLIPBOARD) {
            if (panelCells.isEmpty()) {
                paintText.setTextSize(13f * spScale);
                paintText.setColor(theme.hintFg);
                c.drawText("Clipboard empty — copy any text to save it here",
                        boardLeft + boardWidth * 0.5f, getHeight() * 0.55f, paintText);
                return;
            }
            paintText.setTextSize(11.5f * spScale);
            paintText.setTypeface(Typeface.DEFAULT);
            paintBorder.setColor(theme.border);
            paintBorder.setStrokeWidth(1f * density);
            for (KeyDef k : panelCells) {
                paintFill.setColor(k == pressedKey ? theme.keyPressed : theme.keySurface);
                c.drawRoundRect(k.rect, 10 * density, 10 * density, paintFill);
                c.drawRoundRect(k.rect, 10 * density, 10 * density, paintBorder);
                paintText.setColor(theme.keyFg);
                float ty = k.rect.centerY() - (paintText.descent() + paintText.ascent()) * 0.5f;
                c.drawText(k.label, k.rect.centerX(), ty, paintText);
            }
        } else if (activePanel == PANEL_THEMES) {
            c.save();
            c.clipRect(boardLeft + 6 * density, toolbarH + 40 * density,
                    boardLeft + boardWidth - 6 * density, getHeight() - getEffectiveBottomPadPx());
            for (KeyDef k : panelCells) {
                if (k.rect.right < boardLeft || k.rect.left > boardLeft + boardWidth) continue;
                String tid = k.target.substring("settheme:".length());
                ThemeCatalog.Theme t = ThemeCatalog.byId(tid);

                paintFill.setColor(t.bg);
                c.drawRoundRect(k.rect, 12 * density, 12 * density, paintFill);
                paintBorder.setColor(k.isFunc ? t.accent : theme.border);
                paintBorder.setStrokeWidth((k.isFunc ? 2.5f : 1f) * density);
                c.drawRoundRect(k.rect, 12 * density, 12 * density, paintBorder);

                // Dual color swatch dots
                paintFill.setColor(t.keySurface);
                c.drawCircle(k.rect.left + 14 * density, k.rect.centerY(), 7 * density, paintFill);
                paintFill.setColor(t.accent);
                c.drawCircle(k.rect.left + 21 * density, k.rect.centerY(), 5.5f * density, paintFill);

                // Full readable theme name (no truncation!)
                paintText.setTextAlign(Paint.Align.LEFT);
                paintText.setTextSize(11.5f * spScale);
                paintText.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                paintText.setColor(t.keyFg);
                c.drawText(t.name, k.rect.left + 32 * density, k.rect.centerY() - 2 * density, paintText);

                paintText.setTextSize(9.5f * spScale);
                paintText.setTypeface(Typeface.DEFAULT);
                paintText.setColor(t.hintFg);
                c.drawText(k.isFunc ? "Active" : t.group, k.rect.left + 32 * density, k.rect.centerY() + 11 * density, paintText);
            }
            paintText.setTextAlign(Paint.Align.CENTER);
            c.restore();
        }
    }

    private void drawGlideTrail(Canvas c) {
        if (!glideActive || glidePoints.size() < 2) return;
        paintGlide.setColor(theme.accent);
        for (int i = 1; i < glidePoints.size(); i++) {
            float t = i / (float) glidePoints.size();
            paintGlide.setStrokeWidth(Math.max(2f, t * 9f * density));
            paintGlide.setAlpha((int) (t * 170));
            PointF p0 = glidePoints.get(i - 1);
            PointF p1 = glidePoints.get(i);
            c.drawLine(p0.x, p0.y, p1.x, p1.y, paintGlide);
        }
        paintGlide.setAlpha(255);
    }

    private void drawResizeOverlay(Canvas c) {
        float l = boardLeft + 3 * density;
        float t = 3 * density;
        float r = boardLeft + boardWidth - 3 * density;
        float b = getHeight() - getEffectiveBottomPadPx() - 3 * density;

        paintFill.setColor(Color.argb(40, 0, 0, 0));
        c.drawRect(boardLeft, 0, boardLeft + boardWidth, getHeight(), paintFill);

        paintBorder.setColor(theme.accent);
        paintBorder.setStrokeWidth(3f * density);
        c.drawRoundRect(new RectF(l, t, r, b), 14 * density, 14 * density, paintBorder);

        paintFill.setColor(theme.accent);
        float hw = 44 * density, hh = 12 * density;
        c.drawRoundRect(new RectF((l + r - hw) / 2, t, (l + r + hw) / 2, t + hh), 999f, 999f, paintFill);
        c.drawRoundRect(new RectF((l + r - hw) / 2, b - hh, (l + r + hw) / 2, b), 999f, 999f, paintFill);
        c.drawRoundRect(new RectF(l, (t + b - hw) / 2, l + hh, (t + b + hw) / 2), 999f, 999f, paintFill);
        c.drawRoundRect(new RectF(r - hh, (t + b - hw) / 2, r, (t + b + hw) / 2), 999f, 999f, paintFill);

        float cx = (l + r) * 0.5f;
        float cy = (t + b) * 0.5f;
        RectF pill = new RectF(cx - 108 * density, cy - 22 * density, cx + 108 * density, cy + 22 * density);
        paintFill.setColor(theme.popupBg);
        c.drawRoundRect(pill, 999f, 999f, paintFill);

        paintText.setTextSize(12.5f * spScale);
        paintText.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        float ty = cy - (paintText.descent() + paintText.ascent()) * 0.5f;
        paintText.setColor(contrastColor(theme.funcFg, theme.keyFg, theme.popupBg));
        c.drawText("Reset", cx - 68 * density, ty, paintText);
        paintText.setColor(theme.keyFg);
        c.drawText(prefs.getWidthPct() + "% · " + prefs.getKeyHeightDp() + "dp", cx, ty, paintText);
        paintText.setColor(theme.accent);
        c.drawText("Done", cx + 72 * density, ty, paintText);
    }

    private void drawShiftIcon(Canvas c, float cx, float cy, float s, int color) {
        Path p = new Path();
        p.moveTo(cx, cy - s);
        p.lineTo(cx - s, cy + s * 0.1f);
        p.lineTo(cx - s * 0.42f, cy + s * 0.1f);
        p.lineTo(cx - s * 0.42f, cy + s * 0.72f);
        p.lineTo(cx + s * 0.42f, cy + s * 0.72f);
        p.lineTo(cx + s * 0.42f, cy + s * 0.1f);
        p.lineTo(cx + s, cy + s * 0.1f);
        p.close();
        paintIcon.setColor(color);
        if (shiftState > 0) {
            paintIcon.setStyle(Paint.Style.FILL);
            c.drawPath(p, paintIcon);
        } else {
            paintIcon.setStyle(Paint.Style.STROKE);
            paintIcon.setStrokeWidth(1.9f * density);
            c.drawPath(p, paintIcon);
        }
        if (shiftState == 2) {
            paintIcon.setStyle(Paint.Style.FILL);
            c.drawRect(cx - s * 0.55f, cy + s * 0.9f, cx + s * 0.55f, cy + s * 1.15f, paintIcon);
        }
    }

    private void drawEnterIcon(Canvas c, float cx, float cy, float s, int color) {
        paintIcon.setColor(color);
        paintIcon.setStyle(Paint.Style.STROKE);
        paintIcon.setStrokeWidth(2.2f * density);
        if (imeAction == EditorInfo.IME_ACTION_SEARCH) {
            c.drawCircle(cx - s * 0.15f, cy - s * 0.15f, s * 0.55f, paintIcon);
            c.drawLine(cx + s * 0.28f, cy + s * 0.28f, cx + s * 0.8f, cy + s * 0.8f, paintIcon);
        } else if (imeAction == EditorInfo.IME_ACTION_SEND) {
            Path p = new Path();
            p.moveTo(cx - s * 0.75f, cy - s * 0.65f);
            p.lineTo(cx + s * 0.8f, cy);
            p.lineTo(cx - s * 0.75f, cy + s * 0.65f);
            p.lineTo(cx - s * 0.35f, cy);
            p.close();
            paintIcon.setStyle(Paint.Style.FILL);
            c.drawPath(p, paintIcon);
        } else {
            Path p = new Path();
            p.moveTo(cx + s * 0.7f, cy - s * 0.5f);
            p.lineTo(cx + s * 0.7f, cy + s * 0.25f);
            p.lineTo(cx - s * 0.65f, cy + s * 0.25f);
            c.drawPath(p, paintIcon);
            c.drawLine(cx - s * 0.65f, cy + s * 0.25f, cx - s * 0.2f, cy - s * 0.2f, paintIcon);
            c.drawLine(cx - s * 0.65f, cy + s * 0.25f, cx - s * 0.2f, cy + s * 0.7f, paintIcon);
        }
    }

    private void drawVectorIcon(Canvas c, String name, float cx, float cy, float s, int color) {
        paintIcon.setColor(color);
        paintIcon.setStyle(Paint.Style.STROKE);
        paintIcon.setStrokeWidth(1.8f * density);
        switch (name) {
            case "themes":
                c.drawCircle(cx, cy, s * 0.9f, paintIcon);
                paintIcon.setStyle(Paint.Style.FILL);
                c.drawCircle(cx - s * 0.35f, cy - s * 0.2f, 1.5f * density, paintIcon);
                c.drawCircle(cx + s * 0.25f, cy - s * 0.35f, 1.5f * density, paintIcon);
                c.drawCircle(cx + s * 0.35f, cy + s * 0.2f, 1.5f * density, paintIcon);
                break;
            case "emoji":
                c.drawCircle(cx, cy, s * 0.9f, paintIcon);
                paintIcon.setStyle(Paint.Style.FILL);
                c.drawCircle(cx - s * 0.32f, cy - s * 0.22f, 1.2f * density, paintIcon);
                c.drawCircle(cx + s * 0.32f, cy - s * 0.22f, 1.2f * density, paintIcon);
                paintIcon.setStyle(Paint.Style.STROKE);
                c.drawArc(new RectF(cx - s * 0.45f, cy - s * 0.15f, cx + s * 0.45f, cy + s * 0.5f), 15, 150, false, paintIcon);
                break;
            case "clip":
                c.drawRoundRect(new RectF(cx - s * 0.65f, cy - s * 0.75f, cx + s * 0.65f, cy + s * 0.85f), 2.5f * density, 2.5f * density, paintIcon);
                c.drawRoundRect(new RectF(cx - s * 0.3f, cy - s * 0.95f, cx + s * 0.3f, cy - s * 0.58f), 1.5f * density, 1.5f * density, paintIcon);
                break;
            case "dock":
                c.drawRoundRect(new RectF(cx - s * 0.85f, cy - s * 0.65f, cx + s * 0.85f, cy + s * 0.65f), 2.5f * density, 2.5f * density, paintIcon);
                c.drawLine(cx, cy - s * 0.65f, cx, cy + s * 0.65f, paintIcon);
                break;
            case "resize":
                c.drawLine(cx - s * 0.75f, cy - s * 0.75f, cx + s * 0.75f, cy + s * 0.75f, paintIcon);
                c.drawLine(cx - s * 0.75f, cy - s * 0.75f, cx - s * 0.25f, cy - s * 0.75f, paintIcon);
                c.drawLine(cx - s * 0.75f, cy - s * 0.75f, cx - s * 0.75f, cy - s * 0.25f, paintIcon);
                c.drawLine(cx + s * 0.75f, cy + s * 0.75f, cx + s * 0.25f, cy + s * 0.75f, paintIcon);
                c.drawLine(cx + s * 0.75f, cy + s * 0.75f, cx + s * 0.75f, cy + s * 0.25f, paintIcon);
                break;
            case "vlang": {
                // Monochrome rounded initials badge matching the other toolbar icons (EN, HI, HL, US, ES, TR)
                String code = getVoiceLangInitials();
                paintIcon.setStyle(Paint.Style.STROKE);
                paintIcon.setStrokeWidth(1.5f * density);
                c.drawRoundRect(new RectF(cx - s * 1.15f, cy - s * 0.78f, cx + s * 1.15f, cy + s * 0.78f),
                        3.5f * density, 3.5f * density, paintIcon);
                paintText.setColor(color);
                paintText.setTextSize(9.2f * spScale);
                paintText.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                paintText.setTextAlign(Paint.Align.CENTER);
                float ty = cy - (paintText.descent() + paintText.ascent()) * 0.5f;
                c.drawText(code, cx, ty, paintText);
                break;
            }
            case "settings":
                c.drawCircle(cx, cy, s * 0.42f, paintIcon);
                for (int i = 0; i < 6; i++) {
                    double a = i * Math.PI / 3.0;
                    c.drawLine(cx + (float) Math.cos(a) * s * 0.55f, cy + (float) Math.sin(a) * s * 0.55f,
                            cx + (float) Math.cos(a) * s * 0.88f, cy + (float) Math.sin(a) * s * 0.88f, paintIcon);
                }
                break;
            case "mic":
                c.drawRoundRect(new RectF(cx - s * 0.32f, cy - s * 0.85f, cx + s * 0.32f, cy + s * 0.12f), s * 0.32f, s * 0.32f, paintIcon);
                c.drawArc(new RectF(cx - s * 0.65f, cy - s * 0.4f, cx + s * 0.65f, cy + s * 0.48f), 0, 180, false, paintIcon);
                c.drawLine(cx, cy + s * 0.48f, cx, cy + s * 0.88f, paintIcon);
                c.drawLine(cx - s * 0.32f, cy + s * 0.88f, cx + s * 0.32f, cy + s * 0.88f, paintIcon);
                break;
            case "chevron_right":
                c.drawLine(cx - s * 0.3f, cy - s * 0.6f, cx + s * 0.3f, cy, paintIcon);
                c.drawLine(cx + s * 0.3f, cy, cx - s * 0.3f, cy + s * 0.6f, paintIcon);
                break;
            case "backspace":
                Path p = new Path();
                p.moveTo(cx + s * 0.9f, cy - s * 0.65f);
                p.lineTo(cx - s * 0.45f, cy - s * 0.65f);
                p.lineTo(cx - s * 0.95f, cy);
                p.lineTo(cx - s * 0.45f, cy + s * 0.65f);
                p.lineTo(cx + s * 0.9f, cy + s * 0.65f);
                p.close();
                c.drawPath(p, paintIcon);
                c.drawLine(cx - s * 0.1f, cy - s * 0.25f, cx + s * 0.45f, cy + s * 0.25f, paintIcon);
                c.drawLine(cx + s * 0.45f, cy - s * 0.25f, cx - s * 0.1f, cy + s * 0.25f, paintIcon);
                break;
        }
    }

    private KeyDef hitTest(float x, float y) {
        if (y < toolbarH) {
            List<KeyDef> bar = (showSuggestions && activePanel == PANEL_NONE && !suggestions.isEmpty()) ? sugBtns : toolbarBtns;
            for (KeyDef kd : bar) if (kd.slot.contains(x, y)) return kd;
            return null;
        }
        if (activePanel != PANEL_NONE) {
            for (KeyDef h : panelHeaderBtns) if (h.slot.contains(x, y)) return h;
            for (KeyDef c : panelCells) if (c.slot.contains(x, y)) return c;
            return null;
        }
        for (List<KeyDef> row : rows) {
            for (KeyDef k : row) {
                if (k.type != TYPE_SPACER && k.slot.contains(x, y)) return k;
            }
        }
        // Fallback: snap to nearest key inside the same row band so edge/padding taps never drop!
        KeyDef nearest = null;
        float bestDist = Float.MAX_VALUE;
        for (List<KeyDef> row : rows) {
            if (row.isEmpty()) continue;
            float rowTop = Float.MAX_VALUE, rowBottom = Float.MIN_VALUE;
            for (KeyDef k : row) {
                if (k.type == TYPE_SPACER) continue;
                rowTop = Math.min(rowTop, k.slot.top);
                rowBottom = Math.max(rowBottom, k.slot.bottom);
            }
            if (y >= rowTop - 8 * density && y <= rowBottom + 8 * density) {
                for (KeyDef k : row) {
                    if (k.type == TYPE_SPACER) continue;
                    float dx = Math.abs(x - k.rect.centerX());
                    if (dx < bestDist) {
                        bestDist = dx;
                        nearest = k;
                    }
                }
                if (nearest != null) return nearest;
            }
        }
        return null;
    }

    private void showPopup(KeyDef k) {
        if (!prefs.isPopup() || k == null || k.type != TYPE_CHAR || activePanel != PANEL_NONE) return;
        popupKey = k;
        popupReleaseAt = 0L;
        postInvalidateOnAnimation();
    }

    private void hidePopup() {
        if (popupKey != null && popupReleaseAt == 0L) {
            popupReleaseAt = System.currentTimeMillis();
            postInvalidateOnAnimation();
        }
    }

    private void drawPopupBubble(Canvas c) {
        if (!prefs.isPopup() || popupKey == null || activePanel != PANEL_NONE) return;
        float alpha = 1f;
        if (popupReleaseAt > 0L) {
            long elapsed = System.currentTimeMillis() - popupReleaseAt;
            if (elapsed >= 120L) {
                popupKey = null;
                popupReleaseAt = 0L;
                return;
            }
            alpha = 1f - (elapsed / 120f);
        }

        float pw = Math.max(popupKey.rect.width() * 1.32f, 48f * density);
        float ph = Math.max(popupKey.rect.height() * 1.18f, 52f * density);
        float px = popupKey.rect.centerX() - pw * 0.5f;
        float minX = boardLeft + 3f * density;
        float maxX = boardLeft + boardWidth - pw - 3f * density;
        if (maxX >= minX) px = Math.max(minX, Math.min(maxX, px));
        float py = Math.max(2f * density, popupKey.rect.top - ph - 6f * density);
        RectF bubble = new RectF(px, py, px + pw, py + ph);
        float rad = 12f * density;

        // Soft drop shadow
        paintFill.setColor(Color.BLACK);
        paintFill.setAlpha((int) (55 * alpha));
        RectF sh = new RectF(px, py + 3f * density, px + pw, py + ph + 3f * density);
        c.drawRoundRect(sh, rad, rad, paintFill);

        // Elevated borderless bubble surface
        paintFill.setColor(theme.popupBg);
        paintFill.setAlpha((int) (255 * alpha));
        c.drawRoundRect(bubble, rad, rad, paintFill);

        // Bold preview glyph
        boolean isUpper = popupKey.label != null && popupKey.label.length() == 1 && Character.isUpperCase(popupKey.label.charAt(0));
        float baseFs = isUpper ? prefs.getCapFontSizeSp() : prefs.getLowerFontSizeSp();
        paintText.setTextAlign(Paint.Align.CENTER);
        paintText.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        paintText.setTextSize(Math.max(22f * spScale, baseFs * 1.32f * spScale));
        paintText.setColor(theme.keyFg);
        paintText.setAlpha((int) (255 * alpha));
        float ty = bubble.centerY() - (paintText.descent() + paintText.ascent()) * 0.5f;
        c.drawText(popupKey.label, bubble.centerX(), ty, paintText);

        // Restore alphas
        paintFill.setAlpha(255);
        paintText.setAlpha(255);
    }

    private void showAccentPicker(KeyDef k) {
        String base = k.target != null ? k.target.toLowerCase() : k.label.toLowerCase();
        String[] list = WordEngine.ACCENTS.get(base);
        if (list == null || list.length == 0) return;
        try {
            hidePopup();
            accentShown = true;
            LinearLayout strip = new LinearLayout(getContext());
            strip.setOrientation(LinearLayout.HORIZONTAL);
            strip.setPadding((int) (6 * density), (int) (4 * density), (int) (6 * density), (int) (4 * density));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(theme.popupBg);
            bg.setCornerRadius(14 * density);
            strip.setBackground(bg);

            for (String ch : list) {
                final String val = (shiftState > 0 && mode.equals("abc")) ? ch.toUpperCase() : ch;
                TextView tv = new TextView(getContext());
                tv.setText(val);
                tv.setTextSize(20f);
                tv.setTextColor(theme.keyFg);
                tv.setGravity(Gravity.CENTER);
                tv.setPadding((int) (10 * density), (int) (8 * density), (int) (10 * density), (int) (8 * density));
                tv.setOnClickListener(v -> {
                    if (listener != null) listener.onText(val);
                    if (shiftState == 1 && mode.equals("abc")) { shiftState = 0; buildKeys(); }
                    accentWindow.dismiss();
                    accentShown = false;
                    refreshSuggestions();
                    invalidate();
                });
                strip.addView(tv);
            }

            strip.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED);
            int pw = strip.getMeasuredWidth(), ph = strip.getMeasuredHeight();
            int[] loc = new int[2];
            getLocationOnScreen(loc);
            int px = Math.max(8, Math.min(getResources().getDisplayMetrics().widthPixels - pw - 8,
                    Math.round(loc[0] + k.rect.centerX() - pw / 2f)));
            int py = Math.round(loc[1] + k.rect.top - ph - 8 * density);
            accentWindow.setContentView(strip);
            accentWindow.setWidth(pw);
            accentWindow.setHeight(ph);
            accentWindow.showAtLocation(this, Gravity.NO_GRAVITY, px, py);
        } catch (Exception ignored) {}
    }

    private void feedback(boolean isFunc) {
        if (prefs.isHaptic()) {
            int ms = prefs.getHapticMs();
            if (ms > 0 && vibrator != null && vibrator.hasVibrator()) {
                try {
                    vibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
                } catch (Exception e) {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
                }
            } else {
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
            }
        }
        if (prefs.isSound() && audioManager != null) {
            audioManager.playSoundEffect(isFunc ? AudioManager.FX_KEYPRESS_SPACEBAR : AudioManager.FX_KEYPRESS_STANDARD);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        int action = ev.getActionMasked();
        float x = ev.getX();
        float y = ev.getY();

        if (resizeMode) return handleResizeTouch(action, x, y);

        // Tap voice banner to stop listening
        if (voiceListening && action == MotionEvent.ACTION_DOWN && y < toolbarH) {
            if (listener != null) listener.onVoiceTyping();
            return true;
        }

        // Handle horizontal scrolling in Themes row carousel
        if (activePanel == PANEL_THEMES && y > toolbarH + 38 * density) {
            if (action == MotionEvent.ACTION_DOWN) {
                themeDownX = x;
                themeStartScrollX = themeScrollX;
                themeDragging = false;
                pressedKey = hitTest(x, y);
                return true;
            } else if (action == MotionEvent.ACTION_MOVE) {
                float dx = x - themeDownX;
                if (Math.abs(dx) > 8 * density) themeDragging = true;
                themeScrollX = Math.max(0f, Math.min(themeMaxScrollX, themeStartScrollX - dx));
                invalidate();
                return true;
            } else if (action == MotionEvent.ACTION_UP) {
                if (!themeDragging && pressedKey != null) handleKeyUp(pressedKey);
                pressedKey = null;
                themeDragging = false;
                invalidate();
                return true;
            }
        }

        // Handle vertical scrolling in Emoji grid
        if (activePanel == PANEL_EMOJI && y > toolbarH + 40 * density) {
            if (action == MotionEvent.ACTION_DOWN) {
                emojiDownY = y;
                emojiStartScrollY = emojiScrollY;
                emojiDragging = false;
                pressedKey = hitTest(x, y);
                return true;
            } else if (action == MotionEvent.ACTION_MOVE) {
                float dy = y - emojiDownY;
                if (Math.abs(dy) > 8 * density) emojiDragging = true;
                if (emojiDragging) {
                    emojiScrollY = Math.max(0f, Math.min(emojiMaxScrollY, emojiStartScrollY - dy));
                    layoutActivePanel();
                    invalidate();
                }
                return true;
            } else if (action == MotionEvent.ACTION_UP) {
                if (!emojiDragging && pressedKey != null) handleKeyUp(pressedKey);
                pressedKey = null;
                emojiDragging = false;
                invalidate();
                return true;
            } else if (action == MotionEvent.ACTION_CANCEL) {
                pressedKey = null;
                emojiDragging = false;
                invalidate();
                return true;
            }
        }

        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            int pIdx = ev.getActionIndex();
            int pId = ev.getPointerId(pIdx);
            float px = ev.getX(pIdx);
            float py = ev.getY(pIdx);

            // Fast multi-touch typing: track each pointer independently so rapid overlapping
            // keystrokes commit ZERO dropped keys, in the exact order tapped!
            if (action == MotionEvent.ACTION_DOWN) {
                pointerKeys.clear();
            }

            // If an earlier pointer is still holding a key, commit it FIRST on second finger down
            // so single-shift (shiftState == 1) resets to lowercase BEFORE hit-testing the 2nd key!
            if (action == MotionEvent.ACTION_POINTER_DOWN && pressedKey != null) {
                KeyDef prevKey = pressedKey;
                handler.removeCallbacks(repeatBackspace);
                handler.removeCallbacks(accentRunnable);
                handler.removeCallbacks(spaceLangRunnable);
                hidePopup();
                if (!accentShown && !glideUsed && !spaceDragging && !bsSwipedWord
                        && prevKey.type != TYPE_BACKSPACE) {
                    int prevKeyIdx = pointerKeys.indexOfValue(prevKey);
                    if (prevKeyIdx >= 0) pointerKeys.removeAt(prevKeyIdx);
                    handleKeyUp(prevKey);
                }
                pressedKey = null;
                glideActive = false;
                glideUsed = false;
                glidePoints.clear();
                glideKeys.clear();
            }

            KeyDef hit = hitTest(px, py);
            if (hit != null) {
                pressedKey = hit;
                pointerKeys.put(pId, hit);
                spaceDragging = false;
                accentShown = false;
                glideActive = false;
                glideUsed = false;
                bsSwipedWord = false;
                glidePoints.clear();
                glideKeys.clear();

                feedback(hit.isFunc);
                if (activePanel == PANEL_NONE && hit.type != TYPE_TOOLBAR && hit.type != TYPE_SUG) {
                    triggerTypingAnimation(hit, px, py);
                }
                if (hit.type == TYPE_CHAR && activePanel == PANEL_NONE) {
                    showPopup(hit);
                    handler.postDelayed(accentRunnable, prefs.getLongPressMs());
                    if (prefs.isGlide() && mode.equals("abc") && hit.target != null && hit.target.length() == 1
                            && Character.isLetter(hit.target.charAt(0))) {
                        glideActive = true;
                        glidePoints.add(new PointF(px, py));
                        glideKeys.add(hit.target.charAt(0));
                    }
                } else if (hit.type == TYPE_BACKSPACE) {
                    bsDownX = px;
                    if (undoAutoActive && lastAutoOrig != null && lastAutoCorrected != null && listener != null) {
                        int delLen = lastAutoCorrected.length() + (lastAutoSep != null ? lastAutoSep.length() : 0);
                        listener.onReplaceWord(delLen, lastAutoOrig);
                        WordEngine.learnWord(getContext(), lastAutoOrig);
                        undoAutoActive = false;
                        bsSwipedWord = true;
                        refreshSuggestions();
                    } else {
                        undoAutoActive = false;
                        if (listener != null) listener.onBackspace();
                        refreshSuggestions();
                        handler.postDelayed(repeatBackspace, 380);
                    }
                } else if (hit.type == TYPE_SPACE) {
                    spaceLastX = px;
                    handler.postDelayed(spaceLangRunnable, Math.max(450, prefs.getLongPressMs() + 180));
                } else if (hit.type == TYPE_TOOLBAR && "mic".equals(hit.target) && prefs.isMicHoldToSpeak()) {
                    if (listener != null) listener.onVoiceHoldStart();
                }
                invalidate();
            }
            return true;
        } else if (action == MotionEvent.ACTION_MOVE) {
            if (pressedKey != null && pressedKey.type == TYPE_BACKSPACE && prefs.isBackspaceSwipe()) {
                if (bsDownX - x > 38 * density) {
                    bsSwipedWord = true;
                    handler.removeCallbacks(repeatBackspace);
                    if (listener != null) listener.onDeleteWord();
                    bsDownX = x;
                    refreshSuggestions();
                }
                return true;
            }
            if (pressedKey != null && pressedKey.type == TYPE_SPACE) {
                return true;
            }
            if (glideActive) {
                glidePoints.add(new PointF(x, y));
                if (glidePoints.size() > 5) {
                    PointF first = glidePoints.get(0);
                    float dist = (float) Math.hypot(x - first.x, y - first.y);
                    if (dist >= 28f * density) {
                        glideUsed = true;
                        handler.removeCallbacks(accentRunnable);
                        hidePopup();
                    }
                }
                if (glideUsed) {
                    KeyDef over = hitTest(x, y);
                    if (over != null && over.type == TYPE_CHAR && over.target != null && over.target.length() == 1
                            && Character.isLetter(over.target.charAt(0))) {
                        char ch = over.target.charAt(0);
                        if (glideKeys.isEmpty() || glideKeys.get(glideKeys.size() - 1) != ch) glideKeys.add(ch);
                    }
                }
                invalidate();
                return true;
            }
            return true;
        } else if (action == MotionEvent.ACTION_POINTER_UP) {
            int pIdx = ev.getActionIndex();
            int pId = ev.getPointerId(pIdx);
            KeyDef released = pointerKeys.get(pId);
            pointerKeys.remove(pId);
            if (released != null) {
                if (released == pressedKey) {
                    handler.removeCallbacks(repeatBackspace);
                    handler.removeCallbacks(accentRunnable);
                    handler.removeCallbacks(spaceLangRunnable);
                    hidePopup();
                    pressedKey = null;
                }
                if (released.type == TYPE_TOOLBAR && "mic".equals(released.target) && prefs.isMicHoldToSpeak()) {
                    if (listener != null) listener.onVoiceHoldStop();
                } else if (!accentShown && released.type != TYPE_BACKSPACE) {
                    handleKeyUp(released);
                }
                invalidate();
            }
            return true;
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            handler.removeCallbacks(repeatBackspace);
            handler.removeCallbacks(accentRunnable);
            handler.removeCallbacks(spaceLangRunnable);
            hidePopup();

            if (glideActive && glideUsed && glideKeys.size() >= 2) {
                String word = WordEngine.matchGlide(glideKeys);
                if (word != null && listener != null) {
                    String out = shiftState > 0 ? Character.toUpperCase(word.charAt(0)) + word.substring(1) : word;
                    listener.onText(out + " ");
                    if (shiftState == 1) { shiftState = 0; buildKeys(); }
                    refreshSuggestions();
                }
                glideActive = false;
                glideUsed = false;
                glidePoints.clear();
                pressedKey = null;
                pointerKeys.clear();
                invalidate();
                return true;
            }

            glideActive = false;
            glidePoints.clear();
            int pIdx = ev.getActionIndex();
            int pId = ev.getPointerId(pIdx);
            KeyDef released = pointerKeys.get(pId);
            if (released == null) released = pressedKey;
            pressedKey = null;
            pointerKeys.clear();
            if (released != null && released.type == TYPE_TOOLBAR && "mic".equals(released.target) && prefs.isMicHoldToSpeak()) {
                if (listener != null) listener.onVoiceHoldStop();
            } else if (action == MotionEvent.ACTION_UP && released != null && !accentShown) {
                handleKeyUp(released);
            }
            invalidate();
            return true;
        }
        return super.onTouchEvent(ev);
    }

    private boolean handleResizeTouch(int action, float x, float y) {
        float l = boardLeft + 3 * density;
        float r = boardLeft + boardWidth - 3 * density;
        float cx = (l + r) * 0.5f;
        float cy = (getHeight() - getEffectiveBottomPadPx()) * 0.5f;

        if (action == MotionEvent.ACTION_DOWN) {
            resizeStartX = x; resizeStartY = y;
            resizeStartH = prefs.getKeyHeightDp();
            resizeStartW = prefs.getWidthPct();

            if (Math.abs(y - cy) < 28 * density && Math.abs(x - cx) < 115 * density) {
                if (x < cx - 35 * density) {
                    prefs.setWidthPct(100);
                    prefs.setKeyHeightDp(46);
                    prefs.setDock("center");
                    reload();
                    if (listener != null) listener.onPrefsChanged();
                } else if (x > cx + 35 * density) {
                    resizeMode = false;
                    invalidate();
                }
                resizeHandle = null;
                return true;
            }
            if (y < 32 * density) resizeHandle = "top";
            else if (y > getHeight() - getEffectiveBottomPadPx() - 32 * density) resizeHandle = "bottom";
            else if (x < boardLeft + 34 * density) resizeHandle = "left";
            else if (x > boardLeft + boardWidth - 34 * density) resizeHandle = "right";
            else resizeHandle = null;
            return true;
        } else if (action == MotionEvent.ACTION_MOVE && resizeHandle != null) {
            if ("top".equals(resizeHandle) || "bottom".equals(resizeHandle)) {
                float dy = (y - resizeStartY) / density;
                int delta = Math.round(("bottom".equals(resizeHandle) ? dy : -dy) * 0.28f);
                prefs.setKeyHeightDp(resizeStartH + delta);
            } else {
                float dx = (x - resizeStartX) / Math.max(1f, getWidth());
                int delta = Math.round(("right".equals(resizeHandle) ? dx : -dx) * 140f);
                prefs.setWidthPct(resizeStartW + delta);
            }
            reload();
            if (listener != null) listener.onPrefsChanged();
            return true;
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            resizeHandle = null;
            return true;
        }
        return true;
    }

    private void handleKeyUp(KeyDef k) {
        if (k.type == TYPE_SUG) {
            if ("back".equals(k.target)) {
                showSuggestions = false;
            } else {
                int idx = Integer.parseInt(k.target);
                if (idx < suggestions.size() && !suggestions.get(idx).isEmpty() && listener != null) {
                    String sug = suggestions.get(idx);
                    listener.onReplaceWord(lastSugWord.length(), prefs.isSugAutoSpace() ? sug + " " : sug);
                    showSuggestions = false;
                }
            }
            return;
        }
        if (k.type == TYPE_CHAR) {
            String out = k.label;
            if (activePanel == PANEL_NONE && mode.equals("abc") && shiftState == 0
                    && out != null && out.length() == 1 && out.charAt(0) >= 'A' && out.charAt(0) <= 'Z') {
                out = out.toLowerCase();
            }
            boolean isPunctCommit = activePanel == PANEL_NONE && mode.equals("abc")
                    && (".".equals(out) || ",".equals(out) || "!".equals(out) || "?".equals(out) || ";".equals(out) || ":".equals(out));
            if (k.target != null && k.target.startsWith("noto:")) {
                int sep = k.target.indexOf('|');
                String cp = sep > 5 ? k.target.substring(5, sep) : k.target.substring(5);
                String fallback = sep > 5 ? k.target.substring(sep + 1) : out;
                if (listener != null) listener.onSendAnimatedEmoji(cp, fallback);
                return;
            }
            if (k.target != null && k.target.startsWith("emoji:")) out = k.target.substring(6);
            else if (k.target != null && k.target.startsWith("clip:")) { out = k.target.substring(5); activePanel = PANEL_NONE; }
            else if (prefs.isAutoSpace() && activePanel == PANEL_NONE && !mode.equals("numpad")
                    && (out.equals(",") || out.equals("!") || out.equals("?") || out.equals(";") || out.equals(":"))) {
                out = out + " ";
            }
            if (isPunctCommit && prefs.isAutoCorrect() && listener != null) {
                String cw = listener.getCurrentWord();
                String fix = WordEngine.getAutoCorrect(cw);
                if (fix != null && !fix.equals(cw)) {
                    listener.onReplaceWord(cw.length(), fix + out);
                    lastAutoOrig = cw;
                    lastAutoCorrected = fix;
                    lastAutoSep = out;
                    undoAutoActive = true;
                } else {
                    undoAutoActive = false;
                    if (cw != null && cw.length() >= 2) WordEngine.learnWord(getContext(), cw);
                    listener.onText(out);
                }
            } else {
                undoAutoActive = false;
                if (listener != null) listener.onText(out);
            }
            if (activePanel == PANEL_NONE && shiftState == 1 && mode.equals("abc") && out.length() == 1 && Character.isLetter(out.charAt(0))) {
                shiftState = 0;
                buildKeys();
            } else if (prefs.isAutoCap() && (".".equals(out.trim()) || "!".equals(out.trim()) || "?".equals(out.trim()))) {
                shiftState = 1;
                buildKeys();
            }
            refreshSuggestions();
        } else if (k.type == TYPE_SHIFT) {
            undoAutoActive = false;
            long now = System.currentTimeMillis();
            if (now - lastShiftTap < 330 && shiftState == 1) shiftState = 2;
            else shiftState = (shiftState == 0) ? 1 : 0;
            lastShiftTap = now;
            buildKeys();
        } else if (k.type == TYPE_MODE) {
            undoAutoActive = false;
            mode = k.target;
            buildKeys();
        } else if (k.type == TYPE_EMOJI_KEY) {
            undoAutoActive = false;
            activePanel = (activePanel == PANEL_EMOJI) ? PANEL_NONE : PANEL_EMOJI;
        } else if (k.type == TYPE_SPACE) {
            if (!spaceDragging) {
                long now = System.currentTimeMillis();
                if (prefs.isDoubleSpace() && now - lastSpaceTap < 340) {
                    undoAutoActive = false;
                    if (listener != null) { listener.onBackspace(); listener.onText(". "); }
                    if (prefs.isAutoCap()) { shiftState = 1; buildKeys(); }
                } else if (prefs.isAutoCorrect() && mode.equals("abc") && activePanel == PANEL_NONE && listener != null) {
                    String cw = listener.getCurrentWord();
                    String fix = WordEngine.getAutoCorrect(cw);
                    if (fix != null && !fix.equals(cw)) {
                        listener.onReplaceWord(cw.length(), fix + " ");
                        lastAutoOrig = cw;
                        lastAutoCorrected = fix;
                        lastAutoSep = " ";
                        undoAutoActive = true;
                    } else {
                        undoAutoActive = false;
                        if (cw != null && cw.length() >= 2) WordEngine.learnWord(getContext(), cw);
                        listener.onText(" ");
                    }
                } else {
                    undoAutoActive = false;
                    if (lastSugWord != null && lastSugWord.length() >= 2) {
                        WordEngine.learnWord(getContext(), lastSugWord);
                    }
                    if (listener != null) listener.onText(" ");
                }
                lastSpaceTap = now;
                refreshSuggestions();
            }
        } else if (k.type == TYPE_ENTER) {
            undoAutoActive = false;
            if (listener != null) listener.onEnter();
            if (prefs.isAutoCap() && shiftState == 0) { shiftState = 1; buildKeys(); }
            refreshSuggestions();
        } else if (k.type == TYPE_TOOLBAR) {
            String t = k.target;
            if (t.startsWith("ecat:")) { emojiCat = Integer.parseInt(t.substring(5)); emojiScrollY = 0f; }
            else if (t.startsWith("settheme:")) {
                prefs.setThemeId(t.substring(9));
                reload();
                if (listener != null) listener.onPrefsChanged();
            } else if ("pclose".equals(t)) {
                activePanel = PANEL_NONE;
            } else if ("clipclear".equals(t)) {
                clipboardStore.clear();
            } else if ("emoji".equals(t)) {
                activePanel = (activePanel == PANEL_EMOJI) ? PANEL_NONE : PANEL_EMOJI;
            } else if ("clip".equals(t)) {
                clipboardStore.syncFromSystem(getContext());
                activePanel = (activePanel == PANEL_CLIPBOARD) ? PANEL_NONE : PANEL_CLIPBOARD;
            } else if ("themes".equals(t)) {
                activePanel = (activePanel == PANEL_THEMES) ? PANEL_NONE : PANEL_THEMES;
            } else if ("resize".equals(t)) {
                activePanel = PANEL_NONE;
                resizeMode = !resizeMode;
            } else if ("vlang".equals(t)) {
                String[] cycle = {"auto", "hinglish", "en-IN", "en-US", "hi-IN", "es-ES"};
                String[] labels = {"OFF (Auto)", "Hinglish", "English (IN)", "English (US)", "हिन्दी (Hindi)", "Español"};
                String cur = prefs.isVoiceToHinglish() ? prefs.getVoiceOutputLang() : "auto";
                int idx = 0;
                for (int i = 0; i < cycle.length; i++) {
                    if (cycle[i].equals(cur)) { idx = i; break; }
                }
                int nextIdx = (idx + 1) % cycle.length;
                String next = cycle[nextIdx];
                prefs.setVoiceToHinglish(!"auto".equals(next));
                prefs.setVoiceOutputLang(next);
                showTransientBanner("Voice Translate: " + labels[nextIdx]);
                if (listener != null) listener.onPrefsChanged();
            } else if ("dock".equals(t)) {
                String d = prefs.getDock();
                if ("center".equals(d)) { prefs.setDock("right"); prefs.setWidthPct(80); }
                else if ("right".equals(d)) { prefs.setDock("left"); prefs.setWidthPct(80); }
                else { prefs.setDock("center"); prefs.setWidthPct(100); }
                reload();
                if (listener != null) listener.onPrefsChanged();
            } else if ("settings".equals(t)) {
                if (listener != null) listener.onOpenSettings();
            } else if ("mic".equals(t)) {
                if (listener != null) listener.onVoiceTyping();
            }
        }
    }

    private static int shadeColor(int color, int delta) {
        int a = Color.alpha(color);
        int r = Math.max(0, Math.min(255, Color.red(color) + delta));
        int g = Math.max(0, Math.min(255, Color.green(color) + delta));
        int b = Math.max(0, Math.min(255, Color.blue(color) + delta));
        return Color.argb(a, r, g, b);
    }
}
