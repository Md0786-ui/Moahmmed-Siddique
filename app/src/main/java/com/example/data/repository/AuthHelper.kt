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

data class SecuritySettings(
  val activePin: String = PasscodeStore.DEFAULT_PIN,
  val businessName: String = "Digital Stock",
  val appLockEnabled: Boolean = false,
  val fingerprintEnabled: Boolean = true,
  val activeEntryDateMs: Long? = null,
  val shopLogoUpdatedAt: Long = 0L,
)

class PasscodeStore(private val context: Context) {
  companion object {
    const val DEFAULT_PIN = "001984"
    private val KEY_PIN = stringPreferencesKey("app_passcode")
    private val KEY_BUSINESS_NAME = stringPreferencesKey("business_header_name")
    private val KEY_APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
    private val KEY_FINGERPRINT_ENABLED = booleanPreferencesKey("fingerprint_lock_enabled")
    private val KEY_ACTIVE_ENTRY_DATE_MS = longPreferencesKey("active_entry_date_ms")
    private val KEY_SHOP_LOGO_UPDATED_AT = longPreferencesKey("shop_logo_updated_at")
  }

  val securitySettingsFlow: Flow<SecuritySettings> =
    context.passcodeDataStore.data.map { prefs ->
      SecuritySettings(
        activePin = prefs[KEY_PIN]?.takeIf { it.length == 6 } ?: DEFAULT_PIN,
        businessName =
          prefs[KEY_BUSINESS_NAME]?.takeIf {
            it.isNotBlank() && it != "Tabani Digital Stock" && it != "Digital Stock Aap"
          } ?: "Digital Stock",
        appLockEnabled = prefs[KEY_APP_LOCK_ENABLED] ?: false,
        fingerprintEnabled = prefs[KEY_FINGERPRINT_ENABLED] ?: true,
        activeEntryDateMs = prefs[KEY_ACTIVE_ENTRY_DATE_MS]?.takeIf { it > 0L },
        shopLogoUpdatedAt = prefs[KEY_SHOP_LOGO_UPDATED_AT] ?: 0L,
      )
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

  suspend fun setAppLockEnabled(enabled: Boolean) {
    context.passcodeDataStore.edit { prefs ->
      prefs[KEY_APP_LOCK_ENABLED] = enabled
    }
  }

  suspend fun setFingerprintEnabled(enabled: Boolean) {
    context.passcodeDataStore.edit { prefs ->
      prefs[KEY_FINGERPRINT_ENABLED] = enabled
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

  suspend fun setShopLogoUpdatedAt(timestampMs: Long) {
    context.passcodeDataStore.edit { prefs ->
      prefs[KEY_SHOP_LOGO_UPDATED_AT] = timestampMs.coerceAtLeast(0L)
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
