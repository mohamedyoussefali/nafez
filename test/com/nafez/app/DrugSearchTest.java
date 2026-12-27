package com.nafez.app;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * مقياس البحث على الكمبيوتر: بيبني نفس فهرس التطبيق من ملف الأدوية،
 * وبيشوّه 50 اسم زي شوشرة الـOCR، وبيقيس:
 *   - الدواء الصح موجود في أول 60 نتيجة؟
 *   - الدواء الصح رقم كام؟
 *   - متوسط الزمن للاستعلام
 * وبيشغّل كمان استعلامات نظيفة عربي/إنجليزي للتأكد إن السلوك العادي سليم.
 *
 * الاستخدام: java com.nafez.app.DrugSearchTest <csv> [عدد الحالات] [seed]
 */
public final class DrugSearchTest {

    static final class Row {
        int id; String srcId = ""; String name = "", arabic = "", active = "", company = "", price = "";
    }

    public static void main(String[] a) throws Exception {
        if (a.length > 0 && "--lines".equals(a[0])) { lines(a); return; }
        String csv = a.length > 0 ? a[0] : "/downloads/nafez-drugs-2026-12-21.csv";
        int cases = a.length > 1 ? Integer.parseInt(a[1]) : 50;
        long seed = a.length > 2 ? Long.parseLong(a[2]) : 7L;

        List<Row> rows = load(csv);
        System.out.println("rows: " + rows.size());

        DrugIndex idx = new DrugIndex();
        long t0 = System.currentTimeMillis();
        for (Row r : rows) idx.add(r.id, r.name, r.arabic, r.active, r.company, r.price);
        System.out.println("index built: " + idx.size() + " in " + (System.currentTimeMillis() - t0) + " ms");

        // ---------- استعلامات نظيفة ----------
        String[] clean = {"بندول", "بانادول", "كونجستال", "اوجمنتين", "فولتارين", "انتينال",
                "باراسيتامول", "amoxil", "panadol", "augmentin", "congestal", "vitamin c", "اومبيرازول"};
        System.out.println("\n== clean queries ==");
        for (String q : clean) {
            long s = System.nanoTime();
            List<DrugIndex.Hit> hits = idx.search(q, 60);
            long ms = (System.nanoTime() - s) / 1000000;
            String top = hits.isEmpty() ? "-" : idx.display(hits.get(0).id) + " (" + hits.get(0).id + ")";
            System.out.println(pad(q, 16) + " hits=" + pad("" + hits.size(), 4) + ms + "ms  top: " + top);
        }

        // ---------- استعلامات مشوّهة زي الـOCR ----------
        Random rnd = new Random(seed);
        List<Row> pool = new ArrayList<Row>();
        for (Row r : rows) if (r.arabic.trim().length() > 2) pool.add(r);
        Collections.shuffle(pool, rnd);

        int[] typed = measure(idx, pool, cases, rnd, false);
        int[] line = measure(idx, pool, cases, rnd, true);

        System.out.println("\n=== RESULT ===");
        System.out.println("typed (1-2 أخطاء): cases=" + typed[0] + " inTop60=" + typed[1] + " rank1=" + typed[2] + " top3=" + typed[3] + " brandInTop5=" + typed[5] + " avg=" + typed[4] + "ms");
        System.out.println("ocr line (أخطاء + كلمات تغليف): cases=" + line[0] + " matched=" + line[1] + " rank1=" + line[2] + " brandInTop5=" + line[5] + " avg=" + line[4] + "ms");
    }

