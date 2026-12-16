package com.abhinavxt.chessview.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.abhinavxt.chessview.data.analysis.Classification
import com.abhinavxt.chessview.data.insights.Outcome

val LightColorScheme: ColorScheme = lightColorScheme(
    primary = Color(0xFF2E6A4F), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFB4F1CE), onPrimaryContainer = Color(0xFF002113),
    secondary = Color(0xFF8A5A1F), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFDDB8), onSecondaryContainer = Color(0xFF2C1700),
    tertiary = Color(0xFF4A6377), onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFCFE5FF), onTertiaryContainer = Color(0xFF021D31),
    background = Color(0xFFFAF7F0), onBackground = Color(0xFF1D1B17),
    surface = Color(0xFFFAF7F0), onSurface = Color(0xFF1D1B17),
    surfaceVariant = Color(0xFFE8E2D6), onSurfaceVariant = Color(0xFF4B4639),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFF5F1E8),
    surfaceContainer = Color(0xFFEFEBE1), surfaceContainerHigh = Color(0xFFE9E5DB),
    surfaceContainerHighest = Color(0xFFE3DFD5),
    outline = Color(0xFF7C7667), outlineVariant = Color(0xFFCDC6B4),
    error = Color(0xFFBA1A1A), onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
)

val DarkColorScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFF98D5B3), onPrimary = Color(0xFF003822),
    primaryContainer = Color(0xFF10513A), onPrimaryContainer = Color(0xFFB4F1CE),
    secondary = Color(0xFFFFB868), onSecondary = Color(0xFF4A2800),
    secondaryContainer = Color(0xFF6A4307), onSecondaryContainer = Color(0xFFFFDDB8),
    tertiary = Color(0xFFB3C9E2), onTertiary = Color(0xFF1C3245),
    tertiaryContainer = Color(0xFF334B5F), onTertiaryContainer = Color(0xFFCFE5FF),
    background = Color(0xFF141310), onBackground = Color(0xFFE7E2D9),
    surface = Color(0xFF141310), onSurface = Color(0xFFE7E2D9),
    surfaceVariant = Color(0xFF4B4639), onSurfaceVariant = Color(0xFFCDC6B4),
    surfaceContainerLowest = Color(0xFF0F0E0B), surfaceContainerLow = Color(0xFF1D1B17),
    surfaceContainer = Color(0xFF211F1B), surfaceContainerHigh = Color(0xFF2C2A25),
    surfaceContainerHighest = Color(0xFF37342F),
    outline = Color(0xFF969080), outlineVariant = Color(0xFF4B4639),
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6),
)

@Immutable
data class ResultColors(
    val win: Color, val winContainer: Color, val onWinContainer: Color,
    val loss: Color, val lossContainer: Color, val onLossContainer: Color,
    val draw: Color, val drawContainer: Color, val onDrawContainer: Color,
)

fun ResultColors.fg(o: Outcome) = when (o) { Outcome.Win -> win; Outcome.Draw -> draw; Outcome.Loss -> loss }
fun ResultColors.container(o: Outcome) = when (o) { Outcome.Win -> winContainer; Outcome.Draw -> drawContainer; Outcome.Loss -> lossContainer }
fun ResultColors.onContainer(o: Outcome) = when (o) { Outcome.Win -> onWinContainer; Outcome.Draw -> onDrawContainer; Outcome.Loss -> onLossContainer }

val LightResultColors =ResultColors(
    win = Color(0xFF1E7B46), winContainer = Color(0xFFCDEFD9), onWinContainer = Color(0xFF0B3D21),
    loss = Color(0xFFC0392B), lossContainer = Color(0xFFFFDAD5), onLossContainer = Color(0xFF5C0F07),
    draw = Color(0xFF63676E), drawContainer = Color(0xFFE3E4E7), onDrawContainer = Color(0xFF2E3136),
)

val DarkResultColors = ResultColors(
    win = Color(0xFF6FD39A), winContainer = Color(0xFF1C4A31), onWinContainer = Color(0xFFB9F2CF),
    loss = Color(0xFFFF8A7A), lossContainer = Color(0xFF5F1A13), onLossContainer = Color(0xFFFFDAD5),
    draw = Color(0xFFB5B9C0), drawContainer = Color(0xFF3A3D42), onDrawContainer = Color(0xFFE3E4E7),
)

val LocalResultColors = staticCompositionLocalOf { LightResultColors }

val MaterialTheme.results: ResultColors
    @Composable @ReadOnlyComposable get() = LocalResultColors.current

/**
 * Move-quality palette. Light text contrast on surface / surfaceContainer: best 5.0/4.5, good 5.1/4.6, inaccuracy 5.2/4.7,
 * mistake 5.1/4.6, blunder 6.0/5.4; white badge text on each is above 4.5. Dark colours are well above 4.5 on both.
 */
@Immutable
data class ClassificationColors(
    val best: Color, val good: Color, val inaccuracy: Color, val mistake: Color, val blunder: Color,
    val onBadge: Color,
    val brilliant: Color, val great: Color, val excellent: Color, val book: Color, val miss: Color,
)

fun ClassificationColors.of(c: Classification?) = when (c) {
    Classification.BRILLIANT -> brilliant
    Classification.GREAT -> great
    Classification.EXCELLENT -> excellent
    Classification.BOOK -> book
    Classification.MISS -> miss
    Classification.BEST -> best
    Classification.INACCURACY -> inaccuracy
    Classification.MISTAKE -> mistake
    Classification.BLUNDER -> blunder
    Classification.GOOD, null -> good
}

val LightClassificationColors = ClassificationColors(
    best = Color(0xFF1B7A43), good = Color(0xFF5A6E62), inaccuracy = Color(0xFF856300),
    mistake = Color(0xFFAB4F0A), blunder = Color(0xFFBA1A1A), onBadge = Color(0xFFFFFFFF),
    brilliant = Color(0xFF00788A), great = Color(0xFF2F62B8), excellent = Color(0xFF3B7D2B), book = Color(0xFF8A6A4A), miss = Color(0xFFC2336B),
)

val DarkClassificationColors = ClassificationColors(
    best = Color(0xFF6FD39A), good = Color(0xFFB4CBBD), inaccuracy = Color(0xFFF2C14E),
    mistake = Color(0xFFFFA05C), blunder = Color(0xFFFF8A7A), onBadge = Color(0xFF141310),
    brilliant = Color(0xFF4DD8E6), great = Color(0xFF8AB4FF), excellent = Color(0xFF9BDB7A), book = Color(0xFFD2B48C), miss = Color(0xFFFF8FB1),
)

val LocalClassificationColors = staticCompositionLocalOf { LightClassificationColors }

val MaterialTheme.classification: ClassificationColors
    @Composable @ReadOnlyComposable get() = LocalClassificationColors.current

// Club room board; the other themes carry their own in ThemeChoice. Pieces are the same everywhere.
val BoardLight = Color(0xFFEBE3CC)
val BoardDark = Color(0xFF6E9174)
val BoardCoordOnLight = Color(0xFF6E9174)
val BoardCoordOnDark = Color(0xFFEBE3CC)
val PieceWhiteFill = Color(0xFFFFFFFF)
val PieceWhiteStroke = Color(0xFF1F1F1F)
val PieceBlackFill = Color(0xFF1F1F1F)
val PieceBlackStroke = Color(0xFFF5F1E8)
