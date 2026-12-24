package com.lumenchord.pianoweave.ui

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.LayoutInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp

/** One text laid out badly: where in the tree ([place], the same in every language), [what] is wrong, and the words. */
data class TextFault(val place: String, val what: String, val text: String, val detail: String = "")

/** Every text of the window under [root], checked by its real layout. [dp]: pixels of one. [oneLine]: texts that must not wrap, nor shrink much. [leastShare]: how much of its usual size any text must keep. */
class TextFaults(private val root: SemanticsNode, private val name: String, private val dp: Float, private val oneLine: Set<String> = emptySet(), private val leastShare: Float = 0f) {
    private class Box(val node: SemanticsNode, val place: String, val text: String, val whole: Rect, val seen: Rect, val scroller: Int?)

    private val window: LayoutCoordinates = root.layoutInfo.coordinates
    private val texts = ArrayList<Box>()
    private val buttons = ArrayList<Box>()
    private val faults = ArrayList<TextFault>()
    private val choiceSizes = HashMap<Int, Float>()
    /** What scrolls: sideways, up and down. */
    private val scrollers = HashMap<Int, Pair<Boolean, Boolean>>()

    val count get() = texts.size

    /** The words of small buttons (true) and all others, by their place: to compare a language's rows with English ones. */
    val places = HashMap<String, Triple<Boolean, Rect, String>>()
    /** The size of the last text [drawn] before it sized itself. */
    private var usual: Float? = null

    fun find(): List<TextFault> {
        index(root)
        visit(root, name, null, false)
        for ((i, a) in texts.withIndex()) {
            for (b in texts.drop(i + 1)) overlap(a, b)
            for (b in buttons) if (!isWithin(a.node, b.node) && !isWithin(b.node, a.node)) overlap(a, b)
        }
        return faults
    }

    private fun index(node: SemanticsNode) {
        val across = node.config.getOrNull(SemanticsProperties.HorizontalScrollAxisRange) != null
        val down = node.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null
        if (across || down) scrollers[node.id] = across to down
        node.children.forEach(::index)
    }

    private fun visit(node: SemanticsNode, place: String, scroller: Int?, inField: Boolean) {
        val within = if (node.id in scrollers) node.id else scroller
        val results = ArrayList<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        val layout = results.firstOrNull()?.let { drawn(node, it.layoutInput) }
        val isTyped = node.config.getOrNull(SemanticsProperties.EditableText) != null
        if (layout != null && !isTyped && layout.layoutInput.text.isNotBlank()) {
            text(node, place, layout, within, inField)
        } else if (node.config.getOrNull(SemanticsActions.OnClick) != null && node.children.none { it.hasText() }) {
            val all = window.localBoundingBoxOf(node.layoutInfo.coordinates, false)
            if (!all.isEmpty) buttons += Box(node, place, "button", all, node.boundsInRoot, within)
        }
        node.children.forEachIndexed { i, child -> visit(child, "$place.$i", within, inField || isTyped) }
    }

    /**
     * The text laid out in the room it has on the screen. Semantics give another layout: centred in the most room it could
     * have had, and at the full size of a text that sizes itself (autoSize). Of its sizes this is the largest that holds
     * it, or the smallest.
     */
    private fun drawn(node: SemanticsNode, input: TextLayoutInput): TextLayoutResult {
        usual = null
        val autoSize = node.layoutInfo.getModifierInfo().firstNotNullOfOrNull { info ->
            info.modifier.javaClass.declaredFields.firstOrNull { TextAutoSize::class.java.isAssignableFrom(it.type) }?.apply { isAccessible = true }?.get(info.modifier)
        }
        val measurer = TextMeasurer(input.fontFamilyResolver, input.density, input.layoutDirection)
        val room = node.layoutInfo.coordinates.size
        fun at(style: TextStyle) = measurer.measure(
            input.text, style, input.overflow, input.softWrap, input.maxLines, input.placeholders,
            Constraints(minWidth = room.width, maxWidth = room.width, maxHeight = room.height)
        )
        if (autoSize == null) return at(input.style)
        fun size(name: String): Float = Float.fromBits(autoSize.javaClass.declaredFields.first { it.name == name }.apply { isAccessible = true }.getLong(autoSize).toInt())
        val min = size("minFontSize")
        usual = size("maxFontSize")
        return generateSequence(size("maxFontSize")) { it - 0.5f }.takeWhile { it > min }.map { at(input.style.copy(fontSize = it.sp)) }
            .firstOrNull { !isCut(it) && brokenAt(it) == null } ?: at(input.style.copy(fontSize = min.sp))
    }

    /** hasVisualOverflow alone is also true for a fraction of a pixel. */
    private fun isCut(layout: TextLayoutResult): Boolean {
        val lines = 0 until layout.lineCount
        val letters = letters(layout)
        return layout.multiParagraph.didExceedMaxLines || lines.any(layout::isLineEllipsized) ||
            layout.layoutInput.overflow != TextOverflow.Visible && layout.hasVisualOverflow && (letters.width > layout.size.width + dp || letters.bottom > layout.size.height + dp)
    }

