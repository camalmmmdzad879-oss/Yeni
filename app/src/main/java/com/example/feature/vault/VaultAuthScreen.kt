package com.example.feature.vault

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.common.LauncherPreferences
import com.example.core.design.JetBrainsMonoFamily
import com.example.core.design.VaultSurfaceCard
import com.example.core.security.BiometricAuthHelper
import com.example.core.security.BiometricAvailability
import com.example.feature.launcher.VaultAuthEffect
import kotlinx.coroutines.flow.SharedFlow

enum class VaultAuthMode {
    UNLOCK,
    CREATE,
    CONFIRM,
    CHANGE_CURRENT,
    CHANGE_NEW,
    RECOVER
}

@Composable
fun VaultAuthScreen(
    isPinConfigured: Boolean,
    initialMode: VaultAuthMode? = null,
    preferences: LauncherPreferences,
    biometricAvailability: BiometricAvailability,
    vaultEffects: SharedFlow<VaultAuthEffect>,
    onCreatePin: (String) -> Unit,
    onVerifyPin: (String) -> Unit,
    onChangePin: (currentPin: String, newPin: String) -> Unit,
    onRecoverPin: (recoveryCode: String, newPin: String) -> Unit,
    onBiometricSuccess: () -> Unit,
    onOpenIntruderCapture: () -> Unit,
    onUnlocked: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var mode by remember(isPinConfigured, initialMode) {
        mutableStateOf(
            initialMode ?: if (isPinConfigured) VaultAuthMode.UNLOCK else VaultAuthMode.CREATE
        )
    }
    var enteredPin by remember { mutableStateOf("") }
    var firstCreatedPin by remember { mutableStateOf("") }
    var verifiedCurrentPin by remember { mutableStateOf("") }
    var recoveryCodeInput by remember { mutableStateOf("") }
    var recoveryNewPin by remember { mutableStateOf("") }
    var statusError by remember { mutableStateOf<String?>(null) }
    var intruderAlertCount by remember { mutableStateOf<Int?>(null) }
    var generatedRecoveryCode by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        vaultEffects.collect { effect ->
            when (effect) {
                VaultAuthEffect.Unlocked -> {
                    statusError = null
                    intruderAlertCount = null
                    enteredPin = ""
                    onUnlocked()
                }
                is VaultAuthEffect.RecoveryCodeGenerated -> {
                    generatedRecoveryCode = effect.code
                    statusError = null
                    enteredPin = ""
                }
                is VaultAuthEffect.IntruderDetected -> {
                    enteredPin = ""
                    intruderAlertCount = effect.consecutiveFailures
                    statusError = "${effect.consecutiveFailures} consecutive incorrect PIN attempts logged."
                }
                is VaultAuthEffect.Error -> {
                    enteredPin = ""
                    statusError = effect.message
                }
            }
        }
    }

    val canUseBiometric = mode == VaultAuthMode.UNLOCK &&
        isPinConfigured &&
        preferences.biometricEnabled &&
        biometricAvailability == BiometricAvailability.AVAILABLE

    val title = when (mode) {
        VaultAuthMode.UNLOCK -> "Unlock Secret Vault"
        VaultAuthMode.CREATE -> "Create Vault PIN"
        VaultAuthMode.CONFIRM -> "Confirm Vault PIN"
        VaultAuthMode.CHANGE_CURRENT -> "Enter Current PIN"
        VaultAuthMode.CHANGE_NEW -> "Enter New PIN"
        VaultAuthMode.RECOVER -> "Recovery Code Reset"
    }

    val subtitle = when (mode) {
        VaultAuthMode.UNLOCK -> "Enter your 4–8 digit PIN or use biometrics."
        VaultAuthMode.CREATE -> "Stored strictly as a salted PBKDF2 hash protected by Android Keystore."
        VaultAuthMode.CONFIRM -> "Re-enter your new PIN to confirm."
        VaultAuthMode.CHANGE_CURRENT -> "Confirm your current PIN before changing it."
        VaultAuthMode.CHANGE_NEW -> "Choose a new 4–8 digit PIN."
        VaultAuthMode.RECOVER -> "Enter the 12-character recovery code saved during setup."
    }

    fun submitPin() {
        if (enteredPin.length < 4) {
            statusError = "PIN must be at least 4 digits."
            return
        }
        statusError = null
        when (mode) {
            VaultAuthMode.UNLOCK -> onVerifyPin(enteredPin)
            VaultAuthMode.CREATE -> {
                firstCreatedPin = enteredPin
                enteredPin = ""
                mode = VaultAuthMode.CONFIRM
            }
            VaultAuthMode.CONFIRM -> {
                if (enteredPin == firstCreatedPin) {
                    onCreatePin(enteredPin)
                } else {
                    statusError = "PINs did not match. Please try again."
                    enteredPin = ""
                    mode = VaultAuthMode.CREATE
                }
            }
            VaultAuthMode.CHANGE_CURRENT -> {
                verifiedCurrentPin = enteredPin
                enteredPin = ""
                mode = VaultAuthMode.CHANGE_NEW
            }
            VaultAuthMode.CHANGE_NEW -> {
                onChangePin(verifiedCurrentPin, enteredPin)
            }
            VaultAuthMode.RECOVER -> Unit
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("vault_auth_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = "PRIVATE ACCESS",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(R.drawable.img_vault_emblem),
                    contentDescription = "Secret Vault emblem",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }

            Spacer(Modifier.height(14.dp))

            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            if (intruderAlertCount != null) {
                Spacer(Modifier.height(12.dp))
                VaultSurfaceCard(
                    style = preferences.widgetCardStyle,
                    alpha = 0.92f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("intruder_alert_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Security Alert Recorded ($intruderAlertCount Failed Attempts)",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Optionally open the visible front-camera capture screen to record a security snapshot.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onOpenIntruderCapture,
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier.testTag("open_intruder_capture_button")
                        ) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open Visible Capture")
                        }
                    }
                }
            }

            if (mode == VaultAuthMode.RECOVER) {
                Spacer(Modifier.height(20.dp))
                OutlinedTextField(
                    value = recoveryCodeInput,
                    onValueChange = { recoveryCodeInput = it.uppercase() },
                    label = { Text("Recovery Code (XXXX-XXXX-XXXX)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recovery_code_input")
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = recoveryNewPin,
                    onValueChange = { input ->
                        if (input.length <= 8 && input.all { it.isDigit() }) recoveryNewPin = input
                    },
                    label = { Text("New PIN (4–8 digits)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recovery_new_pin_input")
                )
                if (!statusError.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = statusError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { onRecoverPin(recoveryCodeInput, recoveryNewPin) },
                    enabled = recoveryCodeInput.length >= 8 && recoveryNewPin.length >= 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recovery_submit_button")
                ) {
                    Text("Verify & Reset PIN")
                }
                TextButton(onClick = {
                    statusError = null
                    mode = VaultAuthMode.UNLOCK
                }) {
                    Text("Back to PIN Unlock")
                }
            } else {
                // Masked PIN dot indicators
                Spacer(Modifier.height(22.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.height(24.dp)
                ) {
                    val slotCount = maxOf(4, enteredPin.length)
                    repeat(slotCount.coerceAtMost(8)) { idx ->
                        val filled = idx < enteredPin.length
                        Box(
                            modifier = Modifier
                                .size(if (filled) 14.dp else 11.dp)
                                .clip(CircleShape)
                                .background(
                                    if (filled) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outline
                                )
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    text = statusError ?: " ",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.height(20.dp)
                )

                Spacer(Modifier.height(12.dp))

                // Numeric keypad
                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9")
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    rows.forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                            row.forEach { digit ->
                                PinDigitKey(
                                    digit = digit,
                                    onClick = {
                                        if (enteredPin.length < 8) {
                                            enteredPin += digit
                                            statusError = null
                                        }
                                    }
                                )
                            }
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Backspace key
                        Surface(
                            onClick = {
                                if (enteredPin.isNotEmpty()) enteredPin = enteredPin.dropLast(1)
                            },
                            modifier = Modifier
                                .size(72.dp)
                                .testTag("pin_key_backspace"),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainer
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.Backspace,
                                    contentDescription = "Backspace",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        PinDigitKey(
                            digit = "0",
                            onClick = {
                                if (enteredPin.length < 8) {
                                    enteredPin += "0"
                                    statusError = null
                                }
                            }
                        )

                        // Submit / Confirm key
                        Surface(
                            onClick = { submitPin() },
                            modifier = Modifier
                                .size(72.dp)
                                .testTag("pin_key_submit"),
                            shape = CircleShape,
                            color = if (enteredPin.length >= 4) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = "Submit PIN",
                                    tint = if (enteredPin.length >= 4) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                if (canUseBiometric) {
                    OutlinedButton(
                        onClick = {
                            BiometricAuthHelper.authenticate(
                                context = context,
                                onSuccess = onBiometricSuccess,
                                onError = { msg ->
                                    if (msg != "Switched to PIN") statusError = msg
                                }
                            )
                        },
                        modifier = Modifier.testTag("vault_biometric_button")
                    ) {
                        Icon(Icons.Rounded.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Use Biometrics")
                    }
                }

                if (mode == VaultAuthMode.UNLOCK && isPinConfigured) {
                    TextButton(
                        onClick = {
                            statusError = null
                            mode = VaultAuthMode.RECOVER
                        },
                        modifier = Modifier.testTag("vault_forgot_pin_button")
                    ) {
                        Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Forgot PIN? Use Recovery Code")
                    }
                }
            }
        }
    }

    // One-time recovery code dialog shown immediately after PIN creation/change/reset
    generatedRecoveryCode?.let { code ->
        AlertDialog(
            onDismissRequest = {},
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Save Your Recovery Code", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Store this code offline in a safe place. It is shown only once and is never stored in plaintext.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = code,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = JetBrainsMonoFamily,
                                letterSpacing = 1.5.sp
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .padding(14.dp)
                                .testTag("recovery_code_display")
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        generatedRecoveryCode = null
                        onUnlocked()
                    },
                    modifier = Modifier.testTag("recovery_code_saved_button")
                ) {
                    Text("I Saved It")
                }
            }
        )
    }
}

@Composable
private fun PinDigitKey(digit: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .size(72.dp)
            .testTag("pin_key_$digit"),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = digit,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Medium
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
