package com.abhinavxt.chessview.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private fun contrast(a: Color, b: Color): Float {
    val hi = maxOf(a.luminance(), b.luminance()); val lo = minOf(a.luminance(), b.luminance())
    return (hi + 0.05f) / (lo + 0.05f)
}

private class MapStore(val m: MutableMap<String, Any> = mutableMapOf()) : KeyValueStore {
    override fun getString(key: String) = m[key] as String?
    override fun putString(key: String, value: String) { m[key] = value }
    override fun getBoolean(key: String, default: Boolean) = m[key] as Boolean? ?: default
    override fun putBoolean(key: String, value: Boolean) { m[key] = value }
}

class ThemeChoiceTest {
    private fun pairs(s: ColorScheme) = mapOf(
        "onSurface/surface" to (s.onSurface to s.surface),
        "onSurface/background" to (s.onBackground to s.background),
        "onSurface/containerLow" to (s.onSurface to s.surfaceContainerLow),
        "onSurface/container" to (s.onSurface to s.surfaceContainer),
        "onSurface/containerHighest" to (s.onSurface to s.surfaceContainerHighest),
        "onSurfaceVariant/surfaceVariant" to (s.onSurfaceVariant to s.surfaceVariant),
        "onSurfaceVariant/surface" to (s.onSurfaceVariant to s.surface),
        "onPrimary/primary" to (s.onPrimary to s.primary),
        "onSecondary/secondary" to (s.onSecondary to s.secondary),
        "onTertiary/tertiary" to (s.onTertiary to s.tertiary),
        "onPrimaryContainer/primaryContainer" to (s.onPrimaryContainer to s.primaryContainer),
        "onSecondaryContainer/secondaryContainer" to (s.onSecondaryContainer to s.secondaryContainer),
        "onTertiaryContainer/tertiaryContainer" to (s.onTertiaryContainer to s.tertiaryContainer),
        "primary/surface" to (s.primary to s.surface),
        "onError/error" to (s.onError to s.error),
    )

    @Test fun everyThemeIsReadable() {
        val bad = mutableListOf<String>()
        for (t in ThemeChoice.entries) for (dark in listOf(false, true)) for ((name, p) in pairs(t.scheme(dark))) {
            val r = contrast(p.first, p.second)
            if (r < 4.5f) bad += "${t.label} dark=$dark $name = $r"
        }
        assertTrue(bad.joinToString("; "), bad.isEmpty())
    }

    private fun over(top: Color, base: Color) = top.compositeOver(base)

    @Test fun boardsAreReadable() {
        val bad = mutableListOf<String>()
        for (t in ThemeChoice.entries) {
            val b = t.board
            fun chk(name: String, r: Float, min: Float) { if (r < min) bad += "${t.label} $name = $r < $min" }
            chk("squares", contrast(b.light, b.dark), 2.6f)
            chk("coordOnLight", contrast(b.coordOnLight, b.light), 3f)
            chk("coordOnDark", contrast(b.coordOnDark, b.dark), 3f)
            for ((n, o) in listOf("lastMove" to b.lastMove, "selection" to b.selection)) for ((sn, sq) in listOf("light" to b.light, "dark" to b.dark))
                chk("$n on $sn", contrast(over(o, sq), sq), 1.3f)
        }
        assertTrue(bad.joinToString("; "), bad.isEmpty())
    }

    @Test fun unknownThemeFallsBack() {
        assertEquals(ThemeChoice.ClubRoom, ThemeChoice.fromKey("Mauve"))
        assertEquals(ThemeChoice.ClubRoom, ThemeChoice.fromKey(null))
        assertEquals(Appearance.System, Appearance.fromKey("???"))
        assertEquals(ThemeChoice.ClubRoom, AppSettings(MapStore(mutableMapOf("theme" to "Gone"))).theme.value)
    }

    @Test fun settingsRoundTrip() {
        val store = MapStore()
        val a = AppSettings(store)
        assertEquals(ThemeChoice.ClubRoom, a.theme.value)
        assertEquals(false, a.deepAnalysis.value)
        a.setTheme(ThemeChoice.Ocean); a.setAppearance(Appearance.Dark); a.setDeepAnalysis(true)
        val b = AppSettings(store)
        assertEquals(ThemeChoice.Ocean, b.theme.value)
        assertEquals(Appearance.Dark, b.appearance.value)
        assertEquals(true, b.deepAnalysis.value)
    }
}
