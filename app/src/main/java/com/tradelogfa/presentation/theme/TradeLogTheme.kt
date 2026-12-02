package com.tradelogfa.presentation.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * KIANEX dark and light fintech themes.
 *
 * Centralised semantic tokens; no per-screen hardcoded hex. Persian RTL is applied by the host.
 * Scores are NOT monetary profit/loss; positive/negative tokens reflect score sign only.
 */
object TradeLogColors {
    // Deep navy surfaces.
    val Background = Color(0xFF0B101A)
    val Surface = Color(0xFF111824)
    val SurfaceVariant = Color(0xFF192436)
    val SurfaceElevated = Color(0xFF222E41)
    val OnSurface = Color(0xFFF3F6FC)
    val OnSurfaceVariant = Color(0xFFA9B8CD)

    // Gold sampled from the supplied KIANEX artwork.
    val Primary = Color(0xFFC9A96E)
    val OnPrimary = Color(0xFF1B1308)
    val PrimaryContainer = Color(0xFF352817)
    val OnPrimaryContainer = Color(0xFFE8CC91)

    // Semantic score colors (not money).
    val Positive = Color(0xFF47D7A0)
    val PositiveContainer = Color(0xFF123C2E)
    val OnPositiveContainer = Color(0xFFB7F3D8)
    val Negative = Color(0xFFFF7D91)
    val NegativeContainer = Color(0xFF3B1D2A)
    val OnNegativeContainer = Color(0xFFFFC9D4)
    val Neutral = Color(0xFFA9B8CD)

    // Structure.
    val Outline = Color(0xFF657895) // Control outlines; subtle dividers use the variant.
    val OutlineVariant = Color(0xFF293445)
    val Scrim = Color(0xCC000000)
}

/** Semantic colors not covered by Material3 [androidx.compose.material3.ColorScheme]. */
data class TradeLogSemanticColors(
    val positive: Color = TradeLogColors.Positive,
    val positiveContainer: Color = TradeLogColors.PositiveContainer,
    val onPositiveContainer: Color = TradeLogColors.OnPositiveContainer,
    val negative: Color = TradeLogColors.Negative,
    val negativeContainer: Color = TradeLogColors.NegativeContainer,
    val onNegativeContainer: Color = TradeLogColors.OnNegativeContainer,
    val neutral: Color = TradeLogColors.Neutral,
)

private val LocalTradeLogSemanticColors = staticCompositionLocalOf { TradeLogSemanticColors() }

val TradeLogShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

private val TradeLogTypography = Typography(
    displayMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 44.sp,
        letterSpacing = 0.sp,
    ),
    displaySmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 38.sp,
        letterSpacing = 0.sp,
    ),
    headlineLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 34.sp,
        letterSpacing = 0.sp,
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 23.sp,
        lineHeight = 30.sp,
        letterSpacing = 0.sp,
    ),
    headlineSmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp,
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.sp,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp,
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp,
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.sp,
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp,
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
        letterSpacing = 0.sp,
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp,
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.sp,
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.sp,
    ),
)

