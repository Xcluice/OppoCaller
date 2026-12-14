package com.xcluice.phone;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.telecom.Call;
import android.telecom.CallAudioState;
import android.telecom.InCallService;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.Handler;
import android.telecom.TelecomManager;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.List;

public class CallService extends InCallService {
    static CallService instance;
    static final List<Call> calls = new ArrayList<Call>();
    static Runnable listener;
    private static final int NOTE = 1;
    private final Handler handler = new Handler();
    private final Set<Call> outgoing = new HashSet<Call>();
    private boolean alerting, wasFaceUp;

    private final Call.Callback callback = new Call.Callback() {
        @Override public void onStateChanged(Call call, int state) {
            try {
                Diag.log(CallService.this, "call state " + state);
                if (state == Call.STATE_ACTIVE && outgoing.remove(call) && Prefs.on(CallService.this, "vibeConnect"))
                    Prefs.buzz(CallService.this, 80);
                if (state == Call.STATE_DISCONNECTED && Prefs.on(CallService.this, "vibeEnd")) Prefs.buzz(CallService.this, 120);
            } catch (Throwable t) {
                Diag.crash(CallService.this, "onStateChanged", t);
            }
            changed();
        }
        @Override public void onDetailsChanged(Call call, Call.Details d) { changed(); }
    };

    /** The call the screen should show: ringing first, then anything not on hold. */
    static Call current() {
        for (Call c : calls) if (c.getState() == Call.STATE_RINGING) return c;
        for (Call c : calls) if (c.getState() != Call.STATE_HOLDING && c.getState() != Call.STATE_DISCONNECTED) return c;
        return calls.isEmpty() ? null : calls.get(0);
    }

    static String number(Call c) {
        if (c == null || c.getDetails() == null || c.getDetails().getHandle() == null) return "";
        return c.getDetails().getHandle().getSchemeSpecificPart();
    }

    @Override public void onCreate() {
        super.onCreate();
        instance = this;
        Diag.log(this, "service created");
    }

    @Override public boolean onUnbind(Intent intent) {
        Diag.log(this, "service unbound by the system, default phone app: " + Diag.defaultDialer(this));
        return super.onUnbind(intent);
    }

    @Override public void onCallAdded(Call call) {
        instance = this;
        Diag.log(this, "call added, state " + call.getState());
        try {
            if (call.getState() == Call.STATE_RINGING && unwanted(call)) {
                call.reject(false, null);
                return;
            }
            if (call.getState() != Call.STATE_RINGING) outgoing.add(call);
            calls.add(call);
            call.registerCallback(callback);
            changed();
            if (call.getState() != Call.STATE_RINGING) openScreen();
        } catch (Throwable t) {
            Diag.crash(this, "onCallAdded", t);
            if (!calls.contains(call)) {
                calls.add(call);
                call.registerCallback(callback);
            }
            openScreen();
        }
    }

    @Override public void onCallRemoved(Call call) {
        Diag.log(this, "call removed");
        try {
            call.unregisterCallback(callback);
        } catch (Throwable t) {
            Diag.crash(this, "onCallRemoved", t);
        }
        calls.remove(call);
        outgoing.remove(call);
        changed();
    }

    @Override public void onCallAudioStateChanged(CallAudioState s) {
        if (listener != null) listener.run();
    }

    @Override public void onBringToForeground(boolean showDialpad) { openScreen(); }

