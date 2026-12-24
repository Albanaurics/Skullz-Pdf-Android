package com.skullz.pdf.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Exact monochrome OLED dark palette mirrored from desktop Skullz PDF (config.rs).
 */
object SkullzColors {
    val Background = Color(0xFF0D0D0D)
    val Surface = Color(0xFF141414)
    val SurfaceElevated = Color(0xFF1C1C1C)
    val Border = Color(0xFF2A2A2A)
    val Highlight = Color(0xFF2E2E2E)
    val TextPrimary = Color(0xFFE5E5E5)
    val TextBright = Color(0xFFFFFFFF)
    val TextMuted = Color(0xFFA3A3A3)
    val TextSubtle = Color(0xFF6B6B6B)
    val Accent = Color(0xFFE5E5E5)
    val Danger = Color(0xFFEF4444)
    val SearchBadge = Color(0x40FFFFFF)
}

private val SkullzColorScheme = darkColorScheme(
    primary = SkullzColors.TextBright,
    onPrimary = SkullzColors.Background,
    secondary = SkullzColors.TextMuted,
    onSecondary = SkullzColors.Background,
    background = SkullzColors.Background,
    onBackground = SkullzColors.TextPrimary,
    surface = SkullzColors.Surface,
    onSurface = SkullzColors.TextPrimary,
    surfaceVariant = SkullzColors.SurfaceElevated,
    onSurfaceVariant = SkullzColors.TextMuted,
    outline = SkullzColors.Border,
    error = SkullzColors.Danger
)

private val SkullzTypography = Typography(
    titleLarge = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        letterSpacing = (-0.5).sp,
        color = SkullzColors.TextBright
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        color = SkullzColors.TextBright
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        color = SkullzColors.TextPrimary
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        color = SkullzColors.TextMuted
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 0.2.sp,
        color = SkullzColors.TextMuted
    )
)

@Composable
fun SkullzPdfTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SkullzColorScheme,
        typography = SkullzTypography,
        content = content
    )
}
