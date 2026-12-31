package com.gboardstudio.keyboard;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;

public class ClipboardStore {
    private static final String KEY = "clipboard_history_json";
    private static final int MAX_ITEMS = 12;
    private final SharedPreferences sp;

    public ClipboardStore(Context ctx) {
        sp = ctx.getSharedPreferences(KeyboardPrefs.PREF_NAME, Context.MODE_PRIVATE);
    }

    public List<String> getItems() {
        List<String> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(sp.getString(KEY, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                String s = arr.optString(i, "");
                if (!s.isEmpty()) list.add(s);
            }
        } catch (Exception ignored) {}
        return list;
    }

    public void add(String text) {
        if (text == null) return;
        String t = text.trim();
        if (t.isEmpty()) return;
        List<String> list = getItems();
        list.remove(t);
        list.add(0, t);
        while (list.size() > MAX_ITEMS) list.remove(list.size() - 1);
        save(list);
    }

    public void syncFromSystem(Context ctx) {
        try {
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip()) {
                ClipData cd = cm.getPrimaryClip();
                if (cd != null && cd.getItemCount() > 0) {
                    CharSequence cs = cd.getItemAt(0).coerceToText(ctx);
                    if (cs != null && cs.length() > 0) add(cs.toString());
                }
            }
        } catch (Exception ignored) {}
    }

    public void clear() {
        save(new ArrayList<>());
    }

    private void save(List<String> list) {
        JSONArray arr = new JSONArray();
        for (String s : list) arr.put(s);
        sp.edit().putString(KEY, arr.toString()).apply();
    }
}
