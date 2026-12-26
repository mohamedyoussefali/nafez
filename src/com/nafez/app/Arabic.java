package com.nafez.app;

/**
 * تطبيع عربي مشترك بين الاستعلام وقاعدة الأدوية.
 *
 * القاعدة: الاتنين بيتطبّعوا بنفس الدالة، فأي اختلاف في الكتابة (ه/ة، ى/ي،
 * أإآ/ا، ق/ك، التشكيل، التطويل، الأرقام العربية، تكرار الحروف، "ال" التعريف)
 * بيختفي قبل المقارنة.
 *
 * وكمان سكل لاتيني ساكن لكل كلمة (بندول -> bndwl، PANADOL -> bndl) عشان
 * البحث العربي يلاقي الاسم اللاتيني اللي على العلبة.
 */
final class Arabic {

    private Arabic() {}

    // ---------- تطبيع ----------
    static String norm(String s) {
        if (s == null) return "";
        int n = s.length();
        StringBuilder sb = new StringBuilder(n);
        for (int i = 0; i < n; i++) {
            char c = s.charAt(i);
            // تشكيل وتطويل
            if ((c >= 0x064B && c <= 0x0655) || c == 0x0670 || c == 0x0640
                    || (c >= 0x06D6 && c <= 0x06ED) || c == 0x0610 || c == 0x0611
                    || c == 0x0612 || c == 0x0613 || c == 0x0614 || c == 0x0615) continue;
            switch (c) {
                case 0x0622: case 0x0623: case 0x0625: case 0x0627: case 0x0671:
                    c = 0x0627; break;                       // آأإٱ -> ا
                case 0x0649: c = 0x064A; break;              // ى -> ي
                case 0x0629: c = 0x0647; break;              // ة -> ه
                case 0x0624: c = 0x0648; break;              // ؤ -> و
                case 0x0626: c = 0x064A; break;              // ئ -> ي
                case 0x0621: continue;                       // ء
                case 0x0642: c = 0x0643; break;              // ق -> ك
                default: break;
            }
            if (c >= 0x0660 && c <= 0x0669) { sb.append((char) ('0' + (c - 0x0660))); continue; }
            if (c >= 0x06F0 && c <= 0x06F9) { sb.append((char) ('0' + (c - 0x06F0))); continue; }
            if (c >= 'A' && c <= 'Z') { sb.append((char) (c + 32)); continue; }
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) { sb.append(c); continue; }
            if (c >= 0x0627 && c <= 0x06D3) { sb.append(c); continue; }   // حروف عربية
            if (c == '+' || c == '/' || c == '-' || c == '.' || c == ',') { sb.append(' '); continue; }
            if (c <= 0x007F) { sb.append(' '); continue; }
            if (Character.isLetterOrDigit(c)) { sb.append(Character.toLowerCase(c)); continue; }
            sb.append(' ');
        }
        // تقسيم لكلمات، حذف "ال" وضغط تكرار الحروف
        String[] parts = sb.toString().split(" ");
        StringBuilder out = new StringBuilder(n);
        for (int i = 0; i < parts.length; i++) {
            String t = parts[i];
            if (t.length() == 0) continue;
            if (t.length() > 3 && t.startsWith("\u0627\u0644")) t = t.substring(2);
            t = squeeze(t);
            if (t.length() == 0) continue;
            if (out.length() > 0) out.append(' ');
            out.append(t);
        }
        return out.toString();
    }

    /** حروف مكررة -> حرف واحد: بانااادول -> بنادول */
    static String squeeze(String t) {
        StringBuilder sb = new StringBuilder(t.length());
        char last = 0;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c != last) { sb.append(c); last = c; }
        }
        return sb.toString();
    }

    static String[] tokens(String normed) {
        if (normed == null || normed.length() == 0) return new String[0];
        String[] raw = normed.split(" ");
        int n = 0;
        for (int i = 0; i < raw.length; i++) if (raw[i].length() > 0) n++;
        String[] out = new String[n];
        int k = 0;
        for (int i = 0; i < raw.length; i++) if (raw[i].length() > 0) out[k++] = raw[i];
        return out;
    }

    // ---------- سكل لاتيني ساكن ----------
    /** يرجّع سكل لاتيني ساكن للكلمة: الحروف الساكنة بس، والمتشابهات صوتياً متوحدة. */
    static String skel(String token) {
        if (token == null || token.length() == 0) return "";
        StringBuilder sb = new StringBuilder(token.length() + 2);
        for (int i = 0; i < token.length(); i++) {
            char c = token.charAt(i);
            char r = translit(c);
            if (r == 0) continue;
            sb.append(r);
        }
        // شيل الحروف المتحركة
        StringBuilder out = new StringBuilder(sb.length());
        for (int i = 0; i < sb.length(); i++) {
            char c = sb.charAt(i);
            if (c == 'a' || c == 'e' || c == 'i' || c == 'o' || c == 'u' || c == 'y') continue;
            char f = fold(c);
            if (out.length() > 0 && out.charAt(out.length() - 1) == f) continue;
            out.append(f);
        }
        return out.toString();
    }

    private static char translit(char c) {
        switch (c) {
            case 0x0627: return 'a';
            case 0x0628: return 'b';
            case 0x062A: return 't';
            case 0x062B: return 't';
            case 0x062C: return 'g';
            case 0x062D: return 'h';
            case 0x062E: return 'k';
            case 0x062F: return 'd';
            case 0x0630: return 'z';
            case 0x0631: return 'r';
            case 0x0632: return 'z';
            case 0x0633: return 's';
            case 0x0634: return 's';
            case 0x0635: return 's';
            case 0x0636: return 'd';
            case 0x0637: return 't';
            case 0x0638: return 'z';
            case 0x0639: return 'a';
            case 0x063A: return 'g';
            case 0x0641: return 'f';
            case 0x0642: return 'k';
            case 0x0643: return 'k';
            case 0x0644: return 'l';
            case 0x0645: return 'm';
            case 0x0646: return 'n';
            case 0x0647: return 'h';
            case 0x0648: return 'o';
            case 0x064A: return 'i';
            default: break;
        }
        if (c >= 'a' && c <= 'z') return c;
        if (c >= '0' && c <= '9') return c;
        return 0;
    }

    private static char fold(char c) {
        switch (c) {
            case 'b': case 'p': return 'b';
            case 'c': case 'k': case 'q': case 'x': return 'k';
            case 'd': case 't': return 'd';
            case 'f': case 'v': return 'f';
            case 'g': case 'j': return 'g';
            case 's': case 'z': return 's';
            default: return c;
        }
    }

    /** هل الكلمة فيها حروف عربية؟ */
    static boolean isArabic(String t) {
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c >= 0x0627 && c <= 0x06D3) return true;
        }
        return false;
    }

    // ---------- مسافة تعديل محدودة (Damerau-OSA) على مقاطع نص ----------
    static int dist(String a, String b, int max) {
        return dist(a, 0, a.length(), b, 0, b.length(), max);
    }

    static int dist(String a, int ao, int an, String b, int bo, int bn, int max) {
        if (an == 0) return bn;
        if (bn == 0) return an;
        if (Math.abs(an - bn) > max) return max + 1;
        if (an > bn) { String t = a; int to = ao; a = b; b = t; ao = bo; bo = to; int tn = an; an = bn; bn = tn; }
        int[] prev2 = new int[bn + 1];
        int[] prev = new int[bn + 1];
        int[] cur = new int[bn + 1];
        for (int j = 0; j <= bn; j++) prev[j] = j;
        for (int i = 1; i <= an; i++) {
            cur[0] = i;
            int best = i;
            char ca = a.charAt(ao + i - 1);
            for (int j = 1; j <= bn; j++) {
                char cb = b.charAt(bo + j - 1);
                int cost = (ca == cb) ? 0 : 1;
                int v = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
                if (i > 1 && j > 1 && ca == b.charAt(bo + j - 2) && a.charAt(ao + i - 2) == cb) {
                    int tr = prev2[j - 2] + 1;
                    if (tr < v) v = tr;
                }
                cur[j] = v;
                if (v < best) best = v;
            }
            if (best > max) return max + 1;
            int[] tmp = prev2; prev2 = prev; prev = cur; cur = tmp;
        }
        return prev[bn];
    }
}
