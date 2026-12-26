package com.xcluice.phone;

import android.Manifest;
import android.app.Activity;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Intent;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.text.format.DateUtils;
import android.view.*;
import android.widget.*;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;

/** Contact page: the contact's picture fills the top, details scroll underneath. */
public class ContactActivity extends Activity {
    private static final int PICK = 5, ASK = 6, CROP = 7;
    private Data.Contact contact;
    private String number = "";
    private boolean first = true;
    private int shownVersion = -1;
    private ScrollView current;

    @Override protected void onCreate(Bundle b) {
        Ui.apply(this);
        super.onCreate(b);
        getWindow().setStatusBarColor(Ui.NIGHT);
        getWindow().getDecorView().setSystemUiVisibility(Ui.dark(this) ? 0 : 0x10); // keep nav icons visible
    }

    @Override protected void onResume() {
        super.onResume();
        if (Data.people != null) show();
        refresh();
    }

    private void refresh() {
        Data.reload(this, new Runnable() {
            public void run() {
                if (!isDestroyed() && shownVersion != Data.version) show();
            }
        });
    }

    private int dp(float v) { return Ui.dp(this, v); }

    private void find() {
        String id = getIntent().getStringExtra("id");
        number = getIntent().getStringExtra("number");
        if (number == null) number = "";
        contact = null;
        if (Data.people == null) return;
        for (Data.Contact k : Data.people) {
            if (id != null && String.valueOf(k.id).equals(id)) contact = k;
        }
        // An edit can give the contact a new id, so fall back to the number.
        if (contact == null && Data.digits(number).length() > 0) {
            for (Data.Contact k : Data.people) {
                for (String n : k.numbers) if (Data.digits(n).equals(Data.digits(number))) contact = k;
            }
        }
    }

