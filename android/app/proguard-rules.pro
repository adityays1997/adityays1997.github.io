# The download bridge is called from JavaScript by name.
-keepclassmembers class io.github.adityays1997.toolbox.MainActivity$DownloadBridge {
    @android.webkit.JavascriptInterface <methods>;
}
