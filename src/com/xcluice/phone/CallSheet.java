package com.xcluice.phone;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.*;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.*;

/** Confirm-call bottom sheet: photo with ripple rings and a slide-to-call track. */
final class CallSheet {
    static void show(Activity a, String name, String number, String photo) {
        show(a, name, number, photo, null);
    }

    /** With a source view (the tapped row's photo), that photo travels up into the sheet. */
    private static Dialog open;

    static void show(final Activity a, final String name, final String number, final String photo, final View source) {
        // Two quick taps must not stack two sheets.
        if (open != null && open.isShowing() && open.getOwnerActivity() == a) return;
        final Dialog d = new Dialog(a);
        d.setOwnerActivity(a);
        open = d;
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        final int dp = Ui.dp(a, 1);
        boolean night = Ui.dark(a);

        final LinearLayout sheet = Ui.column(a);
        sheet.setGravity(Gravity.CENTER_HORIZONTAL);
        GradientDrawable bg = Ui.round(night ? 0xFF1A1A1A : Ui.WHITE, 0);
        float r = 36 * dp;
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        sheet.setBackground(bg);
        sheet.setPadding(24 * dp, 12 * dp, 24 * dp, 14 * dp);

        View handle = new View(a);
        handle.setBackground(Ui.round(0x55888888, 2 * dp));
        sheet.addView(handle, new LinearLayout.LayoutParams(32 * dp, 4 * dp));

        final FrameLayout face = new FrameLayout(a);
        face.addView(new Rings(a), new FrameLayout.LayoutParams(-1, -1));
        final Ui.Avatar avatar = new Ui.Avatar(a, 384);
        avatar.set(name, photo);
        face.addView(avatar, new FrameLayout.LayoutParams(116 * dp, 116 * dp, Gravity.CENTER));
        sheet.addView(face, new LinearLayout.LayoutParams(196 * dp, 184 * dp));
        final boolean flies = source != null && source.getWidth() > 0 && source.isShown();
        if (flies) {
            avatar.setVisibility(View.INVISIBLE);   // the travelling copy lands here
        } else {
            avatar.setScaleX(.4f);
            avatar.setScaleY(.4f);
            avatar.animate().scaleX(1).scaleY(1).setDuration(420).setInterpolator(new OvershootInterpolator(2f)).start();
        }

        TextView title = Ui.text(a, name, 26, Ui.INK);
        title.setTypeface(Ui.medium());
        title.setGravity(Gravity.CENTER);
        title.setMaxLines(2);
        sheet.addView(title, new LinearLayout.LayoutParams(-1, -2));
        TextView sub = Ui.text(a, name.equals(number) ? "Not in contacts" : number, 15, Ui.GREY);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, 4 * dp, 0, 22 * dp);
        sheet.addView(sub, new LinearLayout.LayoutParams(-1, -2));

        Slider slider = new Slider(a, new Runnable() {
            public void run() {
                d.dismiss();
                Data.call(a, number);
            }
        });
        sheet.addView(slider, new LinearLayout.LayoutParams(-1, 72 * dp));

        TextView cancel = Ui.text(a, "Cancel", 15, Ui.INK);
        cancel.setTypeface(Ui.medium());
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(0, 18 * dp, 0, 10 * dp);
        Ui.press(cancel, new View.OnClickListener() {
            public void onClick(View v) { d.dismiss(); }
        });
        sheet.addView(cancel, new LinearLayout.LayoutParams(-1, -2));

