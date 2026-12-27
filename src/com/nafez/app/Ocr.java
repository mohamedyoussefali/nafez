package com.nafez.app;

import android.content.Context;
import android.graphics.Bitmap;

import com.googlecode.tesseract.android.TessBaseAPI;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import android.graphics.Matrix;

import java.util.ArrayList;
import java.util.List;

/**
 * OCR أوفلاين: Tesseract بموديلين عربي وإنجليزي، بيتحطوا في مجلد التطبيق أول مرة.
 * بنقرا الإطار كامل (مفيش كشف أجسام) وبنطلّع السطور، وكل سطر بيتطابق لوحده.
 */
final class Ocr {

    private static final String[] FILES = {"ara.traineddata", "eng.traineddata"};
    private static final String LANG = "ara+eng";

    private TessBaseAPI api;      // ara+eng (الافتراضي)
    private TessBaseAPI apiAr;    // عربي لوحده
    private TessBaseAPI apiEn;    // إنجليزي لوحده
    private boolean ready = false;
    private String err = "";

    String error() { return err; }
    boolean ready() { return ready; }

    /** يجهّز المحرك. بيرجّع false لو فشل، والسبب في error(). */
    synchronized boolean init(Context c) {
        if (api != null) return ready;
        try {
            File root = c.getFilesDir();
            File dir = new File(root, "tessdata");
            if (!dir.exists() && !dir.mkdirs()) throw new IllegalStateException("مش قادرين نعمل مجلد tessdata");
            for (int i = 0; i < FILES.length; i++) {
                File f = new File(dir, FILES[i]);
                if (!f.exists() || f.length() < 100000) copy(c, "tessdata/" + FILES[i], f);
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
                apiEn = new TessBaseAPI();
                if (!apiEn.init(root.getAbsolutePath(), "eng", TessBaseAPI.OEM_LSTM_ONLY)) apiEn = null;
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
    }

    /** يقرا صورة ويرجّع السطور. conf = ثقة Tesseract للسطر (0-100). */
    synchronized Result read(Bitmap bmp) {
        long t0 = System.currentTimeMillis();
        if (!ready || api == null) return new Result();
        Result best = null;
        int bestRot = 0;
        // العلبة على الترابيزة ممكن تبقى في أي اتجاه: بنقرا الأربع اتجاهات
        // وبناخد الأعلى ثقة. المحركين مع بعض (عربي + إنجليزي) في كل اتجاه.
        for (int i = 0; i < 4; i++) {
            int rot = i * 90;
            Bitmap frame = rot == 0 ? bmp : rotate(bmp, rot);
            Result merged = merge(
                    apiAr == null ? null : readOne(apiAr, frame),
                    apiEn == null ? null : readOne(apiEn, frame));
            if (frame != bmp) frame.recycle();
            if (merged == null) continue;
            if (best == null || merged.conf > best.conf) { best = merged; bestRot = rot; }
            // قراية واضحة: مش محتاجين نلف أكتر
            if (best.conf >= 70 && best.text.trim().length() >= 10) break;
        }
        if (best == null) best = new Result();
        best.rotation = bestRot;

        // ثقة ضعيفة: جرّب مرة على وسط الصورة مكبّر بنفس الاتجاه
        if (best.conf < 60 || best.text.trim().length() < 12) {
            Bitmap up = upscaleCenter(bmp, 1800);
            if (up != null) {
                Bitmap frame = bestRot == 0 ? up : rotate(up, bestRot);
                Result merged = merge(
                        apiAr == null ? null : readOne(apiAr, frame),
                        apiEn == null ? null : readOne(apiEn, frame));
                if (frame != up && frame != bmp) frame.recycle();
                if (up != bmp) up.recycle();
                if (merged != null && merged.conf > best.conf + 3) {
                    merged.rotation = bestRot;
                    best = merged;
                }
            }
        }
        best.ms = System.currentTimeMillis() - t0;
        return best;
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
