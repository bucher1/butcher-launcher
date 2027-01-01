# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# Keep WebView @JavascriptInterface methods (ButcherMapBridge) so R8 never
# strips or renames JS-to-Kotlin callbacks when minification is enabled.
-keepattributes *Annotation*, InnerClasses, SourceFile, LineNumberTable
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.butcher.launcher.ui.map.ButcherMapBridge {
    @android.webkit.JavascriptInterface <methods>;
}

# kotlinx-serialization: standard keep rules so R8 preserves serializer
# companions and @Serializable metadata if minification is enabled.
-dontnote kotlinx.serialization.**

-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1>$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    *** Companion;
}
-keepclasseswithmembers class **$$serializer {
    *** INSTANCE;
}
