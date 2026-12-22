package com.example.feature.launcher

import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.common.BackupManager
import com.example.core.common.BatteryMonitor
import com.example.core.common.BatteryState
import com.example.core.common.IconPackInfo
import com.example.core.common.InstalledApp
import com.example.core.common.LauncherPreferences
import com.example.core.common.MediaSessionState
import com.example.core.database.AppUsageEntity
import com.example.core.database.HiddenAppEntity
import com.example.core.database.HomeItemEntity
import com.example.core.database.NoteEntity
import com.example.core.database.SecurityEventEntity
import com.example.core.database.WidgetPlacementEntity
import com.example.core.security.BiometricAuthHelper
import com.example.core.security.BiometricAvailability
import com.example.core.security.PinVerifyResult
import com.example.feature.home.media.MediaSessionBridge
import com.example.feature.widgets.DiscoveredWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface VaultAuthEffect {
    data object Unlocked : VaultAuthEffect
    data class RecoveryCodeGenerated(val code: String) : VaultAuthEffect
    data class IntruderDetected(val consecutiveFailures: Int) : VaultAuthEffect
    data class Error(val message: String) : VaultAuthEffect
}

data class PendingWidgetAdd(
    val appWidgetId: Int,
    val provider: DiscoveredWidgetProvider,
    val pageIndex: Int
)

