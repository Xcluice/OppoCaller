package com.xcluice.phone;

import android.Manifest;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.*;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.PowerManager;
import android.telecom.Call;
import android.telecom.CallAudioState;
import android.telecom.InCallService;
import android.telecom.PhoneAccount;
import android.telecom.PhoneAccountHandle;
import android.telecom.TelecomManager;
import android.telecom.VideoProfile;
import android.text.TextUtils;
import android.text.format.DateUtils;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.*;
import java.util.List;

public class CallActivity extends Activity {
    private static final int SELECT_ACCOUNT = 8;
    private static final int REQ_CAMERA = 14;
    private static final int GLASS_FILL = 0x26FFFFFF;
    private static final int GLASS_STROKE = 0x28FFFFFF;
    private static final int GLASS_ACTIVE_FILL = 0xF2FFFFFF;
    private static final int END_RED = 0xFFE53935;

    private final Handler handler = new Handler();

    // Backdrop & video surfaces
    private FrameLayout root;
    private TextureView remoteVideo, localVideo;
    private View videoScrim;
    private Surface remoteSurface, localSurface;
    private InCallService.VideoCall boundVideoCall;
    private boolean frontCamera = true;
    private boolean videoPaused = false;
    private int pendingVideoUpgrade = 0;

    // Header & status
    private LinearLayout headerBox, secondaryBar, confPill, waitingCard, videoReqCard;
    private TextView name, status, digits;
    private TextView secondaryName, secondaryState, swapBtn, mergePillBtn, confPillText;
    private TextView waitingTitle, waitingSub;
    private Ui.Avatar avatar;
    private ImageView confAvatarIcon;
    private View ring;
    private ObjectAnimator pulse;

    // Keypad & 3x2 frosted control deck
    private LinearLayout controlDeck, keys;
    private ImageView audioBtn, videoBtn, muteBtn, moreBtn, endBtn, keypadBtn;
    private TextView audioLabel, videoLabel, muteLabel, moreLabel, keypadLabel;
    private boolean moreIsMerge;

    // Incoming tap + swipe deck
    private LinearLayout incomingDeck;
    private AnswerDeck answerDeck;
    private TextView replyBtn, videoAnswerBtn;

    private PowerManager.WakeLock proximity;
    private AlertDialog accounts;
    private Dialog moreSheet, confSheet;
    private String shownKey;
    private int paintKey = -1;

