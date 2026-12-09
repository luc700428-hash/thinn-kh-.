package io.atmos.weather.lifestyle

/** Preferences influence clothing only; they never change meteorological facts. */
enum class TemperatureComfort(val label: String, val adjustmentC: Double) {
    FEELS_COLD("怕冷", -3.0), BALANCED("一般", 0.0), FEELS_HOT("怕熱", 3.0),
    /** Both ways: cool days feel colder and warm days feel hotter (common, and now a real choice). */
    BOTH("怕冷也怕熱", 3.0);
    /** How many degrees warmer (+) or colder (−) this person feels at [feelsC]. */
    fun adjust(feelsC: Double): Double = when (this) {
        BOTH -> if (feelsC < 23.0) -3.0 else 3.0
        else -> adjustmentC
    }
    val coldSensitive get() = this == FEELS_COLD || this == BOTH
    val heatSensitive get() = this == FEELS_HOT || this == BOTH
}

enum class ClothingStyle(val label: String) {
    CASUAL("日常休閒"), OFFICE("通勤正式"), SPORT("運動機能")
}

data class LifestylePreferences(
    val comfort: TemperatureComfort = TemperatureComfort.BALANCED,
    val style: ClothingStyle = ClothingStyle.CASUAL,
    /** When any upcoming 6h rain probability meets this level, suggest taking rain protection. */
    val umbrellaThresholdPct: Int = 31,
    /** Learned from 偏冷 / 剛好 / 偏熱 taps on the home page, at most ±2 °C (see ComfortCalibration). */
    val calibrationC: Double = 0.0,
    /** Sweats easily: quick-dry fabrics on warm days. */
    val sweaty: Boolean = false,
    /** Sensitive to sun: sun protection earlier. */
    val sunSensitive: Boolean = false,
    /** Feels the wind: a windproof layer sooner. */
    val windSensitive: Boolean = false,
) {
    init { require(umbrellaThresholdPct in 20..90) { "雨具提醒門檻須介於 20% 至 90%" } }
}
