package com.beamng.remotecontrol.ui

import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.semantics.getTextLayoutResult
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.em
import com.beamng.remotecontrol.ui.theme.asSp
import com.beamng.remotecontrol.ui.theme.isArabic

/** The smallest a text may get, as a share of the size it was designed in. */
internal const val FIT_MIN_SCALE = 0.66f
private const val FIT_STEP = 0.04f

/**
 * Text that stays inside its place in every language: up to [maxLines] lines, then smaller
 * letters, never a word torn in two. Everything with a fixed size (buttons, tiles, the
 * list of sections, headings) uses this; OverflowTest holds it to that in all languages.
 *
 * [heading]: the game's slanted extra bold, upright in Arabic. [optional]: the legend of a
 * symbol, left out where even the smallest letters would be cut.
 */
@Composable
fun FitText(
    text: String,
    size: Dp,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = 2,
    weight: FontWeight = FontWeight.Bold,
    heading: Boolean = false,
    align: TextAlign = TextAlign.Start,
    shadow: Shadow? = null,
    optional: Boolean = false,
) {
    val measurer = rememberTextMeasurer()
    val style = LocalTextStyle.current.merge(
        TextStyle(
            fontSize = size.asSp(), lineHeight = 1.2.em, textAlign = align, shadow = shadow,
            fontWeight = if (heading) FontWeight.ExtraBold else weight,
            fontStyle = if (heading && !isArabic()) FontStyle.Italic else FontStyle.Normal,
        ),
    )
    val fit = remember(measurer, text, style, maxLines, optional) { FitPolicy(measurer, text, style, maxLines, optional) }
    Layout(
        modifier = modifier
            .semantics {
                this.text = AnnotatedString(text)
                getTextLayoutResult { results -> fit.laidOut?.let(results::add) ?: false }
            }
            .drawBehind { fit.laidOut?.let { drawText(it, color) } },
        measurePolicy = fit,
    )
}

private class FitPolicy(
    private val measurer: TextMeasurer,
    private val text: String,
    private val style: TextStyle,
    private val maxLines: Int,
    private val optional: Boolean,
) : MeasurePolicy {
    /** Written while measuring, read while drawing the same frame. */
    var laidOut: TextLayoutResult? = null
        private set

    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val result = fit(constraints)
        if (optional && (result.hasVisualOverflow || result.tearsWord())) {
            laidOut = null
            return layout(constraints.minWidth, constraints.minHeight) {}
        }
        laidOut = result
        return layout(
            result.size.width.coerceIn(constraints.minWidth, constraints.maxWidth),
            result.size.height.coerceIn(constraints.minHeight, constraints.maxHeight),
        ) {}
    }

    private fun MeasureScope.fit(constraints: Constraints) = fit(constraints, layoutDirection)

    private fun fit(constraints: Constraints, direction: LayoutDirection): TextLayoutResult {
        var scale = 1f
        while (true) {
            val result = measurer.measure(
                AnnotatedString(text), style.copy(fontSize = style.fontSize * scale),
                overflow = TextOverflow.Ellipsis, maxLines = maxLines,
                constraints = Constraints(constraints.minWidth, constraints.maxWidth, 0, constraints.maxHeight),
                layoutDirection = direction,
            )
            if (scale - FIT_STEP < FIT_MIN_SCALE || !(result.hasVisualOverflow || result.tearsWord())) return result
            scale -= FIT_STEP
        }
    }

    private fun widest(direction: LayoutDirection) =
        measurer.measure(AnnotatedString(text), style, softWrap = false, maxLines = 1, layoutDirection = direction).size.width

    /** The widest single word: below this the letters have to shrink. */
    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        text.split(' ').maxOf { measurer.measure(AnnotatedString(it), style, softWrap = false, maxLines = 1).size.width }

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int = widest(layoutDirection)

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        fit(Constraints(maxWidth = width), layoutDirection).size.height

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        fit(Constraints(maxWidth = width), layoutDirection).size.height
}

/** True when a line ends inside a word. Chinese and Japanese may break between any two signs. */
internal fun TextLayoutResult.tearsWord(): Boolean {
    val text = layoutInput.text.text
    for (line in 0 until lineCount - 1) {
        val end = getLineEnd(line)
        if (end !in 1 until text.length) continue
        val before = text[end - 1]
        val after = text[end]
        if (before.isLetterOrDigit() && after.isLetterOrDigit() && !before.breaksAnywhere() && !after.breaksAnywhere()) return true
    }
    return false
}

private fun Char.breaksAnywhere(): Boolean = this in '\u3040'..'\u30FF' || this in '\u3400'..'\u9FFF' || this in '\uF900'..'\uFAFF'
