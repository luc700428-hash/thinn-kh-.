@file:Suppress("ALL")
package androidx.glance
import android.compat.asImageBitmap
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.*
import androidx.compose.ui.graphics.Color
interface GlanceId
/** Android's widget language on this app's own drawing: one widget's page becomes a picture that the device's widget shows. */
open class GlanceModifier(internal val m: Modifier, internal val click: android.content.Intent? = null) { companion object : GlanceModifier(Modifier); internal fun w(x: Modifier) = GlanceModifier(m.then(x), click) }
val LocalSize = compositionLocalOf { DpSize.Zero }; val LocalGlanceId = compositionLocalOf<GlanceId> { object : GlanceId {} }; val LocalContext = staticCompositionLocalOf<android.content.Context> { android.app.Application.current }; internal val LocalState = compositionLocalOf<Any?> { null }
@Composable fun <T> currentState(): T = LocalState.current as T
class ImageProvider(internal val b: android.graphics.Bitmap?, internal val r: Int = 0) { constructor(r: Int) : this(null, r) }
fun GlanceModifier.background(c: Color) = w(Modifier.background(c)); fun GlanceModifier.background(c: androidx.glance.unit.ColorProvider) = w(Modifier.background(c.c))
@Composable fun Image(provider: ImageProvider, contentDescription: String?, modifier: GlanceModifier = GlanceModifier.INSTANCE, contentScale: androidx.glance.layout.ContentScale = androidx.glance.layout.ContentScale.Fit) { val p = provider.b?.let { androidx.compose.ui.graphics.painter.BitmapPainter(it.asImageBitmap()) } ?: androidx.compose.ui.res.painterResource(provider.r); androidx.compose.foundation.Image(p, contentDescription, modifier.m, contentScale = contentScale.s) }
val GlanceModifier.Companion.INSTANCE: GlanceModifier get() = this
@RequiresOptIn annotation class ExperimentalGlanceApi