        // The window covers the whole screen so the photo can fly in from the list above the sheet.
        final FrameLayout root = new FrameLayout(a);
        root.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { d.dismiss(); }
        });
        sheet.setClickable(true);
        root.addView(sheet, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        d.setContentView(root);
        Window w = d.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(0));
        w.setGravity(Gravity.BOTTOM);
        w.setLayout(-1, -1);
        w.setDimAmount(.6f);
        w.setWindowAnimations(0);
        sheet.setTranslationY(520 * dp);
        if (flies) lift(a, d, root, sheet, face, avatar, source, name, photo);
        d.show();
        w.setLayout(-1, -1);
        sheet.animate().translationY(0).setDuration(380).setInterpolator(new DecelerateInterpolator(2.4f)).start();
    }

    /** Hides the row's photo and flies a copy along a curve to the sheet's photo, growing as it goes. */
    private static void lift(final Activity a, Dialog d, final FrameLayout root, final View sheet, final View face,
                             final Ui.Avatar landing, final View source, String name, String photo) {
        final int dp = Ui.dp(a, 1);
        final int[] from = new int[2];
        source.getLocationOnScreen(from);
        final int size = source.getWidth();
        source.setAlpha(0f);
        d.setOnDismissListener(new DialogInterface.OnDismissListener() {
            public void onDismiss(DialogInterface x) { source.animate().alpha(1f).setDuration(200).start(); }
        });

        final Ui.Avatar fly = new Ui.Avatar(a, 384);
        fly.set(name, photo);
        fly.setElevation(14 * dp);
        fly.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setOval(0, 0, v.getWidth(), v.getHeight()); }
        });
        root.addView(fly, new FrameLayout.LayoutParams(size, size, Gravity.TOP | Gravity.LEFT));

        root.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            public boolean onPreDraw() {
                root.getViewTreeObserver().removeOnPreDrawListener(this);
                int[] at = new int[2];
                root.getLocationOnScreen(at);
                // Layout positions ignore the sheet's slide, so the landing spot is exact.
                final float end = 116 * dp;
                final float x0 = from[0] - at[0] + size / 2f, y0 = from[1] - at[1] + size / 2f;
                final float x1 = sheet.getLeft() + face.getLeft() + landing.getLeft() + end / 2f;
                final float y1 = sheet.getTop() + face.getTop() + landing.getTop() + end / 2f;
                final float grow = end / size;
                // Swing out sideways first, then settle down into place.
                final float cx = x1, cy = y0;
                fly.setX(x0 - size / 2f);
                fly.setY(y0 - size / 2f);

                ValueAnimator go = ValueAnimator.ofFloat(0f, 1f);
                go.setDuration(560);
                go.setInterpolator(new PathInterpolator(.2f, 0f, 0f, 1f));
                go.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                    public void onAnimationUpdate(ValueAnimator v) {
                        float t = (Float) v.getAnimatedValue(), u = 1 - t;
                        float x = u * u * x0 + 2 * u * t * cx + t * t * x1;
                        float y = u * u * y0 + 2 * u * t * cy + t * t * y1;
                        float s = 1 + (grow - 1) * t;
                        fly.setX(x - size / 2f);
                        fly.setY(y - size / 2f);
                        fly.setScaleX(s);
                        fly.setScaleY(s);
                    }
                });
                go.addListener(new android.animation.AnimatorListenerAdapter() {
                    @Override public void onAnimationEnd(android.animation.Animator an) {
                        landing.setVisibility(View.VISIBLE);
                        landing.setScaleX(.94f);
                        landing.setScaleY(.94f);
                        landing.animate().scaleX(1).scaleY(1).setDuration(260).setInterpolator(new OvershootInterpolator(3f)).start();
                        root.removeView(fly);
                    }
                });
                go.start();
                return true;
            }
        });
    }

    /** Three green rings that keep expanding behind the photo. */
    private static final class Rings extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final ValueAnimator loop = ValueAnimator.ofFloat(0f, 1f);

        Rings(Context c) {
            super(c);
            p.setColor(Ui.GREEN);
            loop.setDuration(2200);
            loop.setRepeatCount(ValueAnimator.INFINITE);
            loop.setInterpolator(new LinearInterpolator());
            loop.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(ValueAnimator a) { invalidate(); }
            });
        }

        @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); loop.start(); }
        @Override protected void onDetachedFromWindow() { loop.cancel(); super.onDetachedFromWindow(); }

        @Override protected void onDraw(Canvas c) {
            float t = (Float) loop.getAnimatedValue();
            float inner = Ui.dp(getContext(), 58), outer = Math.min(getWidth(), getHeight()) / 2f;
            for (int i = 0; i < 3; i++) {
                float k = (t + i / 3f) % 1f;
                p.setAlpha((int) (70 * (1 - k)));
                c.drawCircle(getWidth() / 2f, getHeight() / 2f, inner + (outer - inner) * k, p);
            }
        }
    }

    /** Drag the green knob to the end to place the call; it springs back otherwise. */
    private static final class Slider extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Drawable icon;
        private final Runnable done;
        private final ValueAnimator shimmer = ValueAnimator.ofFloat(0f, 1f);
        private float at, grab;
        private boolean dragging, fired;

        Slider(Context c, Runnable done) {
            super(c);
            this.done = done;
            icon = Ui.material(c, R.drawable.mi_call, Ui.WHITE);
            setContentDescription("Slide to call");
            setFocusable(true);
            // Screen readers activate with a click instead of a drag.
            setAccessibilityDelegate(new AccessibilityDelegate() {
                @Override public boolean performAccessibilityAction(View v, int action, android.os.Bundle args) {
                    if (action == android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK) {
                        fire();
                        return true;
                    }
                    return super.performAccessibilityAction(v, action, args);
                }
                @Override public void onInitializeAccessibilityNodeInfo(View v, android.view.accessibility.AccessibilityNodeInfo info) {
                    super.onInitializeAccessibilityNodeInfo(v, info);
                    info.setClickable(true);
                    info.addAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK);
                }
            });
            shimmer.setDuration(1600);
            shimmer.setRepeatCount(ValueAnimator.INFINITE);
            shimmer.setInterpolator(new LinearInterpolator());
            shimmer.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(ValueAnimator a) { invalidate(); }
            });
        }

        @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); shimmer.start(); }
        @Override protected void onDetachedFromWindow() { shimmer.cancel(); super.onDetachedFromWindow(); }

        private void fire() {
            if (fired) return;
            fired = true;
            Prefs.buzz(getContext(), 30);
            done.run();
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            float h = getHeight(), travel = getWidth() - h;
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                float knob = h / 2 + travel * at;
                if (Math.abs(e.getX() - knob) > h * .75f) return false;
                dragging = true;
                grab = e.getX() - travel * at;
                getParent().requestDisallowInterceptTouchEvent(true);
            } else if (e.getAction() == MotionEvent.ACTION_MOVE && dragging) {
                at = Math.max(0, Math.min(1, (e.getX() - grab) / travel));
                invalidate();
            } else if (dragging) {
                dragging = false;
                if (e.getAction() == MotionEvent.ACTION_UP && at > .85f) {
                    at = 1;
                    invalidate();
                    fire();
                } else {
                    ValueAnimator back = ValueAnimator.ofFloat(at, 0f).setDuration(320);
                    back.setInterpolator(new OvershootInterpolator(1.4f));
                    back.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                        public void onAnimationUpdate(ValueAnimator a) {
                            at = (Float) a.getAnimatedValue();
                            invalidate();
                        }
                    });
                    back.start();
                }
            }
            return true;
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), pad = h * .08f, radius = h / 2 - pad;
            float x = h / 2 + (w - h) * at;
            p.setShader(null);
            p.setColor(Ui.SOFT);
            c.drawRoundRect(new RectF(0, 0, w, h), h / 2, h / 2, p);
            // Green trail behind the knob.
            p.setColor(0x401F9D55);
            c.drawRoundRect(new RectF(0, 0, x + h / 2, h), h / 2, h / 2, p);

            // A band of light sweeps across the hint.
            float t = (Float) shimmer.getAnimatedValue();
            float band = w * .25f, left = -band + (w + band * 2) * t;
            p.setColor(Ui.INK);
            p.setShader(new LinearGradient(left - band, 0, left + band, 0,
                    new int[]{Ui.GREY, Ui.INK, Ui.GREY}, null, Shader.TileMode.CLAMP));
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(Ui.dp(getContext(), 16));
            p.setAlpha((int) (255 * Math.max(0, 1 - at * 1.8f)));
            c.drawText("Slide to call  ›››", w / 2 + h * .2f, h / 2 - (p.ascent() + p.descent()) / 2, p);

            p.setShader(null);
            p.setColor(Ui.GREEN);
            c.drawCircle(x, h / 2, radius, p);
            int s = (int) (radius * .5f);
            icon.setBounds((int) x - s, (int) (h / 2) - s, (int) x + s, (int) (h / 2) + s);
            icon.draw(c);
        }
    }
}
