# Keep kotlinx.serialization generated serializers and DTO classes
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class cl.nestorida.weather.**$$serializer { *; }
-keepclassmembers class cl.nestorida.weather.** {
    *** Companion;
}
-keepclasseswithmembers class cl.nestorida.weather.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# OkHttp optional platform warnings
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
