# Keep kotlinx.serialization & Ktor & SQLDelight classes
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *; }
-keep,includedescriptorclasses class com.redpandaium.doflow.**$$serializer { *; }
-keepclassmembers class com.redpandaium.doflow.** {
    *** Companion;
}
