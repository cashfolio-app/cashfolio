package de.girocrab.wallet.ui.theme

import de.girocrab.wallet.ui.components.LocalIosStyle
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// CashFolio palette: fresh emerald primary, crisp card surfaces
val WalletEmerald = Color(0xFF00B87C)
val WalletEmeraldDark = Color(0xFF009665)
val WalletEmeraldContainer = Color(0xFFD6F5E9)
val WalletExpenseRed = Color(0xFFE53935)
val WalletIncomeGreen = Color(0xFF00A86B)
val WalletTransferBlue = Color(0xFF1E88E5)
val WalletAmber = Color(0xFFFFA000)

private val LightColors = lightColorScheme(
    primary = WalletEmerald,
    onPrimary = Color.White,
    primaryContainer = WalletEmeraldContainer,
    onPrimaryContainer = Color(0xFF003824),
    secondary = Color(0xFF263238),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3EDF2),
    onSecondaryContainer = Color(0xFF102027),
    background = Color(0xFFF3F6F9),
    onBackground = Color(0xFF121619),
    surface = Color.White,
    onSurface = Color(0xFF121619),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8FAFB),
    surfaceContainer = Color(0xFFF1F5F7),
    surfaceContainerHigh = Color(0xFFF1F5F7),
    surfaceContainerHighest = Color(0xFFE8EEF1),
    surfaceVariant = Color(0xFFEBF0F5),
    onSurfaceVariant = Color(0xFF54626F),
    outline = Color(0xFFD3DCE4),
    outlineVariant = Color(0xFFE5ECF2),
    error = WalletExpenseRed,
    onError = Color.White,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF26D99B),
    onPrimary = Color(0xFF00190F),
    primaryContainer = Color(0xFF005237),
    onPrimaryContainer = Color(0xFF9DF5D2),
    secondary = Color(0xFFB0BEC5),
    onSecondary = Color(0xFF1C262B),
    secondaryContainer = Color(0xFF263238),
    onSecondaryContainer = Color(0xFFCFD8DC),
    background = Color(0xFF0F1317),
    onBackground = Color(0xFFF0F4F8),
    surface = Color(0xFF181E24),
    onSurface = Color(0xFFF0F4F8),
    surfaceContainerLowest = Color(0xFF0F1317),
    surfaceContainerLow = Color(0xFF181E24),
    surfaceContainer = Color(0xFF1D242B),
    surfaceContainerHigh = Color(0xFF222A32),
    surfaceContainerHighest = Color(0xFF2A333C),
    surfaceVariant = Color(0xFF222A32),
    onSurfaceVariant = Color(0xFF9AA8B6),
    outline = Color(0xFF34404C),
    outlineVariant = Color(0xFF252E38),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF3A0707),
)

/** Smaller corners for dialogs and sheets, as on iOS. */
private val IosShapes = Shapes(extraLarge = RoundedCornerShape(14.dp))

/** Material spaces letters for Roboto; the iOS system font brings its own spacing. */
private val IosTypography = Typography().run {
    fun TextStyle.tight() = copy(letterSpacing = 0.sp)
    Typography(
        displayLarge.tight(), displayMedium.tight(), displaySmall.tight(),
        headlineLarge.tight(), headlineMedium.tight(), headlineSmall.tight(),
        titleLarge.tight(), titleMedium.tight(), titleSmall.tight(),
        bodyLarge.tight(), bodyMedium.tight(), bodySmall.tight(),
        labelLarge.tight(), labelMedium.tight(), labelSmall.tight(),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GiroWalletTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val ios = LocalIosStyle.current
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        shapes = if (ios) IosShapes else MaterialTheme.shapes,
        typography = if (ios) IosTypography else MaterialTheme.typography,
    ) {
        if (ios) {
            // iOS controls don't ripple when touched
            CompositionLocalProvider(LocalRippleConfiguration provides null, content = content)
        } else {
            content()
        }
    }
}
