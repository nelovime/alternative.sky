# Keep rules for alternative.sky

# AndroidX WorkManager / Room / Startup (R8 full-mode strips generated *_Impl no-arg constructors)
-keep class androidx.work.** { *; }
-keep class androidx.room.** { *; }
-keep class * extends androidx.room.RoomDatabase {
    public <init>();
    *;
}
-keep class androidx.startup.** { *; }
-keep class androidx.sqlite.** { *; }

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

# Keep XML Pull Parser for RSS feeds
-keep class org.xmlpull.** { *; }
-dontwarn org.xmlpull.**
