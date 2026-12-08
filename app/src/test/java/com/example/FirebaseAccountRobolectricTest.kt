package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.FuelDeskDatabase
import com.example.data.model.AppSettingsEntity
import com.example.data.model.FuelSaleEntity
import com.example.data.model.FuelType
import com.example.data.model.PaymentMethod
import com.example.data.model.ThemeMode
import com.example.data.model.UserProfile
import com.example.data.model.UserProfileSanitizer
import com.example.data.remote.AccountRepository
import com.example.data.remote.AccountUser
import com.example.data.remote.ConnectivityObserver
import com.example.data.remote.FirebaseAccountRepository
import com.example.data.remote.OperationType
import com.example.data.remote.UserProfileSyncOutcome
import com.example.data.remote.handleFirestoreError
import com.example.data.remote.mapAccountErrorToUserMessage
import com.example.data.repository.FuelDeskRepository
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.FuelDeskTheme
import com.example.ui.viewmodel.AccountUiState
import com.example.ui.viewmodel.AccountViewModel
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FirebaseAccountRobolectricTest {

  @get:Rule val composeTestRule = createComposeRule()

  private class FakeConnectivityObserver(initialOnline: Boolean = true) : ConnectivityObserver {
    val mutableOnline = MutableStateFlow(initialOnline)
    override val isOnline: StateFlow<Boolean> = mutableOnline
  }

  private class FakeAccountRepository(
    initialUser: AccountUser? = null,
    override val isFirebaseAvailable: Boolean = true,
  ) : AccountRepository {
    val authFlow = MutableStateFlow(initialUser)
    val profileFlow = MutableStateFlow<Result<UserProfile?>?>(null)
    var syncCallCount = 0
    var nextSyncResult: Result<UserProfileSyncOutcome> =
      Result.success(UserProfileSyncOutcome.CREATED)
    var nextVerifyResult: Result<AccountUser?>? = null

    override val currentUser: AccountUser?
      get() = authFlow.value

    override fun authUserFlow(): Flow<AccountUser?> = authFlow

    override fun observeUserProfile(uid: String): Flow<Result<UserProfile?>> =
      profileFlow.let { state ->
        kotlinx.coroutines.flow.flow {
          state.collect { result ->
            if (result != null) emit(result) else emit(Result.success(null))
          }
        }
      }

    override suspend fun syncUserProfileOnLogin(
      user: AccountUser
    ): Result<UserProfileSyncOutcome> {
      syncCallCount++
      return nextSyncResult
    }

    override suspend fun verifySession(): Result<AccountUser?> =
      nextVerifyResult ?: Result.success(authFlow.value)
  }

  @Test
  fun `UserProfileSanitizer builds rule-aligned create and update payloads without id or immutable mutations`() {
    val createMap =
      UserProfileSanitizer.buildCreatePayload(
        uid = "uid_abc_123",
        rawName = "  Rajesh Patel  ",
        rawEmail = "  rajesh@example.com ",
        rawPhotoUrl = "https://lh3.googleusercontent.com/avatar.png",
      )

    assertFalse(createMap.containsKey("id"))
    assertEquals("uid_abc_123", createMap["userId"])
    assertEquals("Rajesh Patel", createMap["name"])
    assertEquals("rajesh@example.com", createMap["email"])
    assertEquals("https://lh3.googleusercontent.com/avatar.png", createMap["profilePhoto"])
    assertTrue(createMap["createdAt"] is FieldValue)
    assertTrue(createMap["lastLoginAt"] is FieldValue)

    val createWithoutPhoto =
      UserProfileSanitizer.buildCreatePayload(
        uid = "uid_abc_123",
        rawName = "   ",
        rawEmail = "pump.owner@example.com",
        rawPhotoUrl = null,
      )
    assertFalse(createWithoutPhoto.containsKey("profilePhoto"))
    assertEquals("pump.owner", createWithoutPhoto["name"])

    val longName = "X".repeat(200)
    val updateMap =
      UserProfileSanitizer.buildUpdatePayload(
        rawName = longName,
        rawEmail = "owner@example.com",
        rawPhotoUrl = "https://example.com/" + "a".repeat(2100),
      )
    assertFalse(updateMap.containsKey("id"))
    assertFalse(updateMap.containsKey("userId"))
    assertFalse(updateMap.containsKey("createdAt"))
    assertFalse(updateMap.containsKey("profilePhoto"))
    assertEquals(120, (updateMap["name"] as String).length)
    assertTrue(updateMap["lastLoginAt"] is FieldValue)
  }

  @Test
  fun `FirebaseAccountRepository and handleFirestoreError handle unconfigured Firebase gracefully`() =
    runTest {
      val repo = FirebaseAccountRepository(db = null, auth = null)
      assertFalse(repo.isFirebaseAvailable)
      assertNull(repo.currentUser)
      assertNull(repo.authUserFlow().first())
      assertNull(repo.observeUserProfile("uid_1").first().getOrNull())
      assertTrue(
        repo
          .syncUserProfileOnLogin(AccountUser("uid_1", "Test", "t@example.com", null))
          .isFailure
      )
      assertNull(repo.verifySession().getOrNull())

      val json =
        handleFirestoreError(
          exception = IllegalStateException("Simulated permission error"),
          operationType = OperationType.WRITE,
          path = "users/uid_1",
          auth = null,
        )
      val parsed = JSONObject(json)
      assertEquals("write", parsed.getString("operationType"))
      assertEquals("users/uid_1", parsed.getString("path"))
      assertEquals("Simulated permission error", parsed.getString("error"))
      assertTrue(parsed.has("authInfo"))

      val offlineMsg =
        mapAccountErrorToUserMessage(FirebaseNetworkException("offline"), isOnline = false)
      assertTrue(offlineMsg.contains("offline", ignoreCase = true))

      val permMsg =
        mapAccountErrorToUserMessage(
          FirebaseFirestoreException(
            "PERMISSION_DENIED",
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
          ),
          isOnline = true,
        )
      assertTrue(permMsg.contains("Permission denied", ignoreCase = true))
    }

  @Test
  fun `AccountViewModel syncs profile on login, persists session offline, retries on reconnect, and clears on sign-out`() =
    runTest {
      val dispatcher = StandardTestDispatcher(testScheduler)
      Dispatchers.setMain(dispatcher)
      try {
        val connectivity = FakeConnectivityObserver(initialOnline = true)
        val repo = FakeAccountRepository(initialUser = null)
        val vm = AccountViewModel(repo, connectivity, auth = null)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect() }
        advanceUntilIdle()

        // Signed-out state initially
        assertFalse(vm.uiState.value.isSignedIn)
        assertEquals(0, repo.syncCallCount)

        // Cancel sign-in resets loading cleanly without error
        vm.onSignInStarted()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isSigningIn)
        vm.onSignInCancelled()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isSigningIn)
        assertNull(vm.uiState.value.errorMessage)

        // First sign-in triggers Firestore profile creation once
        val user = AccountUser("uid_101", "Asha Verma", "asha@fuelpump.in", "https://img/asha.png")
        repo.nextSyncResult = Result.success(UserProfileSyncOutcome.CREATED)
        repo.authFlow.value = user
        repo.profileFlow.value =
          Result.success(
            UserProfile(
              id = "uid_101",
              userId = "uid_101",
              name = "Asha Verma",
              email = "asha@fuelpump.in",
              profilePhoto = "https://img/asha.png",
              createdAt = Timestamp(Date(1_700_000_000_000L)),
              lastLoginAt = Timestamp(Date(1_700_000_000_000L)),
            )
          )
        vm.onSignInSucceeded()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isSignedIn)
        assertEquals("Asha Verma", vm.uiState.value.displayName)
        assertEquals("asha@fuelpump.in", vm.uiState.value.email)
        assertTrue(vm.uiState.value.profileSynced)
        assertTrue(repo.syncCallCount >= 1)

        // Going offline keeps signed-in session active and displays offline status message
        connectivity.mutableOnline.value = false
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isSignedIn)
        assertFalse(vm.uiState.value.isOnline)

        // Returning online after error or reconnect works cleanly
        repo.nextSyncResult = Result.failure(IllegalStateException("Temporary failure"))
        connectivity.mutableOnline.value = true
        vm.retryProfileSync()
        advanceUntilIdle()
        assertEquals("Temporary failure", vm.uiState.value.errorMessage)

        vm.dismissError()
        advanceUntilIdle()
        assertNull(vm.uiState.value.errorMessage)

        // Sign out clears user profile state cleanly
        vm.signOut(credentialManager = null)
        repo.authFlow.value = null
        repo.profileFlow.value = Result.success(null)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isSignedIn)
        assertEquals("", vm.uiState.value.displayName)
        assertEquals("", vm.uiState.value.email)
      } finally {
        Dispatchers.resetMain()
      }
    }

  @Test
  fun `AccountViewModel handles expired session gracefully by showing re-auth message`() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    Dispatchers.setMain(dispatcher)
    try {
      val connectivity = FakeConnectivityObserver(initialOnline = true)
      val user = AccountUser("uid_expired", "Old User", "old@example.com", null)
      val repo = FakeAccountRepository(initialUser = user)
      repo.nextVerifyResult = Result.failure(IllegalStateException("Token expired"))

      val vm = AccountViewModel(repo, connectivity, auth = null)
      backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect() }
      advanceUntilIdle()

      assertEquals(0, repo.syncCallCount)
      assertTrue(vm.uiState.value.errorMessage?.contains("expired", ignoreCase = true) == true)
    } finally {
      Dispatchers.resetMain()
    }
  }

  @Test
  @Config(sdk = [36], qualifiers = "w390dp-h844dp")
  fun `SettingsScreen renders Google Account signed-out, signed-in, offline, and error states in Light and Dark themes`() {
    var themeMode by mutableStateOf(ThemeMode.DARK)
    var accountState by mutableStateOf(
      AccountUiState(
        isFirebaseAvailable = true,
        isSignedIn = false,
        isOnline = true,
      )
    )
    var signInClicks = 0
    var signOutClicks = 0
    var dismissClicks = 0

    composeTestRule.setContent {
      FuelDeskTheme(themeMode = themeMode) {
        SettingsScreen(
          settings = AppSettingsEntity(stationName = "Highway Fuel", themeMode = themeMode),
          onSaveSettings = { _, _ -> },
          onGenerateBackupJson = { "{}" },
          onRestoreBackupJson = {},
          onResetAllData = {},
          onNotify = {},
          onNavigateBack = {},
          accountUiState = accountState,
          onGoogleSignIn = { signInClicks++ },
          onGoogleSignOut = { signOutClicks++ },
          onDismissAccountError = { dismissClicks++ },
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("google_sign_in_button"))
    composeTestRule.onNodeWithTag("google_account_status_badge").assertTextContains("Offline mode • Not signed in")
    composeTestRule.onNodeWithTag("google_sign_in_button").performClick()
    composeTestRule.waitForIdle()
    assertEquals(1, signInClicks)

    // Switch to Signed-In Online state in Light theme
    composeTestRule.runOnUiThread {
      themeMode = ThemeMode.LIGHT
      accountState =
        AccountUiState(
          isFirebaseAvailable = true,
          isSignedIn = true,
          isOnline = true,
          userId = "uid_123",
          displayName = "Vikram Singh",
          email = "vikram@pump.com",
          photoUrl = null,
          profileSynced = true,
        )
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("google_sign_out_button"))
    composeTestRule.onNodeWithTag("google_account_status_badge").assertTextContains("Connected")
    composeTestRule.onNodeWithTag("account_user_name").assertTextContains("Vikram Singh")
    composeTestRule.onNodeWithTag("account_user_email").assertTextContains("vikram@pump.com")
    composeTestRule.onNodeWithTag("google_sign_out_button").performClick()
    composeTestRule.waitForIdle()
    assertEquals(1, signOutClicks)

    // Signed-In Offline state + Error Banner
    composeTestRule.runOnUiThread {
      accountState =
        accountState.copy(
          isOnline = false,
          errorMessage = "Network unavailable",
        )
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("google_account_error_banner"))
    composeTestRule.onNodeWithTag("google_account_status_badge").assertTextContains("Signed in • Offline")
    composeTestRule.onNodeWithTag("google_account_error_banner").assertIsDisplayed()
    composeTestRule.onNodeWithText("Dismiss").performClick()
    composeTestRule.waitForIdle()
    assertEquals(1, dismissClicks)
  }

  @Test
  fun `Existing offline Room features continue working without Google Sign-In`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db =
      Room.inMemoryDatabaseBuilder(context, FuelDeskDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    try {
      val repo = FuelDeskRepository(db.fuelDeskDao())
      repo.initializeDefaults()
      repo.updateOpeningStock(FuelType.PETROL, 4000.0)
      repo.recordSale(
        FuelSaleEntity(
          fuelType = FuelType.PETROL,
          litresSold = 250.0,
          totalAmount = 25000.0,
          paymentMethod = PaymentMethod.CASH,
          timestampMillis = System.currentTimeMillis(),
        )
      )
      val summary = repo.tankSummariesFlow.first()[FuelType.PETROL]!!
      assertEquals(3750.0, summary.currentStockLitres, 0.01)
    } finally {
      db.close()
    }
  }
}
