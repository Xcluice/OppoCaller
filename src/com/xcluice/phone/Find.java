package com.xcluice.phone;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Search matching shared by the dialpad and the search box. Blind to accents, case and number formatting,
 * takes words in any order, understands initials ("js" finds John Smith) and forgives a typo.
 * Every match returns a rank, lower is better:
 * 0 name starts with it, 1 a word or the initials start with it, 2 number starts with it,
 * 3 inside the name, 4 inside the number, 5 close to a word (typo).
 */
final class Find {
    private static final String KEYS = "22233344455566677778889999";

    private Find() {}

    /** Lowercase, accents removed, so "José" and "jose" are the same. */
    static String fold(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFD);
        StringBuilder b = new StringBuilder(n.length());
        for (int i = 0; i < n.length(); i++) {
            char c = n.charAt(i);
            if (Character.getType(c) != Character.NON_SPACING_MARK) b.append(c);
        }
        return b.toString().toLowerCase(Locale.ROOT);
    }

    /** Only the digits, including digits from other scripts, written as 0-9. */
    static String digits(String s) {
        StringBuilder b = new StringBuilder();
        if (s != null) {
            for (int i = 0; i < s.length(); i++) {
                int d = Character.digit(s.charAt(i), 10);
                if (d >= 0) b.append((char) ('0' + d));
            }
        }
        return b.toString();
    }

    /** The last nine digits, which identify a number with or without its country code. */
    static String tail(String digits) {
        return digits.length() > 9 ? digits.substring(digits.length() - 9) : digits;
    }

    /** True for "0300 123", "+92-300" and so on: digits and number punctuation only. */
    static boolean numberLike(String q) {
        boolean digit = false;
        for (int i = 0; i < q.length(); i++) {
            char c = q.charAt(i);
            if (Character.digit(c, 10) >= 0) digit = true;
            else if ("+-() .#*".indexOf(c) < 0) return false;
        }
        return digit;
    }

    static String[] words(String folded) {
        String t = folded.trim();
        return t.length() == 0 ? new String[0] : t.split("\\s+");
    }

    static List<String> tokens(String folded) {
        List<String> out = new ArrayList<String>();
        int from = -1;
        for (int i = 0; i <= folded.length(); i++) {
            boolean in = i < folded.length() && Character.isLetterOrDigit(folded.charAt(i));
            if (in && from < 0) from = i;
            if (!in && from >= 0) {
                out.add(folded.substring(from, i));
                from = -1;
            }
        }
        return out;
    }

    /** The keys you would press to type this word on a phone keypad. */
    static String t9(String word) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            if (c >= 'a' && c <= 'z') b.append(KEYS.charAt(c - 'a'));
            else if (c >= '0' && c <= '9') b.append(c);
        }
        return b.toString();
    }

    /** Dialpad digits against a name: from the first word, from a later word, or from the initials. */
    static int dial(String name, String d) {
        List<String> t = tokens(name);
        for (int i = 0; i < t.size(); i++) {
            StringBuilder s = new StringBuilder();
            for (int j = i; j < t.size(); j++) s.append(t9(t.get(j)));
            if (s.toString().startsWith(d)) return i == 0 ? 0 : 1;
        }
        if (d.length() >= 2 && t.size() >= 2) {
            StringBuilder ini = new StringBuilder();
            for (String w : t) ini.append(t9(w.substring(0, 1)));
            if (ini.toString().startsWith(d)) return 1;
        }
        return -1;
    }

    /** Typed words against a name, in any order, each word a start of a word, inside the name, or a near miss. */
    static int text(String name, String[] q) {
        if (q.length == 0) return 0;
        List<String> w = tokens(name);
        int worst = 0;
        for (int i = 0; i < q.length; i++) {
            String t = q[i];
            int cat = -1;
            if (i == 0 && name.startsWith(t)) cat = 0;
            else {
                for (String x : w) if (x.startsWith(t)) cat = 1;
                if (cat < 0 && name.contains(t)) cat = 3;
                if (cat < 0 && t.length() >= 4) {
                    for (String x : w) if (near(t, x)) cat = 5;
                }
            }
            if (cat < 0) return initials(w, q);
            worst = Math.max(worst, cat);
        }
        return worst;
    }

    private static int initials(List<String> w, String[] q) {
        if (q.length != 1 || q[0].length() < 2 || w.size() < 2) return -1;
        StringBuilder ini = new StringBuilder();
        for (String x : w) ini.append(x.charAt(0));
        return ini.toString().startsWith(q[0]) ? 1 : -1;
    }

    /** Is the typed word one slip (a wrong, missing, extra or swapped letter) away from the start of this word? */
    static boolean near(String t, String word) {
        for (int len = t.length() - 1; len <= t.length() + 1; len++) {
            if (len >= 3 && len <= word.length() && within1(t, word.substring(0, len))) return true;
        }
        return false;
    }

    static boolean within1(String a, String b) {
        int la = a.length(), lb = b.length();
        if (Math.abs(la - lb) > 1) return false;
        int i = 0;
        while (i < la && i < lb && a.charAt(i) == b.charAt(i)) i++;
        if (i == la && i == lb) return true;
        if (la == lb) {
            if (a.substring(i + 1).equals(b.substring(i + 1))) return true;
            return i + 1 < la && a.charAt(i) == b.charAt(i + 1) && a.charAt(i + 1) == b.charAt(i)
                    && a.substring(i + 2).equals(b.substring(i + 2));
        }
        if (la > lb) return a.substring(i + 1).equals(b.substring(i));
        return b.substring(i + 1).equals(a.substring(i));
    }

    /** Digits against a stored number. 0300... also finds +92300..., whatever the spaces and dashes. */
    static int number(String stored, String q) {
        if (q.length() == 0 || stored.length() == 0) return -1;
        if (stored.startsWith(q)) return 2;
        if (stored.contains(q)) return 4;
        if (q.length() > 3 && q.charAt(0) == '0') {
            String local = q.substring(1);
            if (stored.endsWith(local)) return 2;
            if (stored.contains(local)) return 4;
        }
        return -1;
    }

    // Folded names and digits are worked out once per contact, not on every keystroke.

    static String name(Data.Contact k) {
        if (k.folded == null) k.folded = fold(k.name);
        return k.folded;
    }

    static String[] numbers(Data.Contact k) {
        if (k.numDigits == null) {
            String[] a = new String[k.numbers.size()];
            for (int i = 0; i < a.length; i++) a[i] = digits(k.numbers.get(i));
            k.numDigits = a;
        }
        return k.numDigits;
    }

    static String name(Data.Entry e) {
        if (e.folded == null) e.folded = fold(e.name);
        return e.folded;
    }

    static String digits(Data.Entry e) {
        if (e.numDigits == null) e.numDigits = digits(e.number);
        return e.numDigits;
    }
}
