package com.nafez.app;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Camera;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * شاشة الكاميرا: صورة واحدة -> باركود (لو موجود) -> OCR للإطار كامل -> مطابقة كل سطر.
 * كذا علبة في صورة واحدة = كذا نتيجة، كل واحدة بسعرها.
 */
public final class CameraActivity extends Activity implements SurfaceHolder.Callback {

    static final String EXTRA_BARCODE_ONLY = "barcode_only";
    private static final int REQ_CAM = 7101;
    private static final int REQ_PICK = 7102;
    // الإطار: نفس النسب بتتطبق على المعاينة وعلى الصورة الملتقطة
    static final float F_L = 0.07f, F_T = 0.28f, F_R = 0.93f, F_B = 0.70f;

    private Camera camera;
    private SurfaceView preview;
    private FrameLayout root;
    private LinearLayout results;
    private TextView status;
    private ProgressBar busy;
    private Button shoot, close;
    private boolean barcodeOnly = false;
    private boolean multiMode = false;
    private FrameView frameView;
    private java.util.List<Mlkit.Blk> lastBlocks;
    private boolean shooting = false;
    private int cameraId = 0;
    private int orientationDeg = 0;

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        barcodeOnly = getIntent() != null && getIntent().getBooleanExtra(EXTRA_BARCODE_ONLY, false);
        root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        setContentView(root);

        preview = new SurfaceView(this);
        preview.getHolder().addCallback(this);
        root.addView(preview, new FrameLayout.LayoutParams(-1, -1));
        frameView = new FrameView(this);
        frameView.setClickable(false);
        frameView.setFocusable(false);
        root.addView(frameView, new FrameLayout.LayoutParams(-1, -1));

