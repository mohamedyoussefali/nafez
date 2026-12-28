package com.nafez.app;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * قسم الصيدلية: الحالة، البحث الأوفلاين، شاشة الدواء، والمشاركة.
 * كل حاجة بتشتغل من غير نت بعد أول تثبيت (قاعدة الأدوية جوه التطبيق).
 */
final class Pharmacy {

    static final int ST_EMPTY = 0, ST_BUILDING = 1, ST_READY = 2, ST_FAILED = 3;

    private static DrugDb db;
    private static Ocr ocr;   // محرك قراءة واحد يتعاد استخدامه (كل محرك بيحجز ذاكرة كبيرة)
    private static DrugIndex idx;
    private static int state = ST_EMPTY;
    private static int built = 0, total = 0;
    private static String err = "";
    private static long readyAt = 0;
    private static boolean started = false;
    private static java.lang.ref.WeakReference<TextView> statusRef = new java.lang.ref.WeakReference<TextView>(null);
    // بحث واحد في المرة: لو المستخدم كتب بسرعة، النتيجة القديمة مبتتحسبش
    private static final java.util.concurrent.ExecutorService searchPool = java.util.concurrent.Executors.newSingleThreadExecutor();
    private static final java.util.concurrent.atomic.AtomicInteger gen = new java.util.concurrent.atomic.AtomicInteger(0);

    private Pharmacy() {}

    static synchronized DrugIndex index() { return idx; }
    static synchronized int state() { return state; }
    static synchronized int built() { return built; }
    static synchronized String err() { return err; }

    /** محرك OCR مشترك — بيتفتح مرة ويتقفل مع التطبيق. */
    static synchronized Ocr ocr(Context c) {
        if (ocr == null) ocr = new Ocr();
        if (!ocr.ready() && !ocr.init(c)) return ocr;
        return ocr;
    }

    static synchronized void closeOcr() {
        if (ocr != null) { ocr.close(); ocr = null; }
    }

    static synchronized DrugDb db(Context c) {
        if (db == null) db = new DrugDb(c);
        return db;
    }

    /** يبدأ بناء القاعدة/الفهرس في الخلفية مرة واحدة. */
    static void start(final MainActivity a) {
        synchronized (Pharmacy.class) {
            if (started && state != ST_EMPTY) return;
            started = true;
        }
        final DrugDb d = db(a);
        if (!d.ready()) {
            state = ST_BUILDING;
            new Thread(new Runnable() {
                public void run() {
                    final DrugDb.Result r = d.importBundled(a, new DrugDb.Progress() {
                        public void progress(final int done, int t, String phase) {
                            built = done;
                            final TextView sv = statusRef.get();
                            if (sv != null) {
                                a.runOnUiThread(new Runnable() {
                                    public void run() {
                                        if (a.screen == MainActivity.SCR_PHARMACY) {
                                            sv.setText("بنجهّز قاعدة الأدوية أول مرة: " + done + " دوا…");
                                        }
                                    }
                                });
                            }
                        }
                    });
                    if (!r.ok()) {
                        state = ST_FAILED;
                        err = r.error == null ? "" : r.error;
                        a.runOnUiThread(new Runnable() { public void run() { if (a.screen == MainActivity.SCR_PHARMACY) showHome(a); } });
                        return;
                    }
                    buildIndex(a, d);
                }
            }).start();
            return;
        }
        buildIndex(a, d);
    }

    /** دواء مطلوب من الكاميرا قبل ما الفهرس يخلص: بنفتحه أول ما يجهز */
    private static int pendingOpenId = 0;

