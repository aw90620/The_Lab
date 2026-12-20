@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.hybridsix.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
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

val LightPalette = Palette(
    bg = Color(0xFFE6E8E5), card = Color(0xFFF4F5F2), ink = Color(0xFF14181B), mute = Color(0xFF59646C), line = Color(0xFFC6CCC8),
    acc = Color(0xFFC3301D), accInk = Color.White, run = Color(0xFF1D5C88), ok = Color(0xFF2B7A4B), warn = Color(0xFFA86A12), inset = Color(0xFFE9ECE8),
)
val DarkPalette = Palette(
    bg = Color(0xFF0F1316), card = Color(0xFF171D21), ink = Color(0xFFE8ECEA), mute = Color(0xFF8A969E), line = Color(0xFF2A333A),
    acc = Color(0xFFFF5B45), accInk = Color(0xFF1A0A07), run = Color(0xFF74B7E4), ok = Color(0xFF62C48C), warn = Color(0xFFE5AC40), inset = Color(0xFF1E262B),
)

val LocalPalette = staticCompositionLocalOf { LightPalette }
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
fun HybridTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val p = if (dark) DarkPalette else LightPalette
    val scheme = if (dark) darkColorScheme(primary = p.acc, background = p.bg, surface = p.card, onBackground = p.ink, onSurface = p.ink, outline = p.line)
    else lightColorScheme(primary = p.acc, background = p.bg, surface = p.card, onBackground = p.ink, onSurface = p.ink, outline = p.line)
    androidx.compose.runtime.CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
