package com.example.data.remote

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

object GoogleAuthHelper {
  private const val TAG = "Auth"

  fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    auth: FirebaseAuth?,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope,
  ) {
    if (auth == null) {
      onUnauthenticated()
      return
    }
    if (auth.currentUser != null) {
      onAuthSuccess()
      return
    }
    val clientId =
      try {
        context.getString(R.string.default_web_client_id).takeIf { it.isNotBlank() }
          ?: run {
            onUnauthenticated()
            return
          }
      } catch (_: Exception) {
        onUnauthenticated()
        return
      }

    val googleIdOption =
      GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()

    val request = GetCredentialRequest.Builder().addCredentialOption(googleIdOption).build()

    scope.launch {
      try {
        val cred = credentialManager.getCredential(context, request).credential
        if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
          val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
          auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
          runCatching { auth.currentUser?.reload()?.await() }
          runCatching { auth.currentUser?.getIdToken(true)?.await() }
          onAuthSuccess()
        } else {
          onUnauthenticated()
        }
      } catch (e: CancellationException) {
        throw e
      } catch (_: Exception) {
        onUnauthenticated()
      }
    }
  }

  fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    auth: FirebaseAuth?,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {},
  ) {
    if (auth == null) {
      onAuthError("Firebase Authentication is not configured for this build.")
      return
    }

    val activity = context.findActivity()
    if (activity == null) {
      onAuthError("Unable to open Google Sign-In dialog from current screen.")
      return
    }

    val clientId =
      try {
        context.getString(R.string.default_web_client_id).takeIf { it.isNotBlank() }
          ?: run {
            onAuthError("Google Sign-In configuration missing: default_web_client_id is empty.")
            return
          }
      } catch (_: Exception) {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found.")
        return
      }

    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()

    scope.launch {
      try {
        val cred = credentialManager.getCredential(activity, request).credential
        if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
          val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
          auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
          runCatching { auth.currentUser?.reload()?.await() }
          runCatching { auth.currentUser?.getIdToken(true)?.await() }
          onAuthSuccess()
        } else {
          onAuthError("Unexpected credential type returned by Google Sign-In.")
        }
      } catch (e: GetCredentialCancellationException) {
        Log.w(TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
        onAuthCancelled()
      } catch (e: NoCredentialException) {
        Log.w(TAG, "No Google credentials available on device: ${e.message}", e)
        onAuthError("No Google account found on this device. Add a Google account in Settings and try again.")
      } catch (e: GetCredentialException) {
        Log.e(TAG, "Credential Manager error during Google Sign-In", e)
        onAuthError(e.localizedMessage ?: "Google Sign-In failed. Please try again.")
      } catch (e: FirebaseNetworkException) {
        Log.w(TAG, "Network unavailable during Google Sign-In", e)
        onAuthError("No internet connection. Please connect to sign in with Google.")
      } catch (e: FirebaseAuthInvalidCredentialsException) {
        Log.e(TAG, "Invalid or expired Google credential", e)
        onAuthError("Google credential expired or invalid. Please sign in again.")
      } catch (e: FirebaseAuthException) {
        Log.e(TAG, "Firebase Auth failed (${e.errorCode})", e)
        onAuthError(e.localizedMessage ?: "Authentication failed. Please try again.")
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Google Sign-In failed", e)
        onAuthError(e.localizedMessage ?: "Sign in failed. Please try again.")
      }
    }
  }

  fun signOut(
    credentialManager: CredentialManager?,
    auth: FirebaseAuth?,
    beforeSignOut: suspend () -> Unit = {},
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {},
  ) {
    scope.launch {
      withContext(NonCancellable) {
        try {
          beforeSignOut()
          credentialManager?.clearCredentialState(ClearCredentialStateRequest())
        } catch (e: Exception) {
          Log.w(TAG, "Failed to clear credential state: ${e.message}")
        } finally {
          runCatching { auth?.signOut() }
          onSignOutComplete()
        }
      }
    }
  }

  private tailrec fun Context.findActivity(): Activity? =
    when (this) {
      is Activity -> this
      is ContextWrapper -> baseContext.findActivity()
      else -> null
    }
}
