package com.nafez.app;

import android.content.Context;
import android.graphics.Bitmap;

import com.googlecode.tesseract.android.TessBaseAPI;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;

import java.util.ArrayList;
import java.util.List;

/**
 * OCR أوفلاين: Tesseract بموديلين عربي وإنجليزي، بيتحطوا في مجلد التطبيق أول مرة.
 * بنقرا الإطار كامل (مفيش كشف أجسام) وبنطلّع السطور، وكل سطر بيتطابق لوحده.
 */
final class Ocr {

    private static final String[] FILES = {"ara.traineddata"};
    private static final String LANG = "ara";
    private static final String MODELS_MARK = "models-best-v1";

    private TessBaseAPI api;      // ara+eng (الافتراضي)
    private TessBaseAPI apiAr;    // عربي لوحده
    private TessBaseAPI apiEn;    // إنجليزي لوحده
    private boolean ready = false;
    private String err = "";
    private Context ctx;
    private Result mlBlocks;
    private String mlErr = "";
    String mlkitError() { return mlErr; }

    String error() { return err; }
    boolean ready() { return ready; }

    /** يجهّز المحرك. بيرجّع false لو فشل، والسبب في error(). */
    synchronized boolean init(Context c) {
        if (api != null) return ready;
        ctx = c;
        try {
            File root = c.getFilesDir();
            File dir = new File(root, "tessdata");
            if (!dir.exists() && !dir.mkdirs()) throw new IllegalStateException("مش قادرين نعمل مجلد tessdata");
            // الموديلات اتغيرت من fast لـbest في 0.11.92: التحديث لازم يستبدل اللي على الجهاز
            // وإلا التطبيق يفضل شغال بالموديلات القديمة اللي اتحطت أول مرة.
            File marker = new File(dir, MODELS_MARK);
            if (!marker.exists()) {
                for (int i = 0; i < FILES.length; i++) {
                    File old = new File(dir, FILES[i]);
                    if (old.exists()) old.delete();
                }
            }
            for (int i = 0; i < FILES.length; i++) {
                File f = new File(dir, FILES[i]);
                if (!f.exists() || f.length() < 100000) {
                    try { copy(c, "tessdata/" + FILES[i], f); }
                    catch (Throwable missing) { android.util.Log.w("NAFEZ", "model asset missing: " + FILES[i]); }
                }
            }
            if (!marker.exists()) {
                FileOutputStream mo = new FileOutputStream(marker);
                mo.write(MODELS_MARK.getBytes("UTF-8"));
                mo.close();
            }
            api = new TessBaseAPI();
            ready = api.init(root.getAbsolutePath(), LANG, TessBaseAPI.OEM_LSTM_ONLY);
            if (!ready) err = "Tesseract.init رجّع false";
            api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO);
            // محركين منفصلين: العربي لوحده بيهري اللاتيني، واللاتيني لوحده بيقرا
            // اسم العلبة الإنجليزي نضيف. بناخد الأحسن ثقة.
            try {
                apiAr = new TessBaseAPI();
                if (!apiAr.init(root.getAbsolutePath(), "ara", TessBaseAPI.OEM_LSTM_ONLY)) apiAr = null;
                else apiAr.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO);
            } catch (Throwable t) { apiAr = null; }
            try {
                // موديل الإنجليزي مش مدمج (ML Kit بيعمل اللاتيني)، بنستخدمه بس لو موجود على الجهاز
                apiEn = new File(dir, "eng.traineddata").exists() ? new TessBaseAPI() : null;
                if (apiEn != null && !apiEn.init(root.getAbsolutePath(), "eng", TessBaseAPI.OEM_LSTM_ONLY)) apiEn = null;
                else apiEn.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO);
            } catch (Throwable t) { apiEn = null; }
        } catch (Throwable e) {
            err = e.getClass().getSimpleName() + ": " + e.getMessage();
            ready = false;
        }
        return ready;
    }

    private static void copy(Context c, String asset, File out) throws Exception {
        InputStream in = c.getAssets().open(asset);
        FileOutputStream fo = new FileOutputStream(out);
        byte[] b = new byte[1 << 16];
        int r;
        while ((r = in.read(b)) > 0) fo.write(b, 0, r);
        fo.flush();
        fo.close();
        in.close();
    }

    static final class Line {
        String text;
        int conf;
        Line(String t, int c) { text = t; conf = c; }
    }

    static final class Result {
        String text = "";
        int conf = 0;
        int rotation = 0;      // الاتجاه اللي اتقرا بيه (0/90/180/270)
        long ms = 0;
        final List<Line> lines = new ArrayList<Line>();
        final List<Mlkit.Blk> blocks = new ArrayList<Mlkit.Blk>();
        /** كل بلوك من ML Kit بسطر: h=ارتفاع الحروف، conf، النص. */
        String blockDump(int max) {
            StringBuilder b = new StringBuilder();
            int n = Math.min(max, blocks.size());
            for (int i = 0; i < n; i++) {
                Mlkit.Blk k = blocks.get(i);
                String t = k.text.replace('\n', ' ').trim();
                if (t.length() > 42) t = t.substring(0, 42);
                b.append("[h=").append(k.h).append(" w=").append(k.w)
                 .append(" c=").append(Math.round(k.conf)).append("] ").append(t).append('\n');
            }
            return b.toString();
        }
    }

    /** يقرا صورة ويرجّع السطور. conf = ثقة Tesseract للسطر (0-100). */
    /**
     * سلم القراية: نفس الصورة بأوضاع ومقاسات مختلفة، وكل النتايج بتتدمج.
     * السبب: Tesseract بيقرا الحروف اللي ارتفاعها بين ~16 و64 بكسل. البراند على علبة
     * قريبة بيكون 200-400 بكسل، فبيتجاهله، بينما الكتابة الصغيرة بتطلع نضيفة.
     */
    synchronized Result read(Bitmap bmp) {
        long t0 = System.currentTimeMillis();
        if (!ready || api == null) return new Result();
        StringBuilder merged = new StringBuilder();
        int bestConf = 0, rot = 0;

        int[] c1 = pass(bmp, merged, 0, false);
        bestConf = Math.max(bestConf, c1[0]);
        // لسه مفيش اسم دوا معقول؟ جرّب الاتجاهات التانية
        if (!hasBrandish(merged.toString())) {
            int[] rots = {90, 180, 270};
            for (int i = 0; i < rots.length; i++) {
                if (hasBrandish(merged.toString())) break;
                int[] c = pass(bmp, merged, rots[i], true);
                if (c[0] > bestConf) { bestConf = c[0]; rot = rots[i]; }
            }
        }
        // ML Kit اللاتيني المدمج: بيقرا البراند اللاتيني اللي Tesseract بيضيّعه،
        // وبيعطينا البلوكات بأبعادها عشان نختار البراند بأكبر ارتفاع حروف.
        // العلبة ممكن تكون نايمة في الإطار، فبنجرّب الأربع اتجاهات لحد ما نلاقي براند.
        try {
            int[] degs = {0, 90, 180, 270};
            java.util.ArrayList<Mlkit.Blk> all = new java.util.ArrayList<Mlkit.Blk>();
            for (int di = 0; di < degs.length; di++) {
                Bitmap base = degs[di] == 0 ? bmp : rotate(bmp, degs[di]);
                Bitmap m1 = variant(base, "as-is", 1600);
                if (base != bmp) base.recycle();
                if (m1 == null) continue;
                List<Mlkit.Blk> bs = Mlkit.blocks(m1);
                if (m1 != bmp) m1.recycle();
                boolean got = false;
                for (int i = 0; i < bs.size(); i++) {
                    Mlkit.Blk k = bs.get(i);
                    String t = k.text == null ? "" : k.text.trim();
                    if (t.length() < 2) continue;
                    if (scriptPurity(t) < 0.85f) continue;
                    if (merged.indexOf(t) < 0) {
                        if (merged.length() > 0) merged.append('\n');
                        merged.append(t);
                    }
                    if (hasBrandish(t)) got = true;
                }
                all.addAll(bs);
                if (got) break;   // لقينا براند في الاتجاه ده، مفيش داعي نلف الباقي
            }
            Result tmp = new Result();
            tmp.blocks.addAll(all);
            mlBlocks = tmp;
        } catch (Throwable t) {
            mlErr = t.getClass().getSimpleName() + ": " + t.getMessage();
        }
        Result out = new Result();
        if (mlBlocks != null) out.blocks.addAll(mlBlocks.blocks);
        out.text = merged.toString().trim();
        out.conf = bestConf;
        out.rotation = rot;
        String[] ls = out.text.split("\n");
        for (int i = 0; i < ls.length; i++) if (ls[i].trim().length() >= 2) out.lines.add(new Line(ls[i].trim(), bestConf));
        out.ms = System.currentTimeMillis() - t0;
        return out;
    }

    /** مجموعة قرايات على اتجاه واحد. cheap=نسخة مختصرة للاتجاهات التانية. */
    private int[] pass(Bitmap bmp, StringBuilder merged, int rot, boolean cheap) {
        int[] out = {0};
        Bitmap frame = rot == 0 ? bmp : rotate(bmp, rot);
        // 1) إنجليزي على الأصل: بيقرا البراند اللاتيني (Polyfresh)
        add(frame, merged, out, apiEn, "as-is", 1600, false);
        // 2) عربي بتباين عالي: بيقرا الأبيض على ألوان غامقة (بولي فريش على تركواز)
        add(frame, merged, out, apiAr, "contrast", 2000, false);
        if (!cheap) {
            // 3) عربي على الأصل: الكتابة العربية العادية
            add(frame, merged, out, apiAr, "as-is", 1600, false);
            // 4) إنجليزي بتباين: بيكمّل سطور زي Eye Lubricant / Sterile
            add(frame, merged, out, apiEn, "contrast", 2000, false);
            // 5-7) شرايط اسم الدوا: العلبة ممكن تكون في أي مكان في الصورة
            add(frame, merged, out, apiEn, "strip1", 2400, false);
            add(frame, merged, out, apiAr, "strip1", 2400, false);
            add(frame, merged, out, apiAr, "strip2", 2400, false);
            add(frame, merged, out, apiEn, "strip3", 2400, false);
        }
        if (frame != bmp) frame.recycle();
        return out;
    }

    private void add(Bitmap src, StringBuilder merged, int[] best, TessBaseAPI engine,
                     String variant, int scale, boolean dummy) {
        if (engine == null) return;
        Bitmap v = variant(src, variant, scale);
        if (v == null) return;
        Result r = readOne(engine, v);
        if (v != src) v.recycle();
        String t = r.text == null ? "" : r.text.trim();
        if (t.length() == 0) return;
        // محرك إنجليزي بيقرا حروف عربية بيطلع خربطة لاتينية — ومحرك عربي بيقرا لاتيني نفس الحكاية.
        // بنقيس نقاء النص: نسبة الحروف من سكربت واحد. النص المخلوط بيتشال.
        float purity = scriptPurity(t);
        boolean arabicText = isMostlyArabic(t);
        if (arabicText && engine == apiEn && purity < 0.85f) return;   // إنجليزي بيقرا عربي
        if (!arabicText && engine == apiAr && purity < 0.85f) return;  // عربي بيقرا لاتيني
        if (merged.indexOf(t) < 0) {
            if (merged.length() > 0) merged.append('\n');
            merged.append(t);
        }
        if (r.conf > best[0]) best[0] = r.conf;
    }

    private static Bitmap variant(Bitmap src, String kind, int scale) {
        Bitmap out = src;
        try {
            if (kind != null && kind.startsWith("strip")) {
                int w = out.getWidth(), h = out.getHeight();
                float y1f = "strip1".equals(kind) ? 0.10f : ("strip2".equals(kind) ? 0.30f : 0.50f);
                float y2f = "strip1".equals(kind) ? 0.40f : ("strip2".equals(kind) ? 0.60f : 0.85f);
                int x1 = (int) (w * 0.05f), y1 = (int) (h * y1f);
                int x2 = (int) (w * 0.98f), y2 = (int) (h * y2f);
                if (x2 - x1 > 10 && y2 - y1 > 10) out = sharpen(Bitmap.createBitmap(out, x1, y1, x2 - x1, y2 - y1));
            } else if ("crop-top".equals(kind)) {
                int w = out.getWidth(), h = out.getHeight();
                int ch = (int) (h * 0.45f);
                out = Bitmap.createBitmap(out, 0, 0, w, ch);
            } else if ("contrast".equals(kind)) {
                Bitmap c = Bitmap.createBitmap(out.getWidth(), out.getHeight(), Bitmap.Config.ARGB_8888);
                Canvas cv = new Canvas(c);
                Paint p = new Paint();
                ColorMatrix cm = new ColorMatrix();
                cm.set(new float[]{2f,0,0,0,-60, 0,2f,0,0,-60, 0,0,2f,0,-60, 0,0,0,1,0});
                p.setColorFilter(new ColorMatrixColorFilter(cm));
                cv.drawBitmap(out, 0, 0, p);
                if (out != src) out.recycle();
                out = c;
            }
            int w = out.getWidth(), h = out.getHeight();
            int big = Math.max(w, h);
            if (big > scale || (kind != null && kind.startsWith("strip"))) {
                float k = (float) scale / big;
                Bitmap sc = Bitmap.createScaledBitmap(out, Math.max(1,(int)(w*k)), Math.max(1,(int)(h*k)), true);
                if (sc != out && out != src) out.recycle();
                out = sc;
            }
            return out;
        } catch (Throwable t) {
            return out;
        }
    }

    /** تحديد الحروف: 3×3 sharpen — ده اللي بيخلي «Polyfresh» تتقرا بدل «Polytre». */
    private static Bitmap sharpen(Bitmap src) {
        try {
            int w = src.getWidth(), h = src.getHeight();
            int[] px = new int[w * h];
            src.getPixels(px, 0, w, 0, 0, w, h);
            int[] out = new int[w * h];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int i = y * w + x;
                    if (x == 0 || y == 0 || x == w - 1 || y == h - 1) { out[i] = px[i]; continue; }
                    int c = px[i];
                    int r = 5 * ((c >> 16) & 255) - ((px[i-1] >> 16) & 255) - ((px[i+1] >> 16) & 255)
                            - ((px[i-w] >> 16) & 255) - ((px[i+w] >> 16) & 255);
                    int g = 5 * ((c >> 8) & 255) - ((px[i-1] >> 8) & 255) - ((px[i+1] >> 8) & 255)
                            - ((px[i-w] >> 8) & 255) - ((px[i+w] >> 8) & 255);
                    int b = 5 * (c & 255) - (px[i-1] & 255) - (px[i+1] & 255)
                            - (px[i-w] & 255) - (px[i+w] & 255);
                    out[i] = 0xFF000000 | (clamp(r) << 16) | (clamp(g) << 8) | clamp(b);
                }
            }
            Bitmap res = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            res.setPixels(out, 0, w, 0, 0, w, h);
            if (res != src) src.recycle();
            return res;
        } catch (Throwable t) {
            return src;
        }
    }

    /** نسبة الحروف اللي من سكربت واحد (عربي أو لاتيني) لكل الحروف. */
    static float scriptPurity(String s) {
        int ar = 0, la = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 0x0621 && c <= 0x064A) ar++;
            else if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) la++;
        }
        int tot = ar + la;
        if (tot == 0) return 0f;
        return Math.max(ar, la) / (float) tot;
    }

    static boolean isMostlyArabic(String s) {
        int ar = 0, la = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 0x0621 && c <= 0x064A) ar++;
            else if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) la++;
        }
        return ar > la;
    }

    private static int clamp(int v) { return v < 0 ? 0 : (v > 255 ? 255 : v); }

    /** النص فيه حاجة تشبه اسم دوا؟ (عشان نعرف نجرب اتجاهات تانية ولا لأ) */
    private static boolean hasBrandish(String text) {
        if (text == null || text.trim().length() < 6) return false;
        String[] toks = text.split("\\s+");
        int long_ = 0;
        for (int i = 0; i < toks.length; i++) {
            int n = 0;
            for (int k = 0; k < toks[i].length(); k++) {
                char c = toks[i].charAt(k);
                if (Character.isLetter(c) || (c >= 0x0621 && c <= 0x064A)) n++;
            }
            if (n >= 4) long_++;
        }
        return long_ >= 2;
    }

    /** دمج نتايج المحركين: النص الأعلى ثقة أساس، وسطور التاني بتتضاف لو مش موجودة. */
    private static Result merge(Result a, Result b) {
        if (a == null) return b;
        if (b == null) return a;
        Result hi = b.conf > a.conf ? b : a;
        Result lo = hi == b ? a : b;
        Result out = new Result();
        out.conf = hi.conf;
        out.text = hi.text;
        for (int i = 0; i < hi.lines.size(); i++) out.lines.add(hi.lines.get(i));
        String lowText = "\n" + lo.text + "\n";
        for (int i = 0; i < lo.lines.size(); i++) {
            String t = lo.lines.get(i).text;
            if (t.length() < 2) continue;
            if (lowText.indexOf("\n" + t + "\n") >= 0) continue;
            if (out.text.indexOf(t) >= 0) continue;
            out.lines.add(lo.lines.get(i));
            out.text = out.text + "\n" + t;
        }
        return out;
    }

    private static Bitmap rotate(Bitmap src, int deg) {
        Matrix m = new Matrix();
        m.postRotate(deg);
        try {
            return Bitmap.createBitmap(src, 0, 0, src.getWidth(), src.getHeight(), m, true);
        } catch (Throwable t) {
            return src;
        }
    }

    private static Result better(Result a, Result b) {
        if (a == null) return b;
        if (b == null) return a;
        return b.conf > a.conf ? b : a;
    }

    private static Result readOne(TessBaseAPI engine, Bitmap bmp) {
        Result out = new Result();
        try {
            engine.setImage(bmp);
            String text = engine.getUTF8Text();
            out.text = text == null ? "" : text;
            out.conf = engine.meanConfidence();
            if (text != null) {
                String[] ls = text.split("\n");
                for (int i = 0; i < ls.length; i++) {
                    String t = ls[i].trim();
                    if (t.length() >= 2) out.lines.add(new Line(t, out.conf));
                }
            }
            engine.clear();
        } catch (Throwable e) {
            out.text = "";
            out.conf = 0;
        }
        return out;
    }

    /** وسط الصورة مكبّر — الاسم غالباً في النص، والتكبير بيساعد الحروف الصغيرة. */
    private static Bitmap upscaleCenter(Bitmap src, int target) {
        try {
            int w = src.getWidth(), h = src.getHeight();
            int cw = (int) (w * 0.7f), ch = (int) (h * 0.55f);
            int x = (w - cw) / 2, y = (int) (h * 0.18f);
            if (cw <= 0 || ch <= 0 || x < 0 || y < 0 || x + cw > w || y + ch > h) return null;
            Bitmap crop = Bitmap.createBitmap(src, x, y, cw, ch);
            float k = (float) target / Math.max(cw, ch);
            if (k < 1f) k = 1f;
            Bitmap out = Bitmap.createScaledBitmap(crop, Math.max(1, (int) (cw * k)), Math.max(1, (int) (ch * k)), true);
            if (crop != out) crop.recycle();
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    synchronized void close() {
        try {
            if (api != null) { api.recycle(); api = null; ready = false; }
        } catch (Throwable ignored) {
        }
    }
}
