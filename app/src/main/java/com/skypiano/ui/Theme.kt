package com.skypiano.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// 光遇风格配色：暮色天空蓝 + 暖金点缀
val SkyBlue = Color(0xFF3E7BD6)
val SkyBlueLight = Color(0xFF7FB0F0)
val SkyGold = Color(0xFFF2B84B)
val SkyGoldDeep = Color(0xFFD99A2B)
val SkyGreen = Color(0xFF3FA776)
val SkyWarn = Color(0xFFE08A2C)
val SkyCream = Color(0xFFFBF7EF)
val SkyInk = Color(0xFF1F2D3D)

private val LightColors = lightColorScheme(
    primary = SkyBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE9FF),
    onPrimaryContainer = Color(0xFF12305C),
    secondary = SkyGoldDeep,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFEBC4),
    onSecondaryContainer = Color(0xFF4A3208),
    tertiary = SkyGreen,
    background = Color(0xFFEEF4FF),
    onBackground = SkyInk,
    surface = Color(0xFFFDFEFF),
    onSurface = SkyInk,
    surfaceVariant = Color(0xFFE7EEF9),
    onSurfaceVariant = Color(0xFF51627A),
    outline = Color(0xFF8A9AB0),
    outlineVariant = Color(0xFFD3DEEC),
    error = Color(0xFFD9534F)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8FC1FF),
    onPrimary = Color(0xFF0B2540),
    primaryContainer = Color(0xFF1E3A5F),
    onPrimaryContainer = Color(0xFFD6E6FF),
    secondary = SkyGold,
    onSecondary = Color(0xFF3A2A05),
    secondaryContainer = Color(0xFF3D3219),
    onSecondaryContainer = Color(0xFFFFE6B3),
    tertiary = Color(0xFF7FD3A6),
    background = Color(0xFF0E1620),
    onBackground = Color(0xFFE6EDF5),
    surface = Color(0xFF16212E),
    onSurface = Color(0xFFE6EDF5),
    surfaceVariant = Color(0xFF223142),
    onSurfaceVariant = Color(0xFFA9B9CC),
    outline = Color(0xFF6F8197),
    outlineVariant = Color(0xFF2D3E52),
    error = Color(0xFFFF8A80)
)

private val SkyShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

/** 页面背景渐变：顶部天蓝 → 中部浅蓝 → 底部暖白 */
@Composable
fun skyBackgroundBrush(): Brush {
    return if (isSystemInDarkTheme()) {
        Brush.verticalGradient(listOf(Color(0xFF0E1620), Color(0xFF13202E), Color(0xFF0E1620)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFFDCEAFF), Color(0xFFEEF4FF), SkyCream))
    }
}

/** 头部 Hero 渐变（暮色天空蓝） */
fun skyHeroBrush(): Brush = Brush.linearGradient(
    colors = listOf(Color(0xFF3E7BD6), Color(0xFF5E97E8), Color(0xFF7FB0F0))
)

@Composable
fun SkyPianoTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        shapes = SkyShapes,
        content = content
    )
}
