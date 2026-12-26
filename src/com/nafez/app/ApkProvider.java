package com.nafez.app;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Environment;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

// serves exactly one file, the downloaded update apk, so the system installer
// can read it without us exporting anything else
public class ApkProvider extends ContentProvider {

    public static final String AUTHORITY = "com.nafez.app.updates";
    public static final String APK_NAME = "nafez-update.apk";

    public static Uri apkUri() {
        return Uri.parse("content://" + AUTHORITY + "/" + APK_NAME);
    }

    private File apk() {
        File d = getContext().getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        if (d == null) d = getContext().getFilesDir();
        return new File(d, APK_NAME);
    }

    public boolean onCreate() {
        return true;
    }

    public Cursor query(Uri u, String[] cols, String sel, String[] args, String sort) {
        File f = apk();
        MatrixCursor c = new MatrixCursor(new String[]{"_display_name", "_size"});
        c.addRow(new Object[]{f.getName(), f.length()});
        return c;
    }

    public String getType(Uri u) {
        return "application/vnd.android.package-archive";
    }

    public Uri insert(Uri u, ContentValues v) {
        return null;
    }

    public int delete(Uri u, String sel, String[] args) {
        return 0;
    }

    public int update(Uri u, ContentValues v, String sel, String[] args) {
        return 0;
    }

    public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException {
        return ParcelFileDescriptor.open(apk(), ParcelFileDescriptor.MODE_READ_ONLY);
    }
}
