package com.nafez.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

// wakes the background check: after a reboot, when the network comes back, and
// on the periodic alarm. Everything it does is off the main thread.
public class UpdateReceiver extends BroadcastReceiver {
    public void onReceive(Context c, Intent i) {
        try {
            String a = i == null ? null : i.getAction();
            if (Intent.ACTION_BOOT_COMPLETED.equals(a) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) {
                UpdateCheck.schedule(c);
            }
            UpdateCheck.run(c);
            FeedCheck.run(c);
        } catch (Throwable ig) {
        }
    }
}
