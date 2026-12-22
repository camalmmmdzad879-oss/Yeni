package com.example

import com.example.core.common.AccentPreset
import com.example.core.common.BackupManager
import com.example.core.common.FontPreset
import com.example.core.common.LauncherPreferences
import com.example.core.common.ThemeMode
import com.example.core.database.HomeItemEntity
import com.example.core.database.NoteEntity
import com.example.core.security.PinHasher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SecretVaultUnitTest {

    @Test
    fun pinFormatValidation_acceptsFourToEightDigitsOnly() {
        assertTrue(PinHasher.isValidPinFormat("1234"))
        assertTrue(PinHasher.isValidPinFormat("98765432"))
        assertFalse(PinHasher.isValidPinFormat("123"))
        assertFalse(PinHasher.isValidPinFormat("123456789"))
        assertFalse(PinHasher.isValidPinFormat("12a4"))
        assertFalse(PinHasher.isValidPinFormat(""))
    }

    @Test
    fun pinHasher_usesUniqueSaltsAndVerifiesCorrectly() {
        val pin = "482910".toCharArray()
        val first = PinHasher.hashSecret(pin, iterations = 1_000)
        val second = PinHasher.hashSecret(pin, iterations = 1_000)

        assertNotEquals(first.saltBase64, second.saltBase64)
        assertNotEquals(first.hashBase64, second.hashBase64)
        assertTrue(PinHasher.verifySecret("482910".toCharArray(), first))
        assertFalse(PinHasher.verifySecret("482911".toCharArray(), first))
        assertFalse(PinHasher.verifySecret("0000".toCharArray(), first))
    }

    @Test
    fun recoveryCode_generatesFormattedCodeAndNormalizes() {
        val code = PinHasher.generateRecoveryCode()
        assertEquals(14, code.length) // XXXX-XXXX-XXXX
        assertEquals(12, PinHasher.normalizeRecoveryCode(code).length)
        assertEquals(
            PinHasher.normalizeRecoveryCode(code),
            PinHasher.normalizeRecoveryCode(code.lowercase().replace("-", " "))
        )
    }
}
