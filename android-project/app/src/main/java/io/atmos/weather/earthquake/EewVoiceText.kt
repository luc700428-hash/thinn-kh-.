package io.atmos.weather.earthquake

import io.atmos.weather.ui.locale

import io.atmos.weather.ui.I18n
import java.util.Locale

/**
 * The spoken earthquake warning in the phone's language. Chinese keeps the full Mandarin narration
 * ([SeismicSpeech.warning]); every other language gets a short, fixed sentence set a speech engine
 * reads well: magnitude, the expected intensity where the phone is, when the shaking arrives, and
 * what to do. Place names are left out: they come in the source's own script, which another
 * language's voice cannot read.
 */
object EewVoiceText {
    /** True when the warning is spoken by the Mandarin path. */
    fun mandarin(lang: I18n.Lang): Boolean = lang == I18n.Lang.ZH_TW || lang == I18n.Lang.ZH_CN || lang == I18n.Lang.SYSTEM

    fun locale(lang: I18n.Lang): Locale = when (lang) {
        I18n.Lang.ID -> Locale.forLanguageTag("id-ID")
        I18n.Lang.MS -> Locale.forLanguageTag("ms-MY")
        else -> lang.locale
    }

    private class Words(val title: String, val magnitude: String, val here: String, val inSeconds: String, val arrived: String,
                        val act: String, val quake: String, val now: String, val weak: String, val strong: String, val decimal: Char = '.')

    private fun words(lang: I18n.Lang): Words = when (lang) {
        // Hong Kong: written Chinese read by the Cantonese voice, in the Observatory's wording.
        I18n.Lang.ZH_HK -> Words("地震預警。", "黎克特制%s級。", "此處預計震度%s級。", "大約%d秒後搖晃到達。", "搖晃可能已經到達。",
            "伏下、掩護、穩住。", "地震！", "搖晃到達，穩住！", "弱", "強")
        I18n.Lang.JA -> Words("緊急地震速報。", "マグニチュード%s。", "この付近の予想震度は%s。", "あと約%d秒で揺れが来ます。", "揺れが来ている可能性があります。",
            "身を守ってください。", "地震です！", "揺れが来ます。身を守ってください！", "弱", "強")
        I18n.Lang.KO -> Words("지진 조기경보.", "규모 %s.", "이곳 예상 진도 %s.", "약 %d초 후 흔들림이 도착합니다.", "흔들림이 이미 도착했을 수 있습니다.",
            "엎드리고, 머리를 보호하고, 붙잡으세요.", "지진입니다!", "흔들림이 도착합니다. 몸을 보호하세요!", "약", "강")
        I18n.Lang.VI -> Words("Cảnh báo sớm động đất.", "Độ lớn %s.", "Cường độ dự kiến tại đây %s.", "Rung lắc sẽ đến sau khoảng %d giây.", "Rung lắc có thể đã đến.",
            "Cúi xuống, che chắn và bám chặt.", "Động đất!", "Rung lắc đang đến, hãy bám chặt!", "yếu", "mạnh", ',')
        I18n.Lang.MS -> Words("Amaran awal gempa bumi.", "Magnitud %s.", "Anggaran keamatan di sini %s.", "Gegaran dijangka tiba dalam kira-kira %d saat.", "Gegaran mungkin sudah tiba.",
            "Tunduk, berlindung dan berpaut.", "Gempa bumi!", "Gegaran tiba, berpaut!", "lemah", "kuat")
        I18n.Lang.ID -> Words("Peringatan dini gempa bumi.", "Magnitudo %s.", "Perkiraan intensitas di sini %s.", "Guncangan tiba sekitar %d detik lagi.", "Guncangan mungkin sudah tiba.",
            "Merunduk, berlindung, dan berpegangan.", "Gempa bumi!", "Guncangan tiba, berpegangan!", "lemah", "kuat", ',')
        I18n.Lang.TH -> Words("เตือนภัยแผ่นดินไหวล่วงหน้า", "ขนาด %s", "ความรุนแรงที่คาดการณ์ ณ ที่นี่ %s", "แรงสั่นจะมาถึงในอีกประมาณ %d วินาที", "แรงสั่นอาจมาถึงแล้ว",
            "หมอบลง ป้องกันศีรษะ และจับยึดไว้", "แผ่นดินไหว!", "แรงสั่นมาถึงแล้ว จับยึดไว้!", "อ่อน", "แรง")
        I18n.Lang.FR -> Words("Alerte sismique précoce.", "Magnitude %s.", "Intensité prévue ici : %s.", "Secousses dans environ %d secondes.", "Les secousses sont peut-être déjà là.",
            "Baissez-vous, abritez-vous, tenez bon.", "Séisme !", "Secousses maintenant, tenez bon !", "faible", "fort", ',')
        I18n.Lang.DE -> Words("Erdbebenfrühwarnung.", "Magnitude %s.", "Erwartete Intensität hier: %s.", "Erschütterungen in etwa %d Sekunden.", "Die Erschütterungen könnten schon da sein.",
            "Ducken, schützen, festhalten.", "Erdbeben!", "Erschütterungen jetzt, festhalten!", "schwach", "stark", ',')
        I18n.Lang.ES -> Words("Alerta temprana de sismo.", "Magnitud %s.", "Intensidad prevista aquí: %s.", "El sismo llegará en unos %d segundos.", "El sismo puede haber llegado ya.",
            "Agáchate, cúbrete y sujétate.", "¡Sismo!", "¡Llega el sismo, sujétate!", "débil", "fuerte", ',')
        I18n.Lang.PT -> Words("Alerta antecipado de sismo.", "Magnitude %s.", "Intensidade prevista aqui: %s.", "O tremor chega em cerca de %d segundos.", "O tremor pode já ter chegado.",
            "Abaixe-se, proteja-se e segure-se.", "Sismo!", "O tremor chegou, segure-se!", "fraca", "forte", ',')
        else -> Words("Earthquake early warning.", "Magnitude %s.", "Expected intensity here: %s.", "Shaking in about %d seconds.", "Shaking may already have arrived.",
            "Drop, cover, and hold on.", "Earthquake!", "Shaking now, hold on!", "lower", "upper")
    }

