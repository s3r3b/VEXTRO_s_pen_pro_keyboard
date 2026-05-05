-dontwarn kotlin.**
-keep class com.spenprokeyboard.** { *; }
-keepclassmembers class * {
    native <methods>;
}

# ML Kit & Google Play Services
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.** { *; }

# Prevent shrinking of Compose internals
-keep class androidx.compose.** { *; }
