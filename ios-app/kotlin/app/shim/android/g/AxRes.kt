@file:Suppress("ALL")
package androidx.compose.ui.res
import android.compat.asImageBitmap
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.*
import androidx.compose.ui.unit.dp
@Composable fun painterResource(id: Int): Painter { val x = android.compat.Res.isXml(id); return if (x) rememberVectorPainter(remember(id) { vector(id) }) else remember(id) { BitmapPainter(ImageBitmap.imageResource(id)) } }
@Composable fun stringResource(id: Int): String = android.content.res.Resources.getSystem().getString(id)
@Composable fun stringResource(id: Int, vararg a: Any): String = android.content.res.Resources.getSystem().getString(id, *a)
@Composable fun colorResource(id: Int) = Color(android.compat.Res.color(id))
fun ImageBitmap.Companion.imageResource(id: Int): ImageBitmap = android.graphics.BitmapFactory.decodeFile(android.compat.Res.file(id).path)!!.asImageBitmap()
fun ImageBitmap.Companion.imageResource(r: android.content.res.Resources, id: Int): ImageBitmap = imageResource(id)
@Composable fun ImageVector.Companion.vectorResource(id: Int) = remember(id) { vector(id) }
private fun vector(id: Int): ImageVector { val v = android.compat.Res.drawable(id) as android.graphics.drawable.VectorPicture; val b = ImageVector.Builder(android.compat.Res.name(id), v.size.first.dp, v.size.second.dp, v.viewport.first, v.viewport.second)
    for (p in v.parts()) b.addPath(PathParser().parsePathString(p.p.sk.dumpSvg()).toNodes(), if (p.p.fillType == android.graphics.Path.FillType.EVEN_ODD) PathFillType.EvenOdd else PathFillType.NonZero, "", if (p.fill ushr 24 != 0) SolidColor(Color(p.fill)) else null, p.a, if (p.sw > 0) SolidColor(Color(p.stroke)) else null, p.a, p.sw, if (p.cap == android.graphics.Paint.Cap.ROUND) StrokeCap.Round else StrokeCap.Butt, if (p.join == android.graphics.Paint.Join.ROUND) StrokeJoin.Round else StrokeJoin.Miter)
    return b.build() }
private fun org.jetbrains.skia.Path.dumpSvg(): String { val o = StringBuilder(); val it = iterator(); while (it.hasNext()) { val s = it.next() ?: break; when (s.verb) { org.jetbrains.skia.PathVerb.MOVE -> o.append("M${s.p0!!.x},${s.p0!!.y}"); org.jetbrains.skia.PathVerb.LINE -> o.append("L${s.p1!!.x},${s.p1!!.y}"); org.jetbrains.skia.PathVerb.QUAD -> o.append("Q${s.p1!!.x},${s.p1!!.y} ${s.p2!!.x},${s.p2!!.y}"); org.jetbrains.skia.PathVerb.CONIC -> { val a = s.p0!!; val b = s.p1!!; val c = s.p2!!; val k = 4 * s.conicWeight / (3 * (1 + s.conicWeight)); o.append("C${a.x + (b.x - a.x) * k},${a.y + (b.y - a.y) * k} ${c.x + (b.x - c.x) * k},${c.y + (b.y - c.y) * k} ${c.x},${c.y}") }; org.jetbrains.skia.PathVerb.CUBIC -> o.append("C${s.p1!!.x},${s.p1!!.y} ${s.p2!!.x},${s.p2!!.y} ${s.p3!!.x},${s.p3!!.y}"); org.jetbrains.skia.PathVerb.CLOSE -> o.append("Z"); else -> {} } }; return o.toString() }
