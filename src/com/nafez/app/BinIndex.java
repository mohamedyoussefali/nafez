package nafez;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Reads the prebuilt index that ships inside the APK: one byte array, int offsets, int postings.
 * Nothing is built on the phone: no object per product, no map per token.
 */
public class BinIndex {
  public static final int MAGIC = 0x4E465A31;

  public static class Doc {
    public String name = "", url = "", img = "", section = "", store = "";
    public double price;
    public int cat = -1;
  }
  public static class Hit {
    public double score;
    public Doc doc;
    Hit(double s, Doc d) { score = s; doc = d; }
  }

  private final byte[] buf;
  private final int nProducts, nStores, nTokens, nPostings;
  private final int textLen, tokLen;
  private final int textBase, tokBase;
  private final int[] storeOff, tokOff, postOff, prod;
  private final int[] postings;
  public final long loadMs;

  public int size() { return nProducts; }

  public BinIndex(byte[] b) {
    long t0 = System.currentTimeMillis();
    buf = b;
    int p = 0;
    int magic = getInt(p); p += 4;
    if (magic != MAGIC) throw new IllegalStateException("not a nafez index");
    int ver = getInt(p); p += 4;
    if (ver != 2) throw new IllegalStateException("index version " + ver);
    nProducts = getInt(p); p += 4;
    nStores = getInt(p); p += 4;
    nTokens = getInt(p); p += 4;
    textLen = getInt(p); p += 4;
    tokLen = getInt(p); p += 4;
    nPostings = getInt(p); p += 4;
    storeOff = new int[nStores + 1];
    for (int i = 0; i <= nStores; i++) { storeOff[i] = getInt(p); p += 4; }
    tokOff = new int[nTokens + 1];
    for (int i = 0; i <= nTokens; i++) { tokOff[i] = getInt(p); p += 4; }
    postOff = new int[nTokens + 1];
    for (int i = 0; i <= nTokens; i++) { postOff[i] = getInt(p); p += 4; }
    prod = new int[nProducts * 12];
    for (int i = 0; i < prod.length; i++) { prod[i] = getInt(p); p += 4; }
    textBase = p; p += textLen;
    tokBase = p; p += tokLen;
    postings = new int[nPostings];
    for (int i = 0; i < nPostings; i++) { postings[i] = getInt(p); p += 4; }
    loadMs = System.currentTimeMillis() - t0;
  }

  private int getInt(int p) {
    return ((buf[p] & 0xFF) << 24) | ((buf[p + 1] & 0xFF) << 16) | ((buf[p + 2] & 0xFF) << 8) | (buf[p + 3] & 0xFF);
  }
  private String text(int off, int len) {
    return new String(buf, textBase + off, len, StandardCharsets.UTF_8);
  }
  public String storeName(int idx) {
    if (idx < 0 || idx >= nStores) return "";
    return text(storeOff[idx], storeOff[idx + 1] - storeOff[idx]);
  }

  private Doc doc(int id) {
    Doc d = new Doc();
    int o = id * 12;
    d.name = text(prod[o], prod[o + 1]);
    d.url = text(prod[o + 2], prod[o + 3]);
    d.img = text(prod[o + 4], prod[o + 5]);
    d.section = text(prod[o + 6], prod[o + 7]);
    d.store = storeName(prod[o + 8]);
    d.price = prod[o + 9] / 100.0;
    d.cat = prod[o + 10];
    return d;
  }
  private int flags(int id) { return prod[id * 12 + 11]; }
  private int catOf(int id) { return prod[id * 12 + 10]; }

  /** binary search over the sorted vocabulary */
  private int tokenId(String t) {
    int lo = 0, hi = nTokens - 1;
    while (lo <= hi) {
      int mid = (lo + hi) >>> 1;
      int c = compareToken(mid, t);
      if (c == 0) return mid;
      if (c < 0) lo = mid + 1; else hi = mid - 1;
    }
    return -1;
  }
  private int compareToken(int id, String t) {
    byte[] b = t.getBytes(StandardCharsets.UTF_8);
    int off = tokBase + tokOff[id], len = tokOff[id + 1] - tokOff[id];
    int n = Math.min(len, b.length);
    for (int i = 0; i < n; i++) {
      int x = buf[off + i] & 0xFF, y = b[i] & 0xFF;
      if (x != y) return x < y ? -1 : 1;
    }
    return len - b.length;
  }
  private String token(int id) {
    return new String(buf, tokBase + tokOff[id], tokOff[id + 1] - tokOff[id], StandardCharsets.UTF_8);
  }