    private static void buildIndex(final MainActivity a, final DrugDb d) {
        state = ST_BUILDING;
        new Thread(new Runnable() {
            public void run() {
                DrugIndex ix = new DrugIndex();
                try {
                    d.fillIndex(ix, new DrugDb.Progress() {
                        public void progress(int done, int t, String phase) { built = done; }
                    });
                } catch (Throwable e) {
                    // قاعدة تالفة أو ذاكرة قليلة: لازم نقول للمستخدم، مش نفضل «بيتجهز» للأبد
                    synchronized (Pharmacy.class) {
                        state = ST_FAILED;
                        err = e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage());
                        started = false;
                    }
                    a.runOnUiThread(new Runnable() { public void run() { if (a.screen == MainActivity.SCR_PHARMACY) showHome(a); } });
                    return;
                }
                synchronized (Pharmacy.class) {
                    idx = ix;
                    built = ix.size();
                    total = ix.size();
                    state = ix.size() > 100 ? ST_READY : ST_FAILED;
                    if (state == ST_FAILED) { err = "الفهرس فاضي"; started = false; }
                    readyAt = System.currentTimeMillis();
                }
                a.runOnUiThread(new Runnable() {
                    public void run() {
                        if (a.screen == MainActivity.SCR_PHARMACY) showHome(a);
                        if (pendingOpenId > 0 && state == ST_READY) {
                            int id = pendingOpenId;
                            pendingOpenId = 0;
                            showDrug(a, id);
                        }
                    }
                });
            }
        }).start();
    }

    /** بعد تحديث البيانات: الفهرس بيتبني من جديد. */
    static synchronized void reload(MainActivity a) {
        started = false;
        state = ST_EMPTY;
        idx = null;
        built = 0;
        total = 0;
        start(a);
    }

    // ===================== الشاشة الرئيسية =====================

    /** شاشات الصيدلية من غير شريط عنوان ومن غير زر الدعم. */
    private static void chrome(MainActivity a) {
        try {
            android.app.ActionBar ab = a.getActionBar();
            if (ab != null) ab.hide();
        } catch (Throwable ignored) {
        }
        try { Support.setVisible(false); } catch (Throwable ignored) { }
    }

    static void showHome(final MainActivity a) {
        a.screen = MainActivity.SCR_PHARMACY;
        chrome(a);
        a.root.removeAllViews();
        ScrollView sc = new ScrollView(a);
        sc.setBackgroundColor(a.BG);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        col.setPadding(a.dp(a.D18), a.dp(a.D22), a.dp(a.D18), a.dp(a.D24));
        sc.addView(col);

        TextView h = a.tv("الصيدلية", 24, a.INK2);
        col.addView(h);
        TextView st = a.tv(statusLine(a), a.T_SMALL, a.MUT);
        st.setPadding(0, a.dp(a.D8), 0, a.dp(a.D12));
        col.addView(st);
        statusRef = new java.lang.ref.WeakReference<TextView>(st);

        if (state == ST_BUILDING) {
            ProgressBar pb = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
            pb.setMax(100);
            pb.setIndeterminate(total <= 0);
            pb.setProgress(built);
            col.addView(pb, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, a.dp(a.D6)));
        }

        col.addView(card(a, "بحث بالاسم", "اكتب أول حروف اسم الدوا، أو المادة الفعالة، أو الشركة — شغال من غير نت", new View.OnClickListener() {
            public void onClick(View v) { showSearch(a); }
        }));
        col.addView(card(a, "بحث بالكاميرا", "صوّر علبة الدوا (أو كذا علبة في صورة واحدة) وهي بتقرا الاسم وتجيب السعر", new View.OnClickListener() {
            public void onClick(View v) { DrugCamera.open(a, false); }
        }));
        col.addView(card(a, "مسح الباركود", "لو الباركود على العلبة، امسحه ونجيب الدوا على طول", new View.OnClickListener() {
            public void onClick(View v) { DrugCamera.open(a, true); }
        }));
        col.addView(card(a, "تحديث بيانات الأدوية", "بينزّل أحدث نسخة من قاعدة الأدوية، والقديمة بتفضل شغالة لحد ما الجديدة تخلص", new View.OnClickListener() {
            public void onClick(View v) { DrugUpdater.start(a, false); }
        }));

        View recents = recentsBlock(a);
        if (recents != null) col.addView(recents);

        TextView foot = a.tv("المصدر: eg-drugs (CC BY 4.0) · الأسعار استرشادية — اتأكد من الصيدلية قبل الشراء.", a.T_TINY, a.MUT);
        foot.setPadding(0, a.dp(a.D18), 0, 0);
        col.addView(foot);

        a.root.addView(sc, new android.widget.FrameLayout.LayoutParams(-1, -1));
        start(a);
    }

    /** آخر أدوية اتفتحت — بترجع null لو مفيش. */
    private static View recentsBlock(MainActivity a) {
        DrugIndex ix = index();
        if (ix == null || a.prefs == null) return null;
        String saved = a.prefs.getString("drug_recent", "");
        if (saved.length() == 0) return null;
        String[] parts = saved.split(",");
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, a.dp(a.D6), 0, a.dp(a.D6));
        TextView h = a.tv("آخر أدوية شفتها", a.T_SMALL, a.MUT);
        h.setPadding(0, 0, 0, a.dp(a.D6));
        box.addView(h);
        int shown = 0;
        for (int i = 0; i < parts.length && shown < 6; i++) {
            int id;
            try { id = Integer.parseInt(parts[i].trim()); } catch (Throwable e) { continue; }
            String name = ix.display(id);
            if (name.length() == 0) continue;
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, a.dp(a.D8), 0, a.dp(a.D8));
            TextView t = a.tv(name, a.T_NAME, a.INK2);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
            row.addView(t, tlp);
            String price = ix.priceOf(id);
            if (price.length() > 0) row.addView(a.tv(price, a.T_SMALL, a.PRICE));
            final int fid = id;
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { showDrug(a, fid); }
            });
            box.addView(row);
            shown++;
        }
        if (shown == 0) return null;
        return box;
    }

    private static String statusLine(MainActivity a) {
        if (state == ST_BUILDING) {
            if (total <= 0 && built <= 0) return "بنجهّز قاعدة الأدوية أول مرة…";
            return "الفهرس لسه بيتجهز: " + built + " من " + Math.max(total, built) + " دوا";
        }
        if (state == ST_FAILED) {
            // السبب التقني في اللوج مش في وش المستخدم
            android.util.Log.e("NAFEZ", "pharmacy index failed: " + err);
            return "تعذر تجهيز قاعدة الأدوية — النسخة القديمة شغالة";
        }
        DrugDb d = db(a);
        int n = idx == null ? d.count() : idx.size();
        String date = d.meta("source_date");
        if (date.length() == 0) {
            long t = 0;
            try { t = Long.parseLong(d.meta("imported_at")); } catch (Throwable ignored) { }
            if (t > 0) date = new SimpleDateFormat("d MMMM yyyy", new Locale("ar", "EG")).format(new Date(t));
        }
        return "البيانات على الموبايل: " + n + " دوا" + (date.length() > 0 ? " · " + date : "") + " · شغالة من غير نت";
    }

    private static View card(MainActivity a, String title, String sub, View.OnClickListener click) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(a.SURF);
        bg.setCornerRadius(a.dp(a.R_CARD));
        bg.setStroke(a.dp(1), a.RULE);
        box.setBackground(bg);
        box.setPadding(a.dp(a.D18), a.dp(a.D16), a.dp(a.D18), a.dp(a.D16));
        box.setClickable(true);
        box.addView(a.tv(title, 18, a.INK2));
        TextView s = a.tv(sub, a.T_SMALL, a.MUT);
        s.setPadding(0, a.dp(a.D4), 0, 0);
        box.addView(s);
        box.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = a.dp(a.D12);
        box.setLayoutParams(lp);
        return box;
    }

    // ===================== شاشة البحث =====================

    /** نص آخر بحث — بيرجع زي ما هو لما ترجع من شاشة الدواء */
    static String lastQuery = "";
    /** الدواء اتفتح منين: 0 = الصيدلية، 1 = نتايج البحث */
    static int drugFrom = 0;

    static void showSearch(final MainActivity a) { lastQuery = ""; showSearch(a, ""); }

    /** رجوع من شاشة الدواء: نفس البحث اللي كان مكتوب */
    static void backToSearch(final MainActivity a) { showSearch(a, lastQuery); }

    static void showSearch(final MainActivity a, final String initial) {
        a.screen = MainActivity.SCR_PHARMACY_SEARCH;
        chrome(a);
        a.root.removeAllViews();
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        col.setBackgroundColor(a.BG);

        final EditText q = new EditText(a);
        q.setHint("اسم الدوا أو المادة الفعالة");
        q.setTextSize(18);
        q.setSingleLine(true);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(a.SURF);
        bg.setCornerRadius(a.dp(a.R_CARD));
        bg.setStroke(a.dp(1), a.RULE);
        q.setBackground(bg);
        q.setPadding(a.dp(16), a.dp(14), a.dp(16), a.dp(14));
        LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(-1, -2);
        qlp.setMargins(a.dp(12), a.dp(12), a.dp(12), a.dp(6));
        col.addView(q, qlp);

        final TextView count = a.tv("", a.T_SMALL, a.MUT);
        count.setPadding(a.dp(18), a.dp(2), a.dp(18), a.dp(6));
        col.addView(count);

        final ListView lv = new ListView(a);
        lv.setDivider(new android.graphics.drawable.ColorDrawable(a.RULE));
        lv.setDividerHeight(1);
        lv.setBackgroundColor(a.BG);
        final ArrayList<DrugIndex.Hit> hits = new ArrayList<DrugIndex.Hit>();
        final HitAdapter adapter = new HitAdapter(a, hits);
        lv.setAdapter(adapter);
        lv.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            public void onItemClick(android.widget.AdapterView<?> p, View v, int pos, long id) {
                if (pos >= 0 && pos < hits.size()) showDrug(a, hits.get(pos).id);
            }
        });
        col.addView(lv, new LinearLayout.LayoutParams(-1, 0, 1f));

        final TextView hint = a.tv("", a.T_SMALL, a.MUT);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(a.dp(24), a.dp(24), a.dp(24), a.dp(24));
        hint.setVisibility(View.GONE);
        col.addView(hint);

        a.root.addView(col, new android.widget.FrameLayout.LayoutParams(-1, -1));

        final Runnable run = new Runnable() {
            public void run() {
                final String text = q.getText().toString();
                final DrugIndex ix = index();
                if (ix == null) {
                    hits.clear();
                    adapter.notifyDataSetChanged();
                    count.setText("");
                    hint.setVisibility(View.VISIBLE);
                    hint.setText(state == ST_BUILDING
                            ? "الفهرس لسه بيتجهز (" + built + " دوا) — استنى ثانية وهتلاقي النتائج"
                            : "قاعدة الأدوية مش جاهزة — ارجع للصيدلية ودوس «تحديث بيانات الأدوية»");
                    return;
                }
                final int myGen = gen.incrementAndGet();
                searchPool.execute(new Runnable() {
                    public void run() {
                        if (myGen != gen.get()) return;
                        final List<DrugIndex.Hit> out = new ArrayList<DrugIndex.Hit>(ix.search(text, 80));
                        // لو البحث بالاسم جاب نتائج قليلة، بندوّر كمان في الاستخدام/الوصف
                        if (out.isEmpty()) {
                            String[] toks = Arabic.tokens(Arabic.norm(text));
                            String longest = "";
                            for (int i = 0; i < toks.length; i++) if (toks[i].length() > longest.length()) longest = toks[i];
                            if (longest.length() >= 4) {
                                // بنجرّب الكلمة المطبّعة والكلمة زي ما اتكتبت، لأن نص الاستخدام في القاعدة خام
                                String raw = longest;
                                String[] words = text.trim().split("\\s+");
                                for (int i = 0; i < words.length; i++) if (words[i].length() > raw.length()) raw = words[i];
                                int[] ids1 = db(a).byUses(longest, 40);
                                int[] ids2 = raw.equals(longest) ? new int[0] : db(a).byUses(raw, 40);
                                int[] ids = new int[ids1.length + ids2.length];
                                System.arraycopy(ids1, 0, ids, 0, ids1.length);
                                System.arraycopy(ids2, 0, ids, ids1.length, ids2.length);
                                for (int i = 0; i < ids.length && out.size() < 60; i++) {
                                    boolean dup = false;
                                    for (int k = 0; k < out.size(); k++) if (out.get(k).id == ids[i]) { dup = true; break; }
                                    if (dup) continue;
                                    DrugIndex.Hit h = new DrugIndex.Hit();
                                    h.id = ids[i];
                                    h.score = 0.1f;
                                    out.add(h);
                                }
                            }
                        }
                        a.runOnUiThread(new Runnable() {
                            public void run() {
                                if (myGen != gen.get()) return;
                                hits.clear();
                                hits.addAll(out);
                                adapter.notifyDataSetChanged();
                                if (text.trim().length() == 0) {
                                    count.setText("اكتب حرفين على الأقل");
                                    hint.setVisibility(View.GONE);
                                } else if (out.isEmpty()) {
                                    count.setText("");
                                    hint.setVisibility(View.VISIBLE);
                                    hint.setText(ix.size() < 1000
                                            ? "الفهرس ناقص (" + ix.size() + " دوا) — حدّث بيانات الأدوية"
                                            : "مفيش دوا بالاسم ده في القاعدة");
                                } else {
                                    hint.setVisibility(View.GONE);
                                    count.setText(out.size() >= 80 ? "لاقينا " + out.size() + " دوا أو أكتر — بنعرض أول " + out.size() : "لاقينا " + out.size() + " دوا");
                                }
                            }
                        });
                    }
                });
            }
        };

        q.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int af) { }
            public void onTextChanged(CharSequence s, int st, int b, int c) { }
            public void afterTextChanged(Editable s) {
                lastQuery = s.toString();
                a.handler.removeCallbacks(run);
                a.handler.postDelayed(run, 160);
            }
        });
        if (initial != null && initial.length() > 0) {
            q.setText(initial);
            q.setSelection(initial.length());
        }
        q.requestFocus();
        run.run();
    }

    private static final class HitAdapter extends BaseAdapter {
        private final MainActivity a;
        private final ArrayList<DrugIndex.Hit> hits;
        HitAdapter(MainActivity a, ArrayList<DrugIndex.Hit> h) { this.a = a; this.hits = h; }
        public int getCount() { return hits.size(); }
        public Object getItem(int i) { return hits.get(i); }
        public long getItemId(int i) { return hits.get(i).id; }
        public View getView(int i, View convert, ViewGroup parent) {
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            row.setPadding(a.dp(16), a.dp(12), a.dp(16), a.dp(12));
            DrugIndex.Hit h = hits.get(i);
            DrugIndex ix = index();
            TextView name = a.tv(ix == null ? "" : ix.display(h.id), a.T_NAME + 2, a.INK2);
            name.setMaxLines(2);
            row.addView(name);
            if (ix != null) {
                String sub = ix.subOf(h.id);
                if (sub.length() > 0) {
                    TextView s = a.tv(sub, a.T_TINY, a.MUT);
                    s.setMaxLines(1);
                    row.addView(s);
                }
                String price = ix.priceOf(h.id);
                if (price.length() > 0) {
                    TextView p = a.tv(price, a.T_PRICE - 3, a.PRICE);
                    p.setPadding(0, a.dp(4), 0, 0);
                    row.addView(p);
                }
            }
            return row;
        }
    }

    // ===================== شاشة الدواء =====================

    static void showDrug(final MainActivity a, int id) {
        DrugDb d0 = db(a);
        if (!d0.ready()) {
            // لسه في أول تشغيل: بنفتح شاشة الصيدلية، والفهرس لما يجهز بيفتح الدواء لوحده
            pendingOpenId = id;
            showHome(a);
            start(a);
            return;
        }
        DrugDb.Drug d = d0.byId(id);
        if (d == null) {
            Toast.makeText(a, "الدواء مش موجود في القاعدة", Toast.LENGTH_SHORT).show();
            return;
        }
        drugFrom = (a.screen == MainActivity.SCR_PHARMACY_SEARCH) ? 1 : 0;
        a.screen = MainActivity.SCR_PHARMACY_DRUG;
        chrome(a);
        rememberRecent(a, id);
        a.root.removeAllViews();
        ScrollView sc = new ScrollView(a);
        sc.setBackgroundColor(a.BG);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        col.setPadding(a.dp(18), a.dp(20), a.dp(18), a.dp(28));
        sc.addView(col);

        TextView title = a.tv(d.title(), 22, a.INK2);
        title.setTypeface(null, Typeface.BOLD);
        col.addView(title);
        if (d.arabic.length() > 0 && d.name.length() > 0) {
            TextView en = a.tv(d.name, a.T_SUB, a.MUT);
            en.setPadding(0, a.dp(4), 0, 0);
            col.addView(en);
        }

        LinearLayout priceRow = new LinearLayout(a);
        priceRow.setOrientation(LinearLayout.HORIZONTAL);
        priceRow.setGravity(Gravity.CENTER_VERTICAL);
        priceRow.setPadding(0, a.dp(14), 0, a.dp(14));
        priceRow.addView(a.tv(d.priceText(), 26, a.PRICE));
        String alt = d.priceAlt();
        if (alt.length() > 0) {
            TextView altTv = a.tv(alt, a.T_SUB - 2, a.MUT);
            altTv.setPadding(0, a.dp(4), 0, 0);
            altTv.setMaxLines(3);
            priceRow.addView(altTv);
        }
        if (d.oldprice.length() > 0 && !d.oldprice.equals(d.price)) {
            TextView old = a.tv(d.oldprice + " ج.م", a.T_SUB, a.MUT);
            old.setPaintFlags(old.getPaintFlags() | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.setMarginStart(a.dp(12));
            priceRow.addView(old, lp);
        }
        col.addView(priceRow);

        col.addView(divider(a));
        col.addView(row(a, "المادة الفعالة", d.active));
        col.addView(row(a, "الشركة", d.company));
        col.addView(row(a, "العبوة", d.units));
        col.addView(row(a, "الباركود", d.barcode));
        col.addView(row(a, "الاستخدام", d.uses.length() > 0 ? d.uses : d.description));

        Button share = new Button(a);
        share.setText("شارك");
        share.setAllCaps(false);
        share.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { shareDrug(a, d); }
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, -2);
        blp.topMargin = a.dp(24);
        col.addView(share, blp);

        if (d.dwaUrl != null && d.dwaUrl.startsWith("http")) {
            Button web = new Button(a);
            web.setText("صفحة الدوا على EgyptDwa");
            web.setAllCaps(false);
            web.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    try { a.openWeb(d.dwaUrl); } catch (Throwable ignored) { }
                }
            });
            LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(-1, -2);
            wlp.topMargin = a.dp(10);
            col.addView(web, wlp);
        }

        TextView note = a.tv("السعر استرشادي — اتأكد من الصيدلية قبل الشراء.", a.T_TINY, a.MUT);
        note.setPadding(0, a.dp(14), 0, 0);
        col.addView(note);

        a.root.addView(sc, new android.widget.FrameLayout.LayoutParams(-1, -1));
    }

    private static View divider(MainActivity a) {
        View v = new View(a);
        v.setBackgroundColor(a.RULE);
        v.setLayoutParams(new LinearLayout.LayoutParams(-1, a.dp(1)));
        return v;
    }

    private static View row(MainActivity a, String label, String value) {
        if (value == null || value.trim().length() == 0) {
            View v = new View(a);
            v.setVisibility(View.GONE);
            return v;
        }
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, a.dp(10), 0, a.dp(10));
        box.addView(a.tv(label, a.T_TINY, a.MUT));
        TextView val = a.tv(value, a.T_NAME, a.INK2);
        val.setPadding(0, a.dp(2), 0, 0);
        box.addView(val);
        return box;
    }

    static void shareDrug(MainActivity a, DrugDb.Drug d) {
        StringBuilder sb = new StringBuilder();
        if (d.arabic.length() > 0) sb.append(d.arabic);
        if (d.name.length() > 0) sb.append(sb.length() > 0 ? "\n" : "").append(d.name);
        if (d.active.length() > 0) sb.append("\nالمادة الفعالة: ").append(d.active);
        if (d.company.length() > 0) sb.append("\nالشركة: ").append(d.company);
        if (d.units.length() > 0) sb.append("\nالعبوة: ").append(d.units);
        if (d.barcode.length() > 0) sb.append("\nالباركود: ").append(d.barcode);
        sb.append("\nالسعر: ").append(d.priceText());
        sb.append("\n\nمن تطبيق نفذ · المصدر: eg-drugs");
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, sb.toString());
        try {
            a.startActivity(Intent.createChooser(i, "شارك الدواء"));
        } catch (Throwable ignored) {
        }
    }

    /** مشاركة نتيجة مسح/كاميرا: أكتر من دواء في رسالة واحدة. */
    static void shareList(MainActivity a, List<DrugDb.Drug> list) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            DrugDb.Drug d = list.get(i);
            sb.append("• ").append(d.title());
            sb.append(" — ").append(d.priceText());
            sb.append("\n");
        }
        sb.append("\nمن تطبيق نفذ · المصدر: eg-drugs");
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, sb.toString());
        try {
            a.startActivity(Intent.createChooser(i, "شارك النتائج"));
        } catch (Throwable ignored) {
        }
    }

    static void rememberRecent(Context c, int id) {
        try {
            SharedPreferences p = c.getSharedPreferences("nafez", Context.MODE_PRIVATE);
            String old = p.getString("drug_recent", "");
            StringBuilder sb = new StringBuilder("" + id);
            String[] parts = old.split(",");
            for (int i = 0; i < parts.length && sb.length() < 120; i++) {
                if (parts[i].length() == 0 || parts[i].equals("" + id)) continue;
                sb.append(',').append(parts[i]);
            }
            p.edit().putString("drug_recent", sb.toString()).apply();
        } catch (Throwable ignored) {
        }
    }
}
