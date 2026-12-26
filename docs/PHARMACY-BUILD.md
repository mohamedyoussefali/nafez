# بناء قسم الصيدلية

1. `./tools/fetch-deps.sh` — بينزّل Tesseract4Android 4.7.0 وZXing core 3.5.3 ومكتبات Tesseract الأصلية (arm64-v8a وarmeabi-v7a).
2. حط JDK 17 وAndroid SDK (build-tools + platform 34) في `tools/` أو عبر `JAVA_HOME`/`ANDROID_HOME`.
3. `NAFEZ_KS=... NAFEZ_KS_PASS=... ./build-apk.sh` — الناتج `dist/nafez-<version>.apk` موقّع.

## اللي جوه الـAPK من قسم الصيدلية

- `assets/drugs.csv.gz` — قاعدة الأدوية كاملة (34,419 دوا، 20 عمود) مضغوطة 2.9 MB، بتستورد في SQLite أول مرة تتفتح الصيدلية.
- `assets/tessdata/ara.traineddata` + `eng.traineddata` — موديلات Tesseract، بتتحط في مجلد التطبيق أول مرة تتفتح الكاميرا.
- `lib/arm64-v8a/*.so` + `lib/armeabi-v7a/*.so` — Tesseract الأصلي.
- `assets/nafez-index.bin` — فهرس المتاجر (زي الأول).

## ملاحظات

- حجم الـAPK: 12.5 MB بعد ما كان 7.3 MB (المكتبات الأصلية + قاعدة الأدوية + الموديلات).
- `-keep` لـTesseract وleptonica في `proguard-rules.pro` لأن كلاساتهم بتتنادى من الـnative.
- مفيش أي اعتماد على AndroidX.
