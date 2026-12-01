package io.atmos.weather.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp

/**
 * A label with controls after it (time chips, buttons, a switch). Side by side when both fit;
 * when the controls would leave the label too narrow — longer words in other languages, large
 * text, a narrow phone or a folded cover screen — the controls move under the label instead of
 * squeezing it into one letter per line.
 */
@Composable
fun TextBesideTrailing(modifier: Modifier = Modifier, text: @Composable () -> Unit, trailing: @Composable () -> Unit) {
    Layout(contents = listOf(text, trailing), modifier = modifier) { (texts, controls), constraints ->
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else 4000
        val gap = 10.dp.roundToPx()
        val loose = Constraints(maxWidth = width)
        val controlPlaces = controls.map { it.measure(loose) }
        val controlW = controlPlaces.maxOfOrNull { it.width } ?: 0
        val controlH = controlPlaces.sumOf { it.height }
        val minText = maxOf(120.dp.roundToPx(), (width * .42f).toInt())
        val side = controlW == 0 || width - controlW - gap >= minText
        if (side) {
            val textW = (width - (if (controlW > 0) controlW + gap else 0)).coerceAtLeast(0)
            val textPlaces = texts.map { it.measure(Constraints(maxWidth = textW)) }
            val textH = textPlaces.sumOf { it.height }
            val h = maxOf(textH, controlH).coerceAtLeast(constraints.minHeight)
            layout(width, h) {
                var y = (h - textH) / 2
                textPlaces.forEach { it.place(0, y); y += it.height }
                var cy = (h - controlH) / 2
                controlPlaces.forEach { it.place(width - it.width, cy); cy += it.height }
            }
        } else {
            val textPlaces = texts.map { it.measure(Constraints(maxWidth = width)) }
            val textH = textPlaces.sumOf { it.height }
            val stackGap = 8.dp.roundToPx()
            val h = (textH + stackGap + controlH).coerceAtLeast(constraints.minHeight)
            layout(width, h) {
                var y = 0
                textPlaces.forEach { it.place(0, y); y += it.height }
                y += stackGap
                controlPlaces.forEach { it.place(width - it.width, y); y += it.height }
            }
        }
    }
}
