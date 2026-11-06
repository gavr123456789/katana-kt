package com.github.gavr123456789.katana.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// simple named themes for the app
enum class AppTheme(
    val id: String,
    val label: String,
    val scheme: ColorScheme
) {
    KATANA_ORANGE(
        id = "katana_orange",
        label = "Katana orange",
        scheme = darkColorScheme(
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
            inversePrimary = Color(0xFFF2A65A)
        )
    ),
    LIGHT_MACOS(
        id = "light_macos",
        label = "Light",
        scheme = lightColorScheme(
            primary = Color(0xFF007AFF),
            onPrimary = Color(0xFFFFFFFF),

            primaryContainer = Color(0xFFD8E7FA),
            onPrimaryContainer = Color(0xFF0B3D70),

            secondary = Color(0xFF8E8E93),
            onSecondary = Color(0xFFFFFFFF),

            background = Color(0xFFECECEC),
            onBackground = Color(0xFF1D1D1F),

            surface = Color(0xFFFAFAFA),
            onSurface = Color(0xFF1D1D1F),

            surfaceVariant = Color(0xFFE4E4E6),
            onSurfaceVariant = Color(0xFF55555A),

            error = Color(0xFFD32F2F),
            onError = Color(0xFFFFFFFF),

            inverseSurface = Color(0xFF3A3A3C),
            inverseOnSurface = Color(0xFFF2F2F2),
            inversePrimary = Color(0xFF6FB1FF)
        )
    ),
    DARK_MACOS(
        id = "dark_macos",
        label = "Dark",
        scheme = darkColorScheme(
            primary = Color(0xFF0A84FF),
            onPrimary = Color(0xFFFFFFFF),

            primaryContainer = Color(0xFF2C3B4E),
            onPrimaryContainer = Color(0xFFA9D2FF),

            secondary = Color(0xFF98989D),
            onSecondary = Color(0xFF1E1E20),

            background = Color(0xFF1E1E20),
            onBackground = Color(0xFFE8E8EA),

            surface = Color(0xFF262628),
            onSurface = Color(0xFFE8E8EA),

            surfaceVariant = Color(0xFF2E2E30),
            onSurfaceVariant = Color(0xFFA8A8AC),

            error = Color(0xFFFF6B6B),
            onError = Color(0xFF2A0000),

            inverseSurface = Color(0xFFE8E8EA),
            inverseOnSurface = Color(0xFF1E1E20),
            inversePrimary = Color(0xFF0A84FF)
        )
    ),
    SOLARIZED_LIGHT(
        id = "solarized_light",
        label = "Solarized light",
        scheme = lightColorScheme(
            primary = Color(0xFF268BD2),
            onPrimary = Color(0xFFFDF6E3),

            primaryContainer = Color(0xFFD8EAF3),
            onPrimaryContainer = Color(0xFF073642),

            secondary = Color(0xFF6C71C4),
            onSecondary = Color(0xFFFDF6E3),

            background = Color(0xFFFDF6E3),
            onBackground = Color(0xFF657B83),

            surface = Color(0xFFEEE8D5),
            onSurface = Color(0xFF657B83),

            surfaceVariant = Color(0xFFE4DDC8),
            onSurfaceVariant = Color(0xFF586E75),

            error = Color(0xFFDC322F),
            onError = Color(0xFFFDF6E3),

            inverseSurface = Color(0xFF073642),
            inverseOnSurface = Color(0xFFEEE8D5),
            inversePrimary = Color(0xFF268BD2)
        )
    ),
    SOLARIZED_DARK(
        id = "solarized_dark",
        label = "Solarized dark",
        scheme = darkColorScheme(
            primary = Color(0xFF268BD2),
            onPrimary = Color(0xFF002B36),

            primaryContainer = Color(0xFF0A3A4D),
            onPrimaryContainer = Color(0xFFC4E3F5),

            secondary = Color(0xFF859900),
            onSecondary = Color(0xFF002B36),

            background = Color(0xFF002B36),
            onBackground = Color(0xFF93A1A1),

            surface = Color(0xFF073642),
            onSurface = Color(0xFF93A1A1),

            surfaceVariant = Color(0xFF0B4452),
            onSurfaceVariant = Color(0xFF839496),

            error = Color(0xFFDC322F),
            onError = Color(0xFFFDF6E3),

            inverseSurface = Color(0xFFEEE8D5),
            inverseOnSurface = Color(0xFF073642),
            inversePrimary = Color(0xFF268BD2)
        )
    ),
    GRUVBOX_DARK(
        id = "gruvbox_dark",
        label = "Gruvbox dark",
        scheme = darkColorScheme(
            primary = Color(0xFFFE8019),
            onPrimary = Color(0xFF282828),

            primaryContainer = Color(0xFF504945),
            onPrimaryContainer = Color(0xFFFABD2F),

            secondary = Color(0xFF8EC07C),
            onSecondary = Color(0xFF282828),

            background = Color(0xFF282828),
            onBackground = Color(0xFFEBDBB2),

            surface = Color(0xFF3C3836),
            onSurface = Color(0xFFEBDBB2),

            surfaceVariant = Color(0xFF45403D),
            onSurfaceVariant = Color(0xFFBDAE93),

            error = Color(0xFFFB4934),
            onError = Color(0xFF282828),

            inverseSurface = Color(0xFFEBDBB2),
            inverseOnSurface = Color(0xFF282828),
            inversePrimary = Color(0xFFFE8019)
        )
    ),
    NORD(
        id = "nord",
        label = "Nord",
        scheme = darkColorScheme(
            primary = Color(0xFF88C0D0),
            onPrimary = Color(0xFF2E3440),

            primaryContainer = Color(0xFF4C566A),
            onPrimaryContainer = Color(0xFFECEFF4),

            secondary = Color(0xFFA3BE8C),
            onSecondary = Color(0xFF2E3440),

            background = Color(0xFF2E3440),
            onBackground = Color(0xFFE5E9F0),

            surface = Color(0xFF3B4252),
            onSurface = Color(0xFFE5E9F0),

            surfaceVariant = Color(0xFF434C5E),
            onSurfaceVariant = Color(0xFFD8DEE9),

            error = Color(0xFFBF616A),
            onError = Color(0xFFECEFF4),

            inverseSurface = Color(0xFFECEFF4),
            inverseOnSurface = Color(0xFF2E3440),
            inversePrimary = Color(0xFF88C0D0)
        )
    );

    companion object {
        fun fromId(id: String?): AppTheme =
            entries.firstOrNull { it.id == id } ?: KATANA_ORANGE
    }
}
