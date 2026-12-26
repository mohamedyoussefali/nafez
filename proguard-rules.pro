# NAFEZ - R8 rules. Nothing in the app uses reflection, so only the classes the
# system instantiates by name (manifest components) have to keep their names.
-keep class com.nafez.app.NafezApp { *; }
-keep class com.nafez.app.MainActivity { *; }
-keep class com.nafez.app.CrashActivity { *; }
-keep class com.nafez.app.ApkProvider { *; }
-keep class com.nafez.app.ReloadReceiver { *; }
-keep class com.nafez.app.UpdateReceiver { *; }
-keep class com.nafez.app.UpdateCheck { *; }
-keep class com.nafez.app.Support { *; }
-keep class com.nafez.app.SignatureCheck { *; }
-keepclassmembers class * extends android.app.Activity { public void *(android.view.View); }
-keepattributes SourceFile,LineNumberTable
-dontwarn **

# Tesseract4Android: الكلاسات بتتنادى من الـnative، فلازم تفضل بأسمائها
-keep class com.googlecode.tesseract.android.** { *; }
-keep class com.googlecode.leptonica.android.** { *; }
-keepclassmembers class * { native <methods>; }
