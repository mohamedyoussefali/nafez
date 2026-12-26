package com.nafez.app;

import android.content.Context;
import android.graphics.Bitmap;

import com.googlecode.tesseract.android.TessBaseAPI;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * OCR أوفلاين: Tesseract بموديلين عربي وإنجليزي، بيتحطوا في مجلد التطبيق أول مرة.
 * بنقرا الإطار كامل (مفيش كشف أجسام) وبنطلّع السطور، وكل سطر بيتطابق لوحده.
 */
final class Ocr {

    private static final String[] FILES = {"ara.traineddata", "eng.traineddata"};
    private static final String LANG = "ara+eng";

    private TessBaseAPI api;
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
        long ms = 0;
        final List<Line> lines = new ArrayList<Line>();
    }

    /** يقرا صورة ويرجّع السطور. conf = ثقة Tesseract للسطر (0-100). */
    synchronized Result read(Bitmap bmp) {
        Result out = new Result();
        long t0 = System.currentTimeMillis();
        if (!ready || api == null) { out.ms = 0; return out; }
        try {
            api.setImage(bmp);
            String text = api.getUTF8Text();
            out.text = text == null ? "" : text;
            out.conf = api.meanConfidence();
            if (text != null) {
                String[] ls = text.split("\n");
                for (int i = 0; i < ls.length; i++) {
                    String t = ls[i].trim();
                    if (t.length() >= 2) out.lines.add(new Line(t, out.conf));
                }
            }
            api.clear();
        } catch (Throwable e) {
            out.text = "";
        }
        out.ms = System.currentTimeMillis() - t0;
        return out;
    }

    synchronized void close() {
        try {
            if (api != null) { api.recycle(); api = null; ready = false; }
        } catch (Throwable ignored) {
        }
    }
}
