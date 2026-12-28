package com.nafez.app;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;

/**
 * Checks for a new build on GitHub Releases and downloads it.
 *
 * The repository holds finished artefacts only: nothing is built there and no
 * workflow file belongs in it. One release per version, assets: the signed APK,
 * update.json, the drug database and the search index. update.json is written
 * by the build itself, so the size and sha256 it carries always describe the
 * exact file published next to it.
 *
 * Nothing here installs anything. The caller hands the verified file to the
 * existing ApkProvider content:// path, exactly as before.
 */
public final class GithubRelease {

    static final String OWNER = "mohamedyoussefali";
    static final String REPO = "nafez";
    static final String LATEST = "https://api.github.com/repos/" + OWNER + "/" + REPO + "/releases/latest";

    static final int CONNECT_TIMEOUT = 20000;
    static final int READ_TIMEOUT = 20000;   // 20 ثانية من غير داتا = وقف، مش نستنى دقيقة

    public interface Progress { void onProgress(int percent, long done, long total); }

    /** What a release says about itself. Every number comes from the build. */
    public static final class Meta {
        public int versionCode;
        public String versionName = "";
        public int minSupported;
        public String apkName = "";
        public long apkSize;
        public String apkSha = "";
        public String drugsName = "";
        public long drugsSize;
        public String drugsSha = "";
        public String indexName = "";
        public long indexSize;
        public String indexSha = "";
        public String tag = "";
    }

    private GithubRelease() { }

    // ---------- the network switch, honoured before anything else ----------

    static boolean wifiOnly(Context c) {
        return c.getSharedPreferences("nafez", 0).getBoolean("wifi_only", true);
    }

