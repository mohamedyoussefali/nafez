package com.nafez.app;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.graphics.BitmapFactory;
import android.os.Build;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

// The background update check: reads the same small version file the app already
// uses, and posts a NAFEZ notification when a newer version exists. Framework
// APIs only: AlarmManager, a BroadcastReceiver and a notification channel.
public final class UpdateCheck {

    // the same version file the in-app gate reads
    public static final String VERSION_URL =
            "https://drive.usercontent.google.com/download?id=17uLLoGyxVI0aMFluG-ufdoYe5RoIGNbA&export=download&confirm=t";

    public static final String CHANNEL = "nafez_updates";
    public static final String ACTION_CHECK = "com.nafez.app.CHECK_UPDATE";
    static final String PREFS = "nafez";
    static final String LAST_NOTIFIED = "notified_code";
    static final int NOTIF_ID = 4021;
    static final long EVERY = 4L * 60 * 60 * 1000;   // four hours

    private UpdateCheck() { }

    public static int installed(Context c) {
        try {
            PackageInfo p = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return p.versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    // asks the alarm manager to run us a few times a day, from now on
    public static void schedule(Context c) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            PendingIntent pi = PendingIntent.getBroadcast(c, 0,
                    new Intent(c, UpdateReceiver.class).setAction(ACTION_CHECK),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            am.setInexactRepeating(AlarmManager.RTC, System.currentTimeMillis() + 10L * 60 * 1000, EVERY, pi);
        } catch (Throwable ig) {
        }
    }

    public static void ensureChannel(Context c) {
        try {
            if (Build.VERSION.SDK_INT < 26) return;
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            if (nm.getNotificationChannel(CHANNEL) != null) return;
            NotificationChannel ch = new NotificationChannel(CHANNEL, "تحديثات نفذ", NotificationManager.IMPORTANCE_DEFAULT);
            ch.setDescription("تنبيه لما تكون فيه نسخة جديدة من نفذ");
            nm.createNotificationChannel(ch);
        } catch (Throwable ig) {
        }
    }

    // runs the check off the main thread; safe to call from a receiver
    public static void run(final Context ctx) {
        final Context app = ctx.getApplicationContext();
        new Thread(new Runnable() { public void run() {
            String body = null;
            for (int attempt = 0; attempt < 2 && body == null; attempt++) {
                try {
                    HttpURLConnection c = (HttpURLConnection) new URL(VERSION_URL).openConnection();
                    c.setConnectTimeout(15000);
                    c.setReadTimeout(25000);
                    c.setRequestProperty("User-Agent", "Nafez/" + installed(app));
                    c.setInstanceFollowRedirects(true);
                    InputStream in = c.getInputStream();
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                    in.close();
                    body = new String(bo.toByteArray(), "UTF-8");
                } catch (Exception e) {
                    try { Thread.sleep(400); } catch (Exception ig) { }
                }
            }
            if (body == null) return;
            try {
                int a = body.indexOf('{'), z = body.lastIndexOf('}');
                if (a < 0 || z <= a) return;
                JSONObject o = new JSONObject(body.substring(a, z + 1));
                int latest = o.optInt("latest_version_code", 0);
                String name = o.optString("latest_version_name", "");
                if (latest <= 0) return;
                int have = installed(app);
                if (latest <= have) return;                       // already current: stay quiet
                SharedPreferences p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
                if (p.getInt(LAST_NOTIFIED, 0) >= latest) return; // already told him about this one
                if (post(app, latest, name)) p.edit().putInt(LAST_NOTIFIED, latest).apply();
            } catch (Throwable ig) {
            }
        }}).start();
    }

    static boolean post(Context c, int latest, String name) {
        try {
            if (Build.VERSION.SDK_INT >= 33
                    && c.checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                return false;   // he has not allowed notifications yet
            }
            ensureChannel(c);
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return false;

            Intent open = new Intent(c, MainActivity.class);
            open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            open.putExtra("open_update", true);
            PendingIntent pi = PendingIntent.getActivity(c, 0, open,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(c, CHANNEL)
                    : new Notification.Builder(c);
            b.setSmallIcon(R.drawable.ic_launcher_fg)
                    .setContentTitle("فيه تحديث جديد لنفذ")
                    .setContentText("نسخة " + name + " جاهزة — اضغط عشان تحدّث")
                    .setColor(0xFFD0473E)
                    .setAutoCancel(true)
                    .setContentIntent(pi);
            try {
                b.setLargeIcon(BitmapFactory.decodeResource(c.getResources(), R.mipmap.ic_launcher));
            } catch (Throwable ig) {
            }
            nm.notify(NOTIF_ID, b.build());
            return true;
        } catch (Throwable e) {
            return false;
        }
    }
}
