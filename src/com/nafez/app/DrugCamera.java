package com.nafez.app;

import android.widget.Toast;

/**
 * الكاميرا: OCR عربي/إنجليزي على إطار كامل + باركود.
 * (الشاشة الحقيقية بتتبني في المرحلة الجاية — لحد ساعتها مفيش إطلاق نسخة فيها المكان ده.)
 */
final class DrugCamera {

    private DrugCamera() {}

    static void open(MainActivity a, boolean barcodeOnly) {
        Toast.makeText(a, "الكاميرا بتتبني دلوقتي — هتنزل في النسخة الجاية.", Toast.LENGTH_LONG).show();
    }
}
