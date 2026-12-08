package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.DieselBlue
import com.example.ui.theme.DieselBlueLight
import com.example.ui.theme.PetrolOrange
import com.example.ui.theme.PetrolOrangeDeep
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily

private val SplashNightBlack = Color(0xFF02050B)
private val SplashDeepNavy = Color(0xFF050E20)
private val SplashNavyGlow = Color(0xFF0A1D3D)
private val SplashCanopyBlue = Color(0xFF1F5EC8)
private val SplashRibbonNavy = Color(0xFF0A1A36)
private val SplashMutedIce = Color(0xFFB8C7E0)
private val SplashSubtleWhite = Color(0xFFE2E8F0)

@Composable
fun FuelDeskSplashScreen(
  showLoadingIndicator: Boolean,
  modifier: Modifier = Modifier,
) {
  val entranceScale = remember { Animatable(0.97f) }

  LaunchedEffect(Unit) {
    entranceScale.animateTo(
      targetValue = 1f,
      animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
    )
  }

  val infiniteTransition = rememberInfiniteTransition(label = "splash_ambient")
  val glowPulse by
    infiniteTransition.animateFloat(
      initialValue = 0.24f,
      targetValue = 0.42f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "logo_glow_pulse",
    )

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors = listOf(SplashDeepNavy, SplashNavyGlow, SplashDeepNavy, SplashNightBlack)
          )
        )
        .testTag("splash_screen_root")
  ) {
    SplashBackgroundDecorCanvas(modifier = Modifier.fillMaxSize())

    BoxWithConstraints(
      modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
      val availableWidth = maxWidth
      val availableHeight = maxHeight
      val isCompactHeight = availableHeight < 620.dp
      val isExpandedWidth = availableWidth >= 600.dp

      val logoDiameter =
        minOf(availableWidth * 0.38f, availableHeight * 0.22f).coerceIn(88.dp, 180.dp)
      val titlePrimarySize =
        when {
          isCompactHeight -> 25.sp
          isExpandedWidth -> 36.sp
          else -> 31.sp
        }
      val titleManagerSize =
        when {
          isCompactHeight -> 27.sp
          isExpandedWidth -> 38.sp
          else -> 33.sp
        }
      val taglineSize =
        when {
          isCompactHeight -> 13.sp
          isExpandedWidth -> 16.sp
          else -> 14.5.sp
        }

      Column(
        modifier =
          Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .widthIn(max = 560.dp)
              .heightIn(min = availableHeight)
              .padding(
                horizontal = if (isExpandedWidth) 32.dp else 22.dp,
                vertical = if (isCompactHeight) 12.dp else 26.dp,
              ),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.SpaceBetween,
        ) {
          Spacer(modifier = Modifier.height(if (isCompactHeight) 2.dp else 24.dp))

          // Center Hero Brand Block: Logo + Title + Tagline + Conditional Loader
          Column(
            modifier =
              Modifier.fillMaxWidth().graphicsLayer {
                scaleX = entranceScale.value
                scaleY = entranceScale.value
              },
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            SplashLogoEmblem(
              logoDiameter = logoDiameter,
              glowAlpha = glowPulse,
              modifier = Modifier.testTag("splash_logo"),
            )

            Spacer(modifier = Modifier.height(if (isCompactHeight) 10.dp else 24.dp))

            SplashTitleLockup(
              primaryFontSizeSp = titlePrimarySize.value,
              accentFontSizeSp = titleManagerSize.value,
              taglineFontSizeSp = taglineSize.value,
            )

            Spacer(modifier = Modifier.height(if (isCompactHeight) 12.dp else 28.dp))

            AnimatedVisibility(
              visible = showLoadingIndicator,
              enter = fadeIn(animationSpec = tween(220)),
              exit = fadeOut(animationSpec = tween(160)),
            ) {
              SplashInitializingIndicator(
                modifier = Modifier.testTag("splash_loading_indicator")
              )
            }
          }

          // Bottom Creator Credit Section
          SplashCreatorCreditSection(
            compact = isCompactHeight,
            modifier =
              Modifier.padding(
                  top = if (isCompactHeight) 10.dp else 20.dp,
                  bottom = if (isCompactHeight) 6.dp else 16.dp,
                )
                .testTag("splash_creator_credit"),
          )
        }
      }
    }
  }
}

