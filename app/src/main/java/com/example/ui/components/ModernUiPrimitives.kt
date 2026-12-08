package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.FuelDeskTheme
import kotlinx.coroutines.delay

/**
 * Full-screen atmospheric Light/Dark canvas matching the Petrol Pump Manager visual identity.
 */
@Composable
fun FuelDeskBackdrop(
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  val colors = FuelDeskTheme.colors
  Box(
    modifier =
      modifier.fillMaxSize().drawBehind {
        if (size.width <= 0f || size.height <= 0f) return@drawBehind
        drawRect(
          brush =
            Brush.verticalGradient(
              colors = listOf(colors.canvasTop, colors.canvasMid, colors.canvasBottom)
            )
        )
        // Subtle top-right electric-blue ambient glow (canopy atmosphere)
        drawCircle(
          brush =
            Brush.radialGradient(
              colors = listOf(colors.ambientBlueGlow, Color.Transparent),
              center = Offset(size.width * 0.92f, size.height * 0.08f),
              radius = size.maxDimension * 0.48f,
            ),
          center = Offset(size.width * 0.92f, size.height * 0.08f),
          radius = size.maxDimension * 0.48f,
        )
        // Subtle bottom-left warm petrol-orange ambient tint
        drawCircle(
          brush =
            Brush.radialGradient(
              colors = listOf(colors.ambientOrangeGlow, Color.Transparent),
              center = Offset(size.width * 0.08f, size.height * 0.94f),
              radius = size.maxDimension * 0.40f,
            ),
          center = Offset(size.width * 0.08f, size.height * 0.94f),
          radius = size.maxDimension * 0.40f,
        )
      }
  ) {
    content()
  }
}

/**
 * Standard rounded card used across Dashboard, Stock, Sales, Expenses, Reports, Profit & Settings.
 */
@Composable
fun ModernCard(
  modifier: Modifier = Modifier,
  cornerRadius: Dp = 20.dp,
  containerColor: Color = FuelDeskTheme.colors.cardContainer,
  borderColor: Color = FuelDeskTheme.colors.cardBorder,
  borderWidth: Dp = 1.dp,
  onClick: (() -> Unit)? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  val colors = FuelDeskTheme.colors
  val shape = RoundedCornerShape(cornerRadius)
  val elevationModifier =
    if (!colors.isDark) {
      Modifier.shadow(
        elevation = 4.dp,
        shape = shape,
        ambientColor = colors.dieselAccent.copy(alpha = 0.08f),
        spotColor = colors.dieselAccent.copy(alpha = 0.08f),
      )
    } else {
      Modifier
    }

  Surface(
    modifier =
      modifier
        .then(elevationModifier)
        .clip(shape)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    shape = shape,
    color = containerColor,
    border = BorderStroke(borderWidth, borderColor),
  ) {
    Column(content = content)
  }
}

/**
 * Hero summary card with subtle diagonal blue specular sheen & crisp border.
 */
@Composable
fun ModernHeroCard(
  modifier: Modifier = Modifier,
  cornerRadius: Dp = 24.dp,
  content: @Composable ColumnScope.() -> Unit,
) {
  val colors = FuelDeskTheme.colors
  val shape = RoundedCornerShape(cornerRadius)
  val elevationModifier =
    if (!colors.isDark) {
      Modifier.shadow(
        elevation = 8.dp,
        shape = shape,
        ambientColor = colors.dieselAccent.copy(alpha = 0.14f),
        spotColor = colors.dieselAccent.copy(alpha = 0.14f),
      )
    } else {
      Modifier
    }

  Surface(
    modifier = modifier.fillMaxWidth().then(elevationModifier),
    shape = shape,
    color = Color.Transparent,
    border = BorderStroke(1.dp, colors.heroBorder),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth().drawBehind {
          if (size.width <= 0f || size.height <= 0f) return@drawBehind
          drawRect(
            brush =
              Brush.linearGradient(
                colors =
                  listOf(
                    colors.heroGradientTop,
                    colors.heroGradientMid,
                    colors.heroGradientBottom,
                  ),
                start = Offset.Zero,
                end = Offset(size.width, size.height),
              )
          )
          // Subtle diagonal corner light sweep matching hero reference
          val sweepPath =
            Path().apply {
              moveTo(size.width * 0.56f, 0f)
              lineTo(size.width, 0f)
              lineTo(size.width, size.height * 0.72f)
              close()
            }
          drawPath(path = sweepPath, color = colors.heroSpecular)
        }
    ) {
      content()
    }
  }
}

/**
 * Full-width gradient pill CTA matching `+ Record Sale >` and `Add Refill >` buttons.
 */
@Composable
fun GradientActionButton(
  text: String,
  icon: ImageVector,
  gradientColors: List<Color>,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  showTrailingChevron: Boolean = true,
  enabled: Boolean = true,
  borderColor: Color? = null,
) {
  val shape = RoundedCornerShape(16.dp)
  val effectiveColors =
    if (enabled) gradientColors else gradientColors.map { it.copy(alpha = 0.45f) }
  Surface(
    modifier =
      modifier
        .heightIn(min = 50.dp)
        .clip(shape)
        .clickable(enabled = enabled, onClick = onClick),
    shape = shape,
    color = Color.Transparent,
    border = borderColor?.let { BorderStroke(1.dp, it) },
  ) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .background(Brush.horizontalGradient(colors = effectiveColors))
          .padding(horizontal = 16.dp, vertical = 13.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = Color.White,
        modifier = Modifier.size(20.dp),
      )
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text = text,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        color = Color.White,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f, fill = false),
      )
      if (showTrailingChevron) {
        Spacer(modifier = Modifier.width(6.dp))
        Icon(
          imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
          contentDescription = null,
          tint = Color.White.copy(alpha = 0.9f),
          modifier = Modifier.size(20.dp),
        )
      }
    }
  }
}

