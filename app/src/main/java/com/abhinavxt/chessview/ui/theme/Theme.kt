package com.abhinavxt.chessview.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

// Dynamic colour is off on purpose: result and board colours are tuned against these surfaces.
@Composable
fun ChessviewTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(
        LocalResultColors provides if (darkTheme) DarkResultColors else LightResultColors,
        LocalClassificationColors provides if (darkTheme) DarkClassificationColors else LightClassificationColors,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
            typography = Typography,
            shapes = Shapes,
            content = content
        )
    }
}
