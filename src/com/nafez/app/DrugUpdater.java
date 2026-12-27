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

    // نفس الملف اللي تطبيق 0.11.72 بينزّله
    static final String URL = "https://drive.usercontent.google.com/download?id=1Pwgy14OeFxptPfv6306nimJrQ2tzKJQH&export=download&confirm=t";
    static final long MIN_BYTES = 4L * 1024 * 1024;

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
                    long n = download(URL, tmp);
                    if (n < MIN_BYTES) throw new IllegalStateException("الملف صغير (" + n + " بايت)");
                    DrugDb.Result r = Pharmacy.db(a).importFile(tmp, null);
                    if (!r.ok()) throw new IllegalStateException(r.error);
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

    private static long download(String url, File out) throws Exception {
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
            int r;
            try {
                while ((r = in.read(b)) > 0) {
                    fo.write(b, 0, r);
                    total += r;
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
