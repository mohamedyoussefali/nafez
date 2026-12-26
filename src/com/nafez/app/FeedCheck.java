package com.nafez.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.BitmapFactory;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

// The content feed: one small JSON file on Drive listing what is new in the
// library (a site, a product, a price that moved). The app reads it in the
// background, compares ids against the ones it already saw, and notifies only
// about what is new. An unchanged feed posts nothing. The app cannot see a
// third-party store's prices by itself, so price entries exist only when
// somebody writes them into the feed.
public final class FeedCheck {

    public static final String FEED_URL = "https://drive.usercontent.google.com/download?id=1A-oTC5qB2N-MVJBnr-JyPmm68mJ2Ag7Y&export=download&confirm=t";

    public static final String CHANNEL = "nafez_feed";
    static final String PREFS = "nafez";
    static final String SEEN = "feed_seen";
    static final String BOOTSTRAPPED = "feed_bootstrapped";
    static final int NOTIF_BASE = 5200;
    static final int MAX_POSTS = 3;

    private FeedCheck() { }

    public static void ensureChannel(Context c) {
        try {
            if (Build.VERSION.SDK_INT < 26) return;
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            if (nm.getNotificationChannel(CHANNEL) != null) return;
            NotificationChannel ch = new NotificationChannel(CHANNEL, "جديد في نفذ", NotificationManager.IMPORTANCE_DEFAULT);
            ch.setDescription("تنبيه لما يزيد متجر أو منتج أو يتغير سعر");
            nm.createNotificationChannel(ch);
        } catch (Throwable ig) {
        }
    }

    public static void run(final Context ctx) {
        final Context app = ctx.getApplicationContext();
        new Thread(new Runnable() { public void run() {
            String body = null;
            for (int attempt = 0; attempt < 2 && body == null; attempt++) {
                try {
                    HttpURLConnection c = (HttpURLConnection) new URL(FEED_URL).openConnection();
                    c.setConnectTimeout(15000);
                    c.setReadTimeout(25000);
                    c.setRequestProperty("User-Agent", "Nafez/" + UpdateCheck.installed(app));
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
            if (body == null) { android.util.Log.e("NAFEZ", "feed: no body"); return; }
            try {
                int a = body.indexOf('{'), z = body.lastIndexOf('}');
                if (a < 0 || z <= a) return;
                JSONObject o = new JSONObject(body.substring(a, z + 1));
                JSONArray items = o.optJSONArray("items");
                if (items == null) return;
                SharedPreferences p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
                Set<String> seen = new LinkedHashSet<String>(p.getStringSet(SEEN, new LinkedHashSet<String>()));
                boolean bootstrapped = p.getBoolean(BOOTSTRAPPED, false);
                List<JSONObject> fresh = new ArrayList<JSONObject>();
                Set<String> ids = new LinkedHashSet<String>();
                for (int i = 0; i < items.length(); i++) {
                    JSONObject it = items.optJSONObject(i);
                    if (it == null) continue;
                    String id = it.optString("id", "");
                    if (id.length() == 0) continue;
                    ids.add(id);
                    if (!seen.contains(id)) fresh.add(it);
                }
                android.util.Log.e("NAFEZ", "feed: items=" + ids.size() + " fresh=" + fresh.size() + " bootstrapped=" + bootstrapped);
                if (!bootstrapped) {
                    p.edit().putStringSet(SEEN, trim(ids)).putBoolean(BOOTSTRAPPED, true).apply();
                    return;
                }
                if (fresh.isEmpty()) return;
                int posted = 0;
                for (JSONObject it : fresh) {
                    if (posted >= MAX_POSTS) break;
                    if (post(app, it)) posted++;
                }
                if (fresh.size() > MAX_POSTS) postSummary(app, fresh.size() - MAX_POSTS);
                android.util.Log.e("NAFEZ", "feed: posted=" + posted);
                Set<String> all = new LinkedHashSet<String>(seen);
                all.addAll(ids);
                p.edit().putStringSet(SEEN, trim(all)).apply();
            } catch (Throwable ig) {
            }
        }}).start();
    }

    static Set<String> trim(Set<String> s) {
        if (s.size() <= 300) return s;
        List<String> l = new ArrayList<String>(s);
        return new LinkedHashSet<String>(l.subList(l.size() - 300, l.size()));
    }

    static boolean allowed(Context c) {
        if (Build.VERSION.SDK_INT >= 33
                && c.checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                != android.content.pm.PackageManager.PERMISSION_GRANTED) return false;
        return true;
    }

    static boolean post(Context c, JSONObject it) {
        try {
            if (!allowed(c)) return false;
            ensureChannel(c);
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return false;
            String id = it.optString("id", "");
            String kind = it.optString("kind", "");
            String title = it.optString("title", "");
            String text = it.optString("body", "");
            String url = it.optString("url", "");
            if (title.length() == 0) {
                if ("site".equals(kind)) title = "متجر جديد في نفذ";
                else if ("price".equals(kind)) title = "السعر اتغير";
                else title = "منتج جديد في نفذ";
            }
            String name = it.optString("name", title);

            Intent open = new Intent(c, MainActivity.class);
            open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            open.putExtra("open_url", url);
            open.putExtra("open_name", name);
            PendingIntent pi = PendingIntent.getActivity(c, ("u" + id).hashCode(), open,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(c, CHANNEL)
                    : new Notification.Builder(c);
            b.setSmallIcon(R.drawable.ic_launcher_fg)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setColor(0xFFD0473E)
                    .setAutoCancel(true)
                    .setContentIntent(pi);
            try {
                b.setLargeIcon(BitmapFactory.decodeResource(c.getResources(), R.mipmap.ic_launcher));
            } catch (Throwable ig) {
            }
            nm.notify(NOTIF_BASE + Math.abs(("i" + id).hashCode() % 100000), b.build());
            return true;
        } catch (Throwable e) {
            return false;
        }
    }

    static void postSummary(Context c, int more) {
        try {
            if (!allowed(c)) return;
            ensureChannel(c);
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            Intent open = new Intent(c, MainActivity.class);
            open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent pi = PendingIntent.getActivity(c, 9911, open,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(c, CHANNEL)
                    : new Notification.Builder(c);
            b.setSmallIcon(R.drawable.ic_launcher_fg)
                    .setContentTitle("و" + more + " جديد كمان في نفذ")
                    .setContentText("افتح التطبيق تشوف الباقي")
                    .setColor(0xFFD0473E)
                    .setAutoCancel(true)
                    .setContentIntent(pi);
            nm.notify(NOTIF_BASE + 999, b.build());
        } catch (Throwable ig) {
        }
    }
}