@Composable
private fun SplashLogoEmblem(
  logoDiameter: Dp,
  glowAlpha: Float,
  modifier: Modifier = Modifier,
) {
  val haloSize = logoDiameter * 1.30f
  Box(
    modifier = modifier.size(haloSize),
    contentAlignment = Alignment.Center,
  ) {
    // Subtle pulsing blue/orange ambient halo behind the existing app logo
    Canvas(modifier = Modifier.fillMaxSize()) {
      if (size.minDimension <= 1f) return@Canvas
      val center = Offset(size.width / 2f, size.height / 2f)
      val outerRadius = (size.minDimension * 0.5f).coerceAtLeast(1f)
      val innerRadius = (size.minDimension * 0.36f).coerceAtLeast(1f)
      drawCircle(
        brush =
          Brush.radialGradient(
            colors =
              listOf(
                DieselBlueLight.copy(alpha = glowAlpha),
                DieselBlue.copy(alpha = glowAlpha * 0.45f),
                Color.Transparent,
              ),
            center = center,
            radius = outerRadius,
          ),
        radius = outerRadius,
        center = center,
      )
      drawCircle(
        brush =
          Brush.radialGradient(
            colors =
              listOf(
                PetrolOrange.copy(alpha = glowAlpha * 0.35f),
                Color.Transparent,
              ),
            center = center,
            radius = innerRadius,
          ),
        radius = innerRadius,
        center = center,
      )
    }

    // Existing petrol pump emblem clipped cleanly to its circular ring without distortion
    Box(
      modifier =
        Modifier.size(logoDiameter)
          .clip(CircleShape)
          .border(width = 1.5.dp, color = DieselBlueLight.copy(alpha = 0.55f), shape = CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      Image(
        painter = painterResource(id = R.drawable.ic_fueldesk_logo_1795246262716),
        contentDescription = "Petrol Pump Manager logo",
        contentScale = ContentScale.Crop,
        modifier =
          Modifier.fillMaxSize().graphicsLayer {
            // The bundled logo JPEG places its circular blue outer ring at ~60% of canvas width.
            // Uniform 1.60x scale frames the original circular artwork cleanly without box edges.
            scaleX = 1.60f
            scaleY = 1.60f
          },
      )
    }
  }
}

@Composable
private fun SplashTitleLockup(
  primaryFontSizeSp: Float,
  accentFontSizeSp: Float,
  taglineFontSizeSp: Float,
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier.fillMaxWidth().testTag("splash_title"),
  ) {
    Text(
      text = "Petrol Pump",
      color = Color.White,
      fontSize = primaryFontSizeSp.sp,
      lineHeight = (primaryFontSizeSp * 1.15f).sp,
      fontFamily = SpaceGroteskFontFamily,
      fontWeight = FontWeight.Bold,
      fontStyle = FontStyle.Italic,
      textAlign = TextAlign.Center,
      style =
        TextStyle(
          shadow =
            Shadow(
              color = Color.Black.copy(alpha = 0.55f),
              offset = Offset(0f, 3f),
              blurRadius = 10f,
            )
        ),
    )

    Spacer(modifier = Modifier.height(2.dp))

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
    ) {
      TaperedBlueBeam(
        fadeFromLeft = true,
        modifier = Modifier.weight(1f, fill = false).widthIn(max = 68.dp).height(2.dp),
      )
      Spacer(modifier = Modifier.width(12.dp))
      Text(
        text = "Manager",
        color = PetrolOrange,
        fontSize = accentFontSizeSp.sp,
        lineHeight = (accentFontSizeSp * 1.12f).sp,
        fontFamily = SpaceGroteskFontFamily,
        fontWeight = FontWeight.Bold,
        fontStyle = FontStyle.Italic,
        textAlign = TextAlign.Center,
        style =
          TextStyle(
            shadow =
              Shadow(
                color = PetrolOrangeDeep.copy(alpha = 0.45f),
                offset = Offset(0f, 3f),
                blurRadius = 12f,
              )
          ),
      )
      Spacer(modifier = Modifier.width(12.dp))
      TaperedBlueBeam(
        fadeFromLeft = false,
        modifier = Modifier.weight(1f, fill = false).widthIn(max = 68.dp).height(2.dp),
      )
    }

    Spacer(modifier = Modifier.height(10.dp))

    Text(
      text = "Manage  •  Track  •  Calculate",
      color = SplashSubtleWhite.copy(alpha = 0.90f),
      fontSize = taglineFontSizeSp.sp,
      lineHeight = (taglineFontSizeSp * 1.3f).sp,
      fontFamily = PlusJakartaSansFontFamily,
      fontWeight = FontWeight.Medium,
      fontStyle = FontStyle.Italic,
      textAlign = TextAlign.Center,
      modifier = Modifier.testTag("splash_tagline"),
    )
  }
}

