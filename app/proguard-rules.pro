-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Keep Kotlinx Serialization models
-keep,includedescriptorclasses class com.dali951.chargeflow.data.update.**$$serializer { *; }
-keepclassmembers class com.dali951.chargeflow.data.update.** {
    *** Companion;
}
-keep,includedescriptorclasses class com.dali951.chargeflow.data.battery.DeviceCapacityCatalog$$serializer { *; }
-keepclassmembers class com.dali951.chargeflow.data.battery.DeviceCapacityCatalog {
    *** Companion;
}

# Keep Room entities & DAOs
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# Keep Widget providers
-keep class com.dali951.chargeflow.widget.** extends android.appwidget.AppWidgetProvider { *; }

# Keep internal reflection fallback target warning silent
-dontwarn com.android.internal.os.PowerProfile
