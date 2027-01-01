package io.atmos.weather.earthquake
import android.compat.Host
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.permission.PermissionGuide
import io.atmos.weather.ui.AppText as Text

/** 速報能不能跳出來, for an iPhone: what decides it there, each with its present state and the way to change it. */
@Composable internal fun PhoneReadiness() {
    val ctx = LocalContext.current; val p = MaterialTheme.colorScheme; var look by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(1500); look++ } }
    val live by ExpTechSeismicService.live.collectAsState(); val feed = SeismicFeedHealth.eew(live.enabled, live.eewStatus)
    val may = remember(look) { PermissionGuide.canNotify(ctx) }; val always = remember(look) { PermissionGuide.hasBackgroundLocation(ctx) }; val fetch = remember(look) { Host.mayWorkBehind }; val isle = remember(look) { Host.liveActivities }
    @Composable fun Line(label: String, value: String, good: Boolean, last: Boolean = false, tap: (() -> Unit)? = { Host.openSettings() }) {
        Row(Modifier.fillMaxWidth().then(if (tap != null) Modifier.clickable(onClick = tap) else Modifier).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(label, color = p.onSurface, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium, modifier = Modifier.fillMaxWidth())
                Text(value, color = if (good) seismicHealthyInk else seismicCautionInk, fontSize = 14.sp, lineHeight = 21.sp, modifier = Modifier.fillMaxWidth())
            }
            if (tap != null) Icon(Icons.Rounded.ChevronRight, null, tint = p.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
        if (!last) io.atmos.weather.ui.GlassDivider(color = p.outlineVariant)
    }
    Line("速報連線", SeismicFeedHealth.eewLabel(feed), feed == SeismicFeedState.LIVE, tap = null)
    Line("系統通知", if (may) "已允許" else "尚未允許", may)
    Line("位置：一律允許", if (always) "已允許，App 在背景時也會繼續接收速報" else "尚未允許，離開 App 後就收不到速報", always)
    Line("背景 App 重新整理", if (fetch) "已開啟" else "已關閉，下雨與特報會晚很久才知道", fetch)
    Line("動態島與即時動態", if (isle) "已允許" else "尚未允許", isle)
    Line("專注模式", "要在專注模式也收到，請在專注模式設定裡允許 thinn-khì 的通知", true, last = true)
    Text("App 要在執行中（開著或在背景）才收得到速報。從多工畫面往上滑掉後就會停止接收，請保留它，並以政府的災防告警為主。", color = p.onSurfaceVariant, fontSize = 14.sp, lineHeight = 21.sp, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
    Spacer(Modifier.height(14.dp)); var planned by remember { mutableStateOf(false) }
    LaunchedEffect(planned) { if (planned) { kotlinx.coroutines.delay(6000); planned = false } }
    io.atmos.weather.ui.GlassButton(onClick = { planned = SeismicCriticalTest.schedule(ctx) }, enabled = !planned, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(if (planned) "已安排，可先鎖定螢幕" else "5 秒後測試緊急警報", fontSize = 15.sp, lineHeight = 22.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
    }
}
/** What is still missing here for a warning to reach its person, most important first. */
internal fun phoneMissing(ctx: android.content.Context): List<String> = buildList { if (!PermissionGuide.canNotify(ctx)) add("系統通知"); if (!PermissionGuide.hasBackgroundLocation(ctx)) add("位置：一律允許") }
