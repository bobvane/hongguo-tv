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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/** Apple TV 风格设计 token（两套：白色 Apple TV 浅色 / 黑色 Apple TV 深色）。 */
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

/** 白色主题（Apple TV 浅色外观）：白底 + 白色玻璃 + 轻阴影。 */
val LightColors = TvColors(
    bg = Color(0xFFFFFFFF), bg2 = Color(0xFFECECF0), surface = Color(0xFFFFFFFF), surface2 = Color(0xFFF2F2F5),
    text = Color(0xFF141519), text2 = Color(0xFF5A5C63), text3 = Color(0xFF8A8C94),
    chip = Color(0x0F141519), chipFg = Color(0xFF2B2F38),
    inverse = Color(0xFF141519), inverseFg = Color(0xFFFFFFFF),
    line = Color(0x26141519), ring = Color(0xFFFFFFFF), gold = Color(0xFFB8860B), accent = Color(0xFFD33941),
    scrim = Color(0xF2FFFFFF),
    dark = false,
    glass = Color(0xCCFFFFFF), glassBorder = Color(0xF2FFFFFF), focusRing = Color(0xFFFFFFFF)
)

/** 黑色主题（Apple TV 原生深色 / 播放页通用）：近黑底 + 彩色光晕 + 深色玻璃。 */
val DarkColors = TvColors(
    bg = Color(0xFF0A0A0E), bg2 = Color(0xFF111118), surface = Color(0xFF1C1C26), surface2 = Color(0xFF262632),
    text = Color(0xFFF5F5F7), text2 = Color(0xFFB9B9C2), text3 = Color(0xFF8E8E99),
    chip = Color(0x1AFFFFFF), chipFg = Color(0xFFEDEDF2),
    inverse = Color(0xFFFFFFFF), inverseFg = Color(0xFF111318),
    line = Color(0x26FFFFFF), ring = Color(0xFFFFFFFF), gold = Color(0xFFFFC53D), accent = Color(0xFFFF6B72),
    scrim = Color(0xD90A0A0E),
    dark = true,
    glass = Color(0x9E1C1C26), glassBorder = Color(0x24FFFFFF), focusRing = Color(0xFFFFFFFF)
)

val LocalTvColors = staticCompositionLocalOf { LightColors }

@Composable
fun TvTheme(theme: String, content: @Composable () -> Unit) {
    val c = if (theme == "dark") DarkColors else LightColors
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

/** Apple TV 风格背景：纵向渐变 + 三团柔和径向光晕（海报主色环境光）。 */
@Composable
fun AtvBackground(content: @Composable BoxScope.() -> Unit) {
    val c = LocalTvColors.current
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(c.bg, c.bg2)))) {
        Box(Modifier.fillMaxSize().drawBehind {
            val r = size.maxDimension * 0.62f
            val a1 = if (c.dark) 0.24f else 0.09f
            val a2 = if (c.dark) 0.20f else 0.07f
            val a3 = if (c.dark) 0.12f else 0.08f
            drawRect(Brush.radialGradient(listOf(c.accent.copy(alpha = a1), Color.Transparent), center = Offset(size.width * 0.16f, -size.height * 0.10f), radius = r))
            drawRect(Brush.radialGradient(listOf(Color(0xFF4A5AA0).copy(alpha = a2), Color.Transparent), center = Offset(size.width * 0.92f, size.height * 0.15f), radius = r * 0.9f))
            drawRect(Brush.radialGradient(listOf(Color(0xFFFFAA3C).copy(alpha = a3), Color.Transparent), center = Offset(size.width * 0.5f, size.height * 1.05f), radius = r))
        })
        content()
    }
}
