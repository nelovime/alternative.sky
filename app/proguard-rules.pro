# Keep rules for alternative.sky

# MapLibre Native + JNI + GeoJSON/Gson serialization
-keep class org.maplibre.** { *; }
-dontwarn org.maplibre.**
-keep class com.google.gson.** { *; }
-keepattributes Signature
-keepattributes *Annotation*
-keepattributes EnclosingMethod
-keepattributes InnerClasses

# Kyant Liquid Glass backdrop
-keep class com.kyant.** { *; }
-dontwarn com.kyant.**

# App widgets, Quick Settings tile, receivers & WorkManager worker
-keep class com.nelovime.alternativesky.widget.** { *; }
-keep class com.nelovime.alternativesky.notifications.AlertMonitorWorker { *; }
-keep class com.nelovime.alternativesky.notifications.MonitorAlarmReceiver { *; }
-keep class com.nelovime.alternativesky.notifications.BootReceiver { *; }
