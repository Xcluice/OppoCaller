package com.xcluice.phone;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.telecom.TelecomManager;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.format.DateUtils;
import android.view.*;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {
    private static final String[] KEYS = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "#"};
    private static final String[] LETTERS = {"", "ABC", "DEF", "GHI", "JKL", "MNO", "PQRS", "TUV", "WXYZ", "", "+", ""};

    private final List<Object> rows = new ArrayList<Object>();
    private List<Data.Entry> recents = new ArrayList<Data.Entry>();
    private List<Data.Contact> contacts = new ArrayList<Data.Contact>();
    private int tab = 0, animateUntil = 0, shownVersion = -1;
    private boolean shownGroup, introDone;
    private ListView list;
    private android.database.ContentObserver observer;
    private String query = "";
    private final StringBuilder typed = new StringBuilder();

    private TextView title, number, banner;
    private final TextView[] tabs = new TextView[2];
    private final ImageView[] icons = new ImageView[2];
    private final View[] pills = new View[2];
    private LinearLayout pad;
    private EditText search;
    private View bar;
    private ImageView lookButton, clearButton, backIcon;
    private View[] headViews;
    private boolean searchOpen, searchBusy, dialing, padOpen;
    private String[] hl = new String[0];
    private final HashMap<Data.Contact, String> picked = new HashMap<Data.Contact, String>();
    private final HashMap<String, Integer> callCount = new HashMap<String, Integer>();
    private ImageView fab, addButton;
    private BaseAdapter adapter;
    private ToneGenerator tone;
    private boolean darkNow;

    @Override protected void onCreate(Bundle b) {
        Ui.apply(this);
        super.onCreate(b);
        darkNow = Ui.dark(this);
        build();
        List<String> want = new ArrayList<String>(Arrays.asList(Manifest.permission.READ_CONTACTS,
                Manifest.permission.READ_CALL_LOG, Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE));
        if (Build.VERSION.SDK_INT >= 33) want.add("android.permission.POST_NOTIFICATIONS");
        requestPermissions(want.toArray(new String[0]), 1);
        if (b == null) handle(getIntent());
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        handle(i);
    }

    private void handle(Intent i) {
        if (i == null) return;
        boolean dial = Intent.ACTION_DIAL.equals(i.getAction()) || Intent.ACTION_VIEW.equals(i.getAction());
        if (!dial) return;
        if (searchOpen) closeSearch();
        typed.setLength(0);
        if (i.getData() != null && "tel".equals(i.getData().getScheme())) typed.append(i.getData().getSchemeSpecificPart());
        select(0);
        showPad(true);
        typedChanged();
    }

    @Override protected void onResume() {
        super.onResume();
        if (darkNow != Ui.dark(this)) {
            recreate();
            return;
        }
        watch();
        try {
            ((TelecomManager) getSystemService(Context.TELECOM_SERVICE)).cancelMissedCallsNotification();
        } catch (SecurityException ignored) {
            // only the default phone app may clear it
        }
        if (Data.people != null) show();
        reload();
        banner.setVisibility(isDefault() ? View.GONE : View.VISIBLE);
    }

    @Override protected void onDestroy() {
        if (tone != null) tone.release();
        if (observer != null) getContentResolver().unregisterContentObserver(observer);
        super.onDestroy();
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        if (code == Data.ASK_CALL) Data.callAfterGrant(this);
        watch();
        reload();
    }

    /** Picks up new calls and contact edits while the app is open. */
    private void watch() {
        if (observer != null) return;
        android.database.ContentObserver o = new android.database.ContentObserver(new android.os.Handler()) {
            private final Runnable later = new Runnable() {
                public void run() {
                    Ui.clearPhotos();
                    reload();
                }
            };
            @Override public void onChange(boolean self) {
                list.removeCallbacks(later);
                list.postDelayed(later, 500);
            }
        };
        try {
            getContentResolver().registerContentObserver(android.provider.CallLog.Calls.CONTENT_URI, true, o);
            getContentResolver().registerContentObserver(ContactsContract.AUTHORITY_URI, true, o);
            observer = o;
        } catch (SecurityException e) {
            getContentResolver().unregisterContentObserver(o);
        }
    }

    private boolean isDefault() {
        TelecomManager t = (TelecomManager) getSystemService(Context.TELECOM_SERVICE);
        return getPackageName().equals(t.getDefaultDialerPackage());
    }

    private void askDefault() {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                // RoleManager is newer than the compile SDK, so it is reached by reflection.
                Object roles = getSystemService("role");
                Intent i = (Intent) roles.getClass().getMethod("createRequestRoleIntent", String.class)
                        .invoke(roles, "android.app.role.DIALER");
                startActivityForResult(i, 2);
            } else {
                startActivityForResult(new Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER)
                        .putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, getPackageName()), 2);
            }
        } catch (Exception e) {
            Toast.makeText(this, "Set it in Settings > Default apps > Phone", Toast.LENGTH_LONG).show();
        }
    }

    private void reload() {
        Data.reload(this, new Runnable() {
            public void run() {
                if (!isDestroyed()) show();
            }
        });
    }

    /** Redraws only when the data or grouping changed, keeping the scroll position. */
    private void show() {
        boolean group = Prefs.on(this, "group");
        if (shownVersion == Data.version && shownGroup == group) {
            adapter.notifyDataSetChanged(); // refreshes "5 min ago"
            return;
        }
        shownVersion = Data.version;
        shownGroup = group;
        recents = Data.grouped(group);
        contacts = Data.people;
        callCount.clear();
        if (Data.log != null) {
            for (Data.Entry e : Data.log) {
                String t = Find.tail(Find.digits(e));
                if (t.length() == 0) continue;
                Integer c = callCount.get(t);
                callCount.put(t, c == null ? 1 : c + 1);
            }
        }
        refresh(!introDone);
        introDone = true;
    }

    private int dp(float v) { return Ui.dp(this, v); }

    private void build() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);
        LinearLayout page = Ui.column(this);
        root.addView(page, new FrameLayout.LayoutParams(-1, -1));

        final FrameLayout top = new FrameLayout(this);
        LinearLayout head = Ui.row(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setMinimumHeight(dp(56));
        head.setPadding(dp(20), 0, dp(8), 0);
        title = Ui.text(this, "Phone", 28, Ui.INK);
        title.setTypeface(Ui.medium());
        title.setIncludeFontPadding(false);
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        addButton = Ui.iconButton(this, "add", Ui.INK, 0, 46, 24);
        Ui.press(addButton, new View.OnClickListener() {
            public void onClick(View v) { newContact(""); }
        });
        head.addView(addButton);
        lookButton = Ui.iconButton(this, "search", Ui.INK, 0, 46, 22);
        lookButton.setContentDescription("Search");
        Ui.press(lookButton, new View.OnClickListener() {
            public void onClick(View v) { openSearch(); }
        });
        head.addView(lookButton);
        ImageView gear = Ui.iconButton(this, "settings", Ui.INK, 0, 46, 22);
        gear.setImageDrawable(Ui.material(this, R.drawable.mi_settings, Ui.INK));
        Ui.press(gear, new View.OnClickListener() {
            public void onClick(View v) { startActivity(new Intent(MainActivity.this, SettingsActivity.class)); }
        });
        head.addView(gear);
        headViews = new View[] {title, addButton, lookButton, gear};
        top.addView(head, new FrameLayout.LayoutParams(-1, -2));
        buildSearchBar(top);
        page.addView(top);

        banner = Ui.text(this, "Tap to set as your default phone app", 14, Ui.BG);
        banner.setGravity(Gravity.CENTER);
        banner.setBackground(Ui.round(Ui.INK, dp(14)));
        banner.setPadding(dp(12), dp(14), dp(12), dp(14));
        Ui.press(banner, new View.OnClickListener() {
            public void onClick(View v) { askDefault(); }
        });
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, -2);
        bp.setMargins(dp(16), dp(4), dp(16), dp(4));
        page.addView(banner, bp);

        list = new ListView(this);
        list.setDivider(null);
        list.setSelector(android.R.color.transparent);
        list.setClipToPadding(false);
        list.setPadding(0, 0, 0, dp(96));
        adapter = new BaseAdapter() {
            public int getCount() { return rows.size(); }
            public Object getItem(int i) { return rows.get(i); }
            public long getItemId(int i) { return i; }
            @Override public int getViewTypeCount() { return 2; }
            @Override public int getItemViewType(int i) { return rows.get(i) instanceof String ? 0 : 1; }
            public View getView(int i, View old, ViewGroup parent) {
                View v = rowView(rows.get(i), old);
                if (i < animateUntil) {
                    Ui.enter(v, i);
                    if (i == animateUntil - 1) animateUntil = 0;
                } else {
                    v.animate().cancel();
                    v.setAlpha(1f);
                    v.setTranslationY(0);
                    v.setScaleX(1f);
                    v.setScaleY(1f);
                }
                return v;
            }
        };
        list.setAdapter(adapter);
        list.setOnScrollListener(new AbsListView.OnScrollListener() {
            public void onScrollStateChanged(AbsListView v, int s) {
                if (s == SCROLL_STATE_TOUCH_SCROLL) {
                    animateUntil = 0;
                    if (padOpen) showPad(false);
                }
            }
            public void onScroll(AbsListView v, int a, int b, int c) {}
        });
        page.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));

        // Material 3 navigation bar: 80dp, icon in a 64x32 pill, label underneath.
        int surface = Ui.dark(this) ? 0xFF1A1A1A : 0xFFF3F3F3;
        getWindow().setNavigationBarColor(surface);
        LinearLayout bar = Ui.row(this);
        bar.setBackgroundColor(surface);
        String[] names = {"Recents", "Contacts"};
        for (int i = 0; i < 2; i++) {
            final int n = i;
            LinearLayout item = Ui.column(this);
            item.setGravity(Gravity.CENTER);
            FrameLayout slot = new FrameLayout(this);
            pills[i] = new View(this);
            pills[i].setBackground(Ui.round(Ui.dark(this) ? 0xFF3A3A3A : 0xFFDCDCDC, dp(16)));
            slot.addView(pills[i], new FrameLayout.LayoutParams(-1, -1));
            icons[i] = new ImageView(this);
            icons[i].setScaleType(ImageView.ScaleType.CENTER);
            slot.addView(icons[i], new FrameLayout.LayoutParams(-1, -1));
            item.addView(slot, new LinearLayout.LayoutParams(dp(64), dp(32)));
            tabs[i] = Ui.text(this, names[i], 12, Ui.INK);
            tabs[i].setGravity(Gravity.CENTER);
            tabs[i].setPadding(0, dp(4), 0, 0);
            item.addView(tabs[i]);
            item.setContentDescription(names[i]);
            Ui.press(item, new View.OnClickListener() {
                public void onClick(View v) {
                    if (n == tab) return;
                    select(n);
                    list.setSelection(0);
                    list.setAlpha(0f);
                    list.setTranslationX(dp(n == 1 ? 40 : -40));
                    list.animate().alpha(1f).translationX(0).setDuration(220)
                            .setInterpolator(new DecelerateInterpolator(2f)).start();
                }
            });
            bar.addView(item, new LinearLayout.LayoutParams(0, -1, 1));
        }
        page.addView(bar, new LinearLayout.LayoutParams(-1, dp(80)));

        fab = Ui.iconButton(this, "dialpad", Ui.WHITE, Ui.GREEN, 64, 26);
        fab.setElevation(dp(6));
        Ui.press(fab, new View.OnClickListener() {
            public void onClick(View v) { showPad(true); }
        });
        FrameLayout.LayoutParams fp = new FrameLayout.LayoutParams(dp(64), dp(64), Gravity.BOTTOM | Gravity.RIGHT);
        fp.setMargins(0, 0, dp(18), dp(96));
        root.addView(fab, fp);

        buildPad();
        root.addView(pad, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        setContentView(root);
        for (View pill : pills) pill.setAlpha(0f);
        select(tab);
    }

    private void select(int n) {
        tab = n;
        title.setText(n == 0 ? "Phone" : "Contacts");
        addButton.setVisibility(n == 1 ? View.VISIBLE : View.INVISIBLE);
        boolean showFab = n == 0 && !searchOpen;
        fab.animate().scaleX(showFab ? 1 : 0).scaleY(showFab ? 1 : 0).setDuration(220).start();
        fab.setClickable(showFab);
        if (searchOpen) search.setHint(n == 0 ? "Search calls, names, numbers" : "Search contacts");
        if (n == 1 && pad != null) {
            showPad(false);
            typed.setLength(0);
            number.setText("");
        }
        for (int i = 0; i < 2; i++) {
            boolean on = i == n;
            icons[i].setImageDrawable(Ui.material(this, i == 0 ? R.drawable.mi_schedule : R.drawable.mi_person, Ui.INK));
            tabs[i].setTypeface(on ? Ui.medium() : android.graphics.Typeface.DEFAULT);
            tabs[i].setAlpha(on ? 1f : .7f);
            // The pill grows out from the centre of the chosen item.
            pills[i].animate().cancel();
            if (on && pills[i].getAlpha() < 1f) pills[i].setScaleX(.35f);
            pills[i].animate().alpha(on ? 1f : 0f).scaleX(on ? 1f : .35f).setDuration(260)
                    .setInterpolator(new DecelerateInterpolator(2f)).start();
        }
        refresh(false);
    }

    private void buildSearchBar(FrameLayout top) {
        bar = Ui.row(this);
        ((LinearLayout) bar).setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(Ui.round(Ui.SOFT, dp(28)));
        bar.setVisibility(View.INVISIBLE);
        bar.setClickable(true);   // taps must not reach the header underneath

        backIcon = Ui.iconButton(this, "back", Ui.INK, 0, 48, 22);
        backIcon.setContentDescription("Close search");
        Ui.press(backIcon, new View.OnClickListener() {
            public void onClick(View v) { closeSearch(); }
        });
        ((LinearLayout) bar).addView(backIcon);

        search = new EditText(this);
        search.setHint("Search");
        search.setSingleLine();
        search.setTextColor(Ui.INK);
        search.setHintTextColor(Ui.GREY);
        search.setTextSize(17);
        search.setBackground(null);
        search.setPadding(dp(4), 0, dp(4), 0);
        search.setInputType(InputType.TYPE_CLASS_TEXT);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int action, KeyEvent e) {
                hideKeyboard();
                return true;
            }
        });
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable s) {
                query = Find.fold(s.toString()).trim();
                boolean has = s.length() > 0;
                if (has && clearButton.getVisibility() != View.VISIBLE) {
                    clearButton.setVisibility(View.VISIBLE);
                    clearButton.setScaleX(0f);
                    clearButton.setScaleY(0f);
                    clearButton.animate().scaleX(1f).scaleY(1f).setDuration(180)
                            .setInterpolator(new OvershootInterpolator(2f)).start();
                } else if (!has) {
                    clearButton.animate().cancel();
                    clearButton.setVisibility(View.GONE);
                }
                refresh(false);
                list.setSelection(0);
            }
        });
        ((LinearLayout) bar).addView(search, new LinearLayout.LayoutParams(0, -1, 1));

        clearButton = Ui.iconButton(this, "close", Ui.GREY, 0, 48, 20);
        clearButton.setContentDescription("Clear");
        clearButton.setVisibility(View.GONE);
        Ui.press(clearButton, new View.OnClickListener() {
            public void onClick(View v) { search.setText(""); }
        });
        ((LinearLayout) bar).addView(clearButton);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, dp(48), Gravity.CENTER_VERTICAL);
        lp.setMargins(dp(12), 0, dp(12), 0);
        top.addView(bar, lp);
    }

    private float[] revealOrigin() {
        int[] a = new int[2], b = new int[2];
        lookButton.getLocationInWindow(a);
        bar.getLocationInWindow(b);
        float cx = a[0] - b[0] + lookButton.getWidth() / 2f, cy = a[1] - b[1] + lookButton.getHeight() / 2f;
        float far = (float) Math.hypot(Math.max(cx, bar.getWidth() - cx), Math.max(cy, bar.getHeight() - cy));
        return new float[] {cx, cy, far};
    }

    /** The search button swells into the search bar, like Gmail and Google Drive. */
    private void openSearch() {
        if (searchOpen || searchBusy) return;
        searchOpen = true;
        searchBusy = true;
        if (padOpen || typed.length() > 0) {
            typed.setLength(0);
            typedChanged();
            showPad(false);
        }
        search.setHint(tab == 0 ? "Search calls, names, numbers" : "Search contacts");
        for (View v : headViews) v.animate().setStartDelay(0).alpha(0f).setDuration(140).start();
        fab.animate().scaleX(0f).scaleY(0f).setDuration(180).start();
        fab.setClickable(false);

        bar.setVisibility(View.VISIBLE);
        float[] o = revealOrigin();
        Animator swell = ViewAnimationUtils.createCircularReveal(bar, (int) o[0], (int) o[1], dp(22), o[2]);
        swell.setDuration(380);
        swell.setInterpolator(new DecelerateInterpolator(1.6f));
        swell.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator a) { searchBusy = false; }
        });
        swell.start();

        // The back arrow turns in, the text field slides in behind it.
        backIcon.setAlpha(0f);
        backIcon.setRotation(-90f);
        backIcon.setTranslationX(-dp(10));
        backIcon.animate().alpha(1f).rotation(0f).translationX(0f).setStartDelay(100).setDuration(280)
                .setInterpolator(new DecelerateInterpolator(2f)).start();
        search.setAlpha(0f);
        search.setTranslationX(dp(28));
        search.animate().alpha(1f).translationX(0f).setStartDelay(130).setDuration(300)
                .setInterpolator(new DecelerateInterpolator(2f)).start();

        search.requestFocus();
        bar.postDelayed(new Runnable() {
            public void run() {
                if (!searchOpen) return;
                InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                imm.showSoftInput(search, InputMethodManager.SHOW_IMPLICIT);
            }
        }, 160);
    }

    private void closeSearch() {
        if (!searchOpen || searchBusy) return;
        searchOpen = false;
        searchBusy = true;
        hideKeyboard();
        search.setText("");
        float[] o = revealOrigin();
        Animator shrink = ViewAnimationUtils.createCircularReveal(bar, (int) o[0], (int) o[1], o[2], dp(22));
        shrink.setDuration(300);
        shrink.setInterpolator(new AccelerateDecelerateInterpolator());
        shrink.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator a) {
                bar.setVisibility(View.INVISIBLE);
                searchBusy = false;
            }
        });
        shrink.start();
        for (View v : headViews) v.animate().setStartDelay(150).alpha(1f).setDuration(220).start();
        if (tab == 0) {
            fab.animate().scaleX(1f).scaleY(1f).setDuration(240).start();
            fab.setClickable(true);
        }
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        imm.hideSoftInputFromWindow(search.getWindowToken(), 0);
        search.clearFocus();
    }

    private static final class Hit {
        final Data.Contact k;
        final int rank;
        final String num;      // the number that matched, so the right one is shown and called
        int weight;
        Hit(Data.Contact k, int rank, String num) {
            this.k = k;
            this.rank = rank;
            this.num = num;
        }
    }

    /** How the contact matches, or null. Dialpad digits when dial is set, otherwise the typed words and digits. */
    private static Hit score(Data.Contact k, boolean dial, String d, String[] words, String qd) {
        String name = Find.name(k);
        int rank = dial ? Find.dial(name, d) : Find.text(name, words);
        String digits = dial ? d : qd;
        String num = null;
        if (digits.length() > 0) {
            String[] nd = Find.numbers(k);
            int best = -1;
            for (int i = 0; i < nd.length; i++) {
                int r = Find.number(nd[i], digits);
                if (r >= 0 && (best < 0 || r < best)) {
                    best = r;
                    num = k.numbers.get(i);
                }
            }
            if (best >= 0 && (rank < 0 || best < rank)) rank = best;
        }
        return rank < 0 ? null : new Hit(k, rank, num);
    }

    /** Best match first. Among equals, the people you call most come first. */
    private List<Hit> sorted(List<Hit> hits) {
        for (Hit h : hits) {
            int w = h.k.starred ? 3 : 0;
            for (String n : Find.numbers(h.k)) {
                Integer c = callCount.get(Find.tail(n));
                if (c != null) w += c;
            }
            h.weight = w;
        }
        Collections.sort(hits, new Comparator<Hit>() {
            public int compare(Hit a, Hit b) {
                return a.rank != b.rank ? a.rank - b.rank : b.weight - a.weight;
            }
        });
        return hits;
    }

    /** Words such as "missed" narrow the calls list by type instead of matching names. */
    private static int callKind(String w) {
        if (w.equals("missed")) return 3;
        if (w.equals("incoming") || w.equals("received")) return 1;
        if (w.equals("outgoing") || w.equals("dialed") || w.equals("dialled")) return 2;
        if (w.equals("rejected") || w.equals("declined") || w.equals("blocked")) return 5;
        return 0;
    }

    private void refresh(boolean animate) {
        rows.clear();
        picked.clear();
        String d = Find.digits(typed.toString());
        dialing = d.length() > 0;
        String[] words = dialing ? new String[0] : Find.words(query);
        int kind = 0;
        if (tab == 0 && words.length > 0) {
            List<String> keep = new ArrayList<String>();
            for (String w : words) {
                int k = callKind(w);
                if (k != 0) kind = k;
                else keep.add(w);
            }
            words = keep.toArray(new String[0]);
        }
        String qd = !dialing && Find.numberLike(query) ? Find.digits(query) : "";
        hl = words;

        if (dialing) {
            List<Hit> hits = new ArrayList<Hit>();
            for (Data.Contact k : contacts) {
                Hit h = score(k, true, d, null, "");
                if (h != null) hits.add(h);
            }
            Set<String> seen = new HashSet<String>();
            for (Hit h : sorted(hits)) {
                if (rows.size() >= 40) break;
                rows.add(h.k);
                if (h.num != null) picked.put(h.k, h.num);
                for (String n : Find.numbers(h.k)) seen.add(Find.tail(n));
            }
            // Numbers you called that are not saved as contacts, most recent first.
            int extra = 0;
            for (Data.Entry e : recents) {
                String nd = Find.digits(e);
                if (Find.number(nd, d) < 0 || !seen.add(Find.tail(nd))) continue;
                if (extra++ == 0 && !rows.isEmpty()) rows.add("Recent numbers");
                rows.add(e);
                if (extra >= 5) break;
            }
        } else if (tab == 0) {
            boolean searching = words.length > 0 || qd.length() > 0;
            int calls = 0;
            for (Data.Entry e : recents) {
                if (kind != 0 && !(kind == 5 ? e.type == 5 || e.type == 6 : e.type == kind)) continue;
                if (searching) {
                    boolean hit = words.length > 0 && Find.text(Find.name(e), words) >= 0;
                    if (!hit && qd.length() > 0) hit = Find.number(Find.digits(e), qd) >= 0;
                    if (!hit) continue;
                    if (calls++ == 0) rows.add("Calls");
                }
                rows.add(e);
            }
            // Searching calls also finds people you have not called yet.
            if (searching && kind == 0) {
                List<Hit> hits = new ArrayList<Hit>();
                for (Data.Contact k : contacts) {
                    Hit h = score(k, false, "", words, qd);
                    if (h != null) hits.add(h);
                }
                int n = 0;
                for (Hit h : sorted(hits)) {
                    if (n++ == 0) rows.add("Contacts");
                    rows.add(h.k);
                    if (h.num != null) picked.put(h.k, h.num);
                    if (n >= 12) break;
                }
            }
        } else if (words.length == 0 && qd.length() == 0) {
            boolean any = false;
            for (Data.Contact k : contacts) if (k.starred) {
                if (!any) rows.add("Favourites");
                any = true;
                rows.add(k);
            }
            String letter = "";
            for (Data.Contact k : contacts) {
                String l = k.name.length() > 0 && Character.isLetter(k.name.charAt(0)) ? k.name.substring(0, 1).toUpperCase() : "#";
                if (!l.equals(letter)) {
                    letter = l;
                    rows.add(l);
                }
                rows.add(k);
            }
        } else {
            // A ranked list, so the letter headings would only get in the way.
            List<Hit> hits = new ArrayList<Hit>();
            for (Data.Contact k : contacts) {
                Hit h = score(k, false, "", words, qd);
                if (h != null) hits.add(h);
            }
            for (Hit h : sorted(hits)) {
                rows.add(h.k);
                if (h.num != null) picked.put(h.k, h.num);
            }
        }
        if (rows.isEmpty() && !dialing && Data.people != null) {
            String typedText = search == null ? "" : search.getText().toString().trim();
            rows.add(typedText.length() > 0 ? "No results for \u201C" + typedText + "\u201D"
                    : tab == 0 ? "No calls to show" : "No contacts to show");
        }
        animateUntil = animate ? Math.min(rows.size(), 8) : 0;
        adapter.notifyDataSetChanged();
    }

    private static final class Row {
        Ui.Avatar avatar;
        TextView name, sub;
        ImageView info;
    }

    /** Builds a row once, then only swaps its contents while scrolling. */
    private View rowView(Object o, View old) {
        if (o instanceof String) {
            TextView t = (TextView) old;
            if (t == null) {
                t = Ui.text(this, "", 13, Ui.GREY);
                t.setPadding(dp(24), dp(14), dp(24), dp(6));
            }
            t.setText((String) o);
            return t;
        }
        final Data.Entry e = o instanceof Data.Entry ? (Data.Entry) o : null;
        final Data.Contact k = o instanceof Data.Contact ? (Data.Contact) o : null;
        String matched = k != null ? picked.get(k) : null;
        final String num = e != null ? e.number : (matched != null ? matched : (k.numbers.isEmpty() ? "" : k.numbers.get(0)));
        final String name = e != null ? (e.name != null ? e.name : (num.length() > 0 ? num : "Unknown")) : k.name;

        if (old == null) {
            LinearLayout row = Ui.row(this);
            row.setPadding(dp(16), dp(10), dp(10), dp(10));
            row.setMinimumHeight(dp(76));
            Row h = new Row();
            h.avatar = new Ui.Avatar(this);
            row.addView(h.avatar, new LinearLayout.LayoutParams(dp(56), dp(56)));
            LinearLayout mid = Ui.column(this);
            mid.setPadding(dp(16), 0, dp(8), 0);
            h.name = Ui.text(this, "", 17, Ui.INK);
            h.name.setSingleLine();
            h.name.setEllipsize(TextUtils.TruncateAt.END);
            mid.addView(h.name);
            h.sub = Ui.text(this, "", 13, Ui.GREY);
            h.sub.setSingleLine();
            mid.addView(h.sub);
            row.addView(mid, new LinearLayout.LayoutParams(0, -2, 1));
            h.info = Ui.iconButton(this, "info", Ui.GREY, 0, 44, 22);
            h.info.setFocusable(false);
            row.addView(h.info);
            row.setTag(h);
            old = row;
        }
        Row h = (Row) old.getTag();
        h.avatar.set(name, e != null ? e.photo : k.photo);
        h.name.setText(TextUtils.concat(Hilite.of(name, hl), e != null && e.count > 1 ? "  (" + e.count + ")" : ""));
        h.name.setTextColor(e != null && e.type == 3 ? Ui.RED : Ui.INK);
        String sub = num;
        if (e != null) {
            String kind = (e.type == 2 ? "\u2197 " : e.type == 5 || e.type == 6 ? "\u00D7 " : "\u2199 ") + Data.kind(e.type);
            sub = kind + "  \u00B7  " + DateUtils.getRelativeTimeSpanString(e.date, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS);
        }
        h.sub.setText(sub);
        h.info.setVisibility(e != null && num.length() > 0 ? View.VISIBLE : View.GONE);
        Ui.press(h.info, new View.OnClickListener() {
            public void onClick(View v) { open(null, num); }
        });
        Ui.press(old, new View.OnClickListener() {
            public void onClick(View v) {
                if (k != null && !dialing) open(String.valueOf(k.id), num);
                else if (Prefs.on(MainActivity.this, "confirm") && num.length() > 0)
                    CallSheet.show(MainActivity.this, name, num, e != null ? e.photo : k.photo, h.avatar);
                else Data.call(MainActivity.this, num);
            }
        });
        return old;
    }

    private void open(String id, String num) {
        startActivity(new Intent(this, ContactActivity.class).putExtra("id", id).putExtra("number", num));
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    private void newContact(String num) {
        try {
            startActivity(new Intent(ContactsContract.Intents.Insert.ACTION)
                    .setType(ContactsContract.RawContacts.CONTENT_TYPE)
                    .putExtra(ContactsContract.Intents.Insert.PHONE, num));
        } catch (Exception e) {
            Toast.makeText(this, "No contacts editor found", Toast.LENGTH_SHORT).show();
        }
    }

    private void buildPad() {
        pad = Ui.column(this);
        pad.setBackground(Ui.round(Ui.CARD, dp(28)));
        pad.setElevation(dp(14));
        pad.setPadding(dp(18), dp(10), dp(18), dp(18));
        pad.setClickable(true);
        pad.setVisibility(View.GONE);

        number = Ui.text(this, "", 30, Ui.INK);
        number.setGravity(Gravity.CENTER);
        number.setSingleLine();
        number.setEllipsize(TextUtils.TruncateAt.START);
        pad.addView(number, new LinearLayout.LayoutParams(-1, dp(52)));

        for (int r = 0; r < 4; r++) {
            LinearLayout line = Ui.row(this);
            for (int col = 0; col < 3; col++) {
                final int i = r * 3 + col;
                LinearLayout key = Ui.column(this);
                key.setGravity(Gravity.CENTER);
                TextView d = Ui.text(this, KEYS[i], 28, Ui.INK);
                d.setGravity(Gravity.CENTER);
                key.addView(d);
                TextView l = Ui.text(this, LETTERS[i], 10, Ui.GREY);
                l.setGravity(Gravity.CENTER);
                key.addView(l);
                Ui.press(key, new View.OnClickListener() {
                    public void onClick(View v) { type(KEYS[i]); }
                });
                if (i == 10) key.setOnLongClickListener(new View.OnLongClickListener() {
                    public boolean onLongClick(View v) { type("+"); return true; }
                });
                if (i <= 8) key.setOnLongClickListener(new View.OnLongClickListener() {
                    public boolean onLongClick(View v) { return speedDial(i + 1); }
                });
                line.addView(key, new LinearLayout.LayoutParams(0, dp(62), 1));
            }
            pad.addView(line);
        }

        LinearLayout actions = Ui.row(this);
        FrameLayout[] cells = new FrameLayout[3];
        for (int i = 0; i < 3; i++) {
            cells[i] = new FrameLayout(this);
            actions.addView(cells[i], new LinearLayout.LayoutParams(0, dp(72), 1));
        }
        ImageView hide = Ui.iconButton(this, "dialpad", Ui.INK, 0, 56, 22);
        Ui.press(hide, new View.OnClickListener() {
            public void onClick(View v) { showPad(false); }
        });
        cells[0].addView(hide, new FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER));
        ImageView call = Ui.iconButton(this, "call", Ui.WHITE, Ui.GREEN, 64, 28);
        Ui.press(call, new View.OnClickListener() {
            public void onClick(View v) {
                if (typed.length() > 0) Data.call(MainActivity.this, typed.toString());
                else if (!recents.isEmpty()) {
                    typed.append(recents.get(0).number);
                    typedChanged();
                }
            }
        });
        cells[1].addView(call, new FrameLayout.LayoutParams(dp(64), dp(64), Gravity.CENTER));
        ImageView erase = Ui.iconButton(this, "erase", Ui.INK, 0, 56, 26);
        Ui.press(erase, new View.OnClickListener() {
            public void onClick(View v) {
                if (typed.length() > 0) typed.setLength(typed.length() - 1);
                typedChanged();
            }
        });
        erase.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                typed.setLength(0);
                typedChanged();
                return true;
            }
        });
        cells[2].addView(erase, new FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER));
        pad.addView(actions);
        number.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (typed.length() > 0) newContact(typed.toString());
            }
        });
    }

    private void type(String k) {
        typed.append(k);
        typedChanged();
        if (Prefs.on(this, "keyVibrate")) Prefs.buzz(this, 20);
        if (!Prefs.on(this, "tones")) return;
        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if (am.getRingerMode() != AudioManager.RINGER_MODE_NORMAL) return;
        try {
            if (tone == null) tone = new ToneGenerator(AudioManager.STREAM_DTMF, 60);
            int t = k.equals("*") ? ToneGenerator.TONE_DTMF_S : k.equals("#") ? ToneGenerator.TONE_DTMF_P
                    : k.equals("+") ? ToneGenerator.TONE_DTMF_0 : ToneGenerator.TONE_DTMF_0 + Integer.parseInt(k);
            tone.startTone(t, 120);
        } catch (Exception ignored) {
        }
    }

    /** Holding 1 calls voicemail; holding 2-9 calls the saved speed-dial number. */
    private boolean speedDial(int key) {
        if (typed.length() > 0) return false;
        if (key == 1) {
            try {
                ((TelecomManager) getSystemService(Context.TELECOM_SERVICE))
                        .placeCall(android.net.Uri.fromParts("voicemail", "", null), new Bundle());
            } catch (SecurityException e) {
                Toast.makeText(this, "Allow the Phone permission first", Toast.LENGTH_SHORT).show();
            }
            return true;
        }
        String n = Prefs.text(this, "speed" + key, "");
        if (n.length() > 0) Data.call(this, n);
        else Toast.makeText(this, "Set speed dial " + key + " in Settings", Toast.LENGTH_SHORT).show();
        return true;
    }

    private void typedChanged() {
        number.setText(typed);
        refresh(false);
        if (list != null) list.setSelection(0);
    }

    private void showPad(boolean show) {
        if (show == padOpen) return;
        padOpen = show;
        if (show) {
            pad.setVisibility(View.VISIBLE);
            pad.setTranslationY(dp(480));
            pad.animate().translationY(0).setDuration(340).setInterpolator(new DecelerateInterpolator(2.2f)).withEndAction(null).start();
        } else {
            pad.animate().translationY(dp(480)).setDuration(240).withEndAction(new Runnable() {
                public void run() { if (!padOpen) pad.setVisibility(View.GONE); }
            }).start();
        }
    }

    @Override public void onBackPressed() {
        if (searchOpen) {
            closeSearch();
        } else if (padOpen) {
            typed.setLength(0);
            typedChanged();
            showPad(false);
        } else if (tab == 1) select(0);
        else super.onBackPressed();
    }
}
