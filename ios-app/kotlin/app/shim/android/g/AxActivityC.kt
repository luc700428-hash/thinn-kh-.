@file:Suppress("ALL")
package androidx.activity.compose

import androidx.activity.*
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

fun ComponentActivity.setContent(parent: Any? = null, content: @Composable () -> Unit) { this.content.value = content }
/** Android's back gesture is the swipe from the edge here: the same handler answers it, with its progress. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) { androidx.compose.ui.backhandler.BackHandler(enabled, onBack) }
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable fun PredictiveBackHandler(enabled: Boolean = true, onBack: suspend (Flow<BackEventCompat>) -> Unit) { androidx.compose.ui.backhandler.PredictiveBackHandler(enabled) { f -> onBack(f.map { BackEventCompat(it.touchX, it.touchY, it.progress, it.swipeEdge) }) } }
@Composable fun <I, O> rememberLauncherForActivityResult(contract: ActivityResultContract<I, O>, onResult: (O) -> Unit): ActivityResultLauncher<I> { val now = rememberUpdatedState(onResult); return remember(contract::class) { object : ActivityResultLauncher<I>() { override fun launch(i: I) = contract.go(i) { now.value(it) } } } }
val LocalActivity: ProvidableCompositionLocal<android.app.Activity?> = staticCompositionLocalOf { null }
@Composable fun ReportDrawn() {}