    /** 5弱 / 5− → "5 lower" (or the language's word); plain grades stay digits. */
    fun grade(lang: I18n.Lang, value: String): String {
        val w = words(lang)
        val g = value.replace("級以上", "").removeSuffix("級").trim()
        val digit = g.takeWhile { it.isDigit() }.ifEmpty { return g }
        val tail = g.drop(digit.length)
        val strong = tail.startsWith("強") || tail.startsWith("+")
        val weak = tail.startsWith("弱") || tail.startsWith("-") || tail.startsWith("−")
        return when {
            lang == I18n.Lang.JA || lang == I18n.Lang.ZH_HK -> digit + (if (strong) "強" else if (weak) "弱" else "")
            strong -> "$digit ${w.strong}"
            weak -> "$digit ${w.weak}"
            else -> digit
        }
    }

    /**
     * The warning sentence. [secondsLeft] is null when the arrival is unknown, 0 or less once it
     * may have arrived. Under 20 seconds only the essentials are said.
     */
    fun warning(lang: I18n.Lang, magnitude: Double?, localGrade: String?, secondsLeft: Int?): String {
        val w = words(lang)
        val g = localGrade?.takeIf { it.isNotBlank() && it != "—" }?.let { grade(lang, it) }
        val sep = if (lang == I18n.Lang.JA || lang == I18n.Lang.ZH_HK || lang == I18n.Lang.TH) "" else " "
        if (secondsLeft != null && secondsLeft in 1..20)
            return listOfNotNull(w.quake, g?.let { w.here.format(it) }, w.act).joinToString(if (lang == I18n.Lang.TH) " " else sep)
        val m = magnitude?.takeIf { it.isFinite() && it in 0.0..10.0 }?.let { String.format(Locale.US, "%.1f", it).replace('.', w.decimal) }
        return listOfNotNull(
            w.title,
            m?.let { w.magnitude.format(it) },
            g?.let { w.here.format(it) },
            secondsLeft?.let { if (it > 0) w.inSeconds.format(it) else w.arrived },
            w.act,
        ).joinToString(if (lang == I18n.Lang.TH) " " else sep)
    }

    /** A drill or replay: says plainly that it is practice, then the expected intensity and what to do. */
    fun practice(lang: I18n.Lang, localGrade: String?): String {
        val g = localGrade?.takeIf { it.isNotBlank() && it != "—" && it != "0" }
        if (mandarin(lang)) return "收到地震速報！這是本機模擬演練，並非真實地震。" +
            (g?.let { "這裡預估${it.replace("−", "弱").replace("+", "強")}級。" } ?: "") + "趴下、掩護、穩住！"
        val w = words(lang)
        val note = when (lang) {
            I18n.Lang.ZH_HK -> "這是演習，並非真實地震。"
            I18n.Lang.JA -> "これは訓練です。実際の地震ではありません。"
            I18n.Lang.KO -> "이것은 훈련입니다. 실제 지진이 아닙니다."
            I18n.Lang.VI -> "Đây là diễn tập, không phải động đất thật."
            I18n.Lang.MS -> "Ini latihan, bukan gempa bumi sebenar."
            I18n.Lang.ID -> "Ini latihan, bukan gempa sungguhan."
            I18n.Lang.TH -> "นี่คือการซ้อม ไม่ใช่แผ่นดินไหวจริง"
            I18n.Lang.FR -> "Ceci est un exercice, pas un vrai séisme."
            I18n.Lang.DE -> "Dies ist eine Übung, kein echtes Erdbeben."
            I18n.Lang.ES -> "Esto es un simulacro, no un sismo real."
            I18n.Lang.PT -> "Isto é um simulado, não um sismo real."
            else -> "This is a drill, not a real earthquake."
        }
        val sep = if (lang == I18n.Lang.JA || lang == I18n.Lang.ZH_HK || lang == I18n.Lang.TH) "" else " "
        return listOfNotNull(w.title, note, g?.let { w.here.format(grade(lang, it)) }, w.act).joinToString(if (lang == I18n.Lang.TH) " " else sep)
    }

    /** Said when the countdown reaches zero. */
    fun arrivedNow(lang: I18n.Lang): String = if (mandarin(lang)) "搖晃抵達，穩住！" else words(lang).now
}
