package com.nafez.app;

import android.content.Intent;

/** فتح شاشة الكاميرا (باركود أو OCR). */
final class DrugCamera {

    private DrugCamera() {}

    static void open(MainActivity a, boolean barcodeOnly) {
        try {
            Intent i = new Intent(a, CameraActivity.class);
            i.putExtra(CameraActivity.EXTRA_BARCODE_ONLY, barcodeOnly);
            a.startActivity(i);
        } catch (Throwable e) {
            android.widget.Toast.makeText(a, "مش قادرين نفتح الكاميرا: " + e.getClass().getSimpleName(), android.widget.Toast.LENGTH_LONG).show();
        }
    }
}
