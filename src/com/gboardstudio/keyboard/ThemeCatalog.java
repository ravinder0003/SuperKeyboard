package com.gboardstudio.keyboard;

import android.graphics.Color;
import java.util.ArrayList;
import java.util.List;

public class ThemeCatalog {
    public static class Theme {
        public final String id;
        public final String name;
        public final String group;
        public final int bg;
        public final int keySurface;
        public final int keyPressed;
        public final int funcBg;
        public final int funcFg;
        public final int keyFg;
        public final int hintFg;
        public final int border;
        public final int accent;
        public final int accentSoft;
        public final int accentFg;
        public final int popupBg;
        public final int divider;

        public Theme(String id, String name, String group,
                     String bg, String keySurface, String keyPressed,
                     String funcBg, String funcFg, String keyFg, String hintFg,
                     String border, String accent, String accentSoft,
                     String accentFg, String popupBg, String divider) {
            this.id = id;
            this.name = name;
            this.group = group;
            this.bg = Color.parseColor(bg);
            this.keySurface = Color.parseColor(keySurface);
            this.keyPressed = Color.parseColor(keyPressed);
            this.funcBg = Color.parseColor(funcBg);
            this.funcFg = Color.parseColor(funcFg);
            this.keyFg = Color.parseColor(keyFg);
            this.hintFg = Color.parseColor(hintFg);
            this.border = Color.parseColor(border);
            this.accent = Color.parseColor(accent);
            this.accentSoft = Color.parseColor(accentSoft);
            this.accentFg = Color.parseColor(accentFg);
            this.popupBg = Color.parseColor(popupBg);
            this.divider = Color.parseColor(divider);
        }
    }

    public static final List<Theme> ALL = new ArrayList<>();

