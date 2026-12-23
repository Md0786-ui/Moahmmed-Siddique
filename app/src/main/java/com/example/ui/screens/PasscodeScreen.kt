package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.util.BiometricAuthHelper
import com.example.util.BiometricAuthHelper.findFragmentActivity
import com.example.util.BiometricAvailability
import kotlin.math.roundToInt

@Composable
fun PasscodeScreen(
  expectedPin: String,
  businessName: String,
  fingerprintEnabled: Boolean,
  fingerprintOnlyMode: Boolean,
  onUnlocked: () -> Unit,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val fragmentActivity = remember(context) { context.findFragmentActivity() }
  var biometricStatus by remember(context) {
    mutableStateOf(BiometricAuthHelper.checkAvailability(context))
  }
  DisposableEffect(lifecycleOwner, context) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        biometricStatus = BiometricAuthHelper.checkAvailability(context)
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }
  val canUseFingerprint =
    fingerprintEnabled &&
      biometricStatus == BiometricAvailability.AVAILABLE &&
      fragmentActivity != null

  // If strict fingerprint-only mode is ON and device still has enrolled biometrics,
  // hide the PIN pad so only the owner's fingerprint can unlock the app.
  val strictFingerprintActive = fingerprintOnlyMode && canUseFingerprint

  var enteredPin by remember { mutableStateOf("") }
  var errorMessage by remember { mutableStateOf<String?>(null) }
  var biometricAutoPrompted by remember { mutableStateOf(false) }
  val shakeOffset = remember { Animatable(0f) }

  fun triggerFingerprintScan() {
    val activity = fragmentActivity ?: return
    errorMessage = null
    BiometricAuthHelper.authenticate(
      activity = activity,
      title = "Fingerprint Lock — $businessName",
      subtitle =
        if (strictFingerprintActive) "Sirf aapke fingerprint se khulega"
        else "Touch fingerprint sensor to unlock",
      negativeButtonText = if (strictFingerprintActive) "Cancel" else "Use PIN",
      onSuccess = {
        errorMessage = null
        onUnlocked()
      },
      onError = { msg -> errorMessage = msg },
      onCancelled = {},
    )
  }

  LaunchedEffect(canUseFingerprint) {
    if (canUseFingerprint && !biometricAutoPrompted) {
      biometricAutoPrompted = true
      triggerFingerprintScan()
    }
  }

  LaunchedEffect(enteredPin) {
    if (!strictFingerprintActive && enteredPin.length == 6) {
      if (enteredPin == expectedPin) {
        errorMessage = null
        onUnlocked()
      } else {
        errorMessage = "Incorrect passcode. Please try again."
        for (target in listOf(-16f, 16f, -12f, 12f, -6f, 6f, 0f)) {
          shakeOffset.animateTo(target, animationSpec = tween(40))
        }
        enteredPin = ""
      }
    }
  }

  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(
          Brush.verticalGradient(
            listOf(
              MaterialTheme.colorScheme.primary,
              MaterialTheme.colorScheme.primaryContainer,
              MaterialTheme.colorScheme.background,
            )
          )
        )
        .safeDrawingPadding(),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier =
        Modifier.widthIn(max = 420.dp)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 24.dp, vertical = 20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Surface(
        shape = RoundedCornerShape(20.dp),
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        modifier = Modifier.size(84.dp),
      ) {
        Image(
          painter = painterResource(id = R.drawable.ic_tabani_logo_raw),
          contentDescription = "Tabani Digital Stock emblem",
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
      }

      Spacer(modifier = Modifier.height(16.dp))

      Text(
        text = businessName,
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onPrimary,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.VerifiedUser,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.secondary,
          modifier = Modifier.size(16.dp),
        )
        Text(
          text = "OFFICIAL STOCK & KATTA LEDGER",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
        )
      }

      Spacer(modifier = Modifier.height(24.dp))

      Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(20.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          if (strictFingerprintActive) {
            Surface(
              shape = CircleShape,
              color = MaterialTheme.colorScheme.primaryContainer,
              border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
              modifier =
                Modifier.size(92.dp)
                  .clip(CircleShape)
                  .clickable { triggerFingerprintScan() }
                  .testTag("fingerprint_strict_scan_circle"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Filled.Fingerprint,
                  contentDescription = "Scan fingerprint",
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(52.dp),
                )
              }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
              text = "Fingerprint Lock Active",
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = "Sirf aapke device fingerprint se hi yeh app khulega. Koi aur PIN se bhi open nahi kar sakta.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
            )

            AnimatedVisibility(visible = errorMessage != null) {
              Text(
                text = errorMessage.orEmpty(),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 12.dp).testTag("pin_error_text"),
              )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Button(
              onClick = { triggerFingerprintScan() },
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = MaterialTheme.colorScheme.primary,
                  contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
              shape = RoundedCornerShape(14.dp),
              modifier =
                Modifier.fillMaxWidth()
                  .height(52.dp)
                  .testTag("fingerprint_unlock_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.Fingerprint,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text("Scan Fingerprint to Unlock", fontWeight = FontWeight.Bold)
            }
          } else {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = "Passcode lock",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
              )
              Text(
                text = "Enter 6-Digit Passcode",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
              modifier =
                Modifier.offset { IntOffset(shakeOffset.value.roundToInt(), 0) }
                  .testTag("pin_dots_row"),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              repeat(6) { index ->
                val filled = index < enteredPin.length
                Box(
                  modifier =
                    Modifier.size(18.dp)
                      .clip(CircleShape)
                      .background(
                        if (filled) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant
                      )
                      .border(
                        width = 1.5.dp,
                        color =
                          if (filled) MaterialTheme.colorScheme.primary
                          else MaterialTheme.colorScheme.outline,
                        shape = CircleShape,
                      )
                )
              }
            }

            AnimatedVisibility(visible = errorMessage != null) {
              Text(
                text = errorMessage.orEmpty(),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 12.dp).testTag("pin_error_text"),
              )
            }

            Spacer(modifier = Modifier.height(20.dp))

            val keypadRows =
              listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
                listOf("CLR", "0", "DEL"),
              )

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
              keypadRows.forEach { row ->
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                  row.forEach { key ->
                    PinKeyButton(
                      label = key,
                      onClick = {
                        errorMessage = null
                        when (key) {
                          "CLR" -> enteredPin = ""
                          "DEL" -> if (enteredPin.isNotEmpty()) enteredPin = enteredPin.dropLast(1)
                          else -> if (enteredPin.length < 6) enteredPin += key
                        }
                      },
                    )
                  }
                }
              }
            }

            if (canUseFingerprint) {
              Spacer(modifier = Modifier.height(16.dp))
              FilledTonalButton(
                onClick = { triggerFingerprintScan() },
                shape = RoundedCornerShape(14.dp),
                modifier =
                  Modifier.fillMaxWidth()
                    .height(48.dp)
                    .testTag("fingerprint_unlock_button"),
              ) {
                Icon(
                  imageVector = Icons.Filled.Fingerprint,
                  contentDescription = null,
                  modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Scan Fingerprint", fontWeight = FontWeight.SemiBold)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun PinKeyButton(label: String, onClick: () -> Unit) {
  val isAction = label == "CLR" || label == "DEL"
  Surface(
    shape = CircleShape,
    color =
      if (isAction) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
      else MaterialTheme.colorScheme.surfaceVariant,
    modifier =
      Modifier.size(64.dp)
        .minimumInteractiveComponentSize()
        .clip(CircleShape)
        .clickable(onClick = onClick)
        .testTag("pin_key_$label"),
  ) {
    Box(contentAlignment = Alignment.Center) {
      if (label == "DEL") {
        Icon(
          imageVector = Icons.AutoMirrored.Filled.Backspace,
          contentDescription = "Backspace",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        Text(
          text = label,
          fontFamily = JetBrainsMonoFamily,
          fontSize = if (label == "CLR") 13.sp else 22.sp,
          fontWeight = FontWeight.Bold,
          color =
            if (isAction) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.onSurface,
        )
      }
    }
  }
}
