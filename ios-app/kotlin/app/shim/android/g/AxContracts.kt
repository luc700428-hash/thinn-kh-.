@file:Suppress("ALL")
package androidx.activity.result.contract
import android.compat.Host
import android.net.Uri
import androidx.activity.result.*
abstract class ActivityResultContract<I, O> { abstract fun go(i: I, back: (O) -> Unit) }
class ActivityResultContracts {
    class RequestPermission : ActivityResultContract<String, Boolean>() { override fun go(i: String, back: (Boolean) -> Unit) = Host.ask(listOf(i)) { back(it[i] == true) } }
    class RequestMultiplePermissions : ActivityResultContract<Array<String>, Map<String, Boolean>>() { override fun go(i: Array<String>, back: (Map<String, Boolean>) -> Unit) = Host.ask(i.toList(), back) }
    class PickVisualMedia : ActivityResultContract<PickVisualMediaRequest, Uri?>() { interface VisualMediaType; object ImageOnly : VisualMediaType; object VideoOnly : VisualMediaType; object ImageAndVideo : VisualMediaType; override fun go(i: PickVisualMediaRequest, back: (Uri?) -> Unit) = Host.pick(if (i.mediaType == VideoOnly) "video" else if (i.mediaType == ImageOnly) "image" else "media", 1) { back(it.firstOrNull()) } }
    class PickMultipleVisualMedia(private val n: Int = 20) : ActivityResultContract<PickVisualMediaRequest, List<Uri>>() { override fun go(i: PickVisualMediaRequest, back: (List<Uri>) -> Unit) = Host.pick("image", n, back) }
    class OpenDocument : ActivityResultContract<Array<String>, Uri?>() { override fun go(i: Array<String>, back: (Uri?) -> Unit) = Host.pick("file:" + i.joinToString(","), 1) { back(it.firstOrNull()) } }
    class GetContent : ActivityResultContract<String, Uri?>() { override fun go(i: String, back: (Uri?) -> Unit) = Host.pick("file:$i", 1) { back(it.firstOrNull()) } }
    class StartActivityForResult : ActivityResultContract<android.content.Intent, ActivityResult>() { override fun go(i: android.content.Intent, back: (ActivityResult) -> Unit) { val n = i.component?.className; if (n != null) android.app.Stage.push(n, i) { c, d -> back(ActivityResult(c, d)) } else { android.compat.Doors.open(android.app.Application.current, i); back(ActivityResult(0, null)) } } }
    class StartIntentSenderForResult : ActivityResultContract<IntentSenderRequest, ActivityResult>() { override fun go(i: IntentSenderRequest, back: (ActivityResult) -> Unit) { i.s.p.send(); back(ActivityResult(0, null)) } }
}
