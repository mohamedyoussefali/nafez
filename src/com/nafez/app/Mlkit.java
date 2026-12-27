package com.nafez.app;

import android.graphics.Bitmap;
import android.graphics.Rect;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * ML Kit v2 اللاتيني المدمج (الموديل جوه الـAPK، مفيش نت ومفيش Play Services).
 * بيرجّع بلوكات فيها النص والأبعاد والثقة، عشان نختار البراند بأكبر ارتفاع حروف
 * بدل ما نعتمد على الثقة وحدها.
 */
final class Mlkit {

    static final class Blk {
        String text = "";
        int x, y, w, h;
        float conf;
    }

    private static TextRecognizer rec;
    private static String err = "";

    static String error() { return err; }

    private static synchronized TextRecognizer client() {
        if (rec == null) rec = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        return rec;
    }

    /** يقرا صورة مرة واحدة. بيرجّع ليستة فاضية لو حصلت مشكلة (السبب في error()). */
    static List<Blk> blocks(Bitmap bmp) {
        List<Blk> out = new ArrayList<Blk>();
        if (bmp == null) return out;
        try {
            Text t = Tasks.await(client().process(InputImage.fromBitmap(bmp, 0)), 45, TimeUnit.SECONDS);
            List<Text.TextBlock> bs = t.getTextBlocks();
            for (int i = 0; i < bs.size(); i++) {
                Text.TextBlock b = bs.get(i);
                Blk k = new Blk();
                k.text = b.getText() == null ? "" : b.getText();
                Rect r = b.getBoundingBox();
                if (r != null) { k.x = r.left; k.y = r.top; k.w = r.width(); k.h = r.height(); }
                float sum = 0; int n = 0;
                List<Text.Line> ls = b.getLines();
                for (int j = 0; j < ls.size(); j++) { sum += ls.get(j).getConfidence(); n++; }
                k.conf = n > 0 ? sum / n : 0f;
                out.add(k);
            }
        } catch (Throwable e) {
            err = e.getClass().getSimpleName() + ": " + e.getMessage();
        }
        return out;
    }

    /** يفضى المحرك (بنستخدمه لو التطبيق قفل الكاميرا). */
    static synchronized void close() {
        try { if (rec != null) { rec.close(); rec = null; } } catch (Throwable t) { }
    }
}
