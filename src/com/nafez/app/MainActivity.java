package com.nafez.app;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import nafez.BinIndex;
import nafez.NafezIndex;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    private static final String STORE_BASE = "https://ahw.store";
    private static final String STORE_LOCALE = "ar";
    private static final String UA = "NafezApp/0.4 (Android)";
    private static final int PAGE = 250;
    private static final int MAX_PAGES = 6;
    private static final long STALE_MS = 6L * 60L * 60L * 1000L;
    // splash hold: was 1200 ms, measured; now two seconds longer
    private static final long SPLASH_HOLD_MS = 3200L;
    // diagnostic build: the update gate does not run before the first frame
    private static final boolean SKIP_UPDATE_ON_FIRST_FRAME = true;
    // test-only: forces one startup step to fail so the failure screen can be seen
    private static final boolean FORCE_STARTUP_FAILURE = false;

    private static final int SPLASH = 0, HOME = 1, LIST = 2, DETAIL = 3, WEB = 4, SUBS = 5, CHANGES = 6, CATS = 7, SEARCH = 8, SOURCES = 9, BROWSER = 10;
    static final int SCR_PHARMACY = 12, SCR_PHARMACY_SEARCH = 13, SCR_PHARMACY_DRUG = 14;

    // how far back the "what changed" log goes, and how big it may get
    private static final int CHANGE_DAYS = 21;      // nothing older than this is kept or shown
    private static final int CHANGE_ROUNDS = 60;     // hard cap on stored refresh rounds
    private static final int CHANGE_PER_KIND = 80;   // hard cap on items per kind in one round

    private static final int NAVY = 0xFF0B1030;
    private static final int INK = 0xFF12173A;
    private static final int MUTED = 0xFF5A6180;
    private static final int ACCENT = 0xFF5B49F2;
    // ===================== THEME: the whole look lives here =====================
    // colours
    int BG       = 0xFFF7F7F7; // page background (store --color-background alt)
    int SURF     = 0xFFFFFFFF; // cards, bars (store --color-background)
    int INK2     = 0xFF111111; // headings, product names (store --color-heading)
    int MUT      = 0xFF444444; // secondary text (store --color-text variant)
    int ACC      = 0xFFD0473E; // store --color-primary: header, accents, active tab
    int PRICE    = 0xFF111111; // price (store --color-heading)
    int SALE     = 0xFFD0473E; // store --badges-bg / --sale-bg-cl: real discount badge
    int STOCK    = 0xFF148524; // store --badges-bg green: in stock
    int BUTTON   = 0xFF111111; // store --btn-primary-bg-color
    int BAD      = 0xFFE63946; // unavailable (store css red)
    int RULE     = 0xFFEBEBEB; // hairline (store --color-border)
    int HERO_BG  = 0xFFD0473E; // header block, the store primary
    int HERO_TX  = 0xFFFFFFFF;
    int HERO_SUB = 0xFFF7F7F7;
    int IMG_BG   = 0xFFFFFFFF; // image plate
    private int PILL_OK  = 0xFFF7F7F7;
    private int PILL_NO  = 0xFFF7F7F7;
    // spacing scale, dp
    int S1 = 4, S2 = 6, S3 = 8, S4 = 12, S5 = 16, S6 = 22, S7 = 28;
    // every dp value the screens use, so a redesign moves one number, not thirty
    int D1 = 1, D2 = 2, D3 = 3, D4 = 4, D5 = 5, D6 = 6, D7 = 7, D8 = 8, D9 = 9, D10 = 10,
            D11 = 11, D12 = 12, D13 = 13, D14 = 14, D15 = 15, D16 = 16, D18 = 18, D20 = 20,
            D22 = 22, D24 = 24, D26 = 26, D28 = 28, D34 = 34, D42 = 42, D46 = 46, D48 = 48,
            D64 = 64, D72 = 72, D92 = 92, D168 = 168, D250 = 250;
    // type scale, sp
    int T_HERO = 40, T_H2 = 19, T_TITLE = 17, T_NAME = 15, T_PRICE = 19,
            T_DETAIL_PRICE = 26, T_SUB = 13, T_SMALL = 12, T_META = 11, T_TINY = 11;
    // corner radii, dp
    int R_CARD = 20, R_BADGE = 14, R_PILL = 9;
    private static final int CARD = 0xFFF5F6FB;
    private static final int LINE = 0xFFE3E6F0;

    // ===================== UPDATE GATE: config lives here =====================
    // the small version file. paste the real public link id when he gives it.
    private static final String UPDATE_URL =
            "https://drive.usercontent.google.com/download?id=17uLLoGyxVI0aMFluG-ufdoYe5RoIGNbA&export=download&confirm=t";
    // gate copy, all of it in one place
    private String upTitle = "فيه تحديث جديد لنفذ";
    private String upBody = "لازم تحدّث التطبيق عشان تكمّل. التحديث بيتنزّل جوّه التطبيق، وبعدين الأندرويد هيسألك تأكّد التثبيت.";
    private String upBtn = "تحديث";
    private String upRetry = "حاول تاني";
    private String upLater = "بعدين";
    private String upDl = "بينزّل التحديث…";
    private String upDone = "خلص التنزيل، بنفتح المثبّت…";
    private String upFail = "مش قادر ينزّل التحديث. اتأكد من النت وجرّب تاني.";
    private String upPerm = "لازم تسمح لنفذ بتثبيت التطبيقات. افتح الإعدادات، فعّل السماح، وبعدين ارجع واضغط تحديث.";

    private static class P {
        String id = "", name = "", brand = "", model = "", desc = "", img = "", url = "";
        String cat = "", updated = "";
        String store = "";
        double price = 0, was = 0;
        long added = 0;
        boolean avail = false;
    }

    // active source: the whole app reads from these four values
    private String srcId = "ahw", srcBase = STORE_BASE, srcLocale = STORE_LOCALE, srcApi = "shopify";
    // local index: powers the search and the category screens across every data-route store
    private BinIndex idx = null;
    private boolean idxBusy = false;
    private int idxDone = 0, idxTotal = 0, idxProducts = 0;
    private String idxErr = "";
    private long idxMs = 0;
    private int openCat = -1;
    private String catStore = "";
    private JSONArray sources = new JSONArray();
    private String browserName = "";

    SharedPreferences prefs;
    FrameLayout root;
    int screen = SPLASH;

    private String appName = "نفذ";
    private String tagline = "";
    private JSONArray groups = new JSONArray();
    private JSONArray sections = new JSONArray();
    private JSONArray secColls = new JSONArray();
    private JSONArray secFilters = new JSONArray();
    private LinearLayout homeRailBox;
    private ArrayList<JSONObject> path = new ArrayList<JSONObject>();
    private ArrayList<ListState> listStack = new ArrayList<ListState>();

    private static class ListState {
        String title, key;
        JSONArray colls, filters;
        ListState(String t, String k, JSONArray c, JSONArray f) {
            title = t; key = k; colls = c; filters = f;
        }
    }

    private String secTitle = "", secKey = "";
    private ArrayList<P> products = new ArrayList<P>();
    private long fetchedAt = 0;
    private boolean refreshing = false;

    private ListView listView;
    private ProductAdapter adapter;
    private TextView bannerView;
    private View emptyView;
    private ProgressBar listSpinner;
    private WebView web;

    private final LruCache<String, Bitmap> memCache = new LruCache<String, Bitmap>(12 * 1024 * 1024) {
        protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };
    private final ExecutorService pool = Executors.newFixedThreadPool(3);

    int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    // the same N letterform as the launcher icon, drawn in code so header and icon match
    private View logoMark(int wDp, int hDp, final int color) {
        final int w = dp(wDp), h = dp(hDp);
        return new View(this) {
            protected void onDraw(android.graphics.Canvas c) {
                android.graphics.Paint pt = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                pt.setColor(color);
                pt.setStyle(android.graphics.Paint.Style.FILL);
                android.graphics.Path p = new android.graphics.Path();
                p.moveTo(42.8f, 64.8f);
                p.lineTo(42.8f, 43.2f);
                p.lineTo(50f, 43.2f);
                p.lineTo(58f, 58.3f);
                p.lineTo(58f, 43.2f);
                p.lineTo(65.2f, 43.2f);
                p.lineTo(65.2f, 64.8f);
                p.lineTo(58f, 64.8f);
                p.lineTo(50f, 49.7f);
                p.lineTo(50f, 64.8f);
                p.close();
                android.graphics.Matrix m = new android.graphics.Matrix();
                float sc = Math.min(getWidth() / 22.4f, getHeight() / 21.6f);
                m.setScale(sc, sc);
                m.postTranslate(-42.8f * sc, -43.2f * sc);
                p.transform(m);
                c.drawPath(p, pt);
            }
        };
    }

    private GradientDrawable card(int color, int stroke, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        if (stroke != 0) g.setStroke(dp(1), stroke);
        return g;
    }

    private void bar(boolean show) {
        if (screen != HOME) { try { Support.setVisible(true); } catch (Throwable ig) {} }
        try {
            android.app.ActionBar ab = getActionBar();
            if (ab != null) {
                if (show) ab.show(); else ab.hide();
                ab.setDisplayHomeAsUpEnabled(show);
            }
        } catch (Exception e) { }
    }

    // boot beacon: plain view, plain colour, no theme, no xml, drawn before anything else
    private TextView beaconTv;

    private void beacon(String stepLabel) {
        try {
            if (beaconTv == null) {
                try {
                    getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xFFD0473E));
                } catch (Throwable ig) {
                }
                LinearLayout v = new LinearLayout(this);
                v.setOrientation(LinearLayout.VERTICAL);
                v.setBackgroundColor(0xFFD0473E);
                v.setPadding(48, 120, 48, 48);
                beaconTv = new TextView(this);
                beaconTv.setTextColor(0xFFFFFFFF);
                beaconTv.setTextSize(15);
                v.addView(beaconTv);
                setContentView(v);
            }
            beaconTv.setText("نفذ\n"
                    + "API " + android.os.Build.VERSION.SDK_INT + " · أندرويد " + android.os.Build.VERSION.RELEASE + "\n"
                    + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL + "\n"
                    + "الإصدار " + NafezApp.version(this) + "\n\n"
                    + "الخطوة: " + stepLabel);
        } catch (Throwable e) {
            android.util.Log.e("NAFEZ", "beacon " + stepLabel, e);
        }
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        registerBackIfNeeded();
        if (!SignatureCheck.ok(this)) {
            android.widget.TextView tv = new android.widget.TextView(this);
            tv.setText("النسخة دي مش موقعة بمفتاحنا، فمش هتشتغل. نزّل النسخة الأصلية من مكانها.");
            tv.setGravity(android.view.Gravity.CENTER);
            tv.setTextSize(18);
            tv.setPadding(48, 48, 48, 48);
            setContentView(tv);
            finish();
            return;
        }
        beacon("بداية الفتح");
        step("التحضير", new Runnable() { public void run() {
            prefs = getSharedPreferences("nafez", MODE_PRIVATE);
        } });
        beacon("التحضير");
        step("الشاشة", new Runnable() { public void run() {
            root = new FrameLayout(MainActivity.this);
            root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            root.setBackgroundColor(Color.WHITE);
            setContentView(root);
            getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(BG));
        } });
        if (root == null) {
            try {
                root = new FrameLayout(this);
                setContentView(root);
            } catch (Throwable ig) {
            }
        }
        try { getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN); } catch (Throwable ig) { }
        beacon("الشاشة");
        step("المصادر", new Runnable() { public void run() { loadSources(); } });
        step("فهرس البحث", new Runnable() { public void run() { startIndex(); } });
        step("الشاشة المطلوبة", new Runnable() { public void run() { handleIntentExtras(); } });
        beacon("المصادر");
        step("الإعدادات", new Runnable() { public void run() { loadConfig(); } });
        beacon("الإعدادات");
        if (!startupFails.isEmpty()) { showStartupFailure(); return; }
        try { Support.install(this, root); } catch (Throwable ig) { }
        try {
            UpdateCheck.ensureChannel(this);
            UpdateCheck.schedule(this);
            if (android.os.Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 4021);
            }
        } catch (Throwable ig) { }
        try { UpdateCheck.run(this); } catch (Throwable ig) { }
        try { if (getIntent() != null && getIntent().getBooleanExtra("open_update", false)) guardedCheck(); } catch (Throwable ig) { }
        try { FeedCheck.run(this); } catch (Throwable ig) { }
        openFromNotification(getIntent());
        openDrug(getIntent());
        beacon("شاشة البداية");
        step("شاشة البداية", new Runnable() { public void run() { showSplash(); } });
        beacon("الرئيسية");
        if (!startupFails.isEmpty()) { showStartupFailure(); return; }
        // the update gate never runs before the first frame
        if (!SKIP_UPDATE_ON_FIRST_FRAME) guardedCheck();
    }

    // ---------- startup failures are never silent ----------
    private final java.util.ArrayList<String> startupFails = new java.util.ArrayList<String>();

    private void step(String label, Runnable r) {
        try {
            if (FORCE_STARTUP_FAILURE && label.equals("الإعدادات"))
                throw new IllegalStateException("forced failure, screen test only");
            r.run();
        } catch (Throwable e) {
            android.util.Log.e("NAFEZ", "step " + label, e);
            java.io.StringWriter sw = new java.io.StringWriter();
            java.io.PrintWriter pw = new java.io.PrintWriter(sw);
            pw.println("[" + label + "]");
            e.printStackTrace(pw);
            pw.flush();
            startupFails.add(sw.toString());
        }
    }

    protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        // التطبيق شغال والكاميرا رجّعت نتيجة: لازم تفتح شاشة الدواء
        try { openDrug(intent); } catch (Throwable ig) { }
        try {
            setIntent(intent);
            if (intent != null && intent.getBooleanExtra("open_update", false)) guardedCheck();
            openFromNotification(intent);
        } catch (Throwable ig) { }
    }

    // a feed notification carries the site or product it is about; open it inside the app
    private int pendingDrugId = 0;

    private void openDrug(android.content.Intent it) {
        if (it == null) return;
        int id = it.getIntExtra("drug_id", 0);
        if (id <= 0) return;
        // الشاشة بتتفتح بعد شاشة البداية، وإلا السبلاش بيمسحها
        pendingDrugId = id;
        if (firstFrameDone) {
            pendingDrugId = 0;
            try { Pharmacy.showDrug(this, id); } catch (Throwable ig) { }
        }
    }

    private void openFromNotification(android.content.Intent it) {
        if (it == null) return;
        final String url = it.getStringExtra("open_url");
        if (url == null || url.length() == 0) return;
        final String name = it.getStringExtra("open_name");
        it.removeExtra("open_url");
        if (root == null) return;
        // after the splash, otherwise the splash swap wipes the browser we just opened
        root.postDelayed(new Runnable() { public void run() {
            try { openBrowser(url, name == null || name.length() == 0 ? "نفذ" : name); } catch (Throwable ig) { }
        } }, SPLASH_HOLD_MS + 1200L);
    }

    private void guardedCheck() {
        try {
            checkForUpdate();
        } catch (Throwable e) {
            android.util.Log.e("NAFEZ", "update check", e);
        }
    }

    // draws the shell no matter what: header, a body that says what failed, bottom bar
    private void showStartupFailure() {
        StringBuilder sb = new StringBuilder();
        StringBuilder labels = new StringBuilder();
        for (int i = 0; i < startupFails.size(); i++) {
            if (i > 0) labels.append(" + ");
            String f = startupFails.get(i);
            int nl = f.indexOf('\n');
            labels.append(nl > 0 ? f.substring(1, nl) : "خطوة");
            sb.append(f).append("\n");
        }
        final String trace = sb.toString();
        final String label = labels.toString();
        try {
            try { if (getActionBar() != null) getActionBar().hide(); } catch (Throwable ig) { }
            if (root == null) {
                root = new FrameLayout(this);
                setContentView(root);
            }
            root.removeAllViews();
            LinearLayout page = new LinearLayout(this);
            page.setOrientation(LinearLayout.VERTICAL);
            page.setBackgroundColor(BG);
            page.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.VERTICAL);
            head.setBackgroundColor(HERO_BG);
            head.setPadding(dp(16), dp(12), dp(16), dp(12));
            TextView brand = new TextView(this);
            brand.setText("نفذ");
            brand.setTextSize(20);
            brand.setTextColor(HERO_TX);
            head.addView(brand);
            TextView sub = new TextView(this);
            sub.setText("حصل خطأ في: " + label);
            sub.setTextSize(13);
            sub.setTextColor(0xFFFFE3E0);
            sub.setPadding(0, dp(6), 0, 0);
            head.addView(sub);
            page.addView(head, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            TextView msg = new TextView(this);
            msg.setText("خطوة «" + label + "» فشلت. النص تحت هو السبب — انسخه وابعته.");
            msg.setTextSize(13);
            msg.setTextColor(INK2);
            msg.setPadding(dp(16), dp(10), dp(16), dp(8));
            page.addView(msg, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            final TextView tv = new TextView(this);
            tv.setText(trace);
            tv.setTextSize(10);
            tv.setTextColor(0xFF111111);
            tv.setTextIsSelectable(true);
            tv.setBackgroundColor(0xFFF2F2F2);
            tv.setPadding(dp(10), dp(10), dp(10), dp(10));
            ScrollView sc = new ScrollView(this);
            sc.setMinimumHeight(dp(150));
            sc.addView(tv);
            page.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

            LinearLayout btns = new LinearLayout(this);
            btns.setOrientation(LinearLayout.HORIZONTAL);
            btns.setPadding(dp(12), dp(8), dp(12), dp(8));
            Button copy = new Button(this);
            copy.setText("انسخ النص");
            copy.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                try {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("nafez startup", trace));
                    android.widget.Toast.makeText(MainActivity.this, "اتنسخ", android.widget.Toast.LENGTH_SHORT).show();
                } catch (Throwable ig) {
                }
            } });
            btns.addView(copy, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Button retry = new Button(this);
            retry.setText("حاول تاني");
            retry.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                try { recreate(); } catch (Throwable ig) { }
            } });
            btns.addView(retry, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            page.addView(btns, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            LinearLayout barRow = new LinearLayout(this);
            barRow.setOrientation(LinearLayout.HORIZONTAL);
            barRow.setBackgroundColor(SURF);
            barRow.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            String[] tabs = {"الرئيسية", "المتاجر", "الفئات", "ما الجديد"};
            for (String t : tabs) {
                TextView tvw = new TextView(this);
                tvw.setText(t);
                tvw.setTextSize(11);
                tvw.setTextColor(MUT);
                tvw.setGravity(Gravity.CENTER);
                tvw.setPadding(0, dp(10), 0, dp(10));
                barRow.addView(tvw, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            page.addView(barRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            root.addView(page, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } catch (Throwable e) {
            android.util.Log.e("NAFEZ", "failure screen", e);
            try {
                TextView tv = new TextView(this);
                tv.setText("حصل خطأ في الفتح:\n" + trace);
                tv.setTextSize(11);
                tv.setTextIsSelectable(true);
                setContentView(tv);
            } catch (Throwable ig) {
            }
        }
    }

    private void loadConfig() {
        try {
            InputStream in = getAssets().open("tree.json");
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            JSONObject o = new JSONObject(new String(bo.toByteArray(), "UTF-8"));
            appName = o.optString("app_name", appName);
            tagline = o.optString("tagline", tagline);
            sections = o.optJSONArray("sections");
            if (sections == null) sections = new JSONArray();
            groups = o.optJSONArray("groups");
            if (groups == null) groups = new JSONArray();
        } catch (Exception e) {
            groups = new JSONArray();
        }
    }

    // ---------- update gate: version file, blocking gate, in-app download ----------
    private android.app.Dialog gateDlg;
    private boolean gateForced = false;
    private ProgressBar gateBar;
    private TextView gateStatus;
    private Button gateBtn, gateRetry;
    private final Handler gateH = new Handler(Looper.getMainLooper());
    final Handler handler = new Handler(Looper.getMainLooper());

    private int installedCode() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    private volatile boolean checking = false;
    private long lastCheckAt = 0;
    private int dismissedFor = -1;

    protected void onResume() {
        super.onResume();
        if (firstFrameDone || !SKIP_UPDATE_ON_FIRST_FRAME) checkForUpdate();
    }

    // set true once the splash has handed over to the home screen
    private volatile boolean firstFrameDone = false;

    // runs on every launch and every resume, on its own thread, never behind the store feed
    private void checkForUpdate() {
        long now = System.currentTimeMillis();
        if (checking || now - lastCheckAt < 8000) return;
        lastCheckAt = now;
        checking = true;
        new Thread(new Runnable() { public void run() {
            int latest = 0, min = 0;
            String url = "", notes = "", sha = "";
            long apkSize = 0;
            boolean ok = false;
            String body = null;
            for (int attempt = 0; attempt < 2 && body == null; attempt++) {
                try {
                    HttpURLConnection c = (HttpURLConnection) new URL(UPDATE_URL).openConnection();
                    c.setConnectTimeout(5000);
                    c.setReadTimeout(5000);
                    c.setRequestProperty("User-Agent", UA);
                    c.setInstanceFollowRedirects(true);
                    InputStream in = c.getInputStream();
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                    in.close();
                    body = new String(bo.toByteArray(), "UTF-8");
                } catch (Exception e) {
                    if (attempt == 0) {
                        try { Thread.sleep(350); } catch (Exception ig) { }
                    }
                }
            }
            try {
                String b = body;
                int a = b.indexOf('{'), z = b.lastIndexOf('}');
                if (a >= 0 && z > a) b = b.substring(a, z + 1);
                JSONObject o = new JSONObject(b);
                latest = o.optInt("latest_version_code", 0);
                min = o.optInt("minimum_supported_version_code", latest);
                url = o.optString("apk_url", "");
                notes = o.optString("notes", "");
                sha = o.optString("apk_sha256", "");
                apkSize = o.optLong("apk_size_bytes", 0);
                ok = latest > 0 && url.length() > 0;
            } catch (Exception e) {
                ok = false;
            }
            final int have = installedCode();
            if (ok) {
                // only remember a "you must update" answer. a clean answer is never cached,
                // so a new version shows up on the next launch even if we read it earlier
                if (min > have || latest > have) {
                    prefs.edit().putInt("up_latest", latest).putInt("up_min", min).putString("up_url", url)
                         .putString("up_sha", sha).putLong("up_size", apkSize).apply();
                } else {
                    prefs.edit().remove("up_latest").remove("up_min").remove("up_url")
                         .remove("up_sha").remove("up_size").apply();
                }
            } else {
                latest = prefs.getInt("up_latest", 0);
                min = prefs.getInt("up_min", 0);
                url = prefs.getString("up_url", "");
            }
            final int fLatest = latest, fMin = min;
            final String fUrl = url, fNotes = notes;
            runOnUiThread(new Runnable() { public void run() {
                checking = false;
                if (fLatest <= 0 || fUrl.length() == 0) return;
                if (have < fMin) showGate(fUrl, fNotes, true);
                else if (have < fLatest && dismissedFor != fLatest) showGate(fUrl, fNotes, false);
            }});
        }}).start();
    }

    private void showGate(final String url, String notes, final boolean forced) {
        if (gateDlg != null && gateDlg.isShowing()) {
            if (forced && !gateForced) {
                gateForced = true;
                gateDlg.setCancelable(false);
            }
            return;
        }
        gateForced = forced;
        final android.app.Dialog d = new android.app.Dialog(this,
                android.R.style.Theme_DeviceDefault_Light_NoActionBar_Fullscreen);
        d.setCancelable(!forced);
        d.setCanceledOnTouchOutside(false);
        ScrollView sc = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        box.setBackgroundColor(BG);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(D24), dp(D42), dp(D24), dp(D24));
        TextView logo = tv(appName, T_HERO, ACC);
        logo.setGravity(Gravity.CENTER);
        box.addView(logo, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView t = tv(upTitle, T_H2, INK2);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(D16), 0, 0);
        box.addView(t);
        TextView b = tv(upBody, T_SUB, MUT);
        b.setGravity(Gravity.CENTER);
        b.setPadding(0, dp(D10), 0, 0);
        box.addView(b);
        if (notes != null && notes.trim().length() > 0) {
            TextView nn = tv(notes, T_SMALL, INK2);
            nn.setGravity(Gravity.CENTER);
            nn.setBackground(card(SURF, RULE, R_CARD));
            nn.setPadding(dp(D12), dp(D12), dp(D12), dp(D12));
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            nlp.topMargin = dp(D16);
            box.addView(nn, nlp);
        }
        gateBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        gateBar.setMax(100);
        gateBar.setVisibility(View.GONE);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(D6));
        blp.topMargin = dp(D26);
        box.addView(gateBar, blp);
        gateStatus = tv("", T_SMALL, MUT);
        gateStatus.setGravity(Gravity.CENTER);
        gateStatus.setPadding(0, dp(D12), 0, 0);
        box.addView(gateStatus);
        gateBtn = new Button(this);
        gateBtn.setText(upBtn);
        gateBtn.setAllCaps(false);
        gateBtn.setTextSize(T_NAME);
        gateBtn.setBackground(card(BUTTON, 0, R_PILL));
        gateBtn.setTextColor(0xFFFFFFFF);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(D48));
        glp.topMargin = dp(D18);
        box.addView(gateBtn, glp);
        gateRetry = new Button(this);
        gateRetry.setText(upRetry);
        gateRetry.setAllCaps(false);
        gateRetry.setTextSize(T_NAME);
        gateRetry.setVisibility(View.GONE);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(D48));
        rlp.topMargin = dp(D10);
        box.addView(gateRetry, rlp);
        if (!forced) {
            TextView later = tv(upLater, T_SMALL, MUT);
            later.setGravity(Gravity.CENTER);
            later.setPadding(0, dp(D18), 0, 0);
            later.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { dismissedFor = installedCode() + 1; d.dismiss(); } });
            box.addView(later);
        }
        gateBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { beginUpdate(url); } });
        gateRetry.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { beginUpdate(url); } });
        sc.addView(box);
        d.setContentView(sc);
        gateDlg = d;
        d.show();
    }

    private boolean canInstall() {
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            try {
                return getPackageManager().canRequestPackageInstalls();
            } catch (Exception e) {
                return true;
            }
        }
        return true;
    }

    private void openInstallSettings() {
        try {
            startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            try {
                startActivity(new Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS));
            } catch (Exception e2) {
            }
        }
    }

    private void beginUpdate(final String url) {
        if (!canInstall()) {
            gateStatus.setText(upPerm);
            openInstallSettings();
            return;
        }
        startDownload(url);
    }

    private volatile boolean downloading = false;

    /** التحميل بقى جوه التطبيق: بنعرف كل بايت وصل، وبنقول السبب بالعربي لو وقف. */
    private void startDownload(final String url) {
        if (downloading) return;
        downloading = true;
        gateBar.setVisibility(View.VISIBLE);
        gateBar.setProgress(0);
        gateStatus.setText("بنحاول نتصل بالسيرفر…");
        dlLastT = 0; dlLastB = 0;
        gateRetry.setVisibility(View.GONE);
        gateBtn.setEnabled(false);
        new Thread(new Runnable() { public void run() {
            File got = null;
            String err = null;
            try {
                File dir = getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS);
                if (dir == null) dir = getFilesDir();
                if (!GithubRelease.allowedNow(MainActivity.this)) {
                    throw new Exception("التحديث بيستنى واي فاي — وصّل واي فاي وجرّب تاني");
                }
                try {
                    // الأساس: ملف الـAPK من صفحة الإصدار على GitHub (سيرفر ملفات عادي)
                    GithubRelease.Meta m = GithubRelease.latest(MainActivity.this);
                    got = GithubRelease.downloadApk(MainActivity.this, m, dir, progress);
                } catch (Throwable gh) {
                    android.util.Log.e("NAFEZ", "github download failed", gh);
                    if (url == null || url.length() == 0) throw gh;
                    // احتياطي: نفس الرابط اللي في ملف الإصدار، بنفس التحقق
                    got = plainDownload(url, dir);
                }
            } catch (Throwable e) {
                err = explainDownload(e);
                android.util.Log.e("NAFEZ", "download failed", e);
            }
            final File f = got;
            final String em = err;
            runOnUiThread(new Runnable() { public void run() {
                downloading = false;
                if (f != null) {
                    gateBar.setProgress(100);
                    gateStatus.setText(upDone);
                    installDownloaded();
                    return;
                }
                gateBar.setVisibility(View.GONE);
                gateStatus.setText(em == null ? upFail : em);
                gateBtn.setEnabled(true);
                gateRetry.setVisibility(View.VISIBLE);
            }});
        }}).start();
    }

    private long dlLastT = 0, dlLastB = 0;
    private final GithubRelease.Progress progress = new GithubRelease.Progress() {
        public void onProgress(final int percent, final long done, final long total) {
            long now = System.currentTimeMillis();
            String speed = "";
            if (dlLastT > 0 && now - dlLastT >= 500 && done > dlLastB) {
                double kb = (done - dlLastB) * 1000.0 / (now - dlLastT) / 1024.0;
                speed = " · " + String.format(java.util.Locale.US, "%.0f", kb) + " ك.ب/ث";
                dlLastT = now; dlLastB = done;
            } else if (dlLastT == 0) { dlLastT = now; dlLastB = done; }
            final String sp = speed;
            final String mb = String.format(java.util.Locale.US, "%.1f", done / 1048576.0)
                    + (total > 0 ? " من " + String.format(java.util.Locale.US, "%.1f", total / 1048576.0) : "") + " ميجا";
            runOnUiThread(new Runnable() { public void run() {
                if (percent >= 0) {
                    gateBar.setProgress(percent);
                    gateStatus.setText(upDl + " " + percent + "% · " + mb + sp);
                } else {
                    gateStatus.setText(upDl + " " + mb + sp);
                }
            }});
        }
    };

    /** تنزيل مباشر من رابط، بنفس التحقق: الحجم، بداية PK، والبصمة. */
    private File plainDownload(String url, File dir) throws Exception {
        File out = new File(dir, ApkProvider.APK_NAME);
        if (out.exists()) out.delete();
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(20000);
            c.setInstanceFollowRedirects(true);
            c.setRequestProperty("User-Agent", UA);
            int code = c.getResponseCode();
            if (code != 200) throw new Exception("السيرفر رد " + code);
            String ct = c.getContentType();
            if (ct != null && ct.toLowerCase().indexOf("text/html") >= 0) {
                throw new Exception("اللي وصل صفحة ويب مش ملف تحديث — يمكن النت ورا بوابة (شبكة شركة)");
            }
            long total = c.getContentLength();
            InputStream in = c.getInputStream();
            FileOutputStream fo = new FileOutputStream(out);
            byte[] b = new byte[65536];
            long done = 0;
            int last = -1, r;
            try {
                while ((r = in.read(b)) > 0) {
                    fo.write(b, 0, r);
                    done += r;
                    int pct = total > 0 ? (int) Math.min(100, (100 * done) / total) : -1;
                    if (pct != last) { last = pct; progress.onProgress(pct, done, total); }
                }
            } catch (java.io.IOException e) {
                throw new Exception("التنزيل وقف في النص: وصل " + done
                        + (total > 0 ? " من " + total : "") + " بايت");
            } finally {
                try { fo.close(); } catch (Throwable ig) { }
                try { in.close(); } catch (Throwable ig) { }
            }
            GithubRelease.verify(out, prefs.getLong("up_size", 0), prefs.getString("up_sha", ""));
            return out;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /** سبب الفشل بالعربي: نت مقطوع، سيرفر رافض، صفحة بدل ملف، أو وقف في النص. */
    private String explainDownload(Throwable e) {
        String m = e.getMessage() == null ? "" : e.getMessage();
        String cn = e.getClass().getSimpleName();
        if (m.indexOf("واي فاي") >= 0) return m;
        if (e instanceof java.net.UnknownHostException || e instanceof java.net.ConnectException
                || cn.indexOf("Connect") >= 0 || cn.indexOf("UnknownHost") >= 0) {
            return "مفيش اتصال بالنت — وصّل النت وجرّب تاني.";
        }
        if (e instanceof java.net.SocketTimeoutException || cn.indexOf("Timeout") >= 0) {
            return "التنزيل وقف: مفيش داتا وصلت من السيرفر. جرّب تاني، ولو نفس الحكاية جرّب شبكة تانية.";
        }
        if (m.indexOf("رد ") >= 0) return "السيرفر رفض التنزيل (" + m + "). جرّب تاني بعد شوية.";
        if (m.indexOf("صفحة") >= 0 || m.indexOf("مش ملف APK") >= 0) return m;
        if (m.indexOf("ناقص") >= 0 || m.indexOf("وقف") >= 0) return m + " — جرّب تاني.";
        return "مش قادر ينزّل التحديث" + (m.length() > 0 ? ": " + m : " (" + cn + ")") + " — جرّب تاني.";
    }

    private void installDownloaded() {
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(ApkProvider.apkUri(), "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(i);
        } catch (Exception e) {
            if (gateStatus != null) gateStatus.setText(upFail);
            if (gateRetry != null) gateRetry.setVisibility(View.VISIBLE);
            if (gateBtn != null) gateBtn.setEnabled(true);
        }
    }

    private void showSplash() {
        screen = SPLASH;
        bar(false);
        setTitle(appName);
        root.removeAllViews();
        web = null;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundColor(HERO_BG);
        LinearLayout logoWrap = new LinearLayout(this);
        logoWrap.setGravity(Gravity.CENTER);
        logoWrap.addView(logoMark(96, 96, HERO_TX), new LinearLayout.LayoutParams(dp(96), dp(96)));
        box.addView(logoWrap);
        // the Arabic wordmark under the N, in a bundled Arabic face
        TextView word = new TextView(this);
        word.setText("نفذ");
        word.setTextSize(44);
        word.setTextColor(HERO_TX);
        word.setGravity(Gravity.CENTER);
        try {
            android.graphics.Typeface tf = android.graphics.Typeface.createFromAsset(getAssets(), "fonts/Almarai-ExtraBold.ttf");
            word.setTypeface(tf);
        } catch (Throwable e) {
            android.util.Log.e("NAFEZ", "font", e);
        }
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wlp.topMargin = dp(D10);
        box.addView(word, wlp);
        TextView ver = new TextView(this);
        ver.setText("الإصدار " + NafezApp.version(this));
        ver.setTextSize(T_SMALL);
        ver.setTextColor(HERO_SUB);
        ver.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vlp.topMargin = dp(D6);
        box.addView(ver, vlp);
        root.addView(box, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            public void run() {
                firstFrameDone = true;
                // الفهرس بيتجهّز من أول فتحة للتطبيق، مش عند أول دخول للصيدلية —
                // عشان «بتتجهز» ماتظهرش كل مرة يفتح التطبيق بعد تحديث
                try { Pharmacy.start(MainActivity.this); } catch (Throwable ig) { }
                try {
                    if (screen == SPLASH) showHome();
                    if (pendingDrugId > 0) {
                        int id = pendingDrugId;
                        pendingDrugId = 0;
                        try { Pharmacy.showDrug(MainActivity.this, id); } catch (Throwable ig) { }
                        return;
                    }
                    if (pendingQuery != null || pendingCat >= 0) { applyPending(); return; }
                } catch (Throwable e) {
                    android.util.Log.e("NAFEZ", "home", e);
                    startupFails.clear();
                    java.io.StringWriter sw = new java.io.StringWriter();
                    java.io.PrintWriter pw = new java.io.PrintWriter(sw);
                    pw.println("[الرئيسية]");
                    e.printStackTrace(pw);
                    pw.flush();
                    startupFails.add(sw.toString());
                    showStartupFailure();
                    return;
                }
                guardedCheck();
            }
        }, SPLASH_HOLD_MS);
    }


    private View row(final JSONObject it) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(card(CARD, LINE, 16));
        row.setPadding(dp(16), dp(14), dp(16), dp(14));
        row.setClickable(true);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(it.optString("title", "قسم"));
        t.setTextSize(17);
        t.setTextColor(INK);
        texts.addView(t);
        String st = it.optString("subtitle", "");
        if (st.length() > 0) {
            TextView s = new TextView(this);
            s.setText(st);
            s.setTextSize(13);
            s.setTextColor(MUTED);
            s.setPadding(0, dp(4), 0, 0);
            texts.addView(s);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView arrow = new TextView(this);
        arrow.setText("‹");
        arrow.setTextSize(26);
        arrow.setTextColor(0xFF9AA1BC);
        row.addView(arrow);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        row.setLayoutParams(lp);
        row.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                openSection(it.optString("title", ""), it.optString("key", "laptop"), it.optJSONArray("collections"));
            }
        });
        return row;
    }

    private void openSection(String title, String key, JSONArray colls) {
        secTitle = title;
        secKey = key;
        secColls = colls;
        screen = LIST;
        bar(true);
        setTitle(title);
        products = new ArrayList<P>();
        fetchedAt = 0;
        root.removeAllViews();
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setBackgroundColor(BG);
        bannerView = new TextView(this);
        bannerView.setTextSize(12);
        bannerView.setTextColor(0xFF7A4B00);
        bannerView.setBackgroundColor(0xFFFFF3D6);
        bannerView.setPadding(dp(14), dp(7), dp(14), dp(7));
        bannerView.setVisibility(View.GONE);
        wrap.addView(bannerView);
        View frow = filterRow(secFilters, true);
        if (frow != null) wrap.addView(frow);
        wrap.addView(sortBar());
        FrameLayout body = new FrameLayout(this);
        listView = new ListView(this);
        listView.setDivider(null);
        listView.setBackgroundColor(BG);
        listView.setDivider(null);
        listView.setDividerHeight(0);
        listView.setPadding(dp(10), dp(8), dp(10), dp(10));
        listView.setClipToPadding(false);
        adapter = new ProductAdapter();
        listView.setAdapter(adapter);
        body.addView(listView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        emptyView = buildEmpty();
        emptyView.setVisibility(View.GONE);
        body.addView(emptyView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        listSpinner = new ProgressBar(this);
        body.addView(listSpinner, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        wrap.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(wrap, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        boolean had = loadCache();
        if (had) applySort();
        if (had) {
            listSpinner.setVisibility(View.GONE);
            adapter.notifyDataSetChanged();
            if (System.currentTimeMillis() - fetchedAt < STALE_MS) return;
        }
        refresh(colls);
    }

    private View buildEmpty() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundColor(Color.WHITE);
        box.setPadding(dp(24), dp(24), dp(24), dp(24));
        TextView t = new TextView(this);
        t.setTextSize(16);
        t.setTextColor(INK);
        t.setGravity(Gravity.CENTER);
        t.setId(1001);
        box.addView(t);
        TextView hint = new TextView(this);
        hint.setText("اتأكد إن فيه نت على الموبايل، وبعدين جرّب تاني.");
        hint.setId(1002);
        hint.setTextSize(14);
        hint.setTextColor(MUTED);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, dp(10), 0, dp(16));
        box.addView(hint);
        Button retry = new Button(this);
        retry.setText("إعادة المحاولة");
        retry.setAllCaps(false);
        retry.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                emptyView.setVisibility(View.GONE);
                listSpinner.setVisibility(View.VISIBLE);
                refresh(currentCollections());
            }
        });
        box.addView(retry);
        return box;
    }

    private JSONArray currentCollections() {
        return secColls;
    }

    private void refresh(final JSONArray colls) {
        if (refreshing) return;
        refreshing = true;
        if (products.isEmpty() && listSpinner != null) listSpinner.setVisibility(View.VISIBLE);
        new Thread(new Runnable() {
            public void run() {
                final ArrayList<P> out = new ArrayList<P>();
                final java.util.LinkedHashMap<String, ArrayList<P>> perColl = new java.util.LinkedHashMap<String, ArrayList<P>>();
                String err = null;
                try {
                    if (colls == null || colls.length() == 0) throw new Exception("no collections");
                    for (int ci = 0; ci < colls.length(); ci++) {
                        JSONObject c = colls.optJSONObject(ci);
                        if (c == null) continue;
                        String handle = c.optString("handle", "");
                        String label = c.optString("label", "");
                        if (handle.length() == 0) continue;
                        ArrayList<P> mine = new ArrayList<P>();
                        perColl.put(handle, mine);
                        int maxPages = "ahw".equals(srcId) ? MAX_PAGES : 2;
                        for (int page = 1; page <= maxPages; page++) {
                            JSONArray arr;
                            try { arr = fetchPage(productsUrl(handle, page)); }
                            catch (Exception fe) {
                                android.util.Log.e("NAFEZ", "page fail " + productsUrl(handle, page) + " " + fe);
                                if (mine.size() > 0) break; else throw fe;
                            }
                            if (arr == null || arr.length() == 0) break;
                            for (int i = 0; i < arr.length(); i++) {
                                P p = parseAny(arr.optJSONObject(i), label);
                                if (p != null) { out.add(p); mine.add(p); }
                            }
                            if (arr.length() < PAGE) break;
                            Thread.sleep(400);
                        }
                        Thread.sleep(250);
                    }
                    clampAbsurdPrices(perColl);
                    if (out.isEmpty()) err = "empty";
                    else if (looksShort(perColl)) err = "short response, kept the last good copy";
                } catch (Exception e) {
                    err = e.getClass().getSimpleName() + ": " + e.getMessage();
                }
                android.util.Log.e("NAFEZ", "refresh src=" + srcId + " n=" + out.size() + " err=" + err);
                final String error = err;
                final boolean ok = (out.size() > 0 && (error == null || "short".equals(err)));
                if (ok) { saveCache(out); recordChanges(perColl, colls); }
                runOnUiThread(new Runnable() {
                    public void run() {
                        refreshing = false;
                        if (listSpinner != null) listSpinner.setVisibility(View.GONE);
                        if (ok) {
                            products = out;
                            applySort();
                            fetchedAt = System.currentTimeMillis();
                            if (adapter != null) adapter.notifyDataSetChanged();
                            if (emptyView != null) emptyView.setVisibility(View.GONE);
                            if (bannerView != null) bannerView.setVisibility(View.GONE);
                        } else if (products.isEmpty()) {
                            showEmpty(error == null ? "empty" : error);
                        } else {
                            showBanner("بيانات محفوظة من " + when(fetchedAt) + " — مش قادر يحدّث دلوقتي");
                        }
                    }
                });
            }
        }).start();
    }

    // Some stores list a 1,650 EGP printer as 165,000 (a currency-unit mistake on
    // their side). Every price is compared with the median of its own category: if
    // it is more than 50x the median and dividing by 100 lands back inside the
    // category's normal range, it is a unit mistake and gets divided. Something
    // merely expensive (a 198,000 TV in a TV category) keeps its price, because
    // its own category median is high.
    private static void clampAbsurdPrices(java.util.LinkedHashMap<String, ArrayList<P>> perColl) {
        for (ArrayList<P> group : perColl.values()) {
            if (group.size() < 5) continue;
            ArrayList<Double> ps = new ArrayList<Double>();
            for (P p : group) if (p.price > 0) ps.add(p.price);
            if (ps.size() < 5) continue;
            java.util.Collections.sort(ps);
            double med = ps.get(ps.size() / 2);
            if (med <= 0) continue;
            for (P p : group) {
                if (p.price <= med * 50) continue;
                double fixed = p.price / 100.0;
                if (fixed >= med * 0.2 && fixed <= med * 5) {
                    android.util.Log.e("NAFEZ", "clamp " + p.name + " " + p.price + " -> " + fixed);
                    p.price = fixed;
                    if (p.was > 0) p.was = p.was / 100.0;
                }
            }
        }
    }

    private String basePrefix() {
        String b = srcBase;
        if (b.endsWith("/")) b = b.substring(0, b.length() - 1);
        if (srcLocale != null && srcLocale.length() > 0) b = b + "/" + srcLocale;
        return b;
    }

    private String productsUrl(String handle, int page) {
        if ("woo".equals(srcApi)) {
            return basePrefix() + "/wp-json/wc/store/products?category=" + enc(handle)
                    + "&per_page=100&page=" + page + "&orderby=date&order=desc";
        }
        return basePrefix() + "/collections/" + enc(handle)
                + "/products.json?limit=" + PAGE + "&page=" + page;
    }

    private P parseAny(JSONObject o, String label) {
        return "woo".equals(srcApi) ? parseWoo(o, label) : parse(o, label);
    }

    private P parseWoo(JSONObject o, String label) {
        if (o == null) return null;
        try {
            String name = plain(o.optString("name", "")).trim();
            if (name.length() == 0) return null;
            JSONObject pr = o.optJSONObject("prices");
            double price = 0, was = 0;
            if (pr != null) {
                int mu = pr.optInt("currency_minor_unit", 2);
                double div = 1.0;
                for (int k = 0; k < mu; k++) div *= 10.0;
                price = num(pr.optString("price", "0")) / div;
                was = num(pr.optString("regular_price", "0")) / div;
            }
            if (price <= 0) return null;
            P p = new P();
            p.name = name;
            p.model = o.optString("sku", "");
            p.cat = label;
            p.price = price;
            p.was = (was > price) ? was : 0;
            p.avail = o.optBoolean("is_in_stock", true);
            JSONArray imgs = o.optJSONArray("images");
            if (imgs != null && imgs.length() > 0) {
                JSONObject im = imgs.optJSONObject(0);
                if (im != null) p.img = im.optString("src", "");
            }
            p.url = o.optString("permalink", "");
            p.desc = plain(o.optString("short_description", ""));
            p.id = String.valueOf(o.optLong("id", 0));
            return p;
        } catch (Exception e) {
            return null;
        }
    }

    /** opens a screen straight from the launch intent: -e cat 4, or -e q "لابتوب" */
    private int pendingCat = -1;
    private String pendingQuery = null;

    private void handleIntentExtras() {
        try {
            if (getIntent() == null) { android.util.Log.e("NAFEZ", "intent null"); return; }
            android.util.Log.e("NAFEZ", "extras q=" + getIntent().getStringExtra("q") + " cat=" + getIntent().getIntExtra("cat", -1) + " screen=" + screen);
            String q = getIntent().getStringExtra("q");
            int c = getIntent().hasExtra("cat") ? getIntent().getIntExtra("cat", -1) : -1;
            if (q != null && q.trim().length() > 0) pendingQuery = q.trim();
            else if (c >= 0 && c < NafezIndex.CATS.length) pendingCat = c;
            else return;
            applyPending();
        } catch (Exception ignored) {}
    }

    /** opens the screen the launch intent asked for, once the index is there and the splash is gone */
    private void applyPending() {
        android.util.Log.e("NAFEZ", "applyPending idx=" + (idx != null) + " screen=" + screen + " q=" + pendingQuery + " cat=" + pendingCat);
        if (idx == null) return;
        if (screen == SPLASH) {
            new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                public void run() { applyPending(); }
            }, 3600);
            return;
        }
        if (pendingQuery != null) { String q = pendingQuery; pendingQuery = null; pendingCat = -1; openSearch(q); return; }
        if (pendingCat >= 0) { int c = pendingCat; pendingCat = -1; openCategory(c); }
    }

    private void loadSources() {
        try {
            InputStream in = getAssets().open("sources.json");
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            JSONArray a = new JSONObject(new String(bo.toByteArray(), "UTF-8")).optJSONArray("sources");
            sources = a == null ? new JSONArray() : a;
        } catch (Exception e) {
            sources = new JSONArray();
        }
    }

    private void loadTree(String asset) {
        try {
            InputStream in = getAssets().open(asset);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            JSONObject o = new JSONObject(new String(bo.toByteArray(), "UTF-8"));
            JSONArray sec = o.optJSONArray("sections");
            JSONArray grp = o.optJSONArray("groups");
            sections = sec == null ? new JSONArray() : sec;
            groups = grp == null ? new JSONArray() : grp;
        } catch (Exception e) {
            sections = new JSONArray();
            groups = new JSONArray();
        }
    }

    private JSONObject sourceById(String id) {
        for (int i = 0; i < sources.length(); i++) {
            JSONObject s = sources.optJSONObject(i);
            if (s != null && id.equals(s.optString("id"))) return s;
        }
        return null;
    }

    private void switchSource(String id) {
        JSONObject s = sourceById(id);
        if (s == null) return;
        srcId = id;
        if (prefs != null) prefs.edit().putString("last_store", id).apply();
        srcBase = s.optString("base", STORE_BASE);
        srcLocale = s.optString("locale", "");
        srcApi = s.optString("api", "shopify");
        loadTree(s.optString("tree", "tree.json"));
        products = new ArrayList<P>();
        secColls = new JSONArray();
        secFilters = new JSONArray();
        path.clear();
        listStack.clear();
    }

    private JSONArray fetchPage(String urlStr) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(urlStr).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(25000);
        c.setRequestProperty("User-Agent", UA);
        c.setRequestProperty("Accept", "application/json");
        try {
            int code = c.getResponseCode();
            if (code != 200) throw new Exception("HTTP " + code);
            InputStream in = c.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) {
                bo.write(buf, 0, n);
                if (bo.size() > 6 * 1024 * 1024) break;
            }
            in.close();
            String body = new String(bo.toByteArray(), "UTF-8");
            try {
                JSONObject o = new JSONObject(body);
                return o.optJSONArray("products");
            } catch (Exception e) {
                return new JSONArray(body);
            }
        } finally {
            c.disconnect();
        }
    }

    private P parse(JSONObject o, String label) {
        if (o == null) return null;
        try {
            String name = o.optString("title", "").trim();
            if (name.length() == 0) return null;
            JSONArray vs = o.optJSONArray("variants");
            if (vs == null || vs.length() == 0) return null;
            double best = -1, bestWas = 0;
            boolean bestAvail = false;
            String sku = "";
            for (int i = 0; i < vs.length(); i++) {
                JSONObject v = vs.optJSONObject(i);
                if (v == null) continue;
                double pr = num(v.optString("price", "0"));
                if (pr <= 0) continue;
                boolean av = v.optBoolean("available", false);
                if (best < 0 || (av && !bestAvail) || (av == bestAvail && pr < best)) {
                    best = pr;
                    bestWas = num(v.optString("compare_at_price", "0"));
                    bestAvail = av;
                    sku = v.optString("sku", "");
                    if (sku.length() == 0) sku = v.optString("title", "");
                }
            }
            if (best <= 0) return null;
            P p = new P();
            p.name = name;
            p.brand = o.optString("vendor", "");
            p.model = sku;
            p.cat = label;
            p.price = best;
            p.was = (bestWas > best) ? bestWas : 0;
            p.avail = bestAvail;
            p.updated = o.optString("updated_at", "");
            p.added = isoMillis(o.optString("published_at", ""));
            JSONArray imgs = o.optJSONArray("images");
            if (imgs != null && imgs.length() > 0) {
                JSONObject im = imgs.optJSONObject(0);
                if (im != null) p.img = im.optString("src", "");
            }
            p.url = basePrefix() + "/products/" + o.optString("handle", "");
            p.desc = plain(o.optString("body_html", ""));
            p.id = String.valueOf(o.optLong("id", 0));
            return p;
        } catch (Exception e) {
            return null;
        }
    }

    private static double num(String s) {
        try { return Double.parseDouble(s.trim()); } catch (Exception e) { return 0; }
    }

    private static String plain(String html) {
        if (html == null) return "";
        String t = html;
        t = t.replaceAll("(?is)<style[^>]*>.*?</style>", " ");
        t = t.replaceAll("(?is)<script[^>]*>.*?</script>", " ");
        t = t.replaceAll("(?is)<!--.*?-->", " ");
        t = t.replaceAll("(?is)<(br|/p|/div|/li|/tr|/h[1-6]|/td)[^>]*>", "\n");
        t = t.replaceAll("(?s)<[^>]*>", " ");
        t = t.replace("&nbsp;", " ").replace("&amp;", "&").replace("&quot;", "\"")
             .replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">");
        StringBuilder sb = new StringBuilder();
        for (String line : t.split("\n")) {
            String l = line.replaceAll("\\s+", " ").trim();
            if (l.length() == 0) continue;
            if (sb.length() > 0) sb.append("\n");
            sb.append(l);
        }
        String out = sb.toString();
        if (!out.matches("(?s).*[\\p{L}\\p{N}].*")) return "";
        if (out.length() > 700) out = out.substring(0, 700).trim() + "…";
        return out;
    }

    private File cacheFile() {
        return new File(getFilesDir(), "cat-" + (secKey.length() > 0 ? secKey : "all") + ".json");
    }

    private boolean loadCache() {
        try {
            File f = cacheFile();
            if (!f.exists()) return false;
            InputStream in = new java.io.FileInputStream(f);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            JSONObject o = new JSONObject(new String(bo.toByteArray(), "UTF-8"));
            fetchedAt = o.optLong("fetched_at", 0);
            JSONArray arr = o.optJSONArray("products");
            if (arr == null) return false;
            ArrayList<P> out = new ArrayList<P>();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject j = arr.optJSONObject(i);
                if (j == null) continue;
                P p = new P();
                p.id = j.optString("id");
                p.name = j.optString("name");
                p.brand = j.optString("brand");
                p.model = j.optString("model");
                p.desc = j.optString("desc");
                p.img = j.optString("img");
                p.url = j.optString("url");
                p.cat = j.optString("cat");
                p.updated = j.optString("updated");
                p.price = j.optDouble("price", 0);
                p.was = j.optDouble("was", 0);
                p.avail = j.optBoolean("avail", false);
                out.add(p);
            }
            products = out;
            return !out.isEmpty();
        } catch (Exception e) {
            return false;
        }
    }

    private void saveCache(ArrayList<P> list) {
        try {
            JSONArray arr = new JSONArray();
            for (int i = 0; i < list.size(); i++) {
                P p = list.get(i);
                JSONObject j = new JSONObject();
                j.put("id", p.id);
                j.put("name", p.name);
                j.put("brand", p.brand);
                j.put("model", p.model);
                j.put("desc", p.desc);
                j.put("img", p.img);
                j.put("url", p.url);
                j.put("cat", p.cat);
                j.put("updated", p.updated);
                j.put("price", p.price);
                j.put("was", p.was);
                j.put("avail", p.avail);
                arr.put(j);
            }
            JSONObject o = new JSONObject();
            o.put("fetched_at", System.currentTimeMillis());
            o.put("products", arr);
            FileOutputStream fo = new FileOutputStream(cacheFile());
            fo.write(o.toString().getBytes("UTF-8"));
            fo.close();
        } catch (Exception e) { }
    }

    // ============ what changed: one compact snapshot per collection, plus a small log ============
    // Snapshot = id, name, price, link only (about 150 bytes a product, no description or image).
    // The log = one round per refresh that actually found something, pruned to CHANGE_DAYS.

    private static String readAll(File f) throws Exception {
        InputStream in = new java.io.FileInputStream(f);
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return new String(bo.toByteArray(), "UTF-8");
    }

    private File snapFile(String handle) {
        String s = handle.replaceAll("[^A-Za-z0-9_-]", "_");
        if (s.length() > 40) s = s.substring(0, 40);
        return new File(getFilesDir(), "snap-" + s + "-" + Integer.toHexString(handle.hashCode()) + ".json");
    }

    private File changesFile() {
        return new File(getFilesDir(), "changes.json");
    }

    private JSONArray readSnapshot(String handle) {
        try {
            File f = snapFile(handle);
            if (!f.exists()) return null;
            return new JSONObject(readAll(f)).optJSONArray("items");
        } catch (Exception e) { return null; }
    }

    // a collection coming back with less than half of what it had is a bad response,
    // not "everything disappeared": keep the last good copy and say we could not refresh
    private boolean looksShort(java.util.LinkedHashMap<String, ArrayList<P>> perColl) {
        for (java.util.Map.Entry<String, ArrayList<P>> en : perColl.entrySet()) {
            JSONArray old = readSnapshot(en.getKey());
            if (old != null && old.length() >= 20 && en.getValue().size() * 2 < old.length()) return true;
        }
        return false;
    }

    private void writeSnapshot(String handle, ArrayList<P> list) {
        try {
            JSONArray arr = new JSONArray();
            for (int i = 0; i < list.size(); i++) {
                P p = list.get(i);
                JSONObject j = new JSONObject();
                j.put("id", p.id);
                j.put("n", p.name);
                j.put("p", p.price);
                j.put("u", p.url);
                arr.put(j);
            }
            JSONObject o = new JSONObject();
            o.put("t", System.currentTimeMillis());
            o.put("items", arr);
            FileOutputStream fo = new FileOutputStream(snapFile(handle));
            fo.write(o.toString().getBytes("UTF-8"));
            fo.close();
        } catch (Exception e) { }
    }

    private JSONArray readRounds() {
        try {
            File f = changesFile();
            if (!f.exists()) return new JSONArray();
            JSONArray a = new JSONObject(readAll(f)).optJSONArray("rounds");
            return a == null ? new JSONArray() : a;
        } catch (Exception e) { return new JSONArray(); }
    }

    private void recordChanges(java.util.LinkedHashMap<String, ArrayList<P>> perColl, JSONArray colls) {
        try {
            JSONArray rounds = readRounds();
            long now = System.currentTimeMillis();
            java.util.HashMap<String, String> labels = new java.util.HashMap<String, String>();
            if (colls != null) {
                for (int i = 0; i < colls.length(); i++) {
                    JSONObject c = colls.optJSONObject(i);
                    if (c != null) labels.put(c.optString("handle", ""), c.optString("label", ""));
                }
            }
            for (java.util.Map.Entry<String, ArrayList<P>> en : perColl.entrySet()) {
                String handle = en.getKey();
                ArrayList<P> fresh = en.getValue();
                JSONArray old = readSnapshot(handle);
                writeSnapshot(handle, fresh);
                if (old == null || old.length() == 0) continue; // first time here: nothing to compare
                JSONObject round = diffRound(handle, labels.get(handle), old, fresh, now);
                if (round != null) rounds.put(round);
            }
            JSONArray pruned = pruneRounds(rounds, now);
            JSONObject o = new JSONObject();
            o.put("rounds", pruned);
            FileOutputStream fo = new FileOutputStream(changesFile());
            fo.write(o.toString().getBytes("UTF-8"));
            fo.close();
        } catch (Exception e) { }
    }

    private JSONObject changeItem(String id, String name, double price, double was, String url) throws Exception {
        JSONObject j = new JSONObject();
        j.put("id", id);
        j.put("n", name == null ? "" : name);
        j.put("p", price);
        if (was > 0) j.put("o", was);
        j.put("u", url == null ? "" : url);
        return j;
    }

    private JSONObject diffRound(String handle, String label, JSONArray old, ArrayList<P> fresh, long t) {
        try {
            java.util.HashMap<String, JSONObject> before = new java.util.HashMap<String, JSONObject>();
            for (int i = 0; i < old.length(); i++) {
                JSONObject j = old.optJSONObject(i);
                if (j != null) before.put(j.optString("id", ""), j);
            }
            java.util.HashSet<String> seen = new java.util.HashSet<String>();
            JSONArray added = new JSONArray(), gone = new JSONArray(), moved = new JSONArray();
            for (int i = 0; i < fresh.size(); i++) {
                P p = fresh.get(i);
                if (p.id == null || p.id.length() == 0) continue;
                seen.add(p.id);
                JSONObject was = before.get(p.id);
                if (was == null) {
                    if (added.length() < CHANGE_PER_KIND) added.put(changeItem(p.id, p.name, p.price, 0, p.url));
                } else {
                    double oldPrice = was.optDouble("p", 0);
                    if (oldPrice > 0 && Math.abs(oldPrice - p.price) > 0.009) {
                        if (moved.length() < CHANGE_PER_KIND) moved.put(changeItem(p.id, p.name, p.price, oldPrice, p.url));
                    }
                }
            }
            for (java.util.Map.Entry<String, JSONObject> en : before.entrySet()) {
                if (seen.contains(en.getKey())) continue;
                JSONObject j = en.getValue();
                if (gone.length() < CHANGE_PER_KIND)
                    gone.put(changeItem(en.getKey(), j.optString("n", ""), j.optDouble("p", 0), 0, j.optString("u", "")));
            }
            if (added.length() == 0 && gone.length() == 0 && moved.length() == 0) return null;
            JSONObject r = new JSONObject();
            r.put("t", t);
            r.put("h", handle);
            r.put("l", label == null ? "" : label);
            if (added.length() > 0) r.put("n", added);
            if (gone.length() > 0) r.put("r", gone);
            if (moved.length() > 0) r.put("p", moved);
            return r;
        } catch (Exception e) { return null; }
    }

    private JSONArray pruneRounds(JSONArray rounds, long now) {
        JSONArray keep = new JSONArray();
        long cut = now - (long) CHANGE_DAYS * 24L * 3600L * 1000L;
        int from = rounds.length() > CHANGE_ROUNDS ? rounds.length() - CHANGE_ROUNDS : 0;
        for (int i = from; i < rounds.length(); i++) {
            JSONObject r = rounds.optJSONObject(i);
            if (r == null) continue;
            if (r.optLong("t", 0) < cut) continue;
            keep.put(r);
        }
        return keep;
    }

    // three lists, newest first, one entry per product per kind: 0 new, 1 gone, 2 price moved
    private JSONArray[] changeGroups() {
        JSONArray[] out = new JSONArray[] { new JSONArray(), new JSONArray(), new JSONArray() };
        JSONArray rounds = readRounds();
        long cut = System.currentTimeMillis() - (long) CHANGE_DAYS * 24L * 3600L * 1000L;
        java.util.HashSet<String> s0 = new java.util.HashSet<String>();
        java.util.HashSet<String> s1 = new java.util.HashSet<String>();
        java.util.HashSet<String> s2 = new java.util.HashSet<String>();
        for (int i = rounds.length() - 1; i >= 0; i--) {
            JSONObject r = rounds.optJSONObject(i);
            if (r == null || r.optLong("t", 0) < cut) continue;
            collect(r.optJSONArray("n"), r, out[0], s0);
            collect(r.optJSONArray("r"), r, out[1], s1);
            collect(r.optJSONArray("p"), r, out[2], s2);
        }
        return out;
    }

    private void collect(JSONArray src, JSONObject round, JSONArray dst, java.util.HashSet<String> seen) {
        if (src == null) return;
        for (int i = 0; i < src.length(); i++) {
            JSONObject j = src.optJSONObject(i);
            if (j == null) continue;
            String id = j.optString("id", "");
            if (id.length() == 0 || seen.contains(id)) continue;
            seen.add(id);
            try {
                JSONObject c = new JSONObject(j.toString());
                c.put("l", round.optString("l", ""));
                c.put("t", round.optLong("t", 0));
                dst.put(c);
            } catch (Exception e) { }
        }
    }

    private View changeStrip() {
        JSONArray[] g = changeGroups();
        int n = g[0].length(), r = g[1].length(), p = g[2].length();
        if (n + r + p == 0) return null;
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        c.setBackground(card(SURF, RULE, R_CARD));
        c.setPadding(dp(D16), dp(D14), dp(D16), dp(D14));
        c.setClickable(true);
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(tv("ما الجديد", T_TITLE, INK2), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(tv("‹", 24, MUT));
        c.addView(top);
        StringBuilder sb = new StringBuilder();
        if (n > 0) sb.append(n).append(" جديد");
        if (r > 0) { if (sb.length() > 0) sb.append(" · "); sb.append(r).append(" خلص أو اتشال"); }
        if (p > 0) { if (sb.length() > 0) sb.append(" · "); sb.append(p).append(" سعر اتغير"); }
        TextView sub = tv(sb.toString(), T_SMALL, MUT);
        sub.setPadding(0, dp(D6), 0, 0);
        c.addView(sub);
        TextView hint = tv("مقارنة بآخر نسخة محفوظة — آخر " + CHANGE_DAYS + " يوم", T_TINY, MUT);
        hint.setPadding(0, dp(D4), 0, 0);
        c.addView(hint);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(D12);
        c.setLayoutParams(lp);
        c.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showChanges(); }
        });
        return c;
    }

    private void showChanges() {
        screen = CHANGES;
        bar(true);
        setTitle("ما الجديد");
        root.removeAllViews();
        web = null;
        ScrollView sc = page();
        LinearLayout col = (LinearLayout) sc.getChildAt(0);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        body.setPadding(dp(D18), dp(D22), dp(D18), dp(D24));
        body.addView(tv("ما الجديد", T_H2, INK2));
        TextView sub = tv("آخر " + CHANGE_DAYS + " يوم، مقارنة بآخر نسخة محفوظة من كل قسم.", T_SMALL, MUT);
        sub.setPadding(0, dp(D6), 0, dp(D16));
        body.addView(sub);
        JSONArray[] g = changeGroups();
        if (g[0].length() + g[1].length() + g[2].length() == 0) {
            TextView none = tv("مفيش تغييرات في الفترة دي. هنعدّي على كل قسم أول ما يفتح ويتحدّث، ونقارن بالنسخة اللي قبله.", T_SMALL, MUT);
            body.addView(none);
        } else {
            changeGroup(body, "سعر اتغير", g[2], 2);
            changeGroup(body, "جديد في المتجر", g[0], 0);
            changeGroup(body, "خلص أو اتشال", g[1], 1);
        }
        col.addView(body);
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(BG);
        outer.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        outer.addView(bottomBar(3));
        root.addView(outer, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void changeGroup(LinearLayout body, String title, JSONArray items, int kind) {
        if (items.length() == 0) return;
        TextView h = tv(title + " · " + items.length(), T_TITLE, kind == 1 ? BAD : INK2);
        h.setPadding(dp(D4), dp(D18), dp(D4), dp(D10));
        body.addView(h);
        for (int i = 0; i < items.length(); i++) {
            JSONObject it = items.optJSONObject(i);
            if (it != null) body.addView(changeCard(it, kind));
        }
    }

    private View changeCard(final JSONObject it, int kind) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        c.setBackground(card(SURF, RULE, R_CARD));
        c.setPadding(dp(D16), dp(D14), dp(D16), dp(D14));
        TextView name = tv(it.optString("n", "منتج"), T_NAME, INK2);
        name.setMaxLines(2);
        c.addView(name);
        String l = it.optString("l", "");
        if (l.length() > 0) {
            TextView cat = tv(l, T_META, MUT);
            cat.setPadding(0, dp(D4), 0, 0);
            c.addView(cat);
        }
        double p = it.optDouble("p", 0), o = it.optDouble("o", 0);
        LinearLayout line = new LinearLayout(this);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPadding(0, dp(D6), 0, 0);
        if (kind == 2 && o > 0) {
            TextView was = tv(money(o), T_SMALL, MUT);
            was.setPaintFlags(was.getPaintFlags() | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
            line.addView(was);
            TextView arrow = tv("  ←  ", T_SMALL, MUT);
            line.addView(arrow);
        }
        String label = kind == 1 ? (p > 0 ? "آخر سعر " + money(p) : "آخر سعر مش معروف") : money(p);
        line.addView(tv(label, T_PRICE, kind == 1 ? MUT : PRICE));
        c.addView(line);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(D10);
        c.setLayoutParams(lp);
        final String url = it.optString("u", "");
        if (url.length() > 0) {
            c.setClickable(true);
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { openWeb(url); }
            });
        }
        return c;
    }

    private void showBanner(String s) {
        if (bannerView == null) return;
        bannerView.setText(s);
        bannerView.setVisibility(View.VISIBLE);
    }

    private void showEmpty(String err) {
        if (emptyView == null) return;
        TextView t = (TextView) emptyView.findViewById(1001);
        if (t != null) t.setText("empty".equals(err) ? "مفيش منتجات في القسم ده دلوقتي" : "مش قادر يجيب المنتجات دلوقتي");
        TextView hint = (TextView) emptyView.findViewById(1002);
        if (hint != null) hint.setText("empty".equals(err)
            ? "القسم ده فاضي على المتجر نفسه، وبيتحدّث لوحده لما ينزل فيه منتجات."
            : "اتأكد إن فيه نت على الموبايل، وبعدين جرّب تاني.");
        emptyView.setVisibility(View.VISIBLE);
        if (err != null) android.util.Log.i("NAFEZ", "fetch failed: " + err);
    }

    private String when(long ms) {
        if (ms <= 0) return "—";
        return new SimpleDateFormat("d MMM yyyy، h:mm a", new Locale("ar", "EG")).format(new Date(ms));
    }

    private String money(double v) {
        return String.format(Locale.US, "%,.0f", v) + " ج.م";
    }

    private class ProductAdapter extends BaseAdapter {
        public int getCount() { return (products.size() + 1) / 2; }
        public Object getItem(int i) { return products.get(i); }
        public long getItemId(int i) { return i; }

        public View getView(final int i, View convert, ViewGroup parent) {
            return pairRow(i);
        }

    }

    // two cards a row, like noon on a phone
    private View pairRow(int row) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int a = row * 2, b = a + 1;
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp1.setMarginEnd(dp(D5));
        r.addView(noonCard(products.get(a)), lp1);
        if (b < products.size()) {
            LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp2.setMarginStart(dp(D5));
            r.addView(noonCard(products.get(b)), lp2);
        } else {
            r.addView(new View(this), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = dp(D10);
        r.setLayoutParams(rlp);
        return r;
    }

    private String discLabel(P p) {
        int pct = (int) Math.round((p.was - p.price) * 100.0 / p.was);
        return "خصم " + pct + "%";
    }

    // only what the store actually sends: image, name, price, real old price, availability
    private View noonCard(final P p) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        c.setBackground(card(SURF, 0, R_CARD));
        c.setClickable(true);
        FrameLayout box = new FrameLayout(this);
        box.setBackgroundColor(IMG_BG);
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setPadding(dp(D6), dp(D6), dp(D6), dp(D6));
        box.addView(iv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (p.was > p.price) {
            TextView d = tv(discLabel(p), T_TINY, Color.WHITE);
            d.setBackground(card(SALE, 0, R_PILL));
            d.setPadding(dp(D6), dp(D2), dp(D6), dp(D2));
            FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
            dlp.topMargin = dp(D6);
            dlp.setMarginStart(dp(D6));
            box.addView(d, dlp);
        }
        c.addView(box, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(150)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        col.setPadding(dp(D10), dp(D9), dp(D10), dp(D11));
        TextView name = tv(p.name, T_SMALL, INK2);
        name.setMaxLines(2);
        name.setMinLines(2);
        col.addView(name);
        LinearLayout priceRow = new LinearLayout(this);
        priceRow.setOrientation(LinearLayout.HORIZONTAL);
        priceRow.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        priceRow.setGravity(Gravity.CENTER_VERTICAL);
        priceRow.setPadding(0, dp(D6), 0, 0);
        priceRow.addView(tv(money(p.price), 15, PRICE));
        if (p.was > p.price) {
            TextView w = tv(money(p.was), T_TINY, MUT);
            w.setPaintFlags(w.getPaintFlags() | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
            w.setPadding(dp(D6), 0, 0, 0);
            priceRow.addView(w);
        }
        col.addView(priceRow);
        if (p.store != null && p.store.length() > 0) {
            TextView st = tv(p.store, T_TINY, ACC);
            st.setSingleLine(true);
            st.setEllipsize(android.text.TextUtils.TruncateAt.END);
            st.setPadding(0, dp(D4), 0, 0);
            col.addView(st);
        }
        TextView stock = tv(p.avail ? "متاح" : "مش متاح", T_TINY, p.avail ? STOCK : BAD);
        stock.setPadding(0, dp(D4), 0, 0);
        col.addView(stock);
        c.addView(col);
        c.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showDetail(p); }
        });
        loadImage(p.img, iv, 300);
        return c;
    }

    /** decode at the size the card shows, never at the full photo size */
    private static Bitmap decodeSmall(String path, int want) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, o);
            o.inSampleSize = sampleFor(o.outWidth, o.outHeight, want);
            o.inJustDecodeBounds = false;
            return BitmapFactory.decodeFile(path, o);
        } catch (Throwable t) { return null; }
    }
    private static Bitmap decodeSmall(byte[] data, int want) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, o);
            o.inSampleSize = sampleFor(o.outWidth, o.outHeight, want);
            o.inJustDecodeBounds = false;
            return BitmapFactory.decodeByteArray(data, 0, data.length, o);
        } catch (Throwable t) { return null; }
    }
    private static int sampleFor(int w, int h, int want) {
        int s = 1;
        if (want <= 0) return 1;
        while (w / s > want * 2 && h / s > want * 2) s *= 2;
        return s;
    }

    private void loadImage(String url, final ImageView target, int width) {
        if (url == null || url.length() == 0) { target.setImageDrawable(null); target.setTag(""); return; }
        final String key = url + "#" + width;
        target.setTag(key);
        Bitmap b = memCache.get(key);
        if (b != null) { target.setImageBitmap(b); return; }
        target.setImageDrawable(null);
        final int w = width;
        pool.execute(new Runnable() {
            public void run() {
                Bitmap bmp = null;
                try {
                    File f = new File(getCacheDir(), "i" + Integer.toHexString(key.hashCode()));
                    if (f.exists() && f.length() > 0) bmp = decodeSmall(f.getAbsolutePath(), w);
                    if (bmp == null) {
                        String u = key.substring(0, key.lastIndexOf('#'));
                        String full = u + (u.indexOf('?') >= 0 ? "&" : "?") + "width=" + w;
                        HttpURLConnection c = (HttpURLConnection) new URL(full).openConnection();
                        c.setConnectTimeout(15000);
                        c.setReadTimeout(25000);
                        c.setRequestProperty("User-Agent", UA);
                        if (c.getResponseCode() == 200) {
                            InputStream in = c.getInputStream();
                            ByteArrayOutputStream bo = new ByteArrayOutputStream();
                            byte[] buf = new byte[16384];
                            int n;
                            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                            in.close();
                            byte[] data = bo.toByteArray();
                            bmp = decodeSmall(data, w);
                            if (bmp != null) {
                                FileOutputStream fo = new FileOutputStream(f);
                                fo.write(data);
                                fo.close();
                            }
                        }
                        c.disconnect();
                    }
                } catch (Exception e) { bmp = null; }
                final Bitmap fb = bmp;
                if (fb == null) return;
                memCache.put(key, fb);
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (key.equals(target.getTag())) target.setImageBitmap(fb);
                    }
                });
            }
        });
    }

    private P lastShown = null;

    private String lastQuery = "";
    private int detailFrom = 0;   // 1 = a category or search list, 2 = a store section




    private void showDetail(P p) {
        showDetailFrom(p, screen);
    }

    /** the origin is recorded explicitly from the screen that opens the product, never inferred later */
    private void showDetailFrom(P p, int from) {
        lastShown = p;
        detailFrom = from == SEARCH ? 1 : (from == LIST ? 2 : 0);
        screen = DETAIL;
        bar(true);
        setTitle(p.cat != null && p.cat.length() > 0 ? p.cat : appName);
        root.removeAllViews();
        web = null;

        ScrollView sc = new ScrollView(this);
        sc.setBackgroundColor(BG);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        FrameLayout plate = new FrameLayout(this);
        plate.setBackgroundColor(IMG_BG);
        plate.setClipChildren(true);
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setAdjustViewBounds(false);
        iv.setPadding(dp(D8), dp(D8), dp(D8), dp(D8));
        plate.addView(iv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        col.addView(plate, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(D250)));
        loadImage(p.img, iv, 800);

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        body.setPadding(dp(D18), dp(D16), dp(D18), dp(D24));

        TextView name = new TextView(this);
        name.setText(p.name);
        name.setTextSize(T_H2);
        name.setTextColor(INK2);
        body.addView(name);

        String meta = p.brand == null ? "" : p.brand;
        if (p.model != null && p.model.length() > 0) meta = (meta.length() > 0 ? meta + " • " : "") + "موديل " + p.model;
        TextView mv = new TextView(this);
        mv.setText(meta);
        mv.setTextSize(T_SUB);
        mv.setTextColor(MUT);
        mv.setPadding(0, dp(D6), 0, dp(D10));
        body.addView(mv);

        TextView price = new TextView(this);
        price.setText(money(p.price));
        price.setTextSize(T_DETAIL_PRICE);
        price.setTextColor(PRICE);
        body.addView(price);
        if (p.was > p.price) {
            LinearLayout old = new LinearLayout(this);
            old.setOrientation(LinearLayout.HORIZONTAL);
            old.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            old.setGravity(Gravity.CENTER_VERTICAL);
            old.setPadding(0, dp(D4), 0, 0);
            TextView w = tv(money(p.was), T_SMALL, MUT);
            w.setPaintFlags(w.getPaintFlags() | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
            old.addView(w);
            TextView d = tv(discLabel(p), T_TINY, Color.WHITE);
            d.setBackground(card(SALE, 0, R_PILL));
            d.setPadding(dp(D6), dp(D2), dp(D6), dp(D2));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dlp.setMarginStart(dp(D8));
            old.addView(d, dlp);
            body.addView(old);
        }

        TextView stock = new TextView(this);
        stock.setText(p.avail ? "متاح في المتجر" : "مش متاح دلوقتي");
        stock.setTextSize(T_SUB);
        stock.setTextColor(p.avail ? PRICE : BAD);
        stock.setPadding(0, dp(D4), 0, dp(D14));
        body.addView(stock);

        // share sits right here, above the description, so it is one tap without scrolling
        TextView shareTop = tv("شارك المنتج", T_SMALL, ACC);
        shareTop.setGravity(Gravity.CENTER);
        shareTop.setBackground(card(SURF, ACC, R_PILL));
        shareTop.setPadding(dp(D16), dp(D9), dp(D16), dp(D9));
        shareTop.setClickable(true);
        shareTop.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { shareProduct(lastShown); }
        });
        LinearLayout shareRow = new LinearLayout(this);
        shareRow.setOrientation(LinearLayout.HORIZONTAL);
        shareRow.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        shareRow.setPadding(0, 0, 0, dp(D14));
        shareRow.addView(shareTop, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        body.addView(shareRow);

        String prose = plain(p.desc);
        if (prose.length() > 0) {
            TextView d = new TextView(this);
            d.setText(prose);
            d.setTextSize(14);
            d.setTextColor(INK2);
            d.setLineSpacing(dp(D4), 1f);
            body.addView(d);
        }

        TextView upd = new TextView(this);
        upd.setText("الأسعار من صفحة المتجر وبتتغير. آخر تحديث للبيانات: " + when(fetchedAt));
        upd.setTextSize(T_SMALL);
        upd.setTextColor(MUT);
        upd.setPadding(0, dp(D16), 0, dp(D10));
        body.addView(upd);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        Button open = new Button(this);
        open.setText("افتح صفحة المتجر");
        open.setAllCaps(false);
        open.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openWeb(lastShown.url); }
        });
        actions.addView(open, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button share = new Button(this);
        share.setText("شارك");
        share.setAllCaps(false);
        share.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { shareProduct(lastShown); }
        });
        LinearLayout.LayoutParams shp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        shp.setMarginStart(dp(D10));
        actions.addView(share, shp);
        body.addView(actions);

        col.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        sc.addView(col);
        root.addView(sc, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    // share through Android's own sheet: plain text, no SDK, no permissions
    private void shareProduct(P p) {
        if (p == null) return;
        String text = p.name + "\n" + money(p.price) + "\n" + p.url;
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT, p.name);
        send.putExtra(Intent.EXTRA_TEXT, text);
        try {
            if (send.resolveActivity(getPackageManager()) == null) {
                Toast.makeText(this, "مفيش تطبيق على الموبايل بيقدر يشارك", Toast.LENGTH_LONG).show();
                return;
            }
            startActivity(Intent.createChooser(send, "شارك المنتج"));
        } catch (Exception e) {
            Toast.makeText(this, "مش قادر يفتح المشاركة دلوقتي", Toast.LENGTH_LONG).show();
        }
    }


    // real search against the store's own predictive endpoint
    private void openSearch(final String q) {
        lastQuery = q == null ? "" : q;
        openCat = -1;
        screen = SEARCH;
        bar(true);
        setTitle("نتائج البحث");
        root.removeAllViews();
        web = null;
        listStack.clear();
        secKey = "search";
        secFilters = new JSONArray();
        products = new ArrayList<P>();
        adapter = new ProductAdapter();
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setBackgroundColor(BG);
        final TextView note = tv("بيدور على «" + q + "»", T_SMALL, MUT);
        note.setGravity(Gravity.CENTER);
        note.setPadding(dp(D12), dp(D10), dp(D12), dp(D6));
        wrap.addView(note);
        final TextView webNote = tv("فيه كذا متجر كمان بيفتح جوه التطبيق ومش داخل في البحث — دوس هنا تشوفهم", T_TINY, ACC);
        webNote.setPadding(dp(D12), dp(D8), dp(D12), dp(D8));
        webNote.setBackground(card(0xFFFFF0F4, RULE, R_CARD));
        webNote.setVisibility(View.GONE);
        webNote.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showSources(); }
        });
        wrap.addView(webNote);
        final ListView lv = new ListView(this);
        lv.setDivider(null);
        lv.setDividerHeight(0);
        lv.setBackgroundColor(BG);
        lv.setPadding(dp(10), dp(8), dp(10), dp(10));
        lv.setClipToPadding(false);
        lv.setAdapter(adapter);
        listView = lv;
        listSpinner = null;
        emptyView = null;
        bannerView = null;
        wrap.addView(lv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(wrap, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        final BinIndex use = idx;
        if (use == null) {
            startIndex();
            note.setText("ثانية واحدة…");
            return;
        }
        new Thread(new Runnable() {
            public void run() {
                long t0 = System.currentTimeMillis();
                final List<BinIndex.Hit> hits = use.search(q, 200);
                final long ms = System.currentTimeMillis() - t0;
                final ArrayList<P> out = new ArrayList<P>();
                for (BinIndex.Hit h : hits) {
                    P p = new P();
                    p.name = h.doc.name;
                    p.price = h.doc.price;
                    p.img = h.doc.img;
                    p.url = h.doc.url;
                    p.cat = h.doc.section;
                    p.store = storeName(h.doc.store);
                    p.avail = h.doc.price > 0;
                    out.add(p);
                }
                runOnUiThread(new Runnable() {
                    public void run() {
                        products = out;
                        if (adapter != null) adapter.notifyDataSetChanged();
                        note.setText(out.isEmpty()
                                ? "مفيش نتايج لـ«" + q + "»"
                                : out.size() + " نتيجة في " + ms + " مللي ثانية"
                                  + (idx == null || idx.lastTimings.isEmpty() ? "" : " · " + idx.lastTimings));
                        webNote.setVisibility(View.VISIBLE);
                    }
                });
            }
        }).start();
    }


    private P parseSuggest(JSONObject o) {
        if (o == null) return null;
        try {
            String t = o.optString("title", "").trim();
            if (t.length() == 0) return null;
            P p = new P();
            p.name = t;
            p.brand = o.optString("vendor", "");
            p.price = num(o.optString("price", "0"));
            if (p.price <= 0) return null;
            double was = num(o.optString("compare_at_price_min", "0"));
            p.was = was > p.price ? was : 0;
            p.avail = o.optBoolean("available", false);
            p.img = o.optString("image", "");
            String rel = o.optString("url", "");
            p.url = rel.startsWith("http") ? rel : srcBase + rel;
            p.id = String.valueOf(o.optLong("id", 0));
            p.cat = "";
            return p;
        } catch (Exception e) { return null; }
    }

    private JSONObject fetchObject(String urlStr) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(urlStr).openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(25000);
            c.setRequestProperty("User-Agent", UA);
            c.setRequestProperty("Accept", "application/json");
            if (c.getResponseCode() != 200) return null;
            InputStream in = c.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            return new JSONObject(new String(bo.toByteArray(), "UTF-8"));
        } catch (Exception e) { return null; }
    }

    void openWeb(String url) {
        screen = WEB;
        bar(true);
        root.removeAllViews();
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setSupportMultipleWindows(false);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        web.setWebViewClient(new WebViewClient() {
            public boolean shouldOverrideUrlLoading(WebView v, String u) { return route(u); }
            public boolean shouldOverrideUrlLoading(WebView v, android.webkit.WebResourceRequest r) { return route(r.getUrl().toString()); }
        });
        web.setWebChromeClient(new WebChromeClient());
        root.addView(web, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        web.loadUrl(url);
    }

    private boolean route(String u) {
        if (u == null) return false;
        Uri uri = Uri.parse(u);
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
        if (!scheme.equals("http") && !scheme.equals("https")) {
            try { startActivity(new Intent(Intent.ACTION_VIEW, uri)); } catch (Exception e) { }
            return true;
        }
        return false;
    }

    public boolean onCreateOptionsMenu(Menu m) {
        m.add(0, 1, 0, "تحديث").setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
        m.add(0, 2, 1, "الرئيسية");
        m.add(0, 3, 2, "مشاركة").setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        return true;
    }

    public boolean onPrepareOptionsMenu(Menu m) {
        if (m.findItem(1) != null) m.findItem(1).setVisible(screen == LIST);
        if (m.findItem(2) != null) m.findItem(2).setVisible(screen != HOME && screen != SPLASH);
        if (m.findItem(3) != null) m.findItem(3).setVisible(screen == DETAIL);
        return true;
    }

    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) { onBackPressed(); return true; }
        if (item.getItemId() == 1) {
            if (screen == LIST && listSpinner != null) {
                listSpinner.setVisibility(View.VISIBLE);
                refresh(currentCollections());
            }
            return true;
        }
        if (item.getItemId() == 3) { shareProduct(lastShown); return true; }
        if (item.getItemId() == 2) { showHome(); return true; }
        return super.onOptionsItemSelected(item);
    }

    public void onBackPressed() {
        if (!handleBack()) super.onBackPressed();
    }

    /**
     * زرار الرجوع: true = اتعاملنا معاه جوه التطبيق، false = اطلع بره.
     *
     * القاعدة اللي الكود بيمشي عليها: مفيش شاشة بتخرج من التطبيق غير الرئيسية.
     * أي شاشة تانية بترجع خطوة واحدة لفوق، وأي شاشة مش معروفة (رقم غلط، أو شاشة
     * اتفتحت من غير ما تسجل نفسها) بترجع للرئيسية — مش بتقفل التطبيق.
     */
    boolean handleBack() {
        try {
            android.util.Log.e("NAFEZ", "back screen=" + screen);
            if (screen == BROWSER) {
                if (web != null && web.canGoBack()) { web.goBack(); return true; }
                if (web != null) { web.stopLoading(); web.destroy(); web = null; }
                showSources();
                return true;
            }
            if (screen == SOURCES) { showHome(); return true; }
            if (screen == WEB) { if (lastShown != null) showDetail(lastShown); else showHome(); return true; }
            if (screen == CHANGES || screen == CATS) { showHome(); return true; }
            if (screen == DETAIL) {
                if (detailFrom == 1) {                       // came from a category or the search results
                    if (lastQuery.length() > 0) openSearch(lastQuery); else openCategory(openCat);
                    detailFrom = 0;
                    return true;
                }
                detailFrom = 0;
                openSection(secTitle, secKey, currentCollections());
                return true;
            }
            // a category or search screen pops back to the home screen, never out of the app
            if (screen == SEARCH) { showHome(); return true; }
            if (screen == LIST) {
                if (!listStack.isEmpty()) {
                    ListState s = listStack.remove(listStack.size() - 1);
                    secFilters = s.filters;
                    openSection(s.title, s.key, s.colls);
                    return true;
                }
                if (!path.isEmpty()) path.remove(path.size() - 1);
                if (!path.isEmpty()) showSubs(); else showHome();
                return true;
            }
            if (screen == SUBS) {
                if (!path.isEmpty()) path.remove(path.size() - 1);
                if (!path.isEmpty()) showSubs(); else showHome();
                return true;
            }
            // الدواء: لو جاي من نتايج البحث، الرجوع بيرجّعه للبحث بنفس النص
            if (screen == SCR_PHARMACY_DRUG && Pharmacy.drugFrom == 1) {
                Pharmacy.backToSearch(this);
                return true;
            }
            if (screen == SCR_PHARMACY_SEARCH || screen == SCR_PHARMACY_DRUG) {
                Pharmacy.showHome(this);
                return true;
            }
            if (screen == SCR_PHARMACY) { showHome(); return true; }
            if (screen == SPLASH) { showHome(); return true; }
            if (screen == HOME) return false;
            // أي شاشة تانية: ارجع للرئيسية، وماتخرجش من التطبيق
            showHome();
            return true;
        } catch (Throwable e) {
            android.util.Log.e("NAFEZ", "back failed", e);
            try { showHome(); return true; } catch (Throwable ig) { return false; }
        }
    }

    /** أندرويد 13+ بيسأل الرجوع من خلال OnBackInvokedDispatcher، فبنربط نفس المنطق هناك كمان. */
    private static final class BackApi33 {
        static void register(final MainActivity a) {
            a.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    new android.window.OnBackInvokedCallback() {
                        public void onBackInvoked() {
                            if (!a.handleBack()) a.finish();
                        }
                    });
        }
    }

    private void registerBackIfNeeded() {
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            try { BackApi33.register(this); } catch (Throwable e) { android.util.Log.e("NAFEZ", "back dispatcher", e); }
        }
    }

    protected void onDestroy() {
        if (web != null) { web.loadUrl("about:blank"); web.destroy(); web = null; }
        super.onDestroy();
    }

    // ===================== design directions (temporary: three candidates) =====================

    TextView tv(String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    private ScrollView page() {
        ScrollView sc = new ScrollView(this);
        sc.setBackgroundColor(BG);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        sc.addView(col);
        return sc;
    }

    private View rule() {
        View v = new View(this);
        v.setBackgroundColor(RULE);
        return v;
    }

    private void showHome() {
        android.util.Log.e("NAFEZ","showHome");
        screen = HOME;
        try { Support.setVisible(false); } catch (Throwable ig) {}
        homeRailBox = null;
        root.removeAllViews();
        web = null;
        listStack.clear();
        bar(false);
        homeA();
    }

    private JSONArray itemsOf(JSONObject g) {
        JSONArray it = g.optJSONArray("items");
        return it == null ? new JSONArray() : it;
    }

    // ---------- home: pink header, category rail, change card, section blocks ----------
    private void homeA() {
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(BG);
        ScrollView sc = page();
        LinearLayout col = (LinearLayout) sc.getChildAt(0);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        head.setBackgroundColor(HERO_BG);
        head.setPadding(dp(D16), dp(D16), dp(D16), dp(D14));
        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        row1.setGravity(Gravity.CENTER_VERTICAL);
        final View menuBtn = new View(this) {
            protected void onDraw(android.graphics.Canvas c) {
                android.graphics.Paint pt = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                pt.setColor(HERO_TX); pt.setStrokeWidth(dp(2)); pt.setStrokeCap(android.graphics.Paint.Cap.ROUND);
                float w = getWidth(), h = getHeight();
                for (int i = 0; i < 3; i++) c.drawLine(w * 0.10f, h * (0.28f + 0.22f * i), w * 0.90f, h * (0.28f + 0.22f * i), pt);
            }
        };
        menuBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { openDrawer(); } });
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(dp(20), dp(20));
        mlp.setMarginEnd(dp(14));
        row1.addView(menuBtn, mlp);
        final View helpBtn = new View(this) {
            protected void onDraw(android.graphics.Canvas c) {
                android.graphics.Paint pt = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                pt.setColor(HERO_TX);
                pt.setStyle(android.graphics.Paint.Style.STROKE);
                pt.setStrokeWidth(dp(2));
                float w = getWidth(), h = getHeight();
                c.drawArc(new android.graphics.RectF(w * 0.12f, h * 0.10f, w * 0.88f, h * 0.78f), 160f, 220f, false, pt);
                c.drawCircle(w * 0.20f, h * 0.62f, w * 0.10f, pt);
                c.drawCircle(w * 0.80f, h * 0.62f, w * 0.10f, pt);
            }
        };
        helpBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { Support.open(MainActivity.this); } });
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(22), dp(22));
        hlp.setMarginEnd(dp(10));
        row1.addView(helpBtn, hlp);
        LinearLayout.LayoutParams nMark = new LinearLayout.LayoutParams(dp(19), dp(19));
        nMark.setMarginEnd(dp(8));
        row1.addView(logoMark(19, 19, HERO_TX), nMark);
        // the wordmark keeps its own width; the tagline is the one that shrinks
        TextView word = tv(appName, 24, HERO_TX);
        word.setSingleLine(true);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wlp.setMarginStart(dp(10));
        row1.addView(word, wlp);
        row1.addView(new View(this), new LinearLayout.LayoutParams(0, dp(1), 1f));
        head.addView(row1);
        // the tagline gets its own line so it is never clipped
        TextView tag = tv(tagline, T_TINY, HERO_SUB);
        tag.setSingleLine(true);
        tag.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tag.setGravity(Gravity.CENTER);
        tag.setPadding(0, dp(D6), 0, 0);
        if (getResources().getConfiguration().screenHeightDp >= 560) {
            head.addView(tag, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        final EditText search = new EditText(this);
        search.setSingleLine(true);
        search.setHint("ابحث عن منتج أو متجر");
        search.setHintTextColor(MUT);
        search.setTextSize(T_SMALL);
        search.setTextColor(INK2);
        search.setBackground(card(SURF, 0, R_PILL));
        search.setPadding(dp(D14), dp(D9), dp(D14), dp(D9));
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        search.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        search.setFocusableInTouchMode(false);            // the home opens without the keyboard
        search.setCursorVisible(false);
        search.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                search.setFocusableInTouchMode(true);
                search.setCursorVisible(true);
                search.requestFocus();
                android.view.inputmethod.InputMethodManager im =
                        (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                if (im != null) im.showSoftInput(search, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
            }
        });
        search.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        search.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent e) {
                String q = v.getText().toString().trim();
                if (q.length() > 0) openSearch(q);
                return true;
            }
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(D12);
        head.addView(search, slp);
        col.addView(head, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        body.setPadding(dp(D12), dp(D14), dp(D12), dp(D18));

        body.addView(sectionHeading("أشتري حسب الفئة", null));
        body.addView(categoryGrid());
        body.addView(sectionHeading("المتاجر", null));
        body.addView(storeRail());
        body.addView(webStoresCard());
        // diagnostics: one small line he can screenshot, so a failure is visible instead of silent
        String diag;
        if (idx == null && idxErr.length() > 0) {
            android.util.Log.e("NAFEZ", "index load failed: " + idxErr);
            diag = "الفهرس مش جاهز — دوس لإعادة المحاولة";
        }
        else if (idx == null) diag = "الفهرس: بيتحمّل…";
        else diag = "الفهرس " + appVersion() + " · " + idx.size() + " منتج · "
                + idx.storesInCategory(-2).size() + " متجر · " + idxMs + " مللي";
        TextView diagView = tv(diag, 8, MUT);
        diagView.setPadding(dp(D6), dp(D10), dp(D6), 0);
        diagView.setTextIsSelectable(true);
        body.addView(diagView);
        View spacer = new View(this);
        body.addView(spacer, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(76)));
        TextView foot = tv("الأسعار محدّثة من المتجر", T_TINY, MUT);
        foot.setGravity(Gravity.CENTER);
        foot.setPadding(0, dp(D18), 0, 0);
        body.addView(foot);
        col.addView(body);
        outer.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        outer.addView(bottomBar(0));
        root.addView(outer, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    // ---------- home: nine category cards ----------
    private View categoryGrid() {
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int cols = 3;
        LinearLayout row = null;
        for (int c = 0; c < NafezIndex.CATS.length; c++) {
            if (c % cols == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
                row.setPadding(0, dp(D3), 0, dp(D3));
                grid.addView(row);
            }
            final int cat = c;
            LinearLayout cardBox = new LinearLayout(this);
            cardBox.setOrientation(LinearLayout.VERTICAL);
            cardBox.setGravity(Gravity.CENTER);
            cardBox.setBackground(card(SURF, RULE, R_CARD));
            cardBox.setPadding(dp(D2), dp(D8), dp(D2), dp(D8));
            cardBox.setMinimumHeight(dp(52));
            cardBox.setClickable(true);
            TextView name = tv(NafezIndex.CATS[c], T_TINY, INK2);
            name.setGravity(Gravity.CENTER);
            name.setMaxLines(1);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            cardBox.addView(name);
            int n = 0;
            if (idx != null) n = idx.storesInCategory(c).size();
            TextView cnt = tv(idx == null ? " " : (n + " متجر"), 9, MUT);
            cnt.setGravity(Gravity.CENTER);
            cnt.setPadding(0, dp(D4), 0, 0);
            cardBox.addView(cnt);
            cardBox.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { openCategory(cat); }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(dp(D2), dp(D2), dp(D2), dp(D2));
            row.addView(cardBox, lp);
        }
        return grid;
    }

    // ---------- home: every data store, the one opened last first ----------
    private View storeRail() {
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        final String last = prefs == null ? "" : prefs.getString("last_store", "");
        ArrayList<JSONObject> nat = new ArrayList<JSONObject>();
        for (int i = 0; i < sources.length(); i++) {
            JSONObject o = sources.optJSONObject(i);
            if (o != null && "native".equals(o.optString("kind", ""))) nat.add(o);
        }
        for (int i = nat.size() - 1; i >= 0; i--) {
            if (nat.get(i).optString("id", "").equals(last)) { nat.add(0, nat.remove(i)); break; }
        }
        for (final JSONObject src : nat) {
            LinearLayout chip = new LinearLayout(this);
            chip.setOrientation(LinearLayout.HORIZONTAL);
            chip.setGravity(Gravity.CENTER_VERTICAL);
            chip.setBackground(card(SURF, RULE, R_PILL));
            chip.setPadding(dp(D10), dp(D8), dp(D10), dp(D8));
            String letter = src.optString("icon", "");
            if (letter.length() > 0) {
                TextView badge = tv(letter.substring(0, 1), T_TINY, 0xFFFFFFFF);
                badge.setGravity(Gravity.CENTER);
                GradientDrawable bgd = new GradientDrawable();
                bgd.setShape(GradientDrawable.RECTANGLE);
                bgd.setColor(ACC);
                bgd.setCornerRadius(dp(D8));
                badge.setBackground(bgd);
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(22), dp(22));
                blp.setMarginEnd(dp(D6));
                chip.addView(badge, blp);
            }
            chip.addView(tv(src.optString("name", ""), T_SMALL, INK2));
            chip.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    switchSource(src.optString("id", ""));
                    showHome();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(dp(D8));
            row.addView(chip, lp);
        }
        hs.addView(row);
        return hs;
    }

    // ---------- home: the in-app stores that have no product data in the app ----------
    private View webStoresCard() {
        int n = 0;
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < sources.length(); i++) {
            JSONObject o = sources.optJSONObject(i);
            if (o == null || !"embedded".equals(o.optString("kind", ""))) continue;
            n++;
            if (names.length() < 60) {
                if (names.length() > 0) names.append(" · ");
                names.append(o.optString("name", ""));
            }
        }
        LinearLayout cardBox = new LinearLayout(this);
        cardBox.setOrientation(LinearLayout.VERTICAL);
        cardBox.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        cardBox.setBackground(card(0xFFFFF0F4, RULE, R_CARD));
        cardBox.setPadding(dp(D14), dp(D14), dp(D14), dp(D14));
        cardBox.setClickable(true);
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = tv(n + " متاجر كمان تستاهل تشوفها", T_TITLE, ACC);
        top.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView go = tv("افتحها ›", T_SMALL, ACC);
        top.addView(go);
        cardBox.addView(top);
        TextView sub = tv("زي " + (names.length() == 0 ? "" : names.toString()) + " — بتفتح جوه التطبيق زي أي صفحة، بأسعارها وعروضها.", T_TINY, MUT);
        sub.setPadding(0, dp(D6), 0, 0);
        cardBox.addView(sub);
        cardBox.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showSources(); }
        });
        LinearLayout wrap = new LinearLayout(this);
        wrap.setPadding(0, dp(D12), 0, 0);
        wrap.addView(cardBox);
        return wrap;
    }

    // ---------- local index: load what exists, build it once when missing ----------
    private void startIndex() {
        if (idx != null || idxBusy) return;
        idxBusy = true;
        idxErr = "";
        new Thread(new Runnable() {
            public void run() {
                long t0 = System.currentTimeMillis();
                BinIndex loaded = null;
                String err = "";
                try {
                    byte[] bytes = IndexBuild.readAsset(MainActivity.this, "nafez-index.bin");
                    loaded = new BinIndex(bytes);
                } catch (Throwable e) {
                    err = e.getClass().getSimpleName() + ": " + e.getMessage();
                    android.util.Log.e("NAFEZ", "index load failed", e);
                }
                final BinIndex l = loaded;
                final String fe = err;
                final long ms = System.currentTimeMillis() - t0;
                runOnUiThread(new Runnable() { public void run() {
                    idx = l;
                    idxErr = fe;
                    idxProducts = l == null ? 0 : l.size();
                    idxMs = ms;
                    idxBusy = false;
                    if (pendingCat >= 0 || pendingQuery != null) { applyPending(); return; }
                    if (screen == HOME) showHome();
                }});
            }
        }).start();
    }

    /** the part of a long title that distinguishes one variant from the next */
    private String tailTitle(String n) {
        if (n == null) return "";
        if (n.length() <= 70) return n;
        int cut = n.lastIndexOf(' ', 70);
        if (cut < 30) cut = 70;
        return n.substring(0, cut) + "… " + n.substring(Math.max(cut, n.length() - 34));
    }

    private String appVersion() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "";
        }
    }

    private String storeName(String id) {
        JSONObject s = sourceById(id);
        return s == null ? id : s.optString("name", id);
    }

    // ---------- category screen: one category from every store that has it ----------
    private void openCategory(final int cat) {
        lastQuery = "";
        openCat = cat;
        catStore = "";
        screen = SEARCH;
        bar(true);
        setTitle(NafezIndex.CATS[cat]);
        root.removeAllViews();
        web = null;
        listStack.clear();
        secKey = "cat" + cat;
        secFilters = new JSONArray();
        products = new ArrayList<P>();
        adapter = new ProductAdapter();
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setBackgroundColor(BG);
        if (idx == null) {
            startIndex();
            TextView note = tv("ثانية واحدة…", T_SMALL, MUT);
            note.setGravity(Gravity.CENTER);
            note.setPadding(dp(D16), dp(30), dp(D16), 0);
            wrap.addView(note);
            root.addView(wrap, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            return;
        }
        final LinearLayout filters = new LinearLayout(this);
        filters.setOrientation(LinearLayout.HORIZONTAL);
        filters.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        filters.setPadding(dp(D8), dp(D8), dp(D8), dp(D8));
        android.widget.HorizontalScrollView fh = new android.widget.HorizontalScrollView(this);
        fh.setHorizontalScrollBarEnabled(false);
        fh.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        fh.addView(filters);
        wrap.addView(fh);
        final LinearLayout listHolder = new LinearLayout(this);
        listHolder.setOrientation(LinearLayout.VERTICAL);
        listHolder.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        final TextView count = tv("", T_TINY, MUT);
        count.setPadding(dp(D12), 0, dp(D12), dp(D6));
        wrap.addView(count);
        final ListView lv = new ListView(this);
        lv.setDivider(null);
        lv.setDividerHeight(0);
        lv.setBackgroundColor(BG);
        lv.setPadding(dp(10), dp(4), dp(10), dp(10));
        lv.setClipToPadding(false);
        lv.setAdapter(adapter);
        listView = lv;
        wrap.addView(lv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(wrap, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        fillCategoryFilters(filters);
        reloadCategory(count);
    }

    private void fillCategoryFilters(LinearLayout filters) {
        filters.removeAllViews();
        LinkedHashMap<String, Integer> m = idx.storesInCategory(openCat);
        final TextView all = tv("كل المتاجر", T_TINY, catStore.length() == 0 ? 0xFFFFFFFF : INK2);
        all.setBackground(card(catStore.length() == 0 ? ACC : SURF, RULE, R_PILL));
        all.setPadding(dp(D10), dp(D6), dp(D10), dp(D6));
        all.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            catStore = "";
            openCategory(openCat);
        }});
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(dp(D6));
        filters.addView(all, lp);
        for (final String sid : m.keySet()) {
            boolean on = sid.equals(catStore);
            TextView chip = tv(storeName(sid) + " (" + m.get(sid) + ")", T_TINY, on ? 0xFFFFFFFF : INK2);
            chip.setBackground(card(on ? ACC : SURF, RULE, R_PILL));
            chip.setPadding(dp(D10), dp(D6), dp(D10), dp(D6));
            chip.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                catStore = sid;
                openCategory(openCat);
            }});
            LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            l2.setMarginEnd(dp(D6));
            filters.addView(chip, l2);
        }
    }

    private void reloadCategory(TextView count) {
        List<BinIndex.Doc> docs = idx.byCategory(openCat, catStore, 400);
        products = new ArrayList<P>();
        for (BinIndex.Doc d : docs) {
            P p = new P();
            p.name = d.name;
            p.price = d.price;
            p.img = d.img;
            p.url = d.url;
            p.cat = d.section;
            p.store = storeName(d.store);
            p.avail = d.price > 0;
            products.add(p);
        }
        if (adapter != null) adapter.notifyDataSetChanged();
        if (count != null) count.setText(products.size() + " منتج من " + idx.storesInCategory(openCat).size() + " متجر");
    }

    // noon-style block header: title on the right, «شوف الكل» on the left
    private View sectionHeading(String title, final JSONObject node) {
        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.HORIZONTAL);
        h.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(dp(D6), dp(D18), dp(D6), dp(D8));
        h.addView(tv(title, T_H2, INK2), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (node != null) {
            TextView all = tv("شوف الكل ‹", T_SMALL, ACC);
            all.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { openNode(node); }
            });
            h.addView(all);
        }
        return h;
    }

    // circular icons, one per top-level section, scrolling sideways
    private View catRail() {
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        for (int i = 0; i < sections.length(); i++) {
            final JSONObject s = sections.optJSONObject(i);
            if (s == null) continue;
            String t = s.optString("title", "");
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setPadding(dp(D6), dp(D4), dp(D6), dp(D4));
            TextView lab = tv(t, T_SMALL, ACC);
            lab.setGravity(Gravity.CENTER);
            lab.setMaxLines(2);
            lab.setBackground(card(0xFFFFF0F4, 0, R_PILL));
            lab.setPadding(dp(D12), dp(D10), dp(D12), dp(D10));
            lab.setMinWidth(dp(88));
            item.addView(lab);
            item.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { openNode(s); }
            });
            row.addView(item);
        }
        hs.addView(row);
        return hs;
    }

    // the children of a section as a sideways rail of small cards
    private View childRail(JSONObject section) {
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        JSONArray ch = section.optJSONArray("children");
        int n = ch == null ? 0 : ch.length();
        if (n == 0) {
            row.addView(railCard(section));
        } else {
            for (int i = 0; i < n; i++) {
                JSONObject c = ch.optJSONObject(i);
                if (c != null) row.addView(railCard(c));
            }
            JSONArray lk = section.optJSONArray("links");
            if (lk != null) for (int i = 0; i < lk.length(); i++) {
                JSONObject c = lk.optJSONObject(i);
                if (c != null) row.addView(railCard(c));
            }
        }
        hs.addView(row);
        return hs;
    }

    private View railCard(final JSONObject node) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        c.setBackground(card(SURF, RULE, R_CARD));
        c.setPadding(dp(D12), dp(D12), dp(D12), dp(D12));
        c.setClickable(true);
        String t = node.optString("title", "");
        TextView name = tv(t, T_SMALL, INK2);
        name.setMaxLines(2);
        name.setPadding(0, 0, 0, 0);
        c.addView(name);
        String sub = node.optString("subtitle", "");
        if (sub.length() == 0 && node.optJSONArray("links") != null) sub = "تفتح في المتجر";
        if (sub.length() > 0) {
            TextView s2 = tv(sub, T_TINY, MUT);
            s2.setMaxLines(1);
            s2.setPadding(0, dp(D3), 0, 0);
            c.addView(s2);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(120), ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(dp(D8));
        c.setLayoutParams(lp);
        c.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openNode(node); }
        });
        return c;
    }

    // one real product rail on home, from the same collection feed the lists use
    private void loadHomeRail() {
        if (!"ahw".equals(srcId)) return;
        if (homeRailBox == null) return;
        new Thread(new Runnable() {
            public void run() {
                ArrayList<P> cached = null;
                long stamp = 0;
                try {
                    File f = new File(getFilesDir(), "cat-home.json");
                    if (f.exists()) {
                        JSONObject o = new JSONObject(readAll(f));
                        stamp = o.optLong("fetched_at", 0);
                        cached = listFrom(o.optJSONArray("products"));
                    }
                } catch (Exception e) { }
                if (cached != null && !cached.isEmpty()) {
                    final ArrayList<P> cc = cached;
                    runOnUiThread(new Runnable() { public void run() { fillHomeRail(cc); } });
                    if (System.currentTimeMillis() - stamp < STALE_MS) return;
                }
                try {
                    JSONArray arr = fetchPage(productsUrl("last-piece-products", 1));
                    final ArrayList<P> fresh = new ArrayList<P>();
                    if (arr != null) for (int i = 0; i < arr.length(); i++) {
                        P p = parse(arr.optJSONObject(i), "منتجات آخر قطعة");
                        if (p != null) fresh.add(p);
                    }
                    if (fresh.isEmpty()) return;
                    JSONArray saved = new JSONArray();
                    for (int i = 0; i < fresh.size(); i++) {
                        P p = fresh.get(i);
                        JSONObject j = new JSONObject();
                        j.put("id", p.id); j.put("name", p.name); j.put("brand", p.brand);
                        j.put("model", p.model); j.put("img", p.img); j.put("url", p.url);
                        j.put("cat", p.cat); j.put("price", p.price); j.put("was", p.was);
                        j.put("avail", p.avail);
                        saved.put(j);
                    }
                    JSONObject o = new JSONObject();
                    o.put("fetched_at", System.currentTimeMillis());
                    o.put("products", saved);
                    FileOutputStream fo = new FileOutputStream(new File(getFilesDir(), "cat-home.json"));
                    fo.write(o.toString().getBytes("UTF-8"));
                    fo.close();
                    runOnUiThread(new Runnable() { public void run() { fillHomeRail(fresh); } });
                } catch (Exception e) { }
            }
        }).start();
    }

    private ArrayList<P> listFrom(JSONArray arr) {
        ArrayList<P> out = new ArrayList<P>();
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject j = arr.optJSONObject(i);
            if (j == null) continue;
            P p = new P();
            p.id = j.optString("id");
            p.name = j.optString("name");
            p.brand = j.optString("brand");
            p.model = j.optString("model");
            p.img = j.optString("img");
            p.url = j.optString("url");
            p.cat = j.optString("cat");
            p.price = j.optDouble("price", 0);
            p.was = j.optDouble("was", 0);
            p.avail = j.optBoolean("avail", false);
            out.add(p);
        }
        return out;
    }

    private void fillHomeRail(ArrayList<P> list) {
        if (homeRailBox == null || list == null || list.isEmpty()) return;
        homeRailBox.removeAllViews();
        int n = Math.min(list.size(), 10);
        for (int i = 0; i < n; i++) {
            View card = noonCard(list.get(i));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(152), ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(dp(D8));
            homeRailBox.addView(card, lp);
        }
    }

    // side menu: only entries with a real screen behind them
    private View drawerOverlay;
    private void openDrawer() {
        if (drawerOverlay != null) return;
        final FrameLayout ov = new FrameLayout(this);
        ov.setBackgroundColor(0x66000000);
        ov.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { closeDrawer(); } });
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        panel.setBackgroundColor(SURF);
        panel.setClickable(true);
        LinearLayout dhead = new LinearLayout(this);
        dhead.setOrientation(LinearLayout.VERTICAL);
        dhead.setBackgroundColor(HERO_BG);
        dhead.setPadding(dp(D16), dp(D18), dp(D16), dp(D16));
        LinearLayout drow = new LinearLayout(this);
        drow.setOrientation(LinearLayout.HORIZONTAL);
        drow.setGravity(Gravity.CENTER_VERTICAL);
        drow.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        LinearLayout.LayoutParams dn = new LinearLayout.LayoutParams(dp(18), dp(18));
        dn.setMarginEnd(dp(8));
        drow.addView(logoMark(18, 18, HERO_TX), dn);
        drow.addView(tv(appName, 22, HERO_TX));
        dhead.addView(drow);
        TextView dtag = tv(tagline, T_TINY, HERO_SUB);
        dtag.setPadding(0, dp(4), 0, 0);
        dhead.addView(dtag);
        panel.addView(dhead);
        panel.addView(drawerRow(0, "الرئيسية"));
        panel.addView(drawerRow(1, "المتاجر"));
        panel.addView(drawerRow(2, "الفئات"));
        panel.addView(drawerRow(3, "ما الجديد"));
        ov.addView(panel, new FrameLayout.LayoutParams(dp(268), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.RIGHT));
        ((ViewGroup) findViewById(android.R.id.content)).addView(ov,
            new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        drawerOverlay = ov;
        panel.setTranslationX(dp(268));
        panel.animate().translationX(0).setDuration(170).start();
    }

    private View drawerRow(final int idx, String label) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(D16), dp(D15), dp(D16), dp(D15));
        row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        row.addView(new TabIcon(idx, INK), new LinearLayout.LayoutParams(dp(20), dp(20)));
        TextView t = tv(label, 16, INK);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMarginStart(dp(D12));
        row.addView(t, tlp);
        row.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            closeDrawer();
            if (idx == 0) showHome(); else if (idx == 1) showSources(); else if (idx == 2) showCategories(); else if (idx == 4) Pharmacy.showHome(MainActivity.this); else showChanges();
        }});
        wrap.addView(row);
        View hair = new View(this);
        hair.setBackgroundColor(RULE);
        wrap.addView(hair, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(D1)));
        return wrap;
    }

    private void closeDrawer() {
        if (drawerOverlay == null) return;
        View ov = drawerOverlay;
        drawerOverlay = null;
        ViewGroup parent = (ViewGroup) ov.getParent();
        if (parent != null) parent.removeView(ov);
    }

    // three tabs, each with a real screen behind it
    private View bottomBar(int active) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setBackgroundColor(SURF);
        View hair = new View(this);
        hair.setBackgroundColor(RULE);
        wrap.addView(hair, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(D1)));
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        String[] labels = {"الرئيسية", "المتاجر", "الفئات", "الصيدلية", "ما الجديد"};
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setPadding(0, dp(D9), 0, dp(D9));
            int kind = (i == 0) ? 0 : (i == 1) ? 3 : (i == 2) ? 1 : (i == 4) ? 2 : 4;
            item.addView(new TabIcon(kind, i == active ? ACC : MUT), new LinearLayout.LayoutParams(dp(D22), dp(D22)));
            TextView t = tv(labels[i], T_SMALL, i == active ? ACC : MUT);
            t.setPadding(0, dp(D4), 0, 0);
            item.addView(t);
            item.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (idx == 0) showHome();
                    else if (idx == 1) showSources();
                    else if (idx == 2) showCategories();
                    else if (idx == 3) Pharmacy.showHome(MainActivity.this);
                    else showChanges();
                }
            });
            bar.addView(item, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        wrap.addView(bar);
        return wrap;
    }

    // small shapes drawn in code: home, grid, spark. no assets, no borrowed icons
    private class TabIcon extends View {
        private final int kind;
        private final int col;
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        TabIcon(int kind, int col) { super(MainActivity.this); this.kind = kind; this.col = col; }
        protected void onDraw(android.graphics.Canvas cv) {
            float w = getWidth(), h = getHeight();
            paint.setColor(col);
            paint.setStyle(android.graphics.Paint.Style.FILL);
            if (kind == 0) {
                android.graphics.Path roof = new android.graphics.Path();
                roof.moveTo(w * 0.5f, h * 0.12f);
                roof.lineTo(w * 0.94f, h * 0.50f);
                roof.lineTo(w * 0.06f, h * 0.50f);
                roof.close();
                cv.drawPath(roof, paint);
                cv.drawRect(w * 0.22f, h * 0.52f, w * 0.78f, h * 0.88f, paint);
            } else if (kind == 1) {
                float g = w * 0.08f, s2 = (w - g * 3) / 2f;
                for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++) {
                    float x = g + a * (s2 + g), y = h * 0.12f + b * (s2 + g);
                    cv.drawRect(x, y, x + s2, y + s2, paint);
                }
            } else if (kind == 3) {
                cv.drawRect(w * 0.12f, h * 0.38f, w * 0.88f, h * 0.88f, paint);
                android.graphics.Paint st2 = new android.graphics.Paint(paint);
                st2.setStyle(android.graphics.Paint.Style.STROKE);
                st2.setStrokeWidth(w * 0.09f);
                android.graphics.RectF rf = new android.graphics.RectF(w * 0.30f, h * 0.10f, w * 0.70f, h * 0.50f);
                cv.drawArc(rf, 180f, 180f, false, st2);
            } else if (kind == 4) {
                // صليب الصيدلية
                float bw = w * 0.26f, bh = h * 0.86f, bw2 = w * 0.86f, bh2 = h * 0.26f;
                cv.drawRect(w * 0.5f - bw / 2f, h * 0.5f - bh / 2f, w * 0.5f + bw / 2f, h * 0.5f + bh / 2f, paint);
                cv.drawRect(w * 0.5f - bw2 / 2f, h * 0.5f - bh2 / 2f, w * 0.5f + bw2 / 2f, h * 0.5f + bh2 / 2f, paint);
            } else {
                android.graphics.Path st = new android.graphics.Path();
                float cx = w / 2f, cy = h / 2f, R = w * 0.46f, r = w * 0.13f;
                for (int i = 0; i < 8; i++) {
                    double ang = Math.PI * 2 * i / 8 - Math.PI / 2;
                    float rad = (i % 2 == 0) ? R : r;
                    float x = cx + (float) Math.cos(ang) * rad, y = cy + (float) Math.sin(ang) * rad;
                    if (i == 0) st.moveTo(x, y); else st.lineTo(x, y);
                }
                st.close();
                cv.drawPath(st, paint);
            }
        }
    }

    // the «الفئات» tab: every section, and everything under it, on one page
    // ---------- the library of sources ----------
    private void showSources() {
        screen = SOURCES;
        bar(true);
        setTitle("المتاجر");
        root.removeAllViews();
        web = null;
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(BG);
        ScrollView sc = page();
        LinearLayout col = (LinearLayout) sc.getChildAt(0);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        body.setPadding(dp(D12), dp(D14), dp(D12), dp(D18));
        body.addView(tv("متاجر ومواقع", T_H2, INK2));
        TextView sub = tv("اللي بنقرا بياناته بيفتح بشاشات نفذ، واللي ما بيتقراش بيفتح جوه التطبيق من غير ما تخرج منه.", T_SMALL, MUT);
        sub.setPadding(0, dp(D6), 0, dp(D14));
        body.addView(sub);
        String lastGroup = "";
        for (int i = 0; i < sources.length(); i++) {
            JSONObject src = sources.optJSONObject(i);
            if (src == null) continue;
            String g = src.optString("group", "");
            if (g.length() > 0 && !g.equals(lastGroup)) {
                TextView gh = tv(g, T_SMALL, ACC);
                gh.setPadding(0, dp(D10), 0, dp(D6));
                body.addView(gh);
                lastGroup = g;
            }
            body.addView(sourceRow(src));
        }
        col.addView(body);
        outer.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        outer.addView(bottomBar(1));
        root.addView(outer, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private View sourceRow(final JSONObject src) {
        final String id = src.optString("id", "");
        boolean embedded = "embedded".equals(src.optString("kind", ""));
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        row.setBackground(card(SURF, RULE, R_CARD));
        row.setPadding(dp(D14), dp(D14), dp(D14), dp(D14));
        String iconLetter = src.optString("icon", "");
        if (iconLetter.length() > 0) {
            TextView badge = tv(iconLetter.substring(0, 1), T_TITLE, 0xFFFFFFFF);
            badge.setGravity(Gravity.CENTER);
            GradientDrawable bgd = new GradientDrawable();
            bgd.setShape(GradientDrawable.RECTANGLE);
            bgd.setColor(ACC);
            bgd.setCornerRadius(dp(D10));
            badge.setBackground(bgd);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(36), dp(36));
            blp.setMargins(0, 0, dp(D10), 0);
            row.addView(badge, blp);
        }
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        texts.addView(tv(src.optString("name", ""), T_TITLE, INK2));
        TextView nt = tv(src.optString("note", ""), T_TINY, MUT);
        nt.setPadding(0, dp(4), 0, 0);
        texts.addView(nt);
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView chip = tv(embedded ? "جوه التطبيق" : "بيانات", T_TINY, embedded ? MUT : STOCK);
        chip.setBackground(card(PILL_OK, RULE, R_PILL));
        chip.setPadding(dp(D8), dp(D4), dp(D8), dp(D4));
        row.addView(chip);
        if (!embedded && id.equals(srcId)) {
            TextView now = tv("الحالي", T_TINY, ACC);
            now.setPadding(dp(D8), 0, 0, 0);
            row.addView(now);
        }
        row.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if ("embedded".equals(src.optString("kind", ""))) {
                    openBrowser(src.optString("url", ""), src.optString("name", ""));
                } else {
                    switchSource(id);
                    showHome();
                }
            }
        });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = dp(D10);
        wrap.addView(row, rlp);
        return wrap;
    }

    // ---------- in-app browser: nothing leaves the app ----------
    private void openBrowser(String url, String name) {
        screen = BROWSER;
        browserName = name == null ? "" : name;
        bar(false);
        root.removeAllViews();
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setBackgroundColor(BG);
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        top.setBackgroundColor(HERO_BG);
        top.setPadding(dp(D12), dp(D10), dp(D12), dp(D10));
        TextView back = tv("رجوع", T_SMALL, HERO_TX);
        back.setPadding(dp(D10), dp(D8), dp(D10), dp(D8));
        top.addView(back);
        TextView title = tv(browserName, T_TITLE, HERO_TX);
        top.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView reload = tv("تحديث", T_SMALL, HERO_TX);
        reload.setPadding(dp(D10), dp(D8), dp(D10), dp(D8));
        top.addView(reload);
        wrap.addView(top);
        final ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        pb.setMax(100);
        pb.setVisibility(View.GONE);
        wrap.addView(pb, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(D3)));
        final FrameLayout stage = new FrameLayout(this);
        final WebView wv = new WebView(this);
        web = wv;
        WebSettings st = wv.getSettings();
        st.setJavaScriptEnabled(true);
        st.setDomStorageEnabled(true);
        st.setSupportMultipleWindows(true);
        st.setJavaScriptCanOpenWindowsAutomatically(true);
        st.setUseWideViewPort(true);
        st.setLoadWithOverviewMode(true);
        st.setBuiltInZoomControls(true);
        st.setDisplayZoomControls(false);
        wv.setBackgroundColor(0xFFFFFFFF);
        final LinearLayout errBox = new LinearLayout(this);
        errBox.setOrientation(LinearLayout.VERTICAL);
        errBox.setGravity(Gravity.CENTER);
        errBox.setBackgroundColor(BG);
        errBox.setVisibility(View.GONE);
        TextView em = tv("الموقع ما فتحش جوه التطبيق", T_TITLE, INK2);
        em.setGravity(Gravity.CENTER);
        errBox.addView(em);
        TextView es = tv("جرّب تاني، ولو فضل ما بيفتحش يبقى الموقع بيرفض يشتغل جوه التطبيقات.", T_SMALL, MUT);
        es.setGravity(Gravity.CENTER);
        es.setPadding(dp(D24), dp(D10), dp(D24), dp(D16));
        errBox.addView(es);
        Button retry = new Button(this);
        retry.setText("حاول تاني");
        retry.setAllCaps(false);
        retry.setBackground(card(BUTTON, 0, R_PILL));
        retry.setTextColor(0xFFFFFFFF);
        retry.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { errBox.setVisibility(View.GONE); wv.reload(); }
        });
        errBox.addView(retry);
        wv.setWebViewClient(new WebViewClient() {
            public boolean shouldOverrideUrlLoading(WebView v, String u) {
                if (u == null) return true;
                if (u.startsWith("http://") || u.startsWith("https://")) return false;
                return true;
            }
            public void onReceivedError(WebView v, int code, String desc, String failingUrl) {
                if (failingUrl != null && failingUrl.equals(wv.getUrl())) errBox.setVisibility(View.VISIBLE);
            }
        });
        wv.setWebChromeClient(new WebChromeClient() {
            public void onProgressChanged(WebView v, int p) {
                pb.setProgress(p);
                pb.setVisibility(p >= 100 ? View.GONE : View.VISIBLE);
            }
            public boolean onCreateWindow(WebView v, boolean isDialog, boolean isUserGesture, android.os.Message resultMsg) {
                WebView tmp = new WebView(MainActivity.this);
                tmp.setWebViewClient(new WebViewClient() {
                    public boolean shouldOverrideUrlLoading(WebView vv, String u) {
                        if (u != null && (u.startsWith("http://") || u.startsWith("https://"))) wv.loadUrl(u);
                        return true;
                    }
                });
                ((WebView.WebViewTransport) resultMsg.obj).setWebView(tmp);
                resultMsg.sendToTarget();
                return true;
            }
        });
        wv.setDownloadListener(new android.webkit.DownloadListener() {
            public void onDownloadStart(String u, String ua, String cd, String mt, long len) {
                Toast.makeText(MainActivity.this, "التنزيل مش مدعوم جوه التطبيق", Toast.LENGTH_SHORT).show();
            }
        });
        stage.addView(wv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        stage.addView(errBox, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        wrap.addView(stage, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { onBackPressed(); }
        });
        reload.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { errBox.setVisibility(View.GONE); wv.reload(); }
        });
        root.addView(wrap, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        wv.loadUrl(url);
    }

    private void showCategories() {
        screen = CATS;
        bar(true);
        setTitle("الفئات");
        root.removeAllViews();
        web = null;
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(BG);
        ScrollView sc = page();
        LinearLayout col = (LinearLayout) sc.getChildAt(0);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        body.setPadding(dp(D12), dp(D10), dp(D12), dp(D20));
        for (int i = 0; i < sections.length(); i++) {
            final JSONObject s = sections.optJSONObject(i);
            if (s == null) continue;
            TextView h = tv(s.optString("title", ""), T_H2, ACC);
            h.setPadding(dp(D6), dp(D18), dp(D6), dp(D6));
            h.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { openNode(s); }
            });
            body.addView(h);
            JSONArray ch = s.optJSONArray("children");
            if (ch != null) for (int k = 0; k < ch.length(); k++) {
                JSONObject c = ch.optJSONObject(k);
                if (c == null) continue;
                body.addView(catRow(c, 0));
                JSONArray ch2 = c.optJSONArray("children");
                if (ch2 != null) for (int j = 0; j < ch2.length(); j++) {
                    JSONObject c2 = ch2.optJSONObject(j);
                    if (c2 != null) body.addView(catRow(c2, 1));
                }
            }
            JSONArray lk = s.optJSONArray("links");
            if (lk != null) for (int k = 0; k < lk.length(); k++) {
                JSONObject c = lk.optJSONObject(k);
                if (c != null) body.addView(catRow(c, 0));
            }
        }
        col.addView(body);
        outer.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        outer.addView(bottomBar(2));
        root.addView(outer, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private View catRow(final JSONObject node, int depth) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setBackgroundColor(SURF);
        r.setPadding(dp(depth == 0 ? D14 : D26), dp(D13), dp(D14), dp(D13));
        r.setClickable(true);
        r.addView(tv(node.optString("title", ""), depth == 0 ? T_TITLE : T_SMALL, depth == 0 ? INK2 : MUT),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(tv("‹", 20, MUT));
        View hair = rule();
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.addView(r);
        wrap.addView(hair, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(D1)));
        r.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openNode(node); }
        });
        return wrap;
    }

    private View bigCard(final JSONObject it) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.HORIZONTAL);
        c.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setBackground(card(SURF, 0, R_CARD));
        c.setPadding(dp(D16), dp(D18), dp(D16), dp(D18));
        c.setClickable(true);
        final String title = it.optString("title", "قسم");
        TextView badge = tv(title.length() > 0 ? title.substring(0, 1) : "ن", 20, Color.WHITE);
        badge.setGravity(Gravity.CENTER);
        badge.setBackground(card(ACC, 0, R_BADGE));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(dp(D48), dp(D48));
        bp.setMarginEnd(dp(D14));
        c.addView(badge, bp);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(tv(title, T_TITLE, INK2));
        String st = it.optString("subtitle", "");
        if (st.length() > 0) {
            TextView s = tv(st, T_SMALL, MUT);
            s.setPadding(0, dp(D5), 0, 0);
            texts.addView(s);
        }
        c.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        c.addView(tv("‹", 26, MUT));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(D12);
        c.setLayoutParams(lp);
        c.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                openNode(it);
            }
        });
        return c;
    }

    // ---------- direction 2: compact header + dense rows ----------


    // ---------- direction 3: editorial paper + numbered index ----------


    // ---------- product rows, one builder per direction ----------

    private String metaOf(P p) {
        String m = p.brand == null ? "" : p.brand;
        if (p.model != null && p.model.length() > 0) m = (m.length() > 0 ? m + " • " : "") + p.model;
        if (p.cat != null && p.cat.length() > 0) m = (m.length() > 0 ? m + " • " : "") + p.cat;
        return m;
    }

    private View productRow(final int i, View convert) {
        return rowA(i, convert);
    }

    private TextView stockText(P p, int size, int color) {
        TextView s = tv(p.avail ? "متاح" : "مش متاح", size, p.avail ? STOCK : BAD);
        return s;
    }

    // direction 1: full-width image card, price + availability under it
    private View rowA(final int i, View convert) {
        P p = products.get(i);
        LinearLayout c;
        if (convert == null) {
            c = new LinearLayout(this);
            c.setOrientation(LinearLayout.VERTICAL);
            c.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            c.setBackground(card(SURF, 0, R_CARD));
            FrameLayout box = new FrameLayout(this);
            box.setBackgroundColor(IMG_BG);
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iv.setPadding(dp(D10), dp(D10), dp(D10), dp(D10));
            iv.setId(2001);
            box.addView(iv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            c.addView(box, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(D168)));
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setId(2002);
            col.setPadding(dp(D16), dp(D13), dp(D16), dp(D15));
            c.addView(col, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(D14);
            c.setLayoutParams(lp);
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { showDetail(products.get(i)); }
            });
        } else {
            c = (LinearLayout) convert;
        }
        ImageView iv = (ImageView) c.findViewById(2001);
        LinearLayout col = (LinearLayout) c.findViewById(2002);
        col.removeAllViews();
        // long spec titles hide what tells two cards apart: keep three lines and end with the spec
        TextView name = tv(tailTitle(p.name), T_NAME, INK2);
        name.setMaxLines(3);
        col.addView(name);
        TextView meta = tv(metaOf(p), T_META, MUT);
        meta.setMaxLines(1);
        meta.setPadding(0, dp(D4), 0, dp(D9));
        col.addView(meta);
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        TextView price = tv(money(p.price), T_PRICE, PRICE);
        bottom.addView(price);
        bottom.addView(new View(this), new LinearLayout.LayoutParams(0, dp(D1), 1f));
        TextView pill = stockText(p, T_TINY, PRICE);
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(dp(D9), dp(D3), dp(D9), dp(D3));
        pill.setBackground(card(p.avail ? PILL_OK : PILL_NO, 0, R_PILL));
        bottom.addView(pill);
        col.addView(bottom);
        loadImage(p.img, iv, 400);
        return c;
    }

    // direction 2: dense row, thumbnail at the start, price at the far end

    // direction 3: price leads the row, small bordered thumbnail at the end


    // ---------- sorting: on the phone, over the cached catalogue ----------
    private TextView[] sortChips = new TextView[3];
    private static final String[] SORT_LABELS = {"الأحدث", "الأقل سعرًا", "الأعلى سعرًا"};

    private int sortMode() { return prefs.getInt("sort_" + secKey, 0); }

    private View sortBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        bar.setBackgroundColor(BG);
        bar.setPadding(dp(D12), dp(D8), dp(D12), dp(D4));
        for (int i = 0; i < 3; i++) {
            final int m = i;
            TextView chip = new TextView(this);
            chip.setText(SORT_LABELS[i]);
            chip.setTextSize(T_SMALL);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(D8), dp(D6), dp(D8), dp(D6));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.setMarginStart(dp(D6));
            chip.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { setSortMode(m); }
            });
            bar.addView(chip, lp);
            sortChips[i] = chip;
        }
        paintChips();
        return bar;
    }

    private void paintChips() {
        int cur = sortMode();
        for (int i = 0; i < 3; i++) {
            if (sortChips[i] == null) continue;
            boolean on = (i == cur);
            sortChips[i].setBackground(card(on ? ACC : SURF, on ? 0 : RULE, R_PILL));
            sortChips[i].setTextColor(on ? Color.WHITE : MUT);
            sortChips[i].setTypeface(null, on ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        }
    }

    private void setSortMode(int m) {
        prefs.edit().putInt("sort_" + secKey, m).apply();
        paintChips();
        applySort();
    }

    private void applySort() {
        final int m = sortMode();
        java.util.Collections.sort(products, new java.util.Comparator<P>() {
            public int compare(P a, P b) {
                if (m == 0) {
                    long x = a.added, y = b.added;
                    if (x <= 0 && y <= 0) return 0;
                    if (x <= 0) return 1;   // no date goes last
                    if (y <= 0) return -1;
                    return x == y ? 0 : (x > y ? -1 : 1);
                }
                boolean ax = a.price > 0, bx = b.price > 0;
                if (!ax && !bx) return 0;
                if (!ax) return 1;          // unknown price goes last, never cheapest
                if (!bx) return -1;
                int c = Double.compare(a.price, b.price);
                return m == 1 ? c : -c;
            }
        });
        if (adapter != null) adapter.notifyDataSetChanged();
        if (listView != null) listView.setSelection(0);
    }

    private static long isoMillis(String s) {
        if (s == null || s.length() < 10) return 0;
        String head = s.length() > 19 ? s.substring(0, 19) : s;
        String[] pats = {"yyyy-MM-dd'T'HH:mm:ss", "yyyy-MM-dd"};
        for (String pat : pats) {
            try {
                SimpleDateFormat f = new SimpleDateFormat(pat, Locale.US);
                f.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
                java.util.Date d = f.parse(head);
                if (d != null) return d.getTime();
            } catch (Exception e) { }
        }
        return 0;
    }


    // ---------- navigation: sections, sub-sections, products ----------
    private void openNode(final JSONObject node) {
        String url = node.optString("url", "");
        if (url.length() > 0) { openWeb(url); return; }
        JSONArray ch = node.optJSONArray("children");
        JSONArray lk = node.optJSONArray("links");
        boolean folder = (ch != null && ch.length() > 0) || (lk != null && lk.length() > 0);
        if (folder) { path.add(node); showSubs(); return; }
        String handle = node.optString("handle", "");
        if (handle.length() == 0) return;
        JSONArray fl = node.optJSONArray("filters");
        secFilters = fl == null ? new JSONArray() : fl;
        listStack.clear();
        path.add(node);
        JSONArray colls = new JSONArray();
        try {
            JSONObject c = new JSONObject();
            c.put("handle", handle);
            c.put("label", node.optString("title", ""));
            colls.put(c);
        } catch (Exception e) { }
        openSection(node.optString("title", "قسم"), handle, colls);
    }

    private View linkCard(final JSONObject node) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.HORIZONTAL);
        c.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setBackground(card(SURF, RULE, R_CARD));
        c.setPadding(dp(S5), dp(S4), dp(S5), dp(S4));
        c.setClickable(true);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(tv(node.optString("title", ""), T_TITLE, INK2));
        TextView h = tv("تفتح في المتجر", T_META, MUT);
        h.setPadding(0, dp(D4), 0, 0);
        texts.addView(h);
        c.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        c.addView(tv("‹", 24, MUT));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(D10);
        c.setLayoutParams(lp);
        c.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openWeb(node.optString("url", "")); }
        });
        return c;
    }

    private void showSubs() {
        if (path.isEmpty()) { showHome(); return; }
        JSONObject node = path.get(path.size() - 1);
        screen = SUBS;
        bar(true);
        setTitle(node.optString("title", appName));
        root.removeAllViews();
        web = null;
        ScrollView sc = page();
        LinearLayout col = (LinearLayout) sc.getChildAt(0);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        body.setPadding(dp(S5), dp(S6), dp(S5), dp(S6));
        TextView head = tv(node.optString("title", ""), T_H2, INK2);
        head.setPadding(dp(D6), 0, dp(D6), dp(D12));
        body.addView(head);
        JSONArray ch = node.optJSONArray("children");
        if (ch != null) {
            for (int i = 0; i < ch.length(); i++) {
                JSONObject c = ch.optJSONObject(i);
                if (c != null) body.addView(bigCard(c));
            }
        }
        JSONArray lk = node.optJSONArray("links");
        if (lk != null) {
            for (int i = 0; i < lk.length(); i++) {
                JSONObject c = lk.optJSONObject(i);
                if (c != null) body.addView(linkCard(c));
            }
        }
        JSONArray br = node.optJSONArray("brands");
        if (br != null && br.length() > 0) body.addView(brandPills(br));
        View fr = filterRow(node.optJSONArray("filters"), false);
        if (fr != null) body.addView(fr);
        col.addView(body);
        root.addView(sc, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private static String enc(String s) {
        try { return java.net.URLEncoder.encode(s, "UTF-8"); } catch (Exception e) { return s; }
    }


    // second pill row: the store's own attribute / sub-collections for this section
    private View filterRow(JSONArray arr, boolean padded) {
        if (arr == null || arr.length() == 0) return null;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        TextView h = tv("تصفية بالمواصفات", T_META, MUT);
        h.setPadding(dp(D6), dp(D6), dp(D6), dp(D8));
        box.addView(h);
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        for (int i = 0; i < arr.length(); i++) {
            final JSONObject f = arr.optJSONObject(i);
            if (f == null) continue;
            TextView pill = tv(f.optString("title", ""), T_SMALL, INK2);
            pill.setBackground(card(SURF, RULE, R_PILL));
            pill.setPadding(dp(D14), dp(D7), dp(D14), dp(D7));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.setMarginStart(dp(D8));
            pill.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { openPill(f); }
            });
            row.addView(pill, lp);
        }
        hs.addView(row);
        box.addView(hs);
        if (padded) box.setPadding(dp(D10), dp(D8), dp(D10), 0);
        return box;
    }

    // opening a pill keeps the row it came from, so he can hop between them;
    // a pill that has its own sub-collections shows those instead, as the store nests them
    private void openPill(JSONObject pill) {
        String handle = pill.optString("handle", "");
        if (handle.length() == 0) return;
        if (screen == LIST) listStack.add(new ListState(secTitle, secKey, secColls, secFilters));
        JSONArray kids = pill.optJSONArray("filters");
        if (kids != null && kids.length() > 0) secFilters = kids;
        JSONArray colls = new JSONArray();
        try {
            JSONObject c = new JSONObject();
            c.put("handle", handle);
            c.put("label", pill.optString("title", ""));
            colls.put(c);
        } catch (Exception e) { }
        openSection(pill.optString("title", ""), handle, colls);
    }

    private View brandPills(JSONArray brands) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        TextView h = tv("تصفية بالمصنع", T_META, MUT);
        h.setPadding(dp(D6), dp(D6), dp(D6), dp(D8));
        box.addView(h);
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        for (int i = 0; i < brands.length(); i++) {
            final JSONObject b = brands.optJSONObject(i);
            if (b == null) continue;
            TextView pill = tv(b.optString("title", ""), T_SMALL, INK2);
            pill.setBackground(card(SURF, RULE, R_PILL));
            pill.setPadding(dp(D14), dp(D7), dp(D14), dp(D7));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.setMarginStart(dp(D8));
            pill.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { openNode(b); }
            });
            row.addView(pill, lp);
        }
        hs.addView(row);
        box.addView(hs);
        return box;
    }

}
