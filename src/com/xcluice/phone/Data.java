package com.xcluice.phone;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.provider.CallLog;
import android.provider.ContactsContract;
import android.telecom.TelecomManager;
import android.widget.Toast;
import java.util.*;

final class Data {
    static final class Contact {
        long id;
        String lookup, name = "", photo;
        boolean starred;
        final List<String> numbers = new ArrayList<String>();
        String folded;          // search caches, see Find
        String[] numDigits;
    }

    static final class Entry {
        String number = "", name, photo;
        int type, count = 1;
        long date, duration;
        String folded, numDigits;   // search caches, see Find
    }

    static boolean can(Context c, String perm) {
        return c.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
    }

    /** Last loaded data, shown instantly while a fresh copy loads in the background. */
    static List<Contact> people;
    static List<Entry> log;
    static int version;
    private static int signature;
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    /** Reloads in the background; done runs on the UI thread. version changes only when the data does. */
    static void reload(Context c, final Runnable done) {
        final Context app = c.getApplicationContext();
        WORK.execute(new Runnable() {
            public void run() {
                final List<Contact> k = contacts(app);
                final List<Entry> l = calls(app, k);
                StringBuilder s = new StringBuilder();
                for (Contact x : k) s.append(x.id).append(x.name).append(x.photo).append(x.starred).append(x.numbers);
                for (Entry e : l) s.append(e.number).append(e.date).append(e.type).append(e.duration);
                final int now = s.toString().hashCode();
                MAIN.post(new Runnable() {
                    public void run() {
                        if (people == null || now != signature) {
                            signature = now;
                            people = k;
                            log = l;
                            version++;
                        }
                        done.run();
                    }
                });
            }
        });
    }

    static List<Contact> contacts(Context c) {
        List<Contact> out = new ArrayList<Contact>();
        if (!can(c, Manifest.permission.READ_CONTACTS)) return out;
        Map<Long, Contact> byId = new HashMap<Long, Contact>();
        Cursor q = null;
        try {
            q = c.getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    new String[]{"contact_id", "lookup", "display_name", "photo_uri", "starred", "data1"},
                    null, null, "display_name COLLATE LOCALIZED ASC");
            while (q != null && q.moveToNext()) {
                Contact k = byId.get(q.getLong(0));
                if (k == null) {
                    k = new Contact();
                    k.id = q.getLong(0);
                    k.lookup = q.getString(1);
                    k.name = q.getString(2) == null ? "" : q.getString(2);
                    k.photo = q.getString(3);
                    k.starred = q.getInt(4) == 1;
                    byId.put(k.id, k);
                    out.add(k);
                }
                String n = q.getString(5);
                if (n != null) {
                    boolean seen = false;
                    for (String have : k.numbers) if (digits(have).equals(digits(n))) seen = true;
                    if (!seen) k.numbers.add(n);
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (q != null) q.close();
        }
        return out;
    }

    /** Returns {id, name, photo_uri} for a number, or null. */
    static String[] lookup(Context c, String number) {
        if (number == null || number.length() == 0 || !can(c, Manifest.permission.READ_CONTACTS)) return null;
        Cursor q = null;
        try {
            q = c.getContentResolver().query(
                    Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)),
                    new String[]{"_id", "display_name", "photo_uri"}, null, null, null);
            if (q != null && q.moveToFirst()) return new String[]{q.getString(0), q.getString(1), q.getString(2)};
        } catch (Exception ignored) {
        } finally {
            if (q != null) q.close();
        }
        return null;
    }

    static String digits(String n) {
        String d = n.replaceAll("[^0-9]", "");
        return d.length() > 10 ? d.substring(d.length() - 10) : d;
    }

    /** The call log, newest first, with names matched from the contacts already read. */
    private static List<Entry> calls(Context c, List<Contact> known) {
        List<Entry> out = new ArrayList<Entry>();
        if (!can(c, Manifest.permission.READ_CALL_LOG)) return out;
        Map<String, Contact> byNumber = new HashMap<String, Contact>();
        for (Contact k : known) for (String n : k.numbers) byNumber.put(digits(n), k);
        Cursor q = null;
        try {
            q = c.getContentResolver().query(CallLog.Calls.CONTENT_URI,
                    new String[]{"number", "type", "date", "duration"}, null, null, "date DESC");
            while (q != null && out.size() < 600 && q.moveToNext()) {
                Entry e = new Entry();
                e.number = q.getString(0) == null ? "" : q.getString(0);
                e.type = q.getInt(1);
                e.date = q.getLong(2);
                e.duration = q.getLong(3);
                Contact k = e.number.length() == 0 ? null : byNumber.get(digits(e.number));
                if (k != null) {
                    e.name = k.name;
                    e.photo = k.photo;
                }
                out.add(e);
            }
        } catch (Exception ignored) {
        } finally {
            if (q != null) q.close();
        }
        return out;
    }

    /** Rows for the Recents tab, optionally joining calls in a row from one number. */
    static List<Entry> grouped(boolean group) {
        List<Entry> out = new ArrayList<Entry>();
        if (log == null) return out;
        for (Entry e : log) {
            Entry last = out.isEmpty() ? null : out.get(out.size() - 1);
            if (group && last != null && last.number.equals(e.number) && (last.type == 3) == (e.type == 3)) {
                last.count++;
                continue;
            }
            e.count = 1;
            out.add(e);
        }
        return out;
    }

    static List<Entry> history(String number) {
        List<Entry> out = new ArrayList<Entry>();
        if (log != null) for (Entry e : log) if (digits(e.number).equals(digits(number))) out.add(e);
        return out;
    }

    static final int ASK_CALL = 7;
    private static String waiting;

    /** Places the call that was held back while the permission was being asked for. */
    static void callAfterGrant(Activity a) {
        String number = waiting;
        waiting = null;
        if (can(a, Manifest.permission.CALL_PHONE)) call(a, number);
    }

    static String kind(int type) {
        switch (type) {
            case 1: return "Incoming";
            case 2: return "Outgoing";
            case 3: return "Missed";
            case 4: return "Voicemail";
            case 6: return "Blocked";
            case 7: return "Answered elsewhere";
            default: return "Rejected";
        }
    }

    static void call(final Activity a, String number) {
        if (number == null || number.length() == 0) return;
        if (!can(a, Manifest.permission.CALL_PHONE)) {
            waiting = number;
            a.requestPermissions(new String[]{Manifest.permission.CALL_PHONE}, ASK_CALL);
            return;
        }
        try {
            TelecomManager t = (TelecomManager) a.getSystemService(Context.TELECOM_SERVICE);
            t.placeCall(Uri.fromParts("tel", number, null), new Bundle());
        } catch (Exception e) {
            Toast.makeText(a, "Could not place the call", Toast.LENGTH_SHORT).show();
        }
    }

    static void confirm(Activity a, String title, final Runnable yes) {
        Ui.m3(new AlertDialog.Builder(a).setMessage(title).setNegativeButton("Cancel", null)
                .setPositiveButton("OK", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { yes.run(); }
                }).show());
    }
}
