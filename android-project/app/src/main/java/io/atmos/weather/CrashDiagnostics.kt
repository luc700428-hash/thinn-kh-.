package io.atmos.weather

import android.content.Context
import android.util.Log
import android.app.ActivityManager
import android.app.ApplicationExitInfo

/** Local-only crash diagnostics, including system-recorded native process exits. */
object CrashDiagnostics {
    private var installed=false
    fun install(ctx:Context) {
        if(installed) return
        installed=true
        val app=ctx.applicationContext
        val previous=Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread,error ->
            // r118: a crash used to leave only Android's one-word record ("crash") when saving the
            // details itself failed, e.g. when the phone was out of memory. Now any failure while
            // saving falls back to a short record (the error and its first lines), so there is
            // always something to copy from 設定 › 診斷.
            val now=System.currentTimeMillis()
            fun save(text:String)=app.getSharedPreferences("thinn_crash_diagnostics",Context.MODE_PRIVATE).edit()
                .putString("last_java_crash",text).putLong("last_java_crash_at",now).commit()
            try {
                save(redact(buildLabel()+"\n執行緒：${thread.name} · 時間：${java.time.Instant.ofEpochMilli(now)}\n"+Log.getStackTraceString(error)))
            } catch (_:Throwable) {
                try { save(redact(buildLabel()+"\n"+error+"\n"+error.stackTrace.take(12).joinToString("\n") { "\tat $it" })) } catch (_:Throwable) { }
            }
            if(previous!=null) previous.uncaughtException(thread,error)
            else android.os.Process.killProcess(android.os.Process.myPid())
        }
    }
    private fun buildLabel()="thinn-khì ${BuildConfig.VERSION_NAME} · ${BuildConfig.THINN_BUILD_SHA.take(12)}"
    private fun redact(value:String)=value.take(9000)
        .replace(Regex("CWA-[0-9A-Fa-f-]{20,}"),"[REDACTED_CWA_KEY]")
        .replace(Regex("(?i)(authorization|api[_-]?key|token)=[^\\s&]+"),"$1=[REDACTED]")

    fun collectPreviousExit(ctx:Context) {
        try {
            val prefs=ctx.getSharedPreferences("thinn_crash_diagnostics",Context.MODE_PRIVATE)
            // Before r91 every memory close was kept as a problem; those old entries are dropped.
            if(prefs.getString("last_process_exit",null)?.contains("Android 系統紀錄：系統記憶體不足")==true)
                prefs.edit().remove("last_process_exit").remove("last_process_exit_at").apply()
            val checked=prefs.getLong("checked_exit_at",0L)
            val manager=ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val exits=manager.getHistoricalProcessExitReasons(ctx.packageName,0,8)
            val latest=exits.filter {it.processName==ctx.packageName && it.timestamp>checked}.maxByOrNull {it.timestamp} ?: return
            // Android closing the app to free memory while it sat in the background is normal and harmless
            // (it reopens where it was), so only a close while it was on screen is worth reporting.
            val onScreen=latest.importance<=ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE
            val reason=when(latest.reason) {
                ApplicationExitInfo.REASON_CRASH -> "Java／Kotlin 異常"
                ApplicationExitInfo.REASON_CRASH_NATIVE -> "原生程式異常"
                ApplicationExitInfo.REASON_ANR -> "應用程式無回應"
                ApplicationExitInfo.REASON_LOW_MEMORY -> if(onScreen) "手機記憶體不足，Android 暫時關閉了 App（不是當機）" else null
                else -> null
            }
            val editor=prefs.edit().putLong("checked_exit_at",latest.timestamp)
            if(reason!=null) editor.putLong("last_process_exit_at",latest.timestamp)
                .putString("last_process_exit",redact("Android 系統紀錄：$reason\n"+
                    "${latest.description.orEmpty()}\n時間：${java.time.Instant.ofEpochMilli(latest.timestamp)}"))
            editor.apply()
        } catch(_:RuntimeException) { }
    }
    fun graphicsFailure(ctx:Context,stage:String,error:RuntimeException) {
        Log.w("ThinnBackdrop","Glass rendering fallback: $stage",error)
        ctx.getSharedPreferences("thinn_crash_diagnostics",Context.MODE_PRIVATE).edit()
            .putString("last_graphics_failure",redact(buildLabel()+"\n$stage\n"+Log.getStackTraceString(error)))
            .putLong("last_graphics_failure_at",System.currentTimeMillis()).apply()
    }
    fun graphics(ctx:Context):String?=ctx.getSharedPreferences("thinn_crash_diagnostics",Context.MODE_PRIVATE)
        .getString("last_graphics_failure",null)
    fun last(ctx:Context):String? {
        val prefs=ctx.getSharedPreferences("thinn_crash_diagnostics",Context.MODE_PRIVATE)
        val saved=prefs.getString("last_java_crash",null)
        val exit=prefs.getString("last_process_exit",null)
        val javaAt=prefs.getLong("last_java_crash_at",0L)
        val delta=prefs.getLong("last_process_exit_at",0L)-javaAt
        if(saved!=null && delta<=10_000L) return saved
        if(exit==null) return saved
        // r118: Android's record alone says only "crash"; the last error the app itself saved is added
        // under it, with its time, so the copy always carries an error and where it happened.
        return if(saved==null) exit else exit+"\n\n較早一次 App 自己記下的錯誤（${java.time.Instant.ofEpochMilli(javaAt)}）：\n"+saved
    }
}
