# ==============================================================================
# ProGuard Rules for PhishingPhishing App
# ==============================================================================

# Preserve line numbers for better crash reports
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Keep annotations, signatures, and other metadata
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# ==============================================================================
# Native Methods (JNI) - CRITICAL for Whisper.cpp
# ==============================================================================

# Keep all native methods and their classes
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# Specifically keep WhisperContext and all its methods
-keep class com.sajaguys.phishing.platform.stt.WhisperContext {
    *;
}
-keepclassmembers class com.sajaguys.phishing.platform.stt.WhisperContext {
    *;
}

# Keep all classes that load native libraries
-keepclasseswithmembers class * {
    static {
        System.loadLibrary(...);
    }
}

# ==============================================================================
# Retrofit & OkHttp
# ==============================================================================

# Retrofit does reflection on generic parameters
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-keepattributes AnnotationDefault

-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}

# Ignore annotation used for build tooling
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement

# Ignore JSR 305 annotations for embedding nullability information
-dontwarn javax.annotation.**

# Guarded by a NoClassDefFoundError try/catch and only used when on the classpath
-dontwarn kotlin.Unit

# Top-level functions that can only be used by Kotlin
-dontwarn retrofit2.KotlinExtensions
-dontwarn retrofit2.KotlinExtensions$*

# With R8 full mode, it sees no subtypes of Retrofit interfaces since they are created with a Proxy
-if interface * { @retrofit2.http.* <methods>; }
-keep,allowobfuscation interface <1>

# Keep inherited services
-if interface * { @retrofit2.http.* <methods>; }
-keep,allowobfuscation interface * extends <1>

# Keep generic signature of Call, Response (R8 full mode strips signatures)
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class retrofit2.Response

# With R8 full mode generic signatures are stripped for classes that are not kept
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation

# OkHttp platform used only on JVM and when Conscrypt and other security providers are available
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# ==============================================================================
# Gson
# ==============================================================================

# Gson uses generic type information stored in a class file when working with fields
-keepattributes Signature

# For using GSON @Expose annotation
-keepattributes *Annotation*

# Gson specific classes
-dontwarn sun.misc.**

# Prevent proguard from stripping interface information from TypeAdapter, TypeAdapterFactory,
# JsonSerializer, JsonDeserializer instances (so they can be used in @JsonAdapter)
-keep class * extends com.google.gson.TypeAdapter
-keep class * implements com.google.gson.TypeAdapterFactory
-keep class * implements com.google.gson.JsonSerializer
-keep class * implements com.google.gson.JsonDeserializer

# Prevent R8 from leaving Data object members always null
-keepclassmembers,allowobfuscation class * {
  @com.google.gson.annotations.SerializedName <fields>;
}

# Retain generic signatures of TypeToken and its subclasses with R8 version 3.0 and higher
-keep,allowobfuscation,allowshrinking class com.google.gson.reflect.TypeToken
-keep,allowobfuscation,allowshrinking class * extends com.google.gson.reflect.TypeToken

# Keep all data classes used with Retrofit/Gson
-keep class com.sajaguys.phishing.data.model.** { *; }
-keep class com.sajaguys.phishing.core.domain.model.** { *; }

# ==============================================================================
# Room Database
# ==============================================================================

-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# Keep DAO interfaces
-keep interface * extends androidx.room.RoomDatabase
-keep class * {
    @androidx.room.* *;
}

# Keep Room entities and their fields
-keep class com.sajaguys.phishing.core.data.local.entity.** { *; }
-keep class com.sajaguys.phishing.core.data.local.db.** { *; }

# ==============================================================================
# ONNX Runtime - CRITICAL for ML Model
# ==============================================================================

-keep class ai.onnxruntime.** { *; }
-keep interface ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**

# Keep ML model related classes
-keep class com.sajaguys.phishing.core.data.ml.** { *; }
-keep class com.sajaguys.phishing.onnx.** { *; }

