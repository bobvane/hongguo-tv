package com.bobvane.hongguotv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/** Apple 风格设计 token（两套：灰色 = Apple 浅色/系统灰 / 黑色 = Apple 深色），全部使用 Apple 系统色标准。 */
data class TvColors(
    val bg: Color, val bg2: Color, val surface: Color, val surface2: Color,
    val text: Color, val text2: Color, val text3: Color,
    val chip: Color, val chipFg: Color,
    val inverse: Color, val inverseFg: Color,
    val line: Color, val ring: Color, val gold: Color, val accent: Color,
    val scrim: Color,
    val dark: Boolean = false,
    val glass: Color = Color(0xCCFFFFFF),
    val glassBorder: Color = Color(0xF2FFFFFF),
    val focusRing: Color = Color.White
)

/** Apple TV 中灰影院感浅色主题（中性 #EAE9EE→#D9D8DF→#CECED5 渐变 + 58% 白玻璃；文字 #17181C）。 */
val GrayColors = TvColors(
    bg = Color(0xFFEAE9EE), bg2 = Color(0xFFD9D8DF), surface = Color(0xFFFBFBFD), surface2 = Color(0xFFE5E5EA),
    text = Color(0xFF17181C), text2 = Color(0xFF5A5C63), text3 = Color(0xFF696B74),
    chip = Color(0x29787880), chipFg = Color(0xFF1C1C1E),
    inverse = Color(0xFF1C1C1E), inverseFg = Color(0xFFFFFFFF),
    line = Color(0x3317181C), ring = Color(0xFFC6C6C8), gold = Color(0xFFFF9500), accent = Color(0xFFFF3B30),
    scrim = Color(0xCCEAE9EE),
    dark = false,
    glass = Color(0x94FFFFFF), glassBorder = Color(0xC7FFFFFF), focusRing = Color.White
)

/** 黑色主题（Apple 深色外观 / systemBackground #000000 + secondarySystemBackground #1C1C1E，强调色 systemRed #FF453A）。 */
val DarkColors = TvColors(
    bg = Color(0xFF000000), bg2 = Color(0xFF1C1C1E), surface = Color(0xFF1C1C1E), surface2 = Color(0xFF2C2C2E),
    text = Color(0xFFFFFFFF), text2 = Color(0x99EBEBF5), text3 = Color(0x4DEBEBF5),
    chip = Color(0x52787880), chipFg = Color(0xFFFFFFFF),
    inverse = Color(0xFFFFFFFF), inverseFg = Color(0xFF000000),
    line = Color(0x99545458), ring = Color(0xFF48484A), gold = Color(0xFFFF9F0A), accent = Color(0xFFFF453A),
    scrim = Color(0xF2000000),
    dark = true,
    glass = Color(0xD91C1C1E), glassBorder = Color(0x1FFFFFFF), focusRing = Color(0xFFFFFFFF)
)

val LocalTvColors = staticCompositionLocalOf { GrayColors }

@Composable
fun TvTheme(theme: String, content: @Composable () -> Unit) {
    val c = if (theme == "dark") DarkColors else GrayColors
    CompositionLocalProvider(LocalTvColors provides c) {
        MaterialTheme(
            colorScheme = if (c.dark) darkColorScheme(
                primary = c.accent, onPrimary = Color.White,
                background = c.bg, onBackground = c.text,
                surface = c.surface, onSurface = c.text
            ) else lightColorScheme(
                primary = c.accent, onPrimary = Color.White,
                background = c.bg, onBackground = c.text,
                surface = c.surface, onSurface = c.text
            ),
            content = content
        )
    }
}

/** Apple TV 中灰影院感背景：浅色中性中灰渐变，深色近黑渐变，无彩色光晕。 */
@Composable
fun AtvBackground(content: @Composable BoxScope.() -> Unit) {
    val c = LocalTvColors.current
    val grad = if (c.dark)
        Brush.verticalGradient(listOf(Color(0xFF000000), Color(0xFF0A0A0E), Color(0xFF07070A)))
    else
        Brush.verticalGradient(listOf(Color(0xFFEAE9EE), Color(0xFFD9D8DF), Color(0xFFCECED5)))
    Box(Modifier.fillMaxSize().background(grad)) { content() }
}