@Composable
private fun TaperedBlueBeam(
  fadeFromLeft: Boolean,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier) {
    if (size.minDimension <= 0f) return@Canvas
    val colors =
      if (fadeFromLeft) {
        listOf(Color.Transparent, DieselBlue.copy(alpha = 0.85f), DieselBlueLight)
      } else {
        listOf(DieselBlueLight, DieselBlue.copy(alpha = 0.85f), Color.Transparent)
      }
    drawRoundRect(
      brush = Brush.horizontalGradient(colors = colors),
      cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
    )
  }
}

@Composable
private fun SplashInitializingIndicator(modifier: Modifier = Modifier) {
  val infiniteTransition = rememberInfiniteTransition(label = "splash_spinner")
  val rotationDegrees by
    infiniteTransition.animateFloat(
      initialValue = 0f,
      targetValue = 360f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 1050, easing = LinearEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "spinner_rotation",
    )

  Column(
    modifier = modifier.fillMaxWidth(),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Canvas(modifier = Modifier.size(38.dp)) {
      val strokePx = 3.6.dp.toPx()
      if (size.minDimension <= strokePx) return@Canvas
      val inset = strokePx / 2f
      val arcSize = Size(size.width - strokePx, size.height - strokePx)

      drawArc(
        color = Color.White.copy(alpha = 0.08f),
        startAngle = 0f,
        sweepAngle = 360f,
        useCenter = false,
        topLeft = Offset(inset, inset),
        size = arcSize,
        style = Stroke(width = strokePx),
      )

      rotate(degrees = rotationDegrees) {
        drawArc(
          brush =
            Brush.sweepGradient(
              colors = listOf(DieselBlue, DieselBlueLight, DieselBlue.copy(alpha = 0.35f))
            ),
          startAngle = 155f,
          sweepAngle = 128f,
          useCenter = false,
          topLeft = Offset(inset, inset),
          size = arcSize,
          style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )
        drawArc(
          brush =
            Brush.sweepGradient(
              colors = listOf(PetrolOrange, PetrolOrangeDeep, Color(0xFFFFB26B))
            ),
          startAngle = -35f,
          sweepAngle = 132f,
          useCenter = false,
          topLeft = Offset(inset, inset),
          size = arcSize,
          style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )
      }
    }

    Spacer(modifier = Modifier.height(12.dp))

    Text(
      text = "Initializing your workspace...",
      color = SplashMutedIce.copy(alpha = 0.90f),
      fontSize = 13.5.sp,
      fontFamily = PlusJakartaSansFontFamily,
      fontWeight = FontWeight.Normal,
      textAlign = TextAlign.Center,
    )
  }
}

