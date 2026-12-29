package io.atmos.weather.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull

/** How far apart the buttons of a page lie: two of them never touch, and no line of text sticks to one. */
internal object ButtonGaps {
    /** Between two buttons, and between a button and the words above or below it, in dp. */
    const val BUTTONS = 10f; const val WORDS = 5f

    private fun face(n: SemanticsNode): Rect? = generateSequence(n.layoutInfo) { it.parentInfo }.take(1).firstNotNullOfOrNull { l -> l.getModifierInfo().firstOrNull { it.modifier === FaceMark } }?.coordinates?.takeIf { it.isAttached }?.let { Rect(it.positionInRoot(), androidx.compose.ui.geometry.Size(it.size.width.toFloat(), it.size.height.toFloat())) }
    private fun words(n: SemanticsNode): String = (listOf(n) + n.children.flatMap { listOf(it) + it.children }).firstNotNullOfOrNull { it.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { t -> t.text } ?: it.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() }?.take(14) ?: "?"
    private fun ups(n: SemanticsNode) = generateSequence(n.parent) { it.parent }

    /** What a node scrolls with: things that do not move together (a header over a list, a page over another) are no neighbours. */
    private fun home(n: SemanticsNode) = ups(n).firstOrNull { it.config.contains(SemanticsProperties.VerticalScrollAxisRange) }?.id

    /** [seen]: the visible part of a node; empty where it is scrolled away. */
    fun tooClose(all: List<SemanticsNode>, density: Float, seen: (SemanticsNode) -> Rect): List<String> {
        val out = ArrayList<String>()
        val faces = all.filter { it.layoutInfo.isPlaced }.mapNotNull { n -> face(n)?.let { Triple(n, it, seen(n)) } }.filter { it.third.width > 2f && it.third.height > 2f && it.second.width > 2f }
        for (i in faces.indices) for (j in i + 1 until faces.size) {
            val (a, ra) = faces[i]; val (b, rb) = faces[j]
            if (home(a) != home(b) || ups(a).any { it.id == b.id } || ups(b).any { it.id == a.id }) continue
            val dx = maxOf(ra.left - rb.right, rb.left - ra.right) / density; val dy = maxOf(ra.top - rb.bottom, rb.top - ra.bottom) / density
            // One floating over the other (a bar over the page) is no neighbour: it lies well inside.
            if (dx < -12f && dy < -12f) continue
            if (maxOf(dx, dy) < BUTTONS - .6f) out += "按鈕太近 %.0f：「%s」與「%s」".format(maxOf(dx, dy), words(a), words(b))
        }
        val texts = all.filter { it.layoutInfo.isPlaced && it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text.isNotBlank() } == true }.map { it to it.boundsInRoot }.filter { (n, r) -> r.height > 2f && seen(n).height >= r.height - 1f }
        for ((f, r, _) in faces) for ((t, q) in texts) {
            if (home(t) != home(f) || t.id == f.id || ups(t).any { it.id == f.id } || ups(f).any { it.id == t.id } || faces.any { (g, _, _) -> g.id == t.id || ups(t).any { it.id == g.id } }) continue
            val dx = maxOf(r.left - q.right, q.left - r.right) / density; val dy = maxOf(r.top - q.bottom, q.top - r.bottom) / density
            if (dx < -4f && dy < WORDS - .6f && dy > -BUTTONS) out += "字貼著按鈕 %.0f：「%s」與「%s」".format(dy, words(t), words(f))
        }
        return out
    }

    private fun seen(n: SemanticsNode): Rect { var r = n.boundsInRoot; ups(n).filter { it.config.contains(SemanticsProperties.VerticalScrollAxisRange) || it.config.contains(SemanticsProperties.HorizontalScrollAxisRange) }.forEach { r = r.intersect(it.boundsInRoot) }; return r }
    /** Measures a page another test has built. With GAPS_REPORT set it only writes down what it finds. */
    fun check(page: String, all: List<SemanticsNode>, density: Float = 1f) {
        val bad = tooClose(all, density, ::seen); if (bad.isEmpty()) return
        if (System.getenv("GAPS_REPORT") != null) java.io.File("build/gaps.txt").appendText(bad.joinToString("") { "$page · $it\n" }) else throw AssertionError("$page: buttons too close\n" + bad.joinToString("\n"))
    }
}
