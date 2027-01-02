package com.gboardstudio.keyboard;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class WordEngine {
    // Fallback core words before assets finish loading
    private static final String[] FALLBACK_WORDS = {
        "the","be","to","of","and","a","in","that","have","it","for","not","on","with","he","as","you","do","at",
        "this","but","his","by","from","they","we","say","her","she","or","an","will","my","one","all","would",
        "there","their","what","so","up","out","if","about","who","get","which","go","me","when","make","can",
        "like","time","no","just","him","know","take","people","into","year","your","good","some","could","them",
        "see","other","than","then","now","look","only","come","its","over","think","also","back","after","use",
        "two","how","our","work","first","well","way","even","new","want","because","any","these","give","day",
        "most","us","is","are","was","were","been","had","has","did","does","done","here","where","why","very",
        "hello","hi","hey","thanks","thank","please","sorry","understand","understanding","understands","understood",
        "bhai","kya","hai","hain","nahi","acha","thik","kaise","ho","raha","hoon","yaar","mast","badiya","namaste"
    };

    private static final List<String> ALL_WORDS = new ArrayList<>();
    private static final Set<String> WORD_SET = new HashSet<>(12000);
    private static final Map<String, Integer> WORD_RANK = new HashMap<>(12000);
    private static final Set<String> HINGLISH_KEEP = new HashSet<>();
    @SuppressWarnings("unchecked")
    private static final List<String>[] BUCKETS = new ArrayList[26];
    private static final List<String> LEARNED = new ArrayList<>();
    private static final Map<String, String[]> BIGRAMS = new HashMap<>();
    private static final Map<String, String> COMMON_TYPOS = new HashMap<>();
    private static volatile boolean initialized = false;
    private static volatile boolean loading = false;

    static {
        for (int i = 0; i < 26; i++) BUCKETS[i] = new ArrayList<>();
        for (String w : FALLBACK_WORDS) addToBuckets(w);

        String[] hinglish = {
            "raha","rahi","rahe","mera","meri","mere","tera","teri","tere","apna","apni","apne",
            "hum","tum","aap","yeh","woh","bhi","aur","kar","karo","karna","karni","karne","kiya",
            "kya","kyu","kyun","nahi","nhi","haan","accha","acha","theek","thik","bahut","badiya",
            "badhiya","mast","yaar","bhai","dost","abhi","phir","tab","jab","sab","koi","kuch",
            "wala","wali","wale","pehle","baad","samajh","bol","bola","boli","bole","dekh","dekho",
            "suno","chalo","jao","aao","raat","subah","din","kal","aaj","parso","ghar","paas",
            "saath","sirf","bas","matlab","lekin","magar","kyunki","isliye","agar","toh","hai",
            "hain","hoon","hona","hua","hui","hue","tha","thi","the","kitna","kitni","kitne",
            "kahan","kidhar","idhar","udhar","kaise","kaisa","kaisi","iska","uska","inka","unka",
            "jabki","walon","waise","aajkal","thoda","thodi","thode","zyada","jyada","bohot",
            "karenge","karunga","karungi","hoga","hogi","honge","milega","milta","milte","batana",
            "batao","bata","sunao","lagta","lagti","lagte","rakh","rakho","dega","degi","denge",
            "lena","dena","jana","aana","khana","peena","sona","uthna","baith","chahiye","padega",
            "sakta","sakti","sakte","namaste","shukriya","dhanyawad","khabar","waqt","kaam","naam",
            "paisa","paise","rupee","rupees","samay","baat","baatein","jagah","cheez","cheezein",
            "zindagi","pyaar","dil","khush","khushi","dukhi","pareshan","madad","zaroor","bilkul"
        };
        for (String h : hinglish) HINGLISH_KEEP.add(h);

        String[][] typos = {
            {"teh","the"},{"hte","the"},{"adn","and"},{"taht","that"},{"waht","what"},
            {"wiht","with"},{"jsut","just"},{"becuase","because"},{"beacuse","because"},
            {"recieve","receive"},{"beleive","believe"},{"seperate","separate"},
            {"definately","definitely"},{"occured","occurred"},{"untill","until"},
            {"thier","their"},{"freind","friend"},{"goverment","government"},
            {"adress","address"},{"tommorow","tomorrow"},{"tomorow","tomorrow"},
            {"langauge","language"},{"hellp","hello"},{"helo","hello"},{"hllo","hello"},
            {"thnks","thanks"},{"thnx","thanks"},{"thx","thanks"},{"plz","please"},{"pls","please"},
            {"dont","don't"},{"cant","can't"},{"wont","won't"},{"didnt","didn't"},
            {"doesnt","doesn't"},{"isnt","isn't"},{"wasnt","wasn't"},{"werent","weren't"},
            {"havent","haven't"},{"hasnt","hasn't"},{"shouldnt","shouldn't"},
            {"couldnt","couldn't"},{"wouldnt","wouldn't"},{"im","I'm"},{"ive","I've"},
            {"ill","I'll"},{"youre","you're"},{"theyre","they're"},{"thats","that's"},
            {"whats","what's"},{"lets","let's"},{"does","does"},{"yuo","you"},
            {"fomr","from"},{"abotu","about"},{"hwat","what"},{"wher","where"},
            {"gud","good"},{"bcz","because"},{"bcoz","because"},{"msg","message"},
            {"nahii","nahi"},{"kaese","kaise"},{"bahot","bahut"},
            {"accha","acha"},{"badiya","badhiya"}
        };
        for (String[] pair : typos) COMMON_TYPOS.put(pair[0], pair[1]);

        // High-frequency next-word bigrams (English + Hinglish)
        BIGRAMS.put("i", new String[]{"am", "have", "will"});
        BIGRAMS.put("it", new String[]{"is", "should", "was"});
        BIGRAMS.put("should", new String[]{"be", "have", "not"});
        BIGRAMS.put("be", new String[]{"able", "a", "the"});
        BIGRAMS.put("able", new String[]{"to", "for", "in"});
        BIGRAMS.put("to", new String[]{"be", "the", "do"});
        BIGRAMS.put("thank", new String[]{"you", "so", "god"});
        BIGRAMS.put("thanks", new String[]{"for", "a", "bro"});
        BIGRAMS.put("good", new String[]{"morning", "night", "idea"});
        BIGRAMS.put("how", new String[]{"are", "is", "to"});
        BIGRAMS.put("are", new String[]{"you", "we", "they"});
        BIGRAMS.put("can", new String[]{"you", "i", "we"});
        BIGRAMS.put("do", new String[]{"you", "not", "it"});
        BIGRAMS.put("what", new String[]{"is", "are", "do"});
        BIGRAMS.put("this", new String[]{"is", "was", "one"});
        BIGRAMS.put("that", new String[]{"is", "was", "will"});
        BIGRAMS.put("in", new String[]{"the", "a", "this"});
        BIGRAMS.put("on", new String[]{"the", "my", "this"});
        BIGRAMS.put("for", new String[]{"the", "you", "me"});
        BIGRAMS.put("of", new String[]{"the", "this", "all"});
        BIGRAMS.put("please", new String[]{"send", "let", "check"});
        BIGRAMS.put("i'm", new String[]{"not", "going", "good"});
        BIGRAMS.put("you", new String[]{"are", "can", "have"});
        BIGRAMS.put("we", new String[]{"are", "can", "will"});
        // Hinglish bigrams
        BIGRAMS.put("kya", new String[]{"hai", "ho", "kar"});
        BIGRAMS.put("kaise", new String[]{"ho", "hai", "hain"});
        BIGRAMS.put("thik", new String[]{"hai", "hoon", "hu"});
        BIGRAMS.put("theek", new String[]{"hai", "hoon", "hu"});
        BIGRAMS.put("acha", new String[]{"hai", "lag", "tha"});
        BIGRAMS.put("bahut", new String[]{"acha", "badiya", "mast"});
        BIGRAMS.put("bhai", new String[]{"kya", "kaise", "tera"});
        BIGRAMS.put("nahi", new String[]{"hai", "ho", "tha"});
        BIGRAMS.put("phir", new String[]{"milte", "se", "bhi"});
    }

    public static void init(final Context ctx) {
        if (initialized || loading || ctx == null) return;
        loading = true;
        final Context appCtx = ctx.getApplicationContext();
        new Thread(() -> {
            try {
                // Load learned personal words
                SharedPreferences sp = appCtx.getSharedPreferences(KeyboardPrefs.PREF_NAME, Context.MODE_PRIVATE);
                String saved = sp.getString("learned_words", "");
                List<String> newLearned = new ArrayList<>();
                if (!saved.isEmpty()) {
                    for (String s : saved.split(",")) {
                        String t = s.trim().toLowerCase();
                        if (t.length() >= 2 && !newLearned.contains(t)) newLearned.add(t);
                    }
                }

                // Load 10,000-word frequency dictionary from assets
                List<String> loadedAll = new ArrayList<>(10200);
                Map<String, Integer> loadedRank = new HashMap<>(12000);
                @SuppressWarnings("unchecked")
                List<String>[] loadedBuckets = new ArrayList[26];
                for (int i = 0; i < 26; i++) loadedBuckets[i] = new ArrayList<>(500);

                InputStream is = appCtx.getAssets().open("en_words.txt");
                BufferedReader br = new BufferedReader(new InputStreamReader(is, "UTF-8"));
                String line;
                Set<String> seen = new HashSet<>(12000);
                while ((line = br.readLine()) != null) {
                    String w = line.trim().toLowerCase();
                    if (w.isEmpty() || !seen.add(w)) continue;
                    loadedRank.put(w, loadedAll.size());
                    loadedAll.add(w);
                    char c = w.charAt(0);
                    if (c >= 'a' && c <= 'z') loadedBuckets[c - 'a'].add(w);
                }
                br.close();

                synchronized (WordEngine.class) {
                    LEARNED.clear();
                    LEARNED.addAll(newLearned);
                    ALL_WORDS.clear();
                    ALL_WORDS.addAll(loadedAll);
                    WORD_SET.clear();
                    WORD_SET.addAll(seen);
                    WORD_RANK.clear();
                    WORD_RANK.putAll(loadedRank);
                    for (int i = 0; i < 26; i++) {
                        BUCKETS[i].clear();
                        BUCKETS[i].addAll(loadedBuckets[i]);
                    }
                    initialized = true;
                }
            } catch (Exception ignored) {
            } finally {
                loading = false;
            }
        }).start();
    }

    public static void learnWord(Context ctx, String word) {
        if (ctx == null || word == null) return;
        String w = word.trim().toLowerCase();
        if (w.length() < 2 || w.length() > 28) return;
        for (int i = 0; i < w.length(); i++) {
            char c = w.charAt(i);
            if (!Character.isLetter(c) && c != '\'') return;
        }
        synchronized (WordEngine.class) {
            LEARNED.remove(w);
            LEARNED.add(0, w);
            if (LEARNED.size() > 400) LEARNED.remove(LEARNED.size() - 1);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < Math.min(LEARNED.size(), 200); i++) {
                if (i > 0) sb.append(',');
                sb.append(LEARNED.get(i));
            }
            ctx.getSharedPreferences(KeyboardPrefs.PREF_NAME, Context.MODE_PRIVATE)
               .edit().putString("learned_words", sb.toString()).apply();
        }
    }

    private static void addToBuckets(String w) {
        String lw = w.toLowerCase();
        ALL_WORDS.add(lw);
        WORD_SET.add(lw);
        char c = lw.charAt(0);
        if (c >= 'a' && c <= 'z') BUCKETS[c - 'a'].add(lw);
    }

    public static List<String> nextWordSuggest(String prevWord) {
        List<String> out = new ArrayList<>();
        if (prevWord == null || prevWord.isEmpty()) return out;
        String[] arr = BIGRAMS.get(prevWord.toLowerCase());
        if (arr != null) {
            for (String s : arr) out.add(s);
        }
        return out;
    }

    /**
     * Returns a high-confidence auto-correction for a completed word (on Space or punctuation),
     * or null if the word is already valid / no confident match exists.
     */
    public static String getAutoCorrect(String word) {
        if (word == null || word.length() < 2 || word.length() > 24) return null;
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            if (!Character.isLetter(c) && c != '\'') return null;
        }
        String lw = word.toLowerCase();
        boolean cap = Character.isUpperCase(word.charAt(0));
        boolean allCaps = word.length() > 1 && word.equals(word.toUpperCase());

        // 1. Always respect user's learned/undone words & common Hinglish words first!
        synchronized (WordEngine.class) {
            if (LEARNED.contains(lw) || HINGLISH_KEEP.contains(lw)) return null;
        }

        // 2. Apply exact common typo / contraction fixes (e.g. "dont" -> "don't", "teh" -> "the")
        String common = COMMON_TYPOS.get(lw);
        if (common != null && !common.equals(word)) {
            if (common.startsWith("I'")) return allCaps ? common.toUpperCase() : common;
            return formatCase(common, cap, allCaps);
        }

        synchronized (WordEngine.class) {
            // 3. Skip if already a known dictionary word
            if (WORD_SET.contains(lw)) return null;

            // 4. Only fuzzy auto-correct unknown words with >= 4 letters (avoids mangling short Hinglish/names)
            if (lw.length() < 4) return null;

            // 5. Closest high-frequency 1-edit match in same first-letter bucket
            char first = lw.charAt(0);
            if (first >= 'a' && first <= 'z') {
                List<String> bucket = BUCKETS[first - 'a'];
                int checked = 0;
                for (String w : bucket) {
                    if (Math.abs(w.length() - lw.length()) > 1) continue;
                    if (editDistanceAtMost1(lw, w)) {
                        return formatCase(w, cap, allCaps);
                    }
                    if (++checked > 2000) break;
                }
            }

            // 6. Check top 1,500 words across all buckets (catches swapped first letters like "hte" -> "the")
            int limit = Math.min(ALL_WORDS.size(), 1500);
            for (int i = 0; i < limit; i++) {
                String w = ALL_WORDS.get(i);
                if (Math.abs(w.length() - lw.length()) > 1) continue;
                if (editDistanceAtMost1(lw, w)) {
                    return formatCase(w, cap, allCaps);
                }
            }
        }
        return null;
    }

    public static List<String> suggest(String prefix) {
        List<String> out = new ArrayList<>();
        if (prefix == null || prefix.isEmpty()) return out;

        String lp = prefix.toLowerCase();
        boolean cap = Character.isUpperCase(prefix.charAt(0));
        boolean allCaps = prefix.length() > 1 && prefix.equals(prefix.toUpperCase());

        LinkedHashSet<String> matches = new LinkedHashSet<>();

        // 0. Exact common typo / contraction fix first
        String common = COMMON_TYPOS.get(lp);
        if (common != null) {
            matches.add(common.startsWith("I'") ? (allCaps ? common.toUpperCase() : common) : formatCase(common, cap, allCaps));
        }

        synchronized (WordEngine.class) {
            // 1. Personal learned words first
            for (String w : LEARNED) {
                if (w.startsWith(lp)) {
                    matches.add(formatCase(w, cap, allCaps));
                    if (matches.size() >= 3) break;
                }
            }

            // 2. Exact dictionary match comes right before longer completions
            if (matches.size() < 3 && (WORD_SET.contains(lp) || HINGLISH_KEEP.contains(lp))) {
                matches.add(formatCase(lp, cap, allCaps));
            }

            // 3. Frequency-ranked prefix matches from 10k dictionary
            if (matches.size() < 3) {
                char first = lp.charAt(0);
                if (first >= 'a' && first <= 'z') {
                    List<String> bucket = BUCKETS[first - 'a'];
                    for (String w : bucket) {
                        if (w.startsWith(lp)) {
                            matches.add(formatCase(w, cap, allCaps));
                            if (matches.size() >= 3) break;
                        }
                    }
                }
            }

            // 4. Fuzzy 1-edit typo correction (same first-letter bucket, faster cap)
            if (matches.size() < 3 && lp.length() >= 3 && lp.length() <= 16) {
                char first = lp.charAt(0);
                if (first >= 'a' && first <= 'z') {
                    List<String> bucket = BUCKETS[first - 'a'];
                    int checked = 0;
                    for (String w : bucket) {
                        if (Math.abs(w.length() - lp.length()) > 1) continue;
                        if (editDistanceAtMost1(lp, w)) {
                            matches.add(formatCase(w, cap, allCaps));
                            if (matches.size() >= 3) break;
                        }
                        if (++checked > 800) break;
                    }
                }
            }

            // 5. Fallback cross-bucket 1-edit search for first-letter typos
            if (matches.isEmpty() && lp.length() >= 3 && lp.length() <= 12) {
                int limit = Math.min(ALL_WORDS.size(), 900);
                for (int i = 0; i < limit; i++) {
                    String w = ALL_WORDS.get(i);
                    if (Math.abs(w.length() - lp.length()) > 1) continue;
                    if (editDistanceAtMost1(lp, w)) {
                        matches.add(formatCase(w, cap, allCaps));
                        if (matches.size() >= 3) break;
                    }
                }
            }
        }

        List<String> list = new ArrayList<>(matches);
        String split = trySplitMissingSpace(lp);
        if (split != null) {
            String formattedSplit = formatCase(split, cap, allCaps);
            list.remove(formattedSplit);
            // Put split suggestion as secondary (never hijack the user's exact word as primary)
            if (list.isEmpty()) list.add(formattedSplit);
            else list.add(1, formattedSplit);
        }
        String primary = list.size() > 0 ? list.get(0) : prefix;
        String left = list.size() > 1 ? list.get(1) : "";
        String right = list.size() > 2 ? list.get(2) : "";
        if (left.isEmpty() && !primary.equalsIgnoreCase(prefix)) {
            left = prefix;
        }
        out.add(left);
        out.add(primary);
        out.add(right);
        return out;
    }

    private static boolean hasCommonEnglishSuffix(String lw) {
        return lw.endsWith("ing") || lw.endsWith("ed") || lw.endsWith("ly")
                || lw.endsWith("er") || lw.endsWith("est") || lw.endsWith("tion")
                || lw.endsWith("sion") || lw.endsWith("ment") || lw.endsWith("ness")
                || lw.endsWith("ful") || lw.endsWith("less") || lw.endsWith("able")
                || lw.endsWith("ible");
    }

    private static String trySplitMissingSpace(String lw) {
        if (lw == null || lw.length() < 5 || lw.length() > 18) return null;
        if (WORD_SET.contains(lw) || LEARNED.contains(lw) || HINGLISH_KEEP.contains(lw)) return null;
        if (hasCommonEnglishSuffix(lw)) return null;

        // O(1) rank lookup so suggestions never stall fast typing.
        // Only suggest very obvious missing-space pairs of high-frequency standalone words.
        for (int i = 2; i <= lw.length() - 3; i++) {
            String a = lw.substring(0, i);
            String b = lw.substring(i);
            if (b.equals("ing") || b.equals("ion") || b.equals("ment") || b.equals("ness") || b.equals("able")) continue;
            Integer rankA = WORD_RANK.get(a);
            Integer rankB = WORD_RANK.get(b);
            if (rankA != null && rankB != null && rankA < 600 && rankB < 600) {
                if (a.length() >= 3 || a.equals("to") || a.equals("in") || a.equals("on") || a.equals("of")
                        || a.equals("is") || a.equals("my") || a.equals("we") || a.equals("go") || a.equals("do")
                        || a.equals("no") || a.equals("so") || a.equals("at")) {
                    return a + " " + b;
                }
            }
        }
        return null;
    }

    private static boolean editDistanceAtMost1(String a, String b) {
        int la = a.length(), lb = b.length();
        if (Math.abs(la - lb) > 1) return false;
        int i = 0, j = 0, diffs = 0;
        while (i < la && j < lb) {
            if (a.charAt(i) == b.charAt(j)) {
                i++; j++;
            } else {
                diffs++;
                if (diffs > 1) return false;
                if (la > lb) i++;
                else if (lb > la) j++;
                else {
                    // Check adjacent transposition (e.g. "teh" vs "the")
                    if (i + 1 < la && j + 1 < lb && a.charAt(i) == b.charAt(j + 1) && a.charAt(i + 1) == b.charAt(j)) {
                        i += 2; j += 2;
                    } else {
                        i++; j++;
                    }
                }
            }
        }
        if (i < la || j < lb) diffs++;
        return diffs <= 1;
    }

    private static String formatCase(String w, boolean cap, boolean allCaps) {
        if (allCaps) return w.toUpperCase();
        if (cap && !w.isEmpty()) return Character.toUpperCase(w.charAt(0)) + w.substring(1);
        return w;
    }

    public static String matchGlide(List<Character> seq) {
        if (seq == null || seq.size() < 2) return null;
        char first = Character.toLowerCase(seq.get(0));
        char last = Character.toLowerCase(seq.get(seq.size() - 1));
        Set<Character> set = new HashSet<>();
        for (char c : seq) set.add(Character.toLowerCase(c));

        String best = null;
        double bestScore = -999;
        synchronized (WordEngine.class) {
            List<String> src = (first >= 'a' && first <= 'z' && !BUCKETS[first - 'a'].isEmpty())
                    ? BUCKETS[first - 'a'] : ALL_WORDS;
            int rank = 0;
            for (String w : src) {
                rank++;
                if (w.length() < 2 || w.charAt(0) != first || w.charAt(w.length() - 1) != last) continue;
                int hits = 0;
                for (int i = 0; i < w.length(); i++) {
                    if (set.contains(w.charAt(i))) hits++;
                }
                double freqBonus = Math.max(0, 0.35 - rank * 0.0004);
                double score = (double) hits / w.length() - Math.abs(w.length() - seq.size()) * 0.08 + freqBonus;
                if (score > bestScore) {
                    bestScore = score;
                    best = w;
                }
            }
        }
        return best;
    }

    public static final Map<String, String[]> ACCENTS = new HashMap<>();
    static {
        ACCENTS.put("a", new String[]{"à","á","â","ä","æ","ã","å","ā"});
        ACCENTS.put("e", new String[]{"è","é","ê","ë","ē","ė","ę"});
        ACCENTS.put("i", new String[]{"î","ï","í","ī","į","ì"});
        ACCENTS.put("o", new String[]{"ô","ö","ò","ó","œ","ø","ō","õ"});
        ACCENTS.put("u", new String[]{"û","ü","ù","ú","ū"});
        ACCENTS.put("y", new String[]{"ÿ"});
        ACCENTS.put("s", new String[]{"ß","ś","š"});
        ACCENTS.put("n", new String[]{"ñ","ń"});
        ACCENTS.put("c", new String[]{"ç","ć","č"});
        ACCENTS.put("z", new String[]{"ž","ź","ż"});
        ACCENTS.put("l", new String[]{"ł"});
        ACCENTS.put(".", new String[]{"!","?","…",",",";",":"});
        ACCENTS.put("$", new String[]{"₹","€","£","¥","¢"});
        ACCENTS.put("-", new String[]{"–","—","•"});
    }

    public static final String[][] EMOJI_GROUPS = new String[][] {
        // 0: Smileys & Emotions
        {"😀","😃","😄","😁","😆","😅","🤣","😂","🙂","🙃","🫠","😉","😊","😇","🥰","😍","🤩","😘","😗","☺","😚","😙","🥲","😋","😛","😜","🤪","😝","🤑","🤗","🤭","🫢","🫣","🤫","🤔","🫡","🤐","🤨","😐","😑","😶","🫥","😏","😒","🙄","😬","😮‍💨","🤥","😌","😔","😪","🤤","😴","😷","🤒","🤕","🤢","🤮","🤧","🥵","🥶","🥴","😵","🤯","🤠","🥳","🥸","😎","🤓","🧐","😕","🫤","😟","🙁","☹","😮","😯","😲","😳","🥺","🥹","😦","😧","😨","😰","😥","😢","😭","😱","😖","😣","😞","😓","😩","😫","🥱","😤","😡","😠","🤬","😈","👿","💀","☠","💩","🤡","👹","👺","👻","👽","👾","🤖","😺","😸","😹","😻","😼","😽","🙀","😿","😾"},
        // 1: Gestures, Hands & People
        {"👋","🤚","🖐","✋","🖖","🫱","🫲","🫳","🫴","👌","🤌","🤏","✌","🤞","🫰","🤟","🤘","🤙","👈","👉","👆","🖕","👇","☝","🫵","👍","👎","✊","👊","🤛","🤜","👏","🙌","🫶","👐","🤲","🤝","🙏","✍","💅","🤳","💪","🦾","🦵","🦶","👂","🦻","👃","🧠","🫀","🫁","🦷","🦴","👀","👁","👅","👄","🫦","👶","🧒","👦","👧","🧑","👨","👩","🧓","👴","👵","🙋","🙆","🙅","🤦","🤷","🙇","💁","💃","🕺","🏃","🚶","🧘","🫂","👥","👤"},
        // 2: Hearts, Kisses & Love
        {"❤","🧡","💛","💚","💙","🩵","💜","🤎","🖤","🩶","🤍","💔","❤‍🔥","❤‍🩹","❣","💕","💞","💓","💗","💖","💘","💝","💟","☮","✝","☪","🕉","☸","✡","🔯","💋","💌","💐","🌹","🥀","🌺","🌷","🌸","💮","💍","💎","💒","🫶","😍","🥰","😘"},
        // 3: Animals & Nature
        {"🐶","🐱","🐭","🐹","🐰","🦊","🐻","🐼","🐻‍❄","🐨","🐯","🦁","🐮","🐷","🐸","🐵","🙈","🙉","🙊","🐒","🐔","🐧","🐦","🐤","🐣","🐥","🦆","🦅","🦉","🦇","🐺","🐗","🐴","🦄","🐝","🪱","🐛","🦋","🐌","🐞","🐜","🪰","🪲","🪳","🦟","🦗","🕷","🕸","🦂","🐢","🐍","🦎","🦖","🦕","🐙","🦑","🦐","🦞","🦀","🐡","🐠","🐟","🐬","🐳","🐋","🦈","🐊","🐅","🐆","🦓","🦍","🦧","🐘","🦛","🦏","🐪","🐫","🦒","🦘","🦬","🐃","🐂","🐄","🐎","🦌","🐕","🐩","🐈","🐓","🦃","🦚","🦜","🦢","🦩","🕊","🐇","🦝","🦨","🦡","🦫","🦦","🦥","🐁","🐀","🐿","🦔","🌵","🎄","🌲","🌳","🌴","🌱","🌿","☘","🍀","🍁","🍂","🍃","🌻","🌼","🌷","🌾"},
        // 4: Food & Drink
        {"🍏","🍎","🍐","🍊","🍋","🍌","🍉","🍇","🍓","🫐","🍈","🍒","🍑","🥭","🍍","🥥","🥝","🍅","🍆","🥑","🥦","🥬","🥒","🌶","🫑","🌽","🥕","🫒","🧄","🧅","🥔","🍠","🥐","🥯","🍞","🥖","🥨","🧀","🥚","🍳","🧈","🥞","🧇","🥓","🥩","🍗","🍖","🌭","🍔","🍟","🍕","🫓","🥪","🥙","🧆","🌮","🌯","🥗","🥘","🍝","🍜","🍲","🍛","🍣","🍱","🥟","🍤","🍙","🍚","🍘","🍥","🥠","🍢","🍡","🍧","🍨","🍦","🥧","🧁","🍰","🎂","🍮","🍭","🍬","🍫","🍿","🍩","🍪","🌰","🥜","🍯","🥛","☕","🫖","🍵","🧃","🥤","🧋","🍺","🍻","🥂","🍷","🥃","🍸","🍹","🧉","🧊"},
        // 5: Activities, Sports & Travel
        {"⚽","🏀","🏈","⚾","🥎","🎾","🏐","🏉","🥏","🎱","🪀","🏓","🏸","🏒","🏑","🏏","🥅","⛳","🪁","🏹","🎣","🤿","🥊","🥋","🛹","🛼","🛷","⛸","🎿","🏆","🥇","🥈","🥉","🏅","🎖","🎗","🎫","🎟","🎪","🎭","🎨","🎬","🎤","🎧","🎼","🎹","🥁","🎷","🎺","🎸","🪕","🎻","🎲","♟","🎯","🎳","🎮","🕹","🧩","🚗","🚕","🚙","🚌","🚎","🏎","🚓","🚑","🚒","🚐","🚚","🚜","🛵","🏍","🚲","🛴","✈","🚀","🛸","🚁","⛵","🚢","🚆","🚇","🏠","🏡","🏢","🏫","🏥","🏦","🏨","🏪","🏰","🗽","🗼","⛰","🌋","🏖","🏝","🏕"},
        // 6: Objects, Tech, Weather & Energy
        {"🔥","✨","⭐","🌟","💫","💥","💢","💦","💨","⚡","☀","🌤","⛅","🌥","☁","🌦","🌧","⛈","🌩","🌨","❄","☃","⛄","🌬","🌈","☂","☔","💧","🌊","🎉","🎊","🎈","🎁","🎀","📱","📲","💻","⌨","🖥","🖨","🖱","💾","💿","📀","📷","📸","📹","🎥","📞","☎","📺","📻","⏱","⏲","⏰","⌛","⏳","🔋","🔌","💡","🔦","🕯","💸","💵","💴","💶","💷","💰","💳","💎","⚖","🔧","🔨","⚙","🔒","🔓","🔑","🗝","🔗","📎","✂","📌","📍","📝","✏","📖","📚","🔍","🔎","📢","📣","🔔","🔕"},
        // 7: Flags, Currency & Symbols
        {"🇮🇳","🇺🇸","🇬🇧","🇨🇦","🇦🇺","🇩🇪","🇫🇷","🇯🇵","🇰🇷","🇨🇳","🇷🇺","🇧🇷","🇮🇹","🇪🇸","🇲🇽","🇸🇬","🇦🇪","🇸🇦","🇳🇵","🇱🇰","🇧🇩","🇵🇰","🇿🇦","🇳🇿","✅","☑","✔","❌","❎","➕","➖","✖","➗","💯","‼","⁉","❓","❔","❕","❗","⚠","🚫","⭕","🔴","🟠","🟡","🟢","🔵","🟣","⚫","⚪","🟤","₹","$","€","£","¥","¢"},
        // 8: Big Animated Emojis (4-column oversized animated grid)
        {"😂","🤣","😍","🥰","😘","😎","🥳","🤯","😭","😱","🤩","🥺","🤗","😜","🤪","😇","😡","🤬","😈","💀","👻","🤡","🔥","💯","❤","💖","💔","🫶","👍","👎","🙏","👏","🤝","💪","🎉","🎊","🚀","⭐","✨","👑"}
    };
    public static final int BIG_EMOJI_CAT = 8;
    public static final String[] EMOJI_CAT_LABELS = {"😀", "👍", "❤", "🐶", "🍕", "⚽", "🔥", "🇮🇳", "🌟"};
}
