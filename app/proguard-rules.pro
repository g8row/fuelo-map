# Keep MapLibre JNI callbacks and GeoJSON models
-keep class org.maplibre.** { *; }
-dontwarn org.maplibre.**

# Keep Jsoup and OkHttp reflection/annotations cleanly
-dontwarn org.jsoup.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
