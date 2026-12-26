package nafez;

import java.util.*;

/**
 * NAFEZ search core (shared by the APK and the desktop JAR).
 *
 * - Arabic normalisation (tashkeel, tatweel, alef/ya/ta-marbuta folding, leading ال)
 * - Arabic <-> English synonyms, strong (same thing) and weak (brand/related)
 * - typo tolerance: Damerau-Levenshtein + trigram overlap
 * - inverted token index + trigram shortlist so a query stays in single-digit ms
 * - category classifier for the nine home categories
 *
 * No Android or JavaFX types here on purpose: both builds compile this same file.
 */
public final class NafezIndex {

    public static final String[] CATS = {
            "لابتوبات", "موبايلات", "تابلت", "شاشات", "تلفزيونات",
            "قطع كمبيوتر", "برنترات وماكينات تصوير", "باركود وكاشير", "إكسسوارات"
    };

    /** words that disqualify a product from a category even when a keyword matched */
    private static final String[][] CAT_EXCLUDE = {
            {"cooler", "fan", "bag", "sleeve", "stand", "charger", "adapter", "dock", "hub",
             "screen protector", "case", "keyboard", "mouse", "backpack", "مبرد", "مروحة", "شنطة", "شاحن",
             "كابل", "ستاند", "كفر", "حافظة", "كيبورد", "ماوس", "سماعة"},
            {}, {}, {}, {},
            {}, {}, {}, {}
    };

    public static final String[][] CAT_KEYS = {
            {"لابتوب", "لابتوبات", "نوتبوك", "laptop", "laptops", "notebook", "notebooks", "ماك بوك", "macbook",
             "thinkpad", "elitebook", "probook", "zbook", "precision", "latitude", "xps", "vostro", "ideapad",
             "yoga", "pavilion", "victus", "2 في 1", "2in1", "workstation laptop", "لابتوب مستعمل"},
            {"موبايل", "موبايلات", "هاتف", "تليفون", "phone", "phones", "smartphone", "mobile", "ايفون", "iphone",
             "galaxy", "redmi", "ريدمي", "poco", "infinix", "realme", "oppo", "vivo", "honor", "nokia", "شاومي", "xiaomi"},
            {"تابلت", "tablet", "tablets", "ipad", "ايباد", "matepad", "galaxy tab", "تاب"},
            {"شاشه", "شاشات", "monitor", "monitors", "display"},
            {"تلفزيون", "تلفزيونات", "تليفزيون", "tv", "television", "televisions", "smart tv"},
            {"قطع كمبيوتر", "مكونات", "كروت شاشة", "كارت شاشة", "gpu", "graphics card", "vga", "رام", "رامات", "ram",
             "ماذربورد", "motherboard", "باور", "power supply", "psu", "كيس", "case", "تبريد", "cooler", "cpu",
             "معالج", "processor", "هارد", "hdd", "ssd", "تجميعات", "pc build", "desktop", "كمبيوتر", "mini pc"},
            {"برنتر", "برنترات", "طابعة", "طابعات", "printer", "printers", "ماكينة تصوير", "ماكينات تصوير", "كوبير",
             "copier", "photocopier", "سكانر", "scanner", "أحبار", "احبار", "toner", "حبر", "ink", "plotter", "بلوتر"},
            {"باركود", "barcode", "كاشير", "pos", "نقاط بيع", "نقطة بيع", "cash drawer", "درج نقدية", "receipt printer",
             "طابعة ايصالات", "label printer", "قارئ باركود", "barcode scanner", "ميزان"},
            {"اكسسوارات", "إكسسوارات", "اكسسوار", "كيبورد", "keyboard", "ماوس", "mouse", "سماعة", "سماعات", "headset",
             "headphone", "شنطة", "حقيبة", "bag", "كابل", "cable", "شاحن", "charger", "adapter", "هاب", "hub",
             "docking", "دوكينج", "راوتر", "router", "شبكات", "network", "switch", "ويب كام", "webcam", "ستاند",
             "stand", "فلاشة", "flash", "memory card", "باور بانك", "power bank"}
    };

