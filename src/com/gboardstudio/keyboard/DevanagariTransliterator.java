package com.gboardstudio.keyboard;

import java.util.HashMap;
import java.util.Map;

/**
 * Converts mixed Devanagari Hindi words returned by Google en-IN voice typing
 * (e.g. "Sab ठीक-ठाक Hai Kya") into clean Roman Hinglish ("Sab thik-thak Hai Kya").
 */
public class DevanagariTransliterator {
    private static final Map<String, String> WORD_MAP = new HashMap<>();
    private static final Map<Character, String> VOWELS = new HashMap<>();
    private static final Map<Character, String> MATRAS = new HashMap<>();
    private static final Map<Character, String> CONSONANTS = new HashMap<>();

    static {
        // Common Hindi words -> natural Hinglish spelling
        WORD_MAP.put("ठीक", "thik"); WORD_MAP.put("ठाक", "thak");
        WORD_MAP.put("सब", "sab"); WORD_MAP.put("है", "hai"); WORD_MAP.put("हैं", "hain");
        WORD_MAP.put("क्या", "kya"); WORD_MAP.put("नहीं", "nahi"); WORD_MAP.put("नही", "nahi");
        WORD_MAP.put("अच्छा", "accha"); WORD_MAP.put("अच्छे", "acche"); WORD_MAP.put("अच्छी", "acchi");
        WORD_MAP.put("कैसे", "kaise"); WORD_MAP.put("कैसा", "kaisa"); WORD_MAP.put("कैसी", "kaisi");
        WORD_MAP.put("क्यों", "kyon"); WORD_MAP.put("क्योंकि", "kyonki");
        WORD_MAP.put("बहुत", "bahut"); WORD_MAP.put("बढ़िया", "badhiya"); WORD_MAP.put("मस्त", "mast");
        WORD_MAP.put("भाई", "bhai"); WORD_MAP.put("यार", "yaar"); WORD_MAP.put("दोस्त", "dost");
        WORD_MAP.put("मैं", "main"); WORD_MAP.put("हम", "hum"); WORD_MAP.put("तुम", "tum"); WORD_MAP.put("आप", "aap");
        WORD_MAP.put("मेरा", "mera"); WORD_MAP.put("मेरी", "meri"); WORD_MAP.put("मेरे", "mere");
        WORD_MAP.put("तेरा", "tera"); WORD_MAP.put("तेरी", "teri"); WORD_MAP.put("तेरे", "tere");
        WORD_MAP.put("अपना", "apna"); WORD_MAP.put("अपनी", "apni"); WORD_MAP.put("अपने", "apne");
        WORD_MAP.put("आज", "aaj"); WORD_MAP.put("कल", "kal"); WORD_MAP.put("अभी", "abhi"); WORD_MAP.put("फिर", "phir");
        WORD_MAP.put("कुछ", "kuch"); WORD_MAP.put("काम", "kaam"); WORD_MAP.put("घर", "ghar"); WORD_MAP.put("पैसा", "paisa");
        WORD_MAP.put("प्यार", "pyar"); WORD_MAP.put("नमस्ते", "namaste"); WORD_MAP.put("शुक्रिया", "shukriya");
        WORD_MAP.put("चलो", "chalo"); WORD_MAP.put("बोलो", "bolo"); WORD_MAP.put("बताओ", "batao");
        WORD_MAP.put("देखो", "dekho"); WORD_MAP.put("सुनो", "suno"); WORD_MAP.put("करो", "karo");
        WORD_MAP.put("हाँ", "haan"); WORD_MAP.put("हां", "haan"); WORD_MAP.put("हो", "ho");
        WORD_MAP.put("रहा", "raha"); WORD_MAP.put("रहे", "rahe"); WORD_MAP.put("रही", "rahi");
        WORD_MAP.put("हूँ", "hoon"); WORD_MAP.put("हूं", "hoon");
        WORD_MAP.put("था", "tha"); WORD_MAP.put("थे", "the"); WORD_MAP.put("थी", "thi");
        WORD_MAP.put("गया", "gaya"); WORD_MAP.put("गयी", "gayi"); WORD_MAP.put("गई", "gayi");
        WORD_MAP.put("आया", "aaya"); WORD_MAP.put("आयी", "aayi"); WORD_MAP.put("आई", "aayi");
        WORD_MAP.put("तो", "to"); WORD_MAP.put("भी", "bhi"); WORD_MAP.put("से", "se");
        WORD_MAP.put("में", "mein"); WORD_MAP.put("पर", "par"); WORD_MAP.put("को", "ko");
        WORD_MAP.put("का", "ka"); WORD_MAP.put("की", "ki"); WORD_MAP.put("के", "ke");
        WORD_MAP.put("और", "aur"); WORD_MAP.put("या", "ya"); WORD_MAP.put("अगर", "agar");
        WORD_MAP.put("लेकिन", "lekin"); WORD_MAP.put("मगर", "magar");
        WORD_MAP.put("जब", "jab"); WORD_MAP.put("तब", "tab"); WORD_MAP.put("कब", "kab");
        WORD_MAP.put("कहाँ", "kahan"); WORD_MAP.put("कहां", "kahan");
        WORD_MAP.put("वहाँ", "wahan"); WORD_MAP.put("वहां", "wahan");
        WORD_MAP.put("यहाँ", "yahan"); WORD_MAP.put("यहां", "yahan");
        WORD_MAP.put("कौन", "kaun"); WORD_MAP.put("किस", "kis");
        WORD_MAP.put("इसे", "ise"); WORD_MAP.put("उसे", "use");
        WORD_MAP.put("यह", "yeh"); WORD_MAP.put("वह", "woh");
        WORD_MAP.put("ये", "ye"); WORD_MAP.put("वो", "wo"); WORD_MAP.put("जो", "jo"); WORD_MAP.put("जी", "ji");
        WORD_MAP.put("मतलब", "matlab"); WORD_MAP.put("समझ", "samajh");
        WORD_MAP.put("बिल्कुल", "bilkul"); WORD_MAP.put("ज़रूर", "zaroor"); WORD_MAP.put("जरूर", "zaroor");
        WORD_MAP.put("मिलते", "milte"); WORD_MAP.put("रखना", "rakhna");
        WORD_MAP.put("साथ", "saath"); WORD_MAP.put("बात", "baat");
        WORD_MAP.put("दिन", "din"); WORD_MAP.put("रात", "raat");
        WORD_MAP.put("सुबह", "subah"); WORD_MAP.put("शाम", "shaam");
        WORD_MAP.put("बीच", "beech"); WORD_MAP.put("थोड़ा", "thoda"); WORD_MAP.put("ज्यादा", "zyada");
        WORD_MAP.put("ज़्यादा", "zyada"); WORD_MAP.put("कम", "kam"); WORD_MAP.put("लोग", "log");
        WORD_MAP.put("नाम", "naam"); WORD_MAP.put("जगह", "jagah"); WORD_MAP.put("समय", "samay");

        // Independent vowels
        VOWELS.put('अ', "a"); VOWELS.put('आ', "aa"); VOWELS.put('इ', "i"); VOWELS.put('ई', "ee");
        VOWELS.put('उ', "u"); VOWELS.put('ऊ', "oo"); VOWELS.put('ऋ', "ri"); VOWELS.put('ए', "e");
        VOWELS.put('ऐ', "ai"); VOWELS.put('ओ', "o"); VOWELS.put('औ', "au");

        // Vowel matras (dependent)
        MATRAS.put('ा', "a"); MATRAS.put('ि', "i"); MATRAS.put('ी', "i"); MATRAS.put('ु', "u");
        MATRAS.put('ू', "oo"); MATRAS.put('ृ', "ri"); MATRAS.put('े', "e"); MATRAS.put('ै', "ai");
        MATRAS.put('ो', "o"); MATRAS.put('ौ', "au");

        // Consonants
        CONSONANTS.put('क', "k"); CONSONANTS.put('ख', "kh"); CONSONANTS.put('ग', "g"); CONSONANTS.put('घ', "gh"); CONSONANTS.put('ङ', "ng");
        CONSONANTS.put('च', "ch"); CONSONANTS.put('छ', "chh"); CONSONANTS.put('ज', "j"); CONSONANTS.put('झ', "jh"); CONSONANTS.put('ञ', "ny");
        CONSONANTS.put('ट', "t"); CONSONANTS.put('ठ', "th"); CONSONANTS.put('ड', "d"); CONSONANTS.put('ढ', "dh"); CONSONANTS.put('ण', "n");
        CONSONANTS.put('त', "t"); CONSONANTS.put('थ', "th"); CONSONANTS.put('द', "d"); CONSONANTS.put('ध', "dh"); CONSONANTS.put('न', "n");
        CONSONANTS.put('प', "p"); CONSONANTS.put('फ', "ph"); CONSONANTS.put('ब', "b"); CONSONANTS.put('भ', "bh"); CONSONANTS.put('म', "m");
        CONSONANTS.put('य', "y"); CONSONANTS.put('र', "r"); CONSONANTS.put('ल', "l"); CONSONANTS.put('व', "v");
        CONSONANTS.put('श', "sh"); CONSONANTS.put('ष', "sh"); CONSONANTS.put('स', "s"); CONSONANTS.put('ह', "h");
        CONSONANTS.put('ळ', "l");
    }

