@file:Suppress("ALL")
package com.google.android.play.core.install.model
class AppUpdateType { companion object { const val FLEXIBLE = 0; const val IMMEDIATE = 1 } }
class InstallStatus { companion object { const val UNKNOWN = 0; const val PENDING = 1; const val DOWNLOADING = 2; const val INSTALLING = 3; const val INSTALLED = 4; const val FAILED = 5; const val CANCELED = 6; const val DOWNLOADED = 11 } }
class UpdateAvailability { companion object { const val UNKNOWN = 0; const val UPDATE_NOT_AVAILABLE = 1; const val UPDATE_AVAILABLE = 2; const val DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS = 3 } }
