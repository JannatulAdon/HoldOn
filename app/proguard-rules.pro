# Keep Kotlin Serialization classes
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.sureapp.android.data.** { *; }
-keep,includedescriptorclasses class com.sureapp.android.data.**$$serializer { *; }
-keepclassmembers class com.sureapp.android.data.** {
    *** Companion;
}
-keepclasseswithmembers class com.sureapp.android.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
