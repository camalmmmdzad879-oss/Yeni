package com.example.core.security

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat

enum class BiometricAvailability {
    AVAILABLE,
    NOT_ENROLLED,
    NO_HARDWARE,
    UNSUPPORTED_API
}

/**
 * Zero-dependency wrapper around native Android BiometricPrompt (API 28+)
 * with graceful fallback to PIN authentication.
 */
object BiometricAuthHelper {

    fun checkAvailability(context: Context): BiometricAvailability {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return BiometricAvailability.UNSUPPORTED_API
        }
        val hasBiometricFeature =
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT) ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    (context.packageManager.hasSystemFeature(PackageManager.FEATURE_FACE) ||
                        context.packageManager.hasSystemFeature(PackageManager.FEATURE_IRIS)))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val bm = context.getSystemService(BiometricManager::class.java)
                ?: return BiometricAvailability.NO_HARDWARE
            val status = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK)
            } else {
                @Suppress("DEPRECATION")
                bm.canAuthenticate()
            }
            return when (status) {
                BiometricManager.BIOMETRIC_SUCCESS -> BiometricAvailability.AVAILABLE
                BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricAvailability.NOT_ENROLLED
                else -> BiometricAvailability.NO_HARDWARE
            }
        }
        return if (hasBiometricFeature) BiometricAvailability.AVAILABLE else BiometricAvailability.NO_HARDWARE
    }

    fun authenticate(
        context: Context,
        title: String = "Unlock Secret Vault",
        subtitle: String = "Authenticate using biometrics or fall back to your PIN",
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ): CancellationSignal? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            onError("Biometric authentication requires Android 9 or newer.")
            return null
        }
        val availability = checkAvailability(context)
        if (availability != BiometricAvailability.AVAILABLE) {
            onError(
                when (availability) {
                    BiometricAvailability.NOT_ENROLLED -> "No biometric credentials enrolled on this device."
                    BiometricAvailability.NO_HARDWARE -> "Biometric hardware unavailable."
                    else -> "Biometric authentication is not supported."
                }
            )
            return null
        }

        val cancellationSignal = CancellationSignal()
        val executor = ContextCompat.getMainExecutor(context)

        return runCatching {
            val prompt = BiometricPrompt.Builder(context)
                .setTitle(title)
                .setSubtitle(subtitle)
                .setNegativeButton("Use PIN", executor) { _, _ ->
                    onError("Switched to PIN")
                }
                .build()

            prompt.authenticate(
                cancellationSignal,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        onSuccess()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        if (errorCode != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED) {
                            onError(errString?.toString() ?: "Biometric authentication unavailable.")
                        }
                    }

                    override fun onAuthenticationFailed() {
                        onError("Biometric not recognized. Try again or use PIN.")
                    }
                }
            )
            cancellationSignal
        }.getOrElse {
            onError("Unable to start biometric prompt.")
            null
        }
    }
}
