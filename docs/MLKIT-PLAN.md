# خطة التحويل لمحرك ML Kit v2 (مدمج)

## القطع المطلوبة
- `com.google.mlkit:text-recognition:16.0.1` (لاتيني، موديل مدمج).
- `com.google.mlkit:text-recognition-arabic:16.0.0` (عربي، موديل مدمج).
- التبعيات: `com.google.mlkit:vision-common`, `com.google.mlkit:common`,
  `com.google.android.gms:play-services-tasks`, `com.google.android.odml:image`.
- كل الموديلات **مدمجة** في الـAPK — مفيش تحميل من النت ولا Play Services وقت التشغيل.

## إزاي تدخل في بناء بيجمع jars بس
البناء الحالي: aapt2 + javac + d8 + apksigner، والمكتبات كـ`tools/libs/*.jar`.
AAR مش jar: فيه `classes.jar` + `AndroidManifest.xml` + `res/` + `jni/` + `proguard.txt`.
الخطوات:
1. فك كل AAR في `tools/aar/<name>/`.
2. `classes.jar` من كل AAR → `tools/libs/`.
3. `jni/*` → `tools/jni/<abi>/` (زي Tesseract دلوقتي).
4. دمج `res/` من الـAARs في `res/` بتاعتنا **قبل** `aapt2 compile` (أسماء الموارد متعارضة →
   لازم بادئة أو حل تعارضات؛ دي أهم نقطة خطر).
5. دمج `AndroidManifest.xml` بتاع الـAARs: عندنا مانيفست واحد → نضيف الـ`<meta-data>` والـproviders
   اللي ML Kit محتاجها (مفيش providers غالبًا، بس فيه meta-data للموديلات).
6. `proguard-rules.pro`: قواعد ML Kit (`-keep class com.google.mlkit.**`, `-keep class com.google.android.gms.internal.mlkit_**`).
7. تأكيد: `d8` بياخد كل الـjars + `--min-api 24`.

## التكلفة
- حجم: موديل اللاتيني ~4MB، العربي ~8MB، الكود المشترك ~3MB → **+15-18MB** على الـAPK.
  يعني من 12.6MB لـ~30MB. مقبول (الحد اللي اتفق عليه 15-20MB زيادة).
- الذاكرة: ML Kit بياخد ~40-60MB وقت القراية — أقل من Tesseract مع موديلين.

## minSdk
ML Kit v2 محتاج **API 21+**. إحنا على 24 ✓ (تابلت أندرويد 7).

## الفائدة
- بيرجّع **blocks فيها bounding boxes وثقة لكل بلوك** → اختيار البراند بالحجم مباشرة (المشكلة الأساسية).
- بيتعامل مع الكتابة الكبيرة والملونة أحسن من Tesseract بكتير.
- مفيش حاجة لسلم التمريرات الستة؛ قراية واحدة + قصّة على أكبر بلوك.

## لو دمج الـAAR فشل
- الخطة ب: نبني الـAARs في مشروع Gradle منفصل ونطلّع `classes.jar` + `res` مدمجة جاهزة،
  ونستخدمها في البناء الحالي كـjar + res عادي.
- الخطة ج: نفضل على Tesseract مع القصّة الذكية (اللي بتشتغل أحيانًا) — وضع مؤقت مش حل.

---

## الحالة الفعلية (27 ديسمبر 22:05) — تصحيح للخطة الأصلية

الخطة فوق كانت بتفترض `com.google.mlkit:text-recognition-arabic`. **الحزمة دي مش موجودة**
في Google Maven. الموجود بس: `text-recognition` (لاتيني)، `-chinese`، `-devanagari`،
`-japanese`، `-korean`. يعني **مفيش محرك عربي من ML Kit**.

اللي اتعمل بدل كده: محركين مع بعض.

| المكوّن | الإصدار | الحجم | إيه اللي بيعمله |
|---|---|---|---|
| `com.google.mlkit:text-recognition` | 16.0.1 | 1.4MB (الموديلات) | ML Kit لاتيني مدمج، أوفلاين |
| `play-services-mlkit-text-recognition` | 19.0.1 | 3KB | واجهة `TextRecognition` |
| `play-services-mlkit-text-recognition-common` | 19.1.0 | 520KB | كلاسات `Text`/`TextBlock`/`Line` |
| `text-recognition-bundled-common` | 17.0.0 | 1MB + 18MB .so | خط أنابيب القراءة الأصلي |
| `com.google.mlkit:common` | 18.11.0 | 500KB | MlKitContext + تهيئة |
| `firebase-components` + `datatransport` | — | ~450KB | اكتشاف المكوّنات (تهيئة) |
| androidx (core/fragment/activity/lifecycle/collection/savedstate/exif/odml) | — | — | تبعيات ML Kit |
| `com.google.android.gms:play-services-*` | base 18.5 / basement 18.4 / tasks 18.2 | 1.4MB | مش محتاج Play Services على الجهاز، بس الكلاسات لازم تبقى موجودة |

الدمج في نظام البناء بتاعنا (من غير Gradle):
1. كل `classes.jar` من الـAARs اتحط في `tools/libs/mlkit-*.jar`.
2. `jni/arm64-v8a` و`armeabi-v7a` في `tools/jni/`.
3. `assets/mlkit-google-ocr-models/` في `assets/`.
4. موارد المكتبات في `tools/mlkit-res/<name>/` و`tools/mlkit-res/packages.txt`؛
   `build-apk.sh` بيعمل compile لكل واحدة ويمرّرها `-R` ويولّد R لكل باكدج بـ`--extra-packages`.
5. المانيفست فيه `MlKitInitProvider` (authority `com.nafez.app.mlkitinitprovider`) و
   `MlKitComponentDiscoveryService` بالتلات registrars.
6. `proguard-rules.pro` بيحفظ أسماء كلاسات التهيئة (بتتنادى بالاسم من meta-data).
7. `tools/mlkit-proguard.pro` = قواعد الـAARs نفسها.

الكود: `src/com/nafez/app/Mlkit.java` (بلوكات بأبعاد + ثقة)، و`Ocr.read()` بيدمج نص
ML Kit مع نص Tesseract، و`Result.blockDump()` بيطبع البلوكات في سطر التشخيص.

**الحجم:** 12.6MB → 43.9MB (ML Kit ~10MB + tessdata_best ~28MB بدل fast ~5.5MB).

**اللي لسه:** اختيار البراند بأكبر ارتفاع حروف من بلوكات ML Kit، قائمة الكلمات الممنوعة،
والرسايل التلاتة. محتاج قراية حقيقية من تليفونه الأول (ML Kit مش بيشتغل على لينكس).
