package com.xcluice.phone;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.provider.CallLog;
import android.telecom.TelecomManager;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import java.util.List;

public class SettingsActivity extends Activity {
    private LinearLayout page;
    private ScrollView scroll;
    private int index;
    private boolean first;

    interface Input { void done(String value); }

    @Override protected void onCreate(Bundle b) {
        Ui.apply(this);
        super.onCreate(b);
        first = b == null;
        scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.BG);
        setContentView(scroll);
        build();
    }

    private int dp(float v) { return Ui.dp(this, v); }

    private void build() {
        final int y = scroll.getScrollY();
        scroll.removeAllViews();
        index = 0;
        page = Ui.column(this);
        page.setPadding(0, dp(2), 0, dp(32));
        scroll.addView(page);

        LinearLayout head = Ui.row(this);
        head.setPadding(dp(10), 0, dp(20), dp(4));
        ImageView back = Ui.iconButton(this, "back", Ui.INK, 0, 46, 22);
        Ui.press(back, new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });
        head.addView(back);
        TextView title = Ui.text(this, "Call settings", 26, Ui.INK);
        title.setTypeface(Ui.medium());
        title.setPadding(dp(8), 0, 0, 0);
        head.addView(title);
        page.addView(head);

        section("Display");
        toggle("dark", "Dark mode", null);
        toggle("group", "Group repeated calls", "Combine calls in a row from one number");

        section("Dialpad and calling");
        toggle("tones", "Dialpad tones", null);
        toggle("keyVibrate", "Dialpad vibration", null);
        toggle("confirm", "Confirm before calling", "Ask before calling from the lists");
        item("Speed dial", "Hold 2-9 on the dialpad. Hold 1 for voicemail", new Runnable() {
            public void run() { speedDial(); }
        });

        section("Incoming calls");
        toggle("flash", "Flash on incoming call", null);
        toggle("flip", "Flip to silence", "Turn the phone face down to stop ringing");
        toggle("autoAnswer", "Auto answer on headset", "Answers after 5 seconds with a headset connected");
        item("Quick replies", "Messages for declining a call", new Runnable() {
            public void run() { replies(); }
        });

        section("During calls");
        toggle("vibeConnect", "Vibrate when answered", "For calls you make");
        toggle("vibeEnd", "Vibrate when call ends", null);

        section("Blocking");
        toggle("blockHidden", "Block hidden numbers", null);
        toggle("blockUnknown", "Block numbers not in contacts", "You may miss important calls, such as deliveries");
        item("Blocked numbers", "View, add or remove", new Runnable() {
            public void run() { blockList(); }
        });

        section("Phone and network");
        item("SIM and calling accounts", "System setting", open(new Intent(TelecomManager.ACTION_CHANGE_PHONE_ACCOUNTS)));
        item("Call forwarding, waiting and caller ID", "System setting", open(new Intent(TelecomManager.ACTION_SHOW_CALL_SETTINGS)));
        item("Ringtone and vibration", "System setting", open(new Intent(android.provider.Settings.ACTION_SOUND_SETTINGS)));
        item("Default phone app", "System setting", open(new Intent("android.settings.MANAGE_DEFAULT_APPS_SETTINGS")));

        section("Data");
        item("Clear call history", "Deletes every entry on this phone", new Runnable() {
            public void run() { clearHistory(); }
        });
        item("Problem report", "Why the call screen stopped, if calls fell back to the system phone", new Runnable() {
            public void run() { problems(); }
        });
        item("About", "Xcluice Phone " + BuildInfo.VERSION, null);

        scroll.post(new Runnable() {
            public void run() { scroll.scrollTo(0, y); }
        });
        first = false;
    }

    private void problems() {
        final String report = Diag.report(this);
        ScrollView sv = new ScrollView(this);
        TextView t = Ui.text(this, report, 11, Ui.INK);
        t.setTypeface(android.graphics.Typeface.MONOSPACE);
        t.setTextIsSelectable(true);
        t.setPadding(dp(20), dp(8), dp(20), dp(8));
        sv.addView(t);
        Ui.m3(new AlertDialog.Builder(this).setTitle("Problem report").setView(sv)
                .setPositiveButton("Share", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                                .putExtra(Intent.EXTRA_TEXT, report), "Share report"));
                    }
                })
                .setNeutralButton("Clear", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        Diag.clear(SettingsActivity.this);
                        Toast.makeText(SettingsActivity.this, "Cleared", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Close", null).show());
    }

    private LinearLayout card;

    private void section(String s) {
        TextView t = Ui.text(this, s, 14, Ui.INK);
        t.setTypeface(Ui.medium());
        t.setPadding(dp(32), dp(24), dp(24), dp(10));
        page.addView(t);
        card = null;
    }

    /** Material 3 grouped list: large outer corners, small inner ones, 2dp gaps. */
    private LinearLayout line(String title, String sub) {
        if (card == null) {
            card = Ui.column(this);
            card.setClipToOutline(true);
            card.setBackground(Ui.round(0, dp(24)));
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
            cp.setMargins(dp(16), 0, dp(16), 0);
            page.addView(card, cp);
        }
        LinearLayout row = Ui.row(this);
        row.setMinimumHeight(dp(sub == null ? 60 : 74));
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        row.setBackground(Ui.round(Ui.dark(this) ? 0xFF1C1C1C : 0xFFF3F3F3, dp(5)));
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(Ui.material(this, iconFor(title), Ui.INK));
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(24), dp(24));
        ip.rightMargin = dp(16);
        row.addView(icon, ip);
        LinearLayout text = Ui.column(this);
        text.addView(Ui.text(this, title, 16, Ui.INK));
        if (sub != null) text.addView(Ui.text(this, sub, 14, Ui.GREY));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        p.rightMargin = dp(16);
        row.addView(text, p);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
        if (card.getChildCount() > 0) rp.topMargin = dp(2);
        card.addView(row, rp);
        if (first) Ui.enter(row, index++);
        return row;
    }

    private static int iconFor(String title) {
        switch (title) {
            case "Dark mode": return R.drawable.mi_dark_mode;
            case "Group repeated calls": return R.drawable.mi_layers;
            case "Dialpad tones": return R.drawable.mi_volume_up;
            case "Dialpad vibration": return R.drawable.mi_vibration;
            case "Confirm before calling": return R.drawable.mi_touch_app;
            case "Speed dial": return R.drawable.mi_dialpad;
            case "Flash on incoming call": return R.drawable.mi_flash_on;
            case "Flip to silence": return R.drawable.mi_screen_rotation;
            case "Auto answer on headset": return R.drawable.mi_headset_mic;
            case "Quick replies": return R.drawable.mi_chat;
            case "Vibrate when answered": return R.drawable.mi_vibration;
            case "Vibrate when call ends": return R.drawable.mi_call_end;
            case "Block hidden numbers": return R.drawable.mi_visibility_off;
            case "Block numbers not in contacts": return R.drawable.mi_person_off;
            case "Blocked numbers": return R.drawable.mi_block;
            case "SIM and calling accounts": return R.drawable.mi_sim_card;
            case "Call forwarding, waiting and caller ID": return R.drawable.mi_phone_forwarded;
            case "Ringtone and vibration": return R.drawable.mi_music_note;
            case "Default phone app": return R.drawable.mi_phone_android;
            case "Clear call history": return R.drawable.mi_delete;
            case "About": return R.drawable.mi_info;
            default: return R.drawable.mi_info;
        }
    }

    private void toggle(final String key, String title, String sub) {
        LinearLayout row = line(title, sub);
        final Ui.Toggle t = new Ui.Toggle(this, Prefs.on(this, key));
        row.addView(t, new LinearLayout.LayoutParams(dp(52), dp(32)));
        Ui.press(row, new View.OnClickListener() {
            public void onClick(View v) {
                boolean on = !Prefs.on(SettingsActivity.this, key);
                Prefs.set(SettingsActivity.this, key, on);
                t.set(on);
                if (key.equals("dark")) t.postDelayed(new Runnable() {
                    public void run() { recreate(); }
                }, 240);
            }
        });
    }

    private void item(String title, String sub, final Runnable r) {
        LinearLayout row = line(title, sub);
        if (r != null) Ui.press(row, new View.OnClickListener() {
            public void onClick(View v) { r.run(); }
        });
    }

    private Runnable open(final Intent i) {
        return new Runnable() {
            public void run() {
                try {
                    startActivity(i);
                } catch (Exception e) {
                    Toast.makeText(SettingsActivity.this, "Not available on this phone", Toast.LENGTH_SHORT).show();
                }
            }
        };
    }

    private void ask(String title, String value, int type, final Input then) {
        final EditText e = new EditText(this);
        e.setInputType(type);
        e.setText(value);
        LinearLayout box = Ui.column(this);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        box.addView(e);
        Ui.m3(new AlertDialog.Builder(this).setTitle(title).setView(box).setNegativeButton("Cancel", null)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { then.done(e.getText().toString().trim()); }
                }).show());
    }

    private void pick(String title, CharSequence[] items, DialogInterface.OnClickListener l) {
        Ui.m3(new AlertDialog.Builder(this).setTitle(title).setItems(items, l).setNegativeButton("Close", null).show());
    }

    private void speedDial() {
        final CharSequence[] all = new CharSequence[8];
        for (int i = 0; i < 8; i++) all[i] = (i + 2) + "   " + Prefs.text(this, "speed" + (i + 2), "Not set");
        pick("Speed dial", all, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, final int which) {
                final String key = "speed" + (which + 2);
                ask("Number for key " + (which + 2) + " (empty to remove)", Prefs.text(SettingsActivity.this, key, ""),
                        InputType.TYPE_CLASS_PHONE, new Input() {
                    public void done(String v) {
                        // Removing the key lets the list show "Not set" again.
                        if (v.length() == 0) getSharedPreferences("settings", MODE_PRIVATE).edit().remove(key).apply();
                        else Prefs.put(SettingsActivity.this, key, v);
                    }
                });
            }
        });
    }

    private void replies() {
        final String[] all = Prefs.replies(this);
        pick("Quick replies", all, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, final int which) {
                ask("Edit reply", all[which], InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, new Input() {
                    public void done(String v) {
                        if (v.length() > 0) Prefs.put(SettingsActivity.this, "reply" + which, v);
                    }
                });
            }
        });
    }

    private void blockList() {
        final List<String> all = Prefs.blocked(this);
        if (all == null) {
            Toast.makeText(this, "Set this as your default phone app first", Toast.LENGTH_LONG).show();
            return;
        }
        final CharSequence[] items = new CharSequence[all.size() + 1];
        items[0] = "+ Add a number";
        for (int i = 0; i < all.size(); i++) items[i + 1] = all.get(i);
        pick("Blocked numbers", items, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, final int which) {
                if (which == 0) ask("Block number", "", InputType.TYPE_CLASS_PHONE, new Input() {
                    public void done(String v) {
                        if (v.length() > 0) Prefs.block(SettingsActivity.this, v, true);
                    }
                });
                else Data.confirm(SettingsActivity.this, "Unblock " + items[which] + "?", new Runnable() {
                    public void run() { Prefs.block(SettingsActivity.this, items[which].toString(), false); }
                });
            }
        });
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        if (code == 3 && Data.can(this, Manifest.permission.WRITE_CALL_LOG)) clearHistory();
    }

    private void clearHistory() {
        if (!Data.can(this, Manifest.permission.WRITE_CALL_LOG)) {
            requestPermissions(new String[]{Manifest.permission.WRITE_CALL_LOG}, 3);
            return;
        }
        Data.confirm(this, "Delete all call history? This cannot be undone.", new Runnable() {
            public void run() {
                try {
                    getContentResolver().delete(CallLog.Calls.CONTENT_URI, null, null);
                    Toast.makeText(SettingsActivity.this, "Call history cleared", Toast.LENGTH_SHORT).show();
                } catch (Exception e) {
                    Toast.makeText(SettingsActivity.this, "Could not clear history", Toast.LENGTH_SHORT).show();
                }
            }
        });
    }
}
