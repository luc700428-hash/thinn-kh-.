package io.atmos.weather.haptics

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * Every Compose haptic in the app (picker wheels, reordering, long presses, slide to stop…) goes
 * through [HapticEngine] instead of the system's light default, so 觸覺強度 and 超強震動 apply to
 * all of them: crisp full-scale clicks and heavy thuds, tuned like the iPhone Taptic Engine and
 * X-axis linear motors.
 */
class AppHapticFeedback(context: Context) : HapticFeedback {
    private val engine = HapticEngine(context)
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
        engine.reload()
        val event = when (hapticFeedbackType) {
            HapticFeedbackType.TextHandleMove, HapticFeedbackType.SegmentTick, HapticFeedbackType.SegmentFrequentTick -> HapticEngine.Event.DRAG
            HapticFeedbackType.LongPress, HapticFeedbackType.GestureThresholdActivate, HapticFeedbackType.Confirm,
            HapticFeedbackType.GestureEnd, HapticFeedbackType.ToggleOn -> HapticEngine.Event.RELEASE
            HapticFeedbackType.Reject -> HapticEngine.Event.ALERT
            else -> HapticEngine.Event.TAP
        }
        engine.play(event)
    }
}

@Composable
fun ProvideAppHaptics(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val feedback = remember { AppHapticFeedback(ctx) }
    CompositionLocalProvider(LocalHapticFeedback provides feedback, content = content)
}
