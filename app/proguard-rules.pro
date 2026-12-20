# ADLP - Android Downloader & Link Parser ProGuard / R8 Rules

# Keep JavaScript Interface methods called from WebView JavaScript
-keepclassmembers class com.breadboard.adlp.MediaParserEngine$MediaJSBridge {
    @android.webkit.JavascriptInterface <methods>;
}

-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Jsoup HTML Parser Keep Rules
-keep class org.jsoup.nodes.Element
-keep class org.jsoup.nodes.Document
-keep class org.jsoup.select.Elements

# Keep AndroidX ViewBinding classes
-keep class com.breadboard.adlp.databinding.** { *; }
