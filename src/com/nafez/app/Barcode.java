package com.nafez.app;

import android.graphics.Bitmap;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.Result;
import com.google.zxing.common.HybridBinarizer;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

/**
 * قراءة الباركود من صورة ثابتة (من غير كاميرا حية).
 * بنقبل الأطوال المختلفة: EAN-13/EAN-8/UPC/Code128/Code39/ITF، لأن الباركود
 * في قاعدة الأدوية مش كله EAN-13.
 */
final class Barcode {

    private Barcode() {}

    static String read(Bitmap bmp) {
        if (bmp == null) return "";
        String s = tryDecode(bmp, false);
        if (s.length() == 0) s = tryDecode(bmp, true);
        return s;
    }

    private static String tryDecode(Bitmap bmp, boolean invert) {
        try {
            int w = bmp.getWidth(), h = bmp.getHeight();
            int[] px = new int[w * h];
            bmp.getPixels(px, 0, w, 0, 0, w, h);
            if (invert) {
                for (int i = 0; i < px.length; i++) {
                    int v = px[i];
                    int r = 255 - ((v >> 16) & 0xFF), g = 255 - ((v >> 8) & 0xFF), b = 255 - (v & 0xFF);
                    px[i] = 0xFF000000 | (r << 16) | (g << 8) | b;
                }
            }
            RGBLuminanceSource src = new RGBLuminanceSource(w, h, px);
            BinaryBitmap bb = new BinaryBitmap(new HybridBinarizer(src));
            MultiFormatReader reader = new MultiFormatReader();
            Map<DecodeHintType, Object> hints = new EnumMap<DecodeHintType, Object>(DecodeHintType.class);
            List<BarcodeFormat> formats = new ArrayList<BarcodeFormat>();
            formats.add(BarcodeFormat.EAN_13);
            formats.add(BarcodeFormat.EAN_8);
            formats.add(BarcodeFormat.UPC_A);
            formats.add(BarcodeFormat.UPC_E);
            formats.add(BarcodeFormat.CODE_128);
            formats.add(BarcodeFormat.CODE_39);
            formats.add(BarcodeFormat.ITF);
            hints.put(DecodeHintType.POSSIBLE_FORMATS, formats);
            hints.put(DecodeHintType.TRY_HARDER, Boolean.TRUE);
            reader.setHints(hints);
            Result r = reader.decodeWithState(bb);
            String t = r == null ? "" : r.getText();
            return t == null ? "" : t.trim();
        } catch (Throwable e) {
            return "";
        }
    }

    /** الباركود اللي على العلبة ممكن يبقى EAN-13 واللي في القاعدة 12 رقم أو العكس. */
    static String[] variants(String code) {
        if (code == null) return new String[0];
        String t = code.trim();
        if (t.length() == 0) return new String[0];
        List<String> out = new ArrayList<String>();
        out.add(t);
        if (t.length() == 13) out.add(t.substring(1));
        if (t.length() == 12) out.add("0" + t);
        if (t.length() == 14 && t.charAt(0) == '0') out.add(t.substring(1));
        return out.toArray(new String[0]);
    }
}
