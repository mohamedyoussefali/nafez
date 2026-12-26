package com.nafez.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

import nafez.NafezIndex;

/**
 * Builds and loads the local product index that the search and the category screens read.
 *
 * The index is a tab-separated file in the app's files dir:
 *   storeId \t name \t price \t image \t url \t section
 *
 * It is built from the data-route stores only. A webview-only store has no product data
 * inside the app, so nothing about its catalogue can be indexed.
 */
final class IndexBuild {

    static final String FILE = "nafez-index.tsv";
    private static final String UA = "NAFEZ-Android";
    private static final int SHOPIFY_PAGE = 250;
    private static final int WOO_PAGE = 100;
    private static final long FRESH_MS = 12L * 60 * 60 * 1000;   // rebuild at most twice a day

    interface Progress {
        void onProgress(int storesDone, int storesTotal, String storeName, int products);
        void onDone(int products, long ms);
        void onError(String message, int productsSoFar);
    }

    private IndexBuild() {}

    /** Reads a bundled asset into memory; the search index ships inside the APK. */
    static byte[] readAsset(Context c, String name) throws Exception {
        InputStream in = c.getAssets().open(name);
        try {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int r;
            while ((r = in.read(buf)) > 0) bo.write(buf, 0, r);
            return bo.toByteArray();
        } finally {
            try { in.close(); } catch (Throwable ig) { }
        }
    }

    static File file(Context c) {
        return new File(c.getFilesDir(), FILE);
    }

    static boolean fresh(Context c) {
        File f = file(c);
        return f.exists() && f.length() > 1024 && (System.currentTimeMillis() - f.lastModified()) < FRESH_MS;
    }

    /** copies the bundled index out of the APK the first time, so search works offline immediately */
    static boolean installBundled(Context c) {
        File f = file(c);
        android.util.Log.e("NAFEZ", "installBundled: exists=" + f.exists() + " len=" + f.length());
        long assetLen = -1;
        try {
            java.io.InputStream probe = c.getAssets().open("nafez-index.tsv");
            assetLen = probe.available();
            probe.close();
        } catch (Exception ignored) {}
        // replace the local copy whenever the APK ships a different (newer) index
        if (f.exists() && f.length() > 1024 && (assetLen <= 0 || f.length() == assetLen)) return false;
        InputStream in = null;
        FileOutputStream out = null;
        try {
            in = c.getAssets().open("nafez-index.tsv");
            out = new FileOutputStream(f);
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            try { if (in != null) in.close(); } catch (Exception ignored) {}
            try { if (out != null) out.close(); } catch (Exception ignored) {}
        }
    }

