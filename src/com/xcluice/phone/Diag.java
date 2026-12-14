package com.xcluice.phone;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Build;
import android.telecom.TelecomManager;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** A small on-device record of what the call service did, so a fallback to the system phone can be explained. */
final class Diag {
    private static final String EVENTS = "events.txt", CRASH = "crash.txt";
    private static final int MAX = 40000;

    private static String stamp() { return new SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(new Date()); }

    private static Intent battery(Context c) {
        try {
            return c.getApplicationContext().registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        } catch (Throwable t) {
            return null;
        }
    }

    /** Battery percent, or -1 when unknown. */
    static int level(Context c) {
        Intent i = battery(c);
        if (i == null) return -1;
        int l = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), s = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        return l < 0 || s <= 0 ? -1 : l * 100 / s;
    }

    /** True at 15% or less when not charging. Extras such as the flash blink are skipped then. */
    static boolean lowBattery(Context c) {
        Intent i = battery(c);
        if (i == null) return false;
        int l = level(c);
        return l >= 0 && l <= 15 && i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) == 0;
    }

    private static synchronized void append(Context c, String name, String text) {
        try {
            File f = new File(c.getApplicationContext().getFilesDir(), name);
            if (f.length() > MAX) {
                String old = read(c, name, MAX / 2);
                FileOutputStream w = new FileOutputStream(f, false);
                w.write(old.getBytes("UTF-8"));
                w.close();
            }
            FileOutputStream o = new FileOutputStream(f, true);
            o.write(text.getBytes("UTF-8"));
            o.close();
        } catch (Throwable ignored) {
        }
    }

    static void log(Context c, String msg) {
        append(c, EVENTS, stamp() + " | " + level(c) + "% | " + msg + "\n");
    }

    static void crash(Context c, String where, Throwable t) {
        StringWriter s = new StringWriter();
        t.printStackTrace(new PrintWriter(s));
        append(c, CRASH, stamp() + " | " + level(c) + "% | " + where + "\n" + s + "\n");
        log(c, "error in " + where + ": " + t);
    }

    static String defaultDialer(Context c) {
        try {
            return ((TelecomManager) c.getSystemService(Context.TELECOM_SERVICE)).getDefaultDialerPackage();
        } catch (Throwable t) {
            return "unknown";
        }
    }

    private static String read(Context c, String name, int tail) {
        try {
            File f = new File(c.getApplicationContext().getFilesDir(), name);
            if (!f.exists()) return "";
            FileInputStream in = new FileInputStream(f);
            long skip = Math.max(0, f.length() - tail);
            in.skip(skip);
            byte[] b = new byte[(int) (f.length() - skip)];
            int n = 0;
            while (n < b.length) {
                int r = in.read(b, n, b.length - n);
                if (r < 0) break;
                n += r;
            }
            in.close();
            return new String(b, 0, n, "UTF-8");
        } catch (Throwable t) {
            return "";
        }
    }

    private static String reasonName(int r) {
        switch (r) {
            case 1: return "exited by itself";
            case 2: return "killed by a signal";
            case 3: return "killed for low memory";
            case 4: return "crashed";
            case 5: return "native crash";
            case 6: return "not responding";
            case 7: return "failed to start";
            case 8: return "permission changed";
            case 9: return "used too many resources";
            case 10: return "stopped by you";
            case 11: return "force-stopped";
            case 12: return "a dependency died";
            case 13: return "other";
            case 14: return "frozen by the system";
            case 15: return "package state changed";
            case 16: return "app updated";
            default: return "code " + r;
        }
    }

    /** Why Android says this app's process last ended. Newer than the compile SDK, so reached by reflection. */
    static String exits(Context c) {
        if (Build.VERSION.SDK_INT < 30) return "Not available on this Android version.\n";
        StringBuilder out = new StringBuilder();
        try {
            ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
            List<?> all = (List<?>) ActivityManager.class.getMethod("getHistoricalProcessExitReasons",
                    String.class, int.class, int.class).invoke(am, c.getPackageName(), 0, 6);
            for (Object o : all) {
                Class<?> k = o.getClass();
                int reason = (Integer) k.getMethod("getReason").invoke(o);
                long when = (Long) k.getMethod("getTimestamp").invoke(o);
                Object why = k.getMethod("getDescription").invoke(o);
                out.append(new SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(new Date(when))).append(" | ")
                        .append(reasonName(reason)).append(why == null ? "" : " | " + why).append("\n");
            }
        } catch (Throwable t) {
            out.append("Could not read: ").append(t).append("\n");
        }
        return out.length() == 0 ? "Nothing recorded.\n" : out.toString();
    }

    static String report(Context c) {
        StringBuilder s = new StringBuilder();
        s.append("Xcluice Phone ").append(BuildInfo.VERSION).append("\n");
        s.append("Android ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append("), ")
                .append(Build.MANUFACTURER).append(" ").append(Build.MODEL).append("\n");
        s.append("Battery now: ").append(level(c)).append("%\n");
        s.append("Default phone app: ").append(defaultDialer(c)).append("\n\n");
        s.append("WHY ANDROID LAST STOPPED THE APP\n").append(exits(c)).append("\n");
        String crash = read(c, CRASH, 4000);
        s.append("LAST CRASHES\n").append(crash.length() == 0 ? "None recorded.\n" : crash).append("\n");
        String events = read(c, EVENTS, 6000);
        s.append("CALL SERVICE EVENTS\n").append(events.length() == 0 ? "None recorded.\n" : events);
        return s.toString();
    }

    static void clear(Context c) {
        new File(c.getApplicationContext().getFilesDir(), EVENTS).delete();
        new File(c.getApplicationContext().getFilesDir(), CRASH).delete();
    }
}
