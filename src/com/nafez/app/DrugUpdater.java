package com.nafez.app;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * تحديث بيانات الأدوية من الشبكة — مرة واحدة، وبإذن المستخدم، وعلى Wi-Fi بس.
 * القديم بيفضل شغال لحد ما الجديد يتحمّل ويتستورد بنجاح.
 */
final class DrugUpdater {

    // قاعدة الأدوية المدموجة (28 ديسمبر 2026): 34 عمود و37,208 صف.
    // الملف القديم (1Pwgy14OeFxptPfv6306nimJrQ2tzKJQH) لسه موجود ومش بنلمسه.
    static final String URL = "https://drive.usercontent.google.com/download?id=1qZX1IjI7Mn6N3elBJ4uavaxMwc3XV7gN&export=download&confirm=t";
    static final long MIN_BYTES = 15L * 1024 * 1024;
    /** أقل من كده = الملف مقطوع (المتوقع ~22.5 ميجا). */
    static final long EXPECT_BYTES = 22486432L;

    private DrugUpdater() {}

    static boolean wifi(Context c) {
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkInfo ni = cm == null ? null : cm.getActiveNetworkInfo();
            return ni != null && ni.isConnected() && ni.getType() == ConnectivityManager.TYPE_WIFI;
        } catch (Throwable e) {
            return false;
        }
    }

    static void start(final MainActivity a, boolean silent) {
        if (a.prefs != null && a.prefs.getBoolean("net_off", false)) {
            Toast.makeText(a, "النت مقفول من الإعدادات — افتحه الأول عشان تحدّث بيانات الأدوية.", Toast.LENGTH_LONG).show();
            return;
        }
        if (!wifi(a)) {
            Toast.makeText(a, "تحديث بيانات الأدوية بينزل على Wi-Fi بس.", Toast.LENGTH_LONG).show();
            return;
        }
        Toast.makeText(a, "بننزّل قاعدة الأدوية…", Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            public void run() {
                String msg;
                File tmp = new File(a.getCacheDir(), "drugs-download.csv");
                try {
                    final long[] lastPct = {-1};
                    long n = download(URL, tmp, new Pct() {
                        public void pct(final int p) {
                            if (p / 10 == lastPct[0] / 10) return;
                            lastPct[0] = p;
                            a.runOnUiThread(new Runnable() {
                                public void run() {
                                    Toast.makeText(a, "بننزّل قاعدة الأدوية… " + p + "%", Toast.LENGTH_SHORT).show();
                                }
                            });
                        }
                    });
                    if (n < MIN_BYTES) throw new IllegalStateException("الملف صغير (" + n + " بايت) — شكله مقطوع");
                    // لو نفس الملف اللي عندنا، مش بنعيد الاستيراد
                    String sha = GithubRelease.sha256(tmp);
                    String prev = a.prefs == null ? "" : a.prefs.getString("drugs_sha", "");
                    if (sha != null && sha.length() > 0 && sha.equals(prev)) {
                        tmp.delete();
                        msg = "بيانات الأدوية محدّثة بالفعل — مش محتاجة تنزيل";
                        a.runOnUiThread(new Runnable() { public void run() {
                            Toast.makeText(a, "بيانات الأدوية محدّثة بالفعل", Toast.LENGTH_LONG).show();
                        }});
                        return;
                    }
                    final int[] lastRow = {0};
                    DrugDb.Result r = Pharmacy.db(a).importFile(tmp, new DrugDb.Progress() {
                        public void progress(final int done, int total, String phase) {
                            if (done - lastRow[0] < 2000) return;
                            lastRow[0] = done;
                            a.runOnUiThread(new Runnable() {
                                public void run() {
                                    Toast.makeText(a, "بندرّج البيانات… " + done + " صف", Toast.LENGTH_SHORT).show();
                                }
                            });
                        }
                    });
                    if (!r.ok()) throw new IllegalStateException(r.error);
                    if (a.prefs != null && sha != null) a.prefs.edit().putString("drugs_sha", sha).apply();
                    Pharmacy.reload(a);
                    msg = "اتحدّثت بيانات الأدوية: " + r.rows + " دوا";
                } catch (Throwable e) {
                    msg = "التحديث ماحصلش: " + e.getMessage() + " — البيانات القديمة زي ما هي";
                } finally {
                    tmp.delete();
                }
                final String m = msg;
                a.runOnUiThread(new Runnable() {
                    public void run() {
                        Toast.makeText(a, m, Toast.LENGTH_LONG).show();
                        if (a.screen == MainActivity.SCR_PHARMACY) Pharmacy.showHome(a);
                    }
                });
            }
        }).start();
    }

    interface Pct { void pct(int percent); }

    private static long download(String url, File out, Pct cb) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(20000);
        c.setReadTimeout(30000);   // 30 ثانية من غير داتا = وقف، ماينفعش نستنى دقيقتين
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "nafez-app/1.0");
        try {
            int code = c.getResponseCode();
            if (code != 200) throw new IllegalStateException("HTTP " + code);
            String ct = c.getContentType();
            if (ct != null && ct.toLowerCase().indexOf("text/html") >= 0) {
                throw new IllegalStateException("اللي وصل صفحة ويب مش ملف بيانات — يمكن النت ورا بوابة");
            }
            InputStream in = c.getInputStream();
            FileOutputStream fo = new FileOutputStream(out);
            byte[] b = new byte[1 << 16];
            long total = 0;
            long len = c.getContentLength();
            int r;
            try {
                while ((r = in.read(b)) > 0) {
                    fo.write(b, 0, r);
                    total += r;
                    if (cb != null && len > 0) cb.pct((int) Math.min(100, total * 100 / len));
                }
            } catch (java.io.IOException e) {
                throw new IllegalStateException("التنزيل وقف في النص: وصل " + total + " بايت");
            } finally {
                try { fo.flush(); fo.close(); } catch (Throwable ig) { }
                try { in.close(); } catch (Throwable ig) { }
            }
            if (total <= 0) throw new IllegalStateException("السيرفر مابعتش ولا بايت");
            return total;
        } finally {
            c.disconnect();
        }
    }
}
