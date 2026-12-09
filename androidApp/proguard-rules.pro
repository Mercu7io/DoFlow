# Keep kotlinx.serialization & Ktor & SQLDelight & WorkManager & Glance classes
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *; }
-keep,includedescriptorclasses class com.redpandaium.doflow.**$$serializer { *; }
-keepclassmembers class com.redpandaium.doflow.** {
    *** Companion;
}

# Glance AppWidget & WorkManager workers / receivers
-keep class com.redpandaium.doflow.widget.** { *; }
-keep class com.redpandaium.doflow.notifications.** { *; }
-keep class * extends androidx.work.CoroutineWorker { *; }
-keep class * extends androidx.work.Worker { *; }

# Ktor / OkHttp
-dontwarn java.lang.management.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn kotlinx.coroutines.**
-keep class io.ktor.** { *; }
-keepnames class * implements io.ktor.client.engine.HttpClientEngine
