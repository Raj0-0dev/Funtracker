# Keep Kotlinx Serialization generated serializers inside :core:network
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.contestpulse.core.network.**$$serializer { *; }
-keepclassmembers class com.contestpulse.core.network.** {
    *** Companion;
}

# Strip debug logs in release builds for security and smaller APK/AAB
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