    private void show() {
        final int keep = current == null ? 0 : current.getScrollY();
        shownVersion = Data.version;
        find();
        final String name = contact != null ? contact.name : (number.length() > 0 ? number : "Unknown");
        final int heroHeight = Math.round(getResources().getDisplayMetrics().heightPixels * .46f);

        ScrollView scroll = new ScrollView(this) {
            @Override protected void onScrollChanged(int l, int t, int ol, int ot) {
                super.onScrollChanged(l, t, ol, ot);
                View hero = ((ViewGroup) getChildAt(0)).getChildAt(0);
                ((ViewGroup) hero).getChildAt(0).setTranslationY(t * .45f);
            }
        };
        scroll.setBackgroundColor(Ui.BG);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout page = Ui.column(this);
        scroll.addView(page);

        FrameLayout hero = new FrameLayout(this);
        hero.setBackgroundColor(Ui.NIGHT);
        hero.setClipChildren(true);
        final String uri = contact == null ? null : contact.photo;
        View picture;
        if (uri != null) {
            final ImageView i = new ImageView(this);
            i.setScaleType(ImageView.ScaleType.CENTER_CROP);
            Bitmap ready = Ui.cached(uri, 1080);
            if (ready != null) i.setImageBitmap(ready);
            else Ui.load(this, uri, 1080, new Ui.Loaded() {
                public void got(Bitmap b) {
                    if (b == null) return;
                    i.setImageBitmap(b);
                    i.setImageAlpha(0);
                    android.animation.ObjectAnimator.ofInt(i, "imageAlpha", 0, 255).setDuration(220).start();
                }
            });
            picture = i;
        } else {
            TextView t = Ui.text(this, name.length() > 0 ? name.substring(0, 1).toUpperCase() : "#", 110, Ui.WHITE);
            t.setGravity(Gravity.CENTER);
            picture = t;
        }
        hero.addView(picture, new FrameLayout.LayoutParams(-1, -1));
        if (first) {
            picture.setScaleX(1.18f);
            picture.setScaleY(1.18f);
            picture.animate().scaleX(1).scaleY(1).setDuration(700).start();
        }
        View shade = new View(this);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[]{0xD0000000, 0x00000000}));
        hero.addView(shade, new FrameLayout.LayoutParams(-1, heroHeight / 2, Gravity.BOTTOM));
        TextView big = Ui.text(this, name, 30, Ui.WHITE);
        big.setTypeface(Ui.medium());
        big.setPadding(dp(24), 0, dp(24), dp(20));
        hero.addView(big, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        ImageView back = Ui.iconButton(this, "back", Ui.WHITE, 0x66000000, 42, 22);
        Ui.press(back, new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(dp(42), dp(42));
        bp.setMargins(dp(14), dp(14), 0, 0);
        hero.addView(back, bp);

        LinearLayout tools = Ui.row(this);
        if (contact != null) {
            tool(tools, contact.starred ? "starred" : "star", new View.OnClickListener() {
                public void onClick(View v) { star(); }
            });
            tool(tools, "camera", new View.OnClickListener() {
                public void onClick(View v) { pickPhoto(); }
            });
            tool(tools, "edit", new View.OnClickListener() {
                public void onClick(View v) {
                    Uri u = ContactsContract.Contacts.getLookupUri(contact.id, contact.lookup);
                    start(new Intent(Intent.ACTION_EDIT).setDataAndType(u, ContactsContract.Contacts.CONTENT_ITEM_TYPE));
                }
            });
        } else {
            tool(tools, "add", new View.OnClickListener() {
                public void onClick(View v) {
                    start(new Intent(ContactsContract.Intents.Insert.ACTION)
                            .setType(ContactsContract.RawContacts.CONTENT_TYPE)
                            .putExtra(ContactsContract.Intents.Insert.PHONE, number));
                }
            });
        }
        FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.RIGHT);
        tp.setMargins(0, dp(14), dp(8), 0);
        hero.addView(tools, tp);
        page.addView(hero, new LinearLayout.LayoutParams(-1, heroHeight));

        int index = 0;
        final String blockable = number.length() > 0 ? number : (contact != null && !contact.numbers.isEmpty() ? contact.numbers.get(0) : "");
        if (contact != null) for (String n : contact.numbers) numberRow(page, n, index++);
        else if (number.length() > 0) numberRow(page, number, index++);

        String history = number.length() > 0 ? number : (contact != null && !contact.numbers.isEmpty() ? contact.numbers.get(0) : "");
        if (history.length() > 0) {
            List<Data.Entry> calls = Data.history(history);
            if (!calls.isEmpty()) label(page, "Call history", index++);
            for (int i = 0; i < Math.min(calls.size(), 40); i++) {
                Data.Entry e = calls.get(i);
                String kind = Data.kind(e.type);
                LinearLayout r = Ui.column(this);
                r.setPadding(dp(24), dp(10), dp(24), dp(10));
                r.addView(Ui.text(this, DateUtils.formatDateTime(this, e.date,
                        DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_TIME | DateUtils.FORMAT_ABBREV_MONTH), 15,
                        e.type == 3 ? Ui.RED : Ui.INK));
                String d = e.duration > 0 ? "  ·  " + DateUtils.formatElapsedTime(e.duration) : "";
                r.addView(Ui.text(this, kind + d, 13, Ui.GREY));
                page.addView(r);
                if (first) Ui.enter(r, index++);
            }
        }
        if (blockable.length() > 0) {
            final boolean blocked = Prefs.isBlocked(this, blockable);
            TextView block = Ui.text(this, blocked ? "Unblock number" : "Block number", 15, Ui.RED);
            block.setPadding(dp(24), dp(20), dp(24), dp(28));
            Ui.press(block, new View.OnClickListener() {
                public void onClick(View v) {
                    Data.confirm(ContactActivity.this, (blocked ? "Unblock " : "Block ") + blockable + "?", new Runnable() {
                        public void run() {
                            if (!Prefs.block(ContactActivity.this, blockable, !blocked))
                                Toast.makeText(ContactActivity.this, "Set this as your default phone app first", Toast.LENGTH_LONG).show();
                            show();
                            refresh();
                        }
                    });
                }
            });
            page.addView(block);
        }
        setContentView(scroll);
        current = scroll;
        final ScrollView restored = scroll;
        scroll.post(new Runnable() {
            public void run() { restored.scrollTo(0, keep); }
        });
        if (Data.people != null) first = false;
    }

    private void tool(LinearLayout bar, String icon, View.OnClickListener l) {
        ImageView v = Ui.iconButton(this, icon, Ui.WHITE, 0x66000000, 42, 22);
        ((LinearLayout.LayoutParams) v.getLayoutParams()).rightMargin = dp(8);
        Ui.press(v, l);
        bar.addView(v);
    }

    private void label(LinearLayout page, String s, int index) {
        TextView t = Ui.text(this, s, 13, Ui.GREY);
        t.setPadding(dp(24), dp(20), dp(24), dp(6));
        page.addView(t);
        if (first) Ui.enter(t, index);
    }

    private void numberRow(LinearLayout page, final String n, int index) {
        LinearLayout row = Ui.row(this);
        row.setPadding(dp(24), dp(14), dp(18), dp(14));
        LinearLayout mid = Ui.column(this);
        mid.addView(Ui.text(this, n, 18, Ui.INK));
        mid.addView(Ui.text(this, "Mobile / Phone", 13, Ui.GREY));
        row.addView(mid, new LinearLayout.LayoutParams(0, -2, 1));
        ImageView sms = Ui.iconButton(this, "message", Ui.INK, Ui.SOFT, 46, 22);
        Ui.press(sms, new View.OnClickListener() {
            public void onClick(View v) { start(new Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", n, null))); }
        });
        row.addView(sms);
        ImageView call = Ui.iconButton(this, "call", Ui.WHITE, Ui.GREEN, 46, 22);
        ((LinearLayout.LayoutParams) call.getLayoutParams()).leftMargin = dp(12);
        Ui.press(call, new View.OnClickListener() {
            public void onClick(View v) { Data.call(ContactActivity.this, n); }
        });
        row.addView(call);
        page.addView(row);
        if (first) Ui.enter(row, index);
    }

    private void start(Intent i) {
        try {
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, "No app can do this", Toast.LENGTH_SHORT).show();
        }
    }

    private boolean mayWrite() {
        if (Data.can(this, Manifest.permission.WRITE_CONTACTS)) return true;
        requestPermissions(new String[]{Manifest.permission.WRITE_CONTACTS}, ASK);
        return false;
    }

    private void star() {
        if (!mayWrite()) return;
        ContentValues v = new ContentValues();
        v.put("starred", contact.starred ? 0 : 1);
        try {
            getContentResolver().update(ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contact.id), v, null, null);
        } catch (Exception e) {
            Toast.makeText(this, "Could not change the favourite", Toast.LENGTH_SHORT).show();
        }
        refresh();
    }

    private void pickPhoto() {
        if (!mayWrite()) return;
        try {
            startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*")
                    .addCategory(Intent.CATEGORY_OPENABLE), PICK);
        } catch (Exception e) {
            Toast.makeText(this, "No gallery found", Toast.LENGTH_SHORT).show();
        }
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        if (code == Data.ASK_CALL) Data.callAfterGrant(this);
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        if (result != RESULT_OK || data == null) return;
        if (code == PICK && data.getData() != null) {
            // Frame the picture first, WhatsApp style, then save the crop.
            startActivityForResult(new Intent(this, CropActivity.class).setData(data.getData())
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), CROP);
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
            return;
        }
        String path = code == CROP ? data.getStringExtra(CropActivity.PATH) : null;
        if (path == null) return;
        find();
        File file = new File(path);
        if (contact != null) {
            Toast.makeText(this, savePhoto(Uri.fromFile(file)) ? "Picture saved to contact" : "Could not save the picture",
                    Toast.LENGTH_SHORT).show();
        }
        file.delete();
    }

    private boolean savePhoto(Uri source) {
        Cursor q = null;
        try {
            q = getContentResolver().query(ContactsContract.RawContacts.CONTENT_URI, new String[]{"_id", "account_type"},
                    "contact_id=? AND deleted=0", new String[]{String.valueOf(contact.id)}, null);
            if (q == null || !q.moveToFirst()) return false;
            long raw = q.getLong(0);
            do {
                String type = String.valueOf(q.getString(1));
                if (!type.contains("whatsapp") && !type.contains("telegram") && !type.contains("securesms")) {
                    raw = q.getLong(0);
                    break;
                }
            } while (q.moveToNext());
            final long target0 = raw;

            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            InputStream in = getContentResolver().openInputStream(source);
            BitmapFactory.decodeStream(in, null, o);
            in.close();
            o.inSampleSize = 1;
            while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > 2048) o.inSampleSize *= 2;
            o.inJustDecodeBounds = false;
            in = getContentResolver().openInputStream(source);
            Bitmap b = BitmapFactory.decodeStream(in, null, o);
            in.close();
            b = upright(source, b);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            b.compress(Bitmap.CompressFormat.JPEG, 92, bytes);

            Uri target = Uri.withAppendedPath(ContentUris.withAppendedId(ContactsContract.RawContacts.CONTENT_URI, raw),
                    ContactsContract.RawContacts.DisplayPhoto.CONTENT_DIRECTORY);
            AssetFileDescriptor fd = getContentResolver().openAssetFileDescriptor(target, "rw");
            OutputStream out = fd.createOutputStream();
            out.write(bytes.toByteArray());
            out.close();
            fd.close();
            // The contacts provider processes the photo asynchronously.
            getWindow().getDecorView().postDelayed(new Runnable() {
                public void run() {
                    if (isFinishing()) return;
                    try {
                        ContentValues v = new ContentValues();
                        v.put("is_super_primary", 1);
                        getContentResolver().update(ContactsContract.Data.CONTENT_URI, v, "raw_contact_id=? AND mimetype=?",
                                new String[]{String.valueOf(target0), ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE});
                    } catch (Exception ignored) {
                    }
                    Ui.clearPhotos();
                    refresh();
                }
            }, 1200);
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            if (q != null) q.close();
        }
    }

    /** Applies the camera's rotation tag, which JPEG re-encoding would otherwise drop. */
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
        } catch (Exception e) {
            return b;
        }
    }
}
