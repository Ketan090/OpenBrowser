# Keep JavascriptInterface methods (called reflectively by the WebView).
-keepclassmembers class tv.openbrowser.browser.JsBridge {
    public *;
}
-keepclassmembers class tv.openbrowser.browser.VideoBridge {
    public *;
}
-keepattributes JavascriptInterface

# Custom views are inflated from XML by name.
-keep public class * extends android.view.View {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}

# AndroidX RecyclerView is used directly; nothing else needs special rules.
-dontwarn org.jetbrains.annotations.**
