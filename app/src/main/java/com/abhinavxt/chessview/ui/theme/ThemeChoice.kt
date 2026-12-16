package com.abhinavxt.chessview.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/** Squares, overlays and coordinate text for one theme; read in ChessBoard through [LocalBoardColors]. Overlays are translucent (alpha 0xA6). */
@Immutable
data class BoardColors(
    val light: Color, val dark: Color, val lastMove: Color, val selection: Color,
    val coordOnLight: Color, val coordOnDark: Color,
    val dotOnLight: Color = Color(0x80000000), val dotOnDark: Color = Color(0xB3FFFFFF),
)

private fun board(light: Long, dark: Long, lastMove: Long, selection: Long, coordOnLight: Long, coordOnDark: Long) =
    BoardColors(c(light), c(dark), Color((0xA6L shl 24) or lastMove), Color((0xA6L shl 24) or selection), c(coordOnLight), c(coordOnDark))

val ClubBoardColors = board(0xEBE3CC, 0x6A8B6F, 0xCCAA33, 0x266299, 0x354638, 0xEFE8D6)

val LocalBoardColors = staticCompositionLocalOf { ClubBoardColors }

/** Compact palette for one mode; [scheme] fills in the on-colours and surface containers. */
private class Pal(
    val primary: Long, val primaryC: Long, val secondary: Long, val secondaryC: Long, val tertiary: Long, val tertiaryC: Long,
    val bg: Long, val variant: Long, val outline: Long, val outlineV: Long, val ink: Long,
)

private fun c(v: Long) = Color(0xFF000000 or v)

/** Text colour for [bg]: near-white when that reads at 4.5:1, else the dark [ink]. */
private fun on(bg: Color, ink: Color) = if (contrastRatio(Color(0xFFFFFFFF), bg) >= 4.5) Color(0xFFFFFFFF) else ink

private fun contrastRatio(a: Color, b: Color): Float {
    val hi = maxOf(a.luminance(), b.luminance()); val lo = minOf(a.luminance(), b.luminance())
    return (hi + 0.05f) / (lo + 0.05f)
}

private fun scheme(p: Pal, dark: Boolean): ColorScheme {
    val bg = c(p.bg); val variant = c(p.variant); val ink = c(p.ink)
    val white = Color(0xFFFFFFFF)
    // Dark mode has bright accents, so their text is the page background; light mode uses white where it reads.
    fun onAccent(x: Color) = if (dark) bg else if (contrastRatio(white, x) >= 4.5f) white else ink
    val lowest = if (dark) lerp(bg, Color(0xFF000000), 0.3f) else lerp(bg, white, 0.7f)
    val low = lerp(bg, variant, if (dark) 0.2f else 0.3f)
    val mid = lerp(bg, variant, if (dark) 0.4f else 0.55f)
    val high = lerp(bg, variant, if (dark) 0.6f else 0.8f)
    val highest = lerp(bg, variant, if (dark) 0.8f else 1f)
    val pr = c(p.primary); val se = c(p.secondary); val te = c(p.tertiary)
    val onVariant = lerp(ink, bg, 0.2f)
    return if (dark) darkColorScheme(
        primary = pr, onPrimary = onAccent(pr), primaryContainer = c(p.primaryC), onPrimaryContainer = ink,
        secondary = se, onSecondary = onAccent(se), secondaryContainer = c(p.secondaryC), onSecondaryContainer = ink,
        tertiary = te, onTertiary = onAccent(te), tertiaryContainer = c(p.tertiaryC), onTertiaryContainer = ink,
        background = bg, onBackground = ink, surface = bg, onSurface = ink, surfaceVariant = variant, onSurfaceVariant = onVariant,
        surfaceContainerLowest = lowest, surfaceContainerLow = low, surfaceContainer = mid, surfaceContainerHigh = high, surfaceContainerHighest = highest,
        outline = c(p.outline), outlineVariant = c(p.outlineV),
        error = Color(0xFFFFB4AB), onError = Color(0xFF690005), errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6),
    ) else lightColorScheme(
        primary = pr, onPrimary = onAccent(pr), primaryContainer = c(p.primaryC), onPrimaryContainer = ink,
        secondary = se, onSecondary = onAccent(se), secondaryContainer = c(p.secondaryC), onSecondaryContainer = ink,
        tertiary = te, onTertiary = onAccent(te), tertiaryContainer = c(p.tertiaryC), onTertiaryContainer = ink,
        background = bg, onBackground = ink, surface = bg, onSurface = ink, surfaceVariant = variant, onSurfaceVariant = onVariant,
        surfaceContainerLowest = lowest, surfaceContainerLow = low, surfaceContainer = mid, surfaceContainerHigh = high, surfaceContainerHighest = highest,
        outline = c(p.outline), outlineVariant = c(p.outlineV),
        error = Color(0xFFBA1A1A), onError = white, errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
    )
}

private fun themed(light: Pal, dark: Pal) = scheme(light, false) to scheme(dark, true)

