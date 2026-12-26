package com.xcluice.phone;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.util.LruCache;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.*;
import java.io.InputStream;

final class Ui {
    static final int WHITE = 0xFFFFFFFF, NIGHT = 0xFF111111, GREEN = 0xFF1F9D55, RED = 0xFFD64541;
    // Theme colours: INK is the foreground, BG the page. apply() updates them.
    static int INK = NIGHT, BG = WHITE, GREY = 0xFF7A7A7A, SOFT = 0xFFF2F2F2, CARD = 0xFFFAFAFA;

    static boolean dark(Context c) { return Prefs.on(c, "dark"); }

    /** Call before super.onCreate. */
    static void apply(android.app.Activity a) {
        boolean d = dark(a);
        INK = d ? 0xFFF2F2F2 : NIGHT;
        BG = d ? 0xFF0E0E0E : WHITE;
        GREY = d ? 0xFF9A9A9A : 0xFF7A7A7A;
        SOFT = d ? 0xFF222222 : 0xFFF2F2F2;
        CARD = d ? 0xFF1A1A1A : 0xFFFAFAFA;
        a.setTheme(d ? R.style.App_Dark : R.style.App);
        a.getWindow().setStatusBarColor(BG);
        a.getWindow().setNavigationBarColor(BG);
        // 0x2000 = dark status bar icons, 0x10 = dark navigation icons.
        a.getWindow().getDecorView().setSystemUiVisibility(d ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | 0x10);
    }

    /** Material 3 switch (52x32dp) in monochrome. */
    static final class Toggle extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF track = new RectF();
        private float at;

        Toggle(Context c, boolean on) {
            super(c);
            at = on ? 1 : 0;
        }

