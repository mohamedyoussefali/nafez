package com.nafez.app;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

/**
 * صور حقيقية من التابلت. القاعدة: الصورة ماينفعش ترجّع دواء تاني لمجرد إنه
 * بيشارك كلمة عامة (صوديوم، اوركيديا) مع النص اللي اتقرا.
 *
 * التشغيل: java -cp <classes> com.nafez.app.PhotoRegressionTest <drugs.csv>
 */
public final class PhotoRegressionTest {

    static int fails = 0;

    public static void main(String[] a) throws Exception {
        final DrugIndex ix = new DrugIndex();
        java.io.Reader in = new BufferedReader(new InputStreamReader(new FileInputStream(a[0]), "UTF-8"), 1 << 16);
        final String[] head = new String[1];
        final int[] row = {0};
        Csv.parse(in, new Csv.Row() {
            public void row(String[] f) {
                if (head[0] == null) { head[0] = String.join(",", f); return; }
                row[0]++;
                ix.add(row[0], f[1] == null ? "" : f[1], f[2] == null ? "" : f[2],
                       f[3] == null ? "" : f[3], f[4] == null ? "" : f[4], f[5] == null ? "" : f[5]);
            }
        });
        System.out.println("rows: " + ix.size());

        // صورة 1: علبة عربية — بولي فريش / هيالورونات الصوديوم 0.2%
        checkLine(ix, "بولي فريش هيالورونات الصوديوم 0.2%", "بولي فريش");
        checkLine(ix, "بولي فريش هيالورونات الصوديوم ٠.٢٪", "بولي فريش");

        // صورة 2: نفس العلبة بالإنجليزي + اسم المصنع
        // بالإنجليزي: المطلوب إنه يرجّع بولي فريش (نفس البراند)، مش دواء تاني
        checkLineAny(ix, "Polyfresh Sodium hyaluronate 0.2% Eye Lubricant Sterile Ophthalmic Solution 10 ml Orchidia Pharmaceutical Ind",
                new String[]{"polyfresh", "بولي فريش"});

        // ممنوع: أملاح صوديوم تانية تطلع للصورة دي
        forbiddenLine(ix, "بولي فريش هيالورونات الصوديوم 0.2%", "ثيوسلفات");
        forbiddenLine(ix, "بولي فريش هيالورونات الصوديوم 0.2%", "لاكتات");
        forbiddenLine(ix, "Polyfresh Sodium hyaluronate 0.2% Eye Lubricant 10 ml Orchidia", "فوليت");

        // صورة 4: نفس علبة أرتيسوي بالإنجليزي، والشكل والعدد مكتوبين بالإنجليزي
        String artisoyEn = "APEX Pharma\nDietary Supplement\nARTISOY\nSupports Joints' Health\n"
                + "AVOCADO-SOYBEAN UNSAPONIFIABLES CHONDROITIN + GLUCOSAMINE\n30 FILM COATED TABLETS";
        String[] picks = DrugIndex.pickQueries(ix, artisoyEn);
        if (picks.length == 0 || picks[0].toUpperCase().indexOf("ARTISOY") < 0) {
            fail("اختيار الاستعلام لصورة أرتيسوي الإنجليزية = " + (picks.length == 0 ? "مفيش" : picks[0]));
        } else {
            System.out.println("ok   query pick [" + short_(artisoyEn) + "] -> " + picks[0]);
        }
        ArrayList<DrugIndex.Hit> art = ix.searchLineList("ARTISOY", 1.6f, 3);
        if (art.isEmpty() || ix.display(art.get(0).id).indexOf("ارتيسوي") < 0) {
            fail("ARTISOY رجّع " + (art.isEmpty() ? "ولا حاجة" : ix.display(art.get(0).id)));
        } else {
            System.out.println("ok   ARTISOY -> " + ix.display(art.get(0).id) + " / " + ix.priceOf(art.get(0).id));
        }
        emptyLine(ix, "FILM COATED TABLETS 30");
        emptyLine(ix, "DIETARY SUPPLEMENT");

        // صورة 5: OCR خربان (الصورة الخامسة على التابلت) — لازم تتقال «مقدرتش أقرا» مش «مش في القاعدة»
        String junk = "9·7·3·un · as·&·in · as·3·7·9";
        if (DrugIndex.looksReadable(junk)) fail("نص خربان اتقال عليه مقروء: " + junk);
        else System.out.println("ok   junk [" + junk + "] -> مش مقروء");
        String[] junkPicks = DrugIndex.pickQueries(ix, junk);
        if (junkPicks.length > 0) fail("نص خربان طلّع استعلام: " + junkPicks[0]);
        else System.out.println("ok   junk -> مفيش استعلام");

        // صورة 6: ظهر علبة بولي فريش بالعربي (بعد تصحيح اتجاه الصورة)
        String back = "بولي فريش\nهيالورونات الصوديوم ٠.٢٪\nمرطب للعين\nمحلول معقم للعين";
        String[] backPicks = DrugIndex.pickQueries(ix, back);
        if (backPicks.length == 0 || backPicks[0].indexOf("بولي فريش") < 0) {
            fail("اختيار الاستعلام لظهر العلبة = " + (backPicks.length == 0 ? "مفيش" : backPicks[0]));
        } else {
            System.out.println("ok   query pick [ظهر العلبة] -> " + backPicks[0]);
        }
        checkLine(ix, backPicks.length > 0 ? backPicks[0] : "بولي فريش", "بولي فريش");

        // كلمة عامة لوحدها ماتجيبش دوا
        emptyLine(ix, "الصوديوم");
        emptyLine(ix, "اوركيديا");

        // البحث المكتوب
        typed(ix, "بولي فريش", "بولي فريش");
        typed(ix, "Polyfresh", "بولي فريش");
        typed(ix, "هيالورونات صوديوم", "هيالو");

        System.out.println(fails == 0 ? "PASS: كل حالات الصور عدّت" : ("FAIL: " + fails + " حالة"));
        if (fails > 0) System.exit(1);
    }

