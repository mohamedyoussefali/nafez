package com.nafez.app;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;

/**
 * فهرس البحث في الأدوية، في الرام، من غير أي اعتماد على أندرويد (عشان يتختبر على الكمبيوتر).
 *
 * الفكرة:
 *  - كل دواء بنخزّن له الاسم المطبّع (عربي + لاتيني) والمادة الفعالة والشركة.
 *  - كل كلمة في الاستعلام بتتقارن لوحدها مع كلمات الصف، مش شرط تتطابق كل الكلمات.
 *  - وزن الكلمة = طولها × ندرتها (idf). الكلمات اللي بتتكرر في كل الأدوية
 *    (شراب، اقراص، جم، للاطفال، مصر...) وزنها بيبقى قريب من الصفر، فمش بتغرق النتيجة.
 *  - المطابقة في الاسم بتغلب المطابقة في الشركة.
 *  - أطول كلمة "مهمة" لازم تتطابق، وإلا الصف بيتشال. ده اللي بيمنع النتائج العشوائية.
 */
final class DrugIndex {

    static final float W_NAME = 1.0f, W_ING = 0.72f, W_CO = 0.55f;
    static final float MIN_SCORE = 0.34f;

    /**
     * كلمات التغليف والورق اللي بتتطابق مع أدوية كتير بس مش هي اسم الدوا.
     * في وضع سطر الـOCR بس: لو المطابقة القوية كانت في واحدة من دول، السطر بيتشال.
     */
    private static final java.util.HashSet<String> PACK = new java.util.HashSet<String>(java.util.Arrays.asList(
            "شراب","اقراص","قرص","كبسوله","كبسولات","امبول","امبولات","فيال","اكياس","كيس","بودره",
            "مرهم","كريم","لوشن","جل","نقط","لبوس","معلق","محلول","سبراي","شامبو","صابون","جنيه",
            "سعر","جمهور","مصر","جمهوريه","عربيه","اطفال","ادويه","شركه","جم","جرام","مجم","مل","مصنع","مستورد","عبوه",
            "دوليه","وحده","وحدات","حقن","عضل","وريد","فموي","للفم","بالفم","مضغ","قابل","للاستعمال"));

    /**
     * كلمات مالهاش قوة تمييز في الكتالوج ده: أملاح شايعة، أشكال دواء، وحدات.
     * مطابقة واحدة من دول عمرها ما تكفي لوحدها إننا نعرض دواء.
     */
    private static final java.util.HashSet<String> GENERIC = new java.util.HashSet<String>(java.util.Arrays.asList(
            "صوديوم","كلوريد","هيدروكلوريد","هيدروكسيد","كبريتات","سترات","لاكتات","بيكربونات","فوسفات",
            "حقن","اقراص","قرص","شراب","مرهم","كريم","موضعي","نقط","قطره","كبسولات","امبول","فيال",
            "مل","جم","مجم","ميكروجرام","وحده","وحدات","تركيز","معلق","محلول","بودره","جل","لبوس",
            "مكمل","مكملات","غذائي","غذاي","غذائيه","مغلف","مغلفه","فوار","مدعم","مرطب","معكم","معكمه","معقم","معقمه","للعين","لعين","للجلد","للبشره","للفم","فيتامين","فيتامينات","دواء","دوا","علاج","مستحضر","منتج","منتجات",
            "sodium","chloride","hydrochloride","hydroxide","sulphate","sulfate","citrate","lactate","phosphate",
            "eye","eyes","drops","drop","solution","sterile","ophthalmic","lubricant","pharmaceutical","pharma",
            "ind","ltd","co","inc","ml","mg","gm","g","w","v","tablet","tablets","capsule","capsules",
            "syrup","ointment","cream","injection","spray","gel","suspension","sachet","vial","ampoule",
            "film","coated","softgel","soft","gelatin","dietary","supplement","supplements","iu","pack","strip",
            "bottle","box","sachet","suppository","suppositories","lozenge","lozenges","powder","granules",
            "health","supports","support","joints","joint","sterile","single","dose","use","day","per","each",
            "with","without","plus","free","natural","food","medical","nutrition","nutraceutical","product",
            "products","manufactured","manufacturer","marketed","distributed","imported","agent","division"));

    /**
     * أشكال وأوصاف إنجليزية بتتكرر على كل علبة ومش بتدل على دوا بعينه.
     * بتتشال قبل ما تبقى مفتاح بحث، زي نظيرتها العربية في PACK.
     */
    private static final java.util.HashSet<String> FORM_EN = new java.util.HashSet<String>(java.util.Arrays.asList(
            "ophthalmic","lubricant","lubricating","sterile","solution","solutions","suspension","emulsion",
            "film","coated","tablet","tablets","tab","tabs","capsule","capsules","cap","caps","softgel",
            "drops","drop","syrup","susp","inj","injection","injections","ampoule","ampoules","vial","vials",
            "sachet","sachets","sachet","powder","granules","cream","ointment","lotion","gel","spray",
            "shampoo","soap","mouthwash","gargle","suppository","suppositories","vaginal","rectal","topical",
            "oral","nasal","otic","dental","eye","ear","nose","skin","hair","baby","kids","child","adult",
            "forte","plus","max","extra","advance","advanced","original","new","improved","formula",
            "release","prolonged","extended","delayed","gastro","resistant","enteric","effervescent",
            "soluble","dispersible","chewable","orodispersible","modified","sustained","action",
            "single","dose","use","day","per","each","pack","strip","box","bottle","blister","tube",
            "manufactured","marketed","distributed","imported","agent","division","company","labs",
            "laboratories","laboratory","pharmaceuticals","industries","group","international"));

    /** كلمة ممنوعة تبقى مفتاح بحث في أي لغة. */
    static boolean bannedWord(String t) {
        if (t == null) return true;
        return GENERIC.contains(t) || PACK.contains(t) || FORM_EN.contains(t);
    }

    static boolean isDigitsToken(String t) { return isDigits(t); }