  /** a one-letter typo still finds the word: byte-level prefilter first, no allocation until a real candidate */
  private int fuzzyToken(String t) {
    int tl = t.length();
    if (tl < 3) return -1;
    char first = t.charAt(0);
    int qBytes = t.getBytes(StandardCharsets.UTF_8).length;
    int firstByte = t.getBytes(StandardCharsets.UTF_8)[0] & 0xFF;
    int best = -1, bestD = 2;
    for (int i = 0; i < nTokens; i++) {
      int blen = tokOff[i + 1] - tokOff[i];
      if (blen < qBytes - 4 || blen > qBytes + 4) continue;          // cheap length gate, in bytes
      if ((buf[tokBase + tokOff[i]] & 0xFF) != firstByte) continue;   // a typo rarely changes the first letter
      String cand = token(i);
      if (cand.length() < 3) continue;
      int d = edit(t, cand);
      if (d < bestD) { bestD = d; best = i; if (d == 1) break; }
    }
    return bestD <= 1 ? best : -1;
  }
  private static int edit(String a, String b) {
    int n = a.length(), m = b.length();
    if (Math.abs(n - m) > 2) return 9;
    int[] prev = new int[m + 1], cur = new int[m + 1];
    for (int j = 0; j <= m; j++) prev[j] = j;
    for (int i = 1; i <= n; i++) {
      cur[0] = i;
      for (int j = 1; j <= m; j++) {
        int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
        cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
      }
      int[] tmp = prev; prev = cur; cur = tmp;
    }
    return prev[m];
  }

  private int queryCategory(String qn) {
    int c = NafezIndex.category(qn);
    if (c >= 0) return c;
    for (String t : NafezIndex.tokens(qn)) {
      int id = tokenId(t);
      if (id < 0) id = fuzzyToken(t);
      if (id >= 0) { int c2 = NafezIndex.category(token(id)); if (c2 >= 0) return c2; }
    }
    return -1;
  }

  /** phase timings of the last search, for the diagnostics line */
  public String lastTimings = "";
  private int[] marks = null;
  private int stamp = 0;

