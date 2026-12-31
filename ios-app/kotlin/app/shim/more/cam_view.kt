@file:Suppress("ALL")
package androidx.camera.view
import android.compat.Host
import androidx.camera.core.*
class PreviewView(c: android.content.Context) : android.view.View(c) { enum class ImplementationMode { PERFORMANCE, COMPATIBLE }; enum class ScaleType { FILL_START, FILL_CENTER, FILL_END, FIT_START, FIT_CENTER, FIT_END }; var implementationMode = ImplementationMode.PERFORMANCE; var scaleType = ScaleType.FILL_CENTER; val lens = androidx.compose.runtime.mutableStateOf<Host.Lens?>(null); val surfaceProvider = Preview.SurfaceProvider { lens.value = it }; val meteringPointFactory = MeteringPointFactory { width to height }; val bitmap: android.graphics.Bitmap? get() = null; var controller: CameraController? = null; val look = androidx.compose.runtime.mutableStateOf<android.graphics.RenderEffect?>(null); override fun setRenderEffect(e: android.graphics.RenderEffect?) { look.value = e } }
open class CameraController { companion object { const val IMAGE_CAPTURE = 1; const val VIDEO_CAPTURE = 4 } }; class LifecycleCameraController(c: android.content.Context) : CameraController()
