# PawDL ProGuard / R8 configuration

# Keep class/method/exception names readable (prevents obfuscated diagnostics like "td0")
-dontobfuscate

# Preserve reflection, Jackson/JSON, annotations, inner classes, and stack trace metadata
-keepattributes Signature,RuntimeVisibleAnnotations,AnnotationDefault,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# YoutubeDl-Boom 1.0.24 & transitive internals (com.farimarwat.*, com.yausername.*, io.github.farimarwat.*)
-keep class io.github.farimarwat.** { *; }
-keep class com.farimarwat.** { *; }
-keep class com.yausername.** { *; }
-keepclassmembers class com.farimarwat.** { *; }
-keepclassmembers class com.yausername.** { *; }

# Jackson (used by YoutubeDl-Boom to deserialize VideoInfo / VideoFormat JSON)
-keep class com.fasterxml.jackson.** { *; }
-keepclassmembers class com.fasterxml.jackson.** { *; }
-keepattributes *Annotation*

# Apache Commons Compress & IO (used to unpack python/ffmpeg/aria2c .zip.so payloads)
-keep class org.apache.commons.compress.** { *; }
-keep class org.apache.commons.io.** { *; }

# Logging & common serialization/HTTP libs
-keep class timber.log.** { *; }
-keep class com.google.gson.** { *; }
-keep class kotlinx.serialization.** { *; }
-keep class okhttp3.** { *; }

# Room entities, DAOs, and database constructors
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep @androidx.room.Entity class meow.pawdl.pawjects.data.local.** { *; }
-keep class meow.pawdl.pawjects.data.local.** { *; }

# App entry points and models
-keep public class meow.pawdl.pawjects.PawDLApplication { *; }
-keep public class meow.pawdl.pawjects.MainActivity { *; }
-keep public class meow.pawdl.pawjects.service.DownloadService { *; }
-keep class meow.pawdl.pawjects.EngineInitState { *; }
-keep class meow.pawdl.pawjects.EngineInitState$* { *; }

# Suppress optional desktop/JVM references pulled by transitive dependencies
-dontwarn java.lang.management.**
-dontwarn java.beans.**
-dontwarn javax.naming.**
-dontwarn javax.xml.**
-dontwarn org.slf4j.**
-dontwarn org.w3c.dom.**
-dontwarn org.apache.commons.compress.**
-dontwarn org.apache.commons.io.**
-dontwarn com.fasterxml.jackson.**
-dontwarn com.google.gson.**
-dontwarn kotlinx.serialization.**
-dontwarn okhttp3.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# AndroidX Media3 / ExoPlayer
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

