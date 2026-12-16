package com.abhinavxt.chessview.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhinavxt.chessview.data.analysis.winPercent
import com.abhinavxt.chessview.ui.theme.ChessviewTheme
import kotlin.math.roundToInt

/** White's share of the bar, 0..1, from a White-POV score; 0.5 when there is no score. */
internal fun evalBarFraction(cp: Int?, mate: Int?, whiteToMove: Boolean): Float =
    if (cp == null && mate == null) 0.5f else (winPercent(cp, mate, whiteToMove) / 100.0).toFloat()

/** Wide enough for the longest label ("−12.3", "M12"). */
val EvalBarWidth = 22.dp

private val BarWhite = Color(0xFFF5F1E8)
private val BarBlack = Color(0xFF2B2926)

/**
 * Vertical evaluation bar: White's winning chances fill from White's end of the board ([flipped] puts White on top).
 * [cp]/[mate] are White POV; [whiteToMove] says who moves in the scored position. Give it a height and a narrow width.
 */
@Composable
fun EvalBar(cp: Int?, mate: Int?, whiteToMove: Boolean, flipped: Boolean, modifier: Modifier = Modifier) {
    val target = evalBarFraction(cp, mate, whiteToMove)
    val f by animateFloatAsState(target, tween(180, easing = FastOutSlowInEasing), label = "evalBar") // same timing as the board slide
    val label = if (cp == null && mate == null) "" else evalText(cp, mate, true, whiteToMove).removePrefix("+").removePrefix("−")
    val desc = if (cp == null && mate == null) "Evaluation bar, no score yet"
        else "White winning chances ${(target * 100).roundToInt()} percent, evaluation ${evalText(cp, mate, true, whiteToMove)} for White"
    val white = f.coerceIn(0.001f, 0.999f)
    @Composable
    fun Half(isWhite: Boolean, modifier: Modifier) {
        val whiteLeads = target >= 0.5f
        val showLabel = isWhite == whiteLeads && label.isNotEmpty()
        // White's end of the board is the bottom unless flipped.
        val atBottom = isWhite != flipped
        Box(
            modifier.fillMaxWidth().background(if (isWhite) BarWhite else BarBlack),
            contentAlignment = if (atBottom) Alignment.BottomCenter else Alignment.TopCenter,
        ) {
            if (showLabel) Text(
                label, Modifier.padding(vertical = 2.dp), color = if (isWhite) BarBlack else BarWhite,
                fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
            )
        }
    }
    Column(modifier.clip(RoundedCornerShape(4.dp)).semantics { contentDescription = desc }) {
        val parts = if (flipped) listOf(true, false) else listOf(false, true)
        for (isWhite in parts) {
            val w = if (isWhite) white else 1f - white
            Half(isWhite, Modifier.weight(w))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun EvalBarPreview() = ChessviewTheme {
    androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
        EvalBar(120, null, true, false, Modifier.width(EvalBarWidth).height(160.dp))
        EvalBar(-340, null, false, false, Modifier.width(14.dp).height(160.dp))
        EvalBar(null, 3, true, true, Modifier.width(14.dp).height(160.dp))
    }
}
