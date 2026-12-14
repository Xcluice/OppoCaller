package com.xcluice.phone;

import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.StyleSpan;

/** Bolds the part of a name that matched what was typed. */
final class Hilite {
    private Hilite() {}

    static CharSequence of(String name, String[] words) {
        if (words == null || words.length == 0) return name;
        String f = Find.fold(name);
        if (f.length() != name.length()) return name;
        SpannableString s = new SpannableString(name);
        boolean any = false;
        for (String t : words) {
            int at = f.indexOf(t);
            while (at > 0 && Character.isLetterOrDigit(f.charAt(at - 1))) {
                int next = f.indexOf(t, at + 1);
                if (next < 0) break;
                at = next;
            }
            if (at < 0) continue;
            s.setSpan(new StyleSpan(Typeface.BOLD), at, at + t.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            any = true;
        }
        return any ? s : name;
    }
}
