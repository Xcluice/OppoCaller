package com.xcluice.phone;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.os.Bundle;
import android.os.Handler;
import android.os.PowerManager;
import android.telecom.Call;
import android.telecom.CallAudioState;
import android.telecom.PhoneAccount;
import android.telecom.PhoneAccountHandle;
import android.telecom.TelecomManager;
import android.text.format.DateUtils;
import android.view.*;
import android.widget.*;
import java.util.List;

public class CallActivity extends Activity {
    private static final int SELECT_ACCOUNT = 8;
    private final Handler handler = new Handler();
    private TextView name, status, digits;
    private Ui.Avatar avatar;
    private View ring;
    private LinearLayout controls, keys, incoming, ongoing;
    private ImageView mute, speaker, hold, keypad;
    private TextView reply;
    private PowerManager.WakeLock proximity;
    private AlertDialog accounts;
    private ObjectAnimator pulse;
    private String shownNumber;

    private final Runnable tick = new Runnable() {
        public void run() {
            try {
                update();
            } catch (Throwable t) {
                Diag.crash(CallActivity.this, "call screen tick", t);
            }
            handler.postDelayed(this, 1000);
        }
    };
    private int paintKey = -1;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        proximity = pm.newWakeLock(32 /* PROXIMITY_SCREEN_OFF_WAKE_LOCK */, "phone:proximity");
        Diag.log(this, "call screen opened");
        try {
            build();
            answerIfAsked(getIntent());
        } catch (Throwable t) {
            // The call carries on and the notification still answers or hangs up.
            Diag.crash(this, "call screen build", t);
            finish();
        }
    }

    @Override protected void onDestroy() {
        Diag.log(this, "call screen closed");
        super.onDestroy();
    }

    @Override protected void onNewIntent(android.content.Intent i) {
        super.onNewIntent(i);
        answerIfAsked(i);
    }

    private void answerIfAsked(android.content.Intent i) {
        Call c = CallService.current();
        if (i != null && "answer".equals(i.getAction()) && c != null && c.getState() == Call.STATE_RINGING) c.answer(0);
    }

    @Override protected void onStart() {
        super.onStart();
        CallService.listener = new Runnable() {
            public void run() {
                try {
                    update();
                } catch (Throwable t) {
                    Diag.crash(CallActivity.this, "call screen update", t);
                }
            }
        };
        handler.post(tick);
    }

    @Override protected void onStop() {
        handler.removeCallbacks(tick);
        CallService.listener = null;
        near(false);
        super.onStop();
    }

    private int dp(float v) { return Ui.dp(this, v); }

    private void near(boolean on) {
        if (on && !proximity.isHeld()) proximity.acquire(3600000L);
        else if (!on && proximity.isHeld()) proximity.release();
    }

    private void build() {
        LinearLayout page = Ui.column(this);
        page.setGravity(Gravity.CENTER_HORIZONTAL);
        page.setBackgroundColor(Ui.NIGHT);
        page.setPadding(dp(24), dp(48), dp(24), dp(36));

        FrameLayout face = new FrameLayout(this);
        ring = new View(this);
        ring.setBackground(Ui.round(0x33FFFFFF, dp(100)));
        face.addView(ring, new FrameLayout.LayoutParams(dp(160), dp(160), Gravity.CENTER));
        avatar = new Ui.Avatar(this, 512);
        face.addView(avatar, new FrameLayout.LayoutParams(dp(160), dp(160), Gravity.CENTER));
        page.addView(face, new LinearLayout.LayoutParams(dp(256), dp(232)));
        pulse = ObjectAnimator.ofPropertyValuesHolder(ring, PropertyValuesHolder.ofFloat("scaleX", 1f, 1.55f),
                PropertyValuesHolder.ofFloat("scaleY", 1f, 1.55f), PropertyValuesHolder.ofFloat("alpha", 1f, 0f));
        pulse.setDuration(1400);
        pulse.setRepeatCount(ValueAnimator.INFINITE);

        name = Ui.text(this, "", 30, Ui.WHITE);
        name.setGravity(Gravity.CENTER);
        page.addView(name);
        status = Ui.text(this, "", 15, 0xFFAAAAAA);
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, dp(8), 0, 0);
        page.addView(status);
        digits = Ui.text(this, "", 24, Ui.WHITE);
        digits.setGravity(Gravity.CENTER);
        page.addView(digits);

        page.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1));

        keys = Ui.column(this);
        String all = "123456789*0#";
        for (int r = 0; r < 4; r++) {
            LinearLayout line = Ui.row(this);
            for (int col = 0; col < 3; col++) {
                final char ch = all.charAt(r * 3 + col);
                TextView k = Ui.text(this, String.valueOf(ch), 26, Ui.WHITE);
                k.setGravity(Gravity.CENTER);
                Ui.press(k, new View.OnClickListener() {
                    public void onClick(View v) {
                        final Call c = CallService.current();
                        if (c == null) return;
                        digits.append(String.valueOf(ch));
                        c.playDtmfTone(ch);
                        handler.postDelayed(new Runnable() {
                            public void run() { c.stopDtmfTone(); }
                        }, 150);
                    }
                });
                line.addView(k, new LinearLayout.LayoutParams(0, dp(54), 1));
            }
            keys.addView(line);
        }
        keys.setVisibility(View.GONE);
        page.addView(keys, new LinearLayout.LayoutParams(-1, -2));

        controls = Ui.row(this);
        mute = control("mute", "Mute", new View.OnClickListener() {
            public void onClick(View v) {
                CallService s = CallService.instance;
                if (s != null && s.getCallAudioState() != null) s.setMuted(!s.getCallAudioState().isMuted());
            }
        });
        keypad = control("dialpad", "Keypad", new View.OnClickListener() {
            public void onClick(View v) {
                boolean show = keys.getVisibility() != View.VISIBLE;
                keys.setVisibility(show ? View.VISIBLE : View.GONE);
                if (show) Ui.enter(keys, 0);
                paint(keypad, "dialpad", show);
            }
        });
        speaker = control("speaker", "Speaker", new View.OnClickListener() {
            public void onClick(View v) {
                CallService s = CallService.instance;
                if (s == null || s.getCallAudioState() == null) return;
                boolean on = s.getCallAudioState().getRoute() == CallAudioState.ROUTE_SPEAKER;
                s.setAudioRoute(on ? CallAudioState.ROUTE_WIRED_OR_EARPIECE : CallAudioState.ROUTE_SPEAKER);
            }
        });
        hold = control("hold", "Hold", new View.OnClickListener() {
            public void onClick(View v) {
                Call c = CallService.current();
                if (c == null) return;
                if (c.getState() == Call.STATE_HOLDING) c.unhold(); else c.hold();
            }
        });
        page.addView(controls, new LinearLayout.LayoutParams(-1, -2));

        ongoing = Ui.row(this);
        ongoing.setGravity(Gravity.CENTER);
        ongoing.setPadding(0, dp(28), 0, 0);
        ImageView end = Ui.iconButton(this, "end", Ui.WHITE, Ui.RED, 72, 32);
        Ui.press(end, new View.OnClickListener() {
            public void onClick(View v) {
                Call c = CallService.current();
                if (c != null) c.disconnect(); else finish();
            }
        });
        ongoing.addView(end);
        page.addView(ongoing, new LinearLayout.LayoutParams(-1, -2));

        reply = Ui.text(this, "Reply with a message", 14, Ui.WHITE);
        reply.setGravity(Gravity.CENTER);
        reply.setPadding(dp(12), dp(14), dp(12), dp(22));
        Ui.press(reply, new View.OnClickListener() {
            public void onClick(View v) { quickReply(); }
        });
        page.addView(reply, new LinearLayout.LayoutParams(-1, -2));

        incoming = Ui.row(this);
        incoming.setGravity(Gravity.CENTER);
        ImageView decline = Ui.iconButton(this, "end", Ui.WHITE, Ui.RED, 72, 32);
        Ui.press(decline, new View.OnClickListener() {
            public void onClick(View v) {
                Call c = CallService.current();
                if (c != null) c.reject(false, null);
            }
        });
        ImageView answer = Ui.iconButton(this, "call", Ui.WHITE, Ui.GREEN, 72, 32);
        Ui.press(answer, new View.OnClickListener() {
            public void onClick(View v) {
                Call c = CallService.current();
                if (c != null) c.answer(0);
            }
        });
        incoming.addView(decline);
        incoming.addView(new View(this), new LinearLayout.LayoutParams(dp(110), 1));
        incoming.addView(answer);
        page.addView(incoming, new LinearLayout.LayoutParams(-1, -2));
        setContentView(page);
        Ui.enter(face, 0);
        Ui.enter(name, 2);
        Ui.enter(status, 3);
    }

    private ImageView control(String icon, String label, View.OnClickListener l) {
        LinearLayout cell = Ui.column(this);
        cell.setGravity(Gravity.CENTER);
        ImageView b = Ui.iconButton(this, icon, Ui.WHITE, 0xFF2A2A2A, 62, 26);
        Ui.press(b, l);
        cell.addView(b);
        TextView t = Ui.text(this, label, 12, 0xFFAAAAAA);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(6), 0, 0);
        cell.addView(t);
        controls.addView(cell, new LinearLayout.LayoutParams(0, -2, 1));
        return b;
    }

    private void paint(ImageView v, String icon, boolean on) {
        v.setImageDrawable(new Ui.Icon(this, icon, on ? Ui.NIGHT : Ui.WHITE, 26));
        v.setBackground(Ui.round(on ? Ui.WHITE : 0xFF2A2A2A, dp(62)));
    }

    private void update() {
        Call c = CallService.current();
        if (c == null) {
            near(false);
            if (accounts != null) accounts.dismiss();
            finishAndRemoveTask();
            return;
        }
        String num = CallService.number(c);
        if (!num.equals(shownNumber)) {
            shownNumber = num;
            String[] hit = Data.lookup(this, num);
            String who = hit != null ? hit[1] : (num.length() > 0 ? num : "Unknown");
            name.setText(who);
            avatar.set(who, hit != null ? hit[2] : null);
            digits.setText("");
        }
        int state = c.getState();
        boolean ringing = state == Call.STATE_RINGING;
        String s = "Calling…";
        if (ringing) s = "Incoming call";
        else if (state == Call.STATE_ACTIVE) {
            Call.Details details = c.getDetails();
            long since = details == null ? 0 : details.getConnectTimeMillis();
            if (since <= 0) since = System.currentTimeMillis();
            s = DateUtils.formatElapsedTime(Math.max(0, (System.currentTimeMillis() - since) / 1000));
        } else if (state == Call.STATE_HOLDING) s = "On hold";
        else if (state == Call.STATE_DISCONNECTED || state == Call.STATE_DISCONNECTING) s = "Call ended";
        else if (state == SELECT_ACCOUNT) {
            s = "Choose a SIM";
            chooseAccount(c);
        }
        status.setText(num.length() > 0 && !name.getText().toString().equals(num) ? num + "\n" + s : s);
        incoming.setVisibility(ringing ? View.VISIBLE : View.GONE);
        reply.setVisibility(ringing && num.length() > 0 ? View.VISIBLE : View.GONE);
        ongoing.setVisibility(ringing ? View.GONE : View.VISIBLE);
        controls.setVisibility(ringing ? View.GONE : View.VISIBLE);
        if (ringing) keys.setVisibility(View.GONE);

        boolean animate = ringing || state == Call.STATE_DIALING || state == Call.STATE_CONNECTING;
        if (animate && !pulse.isStarted()) pulse.start();
        else if (!animate) {
            pulse.cancel();
            ring.setAlpha(0f);
        }

        CallAudioState audio = CallService.instance == null ? null : CallService.instance.getCallAudioState();
        boolean loud = audio != null && audio.getRoute() == CallAudioState.ROUTE_SPEAKER;
        // Redrawing the buttons every second is wasted work on a long call, so only repaint when one changes.
        int key = (audio != null && audio.isMuted() ? 1 : 0) | (loud ? 2 : 0) | (state == Call.STATE_HOLDING ? 4 : 0);
        if (key != paintKey) {
            paintKey = key;
            paint(mute, "mute", (key & 1) != 0);
            paint(speaker, "speaker", loud);
            paint(hold, "hold", (key & 4) != 0);
        }
        boolean earpiece = audio == null || audio.getRoute() == CallAudioState.ROUTE_EARPIECE;
        near(earpiece && (state == Call.STATE_ACTIVE || state == Call.STATE_DIALING));
    }

    private void quickReply() {
        final Call c = CallService.current();
        if (c == null) return;
        final String[] all = Prefs.replies(this);
        new AlertDialog.Builder(this).setTitle("Decline and send")
                .setItems(all, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        if (c.getState() == Call.STATE_RINGING) c.reject(true, all[which]);
                    }
                }).show();
    }

    private void chooseAccount(final Call c) {
        if (accounts != null && accounts.isShowing()) return;
        TelecomManager t = (TelecomManager) getSystemService(Context.TELECOM_SERVICE);
        try {
            final List<PhoneAccountHandle> handles = t.getCallCapablePhoneAccounts();
            CharSequence[] labels = new CharSequence[handles.size()];
            for (int i = 0; i < handles.size(); i++) {
                PhoneAccount a = t.getPhoneAccount(handles.get(i));
                labels[i] = a != null ? a.getLabel() : "SIM " + (i + 1);
            }
            accounts = new AlertDialog.Builder(this).setTitle("Call with")
                    .setItems(labels, new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int which) { c.phoneAccountSelected(handles.get(which), false); }
                    })
                    .setOnCancelListener(new DialogInterface.OnCancelListener() {
                        public void onCancel(DialogInterface d) { c.disconnect(); }
                    }).show();
        } catch (SecurityException e) {
            c.disconnect();
            Toast.makeText(this, "Allow the Phone permission to choose a SIM", Toast.LENGTH_LONG).show();
        }
    }
}