@Composable
private fun SplashCreatorCreditSection(
  compact: Boolean,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth(),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Row(
      modifier = Modifier.widthIn(max = 280.dp).fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
    ) {
      Canvas(modifier = Modifier.weight(1f).height(1.dp)) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        drawRect(
          brush =
            Brush.horizontalGradient(
              colors = listOf(Color.Transparent, SplashMutedIce.copy(alpha = 0.42f))
            )
        )
      }
      Text(
        text = "Powered by",
        color = SplashMutedIce.copy(alpha = 0.85f),
        fontSize = if (compact) 11.sp else 12.sp,
        fontFamily = PlusJakartaSansFontFamily,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(horizontal = 10.dp),
      )
      Canvas(modifier = Modifier.weight(1f).height(1.dp)) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        drawRect(
          brush =
            Brush.horizontalGradient(
              colors = listOf(SplashMutedIce.copy(alpha = 0.42f), Color.Transparent)
            )
        )
      }
    }

    Spacer(modifier = Modifier.height(if (compact) 6.dp else 8.dp))

    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
    ) {
      Icon(
        imageVector = Icons.Filled.Person,
        contentDescription = null,
        tint = SplashSubtleWhite.copy(alpha = 0.88f),
        modifier = Modifier.size(if (compact) 14.dp else 16.dp),
      )
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text = "Created by",
        color = SplashSubtleWhite.copy(alpha = 0.90f),
        fontSize = if (compact) 12.5.sp else 13.5.sp,
        fontFamily = PlusJakartaSansFontFamily,
        fontWeight = FontWeight.Medium,
      )
    }

    Spacer(modifier = Modifier.height(3.dp))

    Text(
      text = "Sarvagya Mishra",
      color = Color.White,
      fontSize = if (compact) 15.sp else 17.sp,
      fontFamily = SpaceGroteskFontFamily,
      fontWeight = FontWeight.Bold,
      fontStyle = FontStyle.Italic,
      textAlign = TextAlign.Center,
    )

    Spacer(modifier = Modifier.height(4.dp))

    // Sleek curved orange accent underline matching reference
    Canvas(modifier = Modifier.width(128.dp).height(6.dp)) {
      if (size.width <= 0f || size.height <= 0f) return@Canvas
      val path =
        Path().apply {
          moveTo(0f, size.height * 0.85f)
          quadraticTo(size.width * 0.50f, size.height * 0.05f, size.width, size.height * 0.45f)
        }
      drawPath(
        path = path,
        brush =
          Brush.horizontalGradient(
            colors =
              listOf(
                PetrolOrange.copy(alpha = 0.35f),
                PetrolOrange,
                PetrolOrangeDeep.copy(alpha = 0.70f),
              )
          ),
        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round),
      )
    }
  }
}

