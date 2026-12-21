@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.hybridsix.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.hybridsix.app.R

/** The template's palette: concrete-grey page, one plate-red accent, blue for running. */
data class Palette(
    val bg: Color, val card: Color, val ink: Color, val mute: Color, val line: Color,
    val acc: Color, val accInk: Color, val run: Color, val ok: Color, val warn: Color, val inset: Color,
)

/** The wolf: near-black coat, amber eyes. One palette, whatever the system setting. */
val WolfPalette = Palette(
    bg = Color(0xFF0A0A0B), card = Color(0xFF141416), ink = Color(0xFFECE8E1), mute = Color(0xFF8C8780), line = Color(0xFF26262A),
    acc = Color(0xFFE8851C), accInk = Color(0xFF120800), run = Color(0xFF6FA7C7), ok = Color(0xFF5FB07A), warn = Color(0xFFD9A441), inset = Color(0xFF1C1C1F),
)
val DarkPalette = WolfPalette
/** Daylight wolf: warm bone background, charcoal text, the same amber. */
val LightPalette = Palette(
    bg = Color(0xFFF3EFE8), card = Color(0xFFFBF9F5), ink = Color(0xFF151416), mute = Color(0xFF6E6862), line = Color(0xFFD9D3CA),
    acc = Color(0xFFD9730F), accInk = Color(0xFFFFFFFF), run = Color(0xFF2E6E95), ok = Color(0xFF2F8A52), warn = Color(0xFFA86A12), inset = Color(0xFFEAE5DC),
)

val LocalPalette = staticCompositionLocalOf { WolfPalette }
val P: Palette @Composable get() = LocalPalette.current

private fun w(weight: Int) = FontVariation.Settings(FontVariation.weight(weight))

val Display = FontFamily(
    Font(R.font.big_shoulders_display, FontWeight.Bold, variationSettings = w(700)),
    Font(R.font.big_shoulders_display, FontWeight.ExtraBold, variationSettings = w(800)),
)
val Body = FontFamily(
    Font(R.font.ibm_plex_sans, FontWeight.Normal, variationSettings = w(400)),
    Font(R.font.ibm_plex_sans, FontWeight.Medium, variationSettings = w(500)),
    Font(R.font.ibm_plex_sans, FontWeight.SemiBold, variationSettings = w(600)),
)
val Mono = FontFamily(
    Font(R.font.ibm_plex_mono, FontWeight.Normal),
    Font(R.font.ibm_plex_mono_medium, FontWeight.Medium),
)

@Composable
fun HybridTheme(mode: String = "dark", content: @Composable () -> Unit) {
    val dark = when (mode) { "light" -> false; "system" -> androidx.compose.foundation.isSystemInDarkTheme(); else -> true }
    val p = if (dark) DarkPalette else LightPalette
    val scheme = if (dark) darkColorScheme(primary = p.acc, background = p.bg, surface = p.card, onBackground = p.ink, onSurface = p.ink, outline = p.line, surfaceContainer = p.card, surfaceContainerHigh = p.card)
    else androidx.compose.material3.lightColorScheme(primary = p.acc, background = p.bg, surface = p.card, onBackground = p.ink, onSurface = p.ink, outline = p.line, surfaceContainer = p.card, surfaceContainerHigh = p.card)
    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) androidx.compose.runtime.SideEffect {
        val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
        window.statusBarColor = p.card.toArgb(); window.navigationBarColor = p.bg.toArgb()
        androidx.core.view.WindowCompat.getInsetsController(window, view).apply { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark }
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
