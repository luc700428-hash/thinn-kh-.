@file:Suppress("ALL")
package com.google.android.play.core.appupdate
import com.google.android.gms.tasks.Task
class AppUpdateOptions { class Builder { fun setAllowAssetPackDeletion(b: Boolean) = this; fun build() = AppUpdateOptions() }; companion object { fun newBuilder(t: Int) = Builder() } }
class AppUpdateInfo(private val newer: Int) { fun updateAvailability() = if (newer > 0) 2 else 1; fun availableVersionCode() = newer; fun installStatus() = 0; fun totalBytesToDownload() = 0L; fun bytesDownloaded() = 0L; fun isUpdateTypeAllowed(o: AppUpdateOptions) = true }
/** The App Store says whether a newer version is out, and its own page installs it. */
class AppUpdateManager { val appUpdateInfo: Task<AppUpdateInfo> get() = Task(AppUpdateInfo(android.compat.Host.storeVersion()), null); fun registerListener(l: com.google.android.play.core.install.InstallStateUpdatedListener) {}; fun unregisterListener(l: com.google.android.play.core.install.InstallStateUpdatedListener) {}; fun startUpdateFlowForResult(i: AppUpdateInfo, l: androidx.activity.result.ActivityResultLauncher<androidx.activity.result.IntentSenderRequest>, o: AppUpdateOptions): Boolean { android.compat.Host.openStore(); return true }; fun completeUpdate(): Task<Unit> { android.compat.Host.openStore(); return Task(Unit, null) } }
class AppUpdateManagerFactory { companion object { fun create(c: android.content.Context) = AppUpdateManager() } }
