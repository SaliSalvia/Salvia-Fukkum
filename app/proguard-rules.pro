# Keep Android entry points, receivers, and services
-keep class com.salvia.fukkum.MainActivity { *; }
-keep class com.salvia.fukkum.SmsReceiver { *; }
-keep class com.salvia.fukkum.MmsReceiver { *; }
-keep class com.salvia.fukkum.SmsService { *; }
-keep class com.salvia.fukkum.ScheduledSmsReceiver { *; }
-keep class com.salvia.fukkum.NotificationActionReceiver { *; }

# Keep data models & enums
-keep class com.salvia.fukkum.data.** { *; }

# Keep AppCompat locale persistence service
-keep class androidx.appcompat.app.AppLocalesMetadataHolderService { *; }

# Silence harmless reflection warnings for optional SystemProperties lookup
-dontwarn android.os.SystemProperties