class SecretVaultViewModel(
    private val appContext: Context,
    val container: LauncherContainer
) : ViewModel() {

    val preferences: StateFlow<LauncherPreferences> = container.preferencesRepository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LauncherPreferences())

    val hiddenApps: StateFlow<List<HiddenAppEntity>> = container.hiddenAppRepository.hiddenApps
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val homeItems: StateFlow<List<HomeItemEntity>> = container.homeLayoutRepository.homeItems
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val widgetPlacements: StateFlow<List<WidgetPlacementEntity>> = container.widgetRepository.widgets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val notes: StateFlow<List<NoteEntity>> = container.noteRepository.notes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val securityEvents: StateFlow<List<SecurityEventEntity>> = container.securityEventRepository.events
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentUsage: StateFlow<List<AppUsageEntity>> = container.appUsageRepository.observeRecent(8)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val batteryState: StateFlow<BatteryState> = BatteryMonitor.observeBattery(appContext)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BatteryState())

    val mediaState: StateFlow<MediaSessionState> = MediaSessionBridge.state

    private val _allInstalledApps = MutableStateFlow<List<InstalledApp>>(emptyList())
    val allInstalledApps: StateFlow<List<InstalledApp>> = _allInstalledApps.asStateFlow()

    val visibleApps: StateFlow<List<InstalledApp>> = combine(
        _allInstalledApps,
        hiddenApps
    ) { installed, hidden ->
        val hiddenSet = hidden.mapTo(hashSetOf()) { it.packageName }
        installed.filterNot { it.packageName in hiddenSet }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _iconPacks = MutableStateFlow<List<IconPackInfo>>(emptyList())
    val iconPacks: StateFlow<List<IconPackInfo>> = _iconPacks.asStateFlow()

    private val _availableWidgets = MutableStateFlow<List<DiscoveredWidgetProvider>>(emptyList())
    val availableWidgets: StateFlow<List<DiscoveredWidgetProvider>> = _availableWidgets.asStateFlow()

    private val _isDefaultLauncher = MutableStateFlow(false)
    val isDefaultLauncher: StateFlow<Boolean> = _isDefaultLauncher.asStateFlow()

    private val _isLauncherIconVisible = MutableStateFlow(true)
    val isLauncherIconVisible: StateFlow<Boolean> = _isLauncherIconVisible.asStateFlow()

    private val _biometricAvailability = MutableStateFlow(BiometricAvailability.UNSUPPORTED_API)
    val biometricAvailability: StateFlow<BiometricAvailability> = _biometricAvailability.asStateFlow()

    private val _isPinConfigured = MutableStateFlow(container.securityManager.isPinConfigured())
    val isPinConfigured: StateFlow<Boolean> = _isPinConfigured.asStateFlow()

    private val _isVaultUnlocked = MutableStateFlow(false)
    val isVaultUnlocked: StateFlow<Boolean> = _isVaultUnlocked.asStateFlow()

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

    private val _vaultEffects = MutableSharedFlow<VaultAuthEffect>(extraBufferCapacity = 8)
    val vaultEffects: SharedFlow<VaultAuthEffect> = _vaultEffects.asSharedFlow()

    private val _homeResetSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val homeResetSignal: SharedFlow<Unit> = _homeResetSignal.asSharedFlow()

    private var seededInitialLayout = false

    fun triggerHomeReset() {
        _homeResetSignal.tryEmit(Unit)
    }

    init {
        refreshSystemState()
    }

    fun refreshSystemState() {
        viewModelScope.launch {
            _isDefaultLauncher.value = container.appDiscoveryManager.isDefaultLauncher()
            _isLauncherIconVisible.value = container.appDiscoveryManager.isLauncherIconVisible()
            _biometricAvailability.value = BiometricAuthHelper.checkAvailability(appContext)
            _isPinConfigured.value = container.securityManager.isPinConfigured()
            MediaSessionBridge.refresh(appContext)

            val discovered = withContext(Dispatchers.IO) {
                container.appDiscoveryManager.discoverLaunchableApps()
            }
            discovered.onSuccess { apps ->
                _allInstalledApps.value = apps
                seedDefaultDockIfEmpty(apps)
            }.onFailure {
                _toastMessage.tryEmit("Unable to read installed apps: ${it.message}")
            }

            withContext(Dispatchers.IO) {
                _iconPacks.value = container.appDiscoveryManager.discoverIconPacks()
                _availableWidgets.value = container.widgetHostController.discoverProviders()
            }
        }
    }

    private suspend fun seedDefaultDockIfEmpty(apps: List<InstalledApp>) {
        if (seededInitialLayout) return
        seededInitialLayout = true
        val existing = container.homeLayoutRepository.getAllOnce()
        if (existing.isNotEmpty() || apps.isEmpty()) return

        val hidden = container.hiddenAppRepository.getAllOnce().mapTo(hashSetOf()) { it.packageName }
        val candidates = apps.filterNot { it.packageName in hidden }
        if (candidates.isEmpty()) return

        // Prioritize essential daily-driver apps for the dock (Phone, Messages, Browser, Camera)
        val priorityKeywords = listOf(
            listOf("dialer", "phone", "telecom", "call"),
            listOf("messaging", "mms", "sms", "message"),
            listOf("chrome", "browser", "firefox", "webview"),
            listOf("camera", "cam")
        )
        val chosenDock = mutableListOf<InstalledApp>()
        priorityKeywords.forEach { group ->
            val match = candidates.firstOrNull { app ->
                app !in chosenDock && group.any { kw ->
                    app.packageName.lowercase().contains(kw) || app.label.lowercase().contains(kw)
                }
            }
            if (match != null) chosenDock.add(match)
        }
        candidates.forEach { app ->
            if (chosenDock.size < 4 && app !in chosenDock) chosenDock.add(app)
        }

        val dockItems = chosenDock.mapIndexed { index, app ->
            HomeItemEntity(
                packageName = app.packageName,
                activityName = app.activityName,
                label = app.label,
                pageIndex = 0,
                row = 0,
                col = index,
                isDock = true,
                dockOrder = index,
                isFavorite = true
            )
        }

        val remaining = candidates.filterNot { it in chosenDock }
        val page0Items = remaining.take(4).mapIndexed { index, app ->
            HomeItemEntity(
                packageName = app.packageName,
                activityName = app.activityName,
                label = app.label,
                pageIndex = 0,
                row = 0,
                col = index,
                isDock = false,
                dockOrder = 0,
                isFavorite = false
            )
        }
        val page1Items = remaining.drop(4).take(12).mapIndexed { index, app ->
            HomeItemEntity(
                packageName = app.packageName,
                activityName = app.activityName,
                label = app.label,
                pageIndex = 1,
                row = index / 4,
                col = index % 4,
                isDock = false,
                dockOrder = 0,
                isFavorite = false
            )
        }
        container.homeLayoutRepository.replaceAll(dockItems + page0Items + page1Items)
    }

    fun updatePreferences(transform: (LauncherPreferences) -> LauncherPreferences) {
        viewModelScope.launch {
            runCatching { container.preferencesRepository.update(transform) }
                .onFailure { _toastMessage.tryEmit("Could not save setting.") }
        }
    }

    fun launchApp(packageName: String, activityName: String, label: String) {
        viewModelScope.launch {
            container.appDiscoveryManager.launchApp(packageName, activityName)
                .onSuccess {
                    container.appUsageRepository.recordLaunch(packageName, label)
                }
                .onFailure {
                    _toastMessage.tryEmit("Failed to launch $label")
                }
        }
    }

    fun pinAppToHome(app: InstalledApp, pageIndex: Int = 1) {
        viewModelScope.launch {
            val current = container.homeLayoutRepository.getAllOnce()
            val pageItems = current.filter { !it.isDock && it.pageIndex == pageIndex }
            val cols = preferences.value.gridColumns
            val nextSlot = pageItems.size
            val row = nextSlot / cols
            val col = nextSlot % cols
            container.homeLayoutRepository.addItem(
                HomeItemEntity(
                    packageName = app.packageName,
                    activityName = app.activityName,
                    label = app.label,
                    pageIndex = pageIndex.coerceIn(0, (preferences.value.homePageCount - 1).coerceAtLeast(0)),
                    row = row,
                    col = col,
                    isDock = false
                )
            ).onSuccess {
                _toastMessage.tryEmit("Added ${app.label} to Home")
            }.onFailure {
                _toastMessage.tryEmit("Could not add shortcut.")
            }
        }
    }

    fun pinAppToDock(app: InstalledApp) {
        viewModelScope.launch {
            val currentDock = container.homeLayoutRepository.getAllOnce().filter { it.isDock }
            val maxDock = preferences.value.dockMaxIcons
            if (currentDock.any { it.packageName == app.packageName }) {
                _toastMessage.tryEmit("${app.label} is already in Dock")
                return@launch
            }
            if (currentDock.size >= maxDock) {
                _toastMessage.tryEmit("Dock is full (max $maxDock). Remove an item first.")
                return@launch
            }
            container.homeLayoutRepository.addItem(
                HomeItemEntity(
                    packageName = app.packageName,
                    activityName = app.activityName,
                    label = app.label,
                    pageIndex = 0,
                    row = 0,
                    col = currentDock.size,
                    isDock = true,
                    dockOrder = currentDock.size,
                    isFavorite = true
                )
            ).onSuccess {
                _toastMessage.tryEmit("Pinned ${app.label} to Dock")
            }
        }
    }

    fun removeHomeItem(id: Long) {
        viewModelScope.launch {
            container.homeLayoutRepository.removeById(id)
        }
    }

    fun moveHomeItemToPage(item: HomeItemEntity, targetPage: Int) {
        viewModelScope.launch {
            val clamped = targetPage.coerceIn(0, (preferences.value.homePageCount - 1).coerceAtLeast(0))
            container.homeLayoutRepository.updateItem(
                item.copy(pageIndex = clamped, isDock = false)
            )
            _toastMessage.tryEmit("Moved ${item.label} to Page ${clamped + 1}")
        }
    }

    fun swapHomeItems(first: HomeItemEntity, second: HomeItemEntity) {
        viewModelScope.launch {
            container.homeLayoutRepository.swapPositions(first, second)
        }
    }

    fun hideAppInVault(app: InstalledApp) {
        viewModelScope.launch {
            container.hiddenAppRepository.hideApp(app.packageName, app.activityName, app.label)
                .onSuccess {
                    container.homeLayoutRepository.removeByPackage(app.packageName)
                    container.appUsageRepository.removeByPackage(app.packageName)
                    _toastMessage.tryEmit("${app.label} hidden")
                }
                .onFailure {
                    _toastMessage.tryEmit("Could not hide ${app.label}")
                }
        }
    }

    fun hideAppsInVault(apps: List<InstalledApp>) {
        if (apps.isEmpty()) return
        viewModelScope.launch {
            var count = 0
            apps.forEach { app ->
                val result = container.hiddenAppRepository.hideApp(
                    app.packageName,
                    app.activityName,
                    app.label
                )
                if (result.isSuccess) {
                    container.homeLayoutRepository.removeByPackage(app.packageName)
                    container.appUsageRepository.removeByPackage(app.packageName)
                    count++
                }
            }
            if (count > 0) {
                _toastMessage.tryEmit("$count app(s) hidden from Home & App Drawer")
            } else {
                _toastMessage.tryEmit("Could not hide selected apps")
            }
        }
    }

    fun setLauncherIconVisible(visible: Boolean) {
        viewModelScope.launch {
            container.appDiscoveryManager.setLauncherIconVisible(visible)
                .onSuccess {
                    _isLauncherIconVisible.value = visible
                    _toastMessage.tryEmit(
                        if (visible) "App icon restored in other launchers"
                        else "App icon hidden. Open anytime with 3 taps on Home."
                    )
                }
                .onFailure {
                    _toastMessage.tryEmit("Unable to update launcher icon visibility")
                }
        }
    }

    fun restoreAppFromVault(packageName: String, label: String) {
        viewModelScope.launch {
            container.hiddenAppRepository.restoreApp(packageName)
                .onSuccess { _toastMessage.tryEmit("$label restored to App Drawer") }
                .onFailure { _toastMessage.tryEmit("Could not restore $label") }
        }
    }

    // --- Vault Authentication & Security ---

    fun checkAutoLock(): Boolean {
        val unlocked = container.securityManager.isVaultUnlocked(preferences.value.autoLockSeconds)
        _isVaultUnlocked.value = unlocked
        return unlocked
    }

    fun lockVaultNow() {
        container.securityManager.lockVault()
        _isVaultUnlocked.value = false
    }

    fun onBiometricSuccess() {
        container.securityManager.markVaultUnlocked()
        _isVaultUnlocked.value = true
        viewModelScope.launch {
            container.securityEventRepository.logEvent(
                eventType = "VAULT_UNLOCKED_BIOMETRIC",
                consecutiveFailures = 0,
                details = "Vault unlocked via biometric prompt."
            )
        }
        _vaultEffects.tryEmit(VaultAuthEffect.Unlocked)
    }

    fun createVaultPin(pin: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = container.securityManager.createPin(pin)
            withContext(Dispatchers.Main) {
                result.onSuccess { recoveryCode ->
                    _isPinConfigured.value = true
                    _isVaultUnlocked.value = true
                    _vaultEffects.tryEmit(VaultAuthEffect.RecoveryCodeGenerated(recoveryCode))
                }.onFailure {
                    _vaultEffects.tryEmit(VaultAuthEffect.Error(it.message ?: "Failed to create PIN"))
                }
            }
        }
    }

    fun verifyVaultPin(candidate: String) {
        val threshold = preferences.value.intruderThreshold
        viewModelScope.launch(Dispatchers.IO) {
            val result = container.securityManager.verifyPin(candidate, threshold)
            withContext(Dispatchers.Main) {
                when (result) {
                    PinVerifyResult.Success -> {
                        _isVaultUnlocked.value = true
                        _vaultEffects.tryEmit(VaultAuthEffect.Unlocked)
                    }
                    is PinVerifyResult.Failed -> {
                        if (result.triggeredIntruderEvent) {
                            container.securityEventRepository.logEvent(
                                eventType = "INTRUDER_ATTEMPT",
                                consecutiveFailures = result.consecutiveFailures,
                                details = "${result.consecutiveFailures} consecutive incorrect PIN attempts detected."
                            )
                            _vaultEffects.tryEmit(VaultAuthEffect.IntruderDetected(result.consecutiveFailures))
                        } else {
                            _vaultEffects.tryEmit(
                                VaultAuthEffect.Error(
                                    "Incorrect PIN (${result.consecutiveFailures}/$threshold before security alert)"
                                )
                            )
                        }
                    }
                    is PinVerifyResult.LockedOut -> {
                        _vaultEffects.tryEmit(
                            VaultAuthEffect.Error("Vault locked temporarily. Try again in ${result.remainingSeconds}s.")
                        )
                    }
                    PinVerifyResult.NotConfigured -> {
                        _isPinConfigured.value = false
                    }
                }
            }
        }
    }

    fun changeVaultPin(currentPin: String, newPin: String) {
        val threshold = preferences.value.intruderThreshold
        viewModelScope.launch(Dispatchers.IO) {
            val result = container.securityManager.changePin(currentPin, newPin, threshold)
            withContext(Dispatchers.Main) {
                result.onSuccess { newRecovery ->
                    _vaultEffects.tryEmit(VaultAuthEffect.RecoveryCodeGenerated(newRecovery))
                }.onFailure {
                    _vaultEffects.tryEmit(VaultAuthEffect.Error(it.message ?: "Could not change PIN"))
                }
            }
        }
    }

    fun recoverVaultPin(recoveryCode: String, newPin: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = container.securityManager.verifyRecoveryAndResetPin(recoveryCode, newPin)
            withContext(Dispatchers.Main) {
                result.onSuccess { newRecovery ->
                    _isPinConfigured.value = true
                    _isVaultUnlocked.value = true
                    container.securityEventRepository.logEvent(
                        eventType = "PIN_RECOVERED",
                        consecutiveFailures = 0,
                        details = "Vault PIN reset using verified recovery code."
                    )
                    _vaultEffects.tryEmit(VaultAuthEffect.RecoveryCodeGenerated(newRecovery))
                }.onFailure {
                    _vaultEffects.tryEmit(VaultAuthEffect.Error(it.message ?: "Recovery failed"))
                }
            }
        }
    }

    fun saveIntruderCapture(jpegBytes: ByteArray) {
        viewModelScope.launch(Dispatchers.IO) {
            container.securityManager.saveEncryptedCapture(jpegBytes)
                .onSuccess { fileName ->
                    container.securityEventRepository.logEvent(
                        eventType = "INTRUDER_PHOTO_CAPTURED",
                        consecutiveFailures = container.securityManager.getConsecutiveFailures(),
                        details = "Owner-authorized visible front-camera capture stored locally (AES-GCM encrypted).",
                        captureFileName = fileName
                    )
                    withContext(Dispatchers.Main) {
                        _toastMessage.tryEmit("Security capture saved securely.")
                    }
                }
                .onFailure {
                    withContext(Dispatchers.Main) {
                        _toastMessage.tryEmit("Failed to encrypt capture.")
                    }
                }
        }
    }

    fun deleteSecurityEvent(event: SecurityEventEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            container.securityManager.deleteCapture(event.captureFileName)
            container.securityEventRepository.deleteEvent(event.id)
        }
    }

    fun clearAllSecurityEvents() {
        viewModelScope.launch(Dispatchers.IO) {
            container.securityManager.clearAllCaptures()
            container.securityEventRepository.clearAll()
        }
    }

    // --- Real Widgets ---

    fun saveWidgetPlacement(
        appWidgetId: Int,
        provider: ComponentName,
        label: String,
        pageIndex: Int,
        spanX: Int,
        spanY: Int,
        info: AppWidgetProviderInfo?
    ) {
        viewModelScope.launch {
            val existing = container.widgetRepository.getAllOnce()
            val clampedPage = pageIndex.coerceIn(0, (preferences.value.homePageCount - 1).coerceAtLeast(0))
            container.widgetRepository.saveWidget(
                WidgetPlacementEntity(
                    appWidgetId = appWidgetId,
                    providerPackage = provider.packageName,
                    providerClass = provider.className,
                    label = label,
                    pageIndex = clampedPage,
                    row = existing.count { it.pageIndex == clampedPage },
                    col = 0,
                    spanX = spanX.coerceIn(1, 4),
                    spanY = spanY.coerceIn(1, 4),
                    minWidthDp = info?.minWidth ?: 200,
                    minHeightDp = info?.minHeight ?: 110
                )
            ).onSuccess {
                _toastMessage.tryEmit("Widget added to Page ${clampedPage + 1}")
            }
        }
    }

    fun updateWidgetPlacement(placement: WidgetPlacementEntity) {
        viewModelScope.launch {
            container.widgetRepository.updateWidget(placement)
        }
    }

    fun removeWidgetPlacement(appWidgetId: Int) {
        viewModelScope.launch {
            container.widgetHostController.deleteWidgetId(appWidgetId)
            container.widgetRepository.removeWidget(appWidgetId)
            _toastMessage.tryEmit("Widget removed")
        }
    }

    // --- Notes ---

    fun saveNote(title: String, content: String, isPinned: Boolean = false) {
        viewModelScope.launch {
            container.noteRepository.saveNote(title, content, isPinned)
                .onSuccess { _toastMessage.tryEmit("Note saved") }
                .onFailure { _toastMessage.tryEmit("Failed to save note") }
        }
    }

    fun updateNote(note: NoteEntity) {
        viewModelScope.launch {
            container.noteRepository.updateNote(note)
                .onSuccess { _toastMessage.tryEmit("Note updated") }
        }
    }

    fun deleteNote(id: Long) {
        viewModelScope.launch {
            container.noteRepository.deleteNote(id)
        }
    }

    // --- Backup & Restore (excludes all secrets) ---

    suspend fun exportBackupJson(): String = withContext(Dispatchers.IO) {
        val prefs = preferences.value
        val items = container.homeLayoutRepository.getAllOnce()
        val allNotes = container.noteRepository.getAllOnce()
        BackupManager.exportToJson(prefs, items, allNotes)
    }

    fun importBackupJson(rawJson: String) {
        viewModelScope.launch {
            val parsed = withContext(Dispatchers.IO) { BackupManager.importFromJson(rawJson) }
            parsed.onSuccess { snapshot ->
                container.preferencesRepository.replaceAll(snapshot.preferences)
                container.homeLayoutRepository.replaceAll(snapshot.homeItems)
                snapshot.notes.forEach { note ->
                    container.noteRepository.saveNote(note.title, note.content, note.isPinned)
                }
                _toastMessage.tryEmit("Backup restored (${snapshot.homeItems.size} items, ${snapshot.notes.size} notes)")
            }.onFailure {
                _toastMessage.tryEmit("Restore failed: ${it.message}")
            }
        }
    }

    fun showToast(msg: String) {
        _toastMessage.tryEmit(msg)
    }

    class Factory(
        private val context: Context,
        private val container: LauncherContainer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SecretVaultViewModel(context.applicationContext, container) as T
        }
    }
}
