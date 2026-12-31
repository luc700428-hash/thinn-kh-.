package android.compat
import androidx.compose.runtime.*
/** A page asked for from outside the window: a tapped widget link, a shortcut, the tests. */
object Go { var page by mutableStateOf<String?>(null) }
