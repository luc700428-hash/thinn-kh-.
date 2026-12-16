package io.atmos.weather

import android.content.Context
import android.provider.Settings

/**
 * Android's "animations off" (animator duration scale 0) for render tests that only look at the
 * settled page. Compose then shows endless ripples, sheens and breathing at their resting frame
 * instead of computing frames without end, which made single render tests take minutes and ran
 * the 768 MB CI test JVM out of memory.
 */
fun stillAnimations(context: Context) {
    Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
}
