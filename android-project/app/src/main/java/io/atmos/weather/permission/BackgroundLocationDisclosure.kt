package io.atmos.weather.permission

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import io.atmos.weather.ui.AppText as Text
import io.atmos.weather.ui.tr
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Google Play's prominent disclosure for background location: shown in the app, right before
 * 「一律允許」 is asked for, saying what is collected, that it happens while the app is closed or
 * not in use, and what for. Nothing is asked unless 「同意並繼續」 is tapped.
 */
internal object BackgroundLocationDisclosure {
    const val TITLE = "在背景使用你的位置"
    const val BODY = "即使 App 已關閉或沒有在使用中，thinn-khì 也會收集你的位置資料，用來："
    val USES = listOf(
        "地震發生時，估算你所在位置的震度與地震波抵達秒數，即時發出地震速報",
        "依你目前所在的縣市，推送天氣與災害警報",
        "讓桌面小工具與通知顯示你所在地的天氣",
    )
    const val PRIVACY = "位置只用於上述功能，不會出售，也不會用於廣告。查詢天氣時，座標會傳給天氣資料來源。"
    const val NEXT = "接下來請在系統設定中選擇「一律允許」。你隨時可以在設定裡改回。"
    const val AGREE = "同意並繼續"
    const val DECLINE = "不用了"
}

@Composable
internal fun BackgroundLocationDisclosureDialog(onAgree: () -> Unit, onDecline: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDecline,
        title = { Text(BackgroundLocationDisclosure.TITLE, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(BackgroundLocationDisclosure.BODY, fontSize = 15.sp)
                BackgroundLocationDisclosure.USES.forEach { Text("• " + tr(it), fontSize = 15.sp) }
                Text(BackgroundLocationDisclosure.PRIVACY, fontSize = 14.sp)
                Text(BackgroundLocationDisclosure.NEXT, fontSize = 14.sp)
            }
        },
        confirmButton = { TextButton(onClick = onAgree) { Text(BackgroundLocationDisclosure.AGREE) } },
        dismissButton = { TextButton(onClick = onDecline) { Text(BackgroundLocationDisclosure.DECLINE) } },
    )
}
