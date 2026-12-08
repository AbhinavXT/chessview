package com.abhinavxt.chessview.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.abhinavxt.chessview.data.insights.Side
import com.abhinavxt.chessview.ui.theme.PieceBlackFill
import com.abhinavxt.chessview.ui.theme.PieceWhiteFill
import com.abhinavxt.chessview.ui.theme.PieceWhiteStroke

@Composable
fun SideDot(side: Side, modifier: Modifier = Modifier) {
    val m = modifier.size(12.dp)
    Box(
        if (side == Side.White) m.background(PieceWhiteFill, CircleShape).border(1.dp, PieceWhiteStroke, CircleShape)
        else m.background(PieceBlackFill, CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
    )
}
