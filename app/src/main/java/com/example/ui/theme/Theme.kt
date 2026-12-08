package com.example.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.model.ThemeMode

@Immutable
data class FuelDeskExtendedColors(
  val isDark: Boolean,
  val canvasTop: Color,
  val canvasMid: Color,
  val canvasBottom: Color,
  val ambientBlueGlow: Color,
  val ambientOrangeGlow: Color,
  val cardContainer: Color,
  val cardContainerElevated: Color,
  val cardBorder: Color,
  val cardBorderStrong: Color,
  val heroGradientTop: Color,
  val heroGradientMid: Color,
  val heroGradientBottom: Color,
  val heroBorder: Color,
  val heroSpecular: Color,
  val heroTextPrimary: Color,
  val heroTextSecondary: Color,
  val heroPillFill: Color,
  val heroPillBorder: Color,
  val topBarContainer: Color,
  val topBarBorder: Color,
  val navBarContainer: Color,
  val navBarBorder: Color,
  val navIndicator: Color,
  val navActiveText: Color,
  val navInactiveIcon: Color,
  val pillFill: Color,
  val divider: Color,
  val petrolAccent: Color,
  val petrolCtaStart: Color,
  val petrolCtaEnd: Color,
  val petrolSoft: Color,
  val dieselAccent: Color,
  val dieselCtaStart: Color,
  val dieselCtaEnd: Color,
  val dieselSoft: Color,
  val successAccent: Color,
  val successSoft: Color,
  val warningAccent: Color,
  val warningSoft: Color,
  val errorAccent: Color,
  val errorSoft: Color,
)

private val LightExtendedColors =
  FuelDeskExtendedColors(
    isDark = false,
    canvasTop = LightCanvasTop,
    canvasMid = LightCanvasMid,
    canvasBottom = LightCanvasBottom,
    ambientBlueGlow = DieselBlue.copy(alpha = 0.08f),
    ambientOrangeGlow = PetrolOrange.copy(alpha = 0.07f),
    cardContainer = LightSurface,
    cardContainerElevated = LightSurfaceElevated,
    cardBorder = LightOutline,
    cardBorderStrong = LightBorderStrong,
    heroGradientTop = LightHeroTop,
    heroGradientMid = LightHeroMid,
    heroGradientBottom = LightHeroBottom,
    heroBorder = Color(0xFFB5CEFA),
    heroSpecular = DieselBlueLight.copy(alpha = 0.12f),
    heroTextPrimary = LightTextPrimary,
    heroTextSecondary = LightTextSecondary,
    heroPillFill = Color(0xFFFFFFFF).copy(alpha = 0.86f),
    heroPillBorder = Color(0xFFC5DAFC),
    topBarContainer = LightSurface,
    topBarBorder = LightOutline,
    navBarContainer = LightNavBarSurface,
    navBarBorder = LightOutline,
    navIndicator = PetrolOrange.copy(alpha = 0.14f),
    navActiveText = PetrolOrangeDeep,
    navInactiveIcon = LightTextSecondary,
    pillFill = LightPillFill,
    divider = Color(0xFFE0E9F7),
    petrolAccent = PetrolOrangeDeep,
    petrolCtaStart = Color(0xFFFF8126),
    petrolCtaEnd = Color(0xFFE45308),
    petrolSoft = PetrolOrangeContainer,
    dieselAccent = DieselBlue,
    dieselCtaStart = Color(0xFF256CF0),
    dieselCtaEnd = Color(0xFF1549BA),
    dieselSoft = DieselBlueContainer,
    successAccent = EmeraldSuccessDeep,
    successSoft = EmeraldSuccessContainer,
    warningAccent = CreditAmber,
    warningSoft = Color(0xFFFEF4DE),
    errorAccent = CrimsonAlertDeep,
    errorSoft = CrimsonAlertContainer,
  )