    /** loads whatever index file exists; returns null when there is none yet */
    static NafezIndex.Index load(Context c) {
        File f = file(c);
        if (!f.exists() || f.length() < 64) return null;
        NafezIndex.Index idx = new NafezIndex.Index();
        BufferedReader r = null;
        try {
            r = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) {
                String[] p = line.split("\t", -1);
                if (p.length < 6) continue;
                double price = 0;
                try { price = Double.parseDouble(p[2]); } catch (Exception ignored) {}
                idx.add(p[0], p[1], price, p[3], p[4], p[5]);
            }
        } catch (Throwable e) {
            android.util.Log.e("NAFEZ", "load failed: " + e);
            return idx.size() > 0 ? idx : null;
        } finally {
            try { if (r != null) r.close(); } catch (Exception ignored) {}
        }
        android.util.Log.e("NAFEZ", "load: rows=" + idx.size());
        if (idx.size() == 0) return null;
        long t0 = System.currentTimeMillis();
        idx.build();
        android.util.Log.e("NAFEZ", "build ms=" + (System.currentTimeMillis() - t0));
        return idx;
    }

    /** fetches every data-route store, page by page, and rewrites the index file */
    static void build(Context c, JSONArray sources, Progress cb) {
        long t0 = System.currentTimeMillis();
        List<JSONObject> list = new ArrayList<JSONObject>();
        for (int i = 0; i < sources.length(); i++) {
            JSONObject s = sources.optJSONObject(i);
            if (s == null) continue;
            if (!"native".equals(s.optString("kind", ""))) continue;
            list.add(s);
        }
        int total = list.size();
        int written = 0;
        int done = 0;
        File tmp = new File(c.getFilesDir(), FILE + ".tmp");
        OutputStreamWriter w = null;
        try {
            w = new OutputStreamWriter(new FileOutputStream(tmp), "UTF-8");
            for (JSONObject s : list) {
                String id = s.optString("id", "");
                String name = s.optString("name", id);
                String base = s.optString("base", "");
                boolean woo = "woo".equals(s.optString("api", ""));
                int got = 0;
                int pages = woo ? 20 : 12;
                int per = woo ? WOO_PAGE : SHOPIFY_PAGE;
                for (int page = 1; page <= pages; page++) {
                    String url = woo
                            ? base + "/wp-json/wc/store/products?per_page=" + per + "&page=" + page + "&orderby=date&order=desc"
                            : base + "/products.json?limit=" + per + "&page=" + page;
                    JSONArray arr = fetch(url);
                    if (arr == null) break;
                    if (arr.length() == 0) break;
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.optJSONObject(i);
                        if (o == null) continue;
                        String[] row = woo ? wooRow(o, base) : shopifyRow(o, base);
                        if (row == null) continue;
                        w.write(id); w.write('\t');
                        w.write(row[0]); w.write('\t');
                        w.write(row[1]); w.write('\t');
                        w.write(row[2]); w.write('\t');
                        w.write(row[3]); w.write('\t');
                        w.write(row[4]); w.write('\n');
                        written++;
                        got++;
                    }
                    if (arr.length() < per) break;
                    try { Thread.sleep(250); } catch (Exception ignored) {}
                }
                done++;
                if (cb != null) cb.onProgress(done, total, name, written);
            }
            w.close();
            w = null;
            File target = file(c);
            if (target.exists()) target.delete();
            if (!tmp.renameTo(target)) {
                if (cb != null) cb.onError("مش قادر يحفظ ملف البحث", written);
                return;
            }
            if (cb != null) cb.onDone(written, System.currentTimeMillis() - t0);
        } catch (Exception e) {
            if (cb != null) cb.onError(e.getClass().getSimpleName(), written);
        } finally {
            try { if (w != null) w.close(); } catch (Exception ignored) {}
        }
    }

    // ---- one product row: name, price, image, url, section ----

    private static String[] shopifyRow(JSONObject o, String base) {
        try {
            String name = clean(o.optString("title", ""));
            if (name.length() == 0) return null;
            double price = 0;
            JSONArray vs = o.optJSONArray("variants");
            if (vs != null && vs.length() > 0) {
                JSONObject v = vs.optJSONObject(0);
                if (v != null) price = num(v.optString("price", "0"));
            }
            String img = "";
            JSONArray im = o.optJSONArray("images");
            if (im != null && im.length() > 0) {
                JSONObject i0 = im.optJSONObject(0);
                if (i0 != null) img = i0.optString("src", "");
            }
            String url = base + "/products/" + o.optString("handle", "");
            return new String[]{name, String.valueOf(price), clean(img), clean(url), clean(o.optString("product_type", ""))};
        } catch (Exception e) {
            return null;
        }
    }

    private static String[] wooRow(JSONObject o, String base) {
        try {
            String name = clean(o.optString("name", ""));
            if (name.length() == 0) return null;
            double price = 0;
            JSONObject pr = o.optJSONObject("prices");
            if (pr != null) {
                int mu = pr.optInt("currency_minor_unit", 2);
                price = num(pr.optString("price", "0")) / Math.pow(10, mu);
            }
            // a store that lists an out-of-stock item at 1 EGP is not offering it at 1 EGP
            if (!o.optBoolean("is_in_stock", true)) price = 0;
            if (price > 0 && price < 5) price = 0;   // 1-EGP placeholder some stores use for "ask us"
            String img = "";
            JSONArray im = o.optJSONArray("images");
            if (im != null && im.length() > 0) {
                JSONObject i0 = im.optJSONObject(0);
                if (i0 != null) img = i0.optString("src", "");
            }
            String sec = "";
            JSONArray cats = o.optJSONArray("categories");
            if (cats != null && cats.length() > 0) {
                JSONObject c0 = cats.optJSONObject(0);
                if (c0 != null) sec = c0.optString("name", "");
            }
            return new String[]{name, String.valueOf(price), clean(img), clean(o.optString("permalink", "")), clean(sec)};
        } catch (Exception e) {
            return null;
        }
    }

    private static String clean(String s) {
        if (s == null) return "";
        return unescape(s).replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim();
    }

    /** the stores send HTML entities inside titles: &amp; &#8211; &quot; */
    static String unescape(String s) {
        if (s.indexOf('&') < 0) return s;
        String t = s.replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
                .replace("&apos;", "'").replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">");
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < t.length()) {
            int amp = t.indexOf("&#", i);
            if (amp < 0) { out.append(t.substring(i)); break; }
            out.append(t, i, amp);
            int semi = t.indexOf(';', amp);
            if (semi < 0) { out.append(t.substring(amp)); break; }
            try {
                String num = t.substring(amp + 2, semi);
                int cp = num.startsWith("x") || num.startsWith("X")
                        ? Integer.parseInt(num.substring(1), 16) : Integer.parseInt(num);
                out.appendCodePoint(cp);
            } catch (Exception e) {
                out.append(t, amp, semi + 1);
            }
            i = semi + 1;
        }
        return out.toString();
    }

    private static double num(String s) {
        try { return Double.parseDouble(s); } catch (Exception e) { return 0; }
    }

    private static JSONArray fetch(String url) {
        for (int attempt = 0; attempt < 2; attempt++) {
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL(url).openConnection();
                c.setConnectTimeout(12000);
                c.setReadTimeout(20000);
                c.setRequestProperty("User-Agent", UA);
                c.setRequestProperty("Accept", "application/json");
                int code = c.getResponseCode();
                if (code == 429 || code == 503) {
                    try { Thread.sleep(2500); } catch (Exception ignored) {}
                    continue;
                }
                if (code < 200 || code >= 300) return null;
                InputStream in = c.getInputStream();
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                in.close();
                String body = bo.toString("UTF-8").trim();
                if (body.startsWith("[")) return new JSONArray(body);
                JSONObject o = new JSONObject(body);
                JSONArray arr = o.optJSONArray("products");
                return arr != null ? arr : new JSONArray();
            } catch (Exception e) {
                try { Thread.sleep(600); } catch (Exception ignored) {}
            } finally {
                if (c != null) c.disconnect();
            }
        }
        return null;
    }
}
