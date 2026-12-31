@file:Suppress("ALL")
package androidx.compose.ui.platform
import androidx.compose.runtime.staticCompositionLocalOf
val LocalContext = staticCompositionLocalOf<android.content.Context> { android.app.Application.current }
val LocalView = staticCompositionLocalOf<android.view.View> { android.view.View(android.app.Application.current) }
val LocalConfiguration = androidx.compose.runtime.compositionLocalOf<android.content.res.Configuration> { android.compat.Host.configuration() }
val LocalResources = staticCompositionLocalOf { android.content.res.Resources.getSystem() }