    /** كلمات في أسماء المنتجات بفارق حرف واحد — عشان خطأ OCR مايقفلش الطريق. */
    String[] nearWords(String tok, int max) {
        if (tok == null || tok.length() < 4) return new String[0];
        java.util.ArrayList<String> out = new java.util.ArrayList<String>();
        java.util.HashMap<String, Integer> df = nameDf();
        for (java.util.Map.Entry<String, Integer> e : df.entrySet()) {
            String w = e.getKey();
            if (w.length() < 4 || Math.abs(w.length() - tok.length()) > 1) continue;
            if (w.equals(tok)) continue;
            if (e.getValue() < 1) continue;
            if (oneEdit(tok, w)) {
                out.add(w);
                if (out.size() >= max) break;
            }
        }
        return out.toArray(new String[0]);
    }

    /** مسافة تعديل واحدة على الأكثر. */
    static boolean oneEdit(String a, String b) {
        int la = a.length(), lb = b.length();
        if (Math.abs(la - lb) > 1) return false;
        int i = 0, j = 0, diff = 0;
        while (i < la && j < lb) {
            if (a.charAt(i) == b.charAt(j)) { i++; j++; continue; }
            if (++diff > 1) return false;
            if (la > lb) i++;
            else if (lb > la) j++;
            else { i++; j++; }
        }
        return diff + (la - i) + (lb - j) <= 1;
    }

    static final class Hit {
        int id;
        float score;
        float abs;
        boolean nameHit;
        boolean confident;
        int matched;
        int ntok;
    }

    /** كلمات شائعة في أسماء المنتجات (tablet, film, coated...) — بتتحسب من الداتا نفسها. */
    /** براند لاتيني → براند عربي، والعكس. بتتبني من صفوف البيانات نفسها. */
    private java.util.HashMap<String, String> latToAr = new java.util.HashMap<String, String>();
    private java.util.HashMap<String, String> arToLat = new java.util.HashMap<String, String>();