    static void checkLine(DrugIndex ix, String line, String mustContain) {
        ArrayList<DrugIndex.Hit> h = ix.searchLineList(line, 1.6f, 3);
        if (h.isEmpty()) { fail("line [" + line + "] رجّعت ولا حاجة، المفروض " + mustContain); return; }
        String top = ix.display(h.get(0).id);
        if (top.indexOf(mustContain) < 0) fail("line [" + line + "] رجّعت [" + top + "] بدل " + mustContain);
        else System.out.println("ok   line [" + short_(line) + "] -> " + top + " / " + ix.priceOf(h.get(0).id));
    }

    static void checkLineAny(DrugIndex ix, String line, String[] any) {
        ArrayList<DrugIndex.Hit> h = ix.searchLineList(line, 1.6f, 3);
        if (h.isEmpty()) { fail("line [" + short_(line) + "] رجّعت ولا حاجة"); return; }
        String top = ix.display(h.get(0).id).toLowerCase();
        for (int i = 0; i < any.length; i++) {
            if (top.indexOf(any[i].toLowerCase()) >= 0) {
                System.out.println("ok   line [" + short_(line) + "] -> " + ix.display(h.get(0).id) + " / " + ix.priceOf(h.get(0).id));
                return;
            }
        }
        fail("line [" + short_(line) + "] رجّعت [" + ix.display(h.get(0).id) + "]");
    }

    static void forbiddenLine(DrugIndex ix, String line, String forbidden) {
        ArrayList<DrugIndex.Hit> h = ix.searchLineList(line, 1.6f, 3);
        for (int i = 0; i < h.size(); i++) {
            String d = ix.display(h.get(i).id);
            if (d.indexOf(forbidden) >= 0) fail("line [" + short_(line) + "] رجّعت [" + d + "] وفيه " + forbidden);
        }
    }

    static void emptyLine(DrugIndex ix, String line) {
        ArrayList<DrugIndex.Hit> h = ix.searchLineList(line, 1.6f, 3);
        if (!h.isEmpty()) fail("line [" + line + "] المفروض ماتجيبش حاجة، جابت [" + ix.display(h.get(0).id) + "]");
        else System.out.println("ok   line [" + line + "] -> مفيش نتيجة");
    }

    static void typed(DrugIndex ix, String q, String mustContain) {
        List<DrugIndex.Hit> h = ix.search(q, 5);
        if (h.isEmpty()) { fail("typed [" + q + "] مافيش نتايج"); return; }
        boolean ok = false;
        for (int i = 0; i < h.size(); i++) if (ix.display(h.get(i).id).indexOf(mustContain) >= 0) ok = true;
        if (!ok) fail("typed [" + q + "] مافيش " + mustContain + " في أول 5");
        else System.out.println("ok   typed [" + q + "] -> " + ix.display(h.get(0).id));
    }

    static String short_(String s) { return s.length() > 38 ? s.substring(0, 38) + "…" : s; }

    static void fail(String m) { fails++; System.out.println("FAIL " + m); }
}
