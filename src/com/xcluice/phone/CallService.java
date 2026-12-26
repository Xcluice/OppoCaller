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
import android.telecom.VideoProfile;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.Handler;
import android.telecom.TelecomManager;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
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
                    Prefs.buzzCall(CallService.this, 80);
                if (state == Call.STATE_DISCONNECTED && Prefs.on(CallService.this, "vibeEnd")) Prefs.buzzCall(CallService.this, 120);
            } catch (Throwable t) {
                Diag.crash(CallService.this, "onStateChanged", t);
            }
            changed();
        }
        @Override public void onDetailsChanged(Call call, Call.Details d) { changed(); }
        @Override public void onParentChanged(Call call, Call parent) { changed(); }
        @Override public void onChildrenChanged(Call call, List<Call> children) { changed(); }
        @Override public void onConferenceableCallsChanged(Call call, List<Call> conferenceableCalls) { changed(); }
        @Override public void onVideoCallChanged(Call call, InCallService.VideoCall videoCall) { changed(); }
    };

    /** All top-level calls (excludes individual conference children whose parent is set). */
    static List<Call> topLevelCalls() {
        List<Call> out = new ArrayList<Call>();
        for (Call c : calls) {
            if (c.getParent() == null && c.getState() != Call.STATE_DISCONNECTED) out.add(c);
        }
        return out;
    }

    /** Any top-level ringing call (used for both standalone incoming calls and call waiting). */
    static Call ringingCall() {
        for (Call c : calls) {
            if (c.getParent() == null && c.getState() == Call.STATE_RINGING) return c;
        }
        return null;
    }

    /** Primary ongoing call (dialing, active, or holding), or null if only ringing/empty. */
    static Call ongoingPrimary() {
        List<Call> top = topLevelCalls();
        for (Call c : top) {
            int s = c.getState();
            if (s == Call.STATE_DIALING || s == Call.STATE_CONNECTING || s == 8 /* SELECT_PHONE_ACCOUNT */) return c;
        }
        for (Call c : top) if (c.getState() == Call.STATE_ACTIVE) return c;
        for (Call c : top) if (c.getState() == Call.STATE_HOLDING) return c;
        return null;
    }

    /** Secondary top-level call (e.g. call on hold while another is active/dialing). */
    static Call secondary() {
        Call p = ongoingPrimary();
        if (p == null) return null;
        for (Call c : topLevelCalls()) {
            if (c != p && c.getState() != Call.STATE_RINGING) return c;
        }
        return null;
    }

    /** The call the screen or notification should focus on: ringing first if no ongoing, else primary ongoing. */
    static Call current() {
        Call ongoing = ongoingPrimary();
        Call ring = ringingCall();
        if (ring != null && ongoing == null) return ring;
        if (ongoing != null) return ongoing;
        if (ring != null) return ring;
        for (Call c : calls) if (c.getParent() == null) return c;
        return calls.isEmpty() ? null : calls.get(0);
    }

    static boolean isConference(Call c) {
        if (c == null) return false;
        Call.Details d = c.getDetails();
        if (d != null && (d.getCallProperties() & Call.Details.PROPERTY_CONFERENCE) != 0) return true;
        List<Call> kids = c.getChildren();
        return kids != null && !kids.isEmpty();
    }

    /** Non-disconnected child calls belonging to a conference call. */
    static List<Call> participants(Call c) {
        List<Call> out = new ArrayList<Call>();
        if (c == null) return out;
        List<Call> kids = c.getChildren();
        if (kids != null) {
            for (Call k : kids) {
                if (k != null && k.getState() != Call.STATE_DISCONNECTED) out.add(k);
            }
        }
        return out;
    }

    static boolean hasCap(Call c, int cap) {
        return c != null && c.getDetails() != null && (c.getDetails().getCallCapabilities() & cap) != 0;
    }

    static boolean canHold(Call c) {
        return hasCap(c, Call.Details.CAPABILITY_HOLD) || hasCap(c, Call.Details.CAPABILITY_SUPPORT_HOLD);
    }

    static boolean canMerge() {
        Call p = ongoingPrimary();
        Call s = secondary();
        if (p == null) return false;
        if (hasCap(p, Call.Details.CAPABILITY_MERGE_CONFERENCE)) return true;
        List<Call> pConf = p.getConferenceableCalls();
        if (pConf != null && !pConf.isEmpty()) return true;
        if (s != null) {
            if (hasCap(s, Call.Details.CAPABILITY_MERGE_CONFERENCE)) return true;
            List<Call> sConf = s.getConferenceableCalls();
            if (sConf != null && !sConf.isEmpty()) return true;
            int ps = p.getState(), ss = s.getState();
            if ((ps == Call.STATE_ACTIVE && ss == Call.STATE_HOLDING)
                    || (ps == Call.STATE_HOLDING && ss == Call.STATE_ACTIVE)) return true;
        }
        return false;
    }

    static void merge() {
        Call p = ongoingPrimary();
        Call s = secondary();
        if (p == null) return;
        try {
            if (hasCap(p, Call.Details.CAPABILITY_MERGE_CONFERENCE)) {
                p.mergeConference();
                return;
            }
            List<Call> pConf = p.getConferenceableCalls();
            if (pConf != null && !pConf.isEmpty()) {
                p.conference(pConf.get(0));
                return;
            }
            if (s != null) {
                if (hasCap(s, Call.Details.CAPABILITY_MERGE_CONFERENCE)) {
                    s.mergeConference();
                    return;
                }
                List<Call> sConf = s.getConferenceableCalls();
                if (sConf != null && !sConf.isEmpty()) {
                    s.conference(sConf.get(0));
                    return;
                }
                p.conference(s);
            }
        } catch (Throwable t) {
            if (instance != null) Diag.crash(instance, "merge", t);
        }
    }

    static boolean canSwap() {
        Call p = ongoingPrimary();
        Call s = secondary();
        if (p == null) return false;
        if (hasCap(p, Call.Details.CAPABILITY_SWAP_CONFERENCE)) return true;
        return s != null && (s.getState() == Call.STATE_HOLDING || p.getState() == Call.STATE_HOLDING);
    }

    static void swap() {
        Call p = ongoingPrimary();
        Call s = secondary();
        if (p == null) return;
        try {
            if (hasCap(p, Call.Details.CAPABILITY_SWAP_CONFERENCE)) {
                p.swapConference();
                return;
            }
            if (s != null) {
                if (s.getState() == Call.STATE_HOLDING) s.unhold();
                else if (p.getState() == Call.STATE_HOLDING) p.unhold();
                else p.hold();
            }
        } catch (Throwable t) {
            if (instance != null) Diag.crash(instance, "swap", t);
        }
    }

    static boolean canManageConference(Call c) {
        if (!isConference(c)) return false;
        return !participants(c).isEmpty() || hasCap(c, Call.Details.CAPABILITY_MANAGE_CONFERENCE);
    }

    static boolean canSplit(Call child) {
        return hasCap(child, Call.Details.CAPABILITY_SEPARATE_FROM_CONFERENCE);
    }

    static boolean canDisconnectChild(Call child) {
        return hasCap(child, Call.Details.CAPABILITY_DISCONNECT_FROM_CONFERENCE);
    }

    static boolean isVideoCall(Call c) {
        return c != null && c.getDetails() != null && VideoProfile.isVideo(c.getDetails().getVideoState());
    }

    static boolean canUpgradeVideo(Call c) {
        if (c == null || c.getVideoCall() == null) return false;
        if (isVideoCall(c)) return true;
        return hasCap(c, Call.Details.CAPABILITY_SUPPORTS_VT_LOCAL_TX)
                && hasCap(c, Call.Details.CAPABILITY_SUPPORTS_VT_REMOTE_RX);
    }

    static String number(Call c) {
        if (c == null || c.getDetails() == null || c.getDetails().getHandle() == null) return "";
        return c.getDetails().getHandle().getSchemeSpecificPart();
    }

    private static final Map<String, String[]> NAMES = new HashMap<String, String[]>();

    static String[] contact(Context ctx, String number) {
        if (NAMES.containsKey(number)) return NAMES.get(number);
        String[] hit = Data.lookup(ctx, number);
        NAMES.put(number, hit);
        return hit;
    }

    static String displayName(Context ctx, Call c) {
        if (c == null) return "";
        if (isConference(c)) {
            int count = participants(c).size();
            return count > 0 ? "Conference (" + count + ")" : "Conference call";
        }
        String n = number(c);
        String[] hit = contact(ctx, n);
        if (hit != null && hit[1] != null && hit[1].length() > 0) return hit[1];
        if (c.getDetails() != null && c.getDetails().getCallerDisplayName() != null
                && c.getDetails().getCallerDisplayName().length() > 0) {
            return c.getDetails().getCallerDisplayName();
        }
        return n.length() > 0 ? n : "Unknown";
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
        NAMES.clear(); // a contact may have been saved since the last call
        Diag.log(this, "call added, state " + call.getState());
        try {
            if (call.getState() == Call.STATE_RINGING && unwanted(call)) {
                call.reject(false, null);
                return;
            }
            if (call.getState() != Call.STATE_RINGING) outgoing.add(call);
            if (!calls.contains(call)) {
                calls.add(call);
                call.registerCallback(callback);
            }
            changed();
            if (call.getParent() == null && call.getState() != Call.STATE_RINGING) openScreen();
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
            ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE)).cancel(NOTE);
        } catch (Throwable t) {
            Diag.crash(this, "onDestroy", t);
        }
        calls.clear();
        outgoing.clear();
        if (instance == this) instance = null;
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
            Call c = ringingCall();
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
            Call ring = ringingCall();
            alert(ring != null && ongoingPrimary() == null);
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
        Call ring = ringingCall();
        Call c = ring != null ? ring : current();
        if (c == null || c.getState() == Call.STATE_DISCONNECTED) {
            nm.cancel(NOTE);
            return;
        }
        boolean ringing = c.getState() == Call.STATE_RINGING;
        String who = displayName(this, c);
        String subtitle = ringing ? "Incoming call"
                : isConference(c) ? "Conference call"
                : c.getState() == Call.STATE_HOLDING ? "On hold"
                : c.getState() == Call.STATE_DIALING || c.getState() == Call.STATE_CONNECTING ? "Calling…" : "Ongoing call";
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
                    .setContentText(subtitle)
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .setCategory(Notification.CATEGORY_CALL)
                    .setContentIntent(open);
            if (ringing) {
                b.setFullScreenIntent(open, true);
                b.addAction(new Notification.Action.Builder(0, "Decline", action("decline", 1)).build());
                b.addAction(new Notification.Action.Builder(0, "Answer", PendingIntent.getActivity(this, 2, new Intent(this, CallActivity.class).setAction("answer")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT | 0x04000000)).build());
            } else {
                b.addAction(new Notification.Action.Builder(0, "Hang up", action("hangup", 3)).build());
            }
            nm.notify(NOTE, b.build());
        } catch (Exception e) {
            openScreen();
        }
        // With notifications off the full-screen intent never fires.
        if (ringing && !notificationsOn(nm)) openScreen();
    }

    private static boolean notificationsOn(NotificationManager nm) {
        try {
            return (Boolean) NotificationManager.class.getMethod("areNotificationsEnabled").invoke(nm);
        } catch (Exception e) {
            return true;
        }
    }
}
