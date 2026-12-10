# thinn-khì release rules.
# Every class of the app stays as written (JSON models, services, widgets, receivers, WorkManager
# workers saved by class name, enums saved by name): R8 optimises, trims and renames the libraries
# only. Renaming libraries is what Google Play's DEX code optimization requirement asks for (at least
# 25% obfuscation); each library ships its own keep rules for what it loads by name. Crash and freeze
# logs stay readable because the app's own class and method names are unchanged.
-keep class io.atmos.weather.** { *; }
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*,SourceFile,LineNumberTable

# Filament calls back into its Java classes from native code.
-keep class com.google.android.filament.** { *; }

# Gson reads generic types through TypeToken subclasses.
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken

# Optional dependencies some libraries mention but never load here.
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**
-dontwarn org.slf4j.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn edu.umd.cs.findbugs.annotations.**
