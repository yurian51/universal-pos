# ==============================================================================
# Universal POS (Altavox Tech) — R8 / ProGuard Configuration
# Release shrinking, optimization, and obfuscation rules
# ==============================================================================

# ------------------------------------------------------------------------------
# 1. Core Attributes & Stacktrace Symbolication
# ------------------------------------------------------------------------------
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,Exceptions

# Keep Kotlin metadata required by Hilt, Room, and reflection-based mappers
-keep class kotlin.Metadata { *; }

# Keep Parcelables and Enum static accessors
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Strip verbose & debug logs in release builds while retaining info/warn/error
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
}

# ------------------------------------------------------------------------------
# 2. Room Database, Entities, DAOs & Migrations
# ------------------------------------------------------------------------------
-keep class * extends androidx.room.RoomDatabase
-keep class * extends androidx.room.RoomDatabase$Callback
-keep @androidx.room.Database class * { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keep @androidx.room.Dao class * { *; }
-keepclassmembers class * {
    @androidx.room.* <fields>;
    @androidx.room.* <methods>;
}
-keep class space.altavox.data.local.**_Impl { *; }
-keep class * extends androidx.room.migration.Migration { *; }
-dontwarn androidx.room.paging.**

# ------------------------------------------------------------------------------
# 3. Hilt & Dagger Dependency Injection
# ------------------------------------------------------------------------------
-keep @dagger.hilt.android.HiltAndroidApp class * { *; }
-keep @dagger.hilt.android.AndroidEntryPoint class * { *; }
-keep @dagger.hilt.InstallIn class * { *; }
-keep @dagger.Module class * { *; }
-keep @dagger.hilt.EntryPoint interface * { *; }

# Preserve @HiltViewModel & @AssistedFactory constructors/entry points
-keep @dagger.hilt.android.lifecycle.HiltViewModel class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-keepclassmembers class * {
    @dagger.assisted.AssistedInject <init>(...);
}
-keep @dagger.assisted.AssistedFactory interface * { *; }

# Preserve Hilt/Dagger generated factories, injectors, and subcomponents
-keep class **Hilt_* { *; }
-keep class **_HiltComponents* { *; }
-keep class **_HiltModules* { *; }
-keep class **_Factory { *; }
-keep class **_MembersInjector { *; }
-keepclassmembers class * {
    @javax.inject.Inject <fields>;
    @javax.inject.Inject <init>(...);
    @dagger.Provides <methods>;
    @dagger.Binds <methods>;
}

# ------------------------------------------------------------------------------
# 4. Firebase (Firestore, Auth, App Check, AI Logic) & Credential Manager
# ------------------------------------------------------------------------------
# Keep Firestore-serialized data classes, getters/setters, and no-arg constructors
-keepclassmembers class * {
    @com.google.firebase.firestore.DocumentId <fields>;
    @com.google.firebase.firestore.ServerTimestamp <fields>;
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
    @com.google.firebase.firestore.Exclude <fields>;
    @com.google.firebase.firestore.Exclude <methods>;
}
-keep @com.google.firebase.firestore.IgnoreExtraProperties class * { *; }
-keep class space.altavox.domain.model.** { *; }

# Keep Firebase runtime entry points & Credential Manager Google Sign-In options
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}
-keepclassmembers class com.google.firebase.FirebaseApp { *; }
-keep class com.google.firebase.components.ComponentRegistrar
-keep class * implements com.google.firebase.components.ComponentRegistrar { *; }
-keep class com.google.firebase.auth.** { *; }
-keep class com.google.firebase.firestore.** { *; }
-keep class com.google.firebase.ai.** { *; }
-keep class com.google.firebase.appcheck.** { *; }
-keep class com.google.android.recaptcha.** { *; }
-keep class com.google.android.gms.recaptcha.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }

-dontwarn com.google.firebase.**
-dontwarn com.google.android.recaptcha.**
-dontwarn com.google.android.gms.internal.recaptchabase.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.**

# ------------------------------------------------------------------------------
# 5. WorkManager, CameraX, ML Kit & Pigeon Native Bridge Contracts
# ------------------------------------------------------------------------------
-keep public class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep public class space.altavox.nativebridge.services.PosSyncWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Keep Pigeon/Native bridge contract DTOs and enumerations
-keep class space.altavox.nativebridge.pigeon.** { *; }

# Kotlin Coroutines reflection/ServiceLoader hooks
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}
