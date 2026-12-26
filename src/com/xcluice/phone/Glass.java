package com.xcluice.phone;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.PowerManager;
import android.view.TextureView;
import android.view.View;
import java.util.HashSet;
import java.util.Set;

/**
 * Liquid glass for the call screen. The backdrop keeps a tiny blurred picture of what is behind
 * the controls (contact photo, drifting monochrome light, or the video frame). Each glass shape
 * redraws its own slice of that picture, slightly magnified, with a tint and a bright rim.
 */
final class Glass {
    private static final int W = 36, H = 78;

    static final class Backdrop extends View {
        private final Bitmap small = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        private final Canvas canvas = new Canvas(small);
        private final Paint soft = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final int[] px = new int[W * H], out = new int[W * H];
        private final Set<View> panes = new HashSet<View>();
        private Bitmap photo;
        private TextureView video;

        private final Runnable frame = new Runnable() {
            public void run() {
                // Nothing to draw while another app is in front or the screen is off.
                boolean seen = getWindowVisibility() == VISIBLE && power.isInteractive();
                if (seen) {
                    compose();
                    invalidate();
                    for (View v : panes) if (v.isShown()) v.invalidate();
                }
                postDelayed(this, !seen ? 500 : video != null ? 120 : 50);
            }
        };
        private final PowerManager power;

        Backdrop(Context c) {
            super(c);
            power = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        }

        void photo(Bitmap b) { photo = b; }

        void video(TextureView v) { video = v; }

        @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); post(frame); }
        @Override protected void onDetachedFromWindow() { removeCallbacks(frame); super.onDetachedFromWindow(); }

        private void compose() {
            float t = (android.os.SystemClock.uptimeMillis() % 24000) / 24000f * 6.2832f;
            if (video != null && video.isAvailable()) {
                video.getBitmap(small);
            } else if (photo != null) {
                // Cover-crop with a slow breathing zoom.
                float s = Math.max(W / (float) photo.getWidth(), H / (float) photo.getHeight())
                        * (1.08f + .06f * (float) Math.sin(t));
                Matrix m = new Matrix();
                m.setScale(s, s);
                m.postTranslate((W - photo.getWidth() * s) / 2f, (H - photo.getHeight() * s) / 2f);
                canvas.drawBitmap(photo, m, soft);
            } else {
                canvas.drawColor(0xFF0C0C0E);
                blob(.25f + .2f * (float) Math.cos(t), .22f + .08f * (float) Math.sin(t), .75f, 0x99FFFFFF);
                blob(.8f - .2f * (float) Math.sin(t), .55f + .12f * (float) Math.cos(t), .85f, 0x66AEB6C2);
                blob(.35f + .25f * (float) Math.sin(t), .88f, .7f, 0x55D8D2C8);
            }
            blur();
        }

        private void blob(float x, float y, float r, int color) {
            soft.setShader(new RadialGradient(x * W, y * H, r * W, color, color & 0x00FFFFFF, Shader.TileMode.CLAMP));
            canvas.drawCircle(x * W, y * H, r * W, soft);
            soft.setShader(null);
        }

        /** Two-pass box blur; the picture is under 3000 pixels, so this is cheap. */
        private void blur() {
            small.getPixels(px, 0, W, 0, 0, W, H);
            pass(px, out, W, H, 1, W);
            pass(out, px, H, W, W, 1);
            small.setPixels(px, 0, W, 0, 0, W, H);
        }

        private static void pass(int[] in, int[] to, int length, int lines, int step, int stride) {
            for (int line = 0; line < lines; line++) {
                for (int i = 0; i < length; i++) {
                    int r = 0, g = 0, b = 0, n = 0;
                    for (int k = Math.max(0, i - 2); k <= Math.min(length - 1, i + 2); k++) {
                        int c = in[line * stride + k * step];
                        r += c >> 16 & 255;
                        g += c >> 8 & 255;
                        b += c & 255;
                        n++;
                    }
                    to[line * stride + i * step] = 0xFF000000 | r / n << 16 | g / n << 8 | b / n;
                }
            }
        }

        @Override protected void onDraw(Canvas c) {
            soft.setShader(null);
            soft.setAlpha(255);
            c.drawBitmap(small, null, new Rect(0, 0, getWidth(), getHeight()), soft);
            c.drawColor(0x80000000);
        }

        /** Turns a view's background into a pane of glass. */
        void pane(View v, float radius, int tint) {
            panes.add(v);
            v.setBackground(new Pane(this, v, radius, tint));
        }
    }

    private static final class Pane extends Drawable {
        private final Backdrop back;
        private final View host;
        private final float radius;
        private final int tint;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final int[] a = new int[2], b = new int[2];

        Pane(Backdrop back, View host, float radius, int tint) {
            this.back = back;
            this.host = host;
            this.radius = radius;
            this.tint = tint;
        }

        @Override public void draw(Canvas c) {
            RectF r = new RectF(getBounds());
            if (r.isEmpty()) return;
            float rad = Math.min(radius, Math.min(r.width(), r.height()) / 2f);
            host.getLocationInWindow(a);
            back.getLocationInWindow(b);

            // The slice of backdrop behind this pane, magnified like a lens.
            BitmapShader s = new BitmapShader(back.small, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            Matrix m = new Matrix();
            m.setScale(back.getWidth() / (float) W, back.getHeight() / (float) H);
            m.postTranslate(b[0] - a[0], b[1] - a[1]);
            m.postScale(1.18f, 1.18f, r.centerX(), r.centerY());
            s.setLocalMatrix(m);
            p.setStyle(Paint.Style.FILL);
            p.setAlpha(255);
            p.setShader(s);
            c.drawRoundRect(r, rad, rad, p);

            p.setShader(null);
            p.setColor(tint);
            c.drawRoundRect(r, rad, rad, p);

            // Sheen across the top half.
            p.setColor(0xFFFFFFFF);
            p.setShader(new LinearGradient(0, r.top, 0, r.top + r.height() * .55f, 0x2EFFFFFF, 0x00FFFFFF,
                    Shader.TileMode.CLAMP));
            c.drawRoundRect(r, rad, rad, p);

            // Rim: bright where light enters and leaves.
            float w = back.getResources().getDisplayMetrics().density * 1.3f;
            r.inset(w / 2, w / 2);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(w);
            p.setShader(new LinearGradient(r.left, r.top, r.right, r.bottom,
                    new int[]{0xC0FFFFFF, 0x18FFFFFF, 0x10FFFFFF, 0x80FFFFFF},
                    new float[]{0f, .35f, .65f, 1f}, Shader.TileMode.CLAMP));
            c.drawRoundRect(r, rad, rad, p);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter f) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
