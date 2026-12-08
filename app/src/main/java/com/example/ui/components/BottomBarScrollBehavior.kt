package com.example.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.distinctUntilChanged

@Stable
class BottomBarScrollController(
  private val hideThresholdPx: Float,
  private val showThresholdPx: Float,
) {
  var isVisible by mutableStateOf(true)
    private set

  var isActive: Boolean = true

  private var accumulatedDownPx = 0f
  private var accumulatedUpPx = 0f
  private var lastDirection = 0 // -1 = down, 1 = up, 0 = neutral

  val nestedScrollConnection =
    object : NestedScrollConnection {
      override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
      ): Offset {
        onVerticalScroll(consumedY = consumed.y, availableY = available.y)
        return Offset.Zero
      }
    }

  fun onVerticalScroll(consumedY: Float, availableY: Float) {
    if (!isActive) return

    if (consumedY < -0.5f) {
      // Scrolling down toward lower content
      accumulatedUpPx = 0f
      lastDirection = -1
      accumulatedDownPx += -consumedY
      if (accumulatedDownPx >= hideThresholdPx) {
        if (isVisible) {
          isVisible = false
        }
        accumulatedDownPx = 0f
      }
    } else if (consumedY > 0.5f) {
      // Scrolling up toward top content
      accumulatedDownPx = 0f
      lastDirection = 1
      accumulatedUpPx += consumedY
      if (accumulatedUpPx >= showThresholdPx) {
        if (!isVisible) {
          isVisible = true
        }
        accumulatedUpPx = 0f
      }
    }

    // Top-boundary overscroll while pulling downward (scrolling up)
    if (availableY > 0.5f && consumedY >= -0.5f) {
      accumulatedDownPx = 0f
      accumulatedUpPx = 0f
      lastDirection = 1
      if (!isVisible) {
        isVisible = true
      }
    }
  }

  fun onContainerScrollStateChanged(
    atTop: Boolean,
    canScrollAnyDirection: Boolean,
    isScrollInProgress: Boolean,
  ) {
    if (!isActive) return

    if (!canScrollAnyDirection && !isScrollInProgress) {
      resetVisible()
      return
    }

    if (atTop && !isVisible && (!isScrollInProgress || lastDirection >= 0)) {
      isVisible = true
      accumulatedDownPx = 0f
      accumulatedUpPx = 0f
    }
  }

  fun resetVisible() {
    isVisible = true
    accumulatedDownPx = 0f
    accumulatedUpPx = 0f
    lastDirection = 0
  }
}

val LocalBottomBarScrollController = compositionLocalOf<BottomBarScrollController?> { null }

@Composable
fun rememberBottomBarScrollController(
  hideThreshold: Dp = 28.dp,
  showThreshold: Dp = 16.dp,
): BottomBarScrollController {
  val density = LocalDensity.current
  val hideThresholdPx = with(density) { hideThreshold.toPx() }
  val showThresholdPx = with(density) { showThreshold.toPx() }
  return remember(hideThresholdPx, showThresholdPx) {
    BottomBarScrollController(
      hideThresholdPx = hideThresholdPx,
      showThresholdPx = showThresholdPx,
    )
  }
}

@Composable
fun BindBottomBarLazyListState(listState: LazyListState) {
  val controller = LocalBottomBarScrollController.current ?: return
  LaunchedEffect(controller, listState) {
    snapshotFlow {
        val atTop = !listState.canScrollBackward
        val canScrollAny = listState.canScrollBackward || listState.canScrollForward
        Triple(atTop, canScrollAny, listState.isScrollInProgress)
      }
      .distinctUntilChanged()
      .collect { (atTop, canScrollAny, isScrolling) ->
        controller.onContainerScrollStateChanged(
          atTop = atTop,
          canScrollAnyDirection = canScrollAny,
          isScrollInProgress = isScrolling,
        )
      }
  }
}
