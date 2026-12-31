@file:Suppress("ALL")
package com.google.android.play.core.install
class InstallState { fun installStatus() = 0; fun totalBytesToDownload() = 0L; fun bytesDownloaded() = 0L; fun installErrorCode() = 0 }
fun interface InstallStateUpdatedListener { fun onStateUpdate(s: InstallState) }
