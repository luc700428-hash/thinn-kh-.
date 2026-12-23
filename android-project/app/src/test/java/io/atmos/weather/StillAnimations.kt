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

/**
 * Pictures that never rest (falling rain, seismic waves) ask for the next frame for ever, and Robolectric
 * then hands them one at once and moves its clock along: idleFor() has no end but chance. With frames that
 * come every 16 ms of its clock, as on a phone, it ends when its time is over.
 */
fun steadyFrames() {
    org.robolectric.shadows.ShadowChoreographer.setPaused(true)
    org.robolectric.shadows.ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(16))
}