        void set(boolean value) {
            android.animation.ValueAnimator v = android.animation.ValueAnimator.ofFloat(at, value ? 1 : 0).setDuration(250);
            v.setInterpolator(new android.view.animation.PathInterpolator(.2f, 0f, 0f, 1f));
            v.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(android.animation.ValueAnimator a) {
                    at = (Float) a.getAnimatedValue();
                    invalidate();
                }
            });
            v.start();
        }

        private int mix(int from, int to) { return (Integer) new android.animation.ArgbEvaluator().evaluate(at, from, to); }

        @Override protected void onDraw(Canvas c) {
            float u = getHeight() / 32f, h = getHeight(), w = getWidth();
            boolean night = dark(getContext());
            int outline = night ? 0xFF8E8E8E : 0xFF757575, off = night ? 0xFF303030 : 0xFFE4E4E4;
            track.set(u, u, w - u, h - u);
            p.setStyle(Paint.Style.FILL);
            p.setColor(mix(off, INK));
            c.drawRoundRect(track, h / 2, h / 2, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2 * u);
            p.setColor(mix(outline, INK));
            c.drawRoundRect(track, h / 2, h / 2, p);
            float x = 16 * u + (w - 32 * u) * at, y = h / 2;
            p.setStyle(Paint.Style.FILL);
            p.setColor(mix(outline, BG));
            c.drawCircle(x, y, (8 + 4 * at) * u, p);
            // Check mark inside the thumb when on.
            p.setStyle(Paint.Style.STROKE);
            p.setColor(INK);
            p.setAlpha(Math.round(255 * Math.max(0, Math.min(1, at))));
            c.drawLine(x - 4.5f * u, y, x - 1.5f * u, y + 3 * u, p);
            c.drawLine(x - 1.5f * u, y + 3 * u, x + 4.5f * u, y - 3 * u, p);
        }
    }

    /** Gives a shown dialog Material 3 shape and text buttons. */
    static void m3(android.app.AlertDialog d) {
        Context c = d.getContext();
        d.getWindow().setBackgroundDrawable(new android.graphics.drawable.InsetDrawable(
                round(dark(c) ? 0xFF222222 : 0xFFF4F4F4, dp(c, 28)), dp(c, 24)));
        for (int which = -3; which <= -1; which++) {
            Button b = d.getButton(which);
            if (b == null) continue;
            b.setAllCaps(false);
            b.setTextColor(INK);
            b.setTypeface(medium());
            b.setBackground(null);
        }
    }

    /** The same, for the call screen, which is dark whatever the theme setting. */
    static void m3Dark(android.app.AlertDialog d) {
        Context c = d.getContext();
        d.getWindow().setBackgroundDrawable(new android.graphics.drawable.InsetDrawable(
                round(0xFF222222, dp(c, 28)), dp(c, 24)));
    }

    static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    static TextView text(Context c, String s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    static Typeface medium() { return Typeface.create("sans-serif-medium", Typeface.NORMAL); }

    static GradientDrawable round(int color, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radius);
        return g;
    }

    static GradientDrawable glass(int fillColor, int strokeColor, int strokePx, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fillColor);
        g.setCornerRadius(radius);
        if (strokePx > 0) g.setStroke(strokePx, strokeColor);
        return g;
    }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    /** Press-to-shrink feedback instead of any tap highlight. */
    static void press(View v, View.OnClickListener l) {
        v.setOnClickListener(l);
        v.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View view, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    view.animate().scaleX(.93f).scaleY(.93f).setDuration(80).start();
                } else if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) {
                    view.animate().scaleX(1f).scaleY(1f).setDuration(220).setInterpolator(new OvershootInterpolator(3f)).start();
                }
                return false;
            }
        });
    }

    static void enter(View v, int index) {
        v.setAlpha(0f);
        v.setTranslationY(dp(v.getContext(), 24));
        v.animate().alpha(1f).translationY(0).setStartDelay(Math.min(index, 10) * 35L).setDuration(320)
                .setInterpolator(new DecelerateInterpolator(2f)).start();
    }

    /** Small vector icons, drawn on a 24x24 grid. */
    static final class Icon extends Drawable {
        private final String name;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int size;

        Icon(Context c, String name, int color, int sizeDp) {
            this.name = name;
            this.size = dp(c, sizeDp);
            p.setColor(color);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override public int getIntrinsicWidth() { return size; }
        @Override public int getIntrinsicHeight() { return size; }
        @Override public void setAlpha(int a) { p.setAlpha(a); }
        @Override public void setColorFilter(ColorFilter f) { p.setColorFilter(f); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }

        private void stroke() { p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.9f); }
        private void fill() { p.setStyle(Paint.Style.FILL); }

        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            float s = Math.min(b.width(), b.height()) / 24f;
            c.save();
            c.translate(b.exactCenterX() - 12 * s, b.exactCenterY() - 12 * s);
            c.scale(s, s);
            Path h = new Path();
            if (name.equals("call") || name.equals("end")) {
                if (name.equals("end")) c.rotate(135, 12, 12);
                fill();
                h.moveTo(6.6f, 3f);
                h.cubicTo(8f, 2.5f, 9f, 3f, 9.4f, 4.2f);
                h.lineTo(10.6f, 7.6f);
                h.quadTo(11f, 8.7f, 10.1f, 9.5f);
                h.lineTo(8.8f, 10.7f);
                h.cubicTo(10.2f, 13.5f, 11f, 14.3f, 13.6f, 15.4f);
                h.lineTo(14.8f, 14.1f);
                h.quadTo(15.6f, 13.2f, 16.7f, 13.6f);
                h.lineTo(20f, 14.9f);
                h.cubicTo(21.4f, 15.5f, 21.5f, 16.8f, 20.7f, 18.1f);
                h.cubicTo(19f, 21f, 16.5f, 21.6f, 13.5f, 20.6f);
                h.cubicTo(8.5f, 18.8f, 5f, 15.3f, 3.4f, 10.4f);
                h.cubicTo(2.4f, 7f, 3.6f, 4.5f, 6.6f, 3f);
                c.drawPath(h, p);
            } else if (name.equals("dialpad")) {
                fill();
                for (int y = 0; y < 3; y++) for (int x = 0; x < 3; x++) c.drawCircle(6 + x * 6, 4 + y * 6, 1.9f, p);
                c.drawCircle(12, 22, 1.9f, p);
            } else if (name.equals("moon")) {
                fill();
                h.addCircle(12, 12, 8.5f, Path.Direction.CW);
                Path cut = new Path();
                cut.addCircle(16.5f, 8.5f, 7.5f, Path.Direction.CW);
                h.op(cut, Path.Op.DIFFERENCE);
                c.drawPath(h, p);
            } else if (name.equals("sun")) {
                stroke();
                c.drawCircle(12, 12, 4.5f, p);
                for (int i = 0; i < 8; i++) {
                    c.drawLine(12, 2.5f, 12, 4.5f, p);
                    c.rotate(45, 12, 12);
                }
            } else if (name.equals("recents") || name.equals("recents_on")) {
                if (name.endsWith("on")) p.setStrokeWidth(2.6f);
                p.setStyle(Paint.Style.STROKE);
                if (!name.endsWith("on")) p.setStrokeWidth(1.8f);
                c.drawCircle(12, 12, 8.5f, p);
                c.drawLine(12, 7.5f, 12, 12, p);
                c.drawLine(12, 12, 15.5f, 14, p);
            } else if (name.equals("contacts") || name.equals("contacts_on")) {
                if (name.endsWith("on")) fill(); else stroke();
                c.drawCircle(12, 8, 3.8f, p);
                h.moveTo(4.5f, 20);
                h.cubicTo(4.5f, 12.8f, 19.5f, 12.8f, 19.5f, 20);
                h.close();
                c.drawPath(h, p);
            } else if (name.equals("settings")) {
                stroke();
                c.drawCircle(12, 12, 3, p);
                c.drawCircle(12, 12, 7, p);
                for (int i = 0; i < 8; i++) {
                    c.drawLine(12, 2.5f, 12, 5, p);
                    c.rotate(45, 12, 12);
                }
            } else if (name.equals("search")) {
                stroke(); c.drawCircle(10.5f, 10.5f, 6.5f, p); c.drawLine(15.5f, 15.5f, 21, 21, p);
            } else if (name.equals("back")) {
                stroke(); c.drawLine(4, 12, 20, 12, p); c.drawLine(4, 12, 10, 6, p); c.drawLine(4, 12, 10, 18, p);
            } else if (name.equals("add")) {
                stroke(); c.drawLine(12, 5, 12, 19, p); c.drawLine(5, 12, 19, 12, p);
            } else if (name.equals("erase")) {
                stroke();
                h.moveTo(8, 5); h.lineTo(21, 5); h.lineTo(21, 19); h.lineTo(8, 19); h.lineTo(2, 12); h.close();
                c.drawPath(h, p); c.drawLine(11, 9, 17, 15, p); c.drawLine(17, 9, 11, 15, p);
            } else if (name.equals("info")) {
                stroke(); c.drawCircle(12, 12, 9, p); c.drawLine(12, 11, 12, 16.5f, p); fill(); c.drawCircle(12, 7.6f, 1.2f, p);
            } else if (name.equals("message")) {
                stroke();
                h.moveTo(4, 5); h.lineTo(20, 5); h.lineTo(20, 17); h.lineTo(10, 17); h.lineTo(4, 21); h.close();
                c.drawPath(h, p);
            } else if (name.equals("camera")) {
                stroke(); c.drawRoundRect(new RectF(3, 7, 21, 20), 3, 3, p); c.drawCircle(12, 13.5f, 3.5f, p); c.drawLine(9, 4, 15, 4, p);
            } else if (name.equals("edit")) {
                stroke();
                h.moveTo(4, 20); h.lineTo(5, 15); h.lineTo(16, 4); h.lineTo(20, 8); h.lineTo(9, 19); h.close();
                c.drawPath(h, p);
            } else if (name.equals("star") || name.equals("starred")) {
                if (name.equals("starred")) fill(); else stroke();
                for (int i = 0; i < 10; i++) {
                    double a = -Math.PI / 2 + i * Math.PI / 5;
                    float r = i % 2 == 0 ? 10 : 4.5f;
                    float x = 12 + (float) Math.cos(a) * r, y = 12.5f + (float) Math.sin(a) * r;
                    if (i == 0) h.moveTo(x, y); else h.lineTo(x, y);
                }
                h.close(); c.drawPath(h, p);
            } else if (name.equals("mic")) {
                fill();
                c.drawRoundRect(new RectF(9.2f, 3.2f, 14.8f, 13.6f), 2.8f, 2.8f, p);
                stroke();
                c.drawArc(new RectF(6, 6.2f, 18, 17), 0, 180, false, p);
                c.drawLine(12, 17, 12, 20.8f, p);
                c.drawLine(9, 20.8f, 15, 20.8f, p);
            } else if (name.equals("mute")) {
                stroke(); c.drawRoundRect(new RectF(9, 3, 15, 14), 3, 3, p);
                c.drawArc(new RectF(6, 6, 18, 17), 0, 180, false, p);
                c.drawLine(12, 17, 12, 21, p); c.drawLine(4, 4, 20, 20, p);
            } else if (name.equals("speaker")) {
                fill();
                h.moveTo(3.5f, 9.2f); h.lineTo(7.4f, 9.2f); h.lineTo(12.2f, 5.2f); h.lineTo(12.2f, 18.8f); h.lineTo(7.4f, 14.8f); h.lineTo(3.5f, 14.8f); h.close();
                c.drawPath(h, p);
                stroke();
                c.drawArc(new RectF(10.5f, 8.2f, 17.5f, 15.8f), -50, 100, false, p);
                c.drawArc(new RectF(8.5f, 4.8f, 21f, 19.2f), -50, 100, false, p);
            } else if (name.equals("video")) {
                fill();
                c.drawRoundRect(new RectF(2.8f, 6.5f, 15.2f, 17.5f), 2.6f, 2.6f, p);
                h.moveTo(15.6f, 10.2f); h.lineTo(21.2f, 6.8f); h.lineTo(21.2f, 17.2f); h.lineTo(15.6f, 13.8f); h.close();
                c.drawPath(h, p);
            } else if (name.equals("video_off")) {
                stroke();
                c.drawRoundRect(new RectF(3, 6.8f, 15, 17.2f), 2.4f, 2.4f, p);
                h.moveTo(15.5f, 10.4f); h.lineTo(21, 7.2f); h.lineTo(21, 16.8f); h.lineTo(15.5f, 13.6f); h.close();
                c.drawPath(h, p);
                c.drawLine(3.5f, 3.5f, 20.5f, 20.5f, p);
            } else if (name.equals("more")) {
                fill();
                c.drawCircle(6, 12, 1.9f, p);
                c.drawCircle(12, 12, 1.9f, p);
                c.drawCircle(18, 12, 1.9f, p);
            } else if (name.equals("bluetooth")) {
                stroke();
                h.moveTo(7, 7.5f); h.lineTo(17, 16.5f); h.lineTo(12, 20.5f); h.lineTo(12, 3.5f); h.lineTo(17, 7.5f); h.lineTo(7, 16.5f);
                c.drawPath(h, p);
            } else if (name.equals("headset")) {
                stroke();
                c.drawArc(new RectF(4.5f, 4.5f, 19.5f, 19.5f), 180, 180, false, p);
                c.drawRoundRect(new RectF(3.5f, 12, 7, 18.5f), 1.6f, 1.6f, p);
                c.drawRoundRect(new RectF(17, 12, 20.5f, 18.5f), 1.6f, 1.6f, p);
            } else if (name.equals("merge")) {
                stroke();
                c.drawLine(12, 4.5f, 12, 13.5f, p);
                c.drawLine(12, 4.5f, 8.5f, 8, p);
                c.drawLine(12, 4.5f, 15.5f, 8, p);
                c.drawLine(12, 13.5f, 6.5f, 19.5f, p);
                c.drawLine(12, 13.5f, 17.5f, 19.5f, p);
            } else if (name.equals("swap")) {
                stroke();
                c.drawLine(6, 8.5f, 18, 8.5f, p);
                c.drawLine(14.5f, 5, 18, 8.5f, p);
                c.drawLine(14.5f, 12, 18, 8.5f, p);
                c.drawLine(18, 15.5f, 6, 15.5f, p);
                c.drawLine(9.5f, 12, 6, 15.5f, p);
                c.drawLine(9.5f, 19, 6, 15.5f, p);
            } else if (name.equals("split")) {
                stroke();
                c.drawLine(12, 19.5f, 12, 12, p);
                c.drawLine(12, 12, 6.5f, 6, p);
                c.drawLine(6.5f, 6, 6.5f, 10, p);
                c.drawLine(6.5f, 6, 10.5f, 6, p);
                c.drawLine(12, 12, 17.5f, 6, p);
                c.drawLine(17.5f, 6, 17.5f, 10, p);
                c.drawLine(17.5f, 6, 13.5f, 6, p);
            } else if (name.equals("people")) {
                stroke();
                c.drawCircle(9, 8.2f, 3.1f, p);
                h.moveTo(3.2f, 19.2f);
                h.cubicTo(3.2f, 13.8f, 14.8f, 13.8f, 14.8f, 19.2f);
                c.drawPath(h, p);
                c.drawCircle(16.2f, 9.2f, 2.4f, p);
                Path h2 = new Path();
                h2.moveTo(14.5f, 14.2f);
                h2.cubicTo(17.5f, 14.2f, 20.8f, 15.8f, 20.8f, 19.2f);
                c.drawPath(h2, p);
            } else if (name.equals("flip_cam")) {
                stroke();
                c.drawArc(new RectF(4.5f, 5.5f, 19.5f, 18.5f), -150, 120, false, p);
                c.drawLine(18, 7.5f, 15, 7.2f, p);
                c.drawLine(18, 7.5f, 17.6f, 10.5f, p);
                c.drawArc(new RectF(4.5f, 5.5f, 19.5f, 18.5f), 30, 120, false, p);
                c.drawLine(6, 16.5f, 9, 16.8f, p);
                c.drawLine(6, 16.5f, 6.4f, 13.5f, p);
            } else if (name.equals("hold")) {
                stroke(); c.drawLine(9, 6, 9, 18, p); c.drawLine(15, 6, 15, 18, p);
            } else if (name.equals("close")) {
                stroke(); c.drawLine(6, 6, 18, 18, p); c.drawLine(18, 6, 6, 18, p);
            } else if (name.equals("check")) {
                stroke(); p.setStrokeWidth(2.4f);
                h.moveTo(5, 12.5f); h.lineTo(10, 17.5f); h.lineTo(19, 7);
                c.drawPath(h, p);
            } else if (name.equals("rotate")) {
                stroke(); c.drawArc(new RectF(5, 5, 19, 19), -90, -270, false, p);
                c.drawLine(19, 9.5f, 16.3f, 12.6f, p); c.drawLine(19, 9.5f, 21.7f, 12.6f, p);
            }
            c.restore();
        }
    }

    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(16 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };

    static void clearPhotos() { CACHE.evictAll(); }

    private static final java.util.concurrent.ExecutorService DECODE = java.util.concurrent.Executors.newFixedThreadPool(2);
    private static final android.os.Handler MAIN = new android.os.Handler(android.os.Looper.getMainLooper());

    interface Loaded { void got(Bitmap b); }

    static Bitmap cached(String uri, int maxPx) { return uri == null ? null : CACHE.get(uri + "@" + maxPx); }

    static void load(Context c, final String uri, final int maxPx, final Loaded then) {
        final Context app = c.getApplicationContext();
        DECODE.execute(new Runnable() {
            public void run() {
                final Bitmap b = photo(app, uri, maxPx);
                MAIN.post(new Runnable() {
                    public void run() { then.got(b); }
                });
            }
        });
    }

    static Bitmap photo(Context c, String uri, int maxPx) {
        if (uri == null) return null;
        String key = uri + "@" + maxPx;
        Bitmap hit = CACHE.get(key);
        if (hit != null) return hit;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            InputStream in = c.getContentResolver().openInputStream(Uri.parse(uri));
            BitmapFactory.decodeStream(in, null, o);
            if (in != null) in.close();
            o.inSampleSize = 1;
            while (Math.max(o.outWidth, o.outHeight) / (o.inSampleSize * 2) >= maxPx) o.inSampleSize *= 2;
            o.inJustDecodeBounds = false;
            in = c.getContentResolver().openInputStream(Uri.parse(uri));
            Bitmap b = BitmapFactory.decodeStream(in, null, o);
            if (in != null) in.close();
            if (b != null) CACHE.put(key, b);
            return b;
        } catch (Exception e) {
            return null;
        }
    }

    /** Circular photo, or the contact's initial on a grey disc. */
    static final class Avatar extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Bitmap bmp;
        private String letter = "#";
        private String wanted;
        private BitmapShader shader;
        private Bitmap shaderFor;
        private final Matrix m = new Matrix();
        private int fallbackBg, fallbackFg;

        private final int px;

        Avatar(Context c) { this(c, 256); }

        /** px is the decode size: larger avatars need a sharper source. */
        Avatar(Context c, int px) {
            super(c);
            this.px = px;
            p.setFilterBitmap(true);
        }

        void setFallbackColors(int bg, int fg) {
            fallbackBg = bg;
            fallbackFg = fg;
            invalidate();
        }

        void set(String name, final String uri) {
            letter = name != null && name.length() > 0 && Character.isLetter(name.charAt(0))
                    ? name.substring(0, 1).toUpperCase() : "#";
            wanted = uri;
            bmp = cached(uri, px);
            invalidate();
            if (bmp == null && uri != null) load(getContext(), uri, px, new Loaded() {
                public void got(Bitmap b) {
                    // The row may have been reused for someone else meanwhile.
                    if (b == null || !uri.equals(wanted)) return;
                    bmp = b;
                    invalidate();
                }
            });
        }

        @Override protected void onDraw(Canvas c) {
            float r = Math.min(getWidth(), getHeight()) / 2f, x = getWidth() / 2f, y = getHeight() / 2f;
            if (bmp != null) {
                if (shaderFor != bmp) {
                    shader = new BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                    shaderFor = bmp;
                }
                BitmapShader sh = shader;
                float s = 2 * r / Math.min(bmp.getWidth(), bmp.getHeight());
                m.setScale(s, s);
                m.postTranslate(x - bmp.getWidth() * s / 2, y - bmp.getHeight() * s / 2);
                sh.setLocalMatrix(m);
                p.setShader(sh);
                c.drawCircle(x, y, r, p);
                p.setShader(null);
            } else {
                p.setColor(fallbackBg != 0 ? fallbackBg : SOFT);
                c.drawCircle(x, y, r, p);
                p.setColor(fallbackFg != 0 ? fallbackFg : INK);
                p.setTextAlign(Paint.Align.CENTER);
                p.setTextSize(r * .9f);
                c.drawText(letter, x, y - (p.ascent() + p.descent()) / 2, p);
            }
        }
    }

    /** Material icon from res/drawable, tinted. */
    static android.graphics.drawable.Drawable material(Context c, int res, int color) {
        android.graphics.drawable.Drawable d = c.getDrawable(res).mutate();
        d.setTint(color);
        return d;
    }

    static ImageView iconButton(Context c, String name, int color, int bg, int sizeDp, int iconDp) {
        ImageView v = new ImageView(c);
        v.setScaleType(ImageView.ScaleType.CENTER);
        v.setImageDrawable(new Icon(c, name, color, iconDp));
        if (bg != 0) v.setBackground(round(bg, dp(c, sizeDp)));
        v.setContentDescription(name);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        return v;
    }
}
