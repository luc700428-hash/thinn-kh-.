@file:Suppress("ALL")
package androidx.compose.ui.window
interface DialogWindowProvider { val window: android.view.Window }
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
fun DialogProperties(dismissOnBackPress: Boolean = true, dismissOnClickOutside: Boolean = true, usePlatformDefaultWidth: Boolean = true, decorFitsSystemWindows: Boolean) = DialogProperties(dismissOnBackPress = dismissOnBackPress, dismissOnClickOutside = dismissOnClickOutside, usePlatformDefaultWidth = usePlatformDefaultWidth, usePlatformInsets = decorFitsSystemWindows, useSoftwareKeyboardInset = decorFitsSystemWindows, scrimColor = if (usePlatformDefaultWidth) androidx.compose.ui.graphics.Color.Black.copy(alpha = .6f) else androidx.compose.ui.graphics.Color.Transparent)
