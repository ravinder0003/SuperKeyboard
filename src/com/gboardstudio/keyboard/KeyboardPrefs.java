package com.gboardstudio.keyboard;

import android.content.Context;
import android.content.SharedPreferences;

public class KeyboardPrefs {
    public static final String PREF_NAME = "gboard_studio_prefs";

    private final SharedPreferences sp;

    public KeyboardPrefs(Context ctx) {
        sp = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public SharedPreferences raw() {
        return sp;
    }

    public int getWidthPct() { return sp.getInt("widthPct", 100); }
    public void setWidthPct(int v) { sp.edit().putInt("widthPct", clamp(v, 65, 100)).apply(); }

    public int getKeyHeightDp() { return sp.getInt("keyHeightDp", 38); }
    public void setKeyHeightDp(int v) { sp.edit().putInt("keyHeightDp", clamp(v, 32, 74)).apply(); }

    public int getFontSizeSp() { return sp.getInt("fontSizeSp", 21); }
    public void setFontSizeSp(int v) { sp.edit().putInt("fontSizeSp", clamp(v, 14, 28)).apply(); }

    public int getCapFontSizeSp() { return sp.getInt("capFontSizeSp", getFontSizeSp()); }
    public void setCapFontSizeSp(int v) { sp.edit().putInt("capFontSizeSp", clamp(v, 12, 32)).apply(); }

    public int getLowerFontSizeSp() { return sp.getInt("lowerFontSizeSp", 25); }
    public void setLowerFontSizeSp(int v) { sp.edit().putInt("lowerFontSizeSp", clamp(v, 12, 32)).apply(); }

    public int getSugFontSizeSp() { return sp.getInt("sugFontSizeSp", 18); }
    public void setSugFontSizeSp(int v) { sp.edit().putInt("sugFontSizeSp", clamp(v, 10, 22)).apply(); }

    public boolean isShowNumpadBtn() { return sp.getBoolean("showNumpadBtn", true); }
    public void setShowNumpadBtn(boolean v) { sp.edit().putBoolean("showNumpadBtn", v).apply(); }

    public int getCornerRadiusDp() { return sp.getInt("cornerRadiusDp", 6); }
    public void setCornerRadiusDp(int v) { sp.edit().putInt("cornerRadiusDp", clamp(v, 0, 20)).apply(); }

    // 4-way gap between keys (dp)
    public int getGapTopDp() { return sp.getInt("gapTopDp", 5); }
    public void setGapTopDp(int v) { sp.edit().putInt("gapTopDp", clamp(v, 0, 14)).apply(); }

    public int getGapBottomDp() { return sp.getInt("gapBottomDp", 5); }
    public void setGapBottomDp(int v) { sp.edit().putInt("gapBottomDp", clamp(v, 0, 14)).apply(); }

    public int getGapLeftDp() { return sp.getInt("gapLeftDp", 4); }
    public void setGapLeftDp(int v) { sp.edit().putInt("gapLeftDp", clamp(v, 0, 12)).apply(); }

    public int getGapRightDp() { return sp.getInt("gapRightDp", 4); }
    public void setGapRightDp(int v) { sp.edit().putInt("gapRightDp", clamp(v, 0, 12)).apply(); }

    // 4-way outer padding around keys area (dp)
    public int getPadTopDp() { return sp.getInt("padTopDp", 4); }
    public void setPadTopDp(int v) { sp.edit().putInt("padTopDp", clamp(v, 0, 24)).apply(); }

    public int getPadBottomDp() { return sp.getInt("padBottomDp", 4); }
    public void setPadBottomDp(int v) { sp.edit().putInt("padBottomDp", clamp(v, 0, 64)).apply(); }

    public int getPadLeftDp() { return sp.getInt("padLeftDp", 4); }
    public void setPadLeftDp(int v) { sp.edit().putInt("padLeftDp", clamp(v, 0, 24)).apply(); }

    public int getPadRightDp() { return sp.getInt("padRightDp", 4); }
    public void setPadRightDp(int v) { sp.edit().putInt("padRightDp", clamp(v, 0, 24)).apply(); }

    public boolean isLinkTB() { return sp.getBoolean("linkTB", true); }
    public void setLinkTB(boolean v) { sp.edit().putBoolean("linkTB", v).apply(); }

    public boolean isLinkLR() { return sp.getBoolean("linkLR", true); }
    public void setLinkLR(boolean v) { sp.edit().putBoolean("linkLR", v).apply(); }

    public String getDock() { return sp.getString("dock", "center"); }
    public void setDock(String v) { sp.edit().putString("dock", v).apply(); }

    public String getThemeId() { return sp.getString("themeId", "ios-light"); }
    public void setThemeId(String v) { sp.edit().putString("themeId", v).apply(); }

    public boolean isBorders() { return sp.getBoolean("borders", true); }
    public void setBorders(boolean v) { sp.edit().putBoolean("borders", v).apply(); }

    public boolean isKeyShadow() { return sp.getBoolean("keyShadow", true); }
    public void setKeyShadow(boolean v) { sp.edit().putBoolean("keyShadow", v).apply(); }

    public boolean isNumRow() { return sp.getBoolean("numRow", true); }
    public void setNumRow(boolean v) { sp.edit().putBoolean("numRow", v).apply(); }

    public boolean isHints() { return sp.getBoolean("hints", true); }
    public void setHints(boolean v) { sp.edit().putBoolean("hints", v).apply(); }

    public boolean isPopup() { return sp.getBoolean("popup", true); }
    public void setPopup(boolean v) { sp.edit().putBoolean("popup", v).apply(); }

    public boolean isSound() { return sp.getBoolean("sound", true); }
    public void setSound(boolean v) { sp.edit().putBoolean("sound", v).apply(); }

    public boolean isHaptic() { return sp.getBoolean("haptic", true); }
    public void setHaptic(boolean v) { sp.edit().putBoolean("haptic", v).apply(); }

    public int getHapticMs() { return sp.getInt("hapticMs", 10); }
    public void setHapticMs(int v) { sp.edit().putInt("hapticMs", clamp(v, 0, 50)).apply(); }

    public int getLongPressMs() { return sp.getInt("longPressMs", 250); }
    public void setLongPressMs(int v) { sp.edit().putInt("longPressMs", clamp(v, 180, 650)).apply(); }

    public boolean isDoubleSpace() { return sp.getBoolean("doubleSpace", true); }
    public void setDoubleSpace(boolean v) { sp.edit().putBoolean("doubleSpace", v).apply(); }

    public boolean isAutoCap() { return sp.getBoolean("autoCap", true); }
    public void setAutoCap(boolean v) { sp.edit().putBoolean("autoCap", v).apply(); }

    public boolean isSuggestions() { return sp.getBoolean("suggestions", true); }
    public void setSuggestions(boolean v) { sp.edit().putBoolean("suggestions", v).apply(); }

    // Removed per user request to prevent missed spacebar taps
    public boolean isSpaceCursor() { return false; }
    public void setSpaceCursor(boolean v) { sp.edit().putBoolean("spaceCursor", false).apply(); }

    public boolean isSpaceLabel() { return sp.getBoolean("spaceLabel", true); }
    public void setSpaceLabel(boolean v) { sp.edit().putBoolean("spaceLabel", v).apply(); }

    public boolean isShowComma() { return sp.getBoolean("showComma", true); }
    public void setShowComma(boolean v) { sp.edit().putBoolean("showComma", v).apply(); }

    public boolean isShowPeriod() { return sp.getBoolean("showPeriod", true); }
    public void setShowPeriod(boolean v) { sp.edit().putBoolean("showPeriod", v).apply(); }

    public boolean isBackspaceSwipe() { return sp.getBoolean("backspaceSwipe", true); }
    public void setBackspaceSwipe(boolean v) { sp.edit().putBoolean("backspaceSwipe", v).apply(); }

    public boolean isGuides() { return sp.getBoolean("guides", false); }
    public void setGuides(boolean v) { sp.edit().putBoolean("guides", v).apply(); }

    public boolean isGlide() { return sp.getBoolean("glide", false); }
    public void setGlide(boolean v) { sp.edit().putBoolean("glide", v).apply(); }

    // Typing animation: none | scale | ripple | glow | pop | confetti
    public String getAnimation() { return sp.getString("animation", "pop"); }
    public void setAnimation(String v) { sp.edit().putString("animation", v).apply(); }

    public String getLanguageId() { return sp.getString("languageId", "en-US"); }
    public void setLanguageId(String v) {
        sp.edit().putString("languageId", v).apply();
        java.util.List<String> list = getEnabledLanguages();
        if (!list.contains(v)) {
            list.add(v);
            saveEnabledLanguages(list);
        }
    }

    public java.util.List<String> getEnabledLanguages() {
        String raw = sp.getString("enabledLanguages", "");
        java.util.List<String> list = new java.util.ArrayList<>();
        if (raw != null && !raw.isEmpty()) {
            for (String s : raw.split(",")) {
                String t = s.trim();
                if (!t.isEmpty() && !list.contains(t)) list.add(t);
            }
        }
        if (list.isEmpty()) {
            list.add(getLanguageId());
        }
        return list;
    }

    public boolean isLanguageEnabled(String id) {
        return getEnabledLanguages().contains(id);
    }

    public boolean toggleLanguageEnabled(String id) {
        java.util.List<String> list = getEnabledLanguages();
        if (list.contains(id)) {
            if (list.size() <= 1) return false; // Always keep at least 1 language enabled
            list.remove(id);
            saveEnabledLanguages(list);
            if (getLanguageId().equals(id)) {
                sp.edit().putString("languageId", list.get(0)).apply();
            }
        } else {
            list.add(id);
            saveEnabledLanguages(list);
        }
        return true;
    }

    private void saveEnabledLanguages(java.util.List<String> list) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(list.get(i));
        }
        sp.edit().putString("enabledLanguages", sb.toString()).apply();
    }

    // Inline Toolbar ("direct") is now the default and only shown mode
    public String getVoiceMode() { return "direct"; }
    public void setVoiceMode(String v) { sp.edit().putString("voiceMode", "direct").apply(); }

    public boolean isAutoSpace() { return sp.getBoolean("autoSpace", true); }
    public void setAutoSpace(boolean v) { sp.edit().putBoolean("autoSpace", v).apply(); }

    public boolean isSugAutoSpace() { return sp.getBoolean("sugAutoSpace", false); }
    public void setSugAutoSpace(boolean v) { sp.edit().putBoolean("sugAutoSpace", v).apply(); }

    public boolean isVoiceToHinglish() { return sp.getBoolean("voiceToHinglish", true); }
    public void setVoiceToHinglish(boolean v) { sp.edit().putBoolean("voiceToHinglish", v).apply(); }

    // Voice output language when voiceToHinglish (override) is ON:
    // "auto" (any selected language), "hinglish", "en-US", "en-IN", "hi-IN", "es-ES", "fr-FR", "de-DE"
    public String getVoiceOutputLang() { return sp.getString("voiceOutputLang", "hinglish"); }
    public void setVoiceOutputLang(String v) { sp.edit().putString("voiceOutputLang", v).apply(); }

    // AI Voice Cleanup & Translation provider: "none" | "gemini" | "groq"
    public String getAiProvider() { return sp.getString("aiProvider", "none"); }
    public void setAiProvider(String v) { sp.edit().putString("aiProvider", v).apply(); }

    public String getAiApiKey() { return sp.getString("aiApiKey", ""); }
    public void setAiApiKey(String v) { sp.edit().putString("aiApiKey", v == null ? "" : v.trim()).apply(); }

    public String getUiMode() { return sp.getString("uiMode", "system"); }
    public void setUiMode(String v) { sp.edit().putString("uiMode", v == null ? "system" : v).apply(); }

    public String getKey3dStyle() { return sp.getString("key3dStyle", "flat"); }
    public void setKey3dStyle(String v) { sp.edit().putString("key3dStyle", v == null ? "flat" : v).apply(); }

    public long getLastUpdateCheckMs() { return sp.getLong("lastUpdateCheckMs", 0L); }
    public void setLastUpdateCheckMs(long v) { sp.edit().putLong("lastUpdateCheckMs", v).apply(); }

    public boolean isMicPrompted() { return sp.getBoolean("micPrompted", false); }
    public void setMicPrompted(boolean v) { sp.edit().putBoolean("micPrompted", v).apply(); }

    public boolean isAutoCorrect() { return sp.getBoolean("autoCorrect", true); }
    public void setAutoCorrect(boolean v) { sp.edit().putBoolean("autoCorrect", v).apply(); }

    public String getVoiceEngine() { return sp.getString("voiceEngine", "google"); }
    public void setVoiceEngine(String v) { sp.edit().putString("voiceEngine", v == null ? "google" : v).apply(); }

    public String getTinyAsrLang() { return sp.getString("tinyAsrLang", "en"); }
    public void setTinyAsrLang(String v) { sp.edit().putString("tinyAsrLang", v == null ? "en" : v).apply(); }

    public boolean isMicHoldToSpeak() { return sp.getBoolean("micHoldToSpeak", false); }
    public void setMicHoldToSpeak(boolean v) { sp.edit().putBoolean("micHoldToSpeak", v).apply(); }

    public String exportJson() {
        try {
            org.json.JSONObject o = new org.json.JSONObject();
            o.put("theme", getThemeId());
            o.put("animation", getAnimation());
            o.put("widthPct", getWidthPct());
            o.put("keyHeightDp", getKeyHeightDp());
            o.put("fontSizeSp", getFontSizeSp());
            o.put("capFontSizeSp", getCapFontSizeSp());
            o.put("lowerFontSizeSp", getLowerFontSizeSp());
            o.put("sugFontSizeSp", getSugFontSizeSp());
            o.put("cornerRadiusDp", getCornerRadiusDp());
            o.put("gapTopDp", getGapTopDp());
            o.put("gapBottomDp", getGapBottomDp());
            o.put("gapLeftDp", getGapLeftDp());
            o.put("gapRightDp", getGapRightDp());
            o.put("padTopDp", getPadTopDp());
            o.put("padBottomDp", getPadBottomDp());
            o.put("padLeftDp", getPadLeftDp());
            o.put("padRightDp", getPadRightDp());
            o.put("dock", getDock());
            o.put("borders", isBorders());
            o.put("keyShadow", isKeyShadow());
            o.put("numRow", isNumRow());
            o.put("hints", isHints());
            o.put("popup", isPopup());
            o.put("sound", isSound());
            o.put("haptic", isHaptic());
            o.put("hapticMs", getHapticMs());
            o.put("longPressMs", getLongPressMs());
            o.put("autoCap", isAutoCap());
            o.put("suggestions", isSuggestions());
            o.put("spaceCursor", false);
            o.put("glide", isGlide());
            return o.toString(2);
        } catch (Exception e) {
            return "{}";
        }
    }

    public boolean importJson(String json) {
        try {
            org.json.JSONObject o = new org.json.JSONObject(json);
            if (o.has("theme")) setThemeId(o.getString("theme"));
            if (o.has("animation")) setAnimation(o.getString("animation"));
            if (o.has("widthPct")) setWidthPct(o.getInt("widthPct"));
            if (o.has("keyHeightDp")) setKeyHeightDp(o.getInt("keyHeightDp"));
            if (o.has("fontSizeSp")) setFontSizeSp(o.getInt("fontSizeSp"));
            if (o.has("capFontSizeSp")) setCapFontSizeSp(o.getInt("capFontSizeSp"));
            if (o.has("lowerFontSizeSp")) setLowerFontSizeSp(o.getInt("lowerFontSizeSp"));
            if (o.has("sugFontSizeSp")) setSugFontSizeSp(o.getInt("sugFontSizeSp"));
            if (o.has("cornerRadiusDp")) setCornerRadiusDp(o.getInt("cornerRadiusDp"));
            if (o.has("gapTopDp")) setGapTopDp(o.getInt("gapTopDp"));
            if (o.has("gapBottomDp")) setGapBottomDp(o.getInt("gapBottomDp"));
            if (o.has("gapLeftDp")) setGapLeftDp(o.getInt("gapLeftDp"));
            if (o.has("gapRightDp")) setGapRightDp(o.getInt("gapRightDp"));
            if (o.has("padTopDp")) setPadTopDp(o.getInt("padTopDp"));
            if (o.has("padBottomDp")) setPadBottomDp(o.getInt("padBottomDp"));
            if (o.has("padLeftDp")) setPadLeftDp(o.getInt("padLeftDp"));
            if (o.has("padRightDp")) setPadRightDp(o.getInt("padRightDp"));
            if (o.has("dock")) setDock(o.getString("dock"));
            if (o.has("borders")) setBorders(o.getBoolean("borders"));
            if (o.has("keyShadow")) setKeyShadow(o.getBoolean("keyShadow"));
            if (o.has("numRow")) setNumRow(o.getBoolean("numRow"));
            if (o.has("hints")) setHints(o.getBoolean("hints"));
            if (o.has("popup")) setPopup(o.getBoolean("popup"));
            if (o.has("sound")) setSound(o.getBoolean("sound"));
            if (o.has("haptic")) setHaptic(o.getBoolean("haptic"));
            if (o.has("hapticMs")) setHapticMs(o.getInt("hapticMs"));
            if (o.has("longPressMs")) setLongPressMs(o.getInt("longPressMs"));
            if (o.has("autoCap")) setAutoCap(o.getBoolean("autoCap"));
            if (o.has("suggestions")) setSuggestions(o.getBoolean("suggestions"));
            if (o.has("glide")) setGlide(o.getBoolean("glide"));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public void resetDefaults() {
        sp.edit()
                .putString("themeId", "ios-light")
                .putString("animation", "pop")
                .putInt("widthPct", 100)
                .putInt("keyHeightDp", 38)
                .putInt("fontSizeSp", 21)
                .putInt("capFontSizeSp", 21)
                .putInt("lowerFontSizeSp", 25)
                .putInt("sugFontSizeSp", 18)
                .putInt("cornerRadiusDp", 6)
                .putInt("gapTopDp", 5)
                .putInt("gapBottomDp", 5)
                .putInt("gapLeftDp", 4)
                .putInt("gapRightDp", 4)
                .putInt("padTopDp", 4)
                .putInt("padBottomDp", 4)
                .putInt("padLeftDp", 4)
                .putInt("padRightDp", 4)
                .putBoolean("linkTB", true)
                .putBoolean("linkLR", true)
                .putString("dock", "center")
                .putBoolean("borders", true)
                .putBoolean("keyShadow", true)
                .putBoolean("numRow", true)
                .putBoolean("hints", true)
                .putBoolean("popup", true)
                .putBoolean("sound", true)
                .putBoolean("haptic", true)
                .putInt("hapticMs", 10)
                .putInt("longPressMs", 250)
                .putBoolean("autoCap", true)
                .putBoolean("suggestions", true)
                .putBoolean("spaceCursor", false)
                .putBoolean("glide", false)
                .putBoolean("doubleSpace", true)
                .putBoolean("guides", false)
                .apply();
    }

    public void applyPreset(String preset) {
        SharedPreferences.Editor e = sp.edit();
        switch (preset) {
            case "tight":
                e.putInt("widthPct", 100).putInt("keyHeightDp", 40).putInt("fontSizeSp", 20)
                 .putInt("cornerRadiusDp", 4).putInt("gapTopDp", 2).putInt("gapBottomDp", 2)
                 .putInt("gapLeftDp", 1).putInt("gapRightDp", 1).putInt("padTopDp", 4)
                 .putInt("padBottomDp", 6).putInt("padLeftDp", 2).putInt("padRightDp", 2)
                 .putBoolean("borders", true).putString("dock", "center").apply();
                break;
            case "airy":
                e.putInt("widthPct", 100).putInt("keyHeightDp", 52).putInt("fontSizeSp", 22)
                 .putInt("cornerRadiusDp", 10).putInt("gapTopDp", 7).putInt("gapBottomDp", 7)
                 .putInt("gapLeftDp", 5).putInt("gapRightDp", 5).putInt("padTopDp", 10)
                 .putInt("padBottomDp", 14).putInt("padLeftDp", 8).putInt("padRightDp", 8)
                 .putBoolean("borders", true).putString("dock", "center").apply();
                break;
            case "onehand":
                e.putInt("widthPct", 78).putInt("keyHeightDp", 45).putInt("fontSizeSp", 19)
                 .putInt("cornerRadiusDp", 6).putInt("gapTopDp", 4).putInt("gapBottomDp", 4)
                 .putInt("gapLeftDp", 2).putInt("gapRightDp", 2).putInt("padTopDp", 6)
                 .putInt("padBottomDp", 10).putInt("padLeftDp", 4).putInt("padRightDp", 4)
                 .putBoolean("borders", false).putString("dock", "right").apply();
                break;
            case "tall":
                e.putInt("widthPct", 100).putInt("keyHeightDp", 58).putInt("fontSizeSp", 24)
                 .putInt("cornerRadiusDp", 10).putInt("gapTopDp", 5).putInt("gapBottomDp", 5)
                 .putInt("gapLeftDp", 4).putInt("gapRightDp", 4).putInt("padTopDp", 8)
                 .putInt("padBottomDp", 12).putInt("padLeftDp", 6).putInt("padRightDp", 6)
                 .putBoolean("numRow", true).putBoolean("borders", true).putString("dock", "center").apply();
                break;
            default:
                resetDefaults();
                break;
        }
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