    private static boolean isDevanagari(char c) {
        return c >= '\u0900' && c <= '\u097F';
    }

    public static boolean containsDevanagari(String s) {
        if (s == null) return false;
        for (int i = 0; i < s.length(); i++) {
            if (isDevanagari(s.charAt(i))) return true;
        }
        return false;
    }

    public static String toHinglish(String input) {
        if (input == null || input.isEmpty() || !containsDevanagari(input)) return input;
        StringBuilder out = new StringBuilder();
        int i = 0, n = input.length();
        while (i < n) {
            char c = input.charAt(i);
            if (!isDevanagari(c)) {
                out.append(c);
                i++;
                continue;
            }
            int start = i;
            while (i < n && isDevanagari(input.charAt(i))) i++;
            String word = input.substring(start, i);
            String mapped = WORD_MAP.get(word);
            if (mapped != null) {
                out.append(mapped);
            } else {
                out.append(transliterateWord(word));
            }
        }
        return cleanHinglishTech(out.toString());
    }

    public static String pickBestCandidate(java.util.List<String> candidates) {
        if (candidates == null || candidates.isEmpty()) return "";
        String best = candidates.get(0);
        int bestScore = scoreCandidate(best);
        for (int i = 1; i < candidates.size(); i++) {
            String c = candidates.get(i);
            int s = scoreCandidate(c) - i; // small tie-break favoring higher confidence rank
            if (s > bestScore) {
                bestScore = s;
                best = c;
            }
        }
        return best;
    }

