package com.xcluice.phone;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.net.Uri;
import android.os.Bundle;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.concurrent.Executors;

/**
 * Photo crop screen in the style of WhatsApp's profile picture editor: a circular guide over the
 * photo, drag and pinch to frame it, double-tap to zoom, rotate in 90 degree steps.
 * Returns the cropped square JPEG as a file path in the result.
 */
public class CropActivity extends Activity {
    static final String PATH = "path";
    private static final int OUT = 720;

    private CropView crop;
    private View done, reset;
    private TextView hint;
    private boolean busy;

    private int dp(float v) { return Ui.dp(this, v); }

    @Override protected void onCreate(Bundle b) {
        setTheme(R.style.App_Dark);
        super.onCreate(b);
        getWindow().setStatusBarColor(0xFF000000);
        getWindow().setNavigationBarColor(0xFF000000);
        getWindow().getDecorView().setSystemUiVisibility(0);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        crop = new CropView(this);
        root.addView(crop, new FrameLayout.LayoutParams(-1, -1));

        hint = Ui.text(this, "Move and scale", 15, 0xFFCCCCCC);
        hint.setGravity(Gravity.CENTER);
        root.addView(hint, new FrameLayout.LayoutParams(-1, dp(56), Gravity.TOP));
        hint.setAlpha(0f);
        hint.animate().alpha(1f).setStartDelay(150).setDuration(400).start();

        LinearLayout bar = Ui.row(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(20), dp(8), dp(20), dp(20));

        ImageView close = Ui.iconButton(this, "close", 0xFFFFFFFF, 0x24FFFFFF, 52, 22);
        Ui.press(close, new View.OnClickListener() {
            public void onClick(View v) { leave(RESULT_CANCELED, null); }
        });
        bar.addView(close);
        bar.addView(spacer());

        ImageView rotate = Ui.iconButton(this, "rotate", 0xFFFFFFFF, 0x24FFFFFF, 52, 24);
        rotate.setContentDescription("Rotate");
        Ui.press(rotate, new View.OnClickListener() {
            public void onClick(View v) { crop.rotate(); }
        });
        bar.addView(rotate);
        bar.addView(spacer());

        TextView again = Ui.text(this, "Reset", 14, 0xFFFFFFFF);
        again.setPadding(dp(18), dp(11), dp(18), dp(11));
        again.setBackground(Ui.round(0x24FFFFFF, dp(22)));
        again.setAlpha(0f);
        reset = again;
        Ui.press(again, new View.OnClickListener() {
            public void onClick(View v) { crop.reset(); }
        });
        bar.addView(again);
        bar.addView(spacer());

        done = Ui.iconButton(this, "check", 0xFF111111, 0xFFFFFFFF, 60, 28);
        done.setContentDescription("Done");
        Ui.press(done, new View.OnClickListener() {
            public void onClick(View v) { finishCrop(); }
        });
        bar.addView(done);

        root.addView(bar, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        bar.setAlpha(0f);
        bar.setTranslationY(dp(48));
        bar.animate().alpha(1f).translationY(0).setStartDelay(120).setDuration(380)
                .setInterpolator(new DecelerateInterpolator(2f)).start();
        setContentView(root);

        crop.changed = new Runnable() {
            public void run() {
                boolean on = crop.isChanged();
                reset.animate().alpha(on ? 1f : 0f).setDuration(180).start();
            }
        };
        crop.touched = new Runnable() {
            public void run() { hint.animate().alpha(0f).setStartDelay(0).setDuration(250).start(); }
        };

        final Uri src = getIntent().getData();
        Executors.newSingleThreadExecutor().execute(new Runnable() {
            public void run() {
                final Bitmap bm = load(src);
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (isDestroyed()) return;
                        if (bm == null) {
                            Toast.makeText(CropActivity.this, "Could not open that picture", Toast.LENGTH_SHORT).show();
                            leave(RESULT_CANCELED, null);
                        } else crop.setImage(bm);
                    }
                });
            }
        });
    }

    private View spacer() {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1));
        return v;
    }

    private void leave(int result, String path) {
        if (path == null) setResult(result);
        else setResult(result, new Intent().putExtra(PATH, path));
        finish();
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    private void finishCrop() {
        if (busy || crop.bitmap() == null) return;
        busy = true;
        done.animate().alpha(.5f).setDuration(120).start();
        final Bitmap source = crop.bitmap();
        final Matrix m = crop.outputMatrix(OUT);
        Executors.newSingleThreadExecutor().execute(new Runnable() {
            public void run() {
                String saved = null;
                try {
                    Bitmap out = Bitmap.createBitmap(OUT, OUT, Bitmap.Config.ARGB_8888);
                    out.eraseColor(0xFF000000);
                    Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
                    new Canvas(out).drawBitmap(source, m, p);
                    File f = new File(getCacheDir(), "crop.jpg");
                    FileOutputStream o = new FileOutputStream(f);
                    out.compress(Bitmap.CompressFormat.JPEG, 92, o);
                    o.close();
                    saved = f.getAbsolutePath();
                } catch (Throwable t) {
                    Diag.crash(CropActivity.this, "crop", t);
                }
                final String path = saved;
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (path == null) {
                            busy = false;
                            done.animate().alpha(1f).setDuration(120).start();
                            Toast.makeText(CropActivity.this, "Could not crop the picture", Toast.LENGTH_SHORT).show();
                        } else if (!isDestroyed()) leave(RESULT_OK, path);
                    }
                });
            }
        });
    }

    private Bitmap load(Uri src) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            InputStream in = getContentResolver().openInputStream(src);
            BitmapFactory.decodeStream(in, null, o);
            in.close();
            o.inSampleSize = 1;
            while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > 2048) o.inSampleSize *= 2;
            o.inJustDecodeBounds = false;
            in = getContentResolver().openInputStream(src);
            Bitmap b = BitmapFactory.decodeStream(in, null, o);
            in.close();
            return b == null ? null : upright(src, b);
        } catch (Throwable t) {
            Diag.crash(this, "crop load", t);
            return null;
        }
    }

    /** Applies the camera's rotation tag, which would otherwise be lost. */
    private Bitmap upright(Uri source, Bitmap b) {
        try {
            InputStream in = getContentResolver().openInputStream(source);
            Object exif = android.media.ExifInterface.class.getConstructor(InputStream.class).newInstance(in);
            int o = (Integer) exif.getClass().getMethod("getAttributeInt", String.class, int.class)
                    .invoke(exif, "Orientation", 1);
            in.close();
            int degrees = o == 6 ? 90 : o == 3 ? 180 : o == 8 ? 270 : 0;
            if (degrees == 0) return b;
            Matrix m = new Matrix();
            m.postRotate(degrees);
            return Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
        } catch (Throwable e) {
            return b;
        }
    }

    /** The photo, panned and zoomed under a fixed circular guide. */
    static final class CropView extends View {
        Runnable changed, touched;

        private Bitmap bmp;
        private final Paint img = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        private final Paint dim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path mask = new Path(), clip = new Path();
        private final Matrix m = new Matrix();
        private final int dp;

        // Circle centre and radius on screen. The crop is the square around it.
        private float cx, cy, r;
        // Photo centre relative to the circle centre, zoom, and turn in degrees (animated).
        private float scale, tx, ty, angle, minScale = 1;
        private int quarter;            // quarter turns anticlockwise, the resting orientation
        private float intro, gridAlpha;
        private boolean lastChanged;
        private ValueAnimator move, glow, enter;
        private final ScaleGestureDetector pinch;
        private final GestureDetector taps;

        CropView(Context c) {
            super(c);
            dp = Ui.dp(c, 1);
            dim.setColor(0xFF000000);
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(2 * dp);
            ring.setColor(0xFFFFFFFF);
            grid.setStyle(Paint.Style.STROKE);
            grid.setStrokeWidth(dp);
            grid.setColor(0xFFFFFFFF);
            mask.setFillType(Path.FillType.EVEN_ODD);
            pinch = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override public boolean onScale(ScaleGestureDetector d) {
                    zoomAt(scale * d.getScaleFactor(), d.getFocusX(), d.getFocusY());
                    return true;
                }
            });
            pinch.setQuickScaleEnabled(false);
            taps = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
                @Override public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                    tx -= dx;
                    ty -= dy;
                    clamp();
                    update();
                    return true;
                }

                @Override public boolean onDoubleTap(MotionEvent e) {
                    float to = scale < minScale * 1.5f ? minScale * 2.5f : minScale;
                    float k = to / scale;
                    float x = (cx + tx - e.getX()) * k + e.getX() - cx;
                    float y = (cy + ty - e.getY()) * k + e.getY() - cy;
                    glide(angle, to, limit(x, to, true), limit(y, to, false));
                    return true;
                }
            });
        }

        Bitmap bitmap() { return bmp; }

        void setImage(Bitmap b) {
            bmp = b;
            if (getWidth() > 0) fit(true);
            if (enter != null) enter.cancel();
            enter = ValueAnimator.ofFloat(0f, 1f);
            enter.setDuration(520);
            enter.setInterpolator(new DecelerateInterpolator(2f));
            enter.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(ValueAnimator a) {
                    intro = (Float) a.getAnimatedValue();
                    invalidate();
                }
            });
            enter.start();
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            if (bmp != null) fit(scale == 0);
        }

        private void fit(boolean first) {
            float w = getWidth(), h = getHeight();
            float top = 64 * dp, bottom = 120 * dp;
            r = Math.min(w / 2 - 16 * dp, (h - top - bottom) / 2 - 8 * dp);
            if (r < 40 * dp) r = Math.max(20 * dp, Math.min(w, h) / 2 - 8 * dp);
            cx = w / 2;
            cy = top + (h - top - bottom) / 2;
            float old = minScale;
            minScale = 2 * r / Math.min(bmp.getWidth(), bmp.getHeight());
            if (first) {
                scale = minScale;
                tx = ty = angle = 0;
                quarter = 0;
            } else {
                scale = Math.max(minScale, scale * minScale / old);
            }
            clamp();
            invalidate();
        }

        /** How far the photo centre may sit from the circle centre while still covering the crop square. */
        private float limit(float v, float s, boolean horizontal) {
            boolean odd = (quarter & 1) == 1;
            float size = horizontal ? (odd ? bmp.getHeight() : bmp.getWidth()) : (odd ? bmp.getWidth() : bmp.getHeight());
            float max = Math.max(0, size * s / 2 - r);
            return Math.max(-max, Math.min(max, v));
        }

        private void clamp() {
            tx = limit(tx, scale, true);
            ty = limit(ty, scale, false);
        }

        private void zoomAt(float wanted, float fx, float fy) {
            float to = Math.max(minScale, Math.min(minScale * 8, wanted));
            float k = to / scale;
            tx = (cx + tx - fx) * k + fx - cx;
            ty = (cy + ty - fy) * k + fy - cy;
            scale = to;
            clamp();
            update();
        }

        boolean isChanged() {
            return bmp != null && (quarter != 0 || Math.abs(scale - minScale) > minScale * .002f
                    || Math.abs(tx) > 1 || Math.abs(ty) > 1);
        }

        private void update() {
            invalidate();
            boolean now = isChanged();
            if (now != lastChanged) {
                lastChanged = now;
                if (changed != null) changed.run();
            }
        }

        void rotate() {
            if (bmp == null || move != null) return;
            quarter = (quarter + 3) & 3;
            // The photo turns anticlockwise, so its offset from the circle turns with it.
            glide(angle - 90, scale, limit(ty, scale, true), limit(-tx, scale, false));
        }

        void reset() {
            if (bmp == null || move != null || !isChanged()) return;
            quarter = 0;
            glide(Math.round(angle / 360f) * 360f, minScale, 0, 0);
        }

        private void glide(final float a1, final float s1, final float x1, final float y1) {
            final float a0 = angle, s0 = scale, x0 = tx, y0 = ty;
            move = ValueAnimator.ofFloat(0f, 1f);
            move.setDuration(300);
            move.setInterpolator(new DecelerateInterpolator(2f));
            move.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(ValueAnimator v) {
                    float f = (Float) v.getAnimatedValue();
                    angle = a0 + (a1 - a0) * f;
                    scale = s0 + (s1 - s0) * f;
                    tx = x0 + (x1 - x0) * f;
                    ty = y0 + (y1 - y0) * f;
                    invalidate();
                }
            });
            move.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator a) {
                    angle = a1;
                    scale = s1;
                    tx = x1;
                    ty = y1;
                    move = null;
                    update();
                }
            });
            move.start();
        }

        private void build(Matrix out, float extra) {
            out.reset();
            out.postTranslate(-bmp.getWidth() / 2f, -bmp.getHeight() / 2f);
            out.postRotate(angle);
            out.postScale(scale, scale);
            out.postTranslate(cx + tx, cy + ty);
            if (extra != 1f) out.postScale(extra, extra, cx, cy);
        }

        /** Maps the photo onto a square output of the given size. */
        Matrix outputMatrix(int size) {
            Matrix o = new Matrix();
            build(o, 1f);
            o.postTranslate(-(cx - r), -(cy - r));
            o.postScale(size / (2 * r), size / (2 * r));
            return o;
        }

        @Override protected void onDraw(Canvas c) {
            c.drawColor(0xFF000000);
            if (bmp == null) return;
            build(m, 1.08f - .08f * intro);
            img.setAlpha((int) (255 * Math.min(1f, intro * 2f)));
            c.drawBitmap(bmp, m, img);

            mask.reset();
            mask.addRect(0, 0, getWidth(), getHeight(), Path.Direction.CW);
            mask.addCircle(cx, cy, r, Path.Direction.CCW);
            dim.setAlpha((int) (200 * intro));
            c.drawPath(mask, dim);
            c.drawCircle(cx, cy, r, ring);

            if (gridAlpha > 0f) {
                clip.reset();
                clip.addCircle(cx, cy, r, Path.Direction.CW);
                c.save();
                c.clipPath(clip);
                grid.setAlpha((int) (120 * gridAlpha));
                for (int i = 1; i < 3; i++) {
                    float o = -r + 2 * r * i / 3f;
                    c.drawLine(cx + o, cy - r, cx + o, cy + r, grid);
                    c.drawLine(cx - r, cy + o, cx + r, cy + o, grid);
                }
                c.restore();
            }
        }

        private void showGrid(boolean on) {
            if (glow != null) glow.cancel();
            glow = ValueAnimator.ofFloat(gridAlpha, on ? 1f : 0f);
            glow.setDuration(on ? 120 : 400);
            if (!on) glow.setStartDelay(300);
            glow.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(ValueAnimator a) {
                    gridAlpha = (Float) a.getAnimatedValue();
                    invalidate();
                }
            });
            glow.start();
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (bmp == null || move != null) return true;
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) {
                showGrid(true);
                if (touched != null) touched.run();
            } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                showGrid(false);
            }
            pinch.onTouchEvent(e);
            taps.onTouchEvent(e);
            return true;
        }
    }
}
