package io.atmos.weather.update

import android.content.Context
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import io.atmos.weather.next.NextOtaState
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Software update in the Google Play build: the same page as before (check, download with progress,
 * install), with Google Play doing the download and the install. Play's flexible update downloads
 * in the background while the app stays usable; installing restarts the app into the new version.
 */
object PlayUpdates {
    var state by mutableStateOf<NextOtaState>(NextOtaState.Idle); private set
    /** The version Play offers ("26.0.410"), when there is one. */
    var offered by mutableStateOf<String?>(null); private set
    var totalBytes by mutableLongStateOf(0L); private set
    /** False when this copy was not installed by Play (Play then cannot update it in place). */
    var reachable by mutableStateOf(true); private set

    private var manager: AppUpdateManager? = null
    private var info: AppUpdateInfo? = null
    private val listener = InstallStateUpdatedListener { s ->
        when (s.installStatus()) {
            InstallStatus.PENDING -> state = NextOtaState.Downloading(0f, indeterminate = true)
            InstallStatus.DOWNLOADING -> {
                val total = s.totalBytesToDownload(); totalBytes = total
                state = NextOtaState.Downloading(if (total > 0) (s.bytesDownloaded().toFloat() / total).coerceIn(0f, 1f) else 0f, indeterminate = total <= 0)
            }
            InstallStatus.DOWNLOADED -> state = NextOtaState.ReadyToInstall
            InstallStatus.INSTALLING -> state = NextOtaState.Installing
            InstallStatus.FAILED -> state = NextOtaState.Failed("Google Play 下載失敗，請稍後再試。")
            InstallStatus.CANCELED -> state = offered?.let { NextOtaState.Available(it, emptyList()) } ?: NextOtaState.Idle
            else -> Unit
        }
    }

    private fun manager(ctx: Context): AppUpdateManager = manager ?: AppUpdateManagerFactory.create(ctx.applicationContext).also {
        it.registerListener(listener); manager = it
    }

    /** 26000410 → "26.0.410"; from 26.1 the patch has three digits: 26001000 → "26.1.000". */
    fun versionName(code: Int): String {
        val minor = (code / 1000) % 1000; val patch = code % 1000
        return "${code / 1_000_000}.$minor." + if (minor >= 1) patch.toString().padStart(3, '0') else patch.toString()
    }

    private suspend fun fetch(ctx: Context): AppUpdateInfo? = suspendCancellableCoroutine { c ->
        runCatching {
            manager(ctx).appUpdateInfo
                .addOnSuccessListener { if (c.isActive) c.resume(it) }
                .addOnFailureListener { if (c.isActive) c.resume(null) }
        }.onFailure { if (c.isActive) c.resume(null) }
    }

    /** Asks Play whether a newer version exists; the page and the background check both use it. */
    suspend fun check(ctx: Context): NextOtaState {
        state = NextOtaState.Checking
        val i = fetch(ctx)
        info = i
        reachable = i != null
        offered = i?.takeIf { it.updateAvailability() != UpdateAvailability.UPDATE_NOT_AVAILABLE && it.availableVersionCode() > 0 }
            ?.let { versionName(it.availableVersionCode()) }
        state = when {
            i == null -> NextOtaState.Failed("無法連線 Google Play。請確認已用 Play 商店安裝，並稍後再試。")
            i.installStatus() == InstallStatus.DOWNLOADED -> NextOtaState.ReadyToInstall
            i.installStatus() == InstallStatus.DOWNLOADING || i.installStatus() == InstallStatus.PENDING -> {
                val total = i.totalBytesToDownload(); totalBytes = total
                NextOtaState.Downloading(if (total > 0) (i.bytesDownloaded().toFloat() / total).coerceIn(0f, 1f) else 0f, indeterminate = total <= 0)
            }
            i.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE || i.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS ->
                NextOtaState.Available(offered ?: "", emptyList())
            else -> NextOtaState.UpToDate
        }
        return state
    }

    /** Version Play offers, for the background check (null when there is none or Play is unreachable). */
    suspend fun availableVersion(ctx: Context): String? {
        val i = fetch(ctx) ?: return null
        return i.takeIf { it.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE && it.availableVersionCode() > 0 }
            ?.let { versionName(it.availableVersionCode()) }
    }

    /** Shows Play's own confirmation, then downloads in the background with progress on this page. */
    fun download(ctx: Context, launcher: ActivityResultLauncher<IntentSenderRequest>): Boolean {
        val i = info ?: return false
        val options = AppUpdateOptions.newBuilder(AppUpdateType.FLEXIBLE).build()
        if (!i.isUpdateTypeAllowed(options)) return false
        return runCatching { manager(ctx).startUpdateFlowForResult(i, launcher, options) }.getOrDefault(false)
    }

    /** The person cancelled Play's confirmation. */
    fun declined() { state = offered?.let { NextOtaState.Available(it, emptyList()) } ?: NextOtaState.Idle }

    /** Installs the downloaded version; Play restarts the app into it. */
    fun install(ctx: Context) {
        state = NextOtaState.Installing
        runCatching { manager(ctx).completeUpdate() }.onFailure { state = NextOtaState.Failed("無法安裝，請到 Google Play 更新。") }
    }
}
