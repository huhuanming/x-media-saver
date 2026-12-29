# Keep kotlinx.serialization serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.xmediasaver.app.model.**$$serializer { *; }
-keepclassmembers class com.xmediasaver.app.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.xmediasaver.app.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
