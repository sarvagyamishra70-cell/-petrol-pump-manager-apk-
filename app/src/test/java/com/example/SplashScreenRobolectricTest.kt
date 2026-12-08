package com.example

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import com.example.data.model.FuelType
import com.example.data.model.TankSummary
import com.example.ui.components.TankGaugeCard
import com.example.ui.screens.FuelDeskSplashScreen
import com.example.ui.theme.FuelDeskTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SplashScreenRobolectricTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  @Config(sdk = [36], qualifiers = "w390dp-h844dp")
  fun `splash screen renders title tagline logo and Sarvagya Mishra credit without loader when ready`() {
    composeTestRule.setContent {
      FuelDeskTheme { FuelDeskSplashScreen(showLoadingIndicator = false) }
    }

    composeTestRule.onNodeWithTag("splash_screen_root").assertIsDisplayed()
    composeTestRule.onNodeWithTag("splash_logo").assertIsDisplayed()
    composeTestRule.onNodeWithContentDescription("Petrol Pump Manager logo").assertIsDisplayed()
    composeTestRule.onNodeWithText("Petrol Pump").assertIsDisplayed()
    composeTestRule.onNodeWithText("Manager").assertIsDisplayed()
    composeTestRule.onNodeWithText("Manage  •  Track  •  Calculate").assertIsDisplayed()
    composeTestRule.onNodeWithText("Powered by").assertIsDisplayed()
    composeTestRule.onNodeWithText("Created by").assertIsDisplayed()
    composeTestRule.onNodeWithText("Sarvagya Mishra").assertIsDisplayed()
    composeTestRule.onNodeWithText("Initializing your workspace...").assertDoesNotExist()
  }

  @Test
  @Config(sdk = [36], qualifiers = "w390dp-h844dp")
  fun `splash screen shows initialization loader only when initialization is active`() {
    var initializing by mutableStateOf(true)
    composeTestRule.setContent {
      FuelDeskTheme {
        Box(modifier = Modifier.fillMaxSize()) {
          AnimatedVisibility(
            visible = initializing,
            enter = EnterTransition.None,
            exit = fadeOut(animationSpec = tween(250)),
          ) {
            FuelDeskSplashScreen(showLoadingIndicator = true)
          }
          if (!initializing) {
            Text("Main Dashboard Ready")
          }
        }
      }
    }

    composeTestRule.onNodeWithText("Initializing your workspace...").assertIsDisplayed()

    composeTestRule.runOnUiThread { initializing = false }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("Main Dashboard Ready").assertIsDisplayed()
    composeTestRule.onNodeWithTag("splash_screen_root").assertDoesNotExist()
  }

  @Test
  @Config(sdk = [36], qualifiers = "w320dp-h540dp")
  fun `splash screen remains legible and unclipped on compact phone size`() {
    composeTestRule.setContent {
      FuelDeskTheme { FuelDeskSplashScreen(showLoadingIndicator = true) }
    }

    composeTestRule.onNodeWithText("Petrol Pump").assertIsDisplayed()
    composeTestRule.onNodeWithText("Manager").assertIsDisplayed()
    composeTestRule.onNodeWithText("Manage  •  Track  •  Calculate").assertIsDisplayed()
    composeTestRule.onNodeWithText("Initializing your workspace...").assertIsDisplayed()
    composeTestRule.onNodeWithText("Sarvagya Mishra").assertIsDisplayed()
  }

  @Test
  @Config(sdk = [36], qualifiers = "w840dp-h1000dp")
  fun `splash screen remains legible and unclipped on tablet size`() {
    composeTestRule.setContent {
      FuelDeskTheme { FuelDeskSplashScreen(showLoadingIndicator = true) }
    }

    composeTestRule.onNodeWithText("Petrol Pump").assertIsDisplayed()
    composeTestRule.onNodeWithText("Manager").assertIsDisplayed()
    composeTestRule.onNodeWithText("Manage  •  Track  •  Calculate").assertIsDisplayed()
    composeTestRule.onNodeWithText("Initializing your workspace...").assertIsDisplayed()
    composeTestRule.onNodeWithText("Sarvagya Mishra").assertIsDisplayed()
  }

  @Test
  @Config(sdk = [36], qualifiers = "w390dp-h844dp")
  fun `MainActivity uses Theme_MyApplication with native v31 splash attributes and does not finish on launch`() {
    val activityController = org.robolectric.Robolectric.buildActivity(MainActivity::class.java).setup()
    val activity = activityController.get()
    val info = activity.packageManager.getActivityInfo(activity.componentName, 0)
    org.junit.Assert.assertEquals(R.style.Theme_MyApplication, info.themeResource)
    org.junit.Assert.assertFalse(activity.isFinishing)
    activityController.pause().stop().destroy()
  }

  @Test
  @Config(sdk = [36], qualifiers = "w390dp-h844dp")
  fun `MainActivity transitions from Petrol Pump Manager splash to GoogleSignIn then offline FirstTimeSetup and Dashboard and stays open`() {
    val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    kotlinx.coroutines.runBlocking {
      val repo = (context as FuelDeskApplication).repository
      repo.initializeDefaults()
      repo.resetAllData()
    }

    val scenario = androidx.test.core.app.ActivityScenario.launch(MainActivity::class.java)
    try {
      composeTestRule.waitUntil(timeoutMillis = 10_000L) {
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        composeTestRule
          .onAllNodes(androidx.compose.ui.test.hasTestTag("google_sign_in_screen"))
          .fetchSemanticsNodes()
          .isNotEmpty()
      }
      // Advance past the 320ms splash fadeOut transition
      composeTestRule.mainClock.advanceTimeBy(1000L)
      composeTestRule.waitForIdle()
      org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

      composeTestRule.onNodeWithTag("splash_screen_root").assertDoesNotExist()
      composeTestRule.onNodeWithTag("google_sign_in_screen").assertIsDisplayed()

      // Choose Offline Local Mode to enter existing offline FirstTimeSetup flow
      composeTestRule
        .onNodeWithTag("google_sign_in_list")
        .performScrollToNode(androidx.compose.ui.test.hasTestTag("continue_offline_mode_button"))
      composeTestRule.onNodeWithTag("continue_offline_mode_button").performClick()

      composeTestRule.waitUntil(timeoutMillis = 10_000L) {
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        composeTestRule
          .onAllNodes(androidx.compose.ui.test.hasTestTag("setup_screen_root"))
          .fetchSemanticsNodes()
          .isNotEmpty()
      }
      composeTestRule.onNodeWithTag("setup_screen_root").assertIsDisplayed()

      // Complete first-time setup
      composeTestRule.onNodeWithTag("setup_station_name").performTextReplacement("Apex Fuel Station")
      composeTestRule.onNodeWithTag("setup_petrol_opening_stock").performTextReplacement("5000")
      composeTestRule.onNodeWithTag("setup_diesel_opening_stock").performTextReplacement("8000")
      composeTestRule
        .onNodeWithTag("setup_list")
        .performScrollToNode(androidx.compose.ui.test.hasTestTag("complete_setup_button"))
      composeTestRule.onNodeWithTag("complete_setup_button").performClick()

      composeTestRule.waitUntil(timeoutMillis = 10_000L) {
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        composeTestRule
          .onAllNodes(androidx.compose.ui.test.hasText("Today's Overview"))
          .fetchSemanticsNodes()
          .isNotEmpty()
      }
      composeTestRule.onNodeWithTag("setup_screen_root").assertDoesNotExist()
      composeTestRule.onNodeWithText("Today's Overview").assertIsDisplayed()
      scenario.onActivity { activity ->
        org.junit.Assert.assertFalse(
          "Activity should remain open after dashboard loads",
          activity.isFinishing || activity.isDestroyed,
        )
      }
    } finally {
      scenario.close()
    }
  }

  @Test
  @Config(sdk = [36], qualifiers = "w390dp-h844dp")
  fun `MainActivity skips FirstTimeSetupScreen and opens directly to Dashboard after offline continuation on subsequent launches`() {
    val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    kotlinx.coroutines.runBlocking {
      val repo = (context as FuelDeskApplication).repository
      repo.initializeDefaults()
      repo.completeFirstTimeSetup(
        stationName = "Saved Station",
        petrolOpeningStock = 6000.0,
        dieselOpeningStock = 9000.0,
        petrolCapacity = 20000.0,
        dieselCapacity = 30000.0,
        petrolLowLimit = 2000.0,
        dieselLowLimit = 3000.0,
      )
    }

    val scenario = androidx.test.core.app.ActivityScenario.launch(MainActivity::class.java)
    try {
      composeTestRule.waitUntil(timeoutMillis = 10_000L) {
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        composeTestRule
          .onAllNodes(androidx.compose.ui.test.hasTestTag("google_sign_in_screen"))
          .fetchSemanticsNodes()
          .isNotEmpty()
      }
      composeTestRule.mainClock.advanceTimeBy(1000L)
      composeTestRule.waitForIdle()
      org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

      composeTestRule.onNodeWithTag("splash_screen_root").assertDoesNotExist()
      composeTestRule
        .onNodeWithTag("google_sign_in_list")
        .performScrollToNode(androidx.compose.ui.test.hasTestTag("continue_offline_mode_button"))
      composeTestRule.onNodeWithTag("continue_offline_mode_button").performClick()

      composeTestRule.waitUntil(timeoutMillis = 10_000L) {
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        composeTestRule
          .onAllNodes(androidx.compose.ui.test.hasText("Today's Overview"))
          .fetchSemanticsNodes()
          .isNotEmpty()
      }
      composeTestRule.onNodeWithTag("setup_screen_root").assertDoesNotExist()
      composeTestRule.onNodeWithText("Today's Overview").assertIsDisplayed()
    } finally {
      scenario.close()
    }
  }

  @Test
  @Config(sdk = [36], qualifiers = "w390dp-h844dp")
  fun `splash screen and tank gauge handle zero-size and over-capacity bounds safely without crashing`() {
    composeTestRule.setContent {
      FuelDeskTheme {
        Box(modifier = Modifier.fillMaxSize()) {
          FuelDeskSplashScreen(
            showLoadingIndicator = true,
            modifier = Modifier.size(0.dp),
          )
          TankGaugeCard(
            tank =
              TankSummary(
                fuelType = FuelType.PETROL,
                capacityLitres = 10000.0,
                currentStockLitres = 12500.0,
                openingStockToday = 12650.0,
                receivedToday = 0.0,
                soldToday = 150.0,
                adjustmentsToday = 0.0,
                lowStockLimitLitres = 2000.0,
                defaultPricePerLitre = 96.5,
              )
          )
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Petrol").assertIsDisplayed()
  }
}
