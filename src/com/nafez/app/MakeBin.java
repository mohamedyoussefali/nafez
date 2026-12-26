package nafez;
import java.io.*; import java.nio.*; import java.nio.charset.StandardCharsets; import java.util.*;

/** offline: turns the product TSV into a compact binary the phone only has to slice */
public class MakeBin {
  static final int MAGIC = 0x4E465A31, VERSION = 2;

  public static void main(String[] a) throws Exception {
    String in = a[0], out = a[1];
    List<String[]> rows = new ArrayList<String[]>();
    BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(in), StandardCharsets.UTF_8));
    String line;
    while ((line = r.readLine()) != null) {
      String[] f = line.split("\t", -1);
      if (f.length < 6 || f[1].trim().isEmpty()) continue;
      rows.add(f);
    }
    r.close();

    // stores
    LinkedHashMap<String,Integer> storeIds = new LinkedHashMap<String,Integer>();
    for (String[] f : rows) if (!storeIds.containsKey(f[0])) storeIds.put(f[0], storeIds.size());
    int nStores = storeIds.size();

    ByteArrayOutputStream text = new ByteArrayOutputStream();
    List<int[]> prod = new ArrayList<int[]>();     // 12 ints per product
    List<String> tokensOf = new ArrayList<String>();

    int[] storeNameOff = new int[nStores + 1];
    String[] storeNames = new String[nStores];
    for (Map.Entry<String,Integer> e : storeIds.entrySet()) storeNames[e.getValue()] = e.getKey();
    for (int i = 0; i < nStores; i++) {
      storeNameOff[i] = text.size();
      byte[] b = storeNames[i].getBytes(StandardCharsets.UTF_8);
      text.write(b, 0, b.length);
    }
    storeNameOff[nStores] = text.size();

    // the same listing can arrive several times: one card per store + title + price
    java.util.HashSet<String> seenCards = new java.util.HashSet<String>();
    int dropped = 0;

    // vocabulary -> postings
    HashMap<String, List<Integer>> post = new HashMap<String, List<Integer>>();
    for (int id = 0; id < rows.size(); id++) {
      String[] f = rows.get(id);
      String name = shorten(f[1]), url = f[4], img = f[3], sec = f[5];
      double price = 0; try { price = Double.parseDouble(f[2]); } catch (Exception ignored) {}
      int store = storeIds.get(f[0]);
      String hay = NafezIndex.norm(name + " " + sec + " " + storeNames[store]);
      if (!seenCards.add(f[0] + "|" + NafezIndex.norm(name) + "|" + Math.round(price * 100))) { dropped++; continue; }
      int cat = NafezIndex.category(hay);
      int flags = 0;
      if (price > 0) flags |= 1;
      for (String x : NafezIndex.ACCESSORY) { String nx = NafezIndex.norm(x); if (nx.length() > 2 && hay.contains(nx)) { flags |= 2; break; } }
      for (String x : NafezIndex.SERVICE) { String nx = NafezIndex.norm(x); if (nx.length() > 2 && hay.contains(nx)) { flags |= 4; break; } }
      String head = hay.length() > 40 ? hay.substring(0, 40) : hay;
      int[] rec = new int[12];
      rec[0] = put(text, name); rec[1] = name.getBytes(StandardCharsets.UTF_8).length;
      rec[2] = put(text, url);  rec[3] = url.getBytes(StandardCharsets.UTF_8).length;
      rec[4] = put(text, img);  rec[5] = img.getBytes(StandardCharsets.UTF_8).length;
      rec[6] = put(text, sec);  rec[7] = sec.getBytes(StandardCharsets.UTF_8).length;
      rec[8] = store;
      rec[9] = (int) Math.round(price * 100);
      rec[10] = cat;
      String nm = NafezIndex.norm(name);
      for (String dev : new String[]{"لابتوب", "laptop", "تابلت", "tablet", "موبايل", "mobile", "phone", "شاشة", "monitor", "طابعة", "printer"})
        if (nm.startsWith(dev)) { flags |= 8; break; }        // the title itself names a whole device
      rec[11] = flags | (headFlags(head) << 8);
      final int pid = prod.size();          // postings must use the same id space as the product list
      prod.add(rec);

      Set<String> seen = new HashSet<String>();
      for (String t : NafezIndex.tokens(hay)) {
        if (t.length() < 2 || !seen.add(t)) continue;
        List<Integer> l = post.get(t);
        if (l == null) { l = new ArrayList<Integer>(); post.put(t, l); }
        l.add(pid);
      }
      // the store's own name is searchable too
      for (String t : NafezIndex.tokens(NafezIndex.norm(storeNames[store]))) {
        if (t.length() < 2 || !seen.add(t)) continue;
        List<Integer> l = post.get(t);
        if (l == null) { l = new ArrayList<Integer>(); post.put(t, l); }
        l.add(pid);
      }
    }

    String[] vocab = post.keySet().toArray(new String[0]);
    Arrays.sort(vocab);
    ByteArrayOutputStream tokBlob = new ByteArrayOutputStream();
    int[] tokOff = new int[vocab.length + 1];
    int[] postOff = new int[vocab.length + 1];
    int totalPost = 0;
    for (int i = 0; i < vocab.length; i++) {
      tokOff[i] = tokBlob.size();
      byte[] b = vocab[i].getBytes(StandardCharsets.UTF_8);
      tokBlob.write(b, 0, b.length);
      postOff[i] = totalPost;
      totalPost += post.get(vocab[i]).size();
    }
    tokOff[vocab.length] = tokBlob.size();
    postOff[vocab.length] = totalPost;
    int[] postings = new int[totalPost];
    for (int i = 0; i < vocab.length; i++) {
      List<Integer> l = post.get(vocab[i]);
      int o = postOff[i];
      for (int j = 0; j < l.size(); j++) postings[o + j] = l.get(j);
    }

    // write
    int[] prodFlat = new int[prod.size() * 12];
    for (int i = 0; i < prod.size(); i++) System.arraycopy(prod.get(i), 0, prodFlat, i * 12, 12);
    byte[] textBytes = text.toByteArray(), tokBytes = tokBlob.toByteArray();

    ByteArrayOutputStream body = new ByteArrayOutputStream();
    DataOutputStream d = new DataOutputStream(new BufferedOutputStream(body));
    d.writeInt(MAGIC); d.writeInt(VERSION);
    d.writeInt(prod.size()); d.writeInt(nStores); d.writeInt(vocab.length);
    d.writeInt(textBytes.length); d.writeInt(tokBytes.length);
    d.writeInt(totalPost);
    for (int v : storeNameOff) d.writeInt(v);
    for (int v : tokOff) d.writeInt(v);
    for (int v : postOff) d.writeInt(v);
    for (int v : prodFlat) d.writeInt(v);
    d.write(textBytes); d.write(tokBytes);
    for (int v : postings) d.writeInt(v);
    d.flush();
    FileOutputStream fo = new FileOutputStream(out);
    body.writeTo(fo); fo.close();
    System.out.println("duplicates dropped=" + dropped);
    System.out.println("products=" + prod.size() + " stores=" + nStores + " tokens=" + vocab.length
        + " postings=" + totalPost + " bytes=" + new File(out).length());
  }

  /** long spec titles hide what tells two variants apart: keep the head and the tail */
  static String shorten(String n) {
    if (n == null) return "";
    if (n.length() <= 58) return n;
    int cut = n.lastIndexOf(' ', 24);
    if (cut < 14) cut = 24;
    String head = n.substring(0, cut).trim();
    String tail = n.substring(n.length() - 30).trim();
    return head + " … " + tail;
  }

  static int headFlags(String head) {
    int m = 0;
    for (int c = 0; c < NafezIndex.CATS.length; c++)
      for (String k : NafezIndex.CAT_KEYS[c]) {
        String nk = NafezIndex.norm(k);
        if (nk.length() > 1 && head.contains(nk)) { m |= (1 << c); break; }
      }
    return m;
  }

  static int put(ByteArrayOutputStream o, String s) {
    byte[] b = s.getBytes(StandardCharsets.UTF_8);
    int off = o.size();
    o.write(b, 0, b.length);
    return off;
  }
}
