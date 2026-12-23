package com.example.data.repository

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private val Context.passcodeDataStore by preferencesDataStore(name = "tabani_security_prefs")

class PasscodeStore(private val context: Context) {
  companion object {
    const val DEFAULT_PIN = "001984"
    private val KEY_PIN = stringPreferencesKey("app_passcode")
    private val KEY_BUSINESS_NAME = stringPreferencesKey("business_header_name")
    private val KEY_FINGERPRINT_ENABLED = booleanPreferencesKey("fingerprint_lock_enabled")
    private val KEY_FINGERPRINT_ONLY = booleanPreferencesKey("fingerprint_only_strict")
    private val KEY_ACTIVE_ENTRY_DATE_MS = longPreferencesKey("active_entry_date_ms")
  }

  val activePinFlow: Flow<String> =
    context.passcodeDataStore.data.map { prefs ->
      prefs[KEY_PIN]?.takeIf { it.length == 6 } ?: DEFAULT_PIN
    }

  val businessNameFlow: Flow<String> =
    context.passcodeDataStore.data.map { prefs ->
      prefs[KEY_BUSINESS_NAME]?.takeIf { it.isNotBlank() } ?: "Tabani Digital Stock"
    }

  val fingerprintEnabledFlow: Flow<Boolean> =
    context.passcodeDataStore.data.map { prefs ->
      prefs[KEY_FINGERPRINT_ENABLED] ?: true
    }

  val fingerprintOnlyModeFlow: Flow<Boolean> =
    context.passcodeDataStore.data.map { prefs ->
      prefs[KEY_FINGERPRINT_ONLY] ?: false
    }

  val activeEntryDateMsFlow: Flow<Long?> =
    context.passcodeDataStore.data.map { prefs ->
      prefs[KEY_ACTIVE_ENTRY_DATE_MS]?.takeIf { it > 0L }
    }

  suspend fun updatePin(newPin: String) {
    require(newPin.length == 6 && newPin.all { it.isDigit() }) {
      "Passcode must be 6 digits"
    }
    context.passcodeDataStore.edit { prefs -> prefs[KEY_PIN] = newPin }
  }

  suspend fun resetPinToDefault() {
    context.passcodeDataStore.edit { prefs -> prefs[KEY_PIN] = DEFAULT_PIN }
  }

  suspend fun updateBusinessName(name: String) {
    val clean = name.trim().take(50)
    if (clean.isNotEmpty()) {
      context.passcodeDataStore.edit { prefs -> prefs[KEY_BUSINESS_NAME] = clean }
    }
  }

  suspend fun setFingerprintEnabled(enabled: Boolean) {
    context.passcodeDataStore.edit { prefs ->
      prefs[KEY_FINGERPRINT_ENABLED] = enabled
      if (!enabled) {
        prefs[KEY_FINGERPRINT_ONLY] = false
      }
    }
  }

  suspend fun setFingerprintOnlyMode(enabled: Boolean) {
    context.passcodeDataStore.edit { prefs ->
      prefs[KEY_FINGERPRINT_ONLY] = enabled
      if (enabled) {
        prefs[KEY_FINGERPRINT_ENABLED] = true
      }
    }
  }

  suspend fun setActiveEntryDateMs(epochMs: Long?) {
    context.passcodeDataStore.edit { prefs ->
      if (epochMs == null || epochMs <= 0L) {
        prefs.remove(KEY_ACTIVE_ENTRY_DATE_MS)
      } else {
        prefs[KEY_ACTIVE_ENTRY_DATE_MS] = epochMs
      }
    }
  }
}

fun attemptAutoSignIn(
  context: Context,
  credentialManager: CredentialManager,
  onAuthSuccess: () -> Unit,
  onUnauthenticated: () -> Unit,
  scope: CoroutineScope,
) {
  if (Firebase.auth.currentUser != null) {
    onAuthSuccess()
    return
  }
  val clientId =
    try {
      context.getString(R.string.default_web_client_id)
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
        Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
        onAuthSuccess()
      } else {
        onUnauthenticated()
      }
    } catch (_: Exception) {
      onUnauthenticated()
    }
  }
}

fun onGoogleSignInClicked(
  context: Context,
  credentialManager: CredentialManager,
  onAuthSuccess: () -> Unit,
  onAuthError: (String) -> Unit,
  scope: CoroutineScope,
  onAuthCancelled: () -> Unit = {},
) {
  val clientId =
    try {
      context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
      onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
      return
    }
  val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
  val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()
  scope.launch {
    try {
      val cred = credentialManager.getCredential(context as Activity, request).credential
      if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
        Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
        onAuthSuccess()
      } else {
        onAuthError("Unexpected credential type")
      }
    } catch (e: GetCredentialCancellationException) {
      Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
      onAuthCancelled()
    } catch (e: Exception) {
      Log.e("Auth", "Google Sign-In failed", e)
      onAuthError(e.localizedMessage ?: "Sign in failed")
    }
  }
}

fun signOut(
  credentialManager: CredentialManager,
  scope: CoroutineScope,
  onSignOutComplete: () -> Unit = {},
) {
  scope.launch {
    withContext(NonCancellable) {
      try {
        credentialManager.clearCredentialState(ClearCredentialStateRequest())
      } catch (e: Exception) {
        Log.w("Auth", "Failed to clear credential state: ${e.message}")
      } finally {
        Firebase.auth.signOut()
        onSignOutComplete()
      }
    }
  }
}
