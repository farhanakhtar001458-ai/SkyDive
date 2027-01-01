# Keep kotlinx.serialization serializers & metadata
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.skydive.agent.data.remote.**$$serializer { *; }
-keepclassmembers class com.skydive.agent.data.remote.** {
    *** Companion;
}
-keepclasseswithmembers class com.skydive.agent.data.remote.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# OkHttp optional platform warnings
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Keep Room entities & DAOs
-keep class com.skydive.agent.data.local.** { *; }

# Keep AccessibilityService entry point
-keep class com.skydive.agent.platform.accessibility.SkyDiveAccessibilityService { *; }
