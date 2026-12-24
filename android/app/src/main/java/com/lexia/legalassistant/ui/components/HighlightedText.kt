package com.lexia.legalassistant.ui.components

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import com.lexia.legalassistant.ui.theme.LexiaAi200
import com.lexia.legalassistant.ui.theme.LexiaAi300
import com.lexia.legalassistant.ui.theme.LexiaOnSurface

/**
 * Muestra [text] resaltando los rangos [ranges] (índices inclusivos) con tokens del tema LexIA.
 * Si [activeRangeIndex] está en rango, esa coincidencia se destaca con un tono más intenso.
 */
@Composable
fun HighlightedText(
    text: String,
    ranges: List<IntRange>,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    lineHeight: TextUnit = TextUnit.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    activeRangeIndex: Int = -1
) {
    val annotated = remember(text, ranges, activeRangeIndex) {
        buildHighlightedAnnotatedString(
            text = text,
            ranges = ranges,
            activeRangeIndex = activeRangeIndex
        )
    }

    Text(
        text = annotated,
        modifier = modifier,
        style = style,
        color = color,
        lineHeight = lineHeight,
        maxLines = maxLines,
        overflow = overflow
    )
}

internal fun buildHighlightedAnnotatedString(
    text: String,
    ranges: List<IntRange>,
    activeRangeIndex: Int = -1
): AnnotatedString = buildAnnotatedString {
    append(text)
    if (text.isEmpty() || ranges.isEmpty()) return@buildAnnotatedString

    ranges.forEachIndexed { idx, r ->
        val start = r.first.coerceIn(0, text.lastIndex)
        val endExclusive = (r.last + 1).coerceIn(start, text.length)
        if (start < endExclusive) {
            val isActive = idx == activeRangeIndex
            addStyle(
                style = SpanStyle(
                    background = if (isActive) LexiaAi300 else LexiaAi200,
                    color = LexiaOnSurface,
                    fontWeight = FontWeight.Bold
                ),
                start = start,
                end = endExclusive
            )
        }
    }
}
