@file:Suppress("ALL")
package androidx.compose.ui.graphics
// Compose keeps these next to its own classes; from here they can be reached without meeting the app's names for them.
internal fun nativeCanvasOf(c: Canvas): org.jetbrains.skia.Canvas = c.nativeCanvas
internal fun nativePaintOf(p: Paint): org.jetbrains.skia.Paint = p.asFrameworkPaint()
internal fun skiaFilterOf(f: ColorFilter): org.jetbrains.skia.ColorFilter = f.asSkiaColorFilter()
internal fun skiaEffectOf(e: RenderEffect): org.jetbrains.skia.ImageFilter = e.asSkiaImageFilter()
internal fun stillBitmapOf(b: ImageBitmap): org.jetbrains.skia.Bitmap = b.asSkiaBitmap()