private val DarkExtendedColors =
  FuelDeskExtendedColors(
    isDark = true,
    canvasTop = DarkCanvasTop,
    canvasMid = DarkCanvasMid,
    canvasBottom = DarkCanvasBottom,
    ambientBlueGlow = DieselBlue.copy(alpha = 0.20f),
    ambientOrangeGlow = PetrolOrange.copy(alpha = 0.12f),
    cardContainer = DarkSurface,
    cardContainerElevated = DarkSurfaceElevated,
    cardBorder = DarkOutline,
    cardBorderStrong = DarkBorderStrong,
    heroGradientTop = DarkHeroTop,
    heroGradientMid = DarkHeroMid,
    heroGradientBottom = DarkHeroBottom,
    heroBorder = Color(0xFF2B67E8),
    heroSpecular = DieselBlueGlow.copy(alpha = 0.18f),
    heroTextPrimary = Color.White,
    heroTextSecondary = Color(0xFFB7C9E8),
    heroPillFill = Color(0xFF132C60).copy(alpha = 0.85f),
    heroPillBorder = Color(0xFF2D65D6).copy(alpha = 0.65f),
    topBarContainer = Color(0xFF061128),
    topBarBorder = Color(0xFF1A3A78),
    navBarContainer = DarkNavBarSurface,
    navBarBorder = Color(0xFF1F4A9C),
    navIndicator = PetrolOrange.copy(alpha = 0.22f),
    navActiveText = PetrolOrange,
    navInactiveIcon = Color(0xFF8FA6CB),
    pillFill = DarkPillFill,
    divider = Color(0xFF1A3870),
    petrolAccent = PetrolOrange,
    petrolCtaStart = Color(0xFFFF8324),
    petrolCtaEnd = Color(0xFFEA580C),
    petrolSoft = PetrolOrangeContainerDark,
    dieselAccent = DieselBlueLight,
    dieselCtaStart = Color(0xFF2166EB),
    dieselCtaEnd = Color(0xFF113FA3),
    dieselSoft = DieselBlueContainerDark,
    successAccent = EmeraldSuccessLight,
    successSoft = EmeraldSuccessContainerDark,
    warningAccent = WarningAmber,
    warningSoft = Color(0xFF33250B),
    errorAccent = CrimsonAlertLight,
    errorSoft = CrimsonAlertContainerDark,
  )

val LocalFuelDeskColors = staticCompositionLocalOf { DarkExtendedColors }

private val FuelDeskLightColors =
  lightColorScheme(
    primary = DieselBlue,
    onPrimary = Color.White,
    primaryContainer = DieselBlueContainer,
    onPrimaryContainer = NavyPrimary,
    secondary = PetrolOrangeDeep,
    onSecondary = Color.White,
    secondaryContainer = PetrolOrangeContainer,
    onSecondaryContainer = PetrolOrangeDeep,
    tertiary = EmeraldSuccessDeep,
    onTertiary = Color.White,
    tertiaryContainer = EmeraldSuccessContainer,
    onTertiaryContainer = EmeraldSuccessDeep,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    outline = LightOutline,
    outlineVariant = LightOutline,
    error = CrimsonAlertDeep,
    onError = Color.White,
    errorContainer = CrimsonAlertContainer,
    onErrorContainer = CrimsonAlertDeep,
  )

private val FuelDeskDarkColors =
  darkColorScheme(
    primary = DieselBlueLight,
    onPrimary = Color.White,
    primaryContainer = DieselBlueContainerDark,
    onPrimaryContainer = Color(0xFFB5D3FF),
    secondary = PetrolOrange,
    onSecondary = Color.White,
    secondaryContainer = PetrolOrangeContainerDark,
    onSecondaryContainer = Color(0xFFFFBC8A),
    tertiary = EmeraldSuccessLight,
    onTertiary = Color(0xFF04291E),
    tertiaryContainer = EmeraldSuccessContainerDark,
    onTertiaryContainer = Color(0xFF8FF3CF),
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkOutline,
    outlineVariant = DarkOutline,
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = CrimsonAlertContainerDark,
    onErrorContainer = Color(0xFFFCA5A5),
  )

val FuelDeskShapes =
  Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
  )

object FuelDeskTheme {
  val colors: FuelDeskExtendedColors
    @Composable @ReadOnlyComposable get() = LocalFuelDeskColors.current
}

@Composable
fun FuelDeskTheme(
  themeMode: ThemeMode = ThemeMode.SYSTEM,
  content: @Composable () -> Unit,
) {
  val useDark =
    when (themeMode) {
      ThemeMode.SYSTEM -> isSystemInDarkTheme()
      ThemeMode.LIGHT -> false
      ThemeMode.DARK -> true
    }
  val extendedColors = if (useDark) DarkExtendedColors else LightExtendedColors
  val view = LocalView.current
  if (!view.isInEditMode) {
    SideEffect {
      val window = view.context.findActivity()?.window
      if (window != null) {
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = !useDark
        controller.isAppearanceLightNavigationBars = !useDark
      }
    }
  }

  CompositionLocalProvider(LocalFuelDeskColors provides extendedColors) {
    MaterialTheme(
      colorScheme = if (useDark) FuelDeskDarkColors else FuelDeskLightColors,
      typography = FuelDeskTypography,
      shapes = FuelDeskShapes,
      content = content,
    )
  }
}

private tailrec fun Context.findActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
  }
