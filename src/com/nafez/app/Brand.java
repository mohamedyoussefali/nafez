package com.nafez.app;

import java.util.List;

/**
 * اختيار البراند بالحجم مش بالثقة: البراند هو أطول بلوك حروف على العلبة.
 * ML Kit بيرجّع البلوكات بأبعادها، وبنستخدم الارتفاع عشان نعرف إيه اللي العين
 * بتشوفه الأول. الكلمات الممنوعة (أشكال، وحدات، مصانع، فئات) بتتشال قبل الاختيار.
 */
final class Brand {

    /** أقل ارتفاع حروف نعتبره مقروء (بكسل في الصورة المكبّرة). */
    private static final int MIN_H = 18;

    private Brand() { }

    static final class Pick {
        String text = "";
        int h = 0;
        int blocks = 0;
    }

    /** بترجع أفضل بلوك براند، أو نص فاضي لو مفيش حاجة صالحة. */
    static Pick pick(List<Mlkit.Blk> blocks) {
        Pick best = new Pick();
        if (blocks == null) return best;
        best.blocks = blocks.size();
        for (int i = 0; i < blocks.size(); i++) {
            Mlkit.Blk b = blocks.get(i);
            String t = b.text == null ? "" : b.text.trim();
            if (t.length() < 3) continue;
            if (b.h < MIN_H) continue;
            if (!brandish(t)) continue;
            if (b.h > best.h) {
                best.h = b.h;
                best.text = t;
            }
        }
        return best;
    }

    /**
     * النص ده يصلح براند؟ لازم فيه كلمة مش ممنوعة، مش رقم، وطولها 4+،
     * وأغلب كلامه مش أرقام وأسعار.
     */
    static boolean brandish(String text) {
        String[] toks = Arabic.tokens(Arabic.norm(text));
        int good = 0, digits = 0;
        for (int i = 0; i < toks.length; i++) {
            if (DrugIndex.isDigitsToken(toks[i])) { digits++; continue; }
            if (DrugIndex.bannedWord(toks[i])) continue;
            if (toks[i].length() >= 4) good++;
        }
        return good >= 1 && good * 2 >= digits;
    }

    /** أول كلمة/كلمتين صالحتين في النص — المفتاح اللي هيتدوّر بيه. */
    static String key(String text) {
        if (text == null) return "";
        String[] toks = Arabic.tokens(Arabic.norm(text));
        StringBuilder sb = new StringBuilder();
        int taken = 0;
        for (int i = 0; i < toks.length && taken < 3; i++) {
            String t = toks[i];
            if (DrugIndex.isDigitsToken(t) || DrugIndex.bannedWord(t) || t.length() < 3) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(t);
            taken++;
        }
        return sb.toString().trim();
    }
}