    /** same thing, different language/spelling: treated as an exact hit */
    private static final String[][] SYN_STRONG = {
            {"لابتوب", "لاب توب", "لابتوبات", "laptop", "notebook", "نوتبوك"},
            {"موبايل", "تليفون", "هاتف", "phone", "mobile", "smartphone", "موبايلات", "محمول"},
            {"شاشه", "شاشة", "monitor", "display", "شاشات"},
            {"تلفزيون", "تليفزيون", "tv", "television", "شاشة تلفزيون"},
            {"طابعة", "برنتر", "printer", "طابعات", "printers"},
            {"ماكينة تصوير", "كوبير", "copier", "photocopier", "ماكينات تصوير"},
            {"كارت شاشة", "كروت شاشة", "gpu", "vga", "graphics card", "rtx", "gtx", "radeon", "rx"},
            {"رام", "رامات", "ram", "memory", "ذاكرة"},
            {"ماذربورد", "motherboard", "mainboard"},
            {"باور", "psu", "power supply"},
            {"كيس", "case", "chassis", "كابينة"},
            {"تبريد", "cooler", "مبرد"},
            {"كيبورد", "keyboard"},
            {"ماوس", "mouse", "فارة"},
            {"سماعة", "سماعات", "headset", "headphone", "هيدفون"},
            {"راوتر", "router", "access point"},
            {"هارد", "ssd", "hdd", "storage", "تخزين"},
            {"باركود", "barcode"},
            {"كاشير", "pos", "point of sale", "نقاط بيع", "نقطة بيع"},
            {"تابلت", "tablet", "ipad", "ايباد", "تاب"},
            {"شاحن", "charger", "محول", "adapter"},
            {"شنطة", "حقيبة", "bag", "backpack"},
            {"كابل", "cable", "وصلة"},
            {"دوكينج", "docking", "dock", "hub", "هاب"},
            {"شبكة", "network", "networking", "شبكات"},
            {"كاميرا", "camera", "webcam"},
            {"سكانر", "scanner", "ماسح"},
            {"حبر", "toner", "ink", "احبار", "أحبار"},
            {"بلوتر", "plotter"},
            {"باور بانك", "power bank"},
            {"تجميعة", "تجميعات", "pc build", "باندل", "bundle"},
            {"ايفون", "iphone"},
            {"شاومي", "xiaomi", "ريدمي", "redmi"},
            {"سامسونج", "samsung", "سامسونغ"},
            {"لينوفو", "lenovo"},
            {"ديل", "dell"},
            {"اتش بي", "hp"},
            {"اسوس", "asus"},
            {"ايسر", "acer"},
            {"ام اس اي", "msi"},
            {"توشيبا", "toshiba"},
            {"كانون", "canon"},
            {"ابسون", "epson"},
            {"ريكو", "ricoh"},
            {"زيروكس", "xerox"},
            {"كيوسيرا", "kyocera"},
            {"بروذر", "brother"},
            {"هواوي", "huawei"},
            {"نوكيا", "nokia"},
            {"ابل", "apple", "ماك", "mac"}
    };

    /** related, not identical: brand vs product, helps recall, scores lower */
    private static final String[][] SYN_WEAK = {
            {"ايفون", "ابل", "apple"}, {"ايفون", "ios"}, {"تابلت", "ابل"}, {"سامسونج", "جالاكسي", "galaxy"},
            {"شاشه", "تلفزيون", "tv"}, {"لابتوب", "ماك بوك", "macbook"}, {"باركود", "كاشير", "pos"},
            {"طابعة", "باركود"}, {"كمبيوتر", "لابتوب"}, {"اكسسوارات", "كابل"}
    };

    public static final Map<String, List<String>> STRONG = new HashMap<String, List<String>>();
    public static final Map<String, List<String>> WEAK = new HashMap<String, List<String>>();
    /** things that are bought *for* a device: when the query names a device they must not lead */
    static final String[] ACCESSORY = {
            "كولر", "كولينج", "تبريد", "مبرد", "مروحة", "شنطة", "حافظة", "شاحن", "كابل", "محول", "وصلة",
            "ستاند", "غطاء", "سكرين", "لاصق", "كفر", "حماية", "كيبورد", "ماوس", "سماعة", "هيدفون",
            "cooler", "cooling", "fan", "bag", "sleeve", "case", "cover", "charger", "cable", "adapter",
            "stand", "screen protector", "keyboard", "mouse", "headset", "dock", "hub", "holder",
            "حقيبة", "حامل", "كفر", "جراب", "واقي", "ملصق", "شريط", "بكرة", "ورق", "رول",
            "paper", "roll", "label", "toner cartridge", "ink cartridge", "bracket", "support", "mount",
            "حامل", "دعامة", "مثبت", "laptop memory", "notebook memory", "كارت ميموري", "ميموري"
    };

