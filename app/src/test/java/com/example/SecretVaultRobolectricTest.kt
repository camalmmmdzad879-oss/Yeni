package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.database.HiddenAppRepository
import com.example.core.database.HomeItemEntity
import com.example.core.database.HomeLayoutRepository
import com.example.core.database.NoteRepository
import com.example.core.database.SecretVaultDatabase
import com.example.core.database.SecurityEventRepository
import com.example.core.database.WidgetPlacementEntity
import com.example.core.database.WidgetRepository
import com.example.core.security.PinVerifyResult
import com.example.core.security.VaultCipher
import com.example.core.security.VaultSecurityManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecretVaultRobolectricTest {

    private lateinit var context: Context
    private lateinit var database: SecretVaultDatabase

    private class TestAesGcmCipher : VaultCipher {
        private val key: SecretKey = KeyGenerator.getInstance("AES").apply {
            init(256, SecureRandom())
        }.generateKey()

        override fun encrypt(plaintext: ByteArray): ByteArray {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val enc = cipher.doFinal(plaintext)
            return ByteArray(1 + iv.size + enc.size).apply {
                this[0] = iv.size.toByte()
                System.arraycopy(iv, 0, this, 1, iv.size)
                System.arraycopy(enc, 0, this, 1 + iv.size, enc.size)
            }
        }

        override fun decrypt(ciphertextWithIv: ByteArray): ByteArray {
            val ivLen = ciphertextWithIv[0].toInt() and 0xFF
            val iv = ciphertextWithIv.copyOfRange(1, 1 + ivLen)
            val enc = ciphertextWithIv.copyOfRange(1 + ivLen, ciphertextWithIv.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            return cipher.doFinal(enc)
        }
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, SecretVaultDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun appName_matchesSecretVault() {
        assertEquals("SECRET VAULT", context.getString(R.string.app_name))
    }

    @Test
    fun vaultSecurityManager_handlesPinIntruderAlertAndRecovery() {
        context.getSharedPreferences(VaultSecurityManager.PREFS_NAME, Context.MODE_PRIVATE)
            .edit().clear().commit()

        val manager = VaultSecurityManager(
            context = context,
            cipher = TestAesGcmCipher(),
            iterations = 1_000
        )

        assertFalse(manager.isPinConfigured())
        val recoveryCode = manager.createPin("2580").getOrThrow()
        assertTrue(manager.isPinConfigured())
        assertTrue(manager.isVaultUnlocked(30))

        manager.lockVault()
        assertFalse(manager.isVaultUnlocked(30))

        // First wrong PIN
        val fail1 = manager.verifyPin("1111", intruderThreshold = 2) as PinVerifyResult.Failed
        assertEquals(1, fail1.consecutiveFailures)
        assertFalse(fail1.triggeredIntruderEvent)

        // Second consecutive wrong PIN triggers intruder event
        val fail2 = manager.verifyPin("2222", intruderThreshold = 2) as PinVerifyResult.Failed
        assertEquals(2, fail2.consecutiveFailures)
        assertTrue(fail2.triggeredIntruderEvent)

        // Correct PIN unlocks and resets consecutive failures
        assertEquals(PinVerifyResult.Success, manager.verifyPin("2580", intruderThreshold = 2))
        assertEquals(0, manager.getConsecutiveFailures())

        // Recovery code resets PIN
        val newRecovery = manager.verifyRecoveryAndResetPin(recoveryCode, "9473").getOrThrow()
        assertTrue(newRecovery.isNotBlank())
        assertEquals(PinVerifyResult.Success, manager.verifyPin("9473", intruderThreshold = 2))
    }

    @Test
    fun vaultSecurityManager_encryptsAndDeletesCaptureFiles() {
        val manager = VaultSecurityManager(
            context = context,
            cipher = TestAesGcmCipher(),
            iterations = 1_000
        )
        val fakePayload = "fake-jpeg-bytes-for-test".toByteArray()
        val fileName = manager.saveEncryptedCapture(fakePayload).getOrThrow()
        assertTrue(fileName.endsWith(".enc"))
        assertTrue(manager.deleteCapture(fileName))
        assertFalse(manager.deleteCapture(fileName))
    }

    @Test
    fun databaseRepositories_persistHiddenAppsHomeWidgetsNotesAndSecurityEvents() = runTest {
        val hiddenRepo = HiddenAppRepository(database.hiddenAppDao())
        hiddenRepo.hideApp("com.secret.app", "com.secret.app.Main", "Secret App")
        assertTrue(hiddenRepo.isHidden("com.secret.app"))
        assertEquals(1, hiddenRepo.hiddenApps.first().size)
        hiddenRepo.restoreApp("com.secret.app")
        assertFalse(hiddenRepo.isHidden("com.secret.app"))

        val homeRepo = HomeLayoutRepository(database, database.homeItemDao())
        val id1 = homeRepo.addItem(
            HomeItemEntity(packageName = "pkg.one", activityName = "Main", label = "One", pageIndex = 0, row = 0, col = 0)
        ).getOrThrow()
        val id2 = homeRepo.addItem(
            HomeItemEntity(packageName = "pkg.two", activityName = "Main", label = "Two", pageIndex = 1, row = 2, col = 3)
        ).getOrThrow()
        val allHome = homeRepo.getAllOnce()
        val item1 = allHome.first { it.id == id1 }
        val item2 = allHome.first { it.id == id2 }
        homeRepo.swapPositions(item1, item2)
        val swapped = homeRepo.getAllOnce()
        assertEquals(1, swapped.first { it.id == id1 }.pageIndex)
        assertEquals(0, swapped.first { it.id == id2 }.pageIndex)

        val widgetRepo = WidgetRepository(database.widgetPlacementDao())
        widgetRepo.saveWidget(
            WidgetPlacementEntity(
                appWidgetId = 42,
                providerPackage = "com.android.clock",
                providerClass = "ClockWidget",
                label = "Analog Clock",
                pageIndex = 0,
                spanX = 4,
                spanY = 2
            )
        )
        assertEquals(1, widgetRepo.widgets.first().size)
        widgetRepo.removeWidget(42)
        assertTrue(widgetRepo.widgets.first().isEmpty())

        val noteRepo = NoteRepository(database.noteDao())
        val noteId = noteRepo.saveNote("Mission", "Secure local note", isPinned = true).getOrThrow()
        assertEquals("Mission", noteRepo.notes.first().first().title)
        noteRepo.deleteNote(noteId)
        assertTrue(noteRepo.notes.first().isEmpty())

        val securityRepo = SecurityEventRepository(database.securityEventDao())
        securityRepo.logEvent("INTRUDER_ATTEMPT", 2, "Two wrong PINs")
        assertEquals(1, securityRepo.events.first().size)
        securityRepo.clearAll()
        assertTrue(securityRepo.events.first().isEmpty())
    }

    @Test
    fun backupManager_roundTripsLayoutAndNotes_withoutSecrets() {
        val prefs = com.example.core.common.LauncherPreferences(
            themeMode = com.example.core.common.ThemeMode.DARK,
            accentPreset = com.example.core.common.AccentPreset.EMERALD,
            fontPreset = com.example.core.common.FontPreset.JETBRAINS_MONO,
            gridColumns = 5,
            iconSizeDp = 58,
            homePageCount = 3,
            threeTapIntervalMs = 900
        )
        val homeItems = listOf(
            HomeItemEntity(
                id = 1,
                packageName = "com.example.calc",
                activityName = "com.example.calc.Main",
                label = "Calculator",
                pageIndex = 0,
                row = 0,
                col = 0,
                isDock = true,
                dockOrder = 0,
                isFavorite = true
            )
        )
        val notes = listOf(
            com.example.core.database.NoteEntity(
                id = 1,
                title = "Vault Note",
                content = "Local note content",
                isPinned = true
            )
        )

        val json = com.example.core.common.BackupManager.exportToJson(prefs, homeItems, notes)
        val lower = json.lowercase()
        assertFalse(lower.contains("pinsalt"))
        assertFalse(lower.contains("pinhash"))
        assertFalse(lower.contains("rechash"))
        assertFalse(lower.contains("recoverycode"))

        val restored = com.example.core.common.BackupManager.importFromJson(json).getOrThrow()
        assertEquals(com.example.core.common.ThemeMode.DARK, restored.preferences.themeMode)
        assertEquals(com.example.core.common.AccentPreset.EMERALD, restored.preferences.accentPreset)
        assertEquals(com.example.core.common.FontPreset.JETBRAINS_MONO, restored.preferences.fontPreset)
        assertEquals(5, restored.preferences.gridColumns)
        assertEquals(58, restored.preferences.iconSizeDp)
        assertEquals(3, restored.preferences.homePageCount)
        assertEquals(1, restored.homeItems.size)
        assertEquals("com.example.calc", restored.homeItems.first().packageName)
        assertEquals(1, restored.notes.size)
        assertEquals("Vault Note", restored.notes.first().title)
        assertTrue(restored.notes.first().isPinned)
    }

    @Test
    fun backupManager_rejectsInvalidSchemaVersion() {
        val result = com.example.core.common.BackupManager.importFromJson("""{"schemaVersion": 99}""")
        assertTrue(result.isFailure)
    }

    @Test
    fun launcherPreferences_defaultsToStealthModeEnabled() {
        val defaults = com.example.core.common.LauncherPreferences()
        assertTrue(defaults.stealthModeEnabled)
        assertTrue(defaults.threeTapEnabled)
    }
}
