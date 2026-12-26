package com.nafez.app;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;

import java.security.MessageDigest;

/**
 * Refuses to run a copy of the app that was not signed with our own key.
 *
 * Every build is signed with the same certificate, so the SHA-256 of the
 * certificate that signed the installed copy must always be the same value.
 * If it is not, someone rebuilt the app with another key and this copy must
 * not run.
 */
public final class SignatureCheck {

    /** SHA-256 of the certificate that signs every NAFEZ build. */
    static final String EXPECTED = "c21ed6e9b3ccf1d8765727633554959b102074d8e486c2db47b6d3d87ea81471";

    private SignatureCheck() { }

    public static boolean ok(Context c) {
        try {
            PackageManager pm = c.getPackageManager();
            String pkg = c.getPackageName();
            Signature[] sigs = null;
            if (Build.VERSION.SDK_INT >= 28) {
                PackageInfo pi = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES);
                if (pi != null && pi.signingInfo != null) {
                    sigs = pi.signingInfo.getApkContentsSigners();
                }
            }
            if (sigs == null || sigs.length == 0) {
                PackageInfo p2 = pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES);
                if (p2 != null) sigs = p2.signatures;
            }
            if (sigs == null || sigs.length == 0) return false;
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            for (Signature s : sigs) {
                byte[] d = md.digest(s.toByteArray());
                StringBuilder sb = new StringBuilder();
                for (byte b : d) {
                    String h = Integer.toHexString(b & 255);
                    if (h.length() == 1) sb.append('0');
                    sb.append(h);
                }
                if (EXPECTED.equalsIgnoreCase(sb.toString())) return true;
            }
            return false;
        } catch (Throwable t) {
            return false;
        }
    }
}