/**
 * Circular clipped FuelDesk pump emblem reused smoothly from the Splash identity.
 */
@Composable
fun BrandEmblemBadge(
  size: Dp = 44.dp,
  modifier: Modifier = Modifier,
) {
  val colors = FuelDeskTheme.colors
  Box(
    modifier =
      modifier
        .size(size)
        .clip(CircleShape)
        .background(colors.heroGradientTop)
        .border(1.5.dp, colors.dieselAccent.copy(alpha = 0.65f), CircleShape),
    contentAlignment = Alignment.Center,
  ) {
    Image(
      painter = painterResource(id = R.drawable.ic_fueldesk_logo_1795246262716),
      contentDescription = "Petrol Pump Manager station logo",
      contentScale = ContentScale.Crop,
      modifier =
        Modifier.fillMaxSize().graphicsLayer {
          scaleX = 1.60f
          scaleY = 1.60f
        },
    )
  }
}

/**
 * Branded top header row with circular emblem, vertical hairline divider, and two-tone title.
 */
@Composable
fun ModernBrandedHeader(
  primaryTitle: String,
  accentTitle: String?,
  modifier: Modifier = Modifier,
  subtitleContent: (@Composable () -> Unit)? = null,
  onSettingsClick: (() -> Unit)? = null,
  settingsTestTag: String? = null,
  trailingContent: (@Composable () -> Unit)? = null,
) {
  val colors = FuelDeskTheme.colors
  Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      BrandEmblemBadge(size = 44.dp)
      Box(
        modifier =
          Modifier.width(1.dp)
            .height(32.dp)
            .background(colors.divider)
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = primaryTitle,
          style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onBackground,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (!accentTitle.isNullOrBlank()) {
          Text(
            text = accentTitle,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.petrolAccent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      if (trailingContent != null) {
        trailingContent()
      }
      if (onSettingsClick != null) {
        Surface(
          modifier =
            Modifier.size(48.dp)
              .clip(CircleShape)
              .clickable(onClick = onSettingsClick)
              .then(
                if (settingsTestTag != null) Modifier.testTag(settingsTestTag) else Modifier
              ),
          shape = CircleShape,
          color = colors.cardContainer,
          border = BorderStroke(1.dp, colors.cardBorder),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Default.Settings,
              contentDescription = "Settings",
              tint = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.size(22.dp),
            )
          }
        }
      }
    }
    if (subtitleContent != null) {
      subtitleContent()
    }
  }
}

/**
 * Icon-led section header with trailing subtle hairline divider (matches `Quick Access` & `Today's Overview`).
 */
@Composable
fun ModernSectionHeader(
  title: String,
  icon: ImageVector,
  iconTint: Color,
  modifier: Modifier = Modifier,
  actionLabel: String? = null,
  onActionClick: (() -> Unit)? = null,
) {
  val colors = FuelDeskTheme.colors
  Row(
    modifier = modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = iconTint,
      modifier = Modifier.size(18.dp),
    )
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
      color = MaterialTheme.colorScheme.onBackground,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    HorizontalDivider(
      modifier = Modifier.weight(1f).padding(start = 4.dp),
      thickness = 1.dp,
      color = colors.divider,
    )
    if (actionLabel != null && onActionClick != null) {
      TextButton(onClick = onActionClick) {
        Text(
          text = actionLabel,
          style = MaterialTheme.typography.labelLarge,
          color = colors.dieselAccent,
          maxLines = 1,
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModernTopAppBar(
  title: String,
  onNavigateBack: () -> Unit,
  actions: @Composable RowScope.() -> Unit = {},
) {
  val colors = FuelDeskTheme.colors
  Column(modifier = Modifier.fillMaxWidth()) {
    TopAppBar(
      title = {
        Text(
          text = title,
          style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      },
      navigationIcon = {
        IconButton(onClick = onNavigateBack) {
          Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
        }
      },
      actions = actions,
      colors =
        TopAppBarDefaults.topAppBarColors(
          containerColor = colors.topBarContainer,
          titleContentColor = MaterialTheme.colorScheme.onSurface,
          navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
          actionIconContentColor = colors.dieselAccent,
        ),
    )
    HorizontalDivider(thickness = 1.dp, color = colors.topBarBorder)
  }
}

@Composable
fun modernFilterChipColors(): SelectableChipColors {
  val colors = FuelDeskTheme.colors
  return FilterChipDefaults.filterChipColors(
    containerColor = colors.cardContainer,
    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
    selectedContainerColor = colors.dieselAccent,
    selectedLabelColor = Color.White,
    selectedLeadingIconColor = Color.White,
  )
}

@Composable
fun modernFilterChipBorder(selected: Boolean): BorderStroke {
  val colors = FuelDeskTheme.colors
  return BorderStroke(
    width = 1.dp,
    color = if (selected) colors.dieselAccent else colors.cardBorder,
  )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.bringIntoViewOnFocus(): Modifier {
  val bringIntoViewRequester = remember { BringIntoViewRequester() }
  val density = LocalDensity.current
  val imeBottomPx = WindowInsets.ime.getBottom(density)
  var isFocused by remember { mutableStateOf(false) }

  LaunchedEffect(isFocused, imeBottomPx) {
    if (isFocused) {
      delay(60L)
      bringIntoViewRequester.bringIntoView()
    }
  }

  return this
    .bringIntoViewRequester(bringIntoViewRequester)
    .onFocusChanged { focusState -> isFocused = focusState.isFocused }
}