    private static int scoreCandidate(String s) {
        if (s == null) return -100;
        String l = s.toLowerCase();
        int score = 0;
        if (l.contains("mic")) score += 6;
        if (l.contains("setting") || l.contains("keyboard") || l.contains("voice") || l.contains("typing")) score += 2;
        if (l.matches(".*\\b(bike|mike)\\b.*\\b(setting|settings|button|icon|permission|voice|mode|ki|ka|ke|on|off)\\b.*")) score -= 6;
        return score;
    }

    public static String cleanHinglishTech(String text) {
        if (text == null || text.isEmpty()) return text;
        String s = text;
        // Fix common Google Voice Hindi+English homophones in mic/keyboard/tech context
        s = s.replaceAll("(?i)\\b(mike|bike)\\b(?=\\s+(ka|ki|ke|ko|button|icon|on|off|band|chalu|nahi|se|me|mein|par|pe|kaam|setting|settings|permission|voice|typing|mode))", "mic");
        s = s.replaceAll("(?i)(?<=\\b(ab|kai|bar|baar|mera|apna|tap|press|dabane|daba|click|use|check)\\s)\\b(mike|bike)\\b", "mic");
        s = s.replaceAll("(?i)\\bwhats\\s+app\\b", "WhatsApp");
        s = s.replaceAll("(?i)\\byou\\s+tube\\b", "YouTube");
        s = s.replaceAll("(?i)\\binsta\\s+gram\\b", "Instagram");
        s = s.replaceAll("(?i)\\bg\\s+board\\b", "Gboard");
        s = s.replaceAll("(?i)\\bplay\\s+store\\b", "Play Store");
        return s;
    }

    private static String transliterateWord(String w) {
        StringBuilder sb = new StringBuilder();
        int n = w.length();
        for (int i = 0; i < n; i++) {
            char c = w.charAt(i);
            if (c == '़') continue; // nukta handled via base
            if (VOWELS.containsKey(c)) {
                sb.append(VOWELS.get(c));
                continue;
            }
            if (c == 'ं' || c == 'ँ') {
                sb.append('n');
                continue;
            }
            if (c == 'ः') {
                sb.append('h');
                continue;
            }
            if (c == '्') continue;
            if (CONSONANTS.containsKey(c)) {
                String base = CONSONANTS.get(c);
                // Handle nukta variants (ज़->z, फ़->f, क़->q)
                if (i + 1 < n && w.charAt(i + 1) == '़') {
                    if (c == 'ज') base = "z";
                    else if (c == 'फ') base = "f";
                    else if (c == 'क') base = "q";
                    else if (c == 'ड') base = "r";
                    else if (c == 'ढ') base = "rh";
                    i++;
                }
                sb.append(base);
                if (i + 1 < n) {
                    char next = w.charAt(i + 1);
                    if (MATRAS.containsKey(next)) {
                        sb.append(MATRAS.get(next));
                        i++;
                    } else if (next == '्') {
                        i++;
                    } else if (next != 'ं' && next != 'ँ') {
                        sb.append('a');
                    }
                }
                continue;
            }
            if (MATRAS.containsKey(c)) {
                sb.append(MATRAS.get(c));
            }
        }
        return sb.toString();
    }
}
