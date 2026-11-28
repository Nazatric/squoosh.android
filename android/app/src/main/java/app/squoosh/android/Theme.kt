package app.squoosh.android

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Material 3 with an Expressive treatment: tonal surfaces, rich purple/teal
 * accents, large corner radii, emphasized display type for the numbers that
 * matter, and contained cards instead of walls of text.
 */

private val LightColors = lightColorScheme(
    primary = Color(0xFF5B4DF6),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE4DFFF),
    onPrimaryContainer = Color(0xFF17103F),
    secondary = Color(0xFF5C5A78),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE5E1F8),
    onSecondaryContainer = Color(0xFF191635),
    tertiary = Color(0xFF0C7A62),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFBFF2DF),
    onTertiaryContainer = Color(0xFF00251B),
    background = Color(0xFFFBFAFF),
    onBackground = Color(0xFF1B1A21),
    surface = Color(0xFFFBFAFF),
    onSurface = Color(0xFF1B1A21),
    surfaceVariant = Color(0xFFE6E2F0),
    onSurfaceVariant = Color(0xFF48454F),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF5F2FB),
    surfaceContainer = Color(0xFFEFECF7),
    surfaceContainerHigh = Color(0xFFE9E5F2),
    surfaceContainerHighest = Color(0xFFE3DFED),
    outline = Color(0xFF79757F),
    outlineVariant = Color(0xFFCAC4D4),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFC6BEFF),
    onPrimary = Color(0xFF2A1C8F),
    primaryContainer = Color(0xFF4132C4),
    onPrimaryContainer = Color(0xFFE5DFFF),
    secondary = Color(0xFFC8C4DE),
    onSecondary = Color(0xFF2D2A45),
    secondaryContainer = Color(0xFF3B3752),
    onSecondaryContainer = Color(0xFFE5E1F8),
    tertiary = Color(0xFF7DE0C1),
    onTertiary = Color(0xFF003828),
    tertiaryContainer = Color(0xFF005140),
    onTertiaryContainer = Color(0xFFB9F5DF),
    background = Color(0xFF121016),
    onBackground = Color(0xFFE7E1EB),
    surface = Color(0xFF121016),
    onSurface = Color(0xFFE7E1EB),
    surfaceVariant = Color(0xFF48454F),
    onSurfaceVariant = Color(0xFFCAC4D4),
    surfaceContainerLowest = Color(0xFF0D0B11),
    surfaceContainerLow = Color(0xFF1A1720),
    surfaceContainer = Color(0xFF1E1B25),
    surfaceContainerHigh = Color(0xFF28242F),
    surfaceContainerHighest = Color(0xFF332F3B),
    outline = Color(0xFF948F99),
    outlineVariant = Color(0xFF48454F),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

private val BaseTypography = Typography()

private val AppTypography: Typography = Typography(
    displaySmall = BaseTypography.displaySmall.copy(fontWeight = FontWeight.Bold),
    headlineLarge = BaseTypography.headlineLarge.copy(fontWeight = FontWeight.Bold),
    headlineMedium = BaseTypography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
    headlineSmall = BaseTypography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = BaseTypography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = BaseTypography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = BaseTypography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
)

/**
 * True-black variant of a dark scheme: OLED panels save power and the contrast
 * looks right when the background is genuinely `#000000`. Only the neutral
 * surfaces change - accent tones keep the Material 3 tonal relationships.
 */
private fun ColorScheme.withOledBlack(): ColorScheme = copy(
    background = Color(0xFF000000),
    surface = Color(0xFF000000),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF07070A),
    surfaceContainer = Color(0xFF0D0D11),
    surfaceContainerHigh = Color(0xFF15151A),
    surfaceContainerHighest = Color(0xFF1D1D23),
    surfaceVariant = Color(0xFF1F1F25),
    onSurfaceVariant = Color(0xFFC4C1CC),
    outline = Color(0xFF8C8894),
    outlineVariant = Color(0xFF2C2C34),
    scrim = Color(0xFF000000),
)

@Composable
fun SquooshTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    oledBlack: Boolean = false,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val base: ColorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= 31 ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)

        dark -> DarkColors
        else -> LightColors
    }
    MaterialTheme(
        colorScheme = if (dark && oledBlack) base.withOledBlack() else base,
        shapes = AppShapes,
        typography = AppTypography,
        content = content,
    )
}