    private final InCallService.VideoCall.Callback videoCallback = new InCallService.VideoCall.Callback() {
        @Override public void onSessionModifyRequestReceived(final VideoProfile videoProfile) {
            handler.post(new Runnable() {
                public void run() {
                    if (videoProfile != null && VideoProfile.isVideo(videoProfile.getVideoState())) {
                        pendingVideoUpgrade = videoProfile.getVideoState();
                        videoReqCard.setVisibility(View.VISIBLE);
                        Ui.enter(videoReqCard, 0);
                    }
                }
            });
        }
        @Override public void onSessionModifyResponseReceived(int status, VideoProfile requestedProfile, VideoProfile responseProfile) {
            handler.post(new Runnable() {
                public void run() { update(); }
            });
        }
        @Override public void onCallSessionEvent(int event) {}
        @Override public void onPeerDimensionsChanged(int width, int height) {}
        @Override public void onVideoQualityChanged(int videoQuality) {}
        @Override public void onCallDataUsageChanged(long dataUsage) {}
        @Override public void onCameraCapabilitiesChanged(android.telecom.VideoProfile.CameraCapabilities cameraCapabilities) {}
    };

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

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        w.setStatusBarColor(0xFF0A1018);
        w.setNavigationBarColor(0xFF070B10);
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        proximity = pm.newWakeLock(32 /* PROXIMITY_SCREEN_OFF_WAKE_LOCK */, "phone:proximity");
        Diag.log(this, "call screen opened");
        try {
            build();
            answerIfAsked(getIntent());
        } catch (Throwable t) {
            Diag.crash(this, "call screen build", t);
            finish();
        }
    }

    @Override protected void onDestroy() {
        unbindVideo();
        if (moreSheet != null && moreSheet.isShowing()) moreSheet.dismiss();
        if (confSheet != null && confSheet.isShowing()) confSheet.dismiss();
        Diag.log(this, "call screen closed");
        super.onDestroy();
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        answerIfAsked(i);
    }

    private void answerIfAsked(Intent i) {
        Call c = CallService.ringingCall();
        if (i != null && "answer".equals(i.getAction()) && c != null && c.getState() == Call.STATE_RINGING) c.answer(0);
    }

    @Override protected void onStart() {
        super.onStart();
        CallService.listener = new Runnable() {
            public void run() {
                handler.post(new Runnable() {
                    public void run() {
                        try {
                            update();
                        } catch (Throwable t) {
                            Diag.crash(CallActivity.this, "call screen update", t);
                        }
                    }
                });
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

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        if (code == REQ_CAMERA && Data.can(this, Manifest.permission.CAMERA)) {
            toggleVideo();
        }
    }

    private int dp(float v) { return Ui.dp(this, v); }

    private void near(boolean on) {
        if (on && !proximity.isHeld()) proximity.acquire(3600000L);
        else if (!on && proximity.isHeld()) proximity.release();
    }

    private void build() {
        root = new FrameLayout(this);
        GradientDrawable backdrop = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF0A1018, 0xFF101D2B, 0xFF091119, 0xFF070B10});
        root.setBackground(backdrop);

        // Remote video full-screen layer (visible only during video calls)
        remoteVideo = new TextureView(this);
        remoteVideo.setVisibility(View.GONE);
        remoteVideo.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
                remoteSurface = new Surface(st);
                if (boundVideoCall != null) boundVideoCall.setDisplaySurface(remoteSurface);
            }
            public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) {}
            public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
                if (boundVideoCall != null) boundVideoCall.setDisplaySurface(null);
                if (remoteSurface != null) { remoteSurface.release(); remoteSurface = null; }
                return true;
            }
            public void onSurfaceTextureUpdated(SurfaceTexture st) {}
        });
        root.addView(remoteVideo, new FrameLayout.LayoutParams(-1, -1));

        // Scrim over video so controls remain readable
        videoScrim = new View(this);
        videoScrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x99000000, 0x22000000, 0xBB000000}));
        videoScrim.setVisibility(View.GONE);
        root.addView(videoScrim, new FrameLayout.LayoutParams(-1, -1));

        // Local camera PiP preview (top-right rounded card during video calls)
        localVideo = new TextureView(this);
        localVideo.setVisibility(View.GONE);
        localVideo.setClipToOutline(true);
        localVideo.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(18));
            }
        });
        localVideo.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
                localSurface = new Surface(st);
                if (boundVideoCall != null) {
                    boundVideoCall.setPreviewSurface(localSurface);
                    applyCamera();
                }
            }
            public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) {}
            public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
                if (boundVideoCall != null) boundVideoCall.setPreviewSurface(null);
                if (localSurface != null) { localSurface.release(); localSurface = null; }
                return true;
            }
            public void onSurfaceTextureUpdated(SurfaceTexture st) {}
        });
        Ui.press(localVideo, new View.OnClickListener() {
            public void onClick(View v) { flipCamera(); }
        });
        FrameLayout.LayoutParams pipLp = new FrameLayout.LayoutParams(dp(108), dp(156), Gravity.TOP | Gravity.RIGHT);
        pipLp.setMargins(0, dp(42), dp(18), 0);
        root.addView(localVideo, pipLp);

        // Main foreground UI column
        LinearLayout page = Ui.column(this);
        page.setGravity(Gravity.CENTER_HORIZONTAL);
        page.setPadding(dp(22), dp(42), dp(22), dp(28));
        root.addView(page, new FrameLayout.LayoutParams(-1, -1));

        // Call-waiting banner (when a 2nd call rings during an active call)
        buildWaitingCard(page);

        // Video upgrade request banner
        buildVideoReqCard(page);

        // Header: avatar + pulse + name + status + secondary/conference pills
        headerBox = Ui.column(this);
        headerBox.setGravity(Gravity.CENTER_HORIZONTAL);

        FrameLayout face = new FrameLayout(this);
        ring = new View(this);
        ring.setBackground(Ui.round(0x2EFFFFFF, dp(100)));
        face.addView(ring, new FrameLayout.LayoutParams(dp(116), dp(116), Gravity.CENTER));

        avatar = new Ui.Avatar(this, 512);
        avatar.setFallbackColors(0x28FFFFFF, Ui.WHITE);
        face.addView(avatar, new FrameLayout.LayoutParams(dp(116), dp(116), Gravity.CENTER));

        confAvatarIcon = new ImageView(this);
        confAvatarIcon.setScaleType(ImageView.ScaleType.CENTER);
        confAvatarIcon.setImageDrawable(new Ui.Icon(this, "people", Ui.WHITE, 44));
        confAvatarIcon.setBackground(Ui.glass(GLASS_FILL, GLASS_STROKE, dp(1), dp(60)));
        confAvatarIcon.setVisibility(View.GONE);
        face.addView(confAvatarIcon, new FrameLayout.LayoutParams(dp(116), dp(116), Gravity.CENTER));

        headerBox.addView(face, new LinearLayout.LayoutParams(dp(176), dp(152)));

        pulse = ObjectAnimator.ofPropertyValuesHolder(ring,
                PropertyValuesHolder.ofFloat("scaleX", 1f, 1.52f),
                PropertyValuesHolder.ofFloat("scaleY", 1f, 1.52f),
                PropertyValuesHolder.ofFloat("alpha", 0.9f, 0f));
        pulse.setDuration(1400);
        pulse.setRepeatCount(ValueAnimator.INFINITE);

        name = Ui.text(this, "", 30, Ui.WHITE);
        name.setTypeface(Ui.medium());
        name.setGravity(Gravity.CENTER);
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        headerBox.addView(name, new LinearLayout.LayoutParams(-1, -2));

        status = Ui.text(this, "", 15, 0xCCFFFFFF);
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, dp(6), 0, 0);
        headerBox.addView(status, new LinearLayout.LayoutParams(-1, -2));

        digits = Ui.text(this, "", 24, Ui.WHITE);
        digits.setTypeface(Ui.medium());
        digits.setGravity(Gravity.CENTER);
        digits.setSingleLine();
        digits.setEllipsize(TextUtils.TruncateAt.START);
        digits.setPadding(0, dp(6), 0, 0);
        headerBox.addView(digits, new LinearLayout.LayoutParams(-1, -2));

        // Conference "Manage participants" pill
        confPill = Ui.row(this);
        confPill.setGravity(Gravity.CENTER);
        confPill.setBackground(Ui.glass(GLASS_FILL, GLASS_STROKE, dp(1), dp(22)));
        confPill.setPadding(dp(16), dp(9), dp(16), dp(9));
        ImageView confMini = new ImageView(this);
        confMini.setImageDrawable(new Ui.Icon(this, "people", Ui.WHITE, 16));
        confPill.addView(confMini, new LinearLayout.LayoutParams(dp(18), dp(18)));
        confPillText = Ui.text(this, "Manage participants", 13, Ui.WHITE);
        confPillText.setTypeface(Ui.medium());
        confPillText.setPadding(dp(8), 0, 0, 0);
        confPill.addView(confPillText);
        Ui.press(confPill, new View.OnClickListener() {
            public void onClick(View v) { showConferenceSheet(); }
        });
        LinearLayout.LayoutParams confLp = new LinearLayout.LayoutParams(-2, -2);
        confLp.topMargin = dp(12);
        confPill.setVisibility(View.GONE);
        headerBox.addView(confPill, confLp);

        // Secondary call bar (when 2 calls exist: shows held call + Swap + Merge)
        secondaryBar = Ui.row(this);
        secondaryBar.setBackground(Ui.glass(0x22FFFFFF, GLASS_STROKE, dp(1), dp(18)));
        secondaryBar.setPadding(dp(14), dp(10), dp(10), dp(10));
        LinearLayout secText = Ui.column(this);
        secondaryName = Ui.text(this, "", 14, Ui.WHITE);
        secondaryName.setTypeface(Ui.medium());
        secondaryName.setSingleLine();
        secondaryName.setEllipsize(TextUtils.TruncateAt.END);
        secText.addView(secondaryName);
        secondaryState = Ui.text(this, "On hold", 12, 0xAAFFFFFF);
        secText.addView(secondaryState);
        secondaryBar.addView(secText, new LinearLayout.LayoutParams(0, -2, 1));

        swapBtn = pillAction("Swap", 0x33FFFFFF, Ui.WHITE, new View.OnClickListener() {
            public void onClick(View v) {
                Prefs.buzz(CallActivity.this, 20);
                CallService.swap();
            }
        });
        secondaryBar.addView(swapBtn);

        mergePillBtn = pillAction("Merge", Ui.WHITE, 0xFF0E1620, new View.OnClickListener() {
            public void onClick(View v) {
                Prefs.buzz(CallActivity.this, 25);
                CallService.merge();
            }
        });
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-2, -2);
        mp.leftMargin = dp(8);
        secondaryBar.addView(mergePillBtn, mp);

        LinearLayout.LayoutParams secLp = new LinearLayout.LayoutParams(-1, -2);
        secLp.topMargin = dp(14);
        secondaryBar.setVisibility(View.GONE);
        headerBox.addView(secondaryBar, secLp);

        page.addView(headerBox, new LinearLayout.LayoutParams(-1, -2));

        // Flexible spacer
        page.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1));

        // Frosted DTMF Keypad (toggled by Keypad button)
        buildKeypad(page);

        // 3x2 Frosted Circular Control Grid (matches reference screenshot)
        buildControlDeck(page);

        // Incoming Call Tap + Swipe Deck
        buildIncomingDeck(page);

        setContentView(root);
        Ui.enter(face, 0);
        Ui.enter(name, 2);
        Ui.enter(status, 3);
    }

    private void buildWaitingCard(LinearLayout page) {
        waitingCard = Ui.column(this);
        waitingCard.setBackground(Ui.glass(0xDD131E2B, 0x44FFFFFF, dp(1), dp(22)));
        waitingCard.setPadding(dp(16), dp(14), dp(16), dp(14));
        waitingCard.setVisibility(View.GONE);

        waitingTitle = Ui.text(this, "Incoming call", 16, Ui.WHITE);
        waitingTitle.setTypeface(Ui.medium());
        waitingCard.addView(waitingTitle);
        waitingSub = Ui.text(this, "", 13, 0xBBFFFFFF);
        waitingSub.setPadding(0, dp(2), 0, dp(12));
        waitingCard.addView(waitingSub);

        LinearLayout acts = Ui.row(this);
        TextView decl = pillAction("Decline", END_RED, Ui.WHITE, new View.OnClickListener() {
            public void onClick(View v) {
                Call r = CallService.ringingCall();
                if (r != null) r.reject(false, null);
            }
        });
        TextView holdAns = pillAction("Hold & Answer", Ui.GREEN, Ui.WHITE, new View.OnClickListener() {
            public void onClick(View v) {
                Call r = CallService.ringingCall();
                if (r != null) r.answer(0);
            }
        });
        TextView endAns = pillAction("End & Answer", 0x33FFFFFF, Ui.WHITE, new View.OnClickListener() {
            public void onClick(View v) {
                Call p = CallService.ongoingPrimary();
                Call r = CallService.ringingCall();
                if (p != null) p.disconnect();
                if (r != null) r.answer(0);
            }
        });
        acts.addView(decl, new LinearLayout.LayoutParams(0, -2, 1));
        View sp1 = new View(this); acts.addView(sp1, new LinearLayout.LayoutParams(dp(8), 1));
        acts.addView(holdAns, new LinearLayout.LayoutParams(0, -2, 1.35f));
        View sp2 = new View(this); acts.addView(sp2, new LinearLayout.LayoutParams(dp(8), 1));
        acts.addView(endAns, new LinearLayout.LayoutParams(0, -2, 1.25f));
        waitingCard.addView(acts, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(12);
        page.addView(waitingCard, lp);
    }

    private void buildVideoReqCard(LinearLayout page) {
        videoReqCard = Ui.row(this);
        videoReqCard.setBackground(Ui.glass(0xDD131E2B, 0x44FFFFFF, dp(1), dp(20)));
        videoReqCard.setPadding(dp(14), dp(12), dp(12), dp(12));
        videoReqCard.setVisibility(View.GONE);
        TextView t = Ui.text(this, "Switch to video call?", 14, Ui.WHITE);
        t.setTypeface(Ui.medium());
        videoReqCard.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        TextView no = pillAction("Decline", 0x33FFFFFF, Ui.WHITE, new View.OnClickListener() {
            public void onClick(View v) {
                videoReqCard.setVisibility(View.GONE);
                if (boundVideoCall != null) boundVideoCall.sendSessionModifyResponse(new VideoProfile(VideoProfile.STATE_AUDIO_ONLY));
            }
        });
        TextView yes = pillAction("Accept", Ui.GREEN, Ui.WHITE, new View.OnClickListener() {
            public void onClick(View v) {
                videoReqCard.setVisibility(View.GONE);
                if (!Data.can(CallActivity.this, Manifest.permission.CAMERA)) {
                    requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAMERA);
                    return;
                }
                if (boundVideoCall != null) {
                    boundVideoCall.sendSessionModifyResponse(new VideoProfile(pendingVideoUpgrade != 0 ? pendingVideoUpgrade : VideoProfile.STATE_BIDIRECTIONAL));
                }
            }
        });
        videoReqCard.addView(no);
        LinearLayout.LayoutParams yp = new LinearLayout.LayoutParams(-2, -2);
        yp.leftMargin = dp(8);
        videoReqCard.addView(yes, yp);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(10);
        page.addView(videoReqCard, lp);
    }

    private TextView pillAction(String label, int bg, int fg, View.OnClickListener l) {
        TextView b = Ui.text(this, label, 12, fg);
        b.setTypeface(Ui.medium());
        b.setGravity(Gravity.CENTER);
        b.setBackground(Ui.round(bg, dp(16)));
        b.setPadding(dp(12), dp(8), dp(12), dp(8));
        Ui.press(b, l);
        return b;
    }

    private void buildKeypad(LinearLayout page) {
        keys = Ui.column(this);
        keys.setBackground(Ui.glass(0x22FFFFFF, GLASS_STROKE, dp(1), dp(26)));
        keys.setPadding(dp(12), dp(10), dp(12), dp(10));
        String all = "123456789*0#";
        String[] sub = {"", "ABC", "DEF", "GHI", "JKL", "MNO", "PQRS", "TUV", "WXYZ", "", "+", ""};
        for (int r = 0; r < 4; r++) {
            LinearLayout line = Ui.row(this);
            for (int col = 0; col < 3; col++) {
                final int idx = r * 3 + col;
                final char ch = all.charAt(idx);
                LinearLayout cell = Ui.column(this);
                cell.setGravity(Gravity.CENTER);
                TextView k = Ui.text(this, String.valueOf(ch), 25, Ui.WHITE);
                k.setTypeface(Ui.medium());
                k.setGravity(Gravity.CENTER);
                cell.addView(k);
                if (sub[idx].length() > 0) {
                    TextView s = Ui.text(this, sub[idx], 9, 0x99FFFFFF);
                    s.setGravity(Gravity.CENTER);
                    cell.addView(s);
                }
                Ui.press(cell, new View.OnClickListener() {
                    public void onClick(View v) {
                        final Call c = CallService.current();
                        if (c == null) return;
                        Prefs.buzz(CallActivity.this, 16);
                        digits.append(String.valueOf(ch));
                        c.playDtmfTone(ch);
                        handler.postDelayed(new Runnable() {
                            public void run() { c.stopDtmfTone(); }
                        }, 150);
                    }
                });
                line.addView(cell, new LinearLayout.LayoutParams(0, dp(52), 1));
            }
            keys.addView(line);
        }
        keys.setVisibility(View.GONE);
        LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(-1, -2);
        klp.bottomMargin = dp(18);
        page.addView(keys, klp);
    }

    /** 3x2 frosted circular control grid matching reference layout:
     *  Top:    Audio   | Video   | Mute
     *  Bottom: More    | End     | Keypad
     */
    private void buildControlDeck(LinearLayout page) {
        controlDeck = Ui.column(this);
        controlDeck.setGravity(Gravity.CENTER_HORIZONTAL);

        LinearLayout topRow = Ui.row(this);
        topRow.setGravity(Gravity.CENTER);
        audioBtn = gridCell(topRow, "speaker", "Audio", GLASS_FILL, GLASS_STROKE, new View.OnClickListener() {
            public void onClick(View v) { handleAudioTap(); }
        });
        audioLabel = (TextView) ((LinearLayout) audioBtn.getParent()).getChildAt(1);

        videoBtn = gridCell(topRow, "video", "Video", GLASS_FILL, GLASS_STROKE, new View.OnClickListener() {
            public void onClick(View v) { toggleVideo(); }
        });
        videoLabel = (TextView) ((LinearLayout) videoBtn.getParent()).getChildAt(1);

        muteBtn = gridCell(topRow, "mic", "Mute", GLASS_FILL, GLASS_STROKE, new View.OnClickListener() {
            public void onClick(View v) {
                CallService s = CallService.instance;
                if (s != null && s.getCallAudioState() != null) {
                    Prefs.buzz(CallActivity.this, 18);
                    s.setMuted(!s.getCallAudioState().isMuted());
                }
            }
        });
        muteLabel = (TextView) ((LinearLayout) muteBtn.getParent()).getChildAt(1);
        controlDeck.addView(topRow, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout botRow = Ui.row(this);
        botRow.setGravity(Gravity.CENTER);
        botRow.setPadding(0, dp(22), 0, dp(6));

        moreBtn = gridCell(botRow, "more", "More", GLASS_FILL, GLASS_STROKE, new View.OnClickListener() {
            public void onClick(View v) {
                Prefs.buzz(CallActivity.this, 18);
                if (moreIsMerge) CallService.merge();
                else showMoreSheet();
            }
        });
        moreLabel = (TextView) ((LinearLayout) moreBtn.getParent()).getChildAt(1);

        endBtn = gridCell(botRow, "end", "End", END_RED, 0, new View.OnClickListener() {
            public void onClick(View v) {
                Prefs.buzz(CallActivity.this, 28);
                Call c = CallService.current();
                if (c != null) c.disconnect(); else finish();
            }
        });

        keypadBtn = gridCell(botRow, "dialpad", "Keypad", GLASS_FILL, GLASS_STROKE, new View.OnClickListener() {
            public void onClick(View v) {
                Prefs.buzz(CallActivity.this, 18);
                boolean show = keys.getVisibility() != View.VISIBLE;
                keys.setVisibility(show ? View.VISIBLE : View.GONE);
                if (show) Ui.enter(keys, 0);
                paintCircle(keypadBtn, "dialpad", show);
            }
        });
        keypadLabel = (TextView) ((LinearLayout) keypadBtn.getParent()).getChildAt(1);
        controlDeck.addView(botRow, new LinearLayout.LayoutParams(-1, -2));

        page.addView(controlDeck, new LinearLayout.LayoutParams(-1, -2));
    }

    private ImageView gridCell(LinearLayout row, String icon, String label, int bg, int stroke, View.OnClickListener l) {
        LinearLayout cell = Ui.column(this);
        cell.setGravity(Gravity.CENTER);
        ImageView b = new ImageView(this);
        b.setScaleType(ImageView.ScaleType.CENTER);
        b.setImageDrawable(new Ui.Icon(this, icon, Ui.WHITE, 28));
        b.setBackground(Ui.glass(bg, stroke, stroke == 0 ? 0 : dp(1), dp(36)));
        b.setContentDescription(label);
        Ui.press(b, l);
        cell.addView(b, new LinearLayout.LayoutParams(dp(72), dp(72)));
        TextView t = Ui.text(this, label, 13, 0xCCFFFFFF);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(8), 0, 0);
        cell.addView(t);
        row.addView(cell, new LinearLayout.LayoutParams(0, -2, 1));
        return b;
    }

    private void buildIncomingDeck(LinearLayout page) {
        incomingDeck = Ui.column(this);
        incomingDeck.setGravity(Gravity.CENTER_HORIZONTAL);

        LinearLayout quickRow = Ui.row(this);
        quickRow.setGravity(Gravity.CENTER);
        quickRow.setPadding(0, 0, 0, dp(22));

        replyBtn = Ui.text(this, "Message", 13, Ui.WHITE);
        replyBtn.setTypeface(Ui.medium());
        replyBtn.setBackground(Ui.glass(GLASS_FILL, GLASS_STROKE, dp(1), dp(20)));
        replyBtn.setPadding(dp(18), dp(10), dp(18), dp(10));
        Ui.press(replyBtn, new View.OnClickListener() {
            public void onClick(View v) { quickReply(); }
        });
        quickRow.addView(replyBtn);

        videoAnswerBtn = Ui.text(this, "Video Answer", 13, Ui.WHITE);
        videoAnswerBtn.setTypeface(Ui.medium());
        videoAnswerBtn.setBackground(Ui.glass(GLASS_FILL, GLASS_STROKE, dp(1), dp(20)));
        videoAnswerBtn.setPadding(dp(18), dp(10), dp(18), dp(10));
        videoAnswerBtn.setVisibility(View.GONE);
        Ui.press(videoAnswerBtn, new View.OnClickListener() {
            public void onClick(View v) {
                Call c = CallService.ringingCall();
                if (c != null) c.answer(VideoProfile.STATE_BIDIRECTIONAL);
            }
        });
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(-2, -2);
        vlp.leftMargin = dp(12);
        quickRow.addView(videoAnswerBtn, vlp);

        incomingDeck.addView(quickRow, new LinearLayout.LayoutParams(-1, -2));

        // Dual Tap + Swipe to Answer/Reject deck
        answerDeck = new AnswerDeck(this, new Runnable() {
            public void run() {
                Call c = CallService.ringingCall();
                if (c != null) c.answer(0);
            }
        }, new Runnable() {
            public void run() {
                Call c = CallService.ringingCall();
                if (c != null) c.reject(false, null);
            }
        });
        incomingDeck.addView(answerDeck, new LinearLayout.LayoutParams(-1, dp(84)));
        page.addView(incomingDeck, new LinearLayout.LayoutParams(-1, -2));
    }

    private void paintCircle(ImageView v, String icon, boolean active) {
        v.setImageDrawable(new Ui.Icon(this, icon, active ? 0xFF0E1620 : Ui.WHITE, 28));
        v.setBackground(Ui.glass(active ? GLASS_ACTIVE_FILL : GLASS_FILL,
                active ? 0 : GLASS_STROKE, active ? 0 : dp(1), dp(36)));
    }

    private void handleAudioTap() {
        CallService s = CallService.instance;
        if (s == null || s.getCallAudioState() == null) return;
        CallAudioState a = s.getCallAudioState();
        int mask = a.getSupportedRouteMask();
        boolean hasBt = (mask & CallAudioState.ROUTE_BLUETOOTH) != 0;
        boolean hasWired = (mask & CallAudioState.ROUTE_WIRED_HEADSET) != 0;
        Prefs.buzz(this, 18);
        if (!hasBt && !hasWired) {
            boolean loud = a.getRoute() == CallAudioState.ROUTE_SPEAKER;
            s.setAudioRoute(loud ? CallAudioState.ROUTE_WIRED_OR_EARPIECE : CallAudioState.ROUTE_SPEAKER);
            return;
        }
        // Multiple audio routes available -> show crisp route picker
        final java.util.List<String> names = new java.util.ArrayList<String>();
        final java.util.List<Integer> routes = new java.util.ArrayList<Integer>();
        if (hasBt) { names.add("Bluetooth"); routes.add(CallAudioState.ROUTE_BLUETOOTH); }
        if (hasWired) { names.add("Wired headset"); routes.add(CallAudioState.ROUTE_WIRED_HEADSET); }
        else { names.add("Phone earpiece"); routes.add(CallAudioState.ROUTE_EARPIECE); }
        names.add("Speaker"); routes.add(CallAudioState.ROUTE_SPEAKER);
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle("Audio output")
                .setItems(names.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dialog, int which) {
                        if (CallService.instance != null) CallService.instance.setAudioRoute(routes.get(which));
                    }
                }).show();
        Ui.m3(d);
    }

    private void toggleVideo() {
        Call c = CallService.ongoingPrimary();
        if (c == null) return;
        Prefs.buzz(this, 18);
        if (!Data.can(this, Manifest.permission.CAMERA)) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAMERA);
            return;
        }
        InCallService.VideoCall vc = c.getVideoCall();
        if (vc == null) {
            Toast.makeText(this, "Video call isn't supported on this call", Toast.LENGTH_SHORT).show();
            return;
        }
        if (CallService.isVideoCall(c)) {
            videoPaused = !videoPaused;
            vc.sendSessionModifyRequest(new VideoProfile(videoPaused ? VideoProfile.STATE_PAUSED : VideoProfile.STATE_BIDIRECTIONAL));
            update();
        } else if (CallService.canUpgradeVideo(c)) {
            vc.sendSessionModifyRequest(new VideoProfile(VideoProfile.STATE_BIDIRECTIONAL));
            Toast.makeText(this, "Requesting video call…", Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, "Video call isn't supported by this carrier or contact", Toast.LENGTH_SHORT).show();
        }
    }

    private void flipCamera() {
        frontCamera = !frontCamera;
        Prefs.buzz(this, 18);
        applyCamera();
    }

    private void applyCamera() {
        if (boundVideoCall == null) return;
        try {
            CameraManager cm = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
            int want = frontCamera ? CameraCharacteristics.LENS_FACING_FRONT : CameraCharacteristics.LENS_FACING_BACK;
            for (String id : cm.getCameraIdList()) {
                Integer facing = cm.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING);
                if (facing != null && facing == want) {
                    boundVideoCall.setCamera(id);
                    return;
                }
            }
        } catch (Exception ignored) {
        }
    }

    private void bindVideo(Call c) {
        InCallService.VideoCall vc = c == null ? null : c.getVideoCall();
        if (vc == boundVideoCall) return;
        unbindVideo();
        boundVideoCall = vc;
        if (boundVideoCall != null) {
            boundVideoCall.registerCallback(videoCallback);
            if (remoteSurface != null) boundVideoCall.setDisplaySurface(remoteSurface);
            if (localSurface != null) {
                boundVideoCall.setPreviewSurface(localSurface);
                applyCamera();
            }
        }
    }

    private void unbindVideo() {
        if (boundVideoCall != null) {
            try {
                boundVideoCall.unregisterCallback(videoCallback);
                boundVideoCall.setDisplaySurface(null);
                boundVideoCall.setPreviewSurface(null);
            } catch (Exception ignored) {
            }
            boundVideoCall = null;
        }
    }

    /** Frosted bottom tools sheet: Add call, Hold/Resume, Swap, Merge, Manage Conference, Flip Camera. */
    private void showMoreSheet() {
        if (moreSheet != null && moreSheet.isShowing()) moreSheet.dismiss();
        final Call c = CallService.ongoingPrimary();
        if (c == null) return;

        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout sheet = Ui.column(this);
        GradientDrawable bg = Ui.glass(0xF2121C28, 0x33FFFFFF, dp(1), 0);
        float r = dp(28);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        sheet.setBackground(bg);
        sheet.setPadding(dp(20), dp(12), dp(20), dp(22));

        View handle = new View(this);
        handle.setBackground(Ui.round(0x55FFFFFF, dp(2)));
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(dp(36), dp(4));
        hp.gravity = Gravity.CENTER_HORIZONTAL;
        hp.bottomMargin = dp(16);
        sheet.addView(handle, hp);

        TextView head = Ui.text(this, "Call tools", 17, Ui.WHITE);
        head.setTypeface(Ui.medium());
        head.setPadding(dp(6), 0, dp(6), dp(14));
        sheet.addView(head);

        boolean holding = c.getState() == Call.STATE_HOLDING;
        sheetRow(sheet, "add", "Add call", "Dial another person to merge", true, new View.OnClickListener() {
            public void onClick(View v) {
                d.dismiss();
                startActivity(new Intent(CallActivity.this, MainActivity.class)
                        .setAction(Intent.ACTION_DIAL)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }
        });

        sheetRow(sheet, "hold", holding ? "Resume call" : "Hold call",
                holding ? "Bring this call back" : "Pause audio temporarily",
                CallService.canHold(c), new View.OnClickListener() {
            public void onClick(View v) {
                d.dismiss();
                if (c.getState() == Call.STATE_HOLDING) c.unhold(); else c.hold();
            }
        });

        if (CallService.canSwap()) {
            sheetRow(sheet, "swap", "Swap calls", "Switch between active and held call", true, new View.OnClickListener() {
                public void onClick(View v) {
                    d.dismiss();
                    CallService.swap();
                }
            });
        }

        if (CallService.canMerge()) {
            sheetRow(sheet, "merge", "Merge calls", "Combine into a conference call", true, new View.OnClickListener() {
                public void onClick(View v) {
                    d.dismiss();
                    CallService.merge();
                }
            });
        }

        if (CallService.canManageConference(c)) {
            sheetRow(sheet, "people", "Manage conference", "Split or drop participants", true, new View.OnClickListener() {
                public void onClick(View v) {
                    d.dismiss();
                    showConferenceSheet();
                }
            });
        }

        if (CallService.isVideoCall(c)) {
            sheetRow(sheet, "flip_cam", "Flip camera", "Switch front and back camera", true, new View.OnClickListener() {
                public void onClick(View v) {
                    d.dismiss();
                    flipCamera();
                }
            });
        }

        showBottomDialog(d, sheet);
        moreSheet = d;
    }

    private void sheetRow(LinearLayout parent, String icon, String title, String sub, boolean enabled, View.OnClickListener l) {
        LinearLayout row = Ui.row(this);
        row.setPadding(dp(8), dp(12), dp(8), dp(12));
        row.setAlpha(enabled ? 1f : 0.4f);
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER);
        iv.setImageDrawable(new Ui.Icon(this, icon, Ui.WHITE, 22));
        iv.setBackground(Ui.glass(GLASS_FILL, GLASS_STROKE, dp(1), dp(22)));
        row.addView(iv, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout mid = Ui.column(this);
        mid.setPadding(dp(14), 0, 0, 0);
        TextView t = Ui.text(this, title, 15, Ui.WHITE);
        t.setTypeface(Ui.medium());
        mid.addView(t);
        TextView s = Ui.text(this, sub, 12, 0x99FFFFFF);
        mid.addView(s);
        row.addView(mid, new LinearLayout.LayoutParams(0, -2, 1));
        if (enabled) Ui.press(row, l);
        parent.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    /** Full Conference Participants Manager: shows every child call with Split + End + Add. */
    private void showConferenceSheet() {
        if (confSheet != null && confSheet.isShowing()) confSheet.dismiss();
        final Call conf = CallService.ongoingPrimary();
        if (conf == null || !CallService.isConference(conf)) return;

        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout sheet = Ui.column(this);
        GradientDrawable bg = Ui.glass(0xF5121C28, 0x33FFFFFF, dp(1), 0);
        float r = dp(28);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        sheet.setBackground(bg);
        sheet.setPadding(dp(20), dp(12), dp(20), dp(22));

        View handle = new View(this);
        handle.setBackground(Ui.round(0x55FFFFFF, dp(2)));
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(dp(36), dp(4));
        hp.gravity = Gravity.CENTER_HORIZONTAL;
        hp.bottomMargin = dp(16);
        sheet.addView(handle, hp);

        List<Call> kids = CallService.participants(conf);
        TextView head = Ui.text(this, "Conference (" + kids.size() + ")", 18, Ui.WHITE);
        head.setTypeface(Ui.medium());
        head.setPadding(dp(4), 0, dp(4), dp(14));
        sheet.addView(head);

        if (kids.isEmpty()) {
            TextView empty = Ui.text(this, "Carrier manages participants on the network.", 14, 0xAAFFFFFF);
            empty.setPadding(dp(4), dp(8), dp(4), dp(16));
            sheet.addView(empty);
        } else {
            for (final Call child : kids) {
                LinearLayout row = Ui.row(this);
                row.setPadding(dp(4), dp(10), dp(4), dp(10));
                String num = CallService.number(child);
                String[] hit = Data.lookup(this, num);
                String who = CallService.displayName(this, child);

                Ui.Avatar av = new Ui.Avatar(this, 160);
                av.setFallbackColors(0x28FFFFFF, Ui.WHITE);
                av.set(who, hit != null ? hit[2] : null);
                row.addView(av, new LinearLayout.LayoutParams(dp(44), dp(44)));

                LinearLayout info = Ui.column(this);
                info.setPadding(dp(12), 0, dp(8), 0);
                TextView cn = Ui.text(this, who, 15, Ui.WHITE);
                cn.setTypeface(Ui.medium());
                cn.setSingleLine();
                cn.setEllipsize(TextUtils.TruncateAt.END);
                info.addView(cn);
                if (num.length() > 0 && !who.equals(num)) {
                    TextView cs = Ui.text(this, num, 12, 0x99FFFFFF);
                    cs.setSingleLine();
                    info.addView(cs);
                }
                row.addView(info, new LinearLayout.LayoutParams(0, -2, 1));

                if (CallService.canSplit(child)) {
                    ImageView split = new ImageView(this);
                    split.setScaleType(ImageView.ScaleType.CENTER);
                    split.setImageDrawable(new Ui.Icon(this, "split", Ui.WHITE, 20));
                    split.setBackground(Ui.glass(GLASS_FILL, GLASS_STROKE, dp(1), dp(20)));
                    split.setContentDescription("Split from conference");
                    Ui.press(split, new View.OnClickListener() {
                        public void onClick(View v) {
                            Prefs.buzz(CallActivity.this, 20);
                            child.splitFromConference();
                            d.dismiss();
                        }
                    });
                    LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(dp(40), dp(40));
                    slp.rightMargin = dp(8);
                    row.addView(split, slp);
                }

                if (CallService.canDisconnectChild(child) || true) {
                    ImageView drop = new ImageView(this);
                    drop.setScaleType(ImageView.ScaleType.CENTER);
                    drop.setImageDrawable(new Ui.Icon(this, "end", Ui.WHITE, 20));
                    drop.setBackground(Ui.round(END_RED, dp(20)));
                    drop.setContentDescription("Remove from conference");
                    Ui.press(drop, new View.OnClickListener() {
                        public void onClick(View v) {
                            Prefs.buzz(CallActivity.this, 25);
                            child.disconnect();
                            d.dismiss();
                        }
                    });
                    row.addView(drop, new LinearLayout.LayoutParams(dp(40), dp(40)));
                }
                sheet.addView(row, new LinearLayout.LayoutParams(-1, -2));
            }
        }

        TextView addBtn = Ui.text(this, "+ Add participant", 14, 0xFF0E1620);
        addBtn.setTypeface(Ui.medium());
        addBtn.setGravity(Gravity.CENTER);
        addBtn.setBackground(Ui.round(Ui.WHITE, dp(22)));
        addBtn.setPadding(dp(16), dp(12), dp(16), dp(12));
        Ui.press(addBtn, new View.OnClickListener() {
            public void onClick(View v) {
                d.dismiss();
                startActivity(new Intent(CallActivity.this, MainActivity.class)
                        .setAction(Intent.ACTION_DIAL)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }
        });
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, -2);
        alp.topMargin = dp(14);
        sheet.addView(addBtn, alp);

        showBottomDialog(d, sheet);
        confSheet = d;
    }

    private void showBottomDialog(final Dialog d, final View sheet) {
        FrameLayout container = new FrameLayout(this);
        container.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { d.dismiss(); }
        });
        sheet.setClickable(true);
        container.addView(sheet, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        d.setContentView(container);
        Window w = d.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(0));
        w.setGravity(Gravity.BOTTOM);
        w.setLayout(-1, -1);
        w.setDimAmount(0.55f);
        w.setWindowAnimations(0);
        sheet.setTranslationY(dp(360));
        d.show();
        w.setLayout(-1, -1);
        sheet.animate().translationY(0).setDuration(300).setInterpolator(new DecelerateInterpolator(2.2f)).start();
    }

    private void update() {
        Call ongoing = CallService.ongoingPrimary();
        Call ringCall = CallService.ringingCall();
        Call c = ongoing != null ? ongoing : ringCall;
        if (c == null) c = CallService.current();
        if (c == null) {
            near(false);
            unbindVideo();
            if (accounts != null) accounts.dismiss();
            if (moreSheet != null && moreSheet.isShowing()) moreSheet.dismiss();
            if (confSheet != null && confSheet.isShowing()) confSheet.dismiss();
            finishAndRemoveTask();
            return;
        }

        // Bind video call if present
        bindVideo(c);
        boolean isVid = CallService.isVideoCall(c);
        remoteVideo.setVisibility(isVid ? View.VISIBLE : View.GONE);
        videoScrim.setVisibility(isVid ? View.VISIBLE : View.GONE);
        localVideo.setVisibility(isVid && !videoPaused ? View.VISIBLE : View.GONE);

        // Call waiting overlay (ongoing call + second incoming call)
        boolean callWaiting = ongoing != null && ringCall != null && ringCall != ongoing;
        waitingCard.setVisibility(callWaiting ? View.VISIBLE : View.GONE);
        if (callWaiting) {
            String wName = CallService.displayName(this, ringCall);
            String wNum = CallService.number(ringCall);
            waitingTitle.setText(wName);
            waitingSub.setText(wNum.length() > 0 && !wName.equals(wNum) ? "Call waiting · " + wNum : "Incoming call waiting");
        }

        // Primary caller identity & conference header
        boolean isConf = CallService.isConference(c);
        String num = CallService.number(c);
        int partCount = CallService.participants(c).size();
        String key = (isConf ? "CONF:" + partCount : num);
        if (!key.equals(shownKey)) {
            shownKey = key;
            if (isConf) {
                name.setText("Conference call");
                avatar.setVisibility(View.GONE);
                confAvatarIcon.setVisibility(View.VISIBLE);
            } else {
                String[] hit = Data.lookup(this, num);
                String who = CallService.displayName(this, c);
                name.setText(who);
                confAvatarIcon.setVisibility(View.GONE);
                avatar.setVisibility(View.VISIBLE);
                avatar.set(who, hit != null ? hit[2] : null);
            }
            digits.setText("");
        }

        int state = c.getState();
        boolean ringingStandalone = (state == Call.STATE_RINGING && ongoing == null);
        String s = "Calling…";
        if (ringingStandalone) s = isVid ? "Incoming video call" : "Incoming call";
        else if (state == Call.STATE_ACTIVE) {
            Call.Details details = c.getDetails();
            long since = details == null ? 0 : details.getConnectTimeMillis();
            if (since <= 0) since = System.currentTimeMillis();
            String elapsed = DateUtils.formatElapsedTime(Math.max(0, (System.currentTimeMillis() - since) / 1000));
            s = isConf && partCount > 0 ? partCount + " participants · " + elapsed : elapsed;
        } else if (state == Call.STATE_HOLDING) s = "On hold";
        else if (state == Call.STATE_DISCONNECTED || state == Call.STATE_DISCONNECTING) s = "Call ended";
        else if (state == SELECT_ACCOUNT) {
            s = "Choose a SIM";
            chooseAccount(c);
        }
        status.setText(!isConf && num.length() > 0 && !name.getText().toString().equals(num) ? num + "  ·  " + s : s);

        // Conference manage pill
        boolean showConfPill = !ringingStandalone && CallService.canManageConference(c);
        confPill.setVisibility(showConfPill ? View.VISIBLE : View.GONE);
        if (showConfPill) {
            confPillText.setText(partCount > 0 ? "Manage " + partCount + " participants ›" : "Manage conference ›");
        }

        // Secondary call bar (Swap + Merge)
        Call sec = CallService.secondary();
        boolean showSec = !ringingStandalone && sec != null;
        secondaryBar.setVisibility(showSec ? View.VISIBLE : View.GONE);
        if (showSec) {
            secondaryName.setText(CallService.displayName(this, sec));
            secondaryState.setText(sec.getState() == Call.STATE_HOLDING ? "On hold" : "Active");
            swapBtn.setVisibility(CallService.canSwap() ? View.VISIBLE : View.GONE);
            mergePillBtn.setVisibility(CallService.canMerge() ? View.VISIBLE : View.GONE);
        }

        // Switch between incoming tap+swipe deck and ongoing 3x2 frosted control deck
        incomingDeck.setVisibility(ringingStandalone ? View.VISIBLE : View.GONE);
        controlDeck.setVisibility(ringingStandalone ? View.GONE : View.VISIBLE);
        if (ringingStandalone) {
            keys.setVisibility(View.GONE);
            replyBtn.setVisibility(num.length() > 0 ? View.VISIBLE : View.GONE);
            videoAnswerBtn.setVisibility(isVid ? View.VISIBLE : View.GONE);
            answerDeck.reset();
        }

        // Pulse ring while ringing or dialing
        boolean animate = ringingStandalone || state == Call.STATE_DIALING || state == Call.STATE_CONNECTING;
        if (animate && !pulse.isStarted()) pulse.start();
        else if (!animate) {
            pulse.cancel();
            ring.setAlpha(0f);
        }

        // Repaint 3x2 controls only when state changes
        CallAudioState audio = CallService.instance == null ? null : CallService.instance.getCallAudioState();
        int route = audio == null ? CallAudioState.ROUTE_EARPIECE : audio.getRoute();
        boolean muted = audio != null && audio.isMuted();
        boolean speakerOn = route == CallAudioState.ROUTE_SPEAKER;
        boolean btOn = route == CallAudioState.ROUTE_BLUETOOTH;
        boolean wiredOn = route == CallAudioState.ROUTE_WIRED_HEADSET;
        boolean canMergeNow = CallService.canMerge();
        boolean vidActive = isVid && !videoPaused;

        int pKey = (muted ? 1 : 0) | (speakerOn ? 2 : 0) | (btOn ? 4 : 0) | (wiredOn ? 8 : 0)
                | (canMergeNow ? 16 : 0) | (vidActive ? 32 : 0) | (isVid ? 64 : 0);
        if (pKey != paintKey) {
            paintKey = pKey;
            String audioIcon = btOn ? "bluetooth" : wiredOn ? "headset" : "speaker";
            audioLabel.setText(btOn ? "Bluetooth" : wiredOn ? "Headset" : speakerOn ? "Speaker" : "Audio");
            paintCircle(audioBtn, audioIcon, speakerOn || btOn);

            videoLabel.setText(isVid ? (videoPaused ? "Video off" : "Video") : "Video");
            paintCircle(videoBtn, isVid && videoPaused ? "video_off" : "video", vidActive);

            muteLabel.setText(muted ? "Muted" : "Mute");
            paintCircle(muteBtn, muted ? "mute" : "mic", muted);

            moreIsMerge = canMergeNow;
            moreLabel.setText(canMergeNow ? "Merge" : "More");
            paintCircle(moreBtn, canMergeNow ? "merge" : "more", canMergeNow);
        }

        boolean earpiece = route == CallAudioState.ROUTE_EARPIECE;
        near(earpiece && !isVid && (state == Call.STATE_ACTIVE || state == Call.STATE_DIALING));
    }

    private void quickReply() {
        final Call c = CallService.ringingCall();
        if (c == null) return;
        final String[] all = Prefs.replies(this);
        AlertDialog d = new AlertDialog.Builder(this).setTitle("Decline and send")
                .setItems(all, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dialog, int which) {
                        if (c.getState() == Call.STATE_RINGING) c.reject(true, all[which]);
                    }
                }).show();
        Ui.m3(d);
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
            Ui.m3(accounts);
        } catch (SecurityException e) {
            c.disconnect();
            Toast.makeText(this, "Allow the Phone permission to choose a SIM", Toast.LENGTH_LONG).show();
        }
    }

    /**
     * Dual Tap + Swipe to Answer / Reject control.
     * - Tap the red Decline circle or swipe left to reject.
     * - Tap the green Answer circle or swipe right to answer.
     * - Smooth spring-back animation and haptic feedback, zero tap highlight.
     */
    private static final class AnswerDeck extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Drawable declineIcon, answerIcon;
        private final Runnable onAnswer, onDecline;
        private final ValueAnimator shimmer = ValueAnimator.ofFloat(0f, 1f);
        private final float touchSlop;

        // mode: 0 = idle, -1 = dragging decline knob right, 1 = dragging answer knob left, 2 = dragging pill center
        private int mode = 0;
        private float downX, downY, dragX;
        private boolean moved, fired;

        AnswerDeck(Context c, Runnable onAnswer, Runnable onDecline) {
            super(c);
            this.onAnswer = onAnswer;
            this.onDecline = onDecline;
            this.declineIcon = new Ui.Icon(c, "end", Ui.WHITE, 28);
            this.answerIcon = new Ui.Icon(c, "call", Ui.WHITE, 28);
            this.touchSlop = ViewConfiguration.get(c).getScaledTouchSlop();
            setContentDescription("Tap or swipe to answer or decline");
            shimmer.setDuration(1800);
            shimmer.setRepeatCount(ValueAnimator.INFINITE);
            shimmer.setInterpolator(new LinearInterpolator());
            shimmer.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(ValueAnimator a) { invalidate(); }
            });
        }

        void reset() {
            fired = false;
            mode = 0;
            dragX = 0;
            invalidate();
        }

        @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); shimmer.start(); }
        @Override protected void onDetachedFromWindow() { shimmer.cancel(); super.onDetachedFromWindow(); }

        private void fireAnswer() {
            if (fired) return;
            fired = true;
            Prefs.buzz(getContext(), 30);
            onAnswer.run();
        }

        private void fireDecline() {
            if (fired) return;
            fired = true;
            Prefs.buzz(getContext(), 30);
            onDecline.run();
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (fired) return true;
            float w = getWidth(), h = getHeight();
            float r = h * 0.41f;
            float leftCx = h / 2f;
            float rightCx = w - h / 2f;
            float maxTravel = Math.max(1f, (rightCx - leftCx) * 0.65f);

            int act = e.getAction();
            if (act == MotionEvent.ACTION_DOWN) {
                downX = e.getX();
                downY = e.getY();
                dragX = 0;
                moved = false;
                if (Math.abs(downX - leftCx) <= r * 1.45f) mode = -1;
                else if (Math.abs(downX - rightCx) <= r * 1.45f) mode = 1;
                else mode = 2;
                getParent().requestDisallowInterceptTouchEvent(true);
                invalidate();
                return true;
            } else if (act == MotionEvent.ACTION_MOVE && mode != 0) {
                float dx = e.getX() - downX;
                float dy = e.getY() - downY;
                if (!moved && Math.hypot(dx, dy) > touchSlop) moved = true;
                if (mode == -1) {
                    // Decline knob drags inward (right) to confirm decline
                    dragX = Math.max(0f, Math.min(maxTravel, dx));
                } else if (mode == 1) {
                    // Answer knob drags inward (left) to confirm answer
                    dragX = Math.min(0f, Math.max(-maxTravel, dx));
                } else {
                    // Center drag: right -> answer, left -> decline
                    dragX = Math.max(-maxTravel, Math.min(maxTravel, dx));
                }
                invalidate();
                return true;
            } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                if (act == MotionEvent.ACTION_UP) {
                    if (!moved) {
                        // Quick TAP directly on Decline or Answer circle!
                        if (mode == -1) { fireDecline(); return true; }
                        if (mode == 1) { fireAnswer(); return true; }
                    } else {
                        float progress = Math.abs(dragX) / maxTravel;
                        if (progress >= 0.42f) {
                            if (mode == -1 || (mode == 2 && dragX < 0)) { fireDecline(); return true; }
                            if (mode == 1 || (mode == 2 && dragX > 0)) { fireAnswer(); return true; }
                        }
                    }
                }
                // Spring back cleanly
                final float from = dragX;
                mode = 0;
                ValueAnimator back = ValueAnimator.ofFloat(from, 0f).setDuration(280);
                back.setInterpolator(new OvershootInterpolator(1.6f));
                back.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                    public void onAnimationUpdate(ValueAnimator a) {
                        dragX = (Float) a.getAnimatedValue();
                        invalidate();
                    }
                });
                back.start();
                return true;
            }
            return super.onTouchEvent(e);
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float r = h * 0.41f;
            float cy = h / 2f;
            float leftCx = h / 2f + (mode == -1 ? dragX : 0);
            float rightCx = w - h / 2f + (mode == 1 ? dragX : 0);
            float maxTravel = Math.max(1f, (w - h) * 0.65f);
            float frac = Math.min(1f, Math.abs(dragX) / maxTravel);

            // Frosted pill track
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0x22FFFFFF);
            c.drawRoundRect(new RectF(0, 0, w, h), h / 2f, h / 2f, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Ui.dp(getContext(), 1));
            p.setColor(0x28FFFFFF);
            c.drawRoundRect(new RectF(1, 1, w - 1, h - 1), h / 2f, h / 2f, p);
            p.setStyle(Paint.Style.FILL);

            // Dynamic color trail while swiping
            if (frac > 0.02f) {
                boolean isDecline = (mode == -1 || (mode == 2 && dragX < 0));
                p.setColor(isDecline ? END_RED : Ui.GREEN);
                p.setAlpha((int) (95 * frac));
                c.drawRoundRect(new RectF(0, 0, w, h), h / 2f, h / 2f, p);
            }

            // Center breathing hint ("‹  Tap or swipe  ›")
            float t = (Float) shimmer.getAnimatedValue();
            float pulseAlpha = 0.55f + 0.35f * (float) Math.sin(t * Math.PI * 2);
            p.setColor(Ui.WHITE);
            p.setAlpha((int) (255 * pulseAlpha * Math.max(0f, 1f - frac * 1.8f)));
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(Ui.dp(getContext(), 13));
            p.setTypeface(Ui.medium());
            c.drawText("‹  Tap or swipe  ›", w / 2f + (mode == 2 ? dragX * 0.25f : 0),
                    cy - (p.ascent() + p.descent()) / 2f, p);

            // Red Decline circle (left)
            float leftScale = (mode == -1 ? 1.07f : 1f);
            p.setAlpha(255);
            p.setColor(END_RED);
            c.drawCircle(leftCx, cy, r * leftScale, p);
            int iconHalf = (int) (r * 0.48f * leftScale);
            declineIcon.setBounds((int) leftCx - iconHalf, (int) cy - iconHalf, (int) leftCx + iconHalf, (int) cy + iconHalf);
            declineIcon.draw(c);

            // Green Answer circle (right)
            float rightScale = (mode == 1 ? 1.07f : 1f);
            p.setColor(Ui.GREEN);
            c.drawCircle(rightCx, cy, r * rightScale, p);
            int aHalf = (int) (r * 0.48f * rightScale);
            answerIcon.setBounds((int) rightCx - aHalf, (int) cy - aHalf, (int) rightCx + aHalf, (int) cy + aHalf);
            answerIcon.draw(c);
        }
    }
}