    static boolean onWifi(Context c) {
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return false;
            NetworkInfo ni = cm.getActiveNetworkInfo();
            return ni != null && ni.isConnected() && ni.getType() == ConnectivityManager.TYPE_WIFI;
        } catch (Throwable t) {
            return false;
        }
    }

    /** False means: make no request at all. */
    public static boolean allowedNow(Context c) {
        return !wifiOnly(c) || onWifi(c);
    }

    static int installedVersionCode(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return pi.versionCode;
        } catch (Throwable t) {
            return 0;
        }
    }

    // ---------- the check ----------

    public static Meta latest(Context c) throws Exception {
        if (!allowedNow(c)) throw new Exception("التحديث بيستنى واي فاي");
        JSONObject release = new JSONObject(get(LATEST));
        String tag = release.optString("tag_name", "");
        JSONArray assets = release.optJSONArray("assets");
        if (assets == null) throw new Exception("مفيش ملفات في النسخة " + tag);

        String updateUrl = null;
        Meta m = new Meta();
        m.tag = tag;
        for (int i = 0; i < assets.length(); i++) {
            JSONObject a = assets.optJSONObject(i);
            if (a == null) continue;
            String name = a.optString("name", "");
            if ("update.json".equals(name)) updateUrl = a.optString("browser_download_url", "");
            else if (name.endsWith(".apk")) m.apkName = name;
        }
        if (updateUrl == null || updateUrl.length() == 0) {
            throw new Exception("النسخة " + tag + " مفيهاش update.json");
        }

        JSONObject u = new JSONObject(get(updateUrl));
        m.versionCode = u.optInt("versionCode", 0);
        m.versionName = u.optString("versionName", tag);
        m.minSupported = u.optInt("minSupported", 0);

        JSONObject apk = u.optJSONObject("apk");
        if (apk == null) throw new Exception("update.json مفيهوش بيانات الـ APK");
        m.apkName = apk.optString("name", m.apkName);
        m.apkSize = apk.optLong("size", 0);
        m.apkSha = apk.optString("sha256", "");

        JSONObject drugs = u.optJSONObject("drugs");
        if (drugs != null) {
            m.drugsName = drugs.optString("name", "");
            m.drugsSize = drugs.optLong("size", 0);
            m.drugsSha = drugs.optString("sha256", "");
        }
        JSONObject index = u.optJSONObject("index");
        if (index != null) {
            m.indexName = index.optString("name", "");
            m.indexSize = index.optLong("size", 0);
            m.indexSha = index.optString("sha256", "");
        }
        return m;
    }

    public static boolean isNewer(Context c, Meta m) {
        return m.versionCode > installedVersionCode(c);
    }

    // ---------- the download ----------

    /**
     * Downloads the APK and proves it is the artefact the release published.
     * Throws with a message that names the check and both numbers. The caller
     * must never install anything that comes out of here without it passing.
     */
    public static File downloadApk(Context c, Meta m, File dir, Progress p) throws Exception {
        if (!allowedNow(c)) throw new Exception("التحديث بيستنى واي فاي");
        String url = "https://github.com/" + OWNER + "/" + REPO + "/releases/download/"
                + m.tag + "/" + m.apkName;
        // مرايات: جيت هاب الأول، وبعده بروكسيات بتوصّل نفس الملف بسرعة من مصر.
        // كلهم بيتحققوا بنفس البصمة، فأي ملف متلاعب بيه بيترفض.
        String[] urls = {
                url,
                "https://gh-proxy.com/" + url,
                "https://ghproxy.net/" + url
        };
        File out = new File(dir, "nafez-update.apk");
        long want = m.apkSize > 0 ? m.apkSize : 0;
        // التنزيل بيكمّل من اللي وصل، ويحاول تاني لو الشبكة قطعت.
        // مفيش تركيب لأي ملف مايعديش التحقق، والنسخة القديمة تفضل شغالة.
        String lastErr = "";
        int attempts = 0;
        int mirror = 0;
        while (attempts < 4) {
            String useUrl = urls[Math.min(mirror, urls.length - 1)];
            long have = out.exists() ? out.length() : 0;
            if (want > 0 && have >= want) break;
            attempts++;
            try {
                downloadOnce(useUrl, out, have, want, p);
            } catch (Throwable e) {
                lastErr = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            }
            long now = out.exists() ? out.length() : 0;
            if (want > 0 && now >= want) break;
            if (want == 0 && now > 0 && lastErr.length() == 0) break;
            if (p != null) p.onProgress(want > 0 ? (int) Math.min(100, 100 * now / want) : -1, now, want);
            if (attempts >= 4) break;
            // جرّب المراية اللي بعدها: لو الأولى بطيئة أو فشلت من أول مرة
            if (mirror < urls.length - 1) mirror++;
            try { Thread.sleep(1200); } catch (Throwable ig) { }
        }
        long size = out.exists() ? out.length() : 0;
        if (size == 0) throw new Exception("التنزيل مابدأش" + (lastErr.length() > 0 ? ": " + lastErr : ""));
        if (want > 0 && size < want) {
            throw new Exception("التنزيل مكمّلش: وصل " + size + " من " + want + " بايت بعد "
                    + attempts + " محاولة" + (lastErr.length() > 0 ? " — آخر سبب: " + lastErr : ""));
        }
        verifyApk(out, m);
        return out;
    }

    /** محاولة تنزيل واحدة، بتكمّل من `from` لو السيرفر قبل المدى. */
    private static void downloadOnce(String url, File out, long from, long want, Progress p) throws Exception {
        HttpURLConnection conn = null;
        InputStream in = null;
        FileOutputStream fo = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(CONNECT_TIMEOUT);
            conn.setReadTimeout(READ_TIMEOUT);
            conn.setRequestProperty("Accept", "application/octet-stream");
            conn.setRequestProperty("User-Agent", "NAFEZ-app");
            if (from > 0) conn.setRequestProperty("Range", "bytes=" + from + "-");
            conn.connect();
            int code = conn.getResponseCode();
            boolean append = false;
            if (from > 0 && code == 206) append = true;
            else if (code == 200) { append = false; from = 0; }
            else throw new Exception("GitHub رد " + code + " على طلب الـ APK");
            long total = want > 0 ? want : (conn.getContentLength() > 0 ? conn.getContentLength() + from : -1);
            in = conn.getInputStream();
            fo = new FileOutputStream(out, append);
            byte[] buf = new byte[65536];
            long done = 0;
            int last = -1;
            int r;
            try {
                while ((r = in.read(buf)) > 0) {
                    fo.write(buf, 0, r);
                    done += r;
                    int pct = total > 0 ? (int) Math.min(100, (100 * (from + done)) / total) : -1;
                    if (pct != last) { last = pct; if (p != null) p.onProgress(pct, from + done, total); }
                }
            } catch (java.io.IOException e) {
                throw new Exception("التنزيل وقف في النص: وصل " + (from + done)
                        + (total > 0 ? " من " + total : "") + " بايت (" + e.getClass().getSimpleName() + ")");
            } finally {
                try { fo.flush(); } catch (Throwable ig) { }
                try { fo.close(); } catch (Throwable ig) { }
                fo = null;
            }
            if (total > 0 && from + done < total) {
                throw new Exception("الاتصال قفل قبل الآخر: " + (from + done) + " من " + total);
            }
        } finally {
            try { if (in != null) in.close(); } catch (Throwable ig) { }
            try { if (fo != null) fo.close(); } catch (Throwable ig) { }
            if (conn != null) conn.disconnect();
        }
    }

    static void verifyApk(File f, Meta m) throws Exception {
        verify(f, m.apkSize, m.apkSha);
    }

    /** نفس التحقق، بس بالأرقام على طول (لما ننزّل من رابط مش من الـrelease). */
    static void verify(File f, long wantSize, String wantSha) throws Exception {
        long size = f.length();
        if (wantSize > 0 && size != wantSize) {
            throw new Exception("الملف نزل ناقص: المتوقع " + wantSize + " بايت، اللي وصل " + size);
        }
        byte[] head = new byte[2];
        FileInputStream fis = new FileInputStream(f);
        try {
            if (fis.read(head) != 2) throw new Exception("الملف نزل فاضي");
        } finally {
            try { fis.close(); } catch (Throwable ig) { }
        }
        if (head[0] != 'P' || head[1] != 'K') {
            throw new Exception("اللي نزل مش ملف APK (بدايته مش PK) — غالباً صفحة خطأ من الشبكة");
        }
        if (wantSha != null && wantSha.length() == 64) {
            String got = sha256(f);
            if (!got.equalsIgnoreCase(wantSha)) {
                throw new Exception("بصمة الملف مش مطابقة: المتوقع " + wantSha + "، اللي وصل " + got);
            }
        }
    }

    // ---------- helpers ----------

    static String get(String url) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(CONNECT_TIMEOUT);
        conn.setReadTimeout(READ_TIMEOUT);
        conn.setRequestProperty("Accept", "application/vnd.github+json");
        conn.setRequestProperty("User-Agent", "NAFEZ-app");
        try {
            int code = conn.getResponseCode();
            if (code != 200) throw new Exception("GitHub رد " + code);
            BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append('\n');
            br.close();
            return sb.toString();
        } finally {
            conn.disconnect();
        }
    }

    static String sha256(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        FileInputStream in = new FileInputStream(f);
        try {
            byte[] buf = new byte[65536];
            int r;
            while ((r = in.read(buf)) > 0) md.update(buf, 0, r);
        } finally {
            try { in.close(); } catch (Throwable ig) { }
        }
        byte[] d = md.digest();
        StringBuilder sb = new StringBuilder();
        for (byte b : d) {
            String h = Integer.toHexString(b & 255);
            if (h.length() == 1) sb.append('0');
            sb.append(h);
        }
        return sb.toString();
    }
}