/** Each entry is one selectable theme: both colour schemes and its board. Add a theme by adding an entry. */
enum class ThemeChoice(val label: String, val light: ColorScheme, val dark: ColorScheme, val board: BoardColors) {
    ClubRoom("Club room", LightColorScheme, DarkColorScheme, ClubBoardColors),
    Sage("Sage",
        scheme(Pal(0x4F6F52, 0xD4E4CF, 0x566B49, 0xE1EAD3, 0x7A6A4F, 0xEFE3CD, 0xF4F7F0, 0xDFE5D8, 0x737C6E, 0xC3CBBC, 0x1A1E19), false),
        scheme(Pal(0xA9C8A3, 0x38503B, 0xBCCDB0, 0x3F4F36, 0xD6C6A2, 0x54472F, 0x121512, 0x3B4238, 0x8A9385, 0x3B4238, 0xE2E6DD), true),
        board(0xEEF0DF, 0x7A9273, 0xD9B536, 0x39D1E6, 0x3D493A, 0xF4F5EA)),
    Lavender("Lavender",
        scheme(Pal(0x6A4FA3, 0xE6DDFA, 0x75609A, 0xEBDFF7, 0x9A4F7C, 0xF8DCEB, 0xFAF7FD, 0xE8E1F0, 0x7C7389, 0xCEC6DA, 0x1D1A24), false),
        scheme(Pal(0xCDBBF5, 0x4B3578, 0xD3C2EA, 0x4F3F6B, 0xF0B3D4, 0x6B3550, 0x151219, 0x433D4F, 0x948CA3, 0x433D4F, 0xE8E3EF), true),
        board(0xEEE8F8, 0x917EBC, 0xD9B536, 0x33CCB0, 0x493F5E, 0xF1ECF9)),
    Ocean("Ocean",
        scheme(Pal(0x1D6A8C, 0xCDE8F5, 0x3F6B7E, 0xD6E8EF, 0x2F7F77, 0xCDEFEA, 0xF3F9FC, 0xDCE7EC, 0x69808A, 0xBCCBD2, 0x14202A), false),
        scheme(Pal(0x8FCDEA, 0x124E68, 0xA9CCDB, 0x2B4D5C, 0x8FD6CC, 0x17504A, 0x0E1519, 0x34464E, 0x82979F, 0x34464E, 0xDDE8ED), true),
        board(0xE3EEF3, 0x5F8FA8, 0xD9B536, 0xCC3373, 0x304854, 0xE8F1F5)),
    Sand("Sand",
        scheme(Pal(0x8A5A2B, 0xF5E1C8, 0x7A6A45, 0xEFE5C9, 0xA14F3C, 0xF8DCD3, 0xFBF6EE, 0xEBE1D1, 0x857965, 0xD3C8B3, 0x231C14), false),
        scheme(Pal(0xE6B988, 0x5C3A14, 0xD8C8A0, 0x54492A, 0xF0B0A0, 0x6A3226, 0x17130E, 0x4A4234, 0x9A8F7A, 0x4A4234, 0xEAE2D5), true),
        board(0xF1E4CC, 0xA57E53, 0xCCAA33, 0x296AA6, 0x523F2A, 0xF4E9D6)),
    Rose("Rose",
        scheme(Pal(0xA13F5B, 0xFADCE4, 0x8A5560, 0xF6DFE2, 0x8F5A2E, 0xF8E2CC, 0xFEF7F8, 0xEEDFE2, 0x867176, 0xD8C4C9, 0x25191C), false),
        scheme(Pal(0xF2A9BF, 0x6E2641, 0xE6B8C0, 0x5A3139, 0xEDBB8E, 0x5B3612, 0x171113, 0x4F3F44, 0x9C868C, 0x4F3F44, 0xF0E3E6), true),
        board(0xF6E6E8, 0xB77688, 0xCCAF47, 0x296AA6, 0x5B3B44, 0xF8EDEE)),
    Slate("Slate",
        scheme(Pal(0x4A5A6A, 0xDCE3EA, 0x5E6670, 0xE3E6EA, 0x586A8F, 0xDDE4F3, 0xF5F6F8, 0xE1E4E8, 0x757B84, 0xC5CAD1, 0x1A1D21), false),
        scheme(Pal(0xB4C4D6, 0x34424F, 0xC2C8D0, 0x3F454D, 0xB8C6EA, 0x3B4A6E, 0x121417, 0x3D434A, 0x8A919B, 0x3D434A, 0xE3E6EA), true),
        board(0xDDE1E6, 0x71808F, 0xCCAA33, 0xB22D65, 0x384048, 0xDDE1E6));

    val key: String get() = name

    fun scheme(dark: Boolean) = if (dark) this.dark else light

    companion object {
        /** Unknown or missing stored names fall back to the original theme. */
        fun fromKey(key: String?) = entries.firstOrNull { it.name == key } ?: ClubRoom
    }
}
