# thinn-khì release rules.
# The app's own classes stay as written; R8 optimises, trims and renames the libraries only (that is
# what Google Play's DEX code optimization check measures, and each library ships its own rules).
# r106 let R8 optimise and rename the app's own code too. That release build broke behaviour that
# the debug build and every test kept working: it crashed at launch (WorkManager, below), and then
# the add buttons of 天氣鬧鐘, 我的事項 and 家人天氣關懷 stopped opening their editors and the rain
# radar would not play. Debug builds and the emulator tests never run through R8, so nothing caught
# it. Keeping the app's code whole is how every release before r106 shipped.
-keep class io.atmos.weather.** { *; }
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*,SourceFile,LineNumberTable

# Retrofit + Gson: JSON keys are the field names (or @SerializedName) of these response models
# (already kept by the rule above; listed so they stay kept if that rule is ever narrowed).
-keep class io.atmos.weather.data.remote.OpenMeteoResponse { <fields>; <init>(...); }
-keep class io.atmos.weather.data.remote.CurrentDto { <fields>; <init>(...); }
-keep class io.atmos.weather.data.remote.HourlyDto { <fields>; <init>(...); }
-keep class io.atmos.weather.data.remote.DailyDto { <fields>; <init>(...); }
-keep class io.atmos.weather.data.remote.GeoSearchResponse { <fields>; <init>(...); }
-keep class io.atmos.weather.data.remote.GeoResult { <fields>; <init>(...); }
-keep class io.atmos.weather.data.remote.AirQualityResponse { <fields>; <init>(...); }
-keep class io.atmos.weather.data.remote.AirQualityCurrent { <fields>; <init>(...); }
-keep,allowobfuscation,allowshrinking interface io.atmos.weather.data.remote.*Api

# WorkManager saves each scheduled job with its worker's class name; jobs queued by an earlier
# version must still find their worker after an update.
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Room (WorkManager keeps its job list in a Room database) builds each database by loading the
# generated <Name>_Impl class by name and calling its no-argument constructor. Room's own rule keeps
# only the class, so R8 full optimisation dropped the constructor and the release build crashed at
# launch (NoSuchMethodException: androidx.work.impl.WorkDatabase_Impl.<init>).
-keep class * extends androidx.room.RoomDatabase { <init>(); }

# Home screen widgets: widget taps carry the ActionCallback class name inside the launcher, and
# Glance remembers which widget class belongs to which receiver by name.
-keep class * implements androidx.glance.appwidget.action.ActionCallback { <init>(); }
-keepnames class * extends androidx.glance.appwidget.GlanceAppWidget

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
