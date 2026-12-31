@file:Suppress("ALL")
package androidx.core.graphics.drawable
class IconCompat(val bitmap: android.graphics.Bitmap?, val resId: Int) { companion object { fun createWithBitmap(b: android.graphics.Bitmap) = IconCompat(b, 0); fun createWithResource(c: android.content.Context, i: Int) = IconCompat(null, i) } }
