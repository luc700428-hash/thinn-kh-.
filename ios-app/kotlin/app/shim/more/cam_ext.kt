@file:Suppress("ALL")
package androidx.camera.extensions
import androidx.camera.core.*
class ExtensionMode { companion object { const val NONE = 0; const val BOKEH = 1; const val HDR = 2; const val NIGHT = 3; const val FACE_RETOUCH = 4; const val AUTO = 5 } }
class ExtensionsManager { fun isExtensionAvailable(s: CameraSelector, m: Int) = false; fun getExtensionEnabledCameraSelector(s: CameraSelector, m: Int) = s; companion object { fun getInstanceAsync(c: android.content.Context, p: Any) = Done(ExtensionsManager()) } }
