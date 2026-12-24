-keep class com.bindasb.cloudglass.model.** { *; }
-keep class com.bindasb.cloudglass.data.** { *; }
-keepattributes *Annotation*,JavascriptInterface
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-dontwarn **
