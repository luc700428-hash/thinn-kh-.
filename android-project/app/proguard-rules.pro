# thinn-khì release rules.
# Every class of the app stays as written (JSON models, services, widgets, receivers): R8 only
# optimises and trims the libraries, which is where Compose gains its speed.
-keep class io.atmos.weather.** { *; }
-dontobfuscate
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
