package com.nafez.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

// after the new build is installed over this one, android sends MY_PACKAGE_REPLACED
// to the new build; we open the app again so he lands back where he was
public class ReloadReceiver extends BroadcastReceiver {
    public void onReceive(Context c, Intent i) {
        try {
            Intent open = new Intent(c, MainActivity.class);
            open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(open);
        } catch (Exception e) {
        }
    }
}
