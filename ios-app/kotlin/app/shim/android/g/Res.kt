@file:Suppress("ALL")
package android.content.res

import android.compat.Host
import android.os.Parcelable
import kotlin.jvm.JvmName

class AssetFileDescriptor internal constructor(val file: java.io.File) : java.io.Closeable, Parcelable { val fileDescriptor get() = android.os.Fd(file); val startOffset = 0L; val length get() = file.length(); val declaredLength get() = length; fun createInputStream() = java.io.FileInputStream(file); override fun close() {} }
class AssetManager internal constructor() { fun open(n: String, mode: Int = 0): java.io.InputStream = java.io.FileInputStream(file(n)); fun list(p: String): Array<String>? = file(p).list() ?: emptyArray(); fun openFd(n: String) = AssetFileDescriptor(file(n)); private fun file(n: String) = java.io.File(Host.assetsDir + "/" + n); fun close() {} }
class ColorStateList private constructor(val defaultColor: Int) : Parcelable { companion object { fun valueOf(c: Int) = ColorStateList(c) } }
class Configuration() : Parcelable { constructor(c: Configuration) : this() { setTo(c) }
    var fontScale = 1f; var screenHeightDp = 0; var screenWidthDp = 0; var smallestScreenWidthDp = 0; var uiMode = 0; var orientation = 1; var densityDpi = 0; var screenLayout = 0; var keyboard = 1
    var locales = android.os.LocaleList.getDefault(); fun setTo(c: Configuration) { fontScale = c.fontScale; screenHeightDp = c.screenHeightDp; screenWidthDp = c.screenWidthDp; smallestScreenWidthDp = c.smallestScreenWidthDp; uiMode = c.uiMode; orientation = c.orientation; densityDpi = c.densityDpi; locales = c.locales }
    @JvmName("sl_") fun setLocale(l: java.util.Locale) { locales = android.os.LocaleList(l) }; @JvmName("sls_") fun setLocales(l: android.os.LocaleList) { locales = l }
    val isNightModeActive get() = uiMode and UI_MODE_NIGHT_MASK == UI_MODE_NIGHT_YES
    companion object { const val UI_MODE_NIGHT_MASK = 48; const val UI_MODE_NIGHT_YES = 32; const val UI_MODE_NIGHT_NO = 16; const val ORIENTATION_PORTRAIT = 1; const val ORIENTATION_LANDSCAPE = 2; const val UI_MODE_TYPE_MASK = 15; const val UI_MODE_TYPE_CAR = 3; const val KEYBOARD_QWERTY = 2 } }
open class Resources internal constructor() {
    val assets = AssetManager(); val theme = Theme(); class Theme { fun applyStyle(i: Int, b: Boolean) {} }; class NotFoundException(m: String = "") : RuntimeException(m)
    val configuration: Configuration get() = Host.configuration(); val displayMetrics: android.util.DisplayMetrics get() = Host.metrics()
    fun getString(id: Int): String = android.compat.Res.string(id); fun getString(id: Int, vararg a: Any?): String = android.compat.fmt(getString(id), *a); fun getText(id: Int): CharSequence = getString(id); fun getStringArray(id: Int) = emptyArray<String>()
    fun getColor(id: Int, t: Theme?) = android.compat.Res.color(id); fun getDimension(id: Int): Float = 0f; fun getDimensionPixelSize(id: Int): Int = if (id == 1) Host.statusBar else 0; fun getInteger(id: Int) = 0; fun getBoolean(id: Int) = false
    /** The dimensions Android keeps for itself have one name the app asks for: the height of the status bar. */
    fun getIdentifier(n: String, t: String?, p: String?): Int = if (n == "status_bar_height") 1 else android.compat.Res.id(t ?: "drawable", n)
    fun getResourceEntryName(id: Int) = android.compat.Res.name(id); fun getResourceName(id: Int) = "io.atmos.weather:" + android.compat.Res.type(id) + "/" + getResourceEntryName(id); fun getResourceTypeName(id: Int) = android.compat.Res.type(id)
    fun openRawResource(id: Int): java.io.InputStream = java.io.FileInputStream(android.compat.Res.file(id)); fun openRawResourceFd(id: Int) = AssetFileDescriptor(android.compat.Res.file(id)); fun getDrawable(id: Int, t: Theme? = null): android.graphics.drawable.Drawable? = android.compat.Res.drawable(id)
    companion object { private val one by lazy { Resources() }; fun getSystem() = one }
}
