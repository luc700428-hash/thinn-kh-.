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
        // Null while the app object is still being attached; its own context does then.
        val app=ctx.applicationContext?:ctx
        val previous=Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread,error ->
            // r118: a crash used to leave only Android's one-word record ("crash") when saving the
            // details itself failed, e.g. when the phone was out of memory. Now any failure while
            // saving falls back to a short record (the error and its first lines), so there is
            // always something to copy from 設定 › 診斷.
            val now=System.currentTimeMillis()
            // First into Android's own record of this exit: it needs no storage and no memory of ours.
            phase(app,"crash "+error.javaClass.simpleName+" "+(error.stackTrace.firstOrNull{it.className.startsWith("io.atmos")||it.fileName=="SourceFile"}?:error.stackTrace.firstOrNull())+" "+error.message.orEmpty())
            // Then into a plain file, which does not depend on the settings files being readable.
            try {java.io.File(app.filesDir,CRASH_FILE).writeText(redact(buildLabel()+"\n執行緒：${thread.name} · 時間：${java.time.Instant.ofEpochMilli(now)}\n"+Log.getStackTraceString(error)))} catch(_:Throwable) {}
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
    private const val CRASH_FILE="last_crash.txt"
    /**
     * A few words on how far the app has come, kept by Android itself and handed back with the record of
     * how the process ended (at most 128 bytes): a freeze or a crash that leaves nothing else says at
     * least where it happened. 2026-12-23: two such records said only "crash".
     */
    fun phase(ctx:Context,text:String) {
        try {
            val bytes=("${BuildConfig.VERSION_NAME} $text").toByteArray(Charsets.UTF_8)
            (ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.setProcessStateSummary(if(bytes.size>128)bytes.copyOf(128) else bytes)
        } catch(_:Throwable) {}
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
                    "${latest.description.orEmpty()}\n時間：${java.time.Instant.ofEpochMilli(latest.timestamp)}"+
                    details(ctx,latest)))
            editor.apply()
        } catch(_:RuntimeException) { }
    }
    private fun details(ctx:Context,exit:ApplicationExitInfo):String=buildString {
        runCatching{exit.processStateSummary?.toString(Charsets.UTF_8)}.getOrNull()?.takeIf{it.isNotBlank()}?.let{append("\n進行到：").append(it)}
        if(exit.reason==ApplicationExitInfo.REASON_ANR)append("\n").append(mainThread(exit))
        if(exit.reason==ApplicationExitInfo.REASON_CRASH)runCatching {
            val file=java.io.File(ctx.filesDir,CRASH_FILE)
            if(file.exists()&&kotlin.math.abs(file.lastModified()-exit.timestamp)<60_000L)append("\n").append(file.readText())
        }
    }
    /** The last few freezes and crashes Android still remembers, each with the place it stood still. Reads files: call it away from the main thread. */
    fun history(ctx:Context,most:Int=4):String=runCatching {
        val manager=ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        manager.getHistoricalProcessExitReasons(ctx.packageName,0,24)
            .filter{it.processName==ctx.packageName&&it.reason in setOf(ApplicationExitInfo.REASON_ANR,ApplicationExitInfo.REASON_CRASH,ApplicationExitInfo.REASON_CRASH_NATIVE)}
            .take(most).joinToString("\n\n"){"${java.time.Instant.ofEpochMilli(it.timestamp)} · 原因 ${it.reason} · ${it.description.orEmpty()} · pss ${it.pss/1024} MB"+redact(details(ctx,it))}
    }.getOrDefault("")
    /** What Android itself noted about the freeze: the main thread, with the native calls the app cannot see, and whoever held the lock. */
    private fun mainThread(exit:ApplicationExitInfo):String=runCatching {
        val blocks=exit.traceInputStream?.bufferedReader()?.use{r->
            val out=ArrayList<String>();val now=StringBuilder();var total=0
            for(line in r.lineSequence()) {
                if(line.startsWith("\"")) {if(now.isNotEmpty())out+=now.toString();now.setLength(0)}
                if(line.startsWith("\"")||now.isNotEmpty()) {if(line.isBlank()) {out+=now.toString();now.setLength(0)} else if(now.length<4200)now.append(line.take(170)).append('\n')}
                total+=line.length;if(total>3_000_000)break
            }
            if(now.isNotEmpty())out+=now.toString();out
        }.orEmpty()
        val main=blocks.firstOrNull{it.startsWith("\"main\"")}?:return@runCatching ""
        val holder=Regex("held by thread (\\d+)").find(main)?.groupValues?.get(1)
        listOfNotNull(main,holder?.let{h->blocks.firstOrNull{it.contains(" tid=$h ")}},blocks.firstOrNull{it.startsWith("\"RenderThread\"")}?.take(1500)).joinToString("\n")
    }.getOrDefault("")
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
