package com.zenfrogstudio.zswitch.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.zenfrogstudio.zswitch.R

/** The Z3n colors, as in ZNote. */
@Immutable
data class Shades(
    val isDark: Boolean, val ground: Color, val card: Color, val stripe: Color, val field: Color, val text: Color, val muted: Color,
    val accent: Color, val onAccent: Color, val good: Color, val warn: Color, val bad: Color,
)

private val light = Shades(false, Color(0xFFEDF2F4), Color.White, Color(0xFFF4F7F9), Color(0xFFF4F7F9), Color(0xFF17232A), Color(0xFF52626B), Color(0xFF1A7E94), Color.White, Color(0xFF1F7A45), Color(0xFF8F5B00), Color(0xFFB3303A))
private val dark = Shades(true, Color(0xFF0F1518), Color(0xFF192125), Color(0xFF1E282D), Color(0xFF202A2F), Color(0xFFE8EEF0), Color(0xFFA0B0B7), Color(0xFF5DBDD3), Color(0xFF08222A), Color(0xFF7BD19D), Color(0xFFF0C05A), Color(0xFFF59AA0))

private val current = staticCompositionLocalOf { light }
val shades: Shades
    @Composable get() = current.current

private val sansation = FontFamily(Font(R.font.sansation_regular, FontWeight.Normal), Font(R.font.sansation_bold, FontWeight.Bold))

object Type {
    val title = TextStyle(fontFamily = sansation, fontWeight = FontWeight.Bold, fontSize = 25.sp, lineHeight = 32.sp)
    val heading = TextStyle(fontFamily = sansation, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 27.sp)
    val body = TextStyle(fontSize = 16.sp, lineHeight = 24.sp)
    val strong = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
    val small = TextStyle(fontSize = 13.sp, lineHeight = 18.sp)
}

@Composable
fun ZTheme(content: @Composable () -> Unit) {
    val shades = if (isSystemInDarkTheme()) dark else light
    val scheme = (if (shades.isDark) darkColorScheme() else lightColorScheme()).copy(
        primary = shades.accent, onPrimary = shades.onAccent, background = shades.ground, onBackground = shades.text,
        surface = shades.card, onSurface = shades.text, surfaceVariant = shades.stripe, onSurfaceVariant = shades.muted, outline = shades.muted, error = shades.bad,
    )
    CompositionLocalProvider(current provides shades) {
        MaterialTheme(colorScheme = scheme, typography = Typography(bodyLarge = Type.body, bodyMedium = Type.body, bodySmall = Type.small, titleLarge = Type.heading, labelLarge = Type.strong), content = content)
    }
}