    private void openScreen() {
        try {
            startActivity(new Intent(this, CallActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception ignored) {
        }
    }

    private boolean unwanted(Call c) {
        String n = number(c);
        if (n.length() == 0) return Prefs.on(this, "blockHidden");
        return Prefs.on(this, "blockUnknown") && Data.can(this, android.Manifest.permission.READ_CONTACTS)
                && Data.lookup(this, n) == null;
    }

    @Override public void onDestroy() {
        Diag.log(this, "service destroyed, default phone app: " + Diag.defaultDialer(this));
        try {
            alert(false);
        } catch (Throwable t) {
            Diag.crash(this, "onDestroy", t);
        }
        super.onDestroy();
    }

    /** Flash blinking, flip-to-silence and headset auto answer, active only while ringing. */
    private void alert(boolean on) {
        if (on == alerting) return;
        alerting = on;
        SensorManager sensors = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (on) {
            boolean low = Diag.lowBattery(this);
            if (Prefs.on(this, "flash") && !low) handler.post(blink);
            if (Prefs.on(this, "autoAnswer")) handler.postDelayed(autoAnswer, 5000);
            Sensor s = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            wasFaceUp = false;
            if (Prefs.on(this, "flip") && s != null && !low) sensors.registerListener(flip, s, SensorManager.SENSOR_DELAY_NORMAL);
        } else {
            handler.removeCallbacks(blink);
            handler.removeCallbacks(autoAnswer);
            sensors.unregisterListener(flip);
            torch(false);
        }
    }

    private void torch(boolean on) {
        try {
            CameraManager m = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
            for (String id : m.getCameraIdList()) {
                Boolean has = m.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (has != null && has) {
                    m.setTorchMode(id, on);
                    return;
                }
            }
        } catch (Exception ignored) {
        }
    }

    private final Runnable blink = new Runnable() {
        private boolean lit;
        public void run() {
            lit = !lit;
            torch(lit);
            handler.postDelayed(this, 350);
        }
    };

    private final Runnable autoAnswer = new Runnable() {
        public void run() {
            Call c = current();
            CallAudioState a = getCallAudioState();
            int headset = CallAudioState.ROUTE_BLUETOOTH | CallAudioState.ROUTE_WIRED_HEADSET;
            if (c != null && c.getState() == Call.STATE_RINGING && a != null && (a.getSupportedRouteMask() & headset) != 0)
                c.answer(0);
        }
    };

    private final SensorEventListener flip = new SensorEventListener() {
        public void onSensorChanged(SensorEvent e) {
            if (e.values[2] > 6) wasFaceUp = true;
            else if (wasFaceUp && e.values[2] < -8) {
                wasFaceUp = false;
                try {
                    ((TelecomManager) getSystemService(Context.TELECOM_SERVICE)).silenceRinger();
                } catch (SecurityException ignored) {
                }
            }
        }
        public void onAccuracyChanged(Sensor s, int a) {}
    };

    private void changed() {
        try {
            Call now = current();
            alert(now != null && now.getState() == Call.STATE_RINGING);
        } catch (Throwable t) {
            Diag.crash(this, "alert", t);
        }
        try {
            notice();
        } catch (Throwable t) {
            Diag.crash(this, "notice", t);
        }
        try {
            if (listener != null) listener.run();
        } catch (Throwable t) {
            Diag.crash(this, "screen update", t);
        }
    }

    private PendingIntent action(String name, int code) {
        return PendingIntent.getBroadcast(this, code, new Intent(this, ActionReceiver.class).setAction(name),
                PendingIntent.FLAG_UPDATE_CURRENT | 0x04000000 /* FLAG_IMMUTABLE */);
    }

    private void notice() {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        Call c = current();
        if (c == null || c.getState() == Call.STATE_DISCONNECTED) {
            nm.cancel(NOTE);
            return;
        }
        boolean ringing = c.getState() == Call.STATE_RINGING;
        String[] hit = Data.lookup(this, number(c));
        String who = hit != null ? hit[1] : (number(c).length() > 0 ? number(c) : "Unknown");
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, CallActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT | 0x04000000);
        try {
            // Notification channels are newer than the compile SDK, so they are reached by reflection.
            String id = ringing ? "incoming" : "ongoing";
            Class<?> type = Class.forName("android.app.NotificationChannel");
            Object channel = type.getConstructor(String.class, CharSequence.class, int.class)
                    .newInstance(id, ringing ? "Incoming calls" : "Ongoing calls", ringing ? 4 : 2);
            // Telecom plays the ringtone, so the channel itself stays silent.
            type.getMethod("setSound", android.net.Uri.class, android.media.AudioAttributes.class)
                    .invoke(channel, null, null);
            NotificationManager.class.getMethod("createNotificationChannel", type).invoke(nm, channel);
            Notification.Builder b = new Notification.Builder(this);
            Notification.Builder.class.getMethod("setChannelId", String.class).invoke(b, id);
            b.setSmallIcon(android.R.drawable.sym_action_call)
                    .setContentTitle(who)
                    .setContentText(ringing ? "Incoming call" : "Ongoing call")
                    .setOngoing(true)
                    .setCategory(Notification.CATEGORY_CALL)
                    .setContentIntent(open);
            if (ringing) {
                b.setFullScreenIntent(open, true);
                b.addAction(new Notification.Action.Builder(0, "Decline", action("decline", 1)).build());
                b.addAction(new Notification.Action.Builder(0, "Answer", PendingIntent.getActivity(this, 2, new Intent(this, CallActivity.class).setAction("answer")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT | 0x04000000)).build());
            } else {
                b.addAction(new Notification.Action.Builder(0, "Hang up", action("decline", 1)).build());
            }
            nm.notify(NOTE, b.build());
        } catch (Exception e) {
            openScreen();
        }
        // Without notification permission the full-screen intent never fires.
        if (ringing && Build.VERSION.SDK_INT >= 33 && !Data.can(this, "android.permission.POST_NOTIFICATIONS")) openScreen();
    }
}
