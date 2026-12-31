@file:Suppress("ALL")
package androidx.camera.camera2.interop
import android.hardware.camera2.*
import androidx.camera.core.*
@RequiresOptIn annotation class ExperimentalCamera2Interop
class Camera2CameraInfo(private val i: CameraInfo) { fun <T> getCameraCharacteristic(k: CameraCharacteristics.Key<T>): T? { val c = i.cam; return when (k.n) { "iso" -> android.util.Range(c.isoMin, c.isoMax); "time" -> android.util.Range(c.timeMin, c.timeMax); "near" -> 10f; "caps" -> intArrayOf(1); "fps" -> arrayOf(android.util.Range(24, 24), android.util.Range(30, 30)); else -> null } as T? }; companion object { fun from(i: CameraInfo) = Camera2CameraInfo(i) } }
class CaptureRequestOptions(internal val m: Map<String, Any?>) { class Builder { private val m = HashMap<String, Any?>(); fun <T> setCaptureRequestOption(k: CaptureRequest.Key<T>, v: T) = apply { m[k.n] = v }; fun build() = CaptureRequestOptions(m) } }
class Camera2CameraControl(private val c: CameraControl) { fun setCaptureRequestOptions(o: CaptureRequestOptions): Done<Unit> { val m = o.m; c.cam.manual(if (m["ae"] == 0) (m["iso"] as? Int ?: 100) else null, if (m["ae"] == 0) (m["time"] as? Long ?: 16_666_666L) else null, m["awb"] as? Int ?: 1, if (m["af"] == 0) m["dist"] as? Float else null); return Done(Unit) }; companion object { fun from(c: CameraControl) = Camera2CameraControl(c) } }