    /**
     * أول كلمة/كلمتين في اسم المنتج، بشرط إنها مش شكل ولا وحدة ولا رقم.
     * «polyfresh 0.2% eye drops» → «polyfresh»، «بولي فريش 0.2% قطرة» → «بولي فريش».
     */
    static String brandOf(String name) {
        if (name == null) return "";
        String[] toks = Arabic.tokens(Arabic.norm(name));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < toks.length && i < 4; i++) {
            String t = toks[i];
            if (t.length() < 3 || isDigits(t) || bannedWord(t)) break;
            if (sb.length() > 0) sb.append(' ');
            sb.append(t);
        }
        return sb.toString().trim();
    }

    /** لو المفتاح لاتيني، رجّع البراند العربي المقابل (والعكس). */
    String crossOf(String q) {
        String b = brandOf(q);
        if (b.length() == 0) return "";
        String v = latToAr.get(b);
        if (v == null) v = arToLat.get(b);
        return v == null ? "" : v;
    }

    private java.util.HashSet<String> nameCommon = null;

    private java.util.HashSet<String> nameCommon() {
        if (nameCommon != null) return nameCommon;
        java.util.HashMap<String, Integer> df = new java.util.HashMap<String, Integer>();
        for (int r = 0; r < n; r++) {
            String[] t = Arabic.tokens(nameN[r]);
            for (int i = 0; i < t.length; i++) {
                Integer v = df.get(t[i]);
                df.put(t[i], v == null ? 1 : v + 1);
            }
        }
        int limit = Math.max(120, n / 100);   // 1% من الصفوف
        java.util.HashSet<String> out = new java.util.HashSet<String>();
        for (java.util.Map.Entry<String, Integer> e : df.entrySet()) {
            if (e.getValue() >= limit) out.add(e.getKey());
        }
        nameCommon = out;
        return out;
    }

    /** كلمات أسماء المصانع (Orchidia, Eva, Amoun...) — بتتحسب من عمود الشركة نفسه. */
    private java.util.HashSet<String> coWords = null;

    private int n = 0;
    private int cap = 4096;
    private int[] ids = new int[cap];
    private String[] nameN = new String[cap];
    private String[] ingN = new String[cap];
    private String[] coN = new String[cap];
    private String[] disp = new String[cap];
    private String[] price = new String[cap];
    private String[] sub = new String[cap];
    private long[] maskRaw = new long[cap];
    private long[] maskSkel = new long[cap];
    private short[] ntok = new short[cap];

    void clear() {
        n = 0;
        latToAr.clear(); arToLat.clear();
        ids = new int[cap]; nameN = new String[cap]; ingN = new String[cap];
        coN = new String[cap]; disp = new String[cap]; price = new String[cap];
        maskRaw = new long[cap]; maskSkel = new long[cap]; ntok = new short[cap]; sub = new String[cap];
    }

    int size() { return n; }

    void add(int id, String name, String arabic, String active, String company, String priceTxt) {
        if (n == cap) grow();
        ids[n] = id;
        String nm0 = (arabic == null ? "" : arabic) + " " + (name == null ? "" : name);
        nameN[n] = Arabic.norm(nm0);
        maskRaw[n] = mask(nm0) | mask(active == null ? "" : active) | mask(company == null ? "" : company);
        maskSkel[n] = skelMask(nameN[n]) | skelMask(ingN[n]) | skelMask(coN[n]);
        int cnt = 0;
        for (int i = 0; i < nameN[n].length(); i++) if (nameN[n].charAt(i) == ' ') cnt++;
        ntok[n] = (short) Math.min(32000, cnt + 1);
        ingN[n] = Arabic.norm(active == null ? "" : active);
        coN[n] = Arabic.norm(company == null ? "" : company);
        String d = (arabic != null && arabic.trim().length() > 0) ? arabic : (name == null ? "" : name);
        disp[n] = d;
        try {
            String lb = brandOf(name), ab = brandOf(arabic);
            // لازم كل ناحية بسكربتها: عشان «diet tech» اللي عربيها لاتيني مايدخلش الخريطة
            if (lb.length() >= 3 && ab.length() >= 2
                    && Arabic.isArabic(ab) && !Arabic.isArabic(lb)) {
                // بنفضّل أقصر مقابل عربي: «بولي فريش» مش «بولي فريش ادفانسد»
                String prev = latToAr.get(lb);
                if (prev == null || ab.length() < prev.length()) latToAr.put(lb, ab);
                String prevL = arToLat.get(ab);
                if (prevL == null || lb.length() < prevL.length()) arToLat.put(ab, lb);
            }
        } catch (Throwable ig) { }
        price[n] = priceTxt == null ? "" : priceTxt;
        String sb = (active != null && active.trim().length() > 0) ? active : (company == null ? "" : company);
        sub[n] = sb.length() > 34 ? sb.substring(0, 34) : sb;
        n++;
    }

    private void grow() {
        cap = cap + (cap >> 1) + 1024;
        ids = copy(ids, cap); nameN = copy(nameN, cap); ingN = copy(ingN, cap);
        coN = copy(coN, cap); disp = copy(disp, cap); price = copy(price, cap); sub = copy(sub, cap);
        long[] mr = new long[cap]; System.arraycopy(maskRaw, 0, mr, 0, maskRaw.length); maskRaw = mr;
        long[] ms = new long[cap]; System.arraycopy(maskSkel, 0, ms, 0, maskSkel.length); maskSkel = ms;
        short[] nt = new short[cap]; System.arraycopy(ntok, 0, nt, 0, ntok.length); ntok = nt;
    }

    private static int[] copy(int[] a, int cap) { int[] b = new int[cap]; System.arraycopy(a, 0, b, 0, a.length); return b; }
    private static String[] copy(String[] a, int cap) { String[] b = new String[cap]; System.arraycopy(a, 0, b, 0, a.length); return b; }

    String display(int id) {
        int i = indexOf(id);
        return i < 0 ? "" : disp[i];
    }

    String subOf(int id) {
        int i = indexOf(id);
        return i < 0 ? "" : sub[i];
    }

    String priceOf(int id) {
        int i = indexOf(id);
        return i < 0 ? "" : price[i];
    }

    private int indexOf(int id) {
        int lo = 0, hi = n - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            int v = ids[mid];
            if (v == id) return mid;
            if (v < id) lo = mid + 1; else hi = mid - 1;
        }
        return -1;
    }

    // ===================== فلتر الحروف (bloom) =====================

    /** بت واحد لكل حرف: لاتيني 0-25، أرقام 26-35، عربي 36-63. */
    static long mask(String s) {
        long m = 0L;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            int bit;
            if (c >= 'a' && c <= 'z') bit = c - 'a';
            else if (c >= 'A' && c <= 'Z') bit = c - 'A';
            else if (c >= '0' && c <= '9') bit = 26 + (c - '0');
            else if (c >= 0x0627 && c <= 0x064A) bit = 36 + ((c - 0x0627) % 28);
            else if (c == 0x0649) bit = 36 + 10;
            else if (c == 0x0629) bit = 36 + 11;
            else continue;
            m |= (1L << bit);
        }
        return m;
    }

    /** نفس الفلتر بس على السكل اللاتيني (عشان العربي يلاقي اللاتيني). */
    static long skelMask(String normed) {
        long m = 0L;
        String[] t = Arabic.tokens(normed);
        for (int i = 0; i < t.length; i++) {
            String sk = Arabic.skel(t[i]);
            for (int k = 0; k < sk.length(); k++) {
                char c = sk.charAt(k);
                if (c >= 'a' && c <= 'z') m |= (1L << (c - 'a'));
                else if (c >= '0' && c <= '9') m |= (1L << (26 + (c - '0')));
            }
        }
        return m;
    }

    static int missing(long row, long tok) {
        return Long.bitCount(tok & ~row);
    }

    // ===================== البحث =====================

    ArrayList<Hit> search(String rawQuery, int limit) {
        return run(rawQuery, limit, false);
    }

    /**
     * وضع سطر الـOCR: بيسمح بكلمات كتير ملهاش لازمة، وبيوزن بالندرة،
     * ويرجّع أحسن دواء واحد بس (أو null لو مفيش ثقة كفاية).
     */
    Hit searchLine(String line, float minAbs) {
        ArrayList<Hit> hits = run(line, 3, true);
        if (hits.isEmpty()) return null;
        Hit h = hits.get(0);
        // البوابة: براند أو جملة مادة فعالة كاملة، ومجموع الوزن يكفي. مفيش تخمين.
        if (!h.confident || h.abs < minAbs) return null;
        return h;
    }

    /** نفس سطر الـOCR بس بيرجّع لحد N مرشحين (الاسم التجاري وأشكاله المختلفة). */
    ArrayList<Hit> searchLineList(String line, float minAbs, int max) {
        ArrayList<Hit> hits = run(line, Math.max(3, max * 3), true);
        ArrayList<Hit> out = new ArrayList<Hit>();
        if (hits.isEmpty()) return out;
        Hit best = hits.get(0);
        if (!best.confident || best.abs < minAbs) return out;
        for (int i = 0; i < hits.size() && out.size() < max; i++) {
            Hit h = hits.get(i);
            if (!h.confident) continue;
            if (h.abs < best.abs * 0.72f) continue;
            out.add(h);
        }
        return out;
    }

    private ArrayList<Hit> run(String rawQuery, int limit, boolean lineMode) {
        ArrayList<Hit> out = new ArrayList<Hit>();
        if (rawQuery == null) return out;
        String q = Arabic.norm(rawQuery);
        String[] toks = Arabic.tokens(q);
        if (toks.length == 0 || n == 0) return out;
        if (toks.length > 12) toks = longest(toks, 12);

        int m = toks.length;
        if (m == 0) return out;
        String[] skel = new String[m];
        boolean[] arab = new boolean[m];
        long[] tMask = new long[m], tSkel = new long[m];
        for (int i = 0; i < m; i++) {
            skel[i] = Arabic.skel(toks[i]);
            arab[i] = Arabic.isArabic(toks[i]);
            tMask[i] = mask(toks[i]);
            tSkel[i] = skelMask(toks[i]);
        }

        // ---------- الأوزان ----------
        float[] w = new float[m];
        float totalW = 0f;
        if (lineMode) {
            // ندرو الكلمات اللي موجودة في نسبة كبيرة من الأدوية (شراب، اقراص، جم...)
            int step = Math.max(1, n / 2500);
            int[] df = new int[m];
            int rows = 0;
            float[] buf = new float[m];
            for (int r = 0; r < n; r += step) {
                rows++;
                fill(buf, m, toks, skel, arab, nameN[r], ingN[r], coN[r], false);
                for (int i = 0; i < m; i++) if (buf[i] >= 0.6f) df[i]++;
            }
            for (int i = 0; i < m; i++) {
                double dfEst = Math.max(1.0, (double) df[i] * step);
                double idf = Math.log(1.0 + n / dfEst) / Math.log(2.0);
                w[i] = (float) (Math.pow(toks[i].length(), 0.9) * Math.max(0.35, Math.min(12.0, idf)));
                if (PACK.contains(toks[i])) w[i] *= 0.35f;   // «لوشن» و«اقراص» مش هي اللي بتفرّق الدوا
                if (GENERIC.contains(toks[i])) w[i] *= 0.15f;  // «صوديوم» لوحدها مش دوا
                totalW += w[i];
            }
        } else {
            for (int i = 0; i < m; i++) {
                w[i] = (float) Math.pow(toks[i].length(), 1.25);
                totalW += w[i];
            }
        }

        // شكل الدواء في السطر (قطرة، مرهم، كبسولة...) — لو اتحدد، بيلغي أي شكل تاني
        String qForm = null;
        for (int i = 0; i < m; i++) {
            String f = formOf(toks[i]);
            if (f != null) { qForm = f; break; }
        }

        // ---------- الكلمات اللي بتفرّق الدوا فعلاً ----------
        // كلمة مميّزة = مش عامة، مش رقم، وطويلة كفاية. لازم واحدة منها تتطابق،
        // وإلا أي دواء فيه «صوديوم» هيطلع لصورة فيها «هيالورونات الصوديوم».
        if (lineMode && !anyDistinctWord(toks)) return out;
        java.util.HashSet<String> manufacturers = lineMode ? coWords() : null;
        java.util.HashSet<String> common = lineMode ? nameCommon() : null;
        boolean[] distinct = new boolean[m];
        boolean anyDistinct = false;
        for (int i = 0; i < m; i++) {
            distinct[i] = !GENERIC.contains(toks[i]) && !isDigits(toks[i]) && toks[i].length() >= 4
                    && (manufacturers == null || !manufacturers.contains(toks[i]))
                    && (common == null || !common.contains(toks[i]));
            if (distinct[i]) anyDistinct = true;
        }
        // جملة المادة الفعالة: أندر كلمتين مميّزتين ورا بعض في السطر لازم يبقوا ورا بعض في الصف
        // كل جملتين مميّزتين ورا بعض: أي واحدة فيهم تطابق الصف تكفي
        String[] phrases = new String[0];
        if (lineMode && m > 1) {
            String[] tmp = new String[3];
            float[] pw = new float[3];
            int k = 0;
            for (int i = 0; i + 1 < m; i++) {
                if (!distinct[i] || !distinct[i + 1]) continue;
                String ph = toks[i] + " " + toks[i + 1];
                float p = w[i] + w[i + 1];
                if (k < 3) { tmp[k] = ph; pw[k] = p; k++; }
                else {
                    int lo = 0;
                    for (int j = 1; j < 3; j++) if (pw[j] < pw[lo]) lo = j;
                    if (p > pw[lo]) { tmp[lo] = ph; pw[lo] = p; }
                }
            }
            phrases = new String[k];
            System.arraycopy(tmp, 0, phrases, 0, k);
        }

        // ---------- فلتر الحروف: بنشوف الكلمة الأهم بس ----------
        int[] order = new int[m];
        for (int i = 0; i < m; i++) order[i] = i;
        for (int i = 1; i < m; i++) {
            int v = order[i], j = i - 1;
            while (j >= 0 && w[order[j]] < w[v]) { order[j + 1] = order[j]; j--; }
            order[j + 1] = v;
        }
        int longest = 0;
        for (int i = 0; i < m; i++) if (toks[i].length() > toks[longest].length()) longest = i;

        // ---------- مرحلة 1: أطول/أهم كلمة على كل الصفوف (رخيصة، وبدون سقف عشوائي) ----------
        // المرشحين: في البحث المكتوب كلمة واحدة (الأطول)، وفي سطر OCR بنجمع
        // من أهم 3 كلمات مميّزة — عشان سطر فيه براند + مادة فعالة مايتحسمش بكلمة واحدة.
        int[] cand;
        if (lineMode) {
            int[] tmp = new int[3];
            int k = 0;
            for (int oi = 0; oi < m && k < 3; oi++) {
                int idx = order[oi];
                if (!distinct[idx]) continue;
                tmp[k++] = idx;
            }
            if (k == 0) tmp[k++] = order[0];
            cand = new int[k];
            System.arraycopy(tmp, 0, cand, 0, k);
        } else {
            cand = new int[]{longest};
        }
        int[] survivors = new int[Math.min(n, 20000)];
        int sc = 0;
        float[] one = new float[1];
        String[] oneTok = new String[1];
        String[] oneSkel = new String[1];
        boolean[] oneArab = new boolean[1];
        // الأول الاسم بس (ده اللي بيسأل عنه الناس)، وبعدين المادة الفعالة والشركة لو النتايج قليلة
        for (int r = 0; r < n; r++) {
            boolean ok = false;
            for (int ci = 0; ci < cand.length && !ok; ci++) {
                int ti = cand[ci];
                int allowed = toks[ti].length() >= 8 ? 2 : (toks[ti].length() >= 4 ? 1 : 0);
                if (missing(maskRaw[r], tMask[ti]) > allowed && missing(maskSkel[r], tSkel[ti]) > allowed) continue;
                oneTok[0] = toks[ti];
                oneSkel[0] = skel[ti];
                oneArab[0] = arab[ti];
                one[0] = 0f;
                fillField(one, 1, oneTok, oneSkel, oneArab, nameN[r], false);
                if (one[0] > 0.05f) ok = true;
            }
            if (ok) {
                if (sc == survivors.length) break;
                survivors[sc++] = r;
            }
        }
        if (sc < 20) {
            for (int r = 0; r < n; r++) {
                boolean dup = false;
                for (int k = 0; k < sc; k++) if (survivors[k] == r) { dup = true; break; }
                if (dup) continue;
                boolean ok = false;
                for (int ci = 0; ci < cand.length && !ok; ci++) {
                    int ti = cand[ci];
                    int allowed = toks[ti].length() >= 8 ? 2 : (toks[ti].length() >= 4 ? 1 : 0);
                    if (missing(maskRaw[r], tMask[ti]) > allowed && missing(maskSkel[r], tSkel[ti]) > allowed) continue;
                    oneTok[0] = toks[ti];
                    oneSkel[0] = skel[ti];
                    oneArab[0] = arab[ti];
                    one[0] = 0f;
                    fillField(one, 1, oneTok, oneSkel, oneArab, ingN[r], false);
                    if (one[0] < 0.05f) {
                        one[0] = 0f;
                        fillField(one, 1, oneTok, oneSkel, oneArab, coN[r], false);
                    }
                    if (one[0] > 0.05f) ok = true;
                }
                if (ok) {
                    if (sc == survivors.length) break;
                    survivors[sc++] = r;
                }
            }
        }
        // لو النتائج قليلة، جرّب الكلمة التانية كمان
        if (sc < 12 && m > 1) {
            int tj = order[1];
            int allow2 = toks[tj].length() >= 8 ? 2 : (toks[tj].length() >= 4 ? 1 : 0);
            for (int r = 0; r < n && sc < survivors.length; r++) {
                boolean dup = false;
                for (int k = 0; k < sc; k++) if (survivors[k] == r) { dup = true; break; }
                if (dup) continue;
                if (missing(maskRaw[r], tMask[tj]) > allow2 && missing(maskSkel[r], tSkel[tj]) > allow2) continue;
                one[0] = 0f;
                fillField(one, 1, new String[]{toks[tj]}, new String[]{skel[tj]}, new boolean[]{arab[tj]}, nameN[r], false);
                if (one[0] > 0.05f) survivors[sc++] = r;
            }
        }

        // ---------- إعادة وزن على المرشحين نفسهم ----------
        // «لوشن» موجودة في نص المرشحين، فوزنها لازم يبقى تقريباً صفر.
        // الكلمة اللي بتفرّق الدوا (كاشو، كونجستال) هي اللي وزنها بيفضل عالي.
        if (lineMode && sc > 2) {
            int[] df2 = new int[m];
            float[] b2 = new float[m];
            for (int k = 0; k < sc; k++) {
                int r = survivors[k];
                for (int i = 0; i < m; i++) b2[i] = 0f;
                fillField(b2, m, toks, skel, arab, nameN[r], true);
                for (int i = 0; i < m; i++) if (b2[i] >= 0.6f) df2[i]++;
            }
            totalW = 0f;
            for (int i = 0; i < m; i++) {
                double idf2 = Math.log(2.0 + (double) sc / (1.0 + df2[i]));
                w[i] = (float) (Math.pow(toks[i].length(), 0.9) * Math.max(0.2, Math.min(3.0, idf2)));
                if (PACK.contains(toks[i])) w[i] *= 0.5f;
                totalW += w[i];
            }
        }

        // ---------- الدرجة الكاملة ----------
        ArrayList<Hit> keep = new ArrayList<Hit>(Math.min(sc, 512));
        float[] qn = new float[m], qi = new float[m], qc = new float[m];
        for (int k = 0; k < sc; k++) {
            int r = survivors[k];
            for (int i = 0; i < m; i++) { qn[i] = 0; qi[i] = 0; qc[i] = 0; }
            fillField(qn, m, toks, skel, arab, nameN[r], false);
            fillField(qi, m, toks, skel, arab, ingN[r], false);
            fillField(qc, m, toks, skel, arab, coN[r], false);
            boolean distinctPhraseInIng = false;
            {
                boolean any = false, all = true;
                for (int i = 0; i < m; i++) {
                    if (!distinct[i]) continue;
                    any = true;
                    if (qi[i] < 0.78f) { all = false; break; }
                }
                distinctPhraseInIng = any && all;
            }
            boolean phraseOk = phrases.length == 0;
            boolean brandPhrase = false;
            for (int pi = 0; pi < phrases.length; pi++) {
                if (nameN[r].indexOf(phrases[pi]) >= 0) { phraseOk = true; brandPhrase = true; }
                else if (ingN[r].indexOf(phrases[pi]) >= 0) phraseOk = true;
            }
            // شكل الدواء: «قطرة عين» في الصورة مايصحّش يتجاوب عليها «كبسولة»
            if (qForm != null) {
                String docForm = formOfText(nameN[r]);
                if (docForm != null && !qForm.equals(docForm)) continue;
            }
            float got = 0f, matchedW = 0f, abs = 0f;
            int matched = 0;
            boolean nameHit = false, longestOk = false, distinctHit = false;
            float bestNameQ = 0f;
            int bestNameLen = 0;
            String bestNameTok = null;
            boolean onlyNumbers = true;
            for (int i = 0; i < m; i++) {
                float qBest = Math.max(qn[i] * W_NAME, Math.max(qi[i] * W_ING, qc[i] * W_CO));
                if (qBest > 0.05f) {
                    got += w[i] * qBest;
                    abs += w[i] * qBest;
                    matchedW += w[i];
                    matched++;
                    if (qn[i] >= 0.5f) nameHit = true;
                    // المصنّع (Orchidia, Eva, Amoun...) عمره ما يبقى سبب كافي لوحده
                    if (distinct[i] && (qn[i] >= 0.78f || qi[i] >= 0.78f)) distinctHit = true;
                    if (i == longest) longestOk = true;
                    if (!PACK.contains(toks[i]) && toks[i].length() >= 4 && qn[i] > bestNameQ) {
                        bestNameQ = qn[i]; bestNameLen = toks[i].length(); bestNameTok = toks[i];
                    }
                    if (!isDigits(toks[i])) onlyNumbers = false;
                }
            }
            if (matched == 0) continue;
            if (!lineMode) {
                if (!longestOk) continue;
            } else {
                // سطر OCR: لازم اتفاق على البراند أو على جملة المادة الفعالة.
                // المصنّع والشكل والتركيز لوحدهم مايكفيوش.
                if (onlyNumbers) continue;
                boolean ingPhrase = distinctPhraseInIng;
                // كام كلمة مميّزة اتطابقت فعلاً؟
                int distinctMatched = 0;
                int distinctCount = 0;
                for (int i = 0; i < m; i++) {
                    if (!distinct[i]) continue;
                    distinctCount++;
                    float qq = Math.max(qn[i], Math.max(qi[i], qc[i]));
                    if (qq >= 0.78f) distinctMatched++;
                }
                // كلمة واحدة غامضة مش كفاية لما السطر فيه أكتر من كلمة مميّزة:
                // «GLIAN» مش «جلوكوزامين»، ومطابقة حرف أو اتنين بتطلّع غسول للسيدات.
                if (!brandPhrase && !distinctPhraseInIng && distinctCount > 1 && distinctMatched < 2) continue;
                // براند = كلمة مميّزة في أول كلمتين من الاسم (البراند بيبدأ الاسم دايماً).
                // «اوركيديا» في «ميثيل فوليت اوركيديا» مش براند، فهي في آخر الاسم.
                boolean brandWord = false;
                String[] dw = Arabic.tokens(nameN[r]);
                String head = dw.length == 0 ? "" : (dw.length == 1 ? dw[0] : dw[0] + " " + dw[1]);
                if (head.length() > 0) {
                    for (int i = 0; i < m; i++) {
                        if (!distinct[i]) continue;
                        if (bestIn(head, toks[i], skel[i], arab[i]) >= 0.78f) { brandWord = true; break; }
                    }
                }
                if (!brandWord && !brandPhrase && !ingPhrase) continue;
                if (!phraseOk && !ingPhrase) continue;
                if (!brandPhrase && !ingPhrase && matchedW < totalW * 0.20f) continue;
            }
            float score = got / Math.max(0.0001f, totalW);
            if (!lineMode && score < MIN_SCORE) continue;
            if (matched == m) score += 0.08f;
            // اتفاق التركيز/الحجم (0.2 و10 مل) بيفرّق بين علبتين من نفس البراند
            if (lineMode) {
                int digits = 0;
                for (int i = 0; i < m; i++) if (isDigits(toks[i]) && Math.max(qn[i], Math.max(qi[i], qc[i])) >= 0.5f) digits++;
                score += Math.min(3, digits) * 0.03f;
            }
            if (nameHit) score += 0.05f;
            Hit h = new Hit();
            h.confident = nameHit || brandPhrase || distinctPhraseInIng;
            h.id = ids[r];
            h.score = score;
            h.abs = abs;
            h.nameHit = nameHit;
            h.matched = matched;
            h.ntok = ntok[r];
            keep.add(h);
        }
        Collections.sort(keep, new Comparator<Hit>() {
            public int compare(Hit a, Hit b) {
                if (a.score != b.score) return a.score > b.score ? -1 : 1;
                if (a.nameHit != b.nameHit) return a.nameHit ? -1 : 1;
                if (a.matched != b.matched) return b.matched - a.matched;
                if (a.ntok != b.ntok) return a.ntok - b.ntok;
                return a.id - b.id;
            }
        });
        int lim = Math.min(limit, keep.size());
        for (int i = 0; i < lim; i++) out.add(keep.get(i));
        return out;
    }

    /**
     * كلمة مصنع = كلمة ظهرت في عمود الشركة في صفوف كتير. المصنع عمره ما يبقى سبب
     * كافي لعرض دواء، حتى لو اسمه جوه اسم المنتج («ميثيل فوليت اوركيديا»).
     */
    private java.util.HashSet<String> coWords() {
        if (coWords != null) return coWords;
        java.util.HashMap<String, Integer> df = new java.util.HashMap<String, Integer>();
        for (int r = 0; r < n; r++) {
            String[] t = Arabic.tokens(coN[r]);
            for (int i = 0; i < t.length; i++) {
                Integer v = df.get(t[i]);
                df.put(t[i], v == null ? 1 : v + 1);
            }
        }
        java.util.HashSet<String> out = new java.util.HashSet<String>();
        for (java.util.Map.Entry<String, Integer> e : df.entrySet()) {
            if (e.getValue() >= 8) out.add(e.getKey());
        }
        coWords = out;
        return out;
    }

    /**
     * اختيار الاستعلام من سطور الـOCR: البراند الأول (أقل كلمات مميّزة وأقصر سطر)،
     * وبعده سطور المكونات كاملة. السطور اللي كلها فئات/مصانع/أشكال/أعداد بتتشال.
     * المنطق هنا (مش في الشاشة) عشان يتختبر على الكمبيوتر.
     */
    static String[] pickQueries(DrugIndex ix, String ocrText) {
        String[] lines = ocrText == null ? new String[0] : ocrText.split("\n");
        ArrayList<String> brand = new ArrayList<String>();
        final ArrayList<int[]> brandKey = new ArrayList<int[]>();
        ArrayList<String> ing = new ArrayList<String>();
        final ArrayList<Integer> ingKey = new ArrayList<Integer>();
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.length() < 3) continue;
            String[] toks = Arabic.tokens(Arabic.norm(line));
            int distinct = 0, latin = 0, inNames = 0, rarest = Integer.MAX_VALUE;
            for (int k = 0; k < toks.length; k++) {
                if (!ix.distinctWord(toks[k])) continue;
                distinct++;
                if (!Arabic.isArabic(toks[k])) latin++;
                int df = ix.dfOf(toks[k]);
                if (df >= 1) { inNames++; if (df < rarest) rarest = df; }
            }
            if (distinct == 0) continue;
            // كلمة براند = كلمة مميّزة وموجودة فعلاً في أسماء منتجات.
            // سطر كله كلام مش موجود في الأسماء (Supports Joints Health) مش براند.
            if (inNames > 0 && distinct <= 4) {
                brand.add(line);
                brandKey.add(new int[]{distinct, rarest == Integer.MAX_VALUE ? 999999 : rarest,
                        latin > 0 ? 0 : 1, line.length()});
            } else {
                ing.add(line);
                ingKey.add(distinct);
            }
        }
        Integer[] bi = new Integer[brand.size()];
        for (int i = 0; i < bi.length; i++) bi[i] = i;
        java.util.Arrays.sort(bi, new java.util.Comparator<Integer>() {
            public int compare(Integer a, Integer b) {
                int[] ka = brandKey.get(a), kb = brandKey.get(b);
                if (ka[0] != kb[0]) return ka[0] - kb[0];      // أقل كلمات = اسم دوا
                if (ka[1] != kb[1]) return ka[1] - kb[1];      // الأندر أولاً
                if (ka[2] != kb[2]) return ka[2] - kb[2];      // اللاتيني قبل العربي
                return ka[3] - kb[3];
            }
        });
        Integer[] ii = new Integer[ing.size()];
        for (int i = 0; i < ii.length; i++) ii[i] = i;
        java.util.Arrays.sort(ii, new java.util.Comparator<Integer>() {
            public int compare(Integer a, Integer b) { return ingKey.get(b) - ingKey.get(a); }
        });
        ArrayList<String> outList = new ArrayList<String>();
        for (int i = 0; i < bi.length; i++) {
            String line = brand.get(bi[i]);
            outList.add(line);
            // خريطة اللغتين: «Polyfresh» تجيب «بولي فريش» — بنحطها بعد السطر مباشرة
            String cross = ix.crossOf(line);
            if (cross.length() > 0 && !outList.contains(cross)) outList.add(cross);
        }
        for (int i = 0; i < ii.length; i++) outList.add(ing.get(ii[i]));
        return outList.toArray(new String[0]);
    }

    /** النص ده كلام مقروء فعلاً ولا خربطة OCR؟ (عشان نقول «مقدرتش أقرا» بدل «مش في القاعدة») */
    static boolean looksReadable(String text) {
        if (text == null) return false;
        int letters = 0, longTokens = 0, longest = 0;
        String[] toks = text.split("\\s+");
        for (int i = 0; i < toks.length; i++) {
            int n = 0;
            for (int k = 0; k < toks[i].length(); k++) {
                char c = toks[i].charAt(k);
                if (Character.isLetter(c) || (c >= 0x0621 && c <= 0x064A)) n++;
            }
            letters += n;
            if (n >= 4) longTokens++;
            if (n > longest) longest = n;
        }
        // الخربطة بتطلع كسر كلمات قصيرة: لازم كلمة 6 حروف أو كلمتين 4+
        return letters >= 8 && (longTokens >= 2 || longest >= 6);
    }

    /** كام صف فيه الكلمة دي في أسماء المنتجات — بتحدد ندرتها. */
    int dfOf(String tok) {
        Integer v = nameDf().get(tok);
        return v == null ? 0 : v;
    }

    private java.util.HashMap<String, Integer> nameDfMap = null;

    private java.util.HashMap<String, Integer> nameDf() {
        if (nameDfMap != null) return nameDfMap;
        java.util.HashMap<String, Integer> df = new java.util.HashMap<String, Integer>();
        for (int r = 0; r < n; r++) {
            String[] t = Arabic.tokens(nameN[r]);
            for (int i = 0; i < t.length; i++) {
                Integer v = df.get(t[i]);
                df.put(t[i], v == null ? 1 : v + 1);
            }
        }
        nameDfMap = df;
        return df;
    }

    /** كلمة تصلح إنها مفتاح بحث: مش فئة، مش مصنع، مش رقم، وطويلة كفاية. */
    boolean distinctWord(String tok) {
        return tok != null && !GENERIC.contains(tok) && !isDigits(tok) && tok.length() >= 4
                && !coWords().contains(tok) && !nameCommon().contains(tok);
    }

    static boolean anyDistinctWord(String[] toks) {
        for (int i = 0; i < toks.length; i++) {
            if (!GENERIC.contains(toks[i]) && !isDigits(toks[i]) && toks[i].length() >= 4) return true;
        }
        return false;
    }

    /** شكل الدواء لكلمة واحدة، أو null لو مش شكل. */
    static String formOf(String t) {
        if (t == null) return null;
        if (t.equals("قطره") || t.equals("قطرة") || t.equals("نقط") || t.equals("قطرات")) return "قطرة";
        if (t.equals("مرهم") || t.equals("مراهم")) return "مرهم";
        if (t.equals("كبسوله") || t.equals("كبسولات") || t.equals("كبسولة") || t.equals("قرص") || t.equals("اقراص") || t.equals("اقرص")) return "كبسولة";
        if (t.equals("شراب") || t.equals("معلق")) return "شراب";
        if (t.equals("حقن") || t.equals("امبول") || t.equals("فيال") || t.equals("امبولات")) return "حقن";
        if (t.equals("كريم") || t.equals("لوشن") || t.equals("جل")) return "كريم";
        if (t.equals("لبوس") || t.equals("تحاميل")) return "لبوس";
        return null;
    }

    /** شكل الدواء في نص مطبّع (أول شكل موجود). */
    static String formOfText(String normed) {
        if (normed == null) return null;
        String[] t = Arabic.tokens(normed);
        for (int i = 0; i < t.length; i++) {
            String f = formOf(t[i]);
            if (f != null) return f;
        }
        return null;
    }

    /** أعلى جودة لكل كلمة استعلام على الحقول التلاتة، بقراءة كلمات الصف مرة واحدة. */
    private static void fill(float[] dest, int m, String[] toks, String[] skel, boolean[] arab,
                             String name, String ing, String co, boolean cheap) {
        for (int i = 0; i < m; i++) dest[i] = 0f;
        fillField(dest, m, toks, skel, arab, name, cheap);
        // المادة الفعالة والشركة أوزانهم أقل، فبنحسبهم في مصفوفة مؤقتة
        float[] tmp = tmp(m);
        fillField(tmp, m, toks, skel, arab, ing, cheap);
        for (int i = 0; i < m; i++) { float v = tmp[i] * W_ING; if (v > dest[i]) dest[i] = v; }
        for (int i = 0; i < m; i++) tmp[i] = 0f;
        fillField(tmp, m, toks, skel, arab, co, cheap);
        for (int i = 0; i < m; i++) { float v = tmp[i] * W_CO; if (v > dest[i]) dest[i] = v; }
    }

    private static final ThreadLocal<float[]> TL = new ThreadLocal<float[]>() {
        protected float[] initialValue() { return new float[16]; }
    };

    private static float[] tmp(int m) {
        float[] a = TL.get();
        if (a.length < m) { a = new float[Math.max(m, 16)]; TL.set(a); }
        for (int i = 0; i < m; i++) a[i] = 0f;
        return a;
    }

    /** أعلى جودة لكل كلمة استعلام جوه حقل واحد. */
    private static void fillField(float[] dest, int m, String[] toks, String[] skel, boolean[] arab,
                                  String hay, boolean cheap) {
        if (hay == null || hay.length() == 0) return;
        int hn = hay.length();
        int i = 0;
        boolean first = true;
        while (i < hn) {
            while (i < hn && hay.charAt(i) == ' ') i++;
            int s = i;
            while (i < hn && hay.charAt(i) != ' ') i++;
            int len = i - s;
            if (len == 0) continue;
            boolean hayArabic = isArabicAt(hay, s, len);
            for (int t = 0; t < m; t++) {
                float q = pair(hay, s, len, toks[t], skel[t], arab[t], hayArabic, cheap);
                if (q > 0f && first && q < 0.9f) q = Math.min(1f, q + 0.05f); // أول كلمة في الاسم = اسم العلم
                if (q > dest[t]) dest[t] = q;
            }
            first = false;
        }
    }

    /** أحسن جودة تطابق للكلمة tok جوه نص مطبّع hay. صفر = مفيش. */
    static float bestIn(String hay, String tok, String tokSkel, boolean tokArabic, boolean cheap) {
        float[] d = new float[1];
        String[] t = {tok};
        String[] sk = {tokSkel};
        boolean[] ar = {tokArabic};
        fillField(d, 1, t, sk, ar, hay, cheap);
        return d[0];
    }

    static float bestIn(String hay, String tok, String tokSkel, boolean tokArabic) {
        return bestIn(hay, tok, tokSkel, tokArabic, false);
    }

    /** جودة تطابق مقطع hay[s..s+len) مع الكلمة tok. */
    static float pair(String hay, int s, int len, String tok, String tokSkel, boolean tokArabic,
                      boolean hayArabic, boolean cheap) {
        int tn = tok.length();
        boolean tokNum = isDigits(tok);
        if (tokNum) {
            // رقم (تركيز، عدد أقراص، وزن) لازم يتطابق بالظبط: 140 مش 10
            return (len == tn && regionEquals(hay, s, tok)) ? 1.0f : 0f;
        }
        if (len == tn && regionEquals(hay, s, tok)) return 1.0f;
        int diff = Math.abs(len - tn);
        if (diff <= 3 && Math.min(len, tn) >= 3) {
            // اللي بيكتب بادئة من الاسم (بنادول -> بندو) أقرب من اسم الدوا أقصر من اللي اتكتب
            if (len < tn) { if (startsWith(tok, hay, s, len)) return 0.78f; }
            else { if (startsWith(hay, s, tok)) return 0.92f; }
        }
        int max = tn <= 4 ? 1 : (tn <= 7 ? 2 : 2);
        if (diff <= max) {
            int d = Arabic.dist(hay, s, len, tok, 0, tn, max);
            if (d == 1) return 0.80f;
            if (d == 2) return 0.66f;
        }
        if (cheap) return 0f;
        if (tokSkel != null && tokSkel.length() >= 3 && tn >= 4 && tokArabic != hayArabic) {
            String hs = Arabic.skel(hay.substring(s, s + len));
            // سكل قصير (زي dt أو kb) بيتطابق مع حاجات كتير، فمش بنقبله غير لو طويل كفاية
            if (hs.length() >= 3) {
                if (hs.equals(tokSkel)) return 0.80f;
                if (Math.min(hs.length(), tokSkel.length()) >= 4 && Arabic.dist(hs, tokSkel, 1) == 1) return 0.66f;
            }
        }
        if (Math.min(len, tn) >= 4 && diff >= 3) {
            if (len < tn) { if (contains(tok, hay.substring(s, s + len))) return 0.55f; }
            else { if (contains(hay.substring(s, s + len), tok)) return 0.55f; }
        }
        return 0f;
    }

    private static boolean isArabicAt(String hay, int s, int len) {
        for (int i = s; i < s + len; i++) {
            char c = hay.charAt(i);
            if (c >= 0x0627 && c <= 0x06D3) return true;
        }
        return false;
    }

    private static boolean regionEquals(String hay, int s, String tok) {
        for (int i = 0; i < tok.length(); i++) if (hay.charAt(s + i) != tok.charAt(i)) return false;
        return true;
    }

    private static boolean startsWith(String tok, String hay, int s, int len) {
        for (int i = 0; i < len; i++) if (tok.charAt(i) != hay.charAt(s + i)) return false;
        return true;
    }

    private static boolean startsWith(String hay, int s, String tok) {
        for (int i = 0; i < tok.length(); i++) if (hay.charAt(s + i) != tok.charAt(i)) return false;
        return true;
    }

    private static boolean contains(String outer, String inner) {
        if (inner.length() == 0) return false;
        int last = outer.length() - inner.length();
        for (int i = 0; i <= last; i++) {
            int k = 0;
            while (k < inner.length() && outer.charAt(i + k) == inner.charAt(k)) k++;
            if (k == inner.length()) return true;
        }
        return false;
    }

    private static boolean isDigits(String t) {
        if (t.length() == 0) return false;
        for (int i = 0; i < t.length(); i++) if (t.charAt(i) < '0' || t.charAt(i) > '9') return false;
        return true;
    }

    private static String[] longest(String[] toks, int k) {
        String[] c = toks.clone();
        java.util.Arrays.sort(c, new Comparator<String>() {
            public int compare(String a, String b) { return b.length() - a.length(); }
        });
        String[] out = new String[Math.min(k, c.length)];
        System.arraycopy(c, 0, out, 0, out.length);
        return out;
    }
}
