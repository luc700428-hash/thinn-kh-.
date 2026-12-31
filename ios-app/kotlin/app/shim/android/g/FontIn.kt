@file:Suppress("ALL")
package androidx.compose.ui.text.font
fun Font(file: java.io.File, weight: FontWeight = FontWeight.Normal, style: FontStyle = FontStyle.Normal): Font = androidx.compose.ui.text.platform.Font("f" + file.path + "/" + weight.weight, file.readBytes(), weight, style)
/** A font read from the phone's storage or one of the system's own, handed to Compose. */
internal fun fontOf(t: android.graphics.Typeface): FontFamily = FontFamily(androidx.compose.ui.text.platform.Typeface(t.sk, t.sk.familyName))
