package com.bobvane.hongguotv.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** 设计 token（对齐 design/mockup.html：白默认 / 灰可选；没有黑色主题）。 */
data class TvColors(
    val bg: Color, val bg2: Color, val surface: Color, val surface2: Color,
    val text: Color, val text2: Color, val text3: Color,
    val chip: Color, val chipFg: Color,
    val inverse: Color, val inverseFg: Color,
    val line: Color, val ring: Color, val gold: Color, val accent: Color,
    val scrim: Color
)

val LightColors = TvColors(
    bg = Color(0xFFFFFFFF), bg2 = Color(0xFFF4F4F6), surface = Color(0xFFFFFFFF), surface2 = Color(0xFFF2F2F5),
    text = Color(0xFF111318), text2 = Color(0xFF5A6070), text3 = Color(0xFF9AA0AC),
    chip = Color(0x0F111318), chipFg = Color(0xFF2B2F38),
    inverse = Color(0xFF111318), inverseFg = Color(0xFFFFFFFF),
    line = Color(0x1A111318), ring = Color(0xFFE5192B), gold = Color(0xFFB8860B), accent = Color(0xFFE5484D),
    scrim = Color(0xE6FFFFFF)
)

val GrayColors = TvColors(
    bg = Color(0xFFD5D5DA), bg2 = Color(0xFFCBCBD2), surface = Color(0xFFE6E6EA), surface2 = Color(0xFFDDDDE3),
    text = Color(0xFF101114), text2 = Color(0xFF434853), text3 = Color(0xFF777D8C),
    chip = Color(0x17111318), chipFg = Color(0xFF252932),
    inverse = Color(0xFF111318), inverseFg = Color(0xFFFFFFFF),
    line = Color(0x2B111318), ring = Color(0xFFE5192B), gold = Color(0xFF8A6508), accent = Color(0xFFD23A3F),
    scrim = Color(0xE6D5D5DA)
)

/** 播放页专用暗色 palette：焦点环用琥珀黄，在黑底/画面上最显眼。 */
val DarkColors = TvColors(
    bg = Color(0xFF000000), bg2 = Color(0xFF14171E), surface = Color(0xFF14171E), surface2 = Color(0xFF1E222B),
    text = Color(0xFFFFFFFF), text2 = Color(0xFFD6D8DD), text3 = Color(0xFF9AA0AC),
    chip = Color(0x40FFFFFF), chipFg = Color(0xFFFFFFFF),
    inverse = Color(0xFFFFFFFF), inverseFg = Color(0xFF111318),
    line = Color(0x33FFFFFF), ring = Color(0xFFFFD60A), gold = Color(0xFFFFC53D), accent = Color(0xFFFF4D4F),
    scrim = Color(0xCC000000)
)

val LocalTvColors = staticCompositionLocalOf { LightColors }

@Composable
fun TvTheme(theme: String, content: @Composable () -> Unit) {
    val c = if (theme == "gray") GrayColors else LightColors
    CompositionLocalProvider(LocalTvColors provides c) {
        MaterialTheme(
            colorScheme = lightColorScheme(
                primary = c.text, onPrimary = c.inverseFg,
                background = c.bg, onBackground = c.text,
                surface = c.surface, onSurface = c.text
            ),
            content = content
        )
    }
}
