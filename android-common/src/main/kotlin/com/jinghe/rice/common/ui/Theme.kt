package com.jinghe.rice.common.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object JingheColors {
    val RiceGreen = Color(0xFF486B3A)
    val DeepGreen = Color(0xFF243B22)
    val Sprout = Color(0xFF7C9A62)
    val WarmRice = Color(0xFFF5F0E4)
    val RicePaper = Color(0xFFFFFDF7)
    val Harvest = Color(0xFFC49A52)
    val Alert = Color(0xFFA64B3C)
    val Muted = Color(0xFF687064)
    val Line = Color(0xFFDED8C8)
    val PaleGreen = Color(0xFFE6EDDF)
}

private val colorScheme = lightColorScheme(
    primary = JingheColors.RiceGreen,
    onPrimary = Color.White,
    primaryContainer = JingheColors.PaleGreen,
    onPrimaryContainer = JingheColors.DeepGreen,
    secondary = JingheColors.Harvest,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF1E3C7),
    onSecondaryContainer = Color(0xFF4A3719),
    tertiary = JingheColors.Sprout,
    background = JingheColors.WarmRice,
    onBackground = JingheColors.DeepGreen,
    surface = JingheColors.RicePaper,
    onSurface = JingheColors.DeepGreen,
    surfaceVariant = Color(0xFFEDE7DA),
    onSurfaceVariant = JingheColors.Muted,
    outline = JingheColors.Line,
    error = JingheColors.Alert,
)

private val typography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 40.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 32.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 28.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 15.sp,
        lineHeight = 23.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 14.sp,
        lineHeight = 21.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
    ),
)

private val shapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
)

@Composable
fun JingheTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = colorScheme,
        typography = typography,
        shapes = shapes,
        content = content,
    )
}
