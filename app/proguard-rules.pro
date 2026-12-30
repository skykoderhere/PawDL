# PawDL ProGuard / R8 configuration

# Keep source file and line numbers for readable crash diagnostics
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Note: io.github.farimarwat:youtubedl-boom:1.0.24 and
# youtubedl-boom-commons:1.3 ship consumer ProGuard/R8 rules internally,
# so manual broad keep rules for com.farimarwat.** and apache commons zip
# are no longer required. Add narrow keeps below only for app models/Room.

# Room entities and database constructors
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep @androidx.room.Entity class meow.pawdl.pawjects.data.local.** { *; }

# Keep Android Service and Application entry points
-keep public class meow.pawdl.pawjects.PawDLApplication { *; }
-keep public class meow.pawdl.pawjects.service.DownloadService { *; }

# Suppress optional missing references pulled by transitive desktop utilities
-dontwarn java.lang.management.**
-dontwarn javax.naming.**
-dontwarn org.slf4j.**