  public List<Hit> search(String query, int limit) {
    long t0 = System.nanoTime();
    String qn = NafezIndex.norm(query);
    String[] qt = NafezIndex.tokens(qn);
    List<Hit> out = new ArrayList<Hit>();
    if (qt.length == 0) return out;
    long tToken = System.nanoTime();
    int qCat = queryCategory(qn);
    long tLookup = System.nanoTime();

    if (marks == null || marks.length < nProducts) marks = new int[nProducts];
    stamp++;
    if (stamp == Integer.MAX_VALUE) { Arrays.fill(marks, 0); stamp = 1; }
    float[] sc = new float[nProducts];
    int[] cand = new int[Math.min(nProducts, 4096)];
    int n = 0;
    int exactHits = 0;

    for (String t : qt) {
      if (t.length() < 2) continue;
      List<String> variants = NafezIndex.variants(t);
      boolean any = false;
      for (int vi = 0; vi < variants.size(); vi++) {
        String v = variants.get(vi);
        int id = tokenId(v);
        float w = vi == 0 ? 1.0f : 0.9f;
        if (id < 0) continue;                       // fuzzy comes later, only if needed
        any = true;
        for (int k = postOff[id]; k < postOff[id + 1]; k++) {
          int d = postings[k];
          if (marks[d] != stamp) {
            marks[d] = stamp;
            if (n == cand.length) cand = Arrays.copyOf(cand, Math.min(nProducts, cand.length * 2));
            cand[n++] = d;
            sc[d] = 0;
          }
          sc[d] += w;
        }
      }
      if (any) exactHits++;
    }
    long tScore0 = System.nanoTime();

    // only when the exact words find almost nothing: try one typo on the first word
    if (n < limit && qt.length > 0) {
      String t = qt[0];
      if (t.length() >= 3) {
        int id = fuzzyToken(t);
        if (id >= 0) {
          // the corrected word brings its synonyms with it: a typo of لابتوب must still reach "laptop"
          List<String> fv = NafezIndex.variants(token(id));
          for (int fi = 0; fi < fv.size(); fi++) {
            int fid = fi == 0 ? id : tokenId(fv.get(fi));
            if (fid < 0) continue;
            float w = fi == 0 ? 0.75f : 0.60f;
            for (int k = postOff[fid]; k < postOff[fid + 1]; k++) {
              int d = postings[k];
              if (marks[d] != stamp) {
                marks[d] = stamp;
                if (n == cand.length) cand = Arrays.copyOf(cand, Math.min(nProducts, cand.length * 2));
                cand[n++] = d;
                sc[d] = 0;
              }
              sc[d] += w;
            }
          }
          exactHits++;
        }
      }
    }
    long tFuzzy = System.nanoTime();

    float denom = Math.max(1, qt.length);
    float[] finalSc = new float[n];
    for (int i = 0; i < n; i++) {
      int d = cand[i];
      float s = sc[d] / denom;
      if (exactHits == qt.length) s += 0.25f;
      int f = flags(d);
      int cat = catOf(d);
      if (qCat >= 0) {
        s += (cat == qCat) ? 0.40f : -0.45f;
        if ((f >> 8 & (1 << qCat)) != 0) s += 0.15f;
        if (qCat <= 7 && (f & 2) != 0) s -= (qCat <= 3 ? 1.20f : 0.35f);   // a cooler or a cord under a laptop query
      }
      if ((f & 4) != 0) s -= 0.35f;
      s += ((f & 1) != 0) ? 0.02f : -0.50f;
      if (qCat == 5 && (f & 8) != 0) s -= 0.60f;     // a whole device under a parts query
      if (qCat >= 0 && qCat <= 3 && (f & 8) != 0) s += 0.35f;   // the title names the whole device
      finalSc[i] = s;
    }
    long tBonus = System.nanoTime();

    // bounded selection: keep the best `limit`, never sort the catalogue
    int keep = Math.min(limit, n);
    int[] bid = new int[keep];
    float[] bsc = new float[keep];
    int filled = 0, worst = 0;
    for (int i = 0; i < n; i++) {
      float s = finalSc[i];
      if (filled < keep) {
        bid[filled] = cand[i]; bsc[filled] = s;
        if (filled == keep - 1) { // find the worst slot once the buffer is full
          worst = 0;
          for (int j = 1; j < keep; j++) if (bsc[j] < bsc[worst]) worst = j;
        }
        filled++;
      } else if (s > bsc[worst]) {
        bid[worst] = cand[i]; bsc[worst] = s;
        worst = 0;
        for (int j = 1; j < keep; j++) if (bsc[j] < bsc[worst]) worst = j;
      }
    }
    Integer[] order = new Integer[filled];
    for (int i = 0; i < filled; i++) order[i] = i;
    final float[] bs = bsc;
    Arrays.sort(order, new Comparator<Integer>() {
      public int compare(Integer a, Integer b) { return Float.compare(bs[b], bs[a]); }
    });
    long tSelect = System.nanoTime();
    for (int i = 0; i < filled; i++) out.add(new Hit(bsc[order[i]], doc(bid[order[i]])));
    // diversity: pick in store rounds, never more than three in a row from the same store,
    // and pull from the wider candidate pool so one big shop cannot fill the screen
    java.util.LinkedHashMap<String, java.util.ArrayDeque<Hit>> byStore = new java.util.LinkedHashMap<String, java.util.ArrayDeque<Hit>>();
    for (int i = 0; i < out.size(); i++) {
      Hit h = out.get(i);
      String st = h.doc.store == null ? "" : h.doc.store;
      java.util.ArrayDeque<Hit> q = byStore.get(st);
      if (q == null) { q = new java.util.ArrayDeque<Hit>(); byStore.put(st, q); }
      q.add(h);
    }
    if (byStore.size() > 1 && out.size() > 0) {
      // a store only gets spliced in when its best remaining result is close enough to the top,
      // so a weak accessory never pushes out a good laptop
      double topScore = out.get(0).score;
      java.util.ArrayList<String> drop = new java.util.ArrayList<String>();
      for (java.util.Map.Entry<String, java.util.ArrayDeque<Hit>> e : byStore.entrySet()) {
        Hit first = e.getValue().peek();
        if (first == null || first.score < topScore * 0.55) drop.add(e.getKey());
      }
      for (int i = 0; i < drop.size(); i++) byStore.remove(drop.get(i));
    }
    if (byStore.size() > 1) {
      java.util.ArrayList<String> keys = new java.util.ArrayList<String>(byStore.keySet());
      java.util.ArrayList<Hit> merged = new java.util.ArrayList<Hit>(out.size());
      String lastStore = null;
      int run = 0;
      while (merged.size() < limit) {
        String pick = null;
        for (int i = 0; i < keys.size(); i++) {
          String k = keys.get(i);
          if (byStore.get(k).isEmpty()) continue;
          if (k.equals(lastStore) && run >= 3) continue;
          pick = k; break;
        }
        if (pick == null) {
          for (int i = 0; i < keys.size(); i++) { String k = keys.get(i); if (!byStore.get(k).isEmpty()) { pick = k; break; } }
        }
        if (pick == null) break;
        Hit h = byStore.get(pick).poll();
        if (pick.equals(lastStore)) run++; else { lastStore = pick; run = 1; }
        merged.add(h);
      }
      out = merged;
    }
    if (out.size() > limit) out = new ArrayList<Hit>(out.subList(0, limit));
    lastTimings = String.format("tok %d · look %d · score %d · bonus %d · pick %d · cand %d ms",
            (tToken - t0) / 1000000, (tLookup - tToken) / 1000000, (tScore0 - tLookup) / 1000000,
            (tBonus - tScore0) / 1000000, (tSelect - tBonus) / 1000000, n);
    return out;
  }

