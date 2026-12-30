-keep class com.aomdwn.browser.** { *; }
-keepclassmembers class * { @android.webkit.JavascriptInterface <methods>; }


# VPN: the Go core and the tun2socks bridge are reached through JNI by name.
-keep class libv2ray.** { *; }
-keep class go.** { *; }
-keep class hev.htproxy.** { *; }
