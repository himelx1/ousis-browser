# Keep Gson serialized models
-keep class com.ousis.browser.model.** { *; }
-keepclassmembers class com.ousis.browser.model.** { *; }

# Keep WebView JavaScript bridge methods
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Gson generics
-keepattributes Signature
-keepattributes *Annotation*
