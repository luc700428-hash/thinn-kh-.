# thinn-khì release rules.
# r130: R8 shrinks, renames and optimises ALL of the app's own code (Google Play's DEX code
# optimization check rated the app low with 0% obfuscation while r108 kept the whole app). There is
# no package-wide keep and no package left unoptimised. Android finds manifest components
# (activities, services, receivers, widget receivers, the Application class) by name and AGP keeps
# those automatically; everything else that is found by name, by reflection or from saved data is
# listed below, each for its reason. The mapping file goes to Google Play and into each GitHub
# release, so crash and freeze reports can be turned back into readable names.
#
# Checked in the app's code for r130 (and guarded by tools/tests/test_r108_release_keeps_app_code.py):
# no Class.forName / getDeclaredField / getMethod on the app's own classes, no comparison of class
# names (the widget settings page compared names until r129), no JavascriptInterface, no
# Parcelable or Serializable app classes, no Gson outside the network models below, no kotlin-reflect,
# no resource lookup by name (sounds are kept by res/raw/keep.xml and played by resource id).
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*,SourceFile,LineNumberTable
# Stack traces keep line numbers (mapped back with the mapping file) without the real file names.
-renamesourcefileattribute SourceFile

# Saved settings and caches store enum constants by name and read them back with valueOf() /
# entries (alerts, regions, rules, reports, weather conditions). valueOf() finds the constants
# through values(): keep both for the app's enums.
-keepclassmembers enum io.atmos.weather.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Retrofit + Gson: JSON keys are the field names (or @SerializedName) of these response models.
-keep class io.atmos.weather.data.remote.OpenMeteoResponse { <fields>; <init>(...); }
-keep class io.atmos.weather.data.remote.CurrentDto { <fields>; <init>(...); }
-keep class io.atmos.weather.data.remote.HourlyDto { <fields>; <init>(...); }
-keep class io.atmos.weather.data.remote.DailyDto { <fields>; <init>(...); }
-keep class io.atmos.weather.data.remote.GeoSearchResponse { <fields>; <init>(...); }
-keep class io.atmos.weather.data.remote.GeoResult { <fields>; <init>(...); }
-keep class io.atmos.weather.data.remote.AirQualityResponse { <fields>; <init>(...); }
-keep class io.atmos.weather.data.remote.AirQualityCurrent { <fields>; <init>(...); }
-keep,allowobfuscation,allowshrinking interface io.atmos.weather.data.remote.*Api
# Gson fills these models by field name (or @SerializedName); never rename or drop such a field.
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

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

# Filament (3D landmarks). r139: the whole-package keep that stood here (-keep class
# com.google.android.filament.** { *; }) left all of Filament's classes unrenamed and unoptimised,
# which is exactly what Google Play's DEX code optimization check counts against the app. Filament's
# own AARs ship the precise rules instead (consumer proguard.txt in filament-android, gltfio-android
# and filament-utils-android 1.75.1): everything its native code reaches is marked @UsedByNative /
# @UsedByReflection and kept, KTX1Loader and HDRLoader are kept for RegisterNatives, and the default
# proguard-android-optimize.txt keeps the names of every class with native methods. The one class
# its native code looks up by name without that mark is Renderer.FrameInfo (filled field by field
# by getFrameInfoHistory), so only that is kept here.
-keepclassmembers class com.google.android.filament.Renderer$FrameInfo { <fields>; <init>(); }
-keepnames class com.google.android.filament.Renderer$FrameInfo

# Edge to edge. r167 (asked by the owner): Google Play's check of the bundle looks for the call to
# androidx.activity.EdgeToEdge. MainActivity makes that call, but R8 copied the small function into
# it and dropped the name, so the check reported 「可能不會向所有使用者顯示無邊框畫面」. Its entry
# points stay whole and named; nothing else of androidx.activity is kept.
-keep class androidx.activity.EdgeToEdge {
    public static void enable(...);
    public static void enable$default(...);
}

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
