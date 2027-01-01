package io.atmos.weather.voice
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.ui.AppText as Text

/** What one can ask Siri for, in her own voice. */
@Composable internal fun SiriCard() {
    val p = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("用 Siri 聽天氣", color = p.onSurface, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text("對 iPhone 說，由 Siri 的聲音回答：", color = p.onSurfaceVariant, fontSize = 15.sp, lineHeight = 21.sp)
        for (s in listOf("「天氣夥伴今天天氣」", "「天氣夥伴會下雨嗎」", "「天氣夥伴要帶什麼」", "「天氣夥伴空氣品質」", "「天氣夥伴有沒有警報」", "「天氣夥伴最近地震」")) Text(s, color = p.primary, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
        Text("App 自己的播報（鬧鐘、駕車、地震速報）用下面的系統語音：Apple 沒有把 Siri 的聲音開放給其他 App。地震速報不經過 Siri，才不會慢。", color = p.onSurfaceVariant, fontSize = 14.sp, lineHeight = 20.sp)
    }
}
