package io.atmos.weather.alarm

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import androidx.core.graphics.drawable.IconCompat

/**
 * The two buttons of a ringing alarm on the island and in the notification, drawn by the app in
 * the manner of the iPhone alarm: 稍後 an orange disc with "zZ", 停止 a graphite disc with a
 * clean ×. They replace Android's old built-in menu icons, which looked out of place.
 */
object AlarmActionIcons {
    enum class Kind { STOP, SNOOZE }

    fun bitmap(ctx: Context, kind: Kind): Bitmap {
        val px = (48 * ctx.resources.displayMetrics.density).toInt().coerceIn(96, 192)
        val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val r = px / 2f
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (kind == Kind.SNOOZE) 0xFFFF9500.toInt() else 0xFF3A3A3C.toInt() }
        c.drawCircle(r, r, r, fill)
        // A faint top light, as on glass.
        val sheen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.LinearGradient(0f, 0f, 0f, px.toFloat(), 0x33FFFFFF, 0x00FFFFFF, android.graphics.Shader.TileMode.CLAMP)
        }
        c.drawCircle(r, r, r, sheen)
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt(); style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
            strokeWidth = px * .085f
        }
        when (kind) {
            Kind.STOP -> {
                val a = px * .33f; val z = px - a
                c.drawLine(a, a, z, z, ink); c.drawLine(z, a, a, z, ink)
            }
            Kind.SNOOZE -> {
                // A large Z and a small one, drawn as strokes (no font needed).
                fun zed(x: Float, y: Float, s: Float, w: Float) {
                    ink.strokeWidth = w
                    val p = Path().apply { moveTo(x, y); lineTo(x + s, y); lineTo(x, y + s); lineTo(x + s, y + s) }
                    c.drawPath(p, ink)
                }
                zed(px * .27f, px * .40f, px * .30f, px * .08f)
                zed(px * .60f, px * .26f, px * .16f, px * .06f)
            }
        }
        return b
    }

    fun icon(ctx: Context, kind: Kind): IconCompat = IconCompat.createWithBitmap(bitmap(ctx, kind))
}
