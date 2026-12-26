# Keep Forge serialization models, metadata, and Room classes
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod

-keepclassmembers class com.forge.workout.data.backup.** { *; }
-keepclassmembers class com.forge.workout.domain.model.** { *; }
-keepclassmembers class com.forge.workout.data.auth.** { *; }
-keepclassmembers class com.forge.workout.data.sync.** { *; }
-keepclassmembers class com.forge.workout.data.coaching.** { *; }
-keepclassmembers class com.forge.workout.data.ai.** { *; }
-keepclassmembers class com.forge.workout.domain.timer.** { *; }
-keepclassmembers class com.forge.workout.wear.protocol.** { *; }

# Keep kotlinx.serialization Companion & generated $$serializer classes
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-if @kotlinx.serialization.Serializable class **
-keep class <1>$$serializer { *; }
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}

# Room entities and DAOs
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao class * { *; }

# Optional runtime / reflection warnings from OkHttp, Okio, Coroutines, Serialization
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn kotlinx.serialization.**
-dontwarn javax.annotation.**

# Strip verbose and debug logs in release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
