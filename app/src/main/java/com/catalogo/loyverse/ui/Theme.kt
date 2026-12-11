package com.catalogo.loyverse.ui

import android.graphics.Typeface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.catalogo.loyverse.R

/** Paleta del diseño web: blanco, gris cálido y azul de énfasis (#0070D1). */
@Immutable
data class AppColors(
    val bg: Color, val card: Color, val ink: Color, val ink2: Color, val mut: Color,
    val soft: Color, val soft2: Color, val line: Color, val acc: Color, val acc2: Color,
    val bad: Color, val ok: Color, val okInk: Color, val eq: Color, val eqInk: Color, val badBg: Color,
    val hit: Color, val dark: Boolean,
    val field: Color, val line2: Color, val accSoft: Color, val warn: Color, val warnInk: Color
)

val LightColors = AppColors(
    bg = Color(0xFFFFFFFF), card = Color(0xFFFFFFFF), ink = Color(0xFF5B5958), ink2 = Color(0xFF3F3D3C),
    mut = Color(0xFF8B8786), soft = Color(0xFFF7F6F4), soft2 = Color(0xFFF2F2F3), line = Color(0xFFE6E2DE),
    acc = Color(0xFF0070D1), acc2 = Color(0xFF0058A8), bad = Color(0xFFA04A2C), ok = Color(0xFFEAF0E4),
    okInk = Color(0xFF4F6B3C), eq = Color(0xFFF6EFDC), eqInk = Color(0xFF7D6420), badBg = Color(0xFFF6E4DC),
    hit = Color(0xFFE3EFFB), dark = false,
    field = Color(0xFFF6F8FB), line2 = Color(0xFFC5CCD6), accSoft = Color(0xFFE8F1FB), warn = Color(0xFFFBEFD5), warnInk = Color(0xFF7A5300)
)

val DarkColors = AppColors(
    bg = Color(0xFF1E1C1B), card = Color(0xFF232120), ink = Color(0xFFE7E2DD), ink2 = Color(0xFFF4EFEA),
    mut = Color(0xFFA9A3A0), soft = Color(0xFF262322), soft2 = Color(0xFF2C2928), line = Color(0xFF3A3634),
    acc = Color(0xFF0070D1), acc2 = Color(0xFF5AA9FF), bad = Color(0xFFF0A68C), ok = Color(0xFF26301F),
    okInk = Color(0xFFA9CF8F), eq = Color(0xFF373020), eqInk = Color(0xFFE3CC8A), badBg = Color(0xFF3D241C),
    hit = Color(0xFF14304D), dark = true,
    field = Color(0xFF2C2F35), line2 = Color(0xFF5A5F68), accSoft = Color(0xFF16314F), warn = Color(0xFF3F3216), warnInk = Color(0xFFF2CE7E)
)

val LocalColors = staticCompositionLocalOf { LightColors }
val LocalFont = staticCompositionLocalOf<FontFamily> { FontFamily.SansSerif }

val FONT_OPTIONS: List<Pair<String, String>> = listOf(
    "jost" to "Jost (geométrica, como la web)",
    "inter" to "Inter",
    "sistema" to "Roboto (del sistema)",
    "condensada" to "Condensada",
    "serif" to "Serif (clásica)",
    "mono" to "Monoespaciada"
)

/** Tamaños de texto disponibles (multiplican el tamaño del sistema). */
/** Densidad de toda la interfaz: dos más compactas, la actual (normal) y una más amplia. */
val UI_SCALES: List<Pair<Double, String>> = listOf(
    0.8 to "Muy compacta", 0.9 to "Compacta", 1.0 to "Normal", 1.1 to "Amplia"
)

val FONT_SCALES: List<Pair<Double, String>> = listOf(
    0.78 to "Muy pequeño", 0.85 to "Pequeño", 0.92 to "Normal", 1.0 to "Grande", 1.1 to "Muy grande"
)

fun fontFamily(key: String): FontFamily = when (key) {
    "jost" -> FontFamily(
        Font(R.font.jost_regular, FontWeight.Normal),
        Font(R.font.jost_medium, FontWeight.Medium),
        Font(R.font.jost_semibold, FontWeight.SemiBold),
        Font(R.font.jost_bold, FontWeight.Bold)
    )
    "inter" -> FontFamily(
        Font(R.font.inter_regular, FontWeight.Normal),
        Font(R.font.inter_medium, FontWeight.Medium),
        Font(R.font.inter_semibold, FontWeight.SemiBold),
        Font(R.font.inter_bold, FontWeight.Bold)
    )
    "condensada" -> FontFamily(Typeface.create("sans-serif-condensed", Typeface.NORMAL))
    "serif" -> FontFamily.Serif
    "mono" -> FontFamily.Monospace
    else -> FontFamily.SansSerif
}

@Composable
fun AppTheme(dark: Boolean, font: String, fontScale: Double = 0.92, uiScale: Double = 1.0, content: @Composable () -> Unit) {
    val colors = if (dark) DarkColors else LightColors
    val scheme = if (dark) {
        darkColorScheme(
            primary = colors.acc, onPrimary = Color.White, background = colors.bg, surface = colors.card,
            onBackground = colors.ink2, onSurface = colors.ink2, outline = colors.line, surfaceVariant = colors.soft,
            surfaceContainer = colors.card, surfaceContainerHigh = colors.card, surfaceContainerHighest = colors.field
        )
    } else {
        lightColorScheme(
            primary = colors.acc, onPrimary = Color.White, background = colors.bg, surface = colors.card,
            onBackground = colors.ink2, onSurface = colors.ink2, outline = colors.line, surfaceVariant = colors.soft,
            surfaceContainer = colors.card, surfaceContainerHigh = colors.card, surfaceContainerHighest = colors.field
        )
    }
    val family = remember(font) { fontFamily(font) }
    val d = LocalDensity.current
    // uiScale compacta (o agranda) toda la interfaz: medidas, botones y textos a la vez
    val density = Density(d.density * uiScale.toFloat(), d.fontScale * fontScale.toFloat())
    CompositionLocalProvider(LocalColors provides colors, LocalFont provides family, LocalDensity provides density) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