    /** services and repairs are listings, not devices */
    static final String[] SERVICE = {"upgrade", "cleaning", "repair", "service", "installation", "maintenance",
            "صيانة", "تنظيف", "ترقية", "تركيب", "صيانه"};

    private static final Set<String> STOP = new HashSet<String>(Arrays.asList(
            "من", "في", "على", "عن", "مع", "و", "او", "ال", "the", "a", "an", "for", "of", "to"));

    static {
        for (String[] g : SYN_STRONG) {
            List<String> all = new ArrayList<String>();
            for (String w : g) all.add(norm(w));
            for (String w : g) {
                String k = norm(w);
                List<String> cur = STRONG.get(k);
                if (cur == null) { cur = new ArrayList<String>(); STRONG.put(k, cur); }
                for (String a : all) if (!a.equals(k) && !cur.contains(a)) cur.add(a);
            }
        }
        for (String[] g : SYN_WEAK) {
            List<String> all = new ArrayList<String>();
            for (String w : g) all.add(norm(w));
            for (String w : g) {
                String k = norm(w);
                List<String> cur = WEAK.get(k);
                if (cur == null) { cur = new ArrayList<String>(); WEAK.put(k, cur); }
                for (String a : all) if (!a.equals(k) && !cur.contains(a)) cur.add(a);
            }
        }
    }

    private NafezIndex() {}

    // ---------------------------------------------------------------- normalise

