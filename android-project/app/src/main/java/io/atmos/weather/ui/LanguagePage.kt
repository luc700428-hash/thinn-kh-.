package io.atmos.weather.ui

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text as RawText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.ui.AppText as Text

/**
 * 語言 · Language: every language listed in its own name (so it can be found whatever the screen
 * shows now). Choosing one redraws the app, widgets and notifications in it.
 */
@Composable
fun LanguagePage(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val p = MaterialTheme.colorScheme
    var chosen by remember { mutableStateOf(I18n.chosen(ctx)) }
    Column(Modifier.fillMaxSize().background(p.background).statusBarsPadding().navigationBarsPadding()) {
        IOSSettingsHeader("語言 · Language", onBack)
        Column(Modifier.fillMaxSize().appleBouncingScroll().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            IOSV25SettingsGroup {
                I18n.Lang.entries.forEachIndexed { i, lang ->
                    if (i > 0) GlassDivider()
                    Row(Modifier.fillMaxWidth().clickable(onClickLabel = lang.label) {
                        chosen = lang
                        I18n.set(ctx, lang)
                        io.atmos.weather.widgets.WidgetSync.refreshCached(ctx)
                        // Notification channel names in system settings follow the language too.
                        runCatching { io.atmos.weather.notifications.ThinnNotificationChannels.ensure(ctx) }
                        (ctx as? Activity)?.recreate()
                    }.padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            // Each language is named in itself; never translated.
                            RawText(if (lang == I18n.Lang.SYSTEM) "跟隨系統 · System" else lang.label, color = p.onSurface, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                            if (lang == I18n.Lang.SYSTEM) RawText(I18n.fromSystem().label, color = p.onSurfaceVariant, fontSize = 14.sp)
                        }
                        if (chosen == lang) Icon(Icons.Rounded.Check, null, tint = p.primary)
                    }
                }
            }
            Text("翻譯以各地正式用語撰寫；若有不通順之處，歡迎回報。氣象署等官方原文（例如警特報內容）會保留原文顯示。", color = p.onSurfaceVariant, fontSize = 14.sp)
        }
    }
}
