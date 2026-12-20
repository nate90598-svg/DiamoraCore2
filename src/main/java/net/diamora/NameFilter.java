package net.diamora;

import java.util.List;

/** Blocks slurs and strong profanity in /nick and /rename. Mild insults (idiot, etc.) are allowed. */
public final class NameFilter {
    private NameFilter() {}

    public static final List<String> DEFAULTS = List.of(
            "nigger", "nigga", "niga", "niger", "neeger", "nigr", "nigg",
            "faggot", "fuck", "shit", "bitch", "cunt", "pussy", "vagina", "penis", "dick", "sex",
            "whore", "slut", "twat", "retard", "tranny", "chink", "kike", "asshole", "porn");

    private static String normalize(String s) {
        StringBuilder sb = new StringBuilder();
        for (char c : s.toLowerCase().toCharArray()) {
            switch (c) {
                case '0' -> sb.append('o');
                case '1', '!', '|' -> sb.append('i');
                case '3' -> sb.append('e');
                case '4', '@' -> sb.append('a');
                case '5', '$' -> sb.append('s');
                case '7' -> sb.append('t');
                case '8' -> sb.append('b');
                default -> { if (c >= 'a' && c <= 'z') sb.append(c); }
            }
        }
        return sb.toString();
    }

    private static String collapse(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) if (i == 0 || s.charAt(i) != s.charAt(i - 1)) sb.append(s.charAt(i));
        return sb.toString();
    }

    /** Catches leetspeak (n1gg3r), spacing/symbols (f.u.c.k), colour codes and stretched letters (shhhit). */
    public static boolean isBlocked(Diamora pl, String input) {
        String clean = input.replaceAll("(?i)[&\u00A7][0-9a-fk-orx]", "");
        String n = normalize(clean);
        String c = collapse(n);
        List<String> words = pl.getConfig().contains("blocked-words") ? pl.getConfig().getStringList("blocked-words") : DEFAULTS;
        for (String w : words) {
            String word = normalize(w);
            if (word.isEmpty()) continue;
            if (n.contains(word) || c.contains(collapse(word))) return true;
        }
        return false;
    }
}