        // شريط علوي
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setBackgroundColor(0xCC000000);
        top.setPadding(dp(12), dp(10), dp(12), dp(10));
        top.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        close = new Button(this);
        close.setText("إلغاء");
        close.setAllCaps(false);
        close.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { finish(); } });
        top.addView(close);
        Button modeBtn = new Button(this);
        modeBtn.setText("علبة واحدة");
        modeBtn.setAllCaps(false);
        modeBtn.setTextSize(13);
        final Button mb = modeBtn;
        modeBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                multiMode = !multiMode;
                mb.setText(multiMode ? "أكتر من علبة" : "علبة واحدة");
                if (frameView != null) frameView.multi = multiMode;
                if (frameView != null) frameView.invalidate();
                status.setText(multiMode
                        ? "صوّر كل العلب في إطار واحد — هنقول لقينا إيه وم لقيناش إيه"
                        : "حط اسم العلبة جوّه الإطار");
            }
        });
        top.addView(modeBtn);
        status = new TextView(this);
        status.setText(barcodeOnly ? "وجّه الكاميرا ناحية الباركود" : "قرّب الكاميرا من اسم الدوا على العلبة");
        status.setTextColor(Color.WHITE);
        status.setTextSize(15);
        status.setPadding(dp(12), 0, 0, 0);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, -2, 1f);
        top.addView(status, slp);
        root.addView(top, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        // زرار التصوير + النتائج
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setBackgroundColor(0xCC000000);
        bottom.setPadding(dp(12), dp(10), dp(12), dp(14));
        bottom.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        busy = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        busy.setIndeterminate(true);
        busy.setVisibility(View.GONE);
        bottom.addView(busy, new LinearLayout.LayoutParams(-1, dp(4)));

        shoot = new Button(this);
        shoot.setText("صوّر");
        shoot.setAllCaps(false);
        shoot.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { capture(); } });
        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.addView(shoot, new LinearLayout.LayoutParams(0, dp(52), 2f));
        Button pick = new Button(this);
        pick.setText("من المعرض");
        pick.setAllCaps(false);
        pick.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { pickFromGallery(); }
        });
        btnRow.addView(pick, new LinearLayout.LayoutParams(0, dp(52), 1f));
        bottom.addView(btnRow, new LinearLayout.LayoutParams(-1, -2));

        results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        results.setVisibility(View.GONE);
        bottom.addView(results);

        root.addView(bottom, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
    }

    private int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    // ---------- الكاميرا ----------
    public void surfaceCreated(SurfaceHolder h) { openCamera(h); }

    public void surfaceChanged(SurfaceHolder h, int f, int w, int ht) {
        if (camera != null) {
            try { camera.stopPreview(); } catch (Throwable ignored) { }
            try { camera.setPreviewDisplay(h); camera.startPreview(); } catch (Throwable ignored) { }
        }
    }

    public void surfaceDestroyed(SurfaceHolder h) { releaseCamera(); }

    private void openCamera(SurfaceHolder h) {
        if (camera != null) return;   // مفتوحة خلاص: مانفتحهاش مرتين
        try {
            cameraId = 0;
            Camera.CameraInfo info = new Camera.CameraInfo();
            Camera.getCameraInfo(cameraId, info);
            orientationDeg = info.orientation;
            camera = Camera.open(cameraId);
        } catch (Throwable e) {
            status.setText("مش قادرين نفتح الكاميرا: " + e.getClass().getSimpleName());
            return;
        }
        try {
            Camera.Parameters p = camera.getParameters();
            List<String> focus = p.getSupportedFocusModes();
            if (focus != null && focus.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE))
                p.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
            else if (focus != null && focus.contains(Camera.Parameters.FOCUS_MODE_AUTO))
                p.setFocusMode(Camera.Parameters.FOCUS_MODE_AUTO);
            Camera.Size best = null;
            List<Camera.Size> sizes = p.getSupportedPictureSizes();
            if (sizes != null) {
                for (int i = 0; i < sizes.size(); i++) {
                    Camera.Size s = sizes.get(i);
                    int px = s.width * s.height;
                    if (px <= 1600 * 1200 && (best == null || px > best.width * best.height)) best = s;
                }
                if (best != null) p.setPictureSize(best.width, best.height);
            }
            camera.setParameters(p);
        } catch (Throwable ignored) { }
        try {
            camera.setDisplayOrientation(displayRotation());
            camera.setPreviewDisplay(h);
            camera.startPreview();
        } catch (Throwable e) {
            status.setText("مش قادرين نعرض الصورة: " + e.getClass().getSimpleName());
        }
    }

    /** دوران المعاينة/الصورة بالنسبة لاتجاه الشاشة الحالي. */
    private int displayRotation() {
        try {
            int deg;
            switch (getWindowManager().getDefaultDisplay().getRotation()) {
                case android.view.Surface.ROTATION_90: deg = 90; break;
                case android.view.Surface.ROTATION_180: deg = 180; break;
                case android.view.Surface.ROTATION_270: deg = 270; break;
                default: deg = 0; break;
            }
            return (orientationDeg - deg + 360) % 360;
        } catch (Throwable e) {
            return 0;
        }
    }

    private static Bitmap rotate(Bitmap src, int deg) {
        if (deg == 0) return src;
        Matrix m = new Matrix();
        m.postRotate(deg);
        Bitmap out = Bitmap.createBitmap(src, 0, 0, src.getWidth(), src.getHeight(), m, true);
        if (out != src) src.recycle();
        return out;
    }

    private void releaseCamera() {
        if (camera != null) {
            try { camera.stopPreview(); } catch (Throwable ignored) { }
            try { camera.release(); } catch (Throwable ignored) { }
            camera = null;
        }
    }

    protected void onResume() {
        super.onResume();
        if (checkSelfPermission(android.Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.CAMERA}, REQ_CAM);
        } else if (camera == null && preview != null) {
            // رجع من تطبيق تاني: الكاميرا اتقفلت في onPause ولازم تتفتح تاني
            try {
                if (preview.getHolder().getSurface() != null && preview.getHolder().getSurface().isValid()) {
                    openCamera(preview.getHolder());
                }
            } catch (Throwable ignored) {
            }
        }
    }

    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        if (code == REQ_CAM) {
            if (res.length > 0 && res[0] != PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "التطبيق محتاج إذن الكاميرا عشان يقرا اسم الدوا.", Toast.LENGTH_LONG).show();
                finish();
            } else if (preview != null && camera == null) {
                openCamera(preview.getHolder());
            }
        }
    }

    protected void onPause() { super.onPause(); releaseCamera(); }

    // ---------- التصوير ----------
    private void capture() {
        if (camera == null || shooting) return;
        shooting = true;
        busy.setVisibility(View.VISIBLE);
        shoot.setEnabled(false);
        status.setText("بنقرا الصورة…");
        try {
            camera.takePicture(null, null, new Camera.PictureCallback() {
                public void onPictureTaken(byte[] data, Camera cam) {
                    releaseCamera();
                    recognise(data);
                }
            });
        } catch (Throwable e) {
            shooting = false;
            busy.setVisibility(View.GONE);
            shoot.setEnabled(true);
            status.setText("التصوير ماحصلش: " + e.getClass().getSimpleName());
        }
    }

    /** اختيار صورة من المعرض — نفس خط القراية بالظبط، الصورة بس من مكان تاني. */
    private void pickFromGallery() {
        try {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("image/*");
            i.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(Intent.createChooser(i, "اختار صورة العلبة"), REQ_PICK);
        } catch (Throwable e) {
            Toast.makeText(this, "مفيش تطبيق معرض على الجهاز", Toast.LENGTH_LONG).show();
        }
    }

    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_PICK || res != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        status.setText("بنقرا الصورة…");
        busy.setVisibility(View.VISIBLE);
        new Thread(new Runnable() {
            public void run() {
                Bitmap b = null;
                try {
                    b = decodeUri(uri);
                } catch (Throwable e) {
                    b = null;
                }
                if (b == null) {
                    busy.setVisibility(View.GONE);
                    status.setText("الصورة دي مش مقروءة — جرّب صورة تانية");
                    return;
                }
                recognise(null, b);
            }
        }).start();
    }

    /** فك ترميز صورة من المعرض بمقاس معقول (مش الذاكرة كلها). */
    private Bitmap decodeUri(Uri uri) throws Exception {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        InputStream in = getContentResolver().openInputStream(uri);
        BitmapFactory.decodeStream(in, null, o);
        in.close();
        int sample = 1;
        int big = Math.max(o.outWidth, o.outHeight);
        while (big / sample > 2400) sample *= 2;
        BitmapFactory.Options o2 = new BitmapFactory.Options();
        o2.inSampleSize = sample;
        in = getContentResolver().openInputStream(uri);
        Bitmap b = BitmapFactory.decodeStream(in, null, o2);
        in.close();
        return b;
    }

    private void recognise(final byte[] jpeg) { recognise(jpeg, null); }

    private void recognise(final byte[] jpeg, final Bitmap source) {
        new Thread(new Runnable() {
            public void run() {
                final ArrayList<DrugDb.Drug> found = new ArrayList<DrugDb.Drug>();
                final java.util.HashMap<Integer, String> why = new java.util.HashMap<Integer, String>();
                confidentHit = false;
                alternatives = false;
                queryUsed = "";
                ocrInfo = "";
                lastBlocks = null;
                String note = "";
                String ocrText = "";
                try {
                    Bitmap bmp;
                    if (source != null) {
                        // صورة من المعرض: مفيش دوران شاشة، ومفيش باركود إجباري
                        bmp = scale(source, 1600);
                        if (!multiMode) bmp = cropFrame(bmp);
                    } else {
                        bmp = decodeJpeg(jpeg);
                        if (bmp == null) throw new IllegalStateException("الصورة مش مقروءة");
                        bmp = rotate(bmp, displayRotation());
                        bmp = scale(bmp, 1600);
                        // علبة واحدة: بنقرا الإطار بس — المنطقة اللي المستخدم حط العلبة فيها
                        if (!multiMode) bmp = cropFrame(bmp);
                    }

                    // 1) الباركود الأول لو موجود
                    String code = Barcode.read(bmp);
                    if (code.length() > 0) {
                        DrugDb db = Pharmacy.db(CameraActivity.this);
                        String[] vs = Barcode.variants(code);
                        for (int i = 0; i < vs.length && found.isEmpty(); i++) {
                            DrugDb.Drug d = db.byBarcode(vs[i]);
                            if (d != null) found.add(d);
                        }
                        if (found.isEmpty()) note = "الباركود " + code + " مش موجود في القاعدة";
                    }
                    if (barcodeOnly && !found.isEmpty()) {
                        show(found, note, "", why);
                        return;
                    }
                    if (found.isEmpty()) {
                        // 2) OCR للإطار كامل
                        Ocr ocr = Pharmacy.ocr(CameraActivity.this);
                        if (!ocr.ready()) {
                            note = "محرك القراءة مش جاهز: " + ocr.error();
                            show(found, note, "", why);
                            return;
                        }
                        Ocr.Result r = ocr.read(bmp);
                        lastBlocks = r.blocks;
                        // البراند = أطول بلوك حروف (مش أعلى ثقة)، من بلوكات ML Kit
                        Brand.Pick bp = Brand.pick(r.blocks);
                        String brandLine = bp.text;
                        String readText = (brandLine.length() > 0 ? brandLine + "\n" : "") + r.text;
                        ocrText = readText;
                        ocrInfo = "اتقرا باتجاه " + r.rotation + "° وثقة " + r.conf
                                + (brandLine.length() > 0 ? " · البراند: " + brandLine + " (h=" + bp.h + ")" : "");
                        // تشخيص: بلوكات ML Kit بارتفاع الحروف والثقة — بتظهر على الشاشة وفي logcat
                        String mlDump = r.blockDump(8);
                        if (mlDump.length() > 0) {
                            ocrText = (ocrText + "\n--- ML Kit ---\n" + mlDump).trim();
                            android.util.Log.i("NAFEZ-MLKIT", mlDump);
                        } else if (ocr.mlkitError().length() > 0) {
                            ocrText = (ocrText + "\nML Kit: " + ocr.mlkitError()).trim();
                        }
                        DrugIndex ix = Pharmacy.index();
                        // أكتر من علبة: كل مجموعة بلوكات = علبة، وبنقول لقينا إيه وم لقيناش إيه
                        java.util.ArrayList<String> missing = new java.util.ArrayList<String>();
                        if (ix == null) {
                            note = "قاعدة الأدوية لسه بتتجهز — جرّب بعد شوية";
                        } else if (brandLine.length() == 0 && !looksReadable(r.text)) {
                            // (3) الاسم ماتقراش: ممنوع نقول إن الدوا مش في القاعدة
                            note = "مقدرتش أقرا اسم الدوا — قرّب الكاميرا من الاسم أو صوّر تاني";
                        } else {
                            matchLines(ix, readText, found, why);
                            // محاولة تانية: علب كتير مكتوبة أبيض على لون غامق
                            if (found.isEmpty()) {
                                Bitmap invBmp = invert(bmp);
                                Ocr.Result inv = ocr.read(invBmp);
                                if (invBmp != bmp) invBmp.recycle();
                                ocrText = (ocrText + "\n" + inv.text).trim();
                                matchLines(ix, inv.text, found, why);
                            }
                            // محاولة تالتة: وسط الصورة مكبّر (لو الاسم صغير أو بعيد)
                            if (found.isEmpty()) {
                                Bitmap cropBmp = centerCrop(bmp);
                                Ocr.Result crop = ocr.read(cropBmp);
                                if (cropBmp != bmp) cropBmp.recycle();
                                ocrText = (ocrText + "\n" + crop.text).trim();
                                matchLines(ix, crop.text, found, why);
                            }

                        }
                    }
                } catch (Throwable e) {
                    note = "حصلت مشكلة: " + e.getClass().getSimpleName();
                }
                if (multiMode) {
                    java.util.List<String> cands = Brand.candidates(lastBlocks, 6);
                    java.util.ArrayList<String> miss = new java.util.ArrayList<String>();
                    DrugIndex ix2 = Pharmacy.index();
                    if (ix2 != null) {
                        for (int i = 0; i < cands.size(); i++) {
                            String c = cands.get(i);
                            int before = found.size();
                            matchLines(ix2, c, found, why);
                            if (found.size() == before && c.length() > 1) miss.add(c);
                        }
                    }
                    if (!miss.isEmpty()) {
                        StringBuilder sb = new StringBuilder("ملقيناش: ");
                        for (int i = 0; i < miss.size() && i < 4; i++) {
                            if (i > 0) sb.append("، ");
                            sb.append(miss.get(i));
                        }
                        note = sb.toString();
                    }
                }
                if (found.isEmpty() && note.length() == 0 && looksReadable(ocrText)) {
                    // (2) اتقرا فعلاً ومش موجود: بنقول قرينا إيه بالظبط
                    String read = firstReadableLine(ocrText);
                    note = read.length() > 0
                            ? "قريت «" + read + "» بس مش موجود في قاعدة الأدوية"
                            : "قريت النص بس مفيش دوا مطابق في قاعدة الأدوية";
                }
                show(found, note, ocrText, why);
            }
        }).start();
    }

    /** مطابقة سطور نص الـOCR مع الفهرس، وإضافة الأدوية اللي اتلاقت. */
    /** أول نتيجة: مطابقة مؤكدة (براند أو جملة مادة فعالة) ولا مجرد احتمال. */
    private boolean confidentHit = false;
    /** النتايج دي بديل بنفس المكونات، مش نفس الدوا */
    private boolean alternatives = false;
    /** الاستعلام اللي اتبحث بيه فعلاً — بيظهر تحت النتيجة */
    private String queryUsed = "";
    /** اتجاه الصورة وثقة القراية — بيظهروا تحت النتيجة */
    private String ocrInfo = "";

    /**
     * اختيار الاستعلام قبل أي بحث: البراند هو المفتاح، مش أي سطر بيرجّع نتايج.
     * الفئات (مكمل غذائي)، المصانع (APEX, Orchidia)، الأملاح (صوديوم)،
     * والتركيزات (0.2%، 30 قرص) ممنوعة تبقى مفتاح بحث.
     */
    /**
     * الاختيار بقى في DrugIndex.pickQueries: البراند أولاً، وبعده جملة المكونات،
     * والفئات/المصانع/الأشكال/الأعداد ممنوعة تبقى استعلام في أي لغة.
     */
    private static boolean looksReadable(String text) { return DrugIndex.looksReadable(text); }

    /** أول سطر مقروء فعلاً (بنعرضه في رسالة «مش موجود») — أطول 40 حرف. */
    private static String firstReadableLine(String text) {
        if (text == null) return "";
        String[] ls = text.split("\n");
        for (int i = 0; i < ls.length; i++) {
            String t = ls[i].trim();
            if (t.startsWith("---")) break;
            if (t.length() >= 4 && DrugIndex.looksReadable(t)) {
                return t.length() > 40 ? t.substring(0, 40) : t;
            }
        }
        return "";
    }

    private void matchLines(DrugIndex ix, String text, List<DrugDb.Drug> found, java.util.Map<Integer, String> why) {
        String[] queries = DrugIndex.pickQueries(ix, text);
        for (int i = 0; i < queries.length && found.size() < 6; i++) {
            java.util.List<DrugIndex.Hit> hits = ix.searchLineList(queries[i], 1.6f, 3);
            if (hits.isEmpty()) continue;
            boolean brandQuery = found.isEmpty() && i == 0;
            for (int k = 0; k < hits.size(); k++) {
                DrugDb.Drug d = Pharmacy.db(this).byId(hits.get(k).id);
                if (d != null && !has(found, d.id)) {
                    if (found.isEmpty()) confidentHit = hits.get(k).confident && brandQuery;
                    found.add(d);
                    why.put(d.id, queries[i]);
                }
            }
            if (!found.isEmpty()) {
                alternatives = !confidentHit;
                queryUsed = queries[i];
                return;
            }
        }
    }



    /** نسخة معكوسة (نص أبيض على خلفية غامقة). */
    private static Bitmap invert(Bitmap src) {
        int w = src.getWidth(), h = src.getHeight();
        int[] px = new int[w * h];
        src.getPixels(px, 0, w, 0, 0, w, h);
        for (int i = 0; i < px.length; i++) {
            int v = px[i];
            int r = 255 - ((v >> 16) & 0xFF), g = 255 - ((v >> 8) & 0xFF), b = 255 - (v & 0xFF);
            px[i] = 0xFF000000 | (r << 16) | (g << 8) | b;
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888);
    }

    /** وسط الصورة مكبّر 1.5 مرة. */
    private static Bitmap centerCrop(Bitmap src) {
        int w = src.getWidth(), h = src.getHeight();
        int cw = (int) (w * 0.66f), ch = (int) (h * 0.66f);
        int x = (w - cw) / 2, y = (h - ch) / 2;
        Bitmap crop = Bitmap.createBitmap(src, x, y, cw, ch);
        Bitmap out = Bitmap.createScaledBitmap(crop, (int) (cw * 1.5f), (int) (ch * 1.5f), true);
        if (crop != out) crop.recycle();
        return out;
    }

    /** سطر أرقام وأسعار مش اسم دوا */
    private static boolean mostlyDigits(String s) {
        int d = 0, t = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == ' ') continue;
            t++;
            if ((c >= '0' && c <= '9') || (c >= 0x0660 && c <= 0x0669)) d++;
        }
        return t > 0 && d * 2 > t;
    }

    private static boolean has(List<DrugDb.Drug> l, int id) {
        for (int i = 0; i < l.size(); i++) if (l.get(i).id == id) return true;
        return false;
    }

    /** فك الصورة على قد الحاجة: صورة 12 ميجا بكسل بتاخد 48 ميجا في الرام لو فكّناها كاملة */
    private static Bitmap decodeJpeg(byte[] jpeg) {
        BitmapFactory.Options probe = new BitmapFactory.Options();
        probe.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length, probe);
        int sample = 1;
        int big = Math.max(probe.outWidth, probe.outHeight);
        while (big > 0 && big / sample > 2400) sample *= 2;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = sample;
        return BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length, o);
    }

    private static Bitmap scale(Bitmap b, int max) {
        int w = b.getWidth(), h = b.getHeight();
        int big = Math.max(w, h);
        if (big <= max) return b;
        float k = (float) max / big;
        Bitmap out = Bitmap.createScaledBitmap(b, Math.max(1, (int) (w * k)), Math.max(1, (int) (h * k)), true);
        if (out != b) b.recycle();
        return out;
    }

    private void show(final List<DrugDb.Drug> found, final String note, final String ocrText, final java.util.Map<Integer, String> why) {
        runOnUiThread(new Runnable() {
            public void run() {
                shooting = false;
                busy.setVisibility(View.GONE);
                results.removeAllViews();
                results.setVisibility(View.VISIBLE);
                if (found.isEmpty()) {
                    status.setText(note.length() > 0 ? note
                            : "مش عارفين نحدد الدوا — صوّر تاني بحيث اسم العلبة يبان، أو اكتب الاسم في البحث");
                    shoot.setText("صوّر تاني");
                    shoot.setEnabled(true);
                    addText(ocrText.length() > 0 ? "النص اللي اتقرا: " + shorten(ocrText) : "", 11, 0xFFAAAAAA);
                    if (queryUsed.length() > 0) addText("اللي بحثنا بيه: " + queryUsed, 11, 0xFFAAAAAA);
                    if (ocrInfo.length() > 0) addText(ocrInfo, 11, 0xFFAAAAAA);
                    return;
                }
                if (confidentHit && !alternatives) {
                    status.setText(found.size() == 1 ? "لاقينا الدوا" : "لاقينا " + found.size() + " أدوية");
                if (ocrText.length() > 0) addText("النص اللي اتقرا: " + shorten(ocrText), 11, 0xFFAAAAAA);
                if (ocrInfo.length() > 0) addText(ocrInfo, 11, 0xFFAAAAAA);
                if (queryUsed.length() > 0) addText("اللي بحثنا بيه: " + queryUsed, 11, 0xFFAAAAAA);
                } else {
                    status.setText("منتجات بنفس المكونات، مش نفس الدوا — اتأكد من الاسم قبل ما تعتمد عليها");
                }
                for (int i = 0; i < found.size(); i++) {
                    final DrugDb.Drug d = found.get(i);
                    LinearLayout row = new LinearLayout(CameraActivity.this);
                    row.setOrientation(LinearLayout.VERTICAL);
                    row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
                    row.setPadding(dp(8), dp(8), dp(8), dp(8));
                    GradientDrawable bg = new GradientDrawable();
                    bg.setColor(0xFF151515);
                    bg.setCornerRadius(dp(12));
                    row.setBackground(bg);
                    TextView name = new TextView(CameraActivity.this);
                    name.setText(d.title());
                    name.setTextColor(Color.WHITE);
                    name.setTextSize(16);
                    row.addView(name);
                    TextView price = new TextView(CameraActivity.this);
                    price.setText(d.priceText());
                    price.setTextColor(0xFFFFC857);
                    price.setTextSize(16);
                    row.addView(price);
                    String src = why == null ? null : why.get(d.id);
                    if (src != null && src.length() > 0) {
                        TextView w = new TextView(CameraActivity.this);
                        w.setText("اتقرا: " + (src.length() > 40 ? src.substring(0, 40) + "…" : src));
                        w.setTextColor(0xFF9AA0B0);
                        w.setTextSize(11);
                        row.addView(w);
                    }
                    row.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            Intent i = new Intent(CameraActivity.this, MainActivity.class);
                            i.putExtra("drug_id", d.id);
                            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                            startActivity(i);
                            finish();
                        }
                    });
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                    lp.bottomMargin = dp(6);
                    results.addView(row, lp);
                }
                Button again = new Button(CameraActivity.this);
                again.setText("صوّر تاني");
                again.setAllCaps(false);
                again.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { recreate(); } });
                results.addView(again, new LinearLayout.LayoutParams(-1, dp(48)));
                if (note.length() > 0) addText(note, 12, 0xFFFFB4B4);
            }
        });
    }

    private void addText(String s, int size, int color) {
        if (s.length() == 0) return;
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setPadding(0, dp(6), 0, dp(6));
        results.addView(t);
    }

    private static String shorten(String s) {
        String t = s.replace("\n", " · ");
        return t.length() > 700 ? t.substring(0, 700) + "…" : t;
    }

    /** بنقرا الإطار بس: المنطقة اللي المستخدم حط اسم العلبة فيها. */
    private static Bitmap cropFrame(Bitmap src) {
        if (src == null) return null;
        int w = src.getWidth(), h = src.getHeight();
        int x = (int) (w * F_L), y = (int) (h * F_T);
        int cw = (int) (w * (F_R - F_L)), ch = (int) (h * (F_B - F_T));
        if (cw < 40 || ch < 40 || x + cw > w || y + ch > h) return src;
        Bitmap c = Bitmap.createBitmap(src, x, y, cw, ch);
        Bitmap out = scale(c, 1600);
        if (c != out) c.recycle();
        return out;
    }

    /** إطار المعاينة: مستطيل بحواف مدوّرة + تلميح عربي. */
    static final class FrameView extends View {
        boolean multi = false;
        FrameView(android.content.Context c) { super(c); }

        protected void onDraw(Canvas cv) {
            if (multi) return;
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float l = w * F_L, t = h * F_T, r = w * F_R, b = h * F_B;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(4f);
            p.setColor(0xF2FFFFFF);
            float rad = Math.min(28f, (b - t) / 4f);
            cv.drawRoundRect(new RectF(l, t, r, b), rad, rad, p);
            Paint sh = new Paint(Paint.ANTI_ALIAS_FLAG);
            sh.setColor(0x33000000);
            cv.drawRect(0, 0, w, t, sh);
            cv.drawRect(0, b, w, h, sh);
            Paint tx = new Paint(Paint.ANTI_ALIAS_FLAG);
            tx.setColor(0xFFFFFFFF);
            tx.setTextSize(Math.max(28f, h * 0.030f));
            tx.setTextAlign(Paint.Align.CENTER);
            tx.setShadowLayer(6f, 0f, 2f, 0xFF000000);
            cv.drawText("حط اسم العلبة جوّه الإطار", w / 2f, Math.max(tx.getTextSize(), t - 14f), tx);
        }
    }
}
