package com.github.gavr123456789.katana

import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import org.jetbrains.compose.ui.tooling.preview.Preview

@Composable
@Preview
fun App(onRequestDirectoryAccess: (((String) -> Unit) -> Unit)? = null) {
    val katanaBlackOrangeScheme = darkColorScheme(
        primary = Color(0xFFF2A65A),
        onPrimary = Color(0xFF141414),

        primaryContainer = Color(0xFF2B2B2B),
        onPrimaryContainer = Color(0xFFFFE3C4),

        secondary = Color(0xFFB0B0B0),
        onSecondary = Color(0xFF141414),

        background = Color(0xFF1E1E1E),
        onBackground = Color(0xFFEAEAEA),

        surface = Color(0xFF2A2A2A),
        onSurface = Color(0xFFEAEAEA),

        surfaceVariant = Color(0xFF303030),
        onSurfaceVariant = Color(0xFFD0D0D0),

        error = Color(0xFFE57373),
        onError = Color(0xFF2A0000),

        // snackbars and tooltips use inverse colors so keep them dark too
        inverseSurface = Color(0xFF3A3A3A),
        inverseOnSurface = Color(0xFFEAEAEA),
        inversePrimary = Color(0xFFF2A65A),
    )

    ColumnFinder(theme = katanaBlackOrangeScheme, onRequestDirectoryAccess = onRequestDirectoryAccess)
}