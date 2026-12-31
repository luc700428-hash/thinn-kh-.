@file:Suppress("ALL")
@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)
package android.compat
import android.graphics.SurfaceTexture
import kotlinx.cinterop.*
import platform.AVFoundation.*
import platform.CoreMedia.*
import platform.CoreVideo.*
import platform.Foundation.*
import platform.QuartzCore.CACurrentMediaTime
/** A film shown inside a page: every frame becomes a picture of the page. */
class Film(f: java.io.File) { private val item = AVPlayerItem(NSURL.fileURLWithPath(f.path)); private val p = AVPlayer(item); private val out: AVPlayerItemVideoOutput = AVPlayerItemVideoOutput(pixelBufferAttributes = mapOf<Any?, Any?>("PixelFormatType" to kCVPixelFormatType_32BGRA.toInt())); var target: SurfaceTexture? = null; private var on = false; private var first: (() -> Unit)? = null; init { item.addOutput(out) }
    val width: Int; val height: Int; init { val t = AVURLAsset(NSURL.fileURLWithPath(f.path), null).tracksWithMediaType(AVMediaTypeVideo).firstOrNull() as? AVAssetTrack; val s = t?.naturalSize?.useContents { width.toInt() to height.toInt() } ?: (0 to 0); width = s.first; height = s.second }
    private fun step() { if (!on) return; val t = out.itemTimeForHostTime(CACurrentMediaTime()); if (out.hasNewPixelBufferForItemTime(t)) out.copyPixelBufferForItemTime(t, null)?.let { b -> image(b)?.let { target?.show(it); first?.let { g -> first = null; g() } }; CVPixelBufferRelease(b) }; Host.frame { step() } }
    fun play() = Host.onMain { on = true; p.play(); step() }; fun pause() = Host.onMain { on = false; p.pause() }; fun stop() { pause(); seek(0) }; fun close() = Host.onMain { on = false; p.pause(); p.replaceCurrentItemWithPlayerItem(null); target = null }; fun seek(ms: Long) { p.seekToTime(CMTimeMake(ms, 1000)) }; fun volume(v: Float) { p.volume = v }; fun onFirst(f: () -> Unit) { first = f }; fun onEnd(f: () -> Unit) { NSNotificationCenter.defaultCenter.addObserverForName(AVPlayerItemDidPlayToEndTimeNotification, item, NSOperationQueue.mainQueue) { _ -> f() } }; val playing get() = on; val at: Long get() = (CMTimeGetSeconds(p.currentTime()) * 1000).toLong(); val length: Long get() = (CMTimeGetSeconds(item.duration) * 1000).let { if (it.isNaN()) 0L else it.toLong() } }