# ==============================================================================
# Hilt / Dagger
# ==============================================================================

# Keep Hilt generated classes
-keep class dagger.hilt.** { *; }
-keep class javax.inject.** { *; }
-keep class * extends dagger.hilt.android.internal.managers.ViewComponentManager$FragmentContextWrapper { *; }

# Keep Hilt modules and entry points
-keep @dagger.hilt.InstallIn class *
-keep @dagger.hilt.codegen.OriginatingElement class *
-keep @dagger.hilt.android.lifecycle.HiltViewModel class * { *; }

# ==============================================================================
# Kakao SDK
# ==============================================================================

-keep class com.kakao.sdk.**.model.** { <fields>; }
-keep class * extends com.google.gson.TypeAdapter

# Keep Kakao SDK classes that use reflection
-keep class com.kakao.sdk.auth.** { *; }
-keep class com.kakao.sdk.user.** { *; }
-keep class com.kakao.sdk.common.** { *; }

# ==============================================================================
# Kotlin Coroutines
# ==============================================================================

# ServiceLoader support
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}

# Most of volatile fields are updated with AFU and should not be mangled
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}

# Same story for the standard library's SafeContinuation that also uses AtomicReferenceFieldUpdater
-keepclassmembers class kotlin.coroutines.SafeContinuation {
    volatile <fields>;
}

# ==============================================================================
# Kotlin Serialization
# ==============================================================================

-keepattributes InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.sajaguys.phishing.**$$serializer { *; }
-keepclassmembers class com.sajaguys.phishing.** {
    *** Companion;
}
-keepclasseswithmembers class com.sajaguys.phishing.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# ==============================================================================
# Android Components
# ==============================================================================

# Keep custom views
-keep public class * extends android.view.View {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}

# Parcelable
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}

# Serializable
-keepclassmembers class * implements java.io.Serializable {
    static final long serialVersionUID;
    private static final java.io.ObjectStreamField[] serialPersistentFields;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}

# Keep enum classes
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# ==============================================================================
# AndroidX & Jetpack Compose
# ==============================================================================

# Compose runtime
-dontwarn androidx.compose.**
-keep class androidx.compose.** { *; }

# Keep Compose @Stable and @Immutable annotated classes
-keep @androidx.compose.runtime.Stable class *
-keep @androidx.compose.runtime.Immutable class *

# Navigation
-keep class androidx.navigation.** { *; }

# Lifecycle
-keep class androidx.lifecycle.** { *; }

# ==============================================================================
# FFmpeg Kit
# ==============================================================================

-keep class com.arthenica.ffmpegkit.** { *; }
-dontwarn com.arthenica.ffmpegkit.**

# ==============================================================================
# DataStore
# ==============================================================================

-keep class androidx.datastore.*.** { *; }

# ==============================================================================
# Debugging & Logging
# ==============================================================================

# Remove Log calls (optional - uncomment for production optimization)
# -assumenosideeffects class android.util.Log {
#     public static *** d(...);
#     public static *** v(...);
#     public static *** i(...);
# }

# ==============================================================================
# General Rules
# ==============================================================================

# Keep BuildConfig
-keep class com.sajaguys.phishing.BuildConfig { *; }

# Keep Application class
-keep class com.sajaguys.phishing.PhishingApplication { *; }

# Keep all platform specific implementations
-keep class com.sajaguys.phishing.platform.** { *; }

# Keep all services
-keep class * extends android.app.Service
-keep class com.sajaguys.phishing.feature.call.CallMonitoringService { *; }
-keep class com.sajaguys.phishing.platform.notification.OngoingNotificationService { *; }

# Keep BroadcastReceivers
-keep class * extends android.content.BroadcastReceiver

# ==============================================================================
# Suppress Warnings
# ==============================================================================

-dontwarn org.bouncycastle.jsse.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**
-dontwarn org.jetbrains.annotations.**