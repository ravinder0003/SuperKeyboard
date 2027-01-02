package com.gboardstudio.keyboard;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity implements GboardKeyboardView.Listener, VoiceController.Host {
    private static final int PAGE_HOME = 0;
    private static final int PAGE_LANGUAGES = 1;
    private static final int PAGE_THEMES = 2;
    private static final int PAGE_SPACING = 3;
    private static final int PAGE_ANIMATIONS = 4;
    private static final int PAGE_PREFS = 5;
    private static final int PAGE_TEXT = 6;
    private static final int PAGE_VOICE = 7;
    private static final int PAGE_PRESETS = 8;
    private static final int PAGE_UPDATES = 9;
    private static final int PAGE_SETUP = 10;
    private static final int PAGE_OFFLINE_LANGS = 11;

    private KeyboardPrefs prefs;
    private ClipboardStore clipboardStore;
    private VoiceController voiceController;
    private UpdateChecker.ReleaseInfo cachedUpdate = null;
    private GboardKeyboardView previewKeyboard;
    private EditText testInput;
    private LinearLayout header;
    private ScrollView contentScroll;
    private LinearLayout contentContainer;
    private int currentPage = PAGE_HOME;
    private float dp;
    private boolean darkUi;
    private String offlineLangQuery = "";
    private final Map<String, Integer> activeTinyDownloads = new HashMap<>();
    private final Map<String, String> tinyDownloadErrors = new HashMap<>();
    private Runnable refreshOfflineListCallback = null;

    private boolean resolveDarkUi() {
        String mode = prefs.getUiMode();
        if ("dark".equals(mode)) return true;
        if ("light".equals(mode)) return false;
        int night = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return night == Configuration.UI_MODE_NIGHT_YES;
    }

    private int bgMain() { return Color.parseColor(darkUi ? "#0F1419" : "#F3F6FA"); }
    private int bgSurface() { return Color.parseColor(darkUi ? "#1B222C" : "#FFFFFF"); }
    private int bgInput() { return Color.parseColor(darkUi ? "#232C38" : "#F3F4F6"); }
    private int bgActiveRow() { return Color.parseColor(darkUi ? "#1E3A5F" : "#EBF3FE"); }
    private int strokeColor() { return Color.parseColor(darkUi ? "#2E3846" : "#E5E7EB"); }
    private int btnStrokeColor() { return Color.parseColor(darkUi ? "#3B4656" : "#D1D5DB"); }
    private int dividerColor() { return Color.parseColor(darkUi ? "#262F3B" : "#F1F5F9"); }
    private int fgPrimary() { return Color.parseColor(darkUi ? "#F3F4F6" : "#111827"); }
    private int fgBody() { return Color.parseColor(darkUi ? "#E5E7EB" : "#1F2937"); }
    private int fgSecondary() { return Color.parseColor(darkUi ? "#9CA3AF" : "#6B7280"); }
    private int fgMuted() { return Color.parseColor(darkUi ? "#6B7280" : "#9CA3AF"); }
    private int fgAccent() { return Color.parseColor(darkUi ? "#60A5FA" : "#1A73E8"); }

    private void applySystemBarTheme() {
        if (getWindow() == null) return;
        getWindow().setStatusBarColor(bgSurface());
        getWindow().setNavigationBarColor(bgMain());
        View decor = getWindow().getDecorView();
        if (decor != null) {
            int flags = decor.getSystemUiVisibility();
            if (darkUi) {
                flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                }
            } else {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                }
            }
            decor.setSystemUiVisibility(flags);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("current_page", currentPage);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new KeyboardPrefs(this);
        darkUi = resolveDarkUi();
        applySystemBarTheme();
        clipboardStore = new ClipboardStore(this);
        clipboardStore.syncFromSystem(this);
        voiceController = new VoiceController(this, prefs, this);
        dp = getResources().getDisplayMetrics().density;
        if (savedInstanceState != null) {
            currentPage = savedInstanceState.getInt("current_page", PAGE_HOME);
        } else if (!isImeEnabled() || !isImeSelected()) {
            currentPage = PAGE_SETUP;
        }

        boolean explicitMic = getIntent() != null && getIntent().getBooleanExtra("request_mic", false);
        if (!isMicGranted() && (explicitMic || !prefs.isMicPrompted())) {
            prefs.setMicPrompted(true);
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 101);
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(bgMain());

        // Dynamic Header (changes for Home vs Sub-menus)
        header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(px(14), px(12), px(14), px(10));
        header.setBackgroundColor(bgSurface());
        header.setOnApplyWindowInsetsListener((v, insets) -> {
            int top = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                    ? insets.getInsets(WindowInsets.Type.statusBars()).top
                    : insets.getSystemWindowInsetTop();
            v.setPadding(px(14), top + px(10), px(14), px(10));
            return insets;
        });
        root.addView(header);

        // Thin divider
        View div = new View(this);
        div.setBackgroundColor(strokeColor());
        root.addView(div, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(1)));

        // Prevent testInput from auto-focusing when Settings opens
        root.setFocusable(true);
        root.setFocusableInTouchMode(true);
        root.requestFocus();

        // Compact live test pad
        testInput = new EditText(this);
        testInput.setHint("Tap here to test keyboard preview…");
        testInput.setTextSize(14f);
        testInput.setMaxLines(2);
        testInput.setShowSoftInputOnFocus(false);
        testInput.setPadding(px(14), px(9), px(14), px(9));
        testInput.setTextColor(fgPrimary());
        testInput.setHintTextColor(fgMuted());
        GradientDrawable inputBg = new GradientDrawable();
        inputBg.setColor(bgSurface());
        inputBg.setCornerRadius(px(12));
        inputBg.setStroke(px(1), strokeColor());
        testInput.setBackground(inputBg);
        testInput.setOnClickListener(v -> showPreviewKeyboard());
        testInput.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) showPreviewKeyboard();
        });
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ip.setMargins(px(12), px(8), px(12), px(6));
        root.addView(testInput, ip);

        // Scrollable sub-menu area (respects bottom nav bar when keyboard is hidden)
        contentScroll = new ScrollView(this);
        contentScroll.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        contentScroll.setOnApplyWindowInsetsListener((v, insets) -> {
            int bottom = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                    ? insets.getInsets(WindowInsets.Type.navigationBars()).bottom
                    : insets.getSystemWindowInsetBottom();
            v.setPadding(0, 0, 0, bottom);
            return insets;
        });
        contentContainer = new LinearLayout(this);
        contentContainer.setOrientation(LinearLayout.VERTICAL);
        contentContainer.setPadding(px(12), px(6), px(12), px(16));
        contentScroll.addView(contentContainer);
        root.addView(contentScroll);

        // Live preview keyboard pinned to bottom — hidden until user taps testInput
        previewKeyboard = new GboardKeyboardView(this, prefs, clipboardStore, this);
        previewKeyboard.setVisibility(View.GONE);
        root.addView(previewKeyboard, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(root);
        openPage(currentPage);

        // Background auto-check for updates (max once every 12 hours)
        long now = System.currentTimeMillis();
        if (now - prefs.getLastUpdateCheckMs() > 12L * 60L * 60L * 1000L) {
            prefs.setLastUpdateCheckMs(now);
            UpdateChecker.checkAsync(this, (info, error) -> {
                if (info != null && info.updateAvailable) {
                    runOnUiThread(() -> {
                        cachedUpdate = info;
                        if (currentPage == PAGE_HOME) openPage(PAGE_HOME);
                    });
                }
            });
        }
    }

    private void showPreviewKeyboard() {
        if (previewKeyboard != null && previewKeyboard.getVisibility() != View.VISIBLE) {
            previewKeyboard.resetToMainScreen();
            previewKeyboard.setVisibility(View.VISIBLE);
            previewKeyboard.requestApplyInsets();
        }
    }

    private void hidePreviewKeyboard() {
        if (previewKeyboard != null && previewKeyboard.getVisibility() == View.VISIBLE) {
            previewKeyboard.setVisibility(View.GONE);
            if (testInput != null) testInput.clearFocus();
        }
    }

    private boolean isTouchInside(View view, float rawX, float rawY) {
        if (view == null || view.getVisibility() != View.VISIBLE) return false;
        int[] loc = new int[2];
        view.getLocationOnScreen(loc);
        return rawX >= loc[0] && rawX <= loc[0] + view.getWidth()
                && rawY >= loc[1] && rawY <= loc[1] + view.getHeight();
    }

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent ev) {
        if (ev.getActionMasked() == android.view.MotionEvent.ACTION_DOWN
                && previewKeyboard != null && previewKeyboard.getVisibility() == View.VISIBLE) {
            float rx = ev.getRawX();
            float ry = ev.getRawY();
            if (!isTouchInside(testInput, rx, ry) && !isTouchInside(previewKeyboard, rx, ry)) {
                hidePreviewKeyboard();
            }
        }
        return super.dispatchTouchEvent(ev);
    }

    private boolean isImeEnabled() {
        try {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm == null) return false;
            String pkg = getPackageName();
            for (InputMethodInfo info : imm.getEnabledInputMethodList()) {
                if (pkg.equals(info.getPackageName())) return true;
            }
        } catch (Exception ignored) {}
        return false;
    }

    private boolean isImeSelected() {
        try {
            String cur = Settings.Secure.getString(getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
            return cur != null && cur.startsWith(getPackageName() + "/");
        } catch (Exception ignored) {}
        return false;
    }

    private boolean isMicGranted() {
        return checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    private void showMicDeniedWarning() {
        boolean canAskAgain = shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO);
        new AlertDialog.Builder(this)
                .setTitle("Microphone Permission Needed")
                .setMessage("SuperKeyboard needs Microphone access for Voice Typing and live voice translation.\n\n"
                        + "Without it, the Mic button on your keyboard cannot hear your voice. "
                        + "Normal typing, themes, and suggestions will still work.")
                .setPositiveButton(canAskAgain ? "Allow Mic" : "Open App Settings", (d, w) -> {
                    if (canAskAgain) {
                        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 101);
                    } else {
                        Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:" + getPackageName()));
                        startActivity(i);
                    }
                })
                .setNegativeButton("Not Now", null)
                .show();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 101) {
            boolean granted = grantResults != null && grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (!granted) {
                showMicDeniedWarning();
            } else {
                Toast.makeText(this, "Microphone enabled! Voice Typing is ready.", Toast.LENGTH_SHORT).show();
            }
            if (currentPage == PAGE_SETUP || currentPage == PAGE_VOICE || currentPage == PAGE_HOME) {
                openPage(currentPage);
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (previewKeyboard != null) previewKeyboard.reload();
        if (currentPage == PAGE_SETUP) {
            if (isImeEnabled() && isImeSelected()) {
                Toast.makeText(this, "SuperKeyboard is enabled and active! ✓", Toast.LENGTH_SHORT).show();
                openPage(PAGE_HOME);
            } else {
                openPage(PAGE_SETUP);
            }
        } else if (currentPage == PAGE_VOICE || currentPage == PAGE_HOME) {
            openPage(currentPage);
        }
    }

    @Override
    public void onBackPressed() {
        if (previewKeyboard != null && previewKeyboard.getVisibility() == View.VISIBLE) {
            hidePreviewKeyboard();
        } else if (currentPage == PAGE_OFFLINE_LANGS) {
            openPage(PAGE_VOICE);
        } else if (currentPage != PAGE_HOME && currentPage != PAGE_SETUP) {
            openPage(PAGE_HOME);
        } else {
            super.onBackPressed();
        }
    }

    private void openPage(int page) {
        currentPage = page;
        if (page != PAGE_OFFLINE_LANGS) {
            refreshOfflineListCallback = null;
        }
        renderHeader();
        contentContainer.removeAllViews();
        switch (page) {
            case PAGE_HOME: renderHomeMenu(); break;
            case PAGE_LANGUAGES: renderLanguagesPage(); break;
            case PAGE_THEMES: renderThemesPage(); break;
            case PAGE_SPACING: renderSpacingPage(); break;
            case PAGE_ANIMATIONS: renderAnimationsPage(); break;
            case PAGE_PREFS: renderPrefsPage(); break;
            case PAGE_TEXT: renderTextPage(); break;
            case PAGE_VOICE: renderVoicePage(); break;
            case PAGE_PRESETS: renderPresetsPage(); break;
            case PAGE_UPDATES: renderUpdatesPage(); break;
            case PAGE_SETUP: renderSetupPage(); break;
            case PAGE_OFFLINE_LANGS: renderOfflineLangsPage(); break;
        }
        contentScroll.scrollTo(0, 0);
        if (previewKeyboard != null) previewKeyboard.reload();
    }

    private void renderHeader() {
        header.removeAllViews();
        if (currentPage == PAGE_HOME || currentPage == PAGE_SETUP) {
            LinearLayout titleBox = new LinearLayout(this);
            titleBox.setOrientation(LinearLayout.VERTICAL);
            titleBox.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView title = new TextView(this);
            title.setText(currentPage == PAGE_SETUP ? "Setup SuperKeyboard" : "SuperKeyboard");
            title.setTextSize(19f);
            title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            title.setTextColor(fgPrimary());
            TextView sub = new TextView(this);
            sub.setText(currentPage == PAGE_SETUP
                    ? "Quick 3-step setup · Enable & select keyboard"
                    : "v" + UpdateChecker.getCurrentVersion(this) + " · Keyboard Settings");
            sub.setTextSize(11.5f);
            sub.setTextColor(fgSecondary());
            titleBox.addView(title);
            titleBox.addView(sub);
            header.addView(titleBox);
        } else {
            Button back = pillBtn("← Back", darkUi ? "#283240" : "#EEF2F6", darkUi ? "#E5E7EB" : "#1F2937");
            final int backTarget = currentPage == PAGE_OFFLINE_LANGS ? PAGE_VOICE : PAGE_HOME;
            back.setOnClickListener(v -> openPage(backTarget));
            header.addView(back);

            TextView title = new TextView(this);
            title.setText(pageTitle(currentPage));
            title.setTextSize(17f);
            title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            title.setTextColor(fgPrimary());
            title.setPadding(px(12), 0, 0, 0);
            header.addView(title);
        }
    }

    private String pageTitle(int page) {
        switch (page) {
            case PAGE_LANGUAGES: return "Languages";
            case PAGE_THEMES: return "Theme (28 Themes)";
            case PAGE_SPACING: return "Size & 4-Way Spacing";
            case PAGE_ANIMATIONS: return "Typing Animations";
            case PAGE_PREFS: return "Preferences";
            case PAGE_TEXT: return "Text Correction & Glide";
            case PAGE_VOICE: return "Voice Typing";
            case PAGE_PRESETS: return "Presets & Backup";
            case PAGE_UPDATES: return "App Updates";
            case PAGE_SETUP: return "Setup SuperKeyboard";
            case PAGE_OFFLINE_LANGS: return "Offline Voice Languages";
            default: return "SuperKeyboard";
        }
    }

    private void renderSetupPage() {
        boolean enabled = isImeEnabled();
        boolean selected = isImeSelected();
        boolean mic = isMicGranted();

        LinearLayout card = makeCard();
        card.setPadding(px(16), px(14), px(16), px(16));

        TextView intro = new TextView(this);
        intro.setText("Complete these quick steps to start using SuperKeyboard:");
        intro.setTextSize(13.5f);
        intro.setTextColor(fgBody());
        intro.setPadding(px(2), 0, px(2), px(10));
        card.addView(intro);

        // Step 1: Enable
        card.addView(sectionLabel("Step 1 · Enable Keyboard" + (enabled ? "  ✓" : "")));
        card.addView(fullWidthAction(
                enabled ? "SuperKeyboard Enabled ✓" : "1. Enable SuperKeyboard in Settings",
                () -> {
                    try {
                        startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS));
                    } catch (Exception e) {
                        Toast.makeText(this, "Open Android Settings → Languages & Input", Toast.LENGTH_LONG).show();
                    }
                }));
        card.addView(helperText(enabled
                ? "Great! SuperKeyboard is enabled in Android."
                : "Turn ON the toggle next to SuperKeyboard in the list that opens."));

        // Step 2: Select
        card.addView(sectionLabel("Step 2 · Select Keyboard" + (selected ? "  ✓" : "")));
        card.addView(fullWidthAction(
                selected ? "SuperKeyboard Selected ✓" : "2. Select SuperKeyboard as Default",
                () -> {
                    if (!isImeEnabled()) {
                        Toast.makeText(this, "Please complete Step 1 (Enable) first!", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                    if (imm != null) imm.showInputMethodPicker();
                }));
        card.addView(helperText(selected
                ? "SuperKeyboard is set as your active keyboard."
                : "Pick SuperKeyboard from the input method switcher popup."));

        // Step 3: Mic Permission
        card.addView(sectionLabel("Step 3 · Microphone Permission" + (mic ? "  ✓" : " (For Voice Typing)")));
        card.addView(fullWidthAction(
                mic ? "Microphone Ready ✓" : "3. Allow Microphone Permission",
                () -> {
                    if (!mic) {
                        boolean canAskAgain = shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO);
                        if (!prefs.isMicPrompted() || canAskAgain) {
                            prefs.setMicPrompted(true);
                            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 101);
                        } else {
                            showMicDeniedWarning();
                        }
                    } else {
                        Toast.makeText(this, "Microphone is ready for Voice Typing!", Toast.LENGTH_SHORT).show();
                    }
                }));
        if (!mic) {
            TextView warn = new TextView(this);
            warn.setText("⚠ Without Microphone permission, Voice Typing and voice translation will not work. Normal typing still works.");
            warn.setTextSize(12f);
            warn.setPadding(px(10), px(8), px(10), px(8));
            warn.setTextColor(Color.parseColor(darkUi ? "#FDE68A" : "#92400E"));
            GradientDrawable wBg = new GradientDrawable();
            wBg.setColor(Color.parseColor(darkUi ? "#451A03" : "#FEF3C7"));
            wBg.setCornerRadius(px(10));
            wBg.setStroke(px(1), Color.parseColor(darkUi ? "#F59E0B" : "#FCD34D"));
            warn.setBackground(wBg);
            LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            wlp.topMargin = px(4);
            wlp.bottomMargin = px(6);
            warn.setLayoutParams(wlp);
            card.addView(warn);
        } else {
            card.addView(helperText("Voice Typing and live translation are ready to use."));
        }

        card.addView(spacer(6));
        Button doneBtn = fullWidthAction(
                (enabled && selected) ? "Finish Setup & Open Settings →" : "Skip to Settings for Now →",
                () -> openPage(PAGE_HOME));
        if (enabled && selected) {
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(Color.parseColor("#1A73E8"));
            bg.setCornerRadius(px(10));
            doneBtn.setBackground(bg);
            doneBtn.setTextColor(Color.WHITE);
        }
        card.addView(doneBtn);
        contentContainer.addView(card);
    }

    private void renderHomeMenu() {
        LanguageCatalog.Lang lang = LanguageCatalog.byId(prefs.getLanguageId());
        ThemeCatalog.Theme th = ThemeCatalog.byId(prefs.getThemeId());
        String anim = capitalize(prefs.getAnimation());
        String voiceSub = prefs.isVoiceToHinglish() && !"auto".equals(prefs.getVoiceOutputLang())
                ? "Translate → " + prefs.getVoiceOutputLang()
                : "Inline Toolbar";

        // Auto-detected update banner
        if (cachedUpdate != null && cachedUpdate.updateAvailable) {
            LinearLayout banner = new LinearLayout(this);
            banner.setOrientation(LinearLayout.HORIZONTAL);
            banner.setGravity(Gravity.CENTER_VERTICAL);
            banner.setPadding(px(14), px(11), px(14), px(11));
            GradientDrawable bBg = new GradientDrawable();
            bBg.setColor(Color.parseColor(darkUi ? "#064E3B" : "#ECFDF5"));
            bBg.setCornerRadius(px(14));
            bBg.setStroke(px(1), Color.parseColor(darkUi ? "#10B981" : "#6EE7B7"));
            banner.setBackground(bBg);

            TextView bt = new TextView(this);
            bt.setText("🚀 Update " + cachedUpdate.tag + " available — Tap to download & install");
            bt.setTextSize(13f);
            bt.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            bt.setTextColor(Color.parseColor(darkUi ? "#A7F3D0" : "#065F46"));
            bt.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            banner.addView(bt);

            banner.setOnClickListener(v -> openPage(PAGE_UPDATES));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            blp.bottomMargin = px(8);
            contentContainer.addView(banner, blp);
        }

        if (!isImeEnabled() || !isImeSelected()) {
            LinearLayout sb = new LinearLayout(this);
            sb.setOrientation(LinearLayout.HORIZONTAL);
            sb.setGravity(Gravity.CENTER_VERTICAL);
            sb.setPadding(px(14), px(11), px(14), px(11));
            GradientDrawable sBg = new GradientDrawable();
            sBg.setColor(Color.parseColor(darkUi ? "#1E3A5F" : "#EFF6FF"));
            sBg.setCornerRadius(px(14));
            sBg.setStroke(px(1), Color.parseColor(darkUi ? "#3B82F6" : "#93C5FD"));
            sb.setBackground(sBg);
            TextView st = new TextView(this);
            st.setText("⚙ Finish setup: Enable & select SuperKeyboard →");
            st.setTextSize(13f);
            st.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            st.setTextColor(Color.parseColor(darkUi ? "#BFDBFE" : "#1E40AF"));
            st.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            sb.addView(st);
            sb.setOnClickListener(v -> openPage(PAGE_SETUP));
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.bottomMargin = px(8);
            contentContainer.addView(sb, slp);
        } else if (!isMicGranted()) {
            LinearLayout mb = new LinearLayout(this);
            mb.setOrientation(LinearLayout.HORIZONTAL);
            mb.setGravity(Gravity.CENTER_VERTICAL);
            mb.setPadding(px(14), px(11), px(14), px(11));
            GradientDrawable mBg = new GradientDrawable();
            mBg.setColor(Color.parseColor(darkUi ? "#451A03" : "#FEF3C7"));
            mBg.setCornerRadius(px(14));
            mBg.setStroke(px(1), Color.parseColor(darkUi ? "#F59E0B" : "#FCD34D"));
            mb.setBackground(mBg);
            TextView mt = new TextView(this);
            mt.setText("⚠ Mic permission needed for Voice Typing — Tap to allow");
            mt.setTextSize(12.5f);
            mt.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            mt.setTextColor(Color.parseColor(darkUi ? "#FDE68A" : "#92400E"));
            mt.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            mb.addView(mt);
            mb.setOnClickListener(v -> showMicDeniedWarning());
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            mlp.bottomMargin = px(8);
            contentContainer.addView(mb, mlp);
        }

        String updateSub = (cachedUpdate != null && cachedUpdate.updateAvailable)
                ? "Update available: " + cachedUpdate.tag
                : "Installed v" + UpdateChecker.getCurrentVersion(this) + " · GitHub Releases";

        LinearLayout card = makeCard();
        card.addView(menuRow("🌐", "#E0F2FE", "Languages", lang.name + " · Hold Space to switch", PAGE_LANGUAGES));
        card.addView(rowDivider());
        card.addView(menuRow("🎨", "#FCE7F3", "Theme", th.name + " · 28 themes (Gboard, iOS, Samsung, Xperia, OEM)", PAGE_THEMES));
        card.addView(rowDivider());
        card.addView(menuRow("⤢", "#DCFCE7", "Size & 4-Way Spacing",
                "W" + prefs.getWidthPct() + "% · H" + prefs.getKeyHeightDp() + "dp · Gaps T" + prefs.getGapTopDp() + "/B" + prefs.getGapBottomDp() + " L" + prefs.getGapLeftDp() + "/R" + prefs.getGapRightDp(),
                PAGE_SPACING));
        card.addView(rowDivider());
        card.addView(menuRow("✨", "#FEF3C7", "Typing Animations", anim + " effect · Tap keys below to test", PAGE_ANIMATIONS));
        card.addView(rowDivider());
        card.addView(menuRow("⚙", "#E5E7EB", "Preferences", "UI theme, number row, hints, sound, haptics", PAGE_PREFS));
        card.addView(rowDivider());
        card.addView(menuRow("✎", "#EDE9FE", "Text Correction & Glide", "Suggestions, auto-space, auto-cap, swipe typing", PAGE_TEXT));
        card.addView(rowDivider());
        card.addView(menuRow("🎤", "#FEE2E2", "Voice Typing", voiceSub + " · " + lang.localeTag, PAGE_VOICE));
        card.addView(rowDivider());
        card.addView(menuRow("💾", "#CCFBF1", "Presets & Backup", "Quick layouts, reset defaults, export JSON", PAGE_PRESETS));
        card.addView(rowDivider());
        card.addView(menuRow("🚀", "#DBEAFE", "Updates", updateSub, PAGE_UPDATES));
        contentContainer.addView(card);
    }

    private void renderUpdatesPage() {
        String current = UpdateChecker.getCurrentVersion(this);
        LinearLayout card = makeCard();
        card.setPadding(px(14), px(10), px(14), px(14));

        card.addView(sectionLabel("Installed Version"));
        TextView curTv = new TextView(this);
        curTv.setText("SuperKeyboard v" + current);
        curTv.setTextSize(16f);
        curTv.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        curTv.setTextColor(fgPrimary());
        curTv.setPadding(px(2), 0, 0, px(2));
        card.addView(curTv);
        card.addView(helperText("Source: github.com/" + UpdateChecker.REPO));

        TextView statusBox = new TextView(this);
        statusBox.setTextSize(12.5f);
        statusBox.setPadding(px(12), px(10), px(12), px(10));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = px(6);
        slp.bottomMargin = px(6);
        statusBox.setLayoutParams(slp);

        TextView notesTv = new TextView(this);
        notesTv.setTextSize(12f);
        notesTv.setTextColor(fgBody());
        notesTv.setPadding(px(4), px(4), px(4), px(8));
        notesTv.setVisibility(View.GONE);

        Button downloadBtn = fullWidthAction("Download & Install Update", () -> {});
        downloadBtn.setVisibility(View.GONE);

        Runnable applyInfo = () -> {
            if (cachedUpdate == null) {
                statusBox.setVisibility(View.GONE);
                notesTv.setVisibility(View.GONE);
                downloadBtn.setVisibility(View.GONE);
                return;
            }
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(px(10));
            if (cachedUpdate.updateAvailable) {
                bg.setColor(Color.parseColor(darkUi ? "#064E3B" : "#ECFDF5"));
                bg.setStroke(px(1), Color.parseColor(darkUi ? "#10B981" : "#6EE7B7"));
                statusBox.setBackground(bg);
                statusBox.setTextColor(Color.parseColor(darkUi ? "#A7F3D0" : "#065F46"));
                String sizeTxt = cachedUpdate.apkSize > 0
                        ? " (" + (cachedUpdate.apkSize / 1024) + " KB)"
                        : "";
                statusBox.setText("New update available: " + cachedUpdate.tag + sizeTxt);
                statusBox.setVisibility(View.VISIBLE);

                if (cachedUpdate.notes != null && !cachedUpdate.notes.isEmpty()) {
                    notesTv.setText("What's New:\n" + cachedUpdate.notes);
                    notesTv.setVisibility(View.VISIBLE);
                } else {
                    notesTv.setVisibility(View.GONE);
                }

                if (cachedUpdate.apkUrl != null && !cachedUpdate.apkUrl.isEmpty()) {
                    downloadBtn.setText("Download & Install " + cachedUpdate.tag);
                    downloadBtn.setVisibility(View.VISIBLE);
                    downloadBtn.setEnabled(true);
                    downloadBtn.setOnClickListener(v -> {
                        downloadBtn.setEnabled(false);
                        downloadBtn.setText("Downloading… 0%");
                        UpdateChecker.downloadApkAsync(this, cachedUpdate.apkUrl, new UpdateChecker.DownloadCallback() {
                            @Override public void onProgress(int pct) {
                                runOnUiThread(() -> downloadBtn.setText("Downloading… " + pct + "%"));
                            }
                            @Override public void onDone(java.io.File apkFile, String error) {
                                runOnUiThread(() -> {
                                    downloadBtn.setEnabled(true);
                                    if (error != null) {
                                        downloadBtn.setText("Retry Download");
                                        Toast.makeText(MainActivity.this, error, Toast.LENGTH_LONG).show();
                                    } else {
                                        downloadBtn.setText("Install " + cachedUpdate.tag);
                                        try {
                                            UpdateChecker.installApk(MainActivity.this);
                                        } catch (Exception e) {
                                            Toast.makeText(MainActivity.this, "Installer error: " + e.getMessage(), Toast.LENGTH_LONG).show();
                                        }
                                    }
                                });
                            }
                        });
                    });
                } else {
                    downloadBtn.setVisibility(View.GONE);
                }
            } else {
                bg.setColor(Color.parseColor(darkUi ? "#1E293B" : "#EEF2FF"));
                bg.setStroke(px(1), Color.parseColor(darkUi ? "#3B82F6" : "#C7D2FE"));
                statusBox.setBackground(bg);
                statusBox.setTextColor(Color.parseColor(darkUi ? "#93C5FD" : "#3730A3"));
                statusBox.setText("✓ You're up to date! (Latest: " + cachedUpdate.tag + ")");
                statusBox.setVisibility(View.VISIBLE);
                notesTv.setVisibility(View.GONE);
                downloadBtn.setVisibility(View.GONE);
            }
        };

        card.addView(fullWidthAction("Check for Updates", () -> {
            GradientDrawable pendingBg = new GradientDrawable();
            pendingBg.setColor(Color.parseColor(darkUi ? "#1E293B" : "#EEF2FF"));
            pendingBg.setCornerRadius(px(10));
            statusBox.setBackground(pendingBg);
            statusBox.setTextColor(Color.parseColor(darkUi ? "#93C5FD" : "#3730A3"));
            statusBox.setText("Checking GitHub Releases…");
            statusBox.setVisibility(View.VISIBLE);
            notesTv.setVisibility(View.GONE);
            downloadBtn.setVisibility(View.GONE);

            prefs.setLastUpdateCheckMs(System.currentTimeMillis());
            UpdateChecker.checkAsync(this, (info, error) -> runOnUiThread(() -> {
                if (error != null) {
                    GradientDrawable errBg = new GradientDrawable();
                    errBg.setColor(Color.parseColor(darkUi ? "#450A0A" : "#FEF2F2"));
                    errBg.setStroke(px(1), Color.parseColor(darkUi ? "#EF4444" : "#FCA5A5"));
                    errBg.setCornerRadius(px(10));
                    statusBox.setBackground(errBg);
                    statusBox.setTextColor(Color.parseColor(darkUi ? "#FECACA" : "#991B1B"));
                    statusBox.setText(error);
                    statusBox.setVisibility(View.VISIBLE);
                } else {
                    cachedUpdate = info;
                    applyInfo.run();
                }
            }));
        }));

        card.addView(statusBox);
        card.addView(notesTv);
        card.addView(downloadBtn);

        card.addView(fullWidthAction("Open GitHub Releases Page", () -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(UpdateChecker.RELEASES_PAGE)));
            } catch (Exception e) {
                Toast.makeText(this, "Could not open browser", Toast.LENGTH_SHORT).show();
            }
        }));

        card.addView(helperText("Auto-checks every 12 hours when Settings opens. Updates keep all your saved settings and themes."));
        contentContainer.addView(card);
        applyInfo.run();

        contentContainer.addView(spacer(10));
        LinearLayout creditsCard = makeCard();
        creditsCard.setPadding(px(14), px(10), px(14), px(14));
        creditsCard.addView(sectionLabel("Credits & Acknowledgements"));
        creditsCard.addView(helperText(
                "• Created & directed by ravinder0003 — idea, testing, design feedback, and time invested.\n"
                + "• Built with Google Antigravity, inspired by Google Gboard as the starting point, using the Android SDK.\n\n"
                + "GitHub Theme Palettes:\n"
                + "• HeliBoard (theming inspiration)\n"
                + "• Catppuccin (Mocha & Latte)\n"
                + "• Tokyo Night, Dracula, Nord, Gruvbox, Rosé Pine\n\n"
                + "OEM Design Inspirations:\n"
                + "• Sony Xperia, Samsung One UI, Apple iOS, BlackBerry, HTC Sense, Nothing OS, OnePlus OxygenOS, LG, SwiftKey.\n\n"
                + "Optional Voice AI: Google Gemini API & Groq API."));
        contentContainer.addView(creditsCard);
    }

    private void renderLanguagesPage() {
        java.util.List<String> enabled = prefs.getEnabledLanguages();
        contentContainer.addView(sectionLabel("Selected Languages (" + enabled.size() + " enabled)"));
        contentContainer.addView(helperText("Turn on the languages you want. Long-press Spacebar cycles ONLY through the enabled languages. Tap a row to activate it now."));
        LinearLayout card = makeCard();
        for (int i = 0; i < LanguageCatalog.ALL.size(); i++) {
            final LanguageCatalog.Lang l = LanguageCatalog.ALL.get(i);
            boolean active = l.id.equals(prefs.getLanguageId());
            boolean isEnabled = enabled.contains(l.id);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(px(14), px(11), px(12), px(11));
            if (active) row.setBackgroundColor(bgActiveRow());

            LinearLayout txt = new LinearLayout(this);
            txt.setOrientation(LinearLayout.VERTICAL);
            txt.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView tv = new TextView(this);
            tv.setText(l.name + (active ? "  •  Active" : ""));
            tv.setTextSize(14.5f);
            tv.setTypeface(Typeface.DEFAULT, active ? Typeface.BOLD : Typeface.NORMAL);
            tv.setTextColor(active ? fgAccent() : (isEnabled ? fgPrimary() : fgSecondary()));
            TextView sub = new TextView(this);
            sub.setText("Spacebar: " + l.nativeLabel + " · Voice: " + l.localeTag + (isEnabled ? "" : " · Off"));
            sub.setTextSize(11.5f);
            sub.setTextColor(fgSecondary());
            txt.addView(tv);
            txt.addView(sub);
            row.addView(txt);

            Switch sw = new Switch(this);
            sw.setChecked(isEnabled);
            sw.setOnCheckedChangeListener((btn, checked) -> {
                boolean ok = prefs.toggleLanguageEnabled(l.id);
                if (!ok) {
                    Toast.makeText(this, "Keep at least 1 language enabled", Toast.LENGTH_SHORT).show();
                }
                openPage(PAGE_LANGUAGES);
            });
            row.addView(sw);

            row.setOnClickListener(v -> {
                prefs.setLanguageId(l.id); // Also enables it if off
                openPage(PAGE_LANGUAGES);
            });
            card.addView(row);
            if (i < LanguageCatalog.ALL.size() - 1) card.addView(rowDivider());
        }
        contentContainer.addView(card);
    }

    private void renderThemesPage() {
        LinearLayout styleCard = makeCard();
        styleCard.setPadding(px(14), px(6), px(14), px(10));
        styleCard.addView(sectionLabel("Keycap Style (Applies to All 28 Themes)"));
        String cur3d = prefs.getKey3dStyle();
        LinearLayout sRow1 = new LinearLayout(this);
        sRow1.addView(toggleChip("Raised 2D", "flat".equals(cur3d), () -> { prefs.setKey3dStyle("flat"); openPage(PAGE_THEMES); }));
        sRow1.addView(toggleChip("Sculpted 3D", "sculpted".equals(cur3d), () -> { prefs.setKey3dStyle("sculpted"); openPage(PAGE_THEMES); }));
        styleCard.addView(sRow1);
        LinearLayout sRow2 = new LinearLayout(this);
        sRow2.addView(toggleChip("Puffy Glass", "glass".equals(cur3d), () -> { prefs.setKey3dStyle("glass"); openPage(PAGE_THEMES); }));
        sRow2.addView(toggleChip("Mechanical", "mech".equals(cur3d), () -> { prefs.setKey3dStyle("mech"); openPage(PAGE_THEMES); }));
        sRow2.addView(toggleChip("Neumorphic", "neu".equals(cur3d), () -> { prefs.setKey3dStyle("neu"); openPage(PAGE_THEMES); }));
        styleCard.addView(sRow2);
        contentContainer.addView(styleCard);
        contentContainer.addView(spacer(6));

        String lastGroup = "";
        LinearLayout row = null;
        for (ThemeCatalog.Theme t : ThemeCatalog.ALL) {
            if (!t.group.equals(lastGroup)) {
                lastGroup = t.group;
                contentContainer.addView(sectionLabel(lastGroup + " Themes"));
                row = null;
            }
            if (row == null) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                contentContainer.addView(row);
            }
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(px(10), px(11), px(10), px(11));
            boolean active = prefs.getThemeId().equals(t.id);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(t.bg);
            bg.setCornerRadius(px(12));
            bg.setStroke(px(active ? 2 : 1), active ? t.accent : Color.parseColor("#33000000"));
            card.setBackground(bg);

            View dot = new View(this);
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            d.setColor(t.accent);
            dot.setBackground(d);
            card.addView(dot, new LinearLayout.LayoutParams(px(14), px(14)));

            TextView tv = new TextView(this);
            tv.setText(t.name);
            tv.setTextSize(12.5f);
            tv.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            tv.setTextColor(t.keyFg);
            tv.setPadding(px(8), 0, 0, 0);
            card.addView(tv);

            card.setOnClickListener(v -> {
                prefs.setThemeId(t.id);
                openPage(PAGE_THEMES);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(px(3), px(3), px(3), px(3));
            row.addView(card, lp);
            if (row.getChildCount() == 2) row = null;
        }
    }

    private void renderSpacingPage() {
        LinearLayout card = makeCard();
        card.setPadding(px(14), px(10), px(14), px(12));
        card.addView(sectionLabel("Overall Keyboard Size"));
        card.addView(sliderRow("Width (%)", 65, 100, prefs.getWidthPct(), "%", v -> prefs.setWidthPct(v)));
        card.addView(sliderRow("Key Height (dp)", 32, 74, prefs.getKeyHeightDp(), "dp", v -> prefs.setKeyHeightDp(v)));
        card.addView(sliderRow("Corner Radius (dp)", 0, 20, prefs.getCornerRadiusDp(), "dp", v -> prefs.setCornerRadiusDp(v)));
        card.addView(sectionLabel("Separate Font Sizes"));
        card.addView(sliderRow("Capitals Font Size (sp)", 12, 32, prefs.getCapFontSizeSp(), "sp", v -> prefs.setCapFontSizeSp(v)));
        card.addView(sliderRow("Lowercase / Shorts Font Size (sp)", 12, 32, prefs.getLowerFontSizeSp(), "sp", v -> prefs.setLowerFontSizeSp(v)));
        card.addView(sliderRow("Suggestions Font Size (sp)", 10, 22, prefs.getSugFontSizeSp(), "sp", v -> prefs.setSugFontSizeSp(v)));
        card.addView(sliderRow("Numbers & Symbols Font Size (sp)", 14, 28, prefs.getFontSizeSp(), "sp", v -> prefs.setFontSizeSp(v)));

        LinearLayout dockRow = new LinearLayout(this);
        dockRow.setPadding(0, px(6), 0, px(6));
        dockRow.addView(pillAction("Dock Left", () -> { prefs.setDock("left"); previewKeyboard.reload(); }));
        dockRow.addView(pillAction("Center", () -> { prefs.setDock("center"); prefs.setWidthPct(100); previewKeyboard.reload(); }));
        dockRow.addView(pillAction("Dock Right", () -> { prefs.setDock("right"); previewKeyboard.reload(); }));
        card.addView(dockRow);
        contentContainer.addView(card);

        LinearLayout gaps = makeCard();
        gaps.setPadding(px(14), px(10), px(14), px(12));
        gaps.addView(sectionLabel("Between Keys · Top & Bottom"));
        gaps.addView(toggleRow("Link Top ↔ Bottom", prefs.isLinkTB(), v -> prefs.setLinkTB(v)));
        gaps.addView(sliderRow("Top Gap (dp)", 0, 14, prefs.getGapTopDp(), "dp", v -> {
            prefs.setGapTopDp(v); if (prefs.isLinkTB()) prefs.setGapBottomDp(v);
        }));
        gaps.addView(sliderRow("Bottom Gap (dp)", 0, 14, prefs.getGapBottomDp(), "dp", v -> {
            prefs.setGapBottomDp(v); if (prefs.isLinkTB()) prefs.setGapTopDp(v);
        }));

        gaps.addView(sectionLabel("Between Keys · Left & Right"));
        gaps.addView(toggleRow("Link Left ↔ Right", prefs.isLinkLR(), v -> prefs.setLinkLR(v)));
        gaps.addView(sliderRow("Left Gap (dp)", 0, 12, prefs.getGapLeftDp(), "dp", v -> {
            prefs.setGapLeftDp(v); if (prefs.isLinkLR()) prefs.setGapRightDp(v);
        }));
        gaps.addView(sliderRow("Right Gap (dp)", 0, 12, prefs.getGapRightDp(), "dp", v -> {
            prefs.setGapRightDp(v); if (prefs.isLinkLR()) prefs.setGapLeftDp(v);
        }));
        contentContainer.addView(spacer(10));
        contentContainer.addView(gaps);

        LinearLayout pad = makeCard();
        pad.setPadding(px(14), px(10), px(14), px(12));
        pad.addView(sectionLabel("Outer Edge Padding (4-Way)"));
        pad.addView(sliderRow("Padding Top (dp)", 0, 24, prefs.getPadTopDp(), "dp", v -> prefs.setPadTopDp(v)));
        pad.addView(sliderRow("Padding Bottom (dp)", 0, 64, prefs.getPadBottomDp(), "dp", v -> prefs.setPadBottomDp(v)));
        pad.addView(sliderRow("Padding Left (dp)", 0, 24, prefs.getPadLeftDp(), "dp", v -> prefs.setPadLeftDp(v)));
        pad.addView(sliderRow("Padding Right (dp)", 0, 24, prefs.getPadRightDp(), "dp", v -> prefs.setPadRightDp(v)));
        pad.addView(toggleRow("Show Spacing Guides", prefs.isGuides(), v -> prefs.setGuides(v)));
        contentContainer.addView(spacer(10));
        contentContainer.addView(pad);
    }

    private void renderAnimationsPage() {
        contentContainer.addView(sectionLabel("Choose Key Press Animation"));
        contentContainer.addView(helperText("All animations now run at 60/120Hz inside both Settings and the real keyboard."));
        String[][] anims = {
                {"none", "None", "Instant flat response"},
                {"scale", "Scale", "Crisp accent pulse on tap"},
                {"ripple", "Ripple", "Material You circular ripple"},
                {"glow", "Glow", "Soft radiating accent halo"},
                {"pop", "Pop", "Springy expanding border ring"},
                {"confetti", "Confetti", "Colorful sparkle burst on keypress"}
        };
        LinearLayout card = makeCard();
        for (int i = 0; i < anims.length; i++) {
            final String id = anims[i][0];
            boolean active = id.equals(prefs.getAnimation());
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(px(14), px(13), px(14), px(13));
            if (active) row.setBackgroundColor(bgActiveRow());

            LinearLayout txt = new LinearLayout(this);
            txt.setOrientation(LinearLayout.VERTICAL);
            txt.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView tv = new TextView(this);
            tv.setText(anims[i][1]);
            tv.setTextSize(14.5f);
            tv.setTypeface(Typeface.DEFAULT, active ? Typeface.BOLD : Typeface.NORMAL);
            tv.setTextColor(active ? fgAccent() : fgPrimary());
            TextView sub = new TextView(this);
            sub.setText(anims[i][2]);
            sub.setTextSize(11.5f);
            sub.setTextColor(fgSecondary());
            txt.addView(tv);
            txt.addView(sub);
            row.addView(txt);
            if (active) {
                TextView chk = new TextView(this);
                chk.setText("✓");
                chk.setTextSize(18f);
                chk.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
                chk.setTextColor(fgAccent());
                row.addView(chk);
            }
            row.setOnClickListener(v -> {
                prefs.setAnimation(id);
                openPage(PAGE_ANIMATIONS);
            });
            card.addView(row);
            if (i < anims.length - 1) card.addView(rowDivider());
        }
        contentContainer.addView(card);
    }

    private void renderPrefsPage() {
        LinearLayout uiCard = makeCard();
        uiCard.setPadding(px(14), px(6), px(14), px(10));
        uiCard.addView(sectionLabel("Settings Appearance"));
        String um = prefs.getUiMode();
        LinearLayout uiRow = new LinearLayout(this);
        uiRow.addView(toggleChip("System", "system".equals(um), () -> { prefs.setUiMode("system"); recreate(); }));
        uiRow.addView(toggleChip("Light", "light".equals(um), () -> { prefs.setUiMode("light"); recreate(); }));
        uiRow.addView(toggleChip("Dark", "dark".equals(um), () -> { prefs.setUiMode("dark"); recreate(); }));
        uiCard.addView(uiRow);
        contentContainer.addView(uiCard);
        contentContainer.addView(spacer(10));

        LinearLayout card = makeCard();
        card.setPadding(px(14), px(6), px(14), px(10));
        card.addView(toggleRow("Key Borders", prefs.isBorders(), v -> prefs.setBorders(v)));
        card.addView(toggleRow("Key Elevation / Drop Shadow", prefs.isKeyShadow(), v -> prefs.setKeyShadow(v)));
        card.addView(toggleRow("Dedicated Number Row", prefs.isNumRow(), v -> prefs.setNumRow(v)));
        card.addView(toggleRow("Small Numpad Button in ?123", prefs.isShowNumpadBtn(), v -> prefs.setShowNumpadBtn(v)));
        card.addView(toggleRow("Number Hints on Top Row", prefs.isHints(), v -> prefs.setHints(v)));
        card.addView(toggleRow("Show Comma Key (,)", prefs.isShowComma(), v -> prefs.setShowComma(v)));
        card.addView(toggleRow("Show Period Key (.)", prefs.isShowPeriod(), v -> prefs.setShowPeriod(v)));
        card.addView(toggleRow("Show Spacebar Language Label", prefs.isSpaceLabel(), v -> prefs.setSpaceLabel(v)));
        card.addView(toggleRow("Key Press Popup Bubble", prefs.isPopup(), v -> prefs.setPopup(v)));
        card.addView(toggleRow("Key Sound Effects", prefs.isSound(), v -> prefs.setSound(v)));
        card.addView(toggleRow("Haptic Vibration", prefs.isHaptic(), v -> prefs.setHaptic(v)));
        card.addView(sliderRow("Haptic Strength (ms)", 0, 50, prefs.getHapticMs(), "ms", v -> prefs.setHapticMs(v)));
        card.addView(sliderRow("Long-Press Delay (ms)", 180, 650, prefs.getLongPressMs(), "ms", v -> prefs.setLongPressMs(v)));
        contentContainer.addView(card);
    }

    private void renderTextPage() {
        LinearLayout card = makeCard();
        card.setPadding(px(14), px(6), px(14), px(10));
        card.addView(toggleRow("Auto-Correct (Space & Punctuation)", prefs.isAutoCorrect(), v -> prefs.setAutoCorrect(v)));
        card.addView(toggleRow("Word Suggestions Strip", prefs.isSuggestions(), v -> prefs.setSuggestions(v)));
        card.addView(toggleRow("Auto-Space (Punctuation & Missing Spaces)", prefs.isAutoSpace(), v -> prefs.setAutoSpace(v)));
        card.addView(toggleRow("Space After Suggestion", prefs.isSugAutoSpace(), v -> prefs.setSugAutoSpace(v)));
        card.addView(toggleRow("Auto-Capitalization", prefs.isAutoCap(), v -> prefs.setAutoCap(v)));
        card.addView(toggleRow("Double-Space Inserts Period", prefs.isDoubleSpace(), v -> prefs.setDoubleSpace(v)));
        card.addView(toggleRow("Swipe Backspace to Delete Word", prefs.isBackspaceSwipe(), v -> prefs.setBackspaceSwipe(v)));
        card.addView(toggleRow("Swipe Typing (Glide)", prefs.isGlide(), v -> prefs.setGlide(v)));
        contentContainer.addView(card);
    }

    private void renderVoicePage() {
        boolean micGranted = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;

        // Offline Voice (TinyASR) card
        LinearLayout engCard = makeCard();
        engCard.setPadding(px(14), px(10), px(14), px(14));
        engCard.addView(sectionLabel("Offline Voice (TinyASR)"));

        String tLang = prefs.getTinyAsrLang();
        if (tLang == null || tLang.isEmpty()) tLang = "en";
        TinyAsrCatalog.LangItem activeItem = TinyAsrCatalog.findByCode(this, tLang);
        String activeLabel = activeItem != null ? activeItem.displayName : tLang;

        engCard.addView(helperText(TinyAsrBridge.isNativeAvailable()
                ? "Native TinyASR v" + TinyAsrBridge.nativeVersion() + " loaded ✓ · 100% offline on-device CPU\n"
                    + "Silero VAD & English are bundled inside the app."
                : "Native library error: " + TinyAsrBridge.getLoadError()));

        boolean activeReady = TinyAsrEngine.isPackReadyForLang(this, tLang);
        TextView activeTv = new TextView(this);
        activeTv.setText("Active Voice Language: " + activeLabel + (activeReady ? "  ✓" : "  (Download needed)"));
        activeTv.setTextSize(13f);
        activeTv.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        activeTv.setTextColor(activeReady ? fgPrimary() : Color.parseColor("#EF4444"));
        activeTv.setPadding(px(2), px(6), px(2), px(6));
        engCard.addView(activeTv);

        int totalLangs = TinyAsrCatalog.getLanguages(this).size();
        String manageLabel = totalLangs > 0
                ? "Manage Offline Languages (" + totalLangs + "+)"
                : "Manage Offline Languages";
        engCard.addView(fullWidthAction(manageLabel, () -> openPage(PAGE_OFFLINE_LANGS)));

        engCard.addView(sectionLabel("Mic Button Mode"));
        boolean holdMode = prefs.isMicHoldToSpeak();
        LinearLayout modeRow = new LinearLayout(this);
        modeRow.addView(toggleChip("Tap to Speak", !holdMode, () -> {
            prefs.setMicHoldToSpeak(false);
            openPage(PAGE_VOICE);
        }));
        modeRow.addView(toggleChip("Hold to Speak", holdMode, () -> {
            prefs.setMicHoldToSpeak(true);
            openPage(PAGE_VOICE);
        }));
        engCard.addView(modeRow);
        engCard.addView(helperText(holdMode
                ? "Hold the Mic button while speaking, then release to finish & transcribe."
                : "Tap the Mic button once to start speaking, and tap again (or pause) to finish."));

        contentContainer.addView(engCard);
        contentContainer.addView(spacer(10));

        LinearLayout card = makeCard();
        card.setPadding(px(14), px(10), px(14), px(12));
        card.addView(helperText("Inline Toolbar voice typing · Translation & optional AI API key work seamlessly with TinyASR."));

        card.addView(sectionLabel("Translate Voice Output"));
        Switch ovSwitch = new Switch(this);
        ovSwitch.setText("Translate Spoken Text to Target Language");
        ovSwitch.setTextSize(13.5f);
        ovSwitch.setTextColor(fgBody());
        ovSwitch.setChecked(prefs.isVoiceToHinglish());
        ovSwitch.setPadding(0, px(6), 0, px(4));
        ovSwitch.setOnCheckedChangeListener((b, isChecked) -> {
            prefs.setVoiceToHinglish(isChecked);
            openPage(PAGE_VOICE);
        });
        card.addView(ovSwitch);
        card.addView(helperText(prefs.isVoiceToHinglish()
                ? "ON: Whatever you speak is automatically translated into the selected language below (requires internet; falls back cleanly if offline)."
                : "OFF: Voice typing outputs directly in your active main keyboard language."));

        if (prefs.isVoiceToHinglish()) {
            String cur = prefs.getVoiceOutputLang();
            LinearLayout vr1 = new LinearLayout(this);
            vr1.addView(toggleChip("Auto (No Translate)", "auto".equals(cur), () -> { prefs.setVoiceOutputLang("auto"); openPage(PAGE_VOICE); }));
            vr1.addView(toggleChip("Hinglish (Roman)", "hinglish".equals(cur), () -> { prefs.setVoiceOutputLang("hinglish"); openPage(PAGE_VOICE); }));
            card.addView(vr1);

            LinearLayout vr2 = new LinearLayout(this);
            vr2.addView(toggleChip("English (US)", "en-US".equals(cur), () -> { prefs.setVoiceOutputLang("en-US"); openPage(PAGE_VOICE); }));
            vr2.addView(toggleChip("English (IN)", "en-IN".equals(cur), () -> { prefs.setVoiceOutputLang("en-IN"); openPage(PAGE_VOICE); }));
            card.addView(vr2);

            LinearLayout vr3 = new LinearLayout(this);
            vr3.addView(toggleChip("हिन्दी (Hindi)", "hi-IN".equals(cur), () -> { prefs.setVoiceOutputLang("hi-IN"); openPage(PAGE_VOICE); }));
            vr3.addView(toggleChip("Español", "es-ES".equals(cur), () -> { prefs.setVoiceOutputLang("es-ES"); openPage(PAGE_VOICE); }));
            card.addView(vr3);
        }

        card.addView(sectionLabel("AI Voice Accuracy (Optional API Key)"));
        String aiProv = prefs.getAiProvider();
        LinearLayout aiRow = new LinearLayout(this);
        aiRow.addView(toggleChip("None (Free)", "none".equals(aiProv), () -> { prefs.setAiProvider("none"); openPage(PAGE_VOICE); }));
        aiRow.addView(toggleChip("Gemini API", "gemini".equals(aiProv), () -> { prefs.setAiProvider("gemini"); openPage(PAGE_VOICE); }));
        aiRow.addView(toggleChip("Groq API", "groq".equals(aiProv), () -> { prefs.setAiProvider("groq"); openPage(PAGE_VOICE); }));
        card.addView(aiRow);

        if ("gemini".equals(aiProv) || "groq".equals(aiProv)) {
            EditText keyInput = new EditText(this);
            keyInput.setText(prefs.getAiApiKey());
            keyInput.setHint("gemini".equals(aiProv) ? "Paste Gemini API key…" : "Paste Groq API key…");
            keyInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            keyInput.setSingleLine(true);
            keyInput.setTextSize(13.5f);
            keyInput.setTextColor(fgPrimary());
            keyInput.setHintTextColor(fgMuted());
            keyInput.setPadding(px(12), px(10), px(12), px(10));
            GradientDrawable keyBg = new GradientDrawable();
            keyBg.setColor(bgInput());
            keyBg.setCornerRadius(px(10));
            keyBg.setStroke(px(1), btnStrokeColor());
            keyInput.setBackground(keyBg);
            LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            klp.topMargin = px(8);
            klp.bottomMargin = px(4);
            keyInput.setLayoutParams(klp);
            card.addView(keyInput);

            card.addView(fullWidthAction("Save API Key", () -> {
                String k = keyInput.getText().toString().trim();
                prefs.setAiApiKey(k);
                Toast.makeText(this, k.isEmpty() ? "API key cleared (using free fallback)" : "API key saved", Toast.LENGTH_SHORT).show();
            }));

            TextView testStatus = new TextView(this);
            testStatus.setTextSize(12f);
            testStatus.setPadding(px(12), px(9), px(12), px(9));
            testStatus.setVisibility(View.GONE);
            LinearLayout.LayoutParams tslp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tslp.topMargin = px(4);
            tslp.bottomMargin = px(4);
            testStatus.setLayoutParams(tslp);

            card.addView(fullWidthAction("Test API Key", () -> {
                String k = keyInput.getText().toString().trim();
                prefs.setAiApiKey(k);
                String targetMode = prefs.isVoiceToHinglish() ? prefs.getVoiceOutputLang() : "auto";
                GradientDrawable pendingBg = new GradientDrawable();
                pendingBg.setColor(Color.parseColor(darkUi ? "#1E293B" : "#EEF2FF"));
                pendingBg.setCornerRadius(px(10));
                testStatus.setBackground(pendingBg);
                testStatus.setTextColor(Color.parseColor(darkUi ? "#93C5FD" : "#3730A3"));
                testStatus.setText("Testing " + ("gemini".equals(aiProv) ? "Gemini" : "Groq") + " API key…");
                testStatus.setVisibility(View.VISIBLE);

                AiVoiceHelper.testAsync(aiProv, k, targetMode, (ok, httpCode, model, detail) -> runOnUiThread(() -> {
                    GradientDrawable resBg = new GradientDrawable();
                    resBg.setCornerRadius(px(10));
                    if (ok) {
                        resBg.setColor(Color.parseColor(darkUi ? "#064E3B" : "#ECFDF5"));
                        resBg.setStroke(px(1), Color.parseColor(darkUi ? "#10B981" : "#6EE7B7"));
                        testStatus.setBackground(resBg);
                        testStatus.setTextColor(Color.parseColor(darkUi ? "#A7F3D0" : "#065F46"));
                        testStatus.setText("✓ Working! (HTTP " + httpCode + " · " + model + ")\n" + detail);
                    } else {
                        resBg.setColor(Color.parseColor(darkUi ? "#450A0A" : "#FEF2F2"));
                        resBg.setStroke(px(1), Color.parseColor(darkUi ? "#EF4444" : "#FCA5A5"));
                        testStatus.setBackground(resBg);
                        testStatus.setTextColor(Color.parseColor(darkUi ? "#FECACA" : "#991B1B"));
                        testStatus.setText("✗ Failed" + (httpCode > 0 ? " (HTTP " + httpCode + ")" : "")
                                + (model != null && !model.isEmpty() ? " · " + model : "")
                                + "\n" + detail);
                    }
                    testStatus.setVisibility(View.VISIBLE);
                }));
            }));
            card.addView(testStatus);

            card.addView(helperText("Improves Hindi/English/Hinglish voice cleanup, homophone fixes (e.g. mike/bike → mic), and context-aware translation using your own "
                    + ("gemini".equals(aiProv)
                        ? "Gemini key (tries gemini-3.5-flash-lite → 3.1-flash-lite → 3.8-flash → 2.5-flash on 404)."
                        : "Groq key (llama-3.3-70b-versatile).")
                    + " Falls back automatically to free translation if empty, offline, or on error."));
        } else {
            card.addView(helperText("Optional: Select Gemini or Groq to add your own free-tier API key for smarter Hinglish accuracy and context-aware translation."));
        }

        card.addView(sectionLabel("Microphone Permission"));
        card.addView(fullWidthAction(micGranted ? "Microphone Ready ✓" : "Grant Microphone Permission", () -> {
            if (!micGranted) requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 101);
            else Toast.makeText(this, "Mic ready! Tap the Mic icon on the keyboard toolbar.", Toast.LENGTH_SHORT).show();
        }));
        card.addView(helperText("Active keyboard language: " + LanguageCatalog.byId(prefs.getLanguageId()).name));
        contentContainer.addView(card);
    }

    private void renderOfflineLangsPage() {
        // Top card: info + Refresh Catalog + Search bar
        LinearLayout topCard = makeCard();
        topCard.setPadding(px(14), px(10), px(14), px(12));
        topCard.addView(helperText("Silero VAD and English are bundled in the app. Download any other language pack once to use it 100% offline. Languages in the same pack share a single download."));

        TextView catalogStatus = new TextView(this);
        catalogStatus.setTextSize(11.5f);
        catalogStatus.setTextColor(fgAccent());
        catalogStatus.setPadding(px(2), px(2), px(2), px(4));
        catalogStatus.setVisibility(View.GONE);

        topCard.addView(fullWidthAction("Refresh Catalog from GitHub", () -> {
            catalogStatus.setTextColor(fgAccent());
            catalogStatus.setText("Checking GitHub for TinyASR language catalog…");
            catalogStatus.setVisibility(View.VISIBLE);
            TinyAsrCatalog.refreshFromGitHubAsync(this, (updated, error) -> runOnUiThread(() -> {
                if (updated) {
                    catalogStatus.setTextColor(Color.parseColor("#10B981"));
                    catalogStatus.setText("Catalog updated from GitHub ✓ (" + TinyAsrCatalog.getLanguages(this).size() + " languages)");
                    if (refreshOfflineListCallback != null) refreshOfflineListCallback.run();
                } else {
                    catalogStatus.setTextColor(Color.parseColor("#EF4444"));
                    catalogStatus.setText("Could not refresh: " + (error != null ? error : "offline"));
                }
            }));
        }));
        topCard.addView(catalogStatus);

        EditText searchInput = new EditText(this);
        searchInput.setHint("Search language or code (e.g. Hindi, hi, Tamil, Spanish)…");
        searchInput.setText(offlineLangQuery);
        searchInput.setSelection(offlineLangQuery.length());
        searchInput.setSingleLine(true);
        searchInput.setTextSize(13.5f);
        searchInput.setTextColor(fgPrimary());
        searchInput.setHintTextColor(fgMuted());
        searchInput.setPadding(px(12), px(10), px(12), px(10));
        GradientDrawable sBg = new GradientDrawable();
        sBg.setColor(bgInput());
        sBg.setCornerRadius(px(10));
        sBg.setStroke(px(1), btnStrokeColor());
        searchInput.setBackground(sBg);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = px(6);
        searchInput.setLayoutParams(slp);
        topCard.addView(searchInput);

        contentContainer.addView(topCard);
        contentContainer.addView(spacer(10));

        final LinearLayout listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        contentContainer.addView(listContainer);

        final Runnable rebuildList = () -> populateOfflineLangList(listContainer);
        refreshOfflineListCallback = rebuildList;
        rebuildList.run();

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                offlineLangQuery = s.toString().trim();
                rebuildList.run();
            }
        });
    }

    private void populateOfflineLangList(LinearLayout listContainer) {
        listContainer.removeAllViews();
        String q = offlineLangQuery.toLowerCase(Locale.ROOT);
        String activeCode = prefs.getTinyAsrLang();
        if (activeCode == null || activeCode.isEmpty()) activeCode = "en";

        List<TinyAsrCatalog.LangItem> all = TinyAsrCatalog.getLanguages(this);
        List<TinyAsrCatalog.LangItem> installed = new ArrayList<>();
        List<TinyAsrCatalog.LangItem> available = new ArrayList<>();

        for (TinyAsrCatalog.LangItem item : all) {
            if (!q.isEmpty()) {
                boolean match = item.displayName.toLowerCase(Locale.ROOT).contains(q)
                        || item.code.toLowerCase(Locale.ROOT).contains(q)
                        || item.subtitle.toLowerCase(Locale.ROOT).contains(q)
                        || item.pack.fileName.toLowerCase(Locale.ROOT).contains(q);
                if (!match) continue;
            }
            boolean ready = item.pack.bundled || TinyAsrEngine.isFileReady(this, item.pack.fileName);
            if (ready) installed.add(item);
            else available.add(item);
        }

        if (!installed.isEmpty()) {
            LinearLayout instCard = makeCard();
            instCard.setPadding(px(14), px(10), px(14), px(10));
            instCard.addView(sectionLabel("Installed / Ready (" + installed.size() + ")"));
            for (int i = 0; i < installed.size(); i++) {
                if (i > 0) instCard.addView(rowDivider());
                instCard.addView(buildOfflineLangRow(installed.get(i), true, activeCode));
            }
            listContainer.addView(instCard);
            listContainer.addView(spacer(10));
        }

        LinearLayout availCard = makeCard();
        availCard.setPadding(px(14), px(10), px(14), px(10));
        availCard.addView(sectionLabel("Available to Download (" + available.size() + ")"));
        if (available.isEmpty()) {
            availCard.addView(helperText(q.isEmpty()
                    ? "All catalog languages are installed!"
                    : "No languages match \"" + offlineLangQuery + "\"."));
        } else {
            for (int i = 0; i < available.size(); i++) {
                if (i > 0) availCard.addView(rowDivider());
                availCard.addView(buildOfflineLangRow(available.get(i), false, activeCode));
            }
        }
        listContainer.addView(availCard);
    }

    private View buildOfflineLangRow(TinyAsrCatalog.LangItem item, boolean ready, String activeCode) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(px(2), px(10), px(2), px(10));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView nameTv = new TextView(this);
        nameTv.setText(item.displayName);
        nameTv.setTextSize(14f);
        nameTv.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        nameTv.setTextColor(fgPrimary());
        textCol.addView(nameTv);

        String subText = item.subtitle;
        if (ready && !item.pack.bundled) {
            String sz = TinyAsrEngine.sizeMb(this, item.pack.fileName);
            if (!sz.isEmpty()) subText = "Downloaded (" + sz + ") · " + subText;
        }
        String err = tinyDownloadErrors.get(item.pack.fileName);
        if (err != null && !ready) {
            subText = "Download failed: " + err;
        }
        TextView subTv = new TextView(this);
        subTv.setText(subText);
        subTv.setTextSize(11.5f);
        subTv.setTextColor(err != null && !ready ? Color.parseColor("#EF4444") : fgSecondary());
        subTv.setPadding(0, px(2), px(8), 0);
        textCol.addView(subTv);
        top.addView(textCol);

        boolean isActive = item.code.equalsIgnoreCase(activeCode);
        if (ready) {
            Button useBtn = pillBtn(
                    isActive ? "Active ✓" : "Use",
                    isActive ? (darkUi ? "#064E3B" : "#D1FAE5") : (darkUi ? "#283240" : "#EEF2F6"),
                    isActive ? (darkUi ? "#6EE7B7" : "#065F46") : (darkUi ? "#E5E7EB" : "#1F2937"));
            useBtn.setOnClickListener(v -> {
                prefs.setTinyAsrLang(item.code);
                Toast.makeText(this, "Voice language: " + item.displayName, Toast.LENGTH_SHORT).show();
                if (refreshOfflineListCallback != null) refreshOfflineListCallback.run();
            });
            top.addView(useBtn);

            if (!item.pack.bundled) {
                Button delBtn = pillBtn("Delete", darkUi ? "#450A0A" : "#FEE2E2", darkUi ? "#FCA5A5" : "#991B1B");
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                dlp.leftMargin = px(6);
                delBtn.setLayoutParams(dlp);
                delBtn.setOnClickListener(v -> {
                    if (voiceController != null) voiceController.destroy();
                    TinyAsrEngine.deletePack(this, item.pack.fileName);
                    if (!TinyAsrEngine.isPackReadyForLang(this, prefs.getTinyAsrLang())) {
                        prefs.setTinyAsrLang("en");
                    }
                    Toast.makeText(this, "Deleted " + item.pack.fileName, Toast.LENGTH_SHORT).show();
                    if (refreshOfflineListCallback != null) refreshOfflineListCallback.run();
                });
                top.addView(delBtn);
            }
        } else {
            Integer pct = activeTinyDownloads.get(item.pack.fileName);
            if (pct != null) {
                Button progBtn = pillBtn(pct + "%", darkUi ? "#1E3A8A" : "#DBEAFE", darkUi ? "#93C5FD" : "#1D4ED8");
                progBtn.setEnabled(false);
                top.addView(progBtn);
            } else {
                Button dlBtn = pillBtn("Download", darkUi ? "#1D4ED8" : "#2563EB", "#FFFFFF");
                dlBtn.setOnClickListener(v -> startCatalogPackDownload(item));
                top.addView(dlBtn);
            }
        }

        row.addView(top);
        return row;
    }

    private void startCatalogPackDownload(TinyAsrCatalog.LangItem item) {
        final String packFile = item.pack.fileName;
        if (activeTinyDownloads.containsKey(packFile)) return;
        tinyDownloadErrors.remove(packFile);
        activeTinyDownloads.put(packFile, 0);
        if (refreshOfflineListCallback != null) refreshOfflineListCallback.run();

        TinyAsrEngine.downloadGzipAsync(this, item.pack.url, packFile, item.displayName, new TinyAsrEngine.DownloadCallback() {
            @Override public void onProgress(int pct, String lbl) {
                activeTinyDownloads.put(packFile, pct);
                if (currentPage == PAGE_OFFLINE_LANGS && refreshOfflineListCallback != null) {
                    refreshOfflineListCallback.run();
                }
            }
            @Override public void onDone(boolean ok, String error) {
                activeTinyDownloads.remove(packFile);
                if (ok) {
                    tinyDownloadErrors.remove(packFile);
                    Toast.makeText(MainActivity.this, item.displayName + " pack ready ✓", Toast.LENGTH_SHORT).show();
                } else {
                    tinyDownloadErrors.put(packFile, error != null ? error : "Error");
                    Toast.makeText(MainActivity.this, "Download failed: " + error, Toast.LENGTH_LONG).show();
                }
                if (currentPage == PAGE_OFFLINE_LANGS && refreshOfflineListCallback != null) {
                    refreshOfflineListCallback.run();
                }
            }
        });
    }

    private void renderPresetsPage() {
        LinearLayout card = makeCard();
        card.setPadding(px(14), px(10), px(14), px(12));
        card.addView(sectionLabel("Quick Layout Presets"));
        LinearLayout r1 = new LinearLayout(this);
        r1.addView(pillAction("Classic", () -> { prefs.applyPreset("classic"); openPage(PAGE_PRESETS); }));
        r1.addView(pillAction("Tight & Fast", () -> { prefs.applyPreset("tight"); openPage(PAGE_PRESETS); }));
        r1.addView(pillAction("Airy", () -> { prefs.applyPreset("airy"); openPage(PAGE_PRESETS); }));
        card.addView(r1);
        LinearLayout r2 = new LinearLayout(this);
        r2.addView(pillAction("One-Handed", () -> { prefs.applyPreset("onehand"); openPage(PAGE_PRESETS); }));
        r2.addView(pillAction("Tall Tablet", () -> { prefs.applyPreset("tall"); openPage(PAGE_PRESETS); }));
        card.addView(r2);

        card.addView(sectionLabel("Backup & Reset"));
        card.addView(fullWidthAction("Save Config JSON to Folder…", () -> {
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/json");
            intent.putExtra(Intent.EXTRA_TITLE, "superkeyboard-config.json");
            startActivityForResult(intent, 201);
        }));
        card.addView(fullWidthAction("Import Config JSON from File…", () -> {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            startActivityForResult(intent, 202);
        }));
        card.addView(fullWidthAction("Reset All Defaults", () -> {
            prefs.resetDefaults();
            openPage(PAGE_PRESETS);
            Toast.makeText(this, "Defaults restored", Toast.LENGTH_SHORT).show();
        }));
        contentContainer.addView(card);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        android.net.Uri uri = data.getData();
        if (requestCode == 201) {
            try (java.io.OutputStream os = getContentResolver().openOutputStream(uri)) {
                if (os != null) {
                    os.write(prefs.exportJson().getBytes("UTF-8"));
                    os.flush();
                    Toast.makeText(this, "Config JSON saved!", Toast.LENGTH_SHORT).show();
                }
            } catch (Exception e) {
                Toast.makeText(this, "Save failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        } else if (requestCode == 202) {
            try (java.io.InputStream is = getContentResolver().openInputStream(uri)) {
                if (is != null) {
                    java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(is, "UTF-8"));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line);
                    boolean ok = prefs.importJson(sb.toString());
                    openPage(PAGE_PRESETS);
                    Toast.makeText(this, ok ? "Config imported!" : "Invalid JSON file", Toast.LENGTH_SHORT).show();
                }
            } catch (Exception e) {
                Toast.makeText(this, "Import failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        }
    }

    private Button fullWidthAction(String text, Runnable action) {
        Button b = pillBtn(text, darkUi ? "#232C38" : "#FFFFFF", darkUi ? "#F3F4F6" : "#1F2937");
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(darkUi ? bgInput() : Color.WHITE);
        gd.setCornerRadius(px(10));
        gd.setStroke(px(1), btnStrokeColor());
        b.setBackground(gd);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(42));
        lp.setMargins(px(2), px(5), px(2), px(5));
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> action.run());
        return b;
    }

    // UI Helpers
    private LinearLayout makeCard() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(bgSurface());
        gd.setCornerRadius(px(16));
        gd.setStroke(px(1), strokeColor());
        c.setBackground(gd);
        return c;
    }

    private View menuRow(String icon, String badgeBg, String title, String subtitle, int targetPage) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(px(14), px(13), px(14), px(13));

        TextView badge = new TextView(this);
        badge.setText(icon);
        badge.setTextSize(16f);
        badge.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(Color.parseColor(badgeBg));
        badge.setBackground(bg);
        row.addView(badge, new LinearLayout.LayoutParams(px(36), px(36)));

        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        txt.setPadding(px(12), 0, px(8), 0);
        txt.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextSize(14.5f);
        tv.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        tv.setTextColor(fgPrimary());
        TextView sub = new TextView(this);
        sub.setText(subtitle);
        sub.setTextSize(11.5f);
        sub.setTextColor(fgSecondary());
        txt.addView(tv);
        txt.addView(sub);
        row.addView(txt);

        TextView arrow = new TextView(this);
        arrow.setText("›");
        arrow.setTextSize(22f);
        arrow.setTextColor(fgMuted());
        row.addView(arrow);

        row.setOnClickListener(v -> openPage(targetPage));
        return row;
    }

    private View rowDivider() {
        View d = new View(this);
        d.setBackgroundColor(dividerColor());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(1));
        lp.leftMargin = px(62);
        d.setLayoutParams(lp);
        return d;
    }

    private View spacer(int dpH) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(dpH)));
        return v;
    }

    private interface IntConsumer { void accept(int v); }
    private interface BoolConsumer { void accept(boolean v); }

    private View sliderRow(String label, int min, int max, int cur, String unit, IntConsumer onChange) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, px(5), 0, px(5));
        LinearLayout top = new LinearLayout(this);
        TextView lbl = new TextView(this);
        lbl.setText(label); lbl.setTextSize(12.5f); lbl.setTextColor(fgBody());
        lbl.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView val = new TextView(this);
        val.setText(cur + unit); val.setTextSize(12.5f);
        val.setTypeface(Typeface.MONOSPACE, Typeface.BOLD); val.setTextColor(fgPrimary());
        top.addView(lbl); top.addView(val); box.addView(top);
        SeekBar sb = new SeekBar(this);
        sb.setMax(max - min);
        sb.setProgress(Math.max(0, Math.min(max - min, cur - min)));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int v = min + progress; val.setText(v + unit);
                if (fromUser) { onChange.accept(v); previewKeyboard.reload(); }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        box.addView(sb);
        return box;
    }

    private View toggleRow(String label, boolean cur, BoolConsumer onChange) {
        Switch sw = new Switch(this);
        sw.setText(label); sw.setTextSize(13.5f); sw.setTextColor(fgBody());
        sw.setChecked(cur); sw.setPadding(0, px(8), 0, px(8));
        sw.setOnCheckedChangeListener((b, isChecked) -> { onChange.accept(isChecked); previewKeyboard.reload(); });
        return sw;
    }

    private TextView sectionLabel(String text) {
        TextView tv = new TextView(this);
        tv.setText(text.toUpperCase()); tv.setTextSize(11f);
        tv.setTypeface(Typeface.DEFAULT, Typeface.BOLD); tv.setTextColor(fgSecondary());
        tv.setPadding(px(2), px(10), 0, px(4));
        return tv;
    }

    private TextView helperText(String text) {
        TextView tv = new TextView(this);
        tv.setText(text); tv.setTextSize(12f); tv.setTextColor(fgSecondary());
        tv.setPadding(px(2), 0, px(2), px(8));
        return tv;
    }

    private Button pillBtn(String text, String bgHex, String fgHex) {
        Button b = new Button(this);
        b.setText(text); b.setAllCaps(false); b.setTextSize(12.5f);
        b.setTextColor(Color.parseColor(fgHex)); b.setPadding(px(14), 0, px(14), 0);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.parseColor(bgHex)); gd.setCornerRadius(px(999));
        b.setBackground(gd); b.setMinimumHeight(0); b.setMinimumWidth(0);
        return b;
    }

    private Button pillAction(String text, Runnable action) {
        Button b = pillBtn(text, darkUi ? "#232C38" : "#FFFFFF", darkUi ? "#F3F4F6" : "#1F2937");
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(darkUi ? bgInput() : Color.WHITE); gd.setCornerRadius(px(10)); gd.setStroke(px(1), btnStrokeColor());
        b.setBackground(gd);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, px(38), 1f);
        lp.setMargins(px(3), px(4), px(3), px(4));
        b.setLayoutParams(lp); b.setOnClickListener(v -> action.run());
        return b;
    }

    private Button toggleChip(String text, boolean active, Runnable action) {
        String chipBg = active ? "#1A73E8" : (darkUi ? "#232C38" : "#FFFFFF");
        String chipFg = active ? "#FFFFFF" : (darkUi ? "#E5E7EB" : "#1F2937");
        Button b = pillBtn(text, chipBg, chipFg);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.parseColor(chipBg));
        gd.setCornerRadius(px(10)); gd.setStroke(px(1), active ? Color.parseColor("#1A73E8") : btnStrokeColor());
        b.setBackground(gd);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, px(38), 1f);
        lp.setMargins(px(3), px(4), px(3), px(4));
        b.setLayoutParams(lp); b.setOnClickListener(v -> action.run());
        return b;
    }

    private int px(int d) { return Math.round(d * dp); }
    private String capitalize(String s) { return (s == null || s.isEmpty()) ? "" : Character.toUpperCase(s.charAt(0)) + s.substring(1); }

    // Live keyboard preview callbacks
    @Override public void onText(String text) {
        int s = Math.max(0, testInput.getSelectionStart()), e = Math.max(0, testInput.getSelectionEnd());
        testInput.getText().replace(Math.min(s, e), Math.max(s, e), text);
    }
    @Override public void onReplaceWord(int deleteCount, String replacement) {
        int s = Math.max(0, testInput.getSelectionStart());
        testInput.getText().replace(Math.max(0, s - deleteCount), s, replacement);
    }
    @Override public String getCurrentWord() {
        int s = Math.max(0, testInput.getSelectionStart());
        String before = testInput.getText().subSequence(0, s).toString();
        int i = before.length() - 1;
        while (i >= 0 && (Character.isLetter(before.charAt(i)) || before.charAt(i) == '\'')) i--;
        return before.substring(i + 1);
    }
    @Override public void onBackspace() {
        int s = testInput.getSelectionStart(), e = testInput.getSelectionEnd();
        Editable ed = testInput.getText();
        if (s != e && s >= 0 && e >= 0) ed.delete(Math.min(s, e), Math.max(s, e));
        else if (s > 0) ed.delete(s - 1, s);
        previewKeyboard.setShiftOnceIfEmpty(ed.length() == 0);
    }
    @Override public void onDeleteWord() {
        int s = Math.max(0, testInput.getSelectionStart());
        Editable ed = testInput.getText();
        String str = ed.subSequence(0, s).toString();
        int i = str.length() - 1;
        while (i >= 0 && Character.isWhitespace(str.charAt(i))) i--;
        while (i >= 0 && !Character.isWhitespace(str.charAt(i))) i--;
        if (i + 1 < s) ed.delete(i + 1, s);
        previewKeyboard.setShiftOnceIfEmpty(ed.length() == 0);
    }
    @Override protected void onDestroy() {
        if (voiceController != null) voiceController.destroy();
        super.onDestroy();
    }
    @Override public void onVoiceTyping() {
        if (voiceController != null) voiceController.toggle();
    }
    @Override public void onVoiceHoldStart() {
        if (voiceController != null) voiceController.startIfNeeded();
    }
    @Override public void onVoiceHoldStop() {
        if (voiceController != null && voiceController.isListening()) voiceController.stop(true);
    }
    @Override public void onSendAnimatedEmoji(String codepoint, String fallbackEmoji) {
        onText(fallbackEmoji);
    }
    @Override public void onCommitVoiceText(String text) {
        runOnUiThread(() -> {
            onText(text);
            if (previewKeyboard != null) previewKeyboard.refreshSuggestions();
        });
    }
    @Override public void onNeedMicPermission() {
        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 101);
    }
    @Override public void onVoiceUiState(boolean listening, String status) {
        if (previewKeyboard != null) previewKeyboard.setVoiceListening(listening, status);
    }
    @Override public void onEnter() { onText("\n"); }
    @Override public void onMoveCursor(int steps) {
        int pos = Math.max(0, Math.min(testInput.getText().length(), testInput.getSelectionStart() + steps));
        testInput.setSelection(pos);
    }
    @Override public void onOpenSettings() { openPage(PAGE_HOME); }
    @Override public void onPrefsChanged() {
        if (currentPage == PAGE_HOME) renderHeader();
    }
}