private val TradeLogDarkColors = darkColorScheme(
    primary = TradeLogColors.Primary,
    onPrimary = TradeLogColors.OnPrimary,
    primaryContainer = TradeLogColors.PrimaryContainer,
    onPrimaryContainer = TradeLogColors.OnPrimaryContainer,
    secondary = TradeLogColors.OnSurfaceVariant,
    onSecondary = TradeLogColors.Background,
    secondaryContainer = TradeLogColors.SurfaceElevated,
    onSecondaryContainer = TradeLogColors.OnSurface,
    tertiary = TradeLogColors.Positive,
    onTertiary = TradeLogColors.Background,
    background = TradeLogColors.Background,
    onBackground = TradeLogColors.OnSurface,
    surface = TradeLogColors.Surface,
    surfaceDim = TradeLogColors.Background,
    surfaceBright = TradeLogColors.SurfaceElevated,
    surfaceContainerLowest = TradeLogColors.Background,
    surfaceContainerLow = TradeLogColors.Surface,
    surfaceContainer = TradeLogColors.SurfaceVariant,
    surfaceContainerHigh = TradeLogColors.SurfaceVariant,
    surfaceContainerHighest = TradeLogColors.SurfaceElevated,
    onSurface = TradeLogColors.OnSurface,
    surfaceVariant = TradeLogColors.SurfaceVariant,
    onSurfaceVariant = TradeLogColors.OnSurfaceVariant,
    surfaceTint = TradeLogColors.Primary,
    inverseSurface = TradeLogColors.OnSurface,
    inverseOnSurface = TradeLogColors.Background,
    inversePrimary = TradeLogColors.PrimaryContainer,
    error = TradeLogColors.Negative,
    onError = TradeLogColors.Background,
    errorContainer = TradeLogColors.NegativeContainer,
    onErrorContainer = TradeLogColors.OnNegativeContainer,
    outline = TradeLogColors.Outline,
    outlineVariant = TradeLogColors.OutlineVariant,
    scrim = TradeLogColors.Scrim,
)

private val TradeLogLightScores = TradeLogSemanticColors(
    positive = Color(0xFF087D53),
    positiveContainer = Color(0xFFE2F5EC),
    onPositiveContainer = Color(0xFF075E40),
    negative = Color(0xFFBD263F),
    negativeContainer = Color(0xFFFDE9ED),
    onNegativeContainer = Color(0xFF86182C),
    neutral = Color(0xFF55657D),
)

private val LightText = Color(0xFF122033)
private val LightPrimary = Color(0xFF76541E)
private val LightSurface = Color(0xFFFFFFFF)
private val LightSurfaceVariant = Color(0xFFEAF0F8)
private val TradeLogLightColors = lightColorScheme(
    background = Color(0xFFF7F9FC),
    onBackground = LightText,
    surface = LightSurface,
    surfaceDim = LightSurfaceVariant,
    surfaceBright = LightSurface,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightSurfaceVariant,
    surfaceContainerHigh = LightSurfaceVariant,
    surfaceContainerHighest = Color(0xFFDFE8F3),
    onSurface = LightText,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = TradeLogLightScores.neutral,
    primary = LightPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF3E7CF),
    onPrimaryContainer = Color(0xFF513910),
    secondary = TradeLogLightScores.neutral,
    onSecondary = Color.White,
    secondaryContainer = LightSurfaceVariant,
    onSecondaryContainer = LightText,
    tertiary = TradeLogLightScores.positive,
    onTertiary = Color.White,
    error = TradeLogLightScores.negative,
    onError = Color.White,
    errorContainer = TradeLogLightScores.negativeContainer,
    onErrorContainer = TradeLogLightScores.onNegativeContainer,
    surfaceTint = LightPrimary,
    outline = Color(0xFF66778E),
    outlineVariant = Color(0xFFDFE5EF),
    inverseSurface = TradeLogColors.Surface,
    inverseOnSurface = TradeLogColors.OnSurface,
    inversePrimary = TradeLogColors.Primary,
)

@Composable
fun TradeLogTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalTradeLogSemanticColors provides if (darkTheme) TradeLogSemanticColors() else TradeLogLightScores,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) TradeLogDarkColors else TradeLogLightColors,
            typography = TradeLogTypography,
            shapes = TradeLogShapes,
            content = content,
        )
    }
}

/** Access TradeLog semantic score colors inside [TradeLogTheme]. */
val MaterialTheme.tradeLogSemanticColors: TradeLogSemanticColors
    @Composable
    @ReadOnlyComposable
    get() = LocalTradeLogSemanticColors.current

@Composable
internal fun scoreColor(score: Long): Color = with(MaterialTheme.tradeLogSemanticColors) {
    when {
        score > 0L -> positive
        score < 0L -> negative
        else -> neutral
    }
}

internal fun TextStyle.scoreStyle(): TextStyle =
    copy(fontFeatureSettings = "tnum", textDirection = TextDirection.Ltr)
