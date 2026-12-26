# التراخيص والمكوّنات الخارجية

كل حاجة جوه المشروع إما كود نفذ نفسه، أو واحدة من المكوّنات الخمسة دي. مفيش مكتبات تانية: كود الأندرويد بيستخدم أندرويد نفسه (`android.*`) و`java.*` بس، وكود الكمبيوتر بيستخدم JavaFX و`java.*` بس. مفيش Gson ولا OkHttp ولا أي مكتبة طرف تالت.

| # | المكوّن | الترخيص | إيه وظيفته | مكانه |
|---|---|---|---|---|
| 1 | Eclipse Temurin JDK 17.0.21.1 | GPL v2 مع Classpath Exception | بيبني الكود (javac, jar) — مش جزء من التطبيق اللي بيوصل للمستخدم | `tools/jdk-17.0.21.1+2/` (نص الترخيص في `legal/`) |
| 2 | Android SDK build-tools 34.0.0 (aapt2, d8, zipalign, apksigner) | Apache License 2.0 | بتجمّع الـAPK وبتوقّعه | `tools/android-sdk/build-tools/34.0.0/` (نص الترخيص في `NOTICE.txt`) |
| 3 | Android platform (android.jar) | Apache License 2.0 | مكتبة أندرويد اللي الكود بيتصرّف عليها | `tools/android-sdk/platforms/android-35/` |
| 4 | OpenJFX (JavaFX) 17.0.13 — base, graphics, controls, web | GPL v2 مع Classpath Exception | واجهة الكمبيوتر والمتصفح الداخلي (WebView) | `tools/javafx/` وجوه الـJAR في `natives/` (نص الترخيص في `tools/javafx/legal/`) |
| 5 | خط المراعي Almarai ExtraBold | SIL Open Font License 1.1 | خط العناوين العربي في التطبيق والكمبيوتر | `assets/fonts/Almarai-ExtraBold.ttf` + نص الترخيص `assets/fonts/OFL.txt` |

## تفاصيل محتاجة توضيح

**JavaFX مش جزء من Java.** من Java 11 وJavaFX بقت مشروع منفصل، وده سبب إن الـJAR بيشيل نسختها جواه. رخصة JavaFX (GPL v2 + Classpath Exception) بتسمح بالتوزيع جوه برنامج تاني من غير ما تفتح كود نفذ.

**الـJDK والـAndroid SDK أدوات بناء بس.** مش بيتوزعوا مع التطبيق ولا مع الـJAR، وجودهم في المشروع عشان يبقى البناء من غير أي تنزيل.

**خط المراعي** مرخّص بـOFL 1.1، اللي بيسمح بالاستخدام والتوزيع جوه أي برنامج، بشرط إن نص الترخيص يفضل مع الخط — وده اللي بيحصل: `assets/fonts/OFL.txt` مرفق في الـAPK والـJAR.

**مفتاح التوقيع** (`key/nafez-trial.jks`) مش مكوّن خارجي، هو مفتاح نفذ، وكل نسخة لازم تتوقّع بيه عشان أندرويد يقبل التحديث فوق النسخة القديمة.