    public static String norm(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= 0x0610 && c <= 0x061A) || c == 0x0640 || (c >= 0x06D6 && c <= 0x06ED)) continue;
            if (c >= 0x0660 && c <= 0x0669) { b.append((char) ('0' + (c - 0x0660))); continue; }
            if (c >= 0x06F0 && c <= 0x06F9) { b.append((char) ('0' + (c - 0x06F0))); continue; }
            switch (c) {
                case 'أ': case 'إ': case 'آ': case 'ٱ': c = 'ا'; break;
                case 'ة': c = 'ه'; break;
                case 'ى': case 'ئ': c = 'ي'; break;
                case 'ؤ': c = 'و'; break;
                case 'ء': continue;
                default: break;
            }
            if (Character.isLetterOrDigit(c)) b.append(Character.toLowerCase(c));
            else b.append(' ');
        }
        return b.toString().replaceAll("\\s+", " ").trim();
    }

    public static String[] tokens(String s) {
        String n = norm(s);
        if (n.length() == 0) return new String[0];
        String[] raw = n.split(" ");
        List<String> out = new ArrayList<String>();
        for (String t : raw) {
            if (t.length() == 0 || STOP.contains(t)) continue;
            if (t.startsWith("ال") && t.length() > 4) t = t.substring(2);
            if (t.length() == 0) continue;
            out.add(t);
        }
        return out.toArray(new String[0]);
    }

    // ---------------------------------------------------------------- similarity

    /** Damerau-Levenshtein with an early exit at max+1 (transposition counts as one edit). */
    public static int edit(String a, String b, int max) {
        int la = a.length(), lb = b.length();
        if (Math.abs(la - lb) > max) return max + 1;
        int[] prev2 = new int[lb + 1], prev = new int[lb + 1], cur = new int[lb + 1];
        for (int j = 0; j <= lb; j++) prev[j] = j;
        for (int i = 1; i <= la; i++) {
            cur[0] = i;
            int rowMin = cur[0];
            for (int j = 1; j <= lb; j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                int v = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
                    v = Math.min(v, prev2[j - 2] + 1);
                }
                cur[j] = v;
                if (v < rowMin) rowMin = v;
            }
            if (rowMin > max) return max + 1;
            int[] t = prev2; prev2 = prev; prev = cur; cur = t;
        }
        return prev[lb];
    }

    public static double trigramOverlap(String a, String b) {
        Set<String> ta = tri(a), tb = tri(b);
        if (ta.isEmpty() || tb.isEmpty()) return 0;
        int inter = 0;
        for (String t : ta) if (tb.contains(t)) inter++;
        return (double) inter / (double) (ta.size() + tb.size() - inter);
    }

    public static Set<String> tri(String s) {
        Set<String> out = new HashSet<String>();
        String p = "  " + s + " ";
        for (int i = 0; i + 3 <= p.length(); i++) out.add(p.substring(i, i + 3));
        return out;
    }

    /** similarity of one query token to one indexed token, 0..1 */
    public static double tokenScore(String q, String h) {
        if (q.equals(h)) return 1.0;
        List<String> strong = STRONG.get(q);
        if (strong != null && strong.contains(h)) return 0.95;
        List<String> weak = WEAK.get(q);
        if (weak != null && weak.contains(h)) return 0.72;
        if (q.length() >= 3 && h.length() >= 3 && (h.startsWith(q) || q.startsWith(h))) return 0.86;
        if (strong != null) for (String s : strong) if (s.length() >= 4 && h.startsWith(s)) return 0.80;
        double t = trigramOverlap(q, h);
        if (t >= 0.50) return 0.60 + 0.30 * t;
        int maxD = q.length() <= 3 ? 0 : 2;
        if (maxD > 0) {
            int d = edit(q, h, maxD);
            if (d <= maxD) return 0.70 - 0.08 * d;
        }
        return 0;
    }

    // ---------------------------------------------------------------- index

    public static final class Doc {
        public String store, name, img, url, section, hay;
        public double price;
        String[] tok;
        int cat = -1;
        Set<String> tr;
    }

    public static final class Hit {
        public Doc doc;
        public double score;
        Hit(Doc d, double s) { doc = d; score = s; }
    }

    public static final class Index {
        public final List<Doc> docs = new ArrayList<Doc>();
        private final Map<String, int[]> tokenPost = new HashMap<String, int[]>();
        private final Map<String, int[]> triPost = new HashMap<String, int[]>();
        private final Map<String, int[]> catPost = new HashMap<String, int[]>();
        private final Map<String, int[]> storePost = new HashMap<String, int[]>();
        private String[] dict = new String[0];
        private Set<String>[] dictTri = new Set[0];
        private boolean built = false;
        public long buildMs = 0;

        public Doc add(String store, String name, double price, String img, String url, String section) {
            Doc d = new Doc();
            d.store = store == null ? "" : store;
            d.name = name == null ? "" : name;
            d.price = price;
            d.img = img == null ? "" : img;
            d.url = url == null ? "" : url;
            d.section = section == null ? "" : section;
            d.hay = norm(d.name + " " + d.section + " " + d.store);
            d.tok = tokens(d.name + " " + d.section + " " + d.store);
            d.cat = category(d.hay);
            docs.add(d);
            built = false;
            return d;
        }

        public int size() { return docs.size(); }

        public void build() {
            long t0 = System.currentTimeMillis();
            Map<String, List<Integer>> tp = new HashMap<String, List<Integer>>();
            Map<String, List<Integer>> gp = new HashMap<String, List<Integer>>();
            Map<String, List<Integer>> cp = new HashMap<String, List<Integer>>();
            Map<String, List<Integer>> sp = new HashMap<String, List<Integer>>();
            for (int i = 0; i < docs.size(); i++) {
                Doc d = docs.get(i);
                Set<String> seen = new HashSet<String>();
                for (String t : d.tok) {
                    if (!seen.add(t)) continue;
                    addTo(tp, t, i);
                    for (String g : tri(t)) addTo(gp, g, i);
                }
                if (d.cat >= 0) addTo(cp, "c" + d.cat, i);
                addTo(sp, d.store, i);
            }
            freeze(tp, tokenPost); freeze(gp, triPost); freeze(cp, catPost); freeze(sp, storePost);
            dict = tokenPost.keySet().toArray(new String[0]);
            Arrays.sort(dict);
            dictTri = new Set[dict.length];
            for (int i = 0; i < dict.length; i++) dictTri[i] = tri(dict[i]);
            built = true;
            buildMs = System.currentTimeMillis() - t0;
        }

        private static void addTo(Map<String, List<Integer>> m, String k, int i) {
            List<Integer> l = m.get(k);
            if (l == null) { l = new ArrayList<Integer>(); m.put(k, l); }
            l.add(i);
        }

        private static void freeze(Map<String, List<Integer>> src, Map<String, int[]> dst) {
            dst.clear();
            for (Map.Entry<String, List<Integer>> e : src.entrySet()) {
                List<Integer> l = e.getValue();
                int[] a = new int[l.size()];
                for (int i = 0; i < a.length; i++) a[i] = l.get(i);
                dst.put(e.getKey(), a);
            }
        }

        private void cand(Map<String, int[]> post, String key, boolean[] mark, List<Integer> out) {
            int[] ids = post.get(key);
            if (ids == null) return;
            for (int id : ids) if (!mark[id]) { mark[id] = true; out.add(id); }
        }

        /** products of one category (0..8), optionally only one store; ranked by price then name */
        public List<Doc> byCategory(int cat, String store, int limit) {
            List<Doc> out = new ArrayList<Doc>();
            int[] ids = catPost.get("c" + cat);
            if (ids == null) return out;
            for (int id : ids) {
                Doc d = docs.get(id);
                if (store != null && store.length() > 0 && !store.equals(d.store)) continue;
                if (d.price <= 0) continue;
                out.add(d);
            }
            Collections.sort(out, new Comparator<Doc>() {
                public int compare(Doc a, Doc b) {
                    // the real devices first: a category screen that opens on a 100-EGP cable reads as broken
                    int c = Double.compare(b.price, a.price);
                    return c != 0 ? c : a.name.compareTo(b.name);
                }
            });
            if (out.size() > limit) out = new ArrayList<Doc>(out.subList(0, limit));
            return out;
        }

        /** which stores actually have products in this category, with counts */
        public LinkedHashMap<String, Integer> storesInCategory(int cat) {
            LinkedHashMap<String, Integer> m = new LinkedHashMap<String, Integer>();
            int[] ids = catPost.get("c" + cat);
            if (ids == null) return m;
            for (int id : ids) {
                Doc d = docs.get(id);
                if (d.price <= 0) continue;
                Integer c = m.get(d.store);
                m.put(d.store, c == null ? 1 : c + 1);
            }
            return m;
        }

        /** tokens close enough to an unknown query token (typos, missing letters) */
        private void fuzzyTokens(String q, List<String> out) {
            Set<String> qg = tri(q);
            for (int i = 0; i < dict.length; i++) {
                String t = dict[i];
                if (Math.abs(t.length() - q.length()) > 2) continue;
                boolean shared = false;
                for (String g : dictTri[i]) if (qg.contains(g)) { shared = true; break; }
                if (!shared) continue;
                int d = edit(q, t, 2);
                if (trigramOverlap(q, t) >= 0.50 || d <= 1 || (d == 2 && q.length() >= 6 && trigramOverlap(q, t) >= 0.42)) {
                    out.add(t);
                    if (out.size() >= 120) return;
                }
            }
        }

        /** ranked fuzzy search; every query token must match something */
        public List<Hit> search(String query, int limit) {
            if (!built) build();
            String qn = norm(query);
            String[] qt = tokens(query);
            List<Hit> out = new ArrayList<Hit>();
            if (qt.length == 0) return out;
            // "كارت شاشة", "ماكينة تصوير": a known multi-word term behaves as one unit
            if (qt.length > 1 && (STRONG.containsKey(qn) || WEAK.containsKey(qn))) {
                qt = new String[]{qn};
            }
            int qCat = category(qn);
            if (qCat < 0) {
                // a typo'd query: take the category of the spelling it was corrected to
                for (String t : qt) {
                    for (String f : formsOf(t).keySet()) {
                        int c = category(f);
                        if (c >= 0) { qCat = c; break; }
                    }
                    if (qCat >= 0) break;
                }
            }
            int n = docs.size();

            // per query token: itself + synonyms + dictionary-near spellings
            List<Map<String, Double>> expand = new ArrayList<Map<String, Double>>();
            for (String t : qt) expand.add(formsOf(t));

            // candidate scores are accumulated from the postings, never by scanning every product
            double[][] perTok = new double[qt.length][n];
            int[] hitTok = new int[n];

            for (int ti = 0; ti < qt.length; ti++) {
                double[] row = perTok[ti];
                for (Map.Entry<String, Double> fe : expand.get(ti).entrySet()) {
                    int[] ids = tokenPost.get(fe.getKey());
                    if (ids == null) continue;
                    double w = fe.getValue();
                    if (w < 0.45) continue;
                    for (int id : ids) if (w > row[id]) row[id] = w;
                }
                for (int i = 0; i < n; i++) if (row[i] > 0) hitTok[i]++;
            }

            // merged spellings: "لاب" + "توب" -> "لابتوب"; a merged unit covers two tokens
            int pairs = Math.max(0, qt.length - 1);
            double[][] perMerge = new double[pairs][n];
            for (int i = 0; i < pairs; i++) {
                double[] row = perMerge[i];
                String m = qt[i] + qt[i + 1];
                for (Map.Entry<String, Double> fe : formsOf(m).entrySet()) {
                    int[] ids = tokenPost.get(fe.getKey());
                    if (ids == null) continue;
                    double w = fe.getValue();
                    if (w < 0.45) continue;
                    for (int id : ids) if (w > row[id]) row[id] = w;
                }
            }

            int[] cand = new int[n];
            int nc = 0;
            for (int i = 0; i < n; i++) {
                if (hitTok[i] == 0 && pairs == 0) continue;
                // every token must be covered, alone or as part of a merged pair
                boolean ok = true;
                for (int ti = 0; ti < qt.length; ti++) {
                    if (perTok[ti][i] >= 0.45) continue;
                    boolean viaMerge = (ti > 0 && perMerge[ti - 1][i] >= 0.45)
                            || (ti < pairs && perMerge[ti][i] >= 0.45);
                    if (!viaMerge) { ok = false; break; }
                }
                if (!ok) continue;
                cand[nc++] = i;
            }
            if (nc == 0) return out;

            for (int k = 0; k < nc; k++) {
                int i = cand[k];
                Doc d = docs.get(i);
                // DP over tokens: single token or merged pair, whichever scores higher
                double[] best = new double[qt.length + 1];
                for (int ti = 1; ti <= qt.length; ti++) {
                    best[ti] = best[ti - 1] + perTok[ti - 1][i];
                    if (ti >= 2) {
                        double merged = best[ti - 2] + 2.0 * perMerge[ti - 2][i];
                        if (merged > best[ti]) best[ti] = merged;
                    }
                }
                double sum = best[qt.length];
                if (sum <= 0) continue;
                double sc = sum / qt.length;
                if (d.hay.contains(qn)) sc += 0.25;
                // the inferred category is a strong signal, not a tiebreak
                if (qCat >= 0) sc += (d.cat == qCat) ? 0.40 : -0.45;
                // a part query must not lead with a whole device that merely lists that part
                if (qCat == 5) {
                    String dh = d.hay.length() > 30 ? d.hay.substring(0, 30) : d.hay;
                    if (dh.contains("لابتوب") || dh.contains("laptop") || dh.contains("تابلت")
                            || dh.contains("tablet") || dh.contains("موبايل")) sc -= 0.60;
                }
                // an exact whole-word hit always beats a fuzzy one; a one-letter typo never outranks it
                boolean exact = false, fuzzyOnly = true;
                for (int ti = 0; ti < qt.length; ti++) {
                    double v = perTok[ti][i];
                    if (v >= 0.99) exact = true;
                    if (v >= 0.90) fuzzyOnly = false;
                }
                if (exact) sc += 0.20;
                else if (fuzzyOnly) sc -= 0.10;
                // the head noun wins: the device itself outranks an accessory that mentions it
                boolean headHit = false;
                for (int j = 0; j < Math.min(3, d.tok.length); j++) {
                    for (String form : expand.get(0).keySet())
                        if (tokenScore(form, d.tok[j]) >= 0.90) { headHit = true; break; }
                    if (headHit) break;
                }
                if (headHit) sc += 0.15;
                if (qCat >= 0 && qCat <= 7) {
                    for (String a : ACCESSORY) {
                        String na = norm(a);
                        if (na.length() > 0 && d.hay.contains(na)) { sc -= 0.35; break; }
                    }
                }
                if (d.price > 0) sc += 0.02; else sc -= 0.50;   // no price: an unavailable or service listing
                for (String sv : SERVICE) {
                    String ns = norm(sv);
                    if (ns.length() > 2 && d.hay.contains(ns)) { sc -= 0.35; break; }
                }   // no price: an unavailable or service listing
                out.add(new Hit(d, sc));
            }
            Collections.sort(out, new Comparator<Hit>() {
                public int compare(Hit a, Hit b) {
                    int c = Double.compare(b.score, a.score);
                    if (c != 0) return c;
                    c = a.doc.store.compareTo(b.doc.store);
                    return c != 0 ? c : Double.compare(a.doc.price, b.doc.price);
                }
            });
            if (out.size() > limit) out = new ArrayList<Hit>(out.subList(0, limit));
            return out;
        }

        private Map<String, Double> formsOf(String t) {
            Map<String, Double> e = new LinkedHashMap<String, Double>();
            put(e, t, 1.0);
            List<String> st = STRONG.get(t);
            if (st != null) for (String x : st) put(e, x, 0.95);
            List<String> wk = WEAK.get(t);
            if (wk != null) for (String x : wk) put(e, x, 0.72);
            if (!tokenPost.containsKey(t)) {
                // a typo of a known term: "لابتب" -> "لابتوب" -> laptop
                for (String key : STRONG.keySet()) {
                    if (Math.abs(key.length() - t.length()) > 2) continue;
                    double d = trigramOverlap(t, key);
                    int ed = edit(t, key, 2);
                    if (d >= 0.50 || ed <= 1) {
                        double w = ed <= 1 ? 0.90 : 0.80;
                        put(e, key, w);
                        for (String x : STRONG.get(key)) put(e, x, w * 0.92);
                    }
                }
                List<String> near = new ArrayList<String>();
                fuzzyTokens(t, near);
                for (String n : near) {
                    double w = tokenScore(t, n);
                    if (w <= 0) continue;
                    put(e, n, w);
                    List<String> sx = STRONG.get(n);
                    if (sx != null) for (String y : sx) put(e, y, w * 0.90);
                }
            }
            return e;
        }

        private static void put(Map<String, Double> m, String k, double w) {
            Double cur = m.get(k);
            if (cur == null || w > cur) m.put(k, w);
        }
    }

    // ---------------------------------------------------------------- categories

    /** the spellings a query word stands for: itself, its synonyms, its Arabic/English pairs */
    public static List<String> variants(String token) {
        LinkedHashSet<String> out = new LinkedHashSet<String>();
        out.add(token);
        List<String> a = STRONG.get(token);
        if (a != null) out.addAll(a);
        List<String> b = WEAK.get(token);
        if (b != null) out.addAll(b);
        return new ArrayList<String>(out);
    }

    public static int category(String normalizedText) {
        if (normalizedText == null || normalizedText.length() == 0) return -1;
        double bestScore = 0;
        int bestCat = -1;
        String head = normalizedText.length() > 40 ? normalizedText.substring(0, 40) : normalizedText;
        for (int c = 0; c < CAT_KEYS.length; c++) {
            List<Double> ws = new ArrayList<Double>();
            for (String k : CAT_KEYS[c]) {
                String nk = norm(k);
                if (nk.length() == 0) continue;
                if (normalizedText.contains(nk)) {
                    double w = 1.0 + nk.length() / 20.0;
                    if (head.contains(nk)) w += 3.0;      // the title names the thing itself
                    ws.add(w);
                }
            }
            if (ws.isEmpty()) continue;
            Collections.sort(ws, Collections.reverseOrder());
            double score = 0;
            for (int i = 0; i < Math.min(2, ws.size()); i++) score += ws.get(i);   // two best keywords, not a pile-up of specs
            if (c < CAT_EXCLUDE.length) for (String x : CAT_EXCLUDE[c]) {
                String nx = norm(x);
                if (nx.length() > 0 && normalizedText.contains(nx)) score -= 2.5;
            }
            if (c <= 7) for (String x : ACCESSORY) {
                String nx = norm(x);
                if (nx.length() > 2 && normalizedText.contains(nx)) { score -= 3.0; break; }
            }
            if (score > bestScore) { bestScore = score; bestCat = c; }
        }
        return bestScore > 0 ? bestCat : -1;
    }
}
