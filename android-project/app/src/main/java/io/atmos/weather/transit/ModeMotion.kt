package io.atmos.weather.transit

import android.app.Activity
import android.app.ActivityOptions
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Build
import io.atmos.weather.R
import io.atmos.weather.ui.TouchOrigin

/** The two full-screen modes live in tasks of their own (they become floating windows), so the system moves them: out of what was tapped, and small again when they close. */
internal object ModeMotion {
    private tailrec fun activity(c: Context?): Activity? = when (c) { is Activity -> c; is ContextWrapper -> activity(c.baseContext); else -> null }
    fun open(ctx: Context, intent: Intent) {
        val from = activity(ctx)?.window?.decorView; val box = TouchOrigin.recentBox()
        val options = runCatching { if (from == null || box == null || box.width < 1f || box.height < 1f) null else { val at = IntArray(2); from.getLocationOnScreen(at); ActivityOptions.makeClipRevealAnimation(from, box.left.toInt() - at[0], box.top.toInt() - at[1], box.width.toInt(), box.height.toInt()).toBundle() } }.getOrNull()
        ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), options)
    }
    @Suppress("DEPRECATION") fun closing(a: Activity) { runCatching { if (Build.VERSION.SDK_INT >= 34) a.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE, R.anim.thinn_mode_rest, R.anim.thinn_mode_close) else a.overridePendingTransition(R.anim.thinn_mode_rest, R.anim.thinn_mode_close) } }
}
