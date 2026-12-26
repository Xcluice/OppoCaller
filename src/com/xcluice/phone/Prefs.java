package com.xcluice.phone;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.media.AudioAttributes;
import android.net.Uri;
import android.os.Vibrator;
import java.util.ArrayList;
import java.util.List;

/** Saved settings, vibration and the system block list. */
final class Prefs {
    // BlockedNumberContract is newer than the compile SDK, so its URI is written out.
    private static final Uri BLOCKED = Uri.parse("content://com.android.blockednumber/blocked");

    private static SharedPreferences get(Context c) { return c.getSharedPreferences("settings", Context.MODE_PRIVATE); }

    static boolean on(Context c, String key) {
        return get(c).getBoolean(key, key.equals("tones") || key.equals("group"));
    }

    static void set(Context c, String key, boolean v) { get(c).edit().putBoolean(key, v).apply(); }

    static String text(Context c, String key, String fallback) { return get(c).getString(key, fallback); }

    static void put(Context c, String key, String v) { get(c).edit().putString(key, v).apply(); }

    static String[] replies(Context c) {
        String[] d = {"Can't talk now. I'll call you later.", "I'm in a meeting.", "I'm on my way.", "Please send a message."};
        for (int i = 0; i < d.length; i++) d[i] = text(c, "reply" + i, d[i]);
        return d;
    }

    @SuppressWarnings("deprecation")
    static void buzz(Context c, int ms) {
        Vibrator v = (Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
        if (v != null) v.vibrate(ms);
    }

    /** Vibration from the call service; without a call usage Android may drop it in the background. */
    @SuppressWarnings("deprecation")
    static void buzzCall(Context c, int ms) {
        Vibrator v = (Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
        if (v != null) v.vibrate(ms, new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION_SIGNALLING).build());
    }

    /** Blocked numbers, or null when this app is not allowed to read them. */
    static List<String> blocked(Context c) {
        Cursor q = null;
        try {
            q = c.getContentResolver().query(BLOCKED, new String[]{"original_number"}, null, null, null);
            if (q == null) return null;
            List<String> out = new ArrayList<String>();
            while (q.moveToNext()) out.add(q.getString(0));
            return out;
        } catch (Exception e) {
            return null;
        } finally {
            if (q != null) q.close();
        }
    }

    static boolean isBlocked(Context c, String number) {
        List<String> all = blocked(c);
        if (all != null) for (String n : all) if (Data.digits(n).equals(Data.digits(number))) return true;
        return false;
    }

    static boolean block(Context c, String number, boolean add) {
        try {
            if (add) {
                ContentValues v = new ContentValues();
                v.put("original_number", number);
                return c.getContentResolver().insert(BLOCKED, v) != null;
            }
            List<String> all = blocked(c);
            if (all == null) return false;
            for (String n : all)
                if (Data.digits(n).equals(Data.digits(number)))
                    c.getContentResolver().delete(BLOCKED, "original_number=?", new String[]{n});
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
