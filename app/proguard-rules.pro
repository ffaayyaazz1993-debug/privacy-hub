# FocusMap R8 rules
-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod

# Room
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao class * { *; }
-dontwarn androidx.room.paging.**

# Gson: reflectively bound models
-keep class com.privacyhub.app.data.db.** { *; }
# TimerConfig is gson-serialized into stored rows: its field names must stay
# stable across release builds or old rows crash on parse (type mismatch).
-keep class com.privacyhub.app.domain.model.** { *; }
-keep class com.privacyhub.app.data.export.BackupManager$Backup { *; }
-keep class com.google.gson.** { *; }
# Belt-and-braces for any future anonymous TypeToken subclass: R8 full mode
# strips the generic Signature attribute off anonymous classes.
-keep class * extends com.google.gson.reflect.TypeToken { *; }
-dontwarn sun.misc.**

# Compose / coroutines
-dontwarn androidx.compose.**
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}

# Manifest-referenced components
-keep class com.privacyhub.app.service.** { *; }
-keep class com.privacyhub.app.MainActivity { *; }