  public List<Doc> byCategory(int cat, String store, int limit) {
    List<Integer> ids = new ArrayList<Integer>();
    for (int d = 0; d < nProducts; d++) {
      if (catOf(d) != cat) continue;
      if (store != null && !store.isEmpty() && !storeName(prod[d * 12 + 8]).equals(store)) continue;
      ids.add(d);
    }
    Collections.sort(ids, new Comparator<Integer>() {
      public int compare(Integer a, Integer b) {
        int c = Double.compare(prod[b * 12 + 9], prod[a * 12 + 9]);
        return c != 0 ? c : a.compareTo(b);
      }
    });
    List<Doc> out = new ArrayList<Doc>();
    List<Doc> held = new ArrayList<Doc>();
    String lastStore = null;
    int run = 0;
    for (int i = 0; i < ids.size(); i++) {
      Doc d = doc(ids.get(i));
      String st = d.store;
      if (st != null && st.equals(lastStore)) {
        if (run >= 3) { held.add(d); continue; }
        run++;
      } else { lastStore = st; run = 1; }
      if (out.size() < limit) out.add(d); else held.add(d);
    }
    for (int i = 0; i < held.size() && out.size() < limit; i++) out.add(held.get(i));
    return out;
  }

  public java.util.Set<String> stores() {
    java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<String>();
    for (int d = 0; d < nProducts; d++) out.add(storeName(prod[d * 12 + 8]));
    return out;
  }

  public LinkedHashMap<String, Integer> storesInCategory(int cat) {
    if (cat < 0) {
      LinkedHashMap<String, Integer> m = new LinkedHashMap<String, Integer>();
      for (String s : stores()) m.put(s, 1);
      return m;
    }
    LinkedHashMap<String, Integer> m = new LinkedHashMap<String, Integer>();
    for (int d = 0; d < nProducts; d++) {
      if (catOf(d) != cat) continue;
      String s = storeName(prod[d * 12 + 8]);
      Integer c = m.get(s);
      m.put(s, c == null ? 1 : c + 1);
    }
    return m;
  }
}