    static {
        // Gboard & Material You
        ALL.add(new Theme("light", "Gboard Light", "Gboard",
                "#EEF2F6", "#FFFFFF", "#DCE7F7", "#DFE6EF", "#1F2937", "#1F1F1F", "#64748B",
                "#1A0F172A", "#1A73E8", "#D3E3FD", "#FFFFFF", "#FFFFFF", "#180F172A"));
        ALL.add(new Theme("dark", "Gboard Dark", "Gboard",
                "#1B1B1E", "#2D2F33", "#474B52", "#232528", "#E3E3E3", "#F1F3F4", "#9AA0A6",
                "#22FFFFFF", "#8AB4F8", "#2E3F5B", "#12213D", "#3B3E45", "#1AFFFFFF"));
        ALL.add(new Theme("amoled", "AMOLED Black", "Gboard",
                "#000000", "#171717", "#2E2E2E", "#0E0E0E", "#E5E5E5", "#FAFAFA", "#737373",
                "#28FFFFFF", "#A8C7FA", "#1E2D47", "#0A1B36", "#262626", "#1AFFFFFF"));
        ALL.add(new Theme("ocean", "Ocean Blue", "Gboard",
                "#E7F0FA", "#F7FBFF", "#CFE3FC", "#CDDFF4", "#10355D", "#0D2B4E", "#4B729B",
                "#2210355D", "#0B57D0", "#C2D7FA", "#FFFFFF", "#FFFFFF", "#1E10355D"));
        ALL.add(new Theme("forest", "Forest Green", "Gboard",
                "#E6F0EA", "#F7FBF8", "#CFE6D6", "#CDE0D3", "#143D27", "#10311F", "#4A725B",
                "#22143D27", "#146C2E", "#C4EED0", "#FFFFFF", "#FFFFFF", "#1E143D27"));
        ALL.add(new Theme("coral", "Warm Coral", "Gboard",
                "#F6EBE7", "#FFF9F7", "#F7D8CE", "#EBD3CB", "#542214", "#3B170E", "#8C5A4C",
                "#22542214", "#C54B2C", "#FAD8CE", "#FFFFFF", "#FFFCFB", "#1E542214"));

        // iOS & Samsung One UI
        ALL.add(new Theme("ios-light", "iOS Light", "iOS / Samsung",
                "#D1D5DB", "#FFFFFF", "#BCC1C9", "#ACB3BF", "#111111", "#000000", "#6B7280",
                "#22000000", "#007AFF", "#D6EAFF", "#FFFFFF", "#FFFFFF", "#1E000000"));
        ALL.add(new Theme("ios-dark", "iOS Dark", "iOS / Samsung",
                "#1C1C1E", "#636366", "#848487", "#3A3A3C", "#FFFFFF", "#FFFFFF", "#D1D1D6",
                "#18FFFFFF", "#0A84FF", "#1B3656", "#FFFFFF", "#6E6E73", "#1FFFFFFF"));
        ALL.add(new Theme("samsung-light", "Samsung Light", "iOS / Samsung",
                "#E7E8EB", "#FCFCFD", "#D9DDE3", "#D4D7DE", "#252525", "#1C1C1E", "#757982",
                "#16000000", "#0381FE", "#D5E8FF", "#FFFFFF", "#FFFFFF", "#16000000"));
        ALL.add(new Theme("samsung-dark", "Samsung Dark", "iOS / Samsung",
                "#17171A", "#36363C", "#505059", "#252529", "#E6E6EB", "#F5F5F7", "#9C9CA6",
                "#1AFFFFFF", "#3E91FF", "#1F3959", "#FFFFFF", "#45454D", "#18FFFFFF"));

        // GitHub Community Themes (HeliBoard / Catppuccin / Tokyo Night / Dracula / Nord / Gruvbox / Rosé Pine / SwiftKey / Cyberpunk / E-Ink)
        ALL.add(new Theme("catppuccin-mocha", "Catppuccin Mocha", "GitHub",
                "#1E1E2E", "#313244", "#45475A", "#181825", "#BAC2DE", "#CDD6F4", "#9399B2",
                "#1CCDD6F4", "#89B4FA", "#313E5D", "#11111B", "#45475A", "#16CDD6F4"));
        ALL.add(new Theme("catppuccin-latte", "Catppuccin Latte", "GitHub",
                "#EFF1F5", "#FFFFFF", "#CCD0DA", "#DCE0E8", "#5C5F77", "#4C4F69", "#7C7F93",
                "#204C4F69", "#1E66F5", "#D5E2FC", "#FFFFFF", "#FFFFFF", "#1A4C4F69"));
        ALL.add(new Theme("tokyo-night", "Tokyo Night", "GitHub",
                "#1A1B26", "#24283B", "#39405E", "#16161E", "#9AA5CE", "#C0CAF5", "#565F89",
                "#2C7AA2F7", "#7AA2F7", "#283457", "#15161E", "#2F3549", "#16C0CAF5"));
        ALL.add(new Theme("dracula", "Dracula", "GitHub",
                "#282A36", "#383A4A", "#51556B", "#21222C", "#BD93F9", "#F8F8F2", "#8C96BD",
                "#2CBD93F9", "#FF79C6", "#4D2C43", "#191A21", "#44475A", "#1AF8F8F2"));
        ALL.add(new Theme("nord", "Nord", "GitHub",
                "#2E3440", "#3B4252", "#4C566A", "#292E39", "#D8DEE9", "#ECEFF4", "#81A1C1",
                "#2C88C0D0", "#88C0D0", "#364E5C", "#2E3440", "#4C566A", "#1AD8DEE9"));
        ALL.add(new Theme("gruvbox", "Gruvbox Dark", "GitHub",
                "#282828", "#3C3836", "#665C54", "#1D2021", "#D5C4A1", "#EBDBB2", "#A89984",
                "#2EFE8019", "#FE8019", "#593518", "#1D2021", "#504945", "#1AEBDBB2"));
        ALL.add(new Theme("rose-pine", "Rosé Pine", "GitHub",
                "#191724", "#26233A", "#403D52", "#1F1D2E", "#C4A7E7", "#E0DEF4", "#908CAA",
                "#2EEBBCBA", "#EBBCBA", "#4D3538", "#191724", "#403D52", "#16E0DEF4"));
        ALL.add(new Theme("swiftkey-carbon", "SwiftKey Carbon", "GitHub",
                "#212429", "#2D3238", "#434B54", "#191C20", "#A4B0BE", "#F1F2F6", "#747D8C",
                "#1AFFFFFF", "#00B894", "#11473C", "#FFFFFF", "#3E454E", "#16FFFFFF"));
        ALL.add(new Theme("cyberpunk", "Cyberpunk Neon", "GitHub",
                "#0F0E1A", "#1B1930", "#342F59", "#121024", "#00F0FF", "#FDF200", "#FF2A85",
                "#6000F0FF", "#FF2A85", "#4D1332", "#FFFFFF", "#252242", "#3000F0FF"));
        ALL.add(new Theme("eink", "E-Ink Paper", "GitHub",
                "#F4F4F0", "#FFFFFF", "#D9D9D2", "#E5E5DF", "#111111", "#000000", "#525252",
                "#B3000000", "#111111", "#DCDCD6", "#FFFFFF", "#FFFFFF", "#47000000"));

        // Iconic OEM / Company Keyboards (both 2D raised & 3D styles supported)
        ALL.add(new Theme("xperia-classic", "Sony Xperia Classic", "OEM Brands",
                "#D8D8D8", "#F8F8F8", "#E0E0E0", "#5C5C5C", "#FFFFFF", "#1E1E1E", "#6E6E6E",
                "#24000000", "#F57C00", "#FFE0B2", "#FFFFFF", "#FFFFFF", "#20000000"));
        ALL.add(new Theme("xperia-dark", "Sony Xperia Dark", "OEM Brands",
                "#1C1C1C", "#323232", "#4B4B4B", "#242424", "#FFFFFF", "#F5F5F5", "#9E9E9E",
                "#24FFFFFF", "#FF8A00", "#4A2B00", "#FFFFFF", "#3E3E3E", "#1AFFFFFF"));
        ALL.add(new Theme("samsung-oneui", "Samsung One UI", "OEM Brands",
                "#E1E8F0", "#FFFFFF", "#DCE6F2", "#CCD5E0", "#1F2937", "#111827", "#64748B",
                "#1F0F172A", "#3B82F6", "#DBEAFE", "#FFFFFF", "#FFFFFF", "#180F172A"));
        ALL.add(new Theme("blackberry-bold", "BlackBerry Classic", "OEM Brands",
                "#0E0F12", "#23262B", "#3A4048", "#17191D", "#E2E6EC", "#F4F6F9", "#8B93A1",
                "#42C0C8D4", "#2B7AE4", "#17345E", "#FFFFFF", "#2C3037", "#26C0C8D4"));
        ALL.add(new Theme("htc-sense", "HTC Sense", "OEM Brands",
                "#2A2E33", "#434950", "#5B636C", "#1F2226", "#E6EAEE", "#FFFFFF", "#9AA3AE",
                "#22FFFFFF", "#7AB800", "#2C4200", "#FFFFFF", "#505760", "#1AFFFFFF"));
        ALL.add(new Theme("nothing-os", "Nothing OS", "OEM Brands",
                "#0A0A0C", "#1F1F23", "#34343B", "#141417", "#F2F2F2", "#FFFFFF", "#8C8C96",
                "#28FFFFFF", "#D71921", "#4A1114", "#FFFFFF", "#2A2A30", "#1CFFFFFF"));
        ALL.add(new Theme("oneplus-oxygen", "OnePlus OxygenOS", "OEM Brands",
                "#14161A", "#272B31", "#3D434C", "#1D2025", "#E5E7EB", "#F9FAFB", "#8D96A3",
                "#20FFFFFF", "#EB0028", "#4D0D18", "#FFFFFF", "#353A42", "#18FFFFFF"));
        ALL.add(new Theme("lg-velvet", "LG Smart Keyboard", "OEM Brands",
                "#D9DDE3", "#FFFFFF", "#E2E6EC", "#C4CAD3", "#1F242B", "#14171B", "#6B7280",
                "#22000000", "#A50034", "#F5D0DC", "#FFFFFF", "#FFFFFF", "#1C000000"));
    }

    public static Theme byId(String id) {
        if (id != null) {
            for (Theme t : ALL) {
                if (t.id.equals(id)) return t;
            }
        }
        return ALL.get(0);
    }

    public static Theme nextTheme(String currentId) {
        for (int i = 0; i < ALL.size(); i++) {
            if (ALL.get(i).id.equals(currentId)) {
                return ALL.get((i + 1) % ALL.size());
            }
        }
        return ALL.get(0);
    }
}
