@file:Suppress("ALL")
package androidx.activity.result
import androidx.activity.result.contract.ActivityResultContracts
abstract class ActivityResultLauncher<I> { abstract fun launch(i: I); fun unregister() {} }
class ActivityResult(val resultCode: Int, val data: android.content.Intent?)
class PickVisualMediaRequest(val mediaType: ActivityResultContracts.PickVisualMedia.VisualMediaType = ActivityResultContracts.PickVisualMedia.ImageAndVideo)
class IntentSenderRequest(val s: android.app.IntentSender) { class Builder(private val s: android.app.IntentSender) { constructor(p: android.app.PendingIntent) : this(p.intentSender); fun build() = IntentSenderRequest(s) } }