    /** Where a line ends within a word. */
    private fun brokenAt(layout: TextLayoutResult): Int? {
        val text = layout.layoutInput.text
        return (1 until layout.lineCount).map(layout::getLineStart).firstOrNull { it in 1 until text.length && text[it - 1].isLetterOrDigit() && text[it].isLetterOrDigit() }
    }

    /** The words' box; of the first and last line only what letters take, as a line's box is higher and may be cut without loss. */
    private fun letters(layout: TextLayoutResult): Rect {
        val lines = 0 until layout.lineCount
        val font = with(layout.layoutInput.density) { layout.layoutInput.style.fontSize.toPx() }
        val spare = maxOf(0f, (layout.getLineBottom(0) - layout.getLineTop(0) - 1.2f * font) / 2)
        return Rect(lines.minOf(layout::getLineLeft), layout.getLineTop(0) + spare, lines.maxOf(layout::getLineRight), layout.getLineBottom(lines.last) - spare)
    }

    private fun SemanticsNode.hasText(): Boolean = config.getOrNull(SemanticsProperties.Text) != null || children.any { it.hasText() }

    private fun text(node: SemanticsNode, place: String, layout: TextLayoutResult, scroller: Int?, inField: Boolean) {
        val text = layout.layoutInput.text.text
        fun fault(what: String, detail: String = "") { faults += TextFault(place, what, text, detail) }
        fun dp(px: Float) = "%.0f".format(px / dp)

        if (isCut(layout)) fault("cut", "${dp(layout.size.width.toFloat())} x ${dp(layout.size.height.toFloat())} dp, ${layout.lineCount} lines")
        if (text in oneLine && layout.lineCount > 1) fault("more than one line", "${layout.lineCount}")
        val size = layout.layoutInput.run { style.fontSize.value * density.fontScale }
        if (text in oneLine && size < LEAST_SIZE) fault("too small", "%.1f dp".format(size))
        usual?.let { if (layout.layoutInput.style.fontSize.value < it * leastShare) fault("shrunk", "%.1f of %.1f sp".format(layout.layoutInput.style.fontSize.value, it)) }
        // The button the words are in: small, so not a card or a row with an explanation
        val button = generateSequence(node) { it.parent }.take(4).firstOrNull { it.config.getOrNull(SemanticsActions.OnClick) != null }
            ?.takeIf { it.size.height < 72 * dp && it.size.width < 300 * dp }
        if (leastShare > 0f && button != null && layout.lineCount > 1) fault("button on more lines", "${layout.lineCount}")
        // Choices side by side have words of one size
        if (leastShare > 0f && button?.config?.getOrNull(SemanticsProperties.Selected) != null) {
            val first = choiceSizes.getOrPut(button.parent?.id ?: 0) { size }
            if (kotlin.math.abs(first - size) > 0.3f) fault("choices of unlike sizes", "%.1f and %.1f dp".format(first, size))
        }
        brokenAt(layout)?.let { at ->
            fault("broken word", text.substring(0, at).takeLastWhile { it.isLetterOrDigit() } + "|" + text.substring(at).takeWhile { it.isLetterOrDigit() })
        }

        // The words' box, not the room given to the text; moved and scaled as it is drawn
        val own = node.layoutInfo.coordinates
        val letters = letters(layout)
        val from = window.localPositionOf(own, letters.topLeft)
        val whole = Rect(from, window.localPositionOf(own, letters.bottomRight))
        places[place] = Triple(button != null, whole, text)
        texts += Box(node, place, text, whole, whole.intersect(node.boundsInRoot), scroller)

        // A step's number in its small circle hangs over the corner of what it marks, by design
        val over = (if (text.length == 1 && text[0].isDigit()) 6 else 2) * dp
        var checkAcross = true
        var checkDown = true
        // A field's label lies on its border
        var parent: LayoutInfo? = node.layoutInfo.parentInfo.takeUnless { inField }
        while (parent != null) {
            scrollers[parent.semanticsId]?.let { (across, down) -> if (across) checkAcross = false; if (down) checkDown = false }
            if (!parent.coordinates.isAttached) break
            val room = window.localBoundingBoxOf(parent.coordinates, false)
            val overX = maxOf(room.left - whole.left, whole.right - room.right)
            val overY = maxOf(room.top - whole.top, whole.bottom - room.bottom)
            if (checkAcross && overX > over || checkDown && overY > over) {
                fault("outside its place", "by ${dp(overX)} x ${dp(overY)} dp")
                break
            }
            parent = parent.parentInfo
        }
    }

    private fun isWithin(node: SemanticsNode, other: SemanticsNode): Boolean = generateSequence(node) { it.parent }.any { it.id == other.id }

    private fun overlap(a: Box, b: Box) {
        val (x, y) = if (a.scroller == b.scroller) a.whole to b.whole else a.seen to b.seen
        if (x.isEmpty || y.isEmpty) return
        val both = x.intersect(y)
        // Lines' boxes hold more than their letters: some of it may be shared
        if (both.width > 2 * dp && both.height > 4 * dp) {
            faults += TextFault("${a.place}/${b.place}", "overlap", a.text, "with \"${b.text}\", ${"%.0f x %.0f".format(both.width / dp, both.height / dp)} dp")
        }
    }

    private companion object {
        /** The least a text of one line may shrink to, as it is seen: in dp, so with the font scale. */
        const val LEAST_SIZE = 11f
    }
}
