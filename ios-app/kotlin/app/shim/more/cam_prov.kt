@file:Suppress("ALL")
package androidx.camera.lifecycle
import android.compat.Host
import androidx.camera.core.*
class ProcessCameraProvider { private var on: Host.Lens? = null; val availableCameraInfos: List<CameraInfo> get() = listOfNotNull(Host.lens(false), Host.lens(true)).map { CameraInfo(it) }; fun hasCamera(s: CameraSelector) = Host.lens(s.front) != null
    fun unbindAll() { on?.close(); on = null }
    fun bindToLifecycle(o: androidx.lifecycle.LifecycleOwner, s: CameraSelector, g: UseCaseGroup): Camera { val c = Host.lens(s.front) ?: throw IllegalStateException("no camera"); on = c; val v = g.l.firstNotNullOfOrNull { it as? androidx.camera.video.VideoCapture<*> }; val a = g.l.firstNotNullOfOrNull { it as? ImageAnalysis }; val fx = g.fx.firstNotNullOfOrNull { it as? androidx.camera.effects.OverlayEffect }
        c.open(v != null, v?.height ?: 0, v?.fps ?: 30, v?.steady ?: false, a?.let { x -> { b: android.graphics.Bitmap -> x.e?.execute(java.lang.Runnable { x.a?.analyze(ImageProxy(b)) }) ?: Unit } }); g.l.forEach { if (it is ImageCapture) it.cam = c; if (it is Preview) it.s?.show?.invoke(c) }; v?.let { it.cam = c; it.fx = fx }; return Camera(c) }
    companion object { fun getInstance(c: android.content.Context) = Done(ProcessCameraProvider()) } }
