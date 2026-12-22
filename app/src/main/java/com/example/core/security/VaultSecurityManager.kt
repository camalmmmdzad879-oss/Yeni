package com.example.core.security

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import org.json.JSONObject
import java.io.File
import java.util.UUID

sealed class PinVerifyResult {
    data object Success : PinVerifyResult()
    data class Failed(
        val consecutiveFailures: Int,
        val triggeredIntruderEvent: Boolean,
        val lockoutSeconds: Int
    ) : PinVerifyResult()
    data class LockedOut(val remainingSeconds: Int) : PinVerifyResult()
    data object NotConfigured : PinVerifyResult()
}

/**
 * Manages vault PIN lifecycle, recovery code verification, failed attempt tracking,
 * auto-lock deadlines, and AES-GCM encrypted local intruder capture storage.
 */
class VaultSecurityManager(
    context: Context,
    private val cipher: VaultCipher = AndroidKeystoreCipher(),
    private val iterations: Int = PinHasher.DEFAULT_ITERATIONS
) {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val captureDir: File =
        File(appContext.filesDir, CAPTURE_DIR_NAME).apply { mkdirs() }

    private var lastUnlockAtMillis: Long = 0L
    private var vaultUnlocked: Boolean = false

    fun isPinConfigured(): Boolean = prefs.contains(KEY_ENCRYPTED_PAYLOAD)

    fun isVaultUnlocked(autoLockSeconds: Int): Boolean {
        if (!vaultUnlocked) return false
        if (autoLockSeconds == 0) return true
        val elapsedSec = (System.currentTimeMillis() - lastUnlockAtMillis) / 1000L
        if (elapsedSec >= autoLockSeconds) {
            vaultUnlocked = false
            return false
        }
        return true
    }

    fun markVaultUnlocked() {
        vaultUnlocked = true
        lastUnlockAtMillis = System.currentTimeMillis()
        resetFailureState()
    }

    fun lockVault() {
        vaultUnlocked = false
        lastUnlockAtMillis = 0L
    }

    fun touchActivity() {
        if (vaultUnlocked) {
            lastUnlockAtMillis = System.currentTimeMillis()
        }
    }

    fun getConsecutiveFailures(): Int = prefs.getInt(KEY_CONSECUTIVE_FAILURES, 0)

    fun getLockoutRemainingSeconds(): Int {
        val until = prefs.getLong(KEY_LOCKOUT_UNTIL, 0L)
        val remainingMs = until - System.currentTimeMillis()
        return if (remainingMs > 0L) ((remainingMs + 999L) / 1000L).toInt() else 0
    }

    /**
     * Sets a new PIN and generates a one-time human-readable recovery code.
     * Returns the plaintext recovery code so the UI can display it once to the owner.
     */
    fun createPin(pin: String): Result<String> = runCatching {
        require(PinHasher.isValidPinFormat(pin)) { "PIN must be 4 to 8 digits." }
        val recoveryCode = PinHasher.generateRecoveryCode()
        val pinDerived = PinHasher.hashSecret(pin.toCharArray(), iterations)
        val recoveryDerived = PinHasher.hashSecret(
            PinHasher.normalizeRecoveryCode(recoveryCode).toCharArray(),
            iterations
        )
        persistEncryptedPayload(pinDerived, recoveryDerived)
        resetFailureState()
        markVaultUnlocked()
        recoveryCode
    }

    fun changePin(currentPin: String, newPin: String, intruderThreshold: Int): Result<String> =
        runCatching {
            require(PinHasher.isValidPinFormat(newPin)) { "New PIN must be 4 to 8 digits." }
            when (val verify = verifyPin(currentPin, intruderThreshold)) {
                PinVerifyResult.Success -> {
                    val recoveryCode = PinHasher.generateRecoveryCode()
                    val pinDerived = PinHasher.hashSecret(newPin.toCharArray(), iterations)
                    val recoveryDerived = PinHasher.hashSecret(
                        PinHasher.normalizeRecoveryCode(recoveryCode).toCharArray(),
                        iterations
                    )
                    persistEncryptedPayload(pinDerived, recoveryDerived)
                    resetFailureState()
                    recoveryCode
                }
                is PinVerifyResult.LockedOut ->
                    throw IllegalStateException("Too many attempts. Wait ${verify.remainingSeconds}s.")
                is PinVerifyResult.Failed ->
                    throw IllegalArgumentException("Current PIN is incorrect.")
                PinVerifyResult.NotConfigured ->
                    throw IllegalStateException("No PIN is configured yet.")
            }
        }

    fun verifyPin(candidate: String, intruderThreshold: Int = 2): PinVerifyResult {
        if (!isPinConfigured()) return PinVerifyResult.NotConfigured
        val lockout = getLockoutRemainingSeconds()
        if (lockout > 0) return PinVerifyResult.LockedOut(lockout)

        val stored = loadDecryptedPayload() ?: return PinVerifyResult.NotConfigured
        val ok = PinHasher.verifySecret(candidate.toCharArray(), stored.pin)
        return if (ok) {
            markVaultUnlocked()
            PinVerifyResult.Success
        } else {
            val failures = getConsecutiveFailures() + 1
            val lockoutSec = when {
                failures >= 6 -> 60
                failures >= 4 -> 20
                else -> 0
            }
            val editor = prefs.edit().putInt(KEY_CONSECUTIVE_FAILURES, failures)
            if (lockoutSec > 0) {
                editor.putLong(KEY_LOCKOUT_UNTIL, System.currentTimeMillis() + lockoutSec * 1000L)
            }
            editor.apply()
            val triggered = failures >= intruderThreshold.coerceAtLeast(2)
            PinVerifyResult.Failed(
                consecutiveFailures = failures,
                triggeredIntruderEvent = triggered,
                lockoutSeconds = lockoutSec
            )
        }
    }

    fun verifyRecoveryAndResetPin(recoveryCode: String, newPin: String): Result<String> =
        runCatching {
            require(isPinConfigured()) { "No vault PIN is configured." }
            require(PinHasher.isValidPinFormat(newPin)) { "New PIN must be 4 to 8 digits." }
            val stored = loadDecryptedPayload()
                ?: throw IllegalStateException("Unable to read encrypted vault credentials.")
            val normalized = PinHasher.normalizeRecoveryCode(recoveryCode)
            require(normalized.length >= 8) { "Invalid recovery code format." }
            val matched = PinHasher.verifySecret(normalized.toCharArray(), stored.recovery)
            if (!matched) {
                throw IllegalArgumentException("Recovery code does not match.")
            }
            val newRecovery = PinHasher.generateRecoveryCode()
            val pinDerived = PinHasher.hashSecret(newPin.toCharArray(), iterations)
            val recoveryDerived = PinHasher.hashSecret(
                PinHasher.normalizeRecoveryCode(newRecovery).toCharArray(),
                iterations
            )
            persistEncryptedPayload(pinDerived, recoveryDerived)
            resetFailureState()
            markVaultUnlocked()
            newRecovery
        }

    fun saveEncryptedCapture(jpegBytes: ByteArray): Result<String> = runCatching {
        val fileName = "intruder_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.enc"
        val encrypted = cipher.encrypt(jpegBytes)
        File(captureDir, fileName).writeBytes(encrypted)
        fileName
    }

    fun loadEncryptedCaptureBitmap(fileName: String): Bitmap? {
        return runCatching {
            val safeName = File(fileName).name
            val file = File(captureDir, safeName)
            if (!file.exists()) return null
            val decrypted = cipher.decrypt(file.readBytes())
            BitmapFactory.decodeByteArray(decrypted, 0, decrypted.size)
        }.getOrNull()
    }

    fun deleteCapture(fileName: String?): Boolean {
        if (fileName.isNullOrBlank()) return false
        return runCatching {
            val safeName = File(fileName).name
            File(captureDir, safeName).delete()
        }.getOrDefault(false)
    }

    fun clearAllCaptures() {
        runCatching {
            captureDir.listFiles()?.forEach { it.delete() }
        }
    }

    private fun resetFailureState() {
        prefs.edit()
            .putInt(KEY_CONSECUTIVE_FAILURES, 0)
            .putLong(KEY_LOCKOUT_UNTIL, 0L)
            .apply()
    }

    private data class StoredCredentials(
        val pin: DerivedSecret,
        val recovery: DerivedSecret
    )

    private fun persistEncryptedPayload(pin: DerivedSecret, recovery: DerivedSecret) {
        val json = JSONObject().apply {
            put("pinSalt", pin.saltBase64)
            put("pinHash", pin.hashBase64)
            put("pinIter", pin.iterations)
            put("recSalt", recovery.saltBase64)
            put("recHash", recovery.hashBase64)
            put("recIter", recovery.iterations)
        }.toString()
        val encrypted = cipher.encrypt(json.toByteArray(Charsets.UTF_8))
        val encoded = Base64.encodeToString(encrypted, Base64.NO_WRAP)
        prefs.edit().putString(KEY_ENCRYPTED_PAYLOAD, encoded).apply()
    }

    private fun loadDecryptedPayload(): StoredCredentials? {
        val encoded = prefs.getString(KEY_ENCRYPTED_PAYLOAD, null) ?: return null
        return runCatching {
            val encrypted = Base64.decode(encoded, Base64.NO_WRAP)
            val json = JSONObject(String(cipher.decrypt(encrypted), Charsets.UTF_8))
            StoredCredentials(
                pin = DerivedSecret(
                    saltBase64 = json.getString("pinSalt"),
                    hashBase64 = json.getString("pinHash"),
                    iterations = json.getInt("pinIter")
                ),
                recovery = DerivedSecret(
                    saltBase64 = json.getString("recSalt"),
                    hashBase64 = json.getString("recHash"),
                    iterations = json.getInt("recIter")
                )
            )
        }.getOrNull()
    }

    companion object {
        const val PREFS_NAME = "vault_security_prefs"
        private const val KEY_ENCRYPTED_PAYLOAD = "encrypted_credentials_v1"
        private const val KEY_CONSECUTIVE_FAILURES = "consecutive_failures"
        private const val KEY_LOCKOUT_UNTIL = "lockout_until_ms"
        private const val CAPTURE_DIR_NAME = "intruder_captures"
    }
}
