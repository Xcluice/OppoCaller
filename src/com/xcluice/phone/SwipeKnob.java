package com.xcluice.phone;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.LinearInterpolator;
import android.view.animation.OvershootInterpolator;

/** Answer or decline button: tap it, or swipe it up. */
final class SwipeKnob extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Drawable icon;
    private final String label;
    private final int color;
    private final ValueAnimator loop = ValueAnimator.ofFloat(0f, 1f);
    private final float slop;
    private float downY, lift;
    private boolean dragging, fired;

    SwipeKnob(Context c, String iconName, String label, int color, final Runnable action) {
        super(c);
        this.label = label;
        this.color = color;
        icon = new Ui.Icon(c, iconName, Ui.WHITE, 30);
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        setContentDescription(label + ". Tap or swipe up");
        // A click is the single path to the action, so screen readers work too.
        setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                if (fired) return;
                fired = true;
                Prefs.buzz(getContext(), 30);
                action.run();
            }
        });
        loop.setDuration(1500);
        loop.setRepeatCount(ValueAnimator.INFINITE);
        loop.setInterpolator(new LinearInterpolator());
        loop.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(ValueAnimator a) { invalidate(); }
        });
    }

    /** Call only when a different call starts ringing, never on a timer. */
    void reset() {
        fired = false;
        dragging = false;
        lift = 0;
        invalidate();
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); loop.start(); }
    @Override protected void onDetachedFromWindow() { loop.cancel(); super.onDetachedFromWindow(); }

    private float radius() { return Ui.dp(getContext(), 38); }
    private float restY() { return getHeight() - radius() - Ui.dp(getContext(), 34); }
    private float travel() { return Ui.dp(getContext(), 110); }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (fired) return true;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (Math.hypot(e.getX() - getWidth() / 2f, e.getY() - restY()) > radius() * 1.5f) return false;
                downY = e.getY();
                dragging = false;
                getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_MOVE:
                float up = downY - e.getY();
                if (Math.abs(up) > slop) dragging = true;
                if (dragging) {
                    lift = Math.max(0, Math.min(travel(), up));
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (!dragging || lift >= travel() * .5f) performClick();
                else settle();
                return true;
            case MotionEvent.ACTION_CANCEL:
                settle();
                return true;
            default:
                return true;
        }
    }

    private void settle() {
        ValueAnimator back = ValueAnimator.ofFloat(lift, 0f).setDuration(320);
        back.setInterpolator(new OvershootInterpolator(1.8f));
        back.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(ValueAnimator a) {
                lift = (Float) a.getAnimatedValue();
                invalidate();
            }
        });
        back.start();
    }

    @Override protected void onDraw(Canvas c) {
        float t = (Float) loop.getAnimatedValue();
        float x = getWidth() / 2f, r = radius(), rest = restY(), y = rest - lift;
        float d = getResources().getDisplayMetrics().density;

        // Three arrows that light up one after another, pointing the way.
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.5f * d);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(Ui.WHITE);
        for (int i = 0; i < 3; i++) {
            float k = (t - i * .18f + 1f) % 1f;
            float fade = Math.max(0, 1 - lift / (travel() * .4f));
            p.setAlpha((int) ((50 + 170 * Math.max(0, Math.sin(k * Math.PI * 2))) * fade));
            float ay = rest - r - (18 + i * 14) * d;
            c.drawLine(x - 9 * d, ay, x, ay - 7 * d, p);
            c.drawLine(x, ay - 7 * d, x + 9 * d, ay, p);
        }

        // Halo ring breathing around the button.
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        p.setAlpha((int) (90 * (1 - t)));
        c.drawCircle(x, y, r + 16 * d * t, p);
        p.setAlpha(255);
        c.drawCircle(x, y, r, p);
        p.setShader(new LinearGradient(0, y - r, 0, y + r, 0x55FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, r, p);
        p.setShader(null);
        int half = (int) (r * .45f);
        icon.setBounds((int) x - half, (int) y - half, (int) x + half, (int) y + half);
        icon.draw(c);

        p.setColor(Ui.WHITE);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(14 * d);
        p.setTypeface(Ui.medium());
        c.drawText(label, x, rest + r + 26 * d, p);
    }
}