    /** وضع السطور: كل سطر من stdin -> أول 3 مرشحين (نفس بوابة الكاميرا) */
    static void lines(String[] a) throws Exception {
        String csv = a.length > 1 ? a[1] : "/downloads/nafez-drugs-2026-12-21.csv";
        List<Row> rows = load(csv);
        DrugIndex idx = new DrugIndex();
        for (Row r : rows) idx.add(r.id, r.name, r.arabic, r.active, r.company, r.price);
        java.io.BufferedReader in = new java.io.BufferedReader(new java.io.InputStreamReader(System.in, "UTF-8"));
        java.io.PrintStream out = new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out), true, "UTF-8");
        String line;
        int lineNo = 0;
        while ((line = in.readLine()) != null) {
            lineNo++;
            java.util.List<DrugIndex.Hit> hits = idx.searchLineList(line, 1.6f, 3);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < hits.size(); i++) { if (i > 0) sb.append(','); sb.append(hits.get(i).id); }
            out.println(lineNo + "\t" + sb.toString());
        }
        out.flush();
    }

    /** [cases, inTop60/أو اتطابق, rank1, top3, avgMs] */
    static int[] measure(DrugIndex idx, List<Row> pool, int cases, Random rnd, boolean lineMode) {
        int inSet = 0, rank1 = 0, rank3 = 0, tried = 0, brandTop = 0, gateOk = 0, gateWrong = 0;
        DrugIndex.Hit gated = null;
        boolean gatedIn = false;
        long totalNs = 0;
        System.out.println(lineMode ? "\n== ocr-line queries ==" : "\n== typed noisy queries ==");
        for (int i = 0; i < cases && i < pool.size(); i++) {
            Row r = pool.get(i);
            String original = r.arabic.trim();
            String noisy = lineMode ? corruptLine(original, rnd) : corruptTyped(original, rnd);
            long s0 = System.nanoTime();
            List<DrugIndex.Hit> hits;
            if (lineMode) {
                // بنقيس المطابقة نفسها من غير بوابة الثقة، عشان نعرف المشكلة في الترتيب ولا في البوابة
                hits = idx.search(noisy, 10);
                java.util.List<DrugIndex.Hit> gl = idx.searchLineList(noisy, 1.6f, 3);
                gated = gl.isEmpty() ? null : gl.get(0);
                gatedIn = false;
                for (int k = 0; k < gl.size(); k++) if (gl.get(k).id == r.id) gatedIn = true;
            } else {
                hits = idx.search(noisy, 60);
            }
            totalNs += System.nanoTime() - s0;
            tried++;
            int rank = -1;
            for (int k = 0; k < hits.size(); k++) if (hits.get(k).id == r.id) { rank = k + 1; break; }
            String brand = original.split("\\s+")[0];
            boolean brandHit = false;
            for (int k = 0; k < Math.min(5, hits.size()); k++) if (idx.display(hits.get(k).id).startsWith(brand)) { brandHit = true; break; }
            if (brandHit) brandTop++;
            if (rank > 0) inSet++;
            if (rank == 1) rank1++;
            if (rank > 0 && rank <= 3) rank3++;
            if (lineMode) {
                if (gated == null) { } else if (gatedIn) gateOk++; else gateWrong++;
            }
            System.out.println(pad("" + (i + 1), 3) + " [" + rank + "]" + (lineMode ? " gate=" + (gated == null ? "لا" : (gatedIn ? "صح" : "غلط")) : "") + " " + pad(noisy, 40) + " -> " + original
                    + (hits.isEmpty() ? "   (مفيش)" : "   top=" + idx.display(hits.get(0).id)));
        }
        System.out.println("   brandInTop5=" + brandTop + (lineMode ? ("  gateOk=" + gateOk + " gateWrong=" + gateWrong) : ""));
        return new int[]{tried, inSet, rank1, rank3, (int) (totalNs / Math.max(1, tried) / 1000000), brandTop};
    }

    static String pad(String s, int n) {
        StringBuilder sb = new StringBuilder(s);
        while (sb.length() < n) sb.append(' ');
        return sb.toString();
    }

    /** 1-2 أخطاء بس في الكلمة اللي بيكتبها المستخدم */
    static String corruptTyped(String s, Random rnd) {
        String[] words = s.trim().split("\\s+");
        StringBuilder b = new StringBuilder(words[0]);
        int errors = 1 + rnd.nextInt(2);
        for (int e = 0; e < errors; e++) b = mutate(b.toString(), rnd);
        return b.toString();
    }

    static StringBuilder mutate(String b, Random rnd) {
        if (b.length() < 3) return new StringBuilder(b);
        int pos = rnd.nextInt(b.length());
        char[] c = b.toCharArray();
        char[] similar = {'ب', 'ن', 'ت', 'ث', 'ي', 'س', 'ش', 'ص', 'ر', 'ز', 'د', 'ذ', 'ع', 'غ', 'ف', 'ق', 'ك', 'ل', 'م', 'ه', 'ا', 'و'};
        switch (rnd.nextInt(5)) {
            case 0: c[pos] = similar[rnd.nextInt(similar.length)]; return new StringBuilder(new String(c));
            case 1: return new StringBuilder(b.substring(0, pos) + b.substring(Math.min(pos + 1, b.length())));
            case 2: return new StringBuilder(b.substring(0, pos) + similar[rnd.nextInt(similar.length)] + b.substring(pos));
            case 3: if (pos + 1 < c.length) { char t = c[pos]; c[pos] = c[pos + 1]; c[pos + 1] = t; } return new StringBuilder(new String(c));
            default: return new StringBuilder(b.replace('0', '\u0660').replace('1', '\u0661'));
        }
    }

    /** شوشرة زي اللي بيعملها الـOCR على اسم العلبة: 1-3 أخطاء في جزء الاسم بس + كلمات تغليف حواليها. */
    static String corruptLine(String s, Random rnd) {
        String[] words = s.trim().split("\\s+");
        int brandWords = Math.min(words.length, rnd.nextInt(2) + 1);
        StringBuilder brand = new StringBuilder();
        for (int i = 0; i < brandWords; i++) {
            if (i > 0) brand.append(' ');
            brand.append(words[i]);
        }
        String b = brand.toString();
        int errors = 1 + rnd.nextInt(3);
        for (int e = 0; e < errors; e++) {
            if (b.length() < 3) break;
            int pos = rnd.nextInt(b.length());
            char[] c = b.toCharArray();
            char[] similar = {'ب', 'ن', 'ت', 'ث', 'ي', 'س', 'ش', 'ص', 'ر', 'ز', 'د', 'ذ', 'ع', 'غ', 'ف', 'ق', 'ك', 'ل', 'م', 'ه', 'ا', 'و'};
            switch (rnd.nextInt(5)) {
                case 0: c[pos] = similar[rnd.nextInt(similar.length)]; break;                 // حرف غلط
                case 1: b = b.substring(0, pos) + b.substring(Math.min(pos + 1, b.length())); continue; // حرف ناقص
                case 2: b = b.substring(0, pos) + similar[rnd.nextInt(similar.length)] + b.substring(pos); continue; // حرف زايد
                case 3: if (pos + 1 < c.length) { char t = c[pos]; c[pos] = c[pos + 1]; c[pos + 1] = t; } break; // اتبدلوا
                default: b = b.replace('0', '\u0660').replace('1', '\u0661'); continue;
            }
            b = new String(c);
        }
        // كلمات تغليف حوالين الاسم زي اللي على العلبة
        String[] junk = {"شراب", "اقراص", "جمهورية مصر العربية", "سعر الجمهور", "جم", "حكمة", "امبولات", "20", "نكهة فراولة", "للاطفال"};
        StringBuilder out = new StringBuilder();
        int before = rnd.nextInt(2), after = rnd.nextInt(2);
        for (int i = 0; i < before; i++) out.append(junk[rnd.nextInt(junk.length)]).append(' ');
        out.append(b);
        for (int i = 0; i < after; i++) out.append(' ').append(junk[rnd.nextInt(junk.length)]);
        return out.toString();
    }

    static List<Row> load(String path) throws Exception {
        final List<Row> out = new ArrayList<Row>();
        BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(path), "UTF-8"), 1 << 16);
        final String[] header = {null};
        Csv.parse(br, new Csv.Row() {
            public void row(String[] f) {
                if (header[0] == null) {
                    header[0] = String.join(",", f);
                    // شيل BOM
                    if (header[0].length() > 0 && header[0].charAt(0) == '\uFEFF') header[0] = header[0].substring(1);
                    return;
                }
                String[] h = header[0].split(",", -1);
                Row r = new Row();
                r.id = out.size() + 1;   // نفس مفتاح التطبيق: رقم الصف (فريد)
                for (int i = 0; i < h.length && i < f.length; i++) {
                    String k = h[i].trim();
                    String v = f[i];
                    if ("id".equals(k)) r.srcId = v;
                    else if ("name".equals(k)) r.name = v;
                    else if ("arabic".equals(k)) r.arabic = v;
                    else if ("active".equals(k)) r.active = v;
                    else if ("company".equals(k)) r.company = v;
                    else if ("price".equals(k)) r.price = v;
                }
                out.add(r);
            }
        });
        br.close();
        return out;
    }
}
