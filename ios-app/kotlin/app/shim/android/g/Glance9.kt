@file:Suppress("ALL")
package androidx.glance.text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.TextUnit
import androidx.glance.GlanceModifier
import androidx.glance.INSTANCE
class FontWeight(internal val w: Int) { companion object { val Normal = FontWeight(400); val Medium = FontWeight(500); val Bold = FontWeight(700) } }; class TextAlign(internal val a: androidx.compose.ui.text.style.TextAlign) { companion object { val Center = TextAlign(androidx.compose.ui.text.style.TextAlign.Center); val Start = TextAlign(androidx.compose.ui.text.style.TextAlign.Start); val End = TextAlign(androidx.compose.ui.text.style.TextAlign.End) } }
class TextStyle(val color: androidx.glance.unit.ColorProvider? = null, val fontSize: TextUnit? = null, val fontWeight: FontWeight? = null, val textAlign: TextAlign? = null)
@Composable fun Text(text: String, modifier: GlanceModifier = GlanceModifier.INSTANCE, style: TextStyle = TextStyle(), maxLines: Int = Int.MAX_VALUE) = androidx.compose.foundation.text.BasicText(text, modifier.m, androidx.compose.ui.text.TextStyle(color = style.color?.c ?: androidx.compose.ui.graphics.Color.Black, fontSize = style.fontSize ?: TextUnit.Unspecified, fontWeight = style.fontWeight?.let { androidx.compose.ui.text.font.FontWeight(it.w) }, textAlign = style.textAlign?.a ?: androidx.compose.ui.text.style.TextAlign.Unspecified), maxLines = maxLines, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
