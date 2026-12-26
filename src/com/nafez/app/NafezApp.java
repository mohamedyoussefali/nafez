package com.nafez.app;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;

// catches any crash, keeps the trace on the phone, and shows it on screen so
// we can read exactly why the app died on a phone we cannot test on
public class NafezApp extends Application {

    public void onCreate() {
        super.onCreate();
        final Context ctx = this;
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            public void uncaughtException(Thread t, Throwable e) {
                String text = report(ctx, e);
                try {
                    Intent i = new Intent(ctx, CrashActivity.class);
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    i.putExtra("trace", text);
                    ctx.startActivity(i);
                } catch (Throwable ig) {
                }
                try { Thread.sleep(1200); } catch (Throwable ig) { }
                if (prev != null) prev.uncaughtException(t, e);
            }
        });
    }

    static String report(Context ctx, Throwable e) {
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        pw.println("التطبيق: نفذ " + version(ctx));
        pw.println("أندرويد: " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
        pw.println("الجهاز: " + Build.MANUFACTURER + " " + Build.MODEL + " / " + Build.DEVICE);
        pw.println("");
        e.printStackTrace(pw);
        pw.flush();
        String text = sw.toString();
        try {
            File d = ctx.getExternalFilesDir(null);
            if (d == null) d = ctx.getFilesDir();
            FileOutputStream fo = new FileOutputStream(new File(d, "crash.txt"));
            fo.write(text.getBytes("UTF-8"));
            fo.close();
        } catch (Throwable ig) {
        }
        return text;
    }

    static String version(Context ctx) {
        try {
            return ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0).versionName;
        } catch (Throwable e) {
            return "?";
        }
    }
}
