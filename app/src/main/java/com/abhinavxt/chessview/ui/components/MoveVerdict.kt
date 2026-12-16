package com.abhinavxt.chessview.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import com.abhinavxt.chessview.ui.theme.ChessviewTheme
import com.abhinavxt.chessview.ui.theme.classification
import com.abhinavxt.chessview.ui.theme.of
import com.abhinavxt.chessview.data.analysis.Classification
import kotlin.math.abs

/** Colour used for a classification's mark and verdict text. */
@Composable
fun classificationColour(c: Classification?): Color = MaterialTheme.classification.of(c)

/** Glyph inside a badge: the move mark, or a tick for a plain good move. */
internal fun badgeGlyph(c: Classification): String = labelGlyph(c) ?: "✔"

/** Small filled circle with the classification glyph; [size] is the diameter. */
@Composable
fun ClassificationBadge(c: Classification, modifier: Modifier = Modifier, size: Dp = 18.dp) {
    Box(
        modifier.size(size.coerceAtLeast(20.dp)).background(classificationColour(c), CircleShape)
            .clearAndSetSemantics { contentDescription = labelName(c) },
        contentAlignment = Alignment.Center,
    ) {
        Text(badgeGlyph(c), color = MaterialTheme.classification.onBadge, fontSize = (size.value * 0.5f).coerceAtLeast(11f).sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
    }
}

/**
 * Engine score from the mover's point of view, e.g. "+0.3", "−2.1", "+M3". [cp] and [mate] are White POV;
 * [whiteToMove] is who moves in the scored position (mate 0 means that side is mated).
 */
internal fun evalText(cp: Int?, mate: Int?, moverIsWhite: Boolean, whiteToMove: Boolean): String {
    if (mate != null) {
        val whiteMates = if (mate == 0) !whiteToMove else mate > 0
        val good = whiteMates == moverIsWhite
        val body = if (mate == 0) "#" else "M${abs(mate)}"
        return (if (good) "+" else "−") + body
    }
    if (cp == null) return "?"
    val v = (if (moverIsWhite) cp else -cp) / 100.0
    val s = String.format(java.util.Locale.ROOT, "%.1f", abs(v))
    return (if (v < 0 && s != "0.0") "−" else "+") + s
}

/** One line describing the selected move; [better] is the engine's SAN move when the move was not best. */
internal fun verdictText(san: String, c: Classification, better: String?): String {
    val head = listOfNotNull(san, labelGlyph(c)).joinToString(" ")
    val name = c.name.lowercase().replaceFirstChar { it.uppercase() }
    return when (c) {
        Classification.INACCURACY, Classification.MISTAKE, Classification.MISS, Classification.BLUNDER ->
            "$head $name" + (better?.let { " · Better was $it" } ?: "")
        Classification.BEST -> "$head Best move"
        Classification.GOOD -> "$head Good move"
        Classification.GREAT -> "$head Great move"
        Classification.BRILLIANT, Classification.EXCELLENT, Classification.BOOK -> "$head $name"
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ClassificationBadgePreview() = ChessviewTheme {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Classification.entries.forEach { ClassificationBadge(it, size = 24.dp) } }
}
