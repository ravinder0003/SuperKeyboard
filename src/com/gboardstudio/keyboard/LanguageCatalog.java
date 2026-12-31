package com.gboardstudio.keyboard;

import java.util.ArrayList;
import java.util.List;

public class LanguageCatalog {
    public static class Lang {
        public final String id;
        public final String name;
        public final String nativeLabel;
        public final String localeTag;
        public final String[][] rows; // 3 letter rows (row 2 has 9/10 chars)

        public Lang(String id, String name, String nativeLabel, String localeTag, String[][] rows) {
            this.id = id;
            this.name = name;
            this.nativeLabel = nativeLabel;
            this.localeTag = localeTag;
            this.rows = rows;
        }
    }

    public static final List<Lang> ALL = new ArrayList<>();

    static {
        ALL.add(new Lang("en-US", "English (US)", "English", "en-US", new String[][]{
                {"q","w","e","r","t","y","u","i","o","p"},
                {"a","s","d","f","g","h","j","k","l"},
                {"z","x","c","v","b","n","m"}
        }));
        ALL.add(new Lang("en-IN", "English (India)", "English (IN)", "en-IN", new String[][]{
                {"q","w","e","r","t","y","u","i","o","p"},
                {"a","s","d","f","g","h","j","k","l"},
                {"z","x","c","v","b","n","m"}
        }));
        ALL.add(new Lang("hinglish", "Hinglish (India)", "Hinglish", "en-IN", new String[][]{
                {"q","w","e","r","t","y","u","i","o","p"},
                {"a","s","d","f","g","h","j","k","l"},
                {"z","x","c","v","b","n","m"}
        }));
        ALL.add(new Lang("hi-IN", "Hindi (Devanagari)", "हिन्दी", "hi-IN", new String[][]{
                {"क","ख","ग","घ","च","छ","ज","ट","ड","त"},
                {"द","ध","न","प","फ","ब","भ","म","य","र"},
                {"ल","व","श","स","ह","ा","ि","ी","ु","े"}
        }));
        ALL.add(new Lang("es-ES", "Español (Spanish)", "Español", "es-ES", new String[][]{
                {"q","w","e","r","t","y","u","i","o","p"},
                {"a","s","d","f","g","h","j","k","l","ñ"},
                {"z","x","c","v","b","n","m"}
        }));
        ALL.add(new Lang("fr-FR", "Français (French)", "Français", "fr-FR", new String[][]{
                {"a","z","e","r","t","y","u","i","o","p"},
                {"q","s","d","f","g","h","j","k","l","m"},
                {"w","x","c","v","b","n"}
        }));
        ALL.add(new Lang("de-DE", "Deutsch (German)", "Deutsch", "de-DE", new String[][]{
                {"q","w","e","r","t","z","u","i","o","p"},
                {"a","s","d","f","g","h","j","k","l","ö"},
                {"y","x","c","v","b","n","m"}
        }));
    }

    public static Lang byId(String id) {
        if (id != null) {
            for (Lang l : ALL) if (l.id.equals(id)) return l;
        }
        return ALL.get(0);
    }

    public static Lang next(String id) {
        for (int i = 0; i < ALL.size(); i++) {
            if (ALL.get(i).id.equals(id)) return ALL.get((i + 1) % ALL.size());
        }
        return ALL.get(0);
    }

    public static Lang nextEnabled(String currentId, List<String> enabledIds) {
        if (enabledIds == null || enabledIds.isEmpty()) return byId(currentId);
        if (enabledIds.size() == 1) return byId(enabledIds.get(0));
        int idx = enabledIds.indexOf(currentId);
        String nextId = enabledIds.get((idx + 1) % enabledIds.size());
        return byId(nextId);
    }
}
