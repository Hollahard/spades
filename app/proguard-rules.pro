# Preserve kotlinx.serialization metadata and generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep all @Serializable app & core data models used for persistence and WebSocket sync
-keep,includedescriptorclasses class com.spades.game.core.model.**$$serializer { *; }
-keep,includedescriptorclasses class com.spades.game.core.network.**$$serializer { *; }
-keep,includedescriptorclasses class com.spades.game.core.profile.**$$serializer { *; }
-keep,includedescriptorclasses class com.spades.game.core.state.**$$serializer { *; }
-keep,includedescriptorclasses class com.spades.game.data.**$$serializer { *; }

-keepclassmembers class com.spades.game.core.model.** {
    *** Companion;
}
-keepclassmembers class com.spades.game.core.network.** {
    *** Companion;
}
-keepclassmembers class com.spades.game.core.profile.** {
    *** Companion;
}
-keepclassmembers class com.spades.game.core.state.** {
    *** Companion;
}
-keepclassmembers class com.spades.game.data.** {
    *** Companion;
}

-keep @kotlinx.serialization.Serializable class com.spades.game.** { *; }

# Keep enum values for JSON / UI lookups
-keepclassmembers enum com.spades.game.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# OkHttp optional dependency warnings
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