@Composable
private fun SplashBackgroundDecorCanvas(modifier: Modifier = Modifier) {
  Canvas(modifier = modifier) {
    if (size.minDimension <= 1f) return@Canvas
    val w = size.width
    val h = size.height
    val mainGlowRadius = (maxOf(w, h) * 0.46f).coerceAtLeast(1f)
    val canopyLightRadius = (w * 0.07f).coerceAtLeast(1f)

    // Soft central deep-navy illumination behind logo
    drawCircle(
      brush =
        Brush.radialGradient(
          colors = listOf(Color(0xFF0E2958).copy(alpha = 0.55f), Color.Transparent),
          center = Offset(w * 0.50f, h * 0.38f),
          radius = mainGlowRadius,
        ),
      radius = mainGlowRadius,
      center = Offset(w * 0.50f, h * 0.38f),
    )

    // Atmospheric upper-right translucent fuel-station canopy geometry (non-intrusive backdrop)
    val canopyLineColor = SplashCanopyBlue.copy(alpha = 0.14f)
    val canopyFill = SplashCanopyBlue.copy(alpha = 0.05f)
    val canopyTopLeft = Offset(w * 0.32f, h * 0.17f)
    val canopyTopRight = Offset(w * 0.98f, h * 0.08f)
    val canopyBottomRight = Offset(w * 0.98f, h * 0.145f)
    val canopyBottomLeft = Offset(w * 0.32f, h * 0.225f)

    val roofPath =
      Path().apply {
        moveTo(canopyTopLeft.x, canopyTopLeft.y)
        lineTo(canopyTopRight.x, canopyTopRight.y)
        lineTo(canopyBottomRight.x, canopyBottomRight.y)
        lineTo(canopyBottomLeft.x, canopyBottomLeft.y)
        close()
      }
    drawPath(path = roofPath, color = canopyFill)
    drawPath(path = roofPath, color = canopyLineColor, style = Stroke(width = 1.4.dp.toPx()))

    // Subtle glowing blue under-canopy lights
    listOf(0.56f to 0.19f, 0.74f to 0.17f, 0.89f to 0.155f).forEach { (lx, ly) ->
      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(DieselBlueLight.copy(alpha = 0.22f), Color.Transparent),
            center = Offset(w * lx, h * ly),
            radius = canopyLightRadius,
          ),
        radius = canopyLightRadius,
        center = Offset(w * lx, h * ly),
      )
    }

    // Subtle canopy pillars
    listOf(0.57f, 0.77f).forEach { px ->
      drawLine(
        color = SplashCanopyBlue.copy(alpha = 0.10f),
        start = Offset(w * px, h * 0.18f),
        end = Offset(w * px, h * 0.42f),
        strokeWidth = 6.dp.toPx(),
      )
    }

    // Top-left blue corner sweep
    val topLeftBlue =
      Path().apply {
        moveTo(0f, 0f)
        lineTo(w * 0.46f, 0f)
        quadraticTo(w * 0.15f, h * 0.07f, 0f, h * 0.23f)
        close()
      }
    drawPath(
      path = topLeftBlue,
      brush =
        Brush.linearGradient(
          colors = listOf(DieselBlueLight.copy(alpha = 0.72f), DieselBlue.copy(alpha = 0.25f)),
          start = Offset(0f, 0f),
          end = Offset(w * 0.35f, h * 0.18f),
        ),
    )

    // Top-left curved orange accent ribbon
    val topLeftOrange =
      Path().apply {
        moveTo(0f, h * 0.15f)
        quadraticTo(w * 0.07f, h * 0.06f, w * 0.28f, 0f)
        lineTo(w * 0.33f, 0f)
        quadraticTo(w * 0.10f, h * 0.08f, 0f, h * 0.21f)
        close()
      }
    drawPath(
      path = topLeftOrange,
      brush =
        Brush.linearGradient(
          colors = listOf(PetrolOrange, PetrolOrangeDeep),
          start = Offset(0f, h * 0.18f),
          end = Offset(w * 0.30f, 0f),
        ),
    )

    // Top-left deep navy overlay curve softening the ribbon into background
    val topLeftOverlay =
      Path().apply {
        moveTo(w * 0.03f, h * 0.24f)
        quadraticTo(w * 0.08f, h * 0.09f, w * 0.36f, 0f)
        lineTo(w * 0.48f, 0f)
        quadraticTo(w * 0.16f, h * 0.12f, 0f, h * 0.28f)
        close()
      }
    drawPath(path = topLeftOverlay, color = SplashRibbonNavy.copy(alpha = 0.88f))

    // Bottom sweeping orange ribbon (right corner upward flow)
    val bottomOrange =
      Path().apply {
        moveTo(w * 0.56f, h)
        quadraticTo(w * 0.82f, h * 0.91f, w, h * 0.80f)
        lineTo(w, h * 0.875f)
        quadraticTo(w * 0.84f, h * 0.95f, w * 0.68f, h)
        close()
      }
    drawPath(
      path = bottomOrange,
      brush =
        Brush.linearGradient(
          colors = listOf(PetrolOrangeDeep, PetrolOrange, Color(0xFFFF9838)),
          start = Offset(w * 0.56f, h),
          end = Offset(w, h * 0.82f),
        ),
    )

    // Bottom sweeping electric blue ribbon
    val bottomBlue =
      Path().apply {
        moveTo(0f, h * 0.965f)
        quadraticTo(w * 0.26f, h * 0.895f, w * 0.60f, h * 0.925f)
        quadraticTo(w * 0.84f, h * 0.945f, w, h * 0.855f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
      }
    drawPath(
      path = bottomBlue,
      brush =
        Brush.linearGradient(
          colors =
            listOf(
              DieselBlueLight.copy(alpha = 0.92f),
              DieselBlue.copy(alpha = 0.86f),
              Color(0xFF0A245A).copy(alpha = 0.95f),
            ),
          start = Offset(0f, h * 0.95f),
          end = Offset(w, h * 0.88f),
        ),
    )

    // Bottom night-black foreground curve for depth
    val bottomDarkOverlay =
      Path().apply {
        moveTo(0f, h)
        quadraticTo(w * 0.28f, h * 0.925f, w * 0.64f, h * 0.955f)
        quadraticTo(w * 0.86f, h * 0.975f, w, h * 0.92f)
        lineTo(w, h)
        close()
      }
    drawPath(path = bottomDarkOverlay, color = SplashNightBlack.copy(alpha = 0.92f))
  }
}
