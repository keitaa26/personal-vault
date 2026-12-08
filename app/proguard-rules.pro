# Keep rules for Personal Vault release builds (R8)

# SQLCipher JNI classes must not be obfuscated or stripped when SQLCipher is wired in Fase 2.
-keep class net.zetetic.** { *; }
-dontwarn net.zetetic.**

# Room entities and database classes are verified during Fase 2/6 release build testing.
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
