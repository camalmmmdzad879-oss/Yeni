package com.example

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.core.common.InstalledApp
import com.example.core.design.SecretVaultTheme
import com.example.feature.about.AboutScreen
import com.example.feature.appdrawer.AppDrawerScreen
import com.example.feature.home.HomeScreen
import com.example.feature.launcher.LauncherContainer
import com.example.feature.launcher.SecretVaultViewModel
import com.example.feature.notes.NotesScreen
import com.example.feature.settings.SettingsScreen
import com.example.feature.vault.IntruderCaptureScreen
import com.example.feature.vault.PrivateVaultScreen
import com.example.feature.vault.VaultAuthMode
import com.example.feature.vault.VaultAuthScreen
import com.example.feature.widgets.WidgetManagerScreen

object Routes {
    const val HOME = "home"
    const val DRAWER = "drawer"
    const val DRAWER_SEARCH = "drawer_search"
    const val NOTES = "notes"
    const val WIDGETS = "widgets"
    const val SETTINGS = "settings"
    const val ABOUT = "about"
    const val VAULT_AUTH = "vault_auth"
    const val VAULT_CHANGE_PIN = "vault_change_pin"
    const val VAULT = "vault"
    const val INTRUDER_CAPTURE = "intruder_capture"
}

class MainActivity : ComponentActivity() {

    private lateinit var container: LauncherContainer
    private lateinit var viewModel: SecretVaultViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        container = LauncherContainer(applicationContext)
        viewModel = ViewModelProvider(
            this,
            SecretVaultViewModel.Factory(applicationContext, container)
        )[SecretVaultViewModel::class.java]

        setContent {
            SecretVaultApp(viewModel = viewModel)
        }
    }

    override fun onStart() {
        super.onStart()
        container.widgetHostController.startListening()
    }

    override fun onStop() {
        container.widgetHostController.stopListening()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) {
            viewModel.lockVaultNow()
            viewModel.triggerHomeReset()
        }
    }
}

@Composable
private fun SecretVaultApp(viewModel: SecretVaultViewModel) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current

    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val visibleApps by viewModel.visibleApps.collectAsStateWithLifecycle()
    val hiddenApps by viewModel.hiddenApps.collectAsStateWithLifecycle()
    val homeItems by viewModel.homeItems.collectAsStateWithLifecycle()
    val widgetPlacements by viewModel.widgetPlacements.collectAsStateWithLifecycle()
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val securityEvents by viewModel.securityEvents.collectAsStateWithLifecycle()
    val recentUsage by viewModel.recentUsage.collectAsStateWithLifecycle()
    val batteryState by viewModel.batteryState.collectAsStateWithLifecycle()
    val mediaState by viewModel.mediaState.collectAsStateWithLifecycle()
    val availableWidgets by viewModel.availableWidgets.collectAsStateWithLifecycle()
    val iconPacks by viewModel.iconPacks.collectAsStateWithLifecycle()
    val isDefaultLauncher by viewModel.isDefaultLauncher.collectAsStateWithLifecycle()
    val isLauncherIconVisible by viewModel.isLauncherIconVisible.collectAsStateWithLifecycle()
    val biometricAvailability by viewModel.biometricAvailability.collectAsStateWithLifecycle()
    val isPinConfigured by viewModel.isPinConfigured.collectAsStateWithLifecycle()

    val reconfigureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.showToast("Widget configuration updated.")
        }
    }

    val defaultHomeRoleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshSystemState()
    }

    val requestSetDefaultHome: () -> Unit = {
        val intent = viewModel.container.appDiscoveryManager.createRequestDefaultLauncherIntent()
        runCatching { defaultHomeRoleLauncher.launch(intent) }
            .onFailure { viewModel.container.appDiscoveryManager.openDefaultHomeSettings() }
    }

    // Show user-facing feedback via snackbar
    LaunchedEffect(Unit) {
        viewModel.toastMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // When Android Home key is pressed, return cleanly to Home screen root
    LaunchedEffect(Unit) {
        viewModel.homeResetSignal.collect {
            if (navController.currentDestination?.route != Routes.HOME) {
                navController.popBackStack(Routes.HOME, inclusive = false)
            }
        }
    }

    // Refresh launcher status & enforce auto-lock on lifecycle resume
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.refreshSystemState()
                    val route = navController.currentDestination?.route
                    if (route == Routes.VAULT && !viewModel.checkAutoLock()) {
                        navController.navigate(Routes.VAULT_AUTH) {
                            popUpTo(Routes.VAULT) { inclusive = true }
                        }
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    if (preferences.autoLockSeconds == 0) return@LifecycleEventObserver
                    if (preferences.autoLockSeconds <= 15) {
                        viewModel.lockVaultNow()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun openVaultFlow() {
        if (viewModel.checkAutoLock() && isPinConfigured) {
            navController.navigate(Routes.VAULT)
        } else {
            navController.navigate(Routes.VAULT_AUTH)
        }
    }

    SecretVaultTheme(
        themeMode = preferences.themeMode,
        accentPreset = preferences.accentPreset,
        fontPreset = preferences.fontPreset
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            NavHost(
                navController = navController,
                startDestination = Routes.HOME,
                modifier = Modifier.fillMaxSize()
            ) {
                composable(Routes.HOME) {
                    HomeScreen(
                        preferences = preferences,
                        homeItems = homeItems,
                        widgetPlacements = widgetPlacements,
                        notes = notes,
                        batteryState = batteryState,
                        mediaState = mediaState,
                        isDefaultLauncher = isDefaultLauncher,
                        discoveryManager = viewModel.container.appDiscoveryManager,
                        widgetHostController = viewModel.container.widgetHostController,
                        homeResetSignal = viewModel.homeResetSignal,
                        onRequestSetDefaultLauncher = requestSetDefaultHome,
                        onOpenDrawer = { navController.navigate(Routes.DRAWER) },
                        onOpenDrawerSearch = { navController.navigate(Routes.DRAWER_SEARCH) },
                        onOpenNotes = { navController.navigate(Routes.NOTES) },
                        onOpenWidgets = { navController.navigate(Routes.WIDGETS) },
                        onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                        onTriggerVault = { openVaultFlow() },
                        onLaunchApp = { pkg, act, lbl -> viewModel.launchApp(pkg, act, lbl) },
                        onRemoveHomeItem = viewModel::removeHomeItem,
                        onMoveHomeItemPage = viewModel::moveHomeItemToPage,
                        onSwapHomeItems = viewModel::swapHomeItems,
                        onHideHomeItem = { item ->
                            viewModel.hideAppInVault(
                                InstalledApp(item.packageName, item.activityName, item.label)
                            )
                        },
                        onRemoveWidget = viewModel::removeWidgetPlacement,
                        onResizeWidget = { placement, newX, newY ->
                            viewModel.updateWidgetPlacement(
                                placement.copy(spanX = newX, spanY = newY)
                            )
                        },
                        onReconfigureWidget = { placement ->
                            val info = viewModel.container.widgetHostController.getProviderInfo(placement.appWidgetId)
                            val intent = if (info != null) {
                                viewModel.container.widgetHostController.createConfigureIntent(
                                    placement.appWidgetId, info
                                )
                            } else null
                            if (intent != null) {
                                runCatching { reconfigureLauncher.launch(intent) }
                                    .onFailure { viewModel.showToast("Could not open widget configuration.") }
                            } else {
                                viewModel.showToast("This widget does not provide a configuration screen.")
                            }
                        }
                    )
                }

                composable(Routes.DRAWER) {
                    AppDrawerScreen(
                        preferences = preferences,
                        visibleApps = visibleApps,
                        recentUsage = recentUsage,
                        homeItems = homeItems,
                        hiddenCount = hiddenApps.size,
                        autoFocusSearch = false,
                        discoveryManager = viewModel.container.appDiscoveryManager,
                        onLaunchApp = { app ->
                            viewModel.launchApp(app.packageName, app.activityName, app.label)
                        },
                        onPinToHome = { app -> viewModel.pinAppToHome(app, pageIndex = 1.coerceAtMost((preferences.homePageCount - 1).coerceAtLeast(0))) },
                        onPinToDock = viewModel::pinAppToDock,
                        onHideApp = viewModel::hideAppInVault,
                        onRefreshApps = viewModel::refreshSystemState,
                        onOpenAppInfo = { pkg -> viewModel.container.appDiscoveryManager.openAppDetails(pkg) },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.DRAWER_SEARCH) {
                    AppDrawerScreen(
                        preferences = preferences,
                        visibleApps = visibleApps,
                        recentUsage = recentUsage,
                        homeItems = homeItems,
                        hiddenCount = hiddenApps.size,
                        autoFocusSearch = true,
                        discoveryManager = viewModel.container.appDiscoveryManager,
                        onLaunchApp = { app ->
                            viewModel.launchApp(app.packageName, app.activityName, app.label)
                        },
                        onPinToHome = { app -> viewModel.pinAppToHome(app, pageIndex = 1.coerceAtMost((preferences.homePageCount - 1).coerceAtLeast(0))) },
                        onPinToDock = viewModel::pinAppToDock,
                        onHideApp = viewModel::hideAppInVault,
                        onRefreshApps = viewModel::refreshSystemState,
                        onOpenAppInfo = { pkg -> viewModel.container.appDiscoveryManager.openAppDetails(pkg) },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.NOTES) {
                    NotesScreen(
                        preferences = preferences,
                        notes = notes,
                        onCreateNote = viewModel::saveNote,
                        onUpdateNote = viewModel::updateNote,
                        onDeleteNote = viewModel::deleteNote,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.WIDGETS) {
                    WidgetManagerScreen(
                        preferences = preferences,
                        availableProviders = availableWidgets,
                        activePlacements = widgetPlacements,
                        widgetHostController = viewModel.container.widgetHostController,
                        onRefreshProviders = viewModel::refreshSystemState,
                        onSaveWidget = viewModel::saveWidgetPlacement,
                        onUpdatePlacement = viewModel::updateWidgetPlacement,
                        onRemoveWidget = viewModel::removeWidgetPlacement,
                        onShowMessage = viewModel::showToast,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        preferences = preferences,
                        isDefaultLauncher = isDefaultLauncher,
                        isPinConfigured = isPinConfigured,
                        hiddenCount = hiddenApps.size,
                        widgetCount = widgetPlacements.size,
                        securityEventCount = securityEvents.size,
                        biometricAvailability = biometricAvailability,
                        iconPacks = iconPacks,
                        onUpdatePreferences = viewModel::updatePreferences,
                        onOpenDefaultLauncherSettings = requestSetDefaultHome,
                        onOpenVault = { openVaultFlow() },
                        onOpenChangePin = {
                            if (isPinConfigured) {
                                navController.navigate(Routes.VAULT_CHANGE_PIN)
                            } else {
                                navController.navigate(Routes.VAULT_AUTH)
                            }
                        },
                        onOpenWidgets = { navController.navigate(Routes.WIDGETS) },
                        onOpenIntruderCapture = { navController.navigate(Routes.INTRUDER_CAPTURE) },
                        onOpenAbout = { navController.navigate(Routes.ABOUT) },
                        onExportBackupJson = viewModel::exportBackupJson,
                        onImportBackupJson = viewModel::importBackupJson,
                        onShowMessage = viewModel::showToast,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.ABOUT) {
                    AboutScreen(
                        preferences = preferences,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.VAULT_AUTH) {
                    VaultAuthScreen(
                        isPinConfigured = isPinConfigured,
                        initialMode = null,
                        preferences = preferences,
                        biometricAvailability = biometricAvailability,
                        vaultEffects = viewModel.vaultEffects,
                        onCreatePin = viewModel::createVaultPin,
                        onVerifyPin = viewModel::verifyVaultPin,
                        onChangePin = viewModel::changeVaultPin,
                        onRecoverPin = viewModel::recoverVaultPin,
                        onBiometricSuccess = viewModel::onBiometricSuccess,
                        onOpenIntruderCapture = { navController.navigate(Routes.INTRUDER_CAPTURE) },
                        onUnlocked = {
                            navController.navigate(Routes.VAULT) {
                                popUpTo(Routes.VAULT_AUTH) { inclusive = true }
                            }
                        },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.VAULT_CHANGE_PIN) {
                    VaultAuthScreen(
                        isPinConfigured = isPinConfigured,
                        initialMode = VaultAuthMode.CHANGE_CURRENT,
                        preferences = preferences,
                        biometricAvailability = biometricAvailability,
                        vaultEffects = viewModel.vaultEffects,
                        onCreatePin = viewModel::createVaultPin,
                        onVerifyPin = viewModel::verifyVaultPin,
                        onChangePin = viewModel::changeVaultPin,
                        onRecoverPin = viewModel::recoverVaultPin,
                        onBiometricSuccess = viewModel::onBiometricSuccess,
                        onOpenIntruderCapture = { navController.navigate(Routes.INTRUDER_CAPTURE) },
                        onUnlocked = {
                            viewModel.showToast("Vault PIN updated.")
                            navController.popBackStack()
                        },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.VAULT) {
                    PrivateVaultScreen(
                        preferences = preferences,
                        hiddenApps = hiddenApps,
                        visibleApps = visibleApps,
                        isLauncherIconVisible = isLauncherIconVisible,
                        securityEvents = securityEvents,
                        discoveryManager = viewModel.container.appDiscoveryManager,
                        securityManager = viewModel.container.securityManager,
                        onLaunchHiddenApp = { hidden ->
                            viewModel.launchApp(hidden.packageName, hidden.activityName, hidden.label)
                        },
                        onHideApps = viewModel::hideAppsInVault,
                        onRestoreApp = { hidden ->
                            viewModel.restoreAppFromVault(hidden.packageName, hidden.label)
                        },
                        onToggleStealthMode = { enabled ->
                            viewModel.updatePreferences { it.copy(stealthModeEnabled = enabled) }
                        },
                        onToggleLauncherIconVisible = viewModel::setLauncherIconVisible,
                        onDeleteSecurityEvent = viewModel::deleteSecurityEvent,
                        onClearSecurityHistory = viewModel::clearAllSecurityEvents,
                        onOpenChangePin = { navController.navigate(Routes.VAULT_CHANGE_PIN) },
                        onOpenIntruderCapture = { navController.navigate(Routes.INTRUDER_CAPTURE) },
                        onLockVault = viewModel::lockVaultNow,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(Routes.INTRUDER_CAPTURE) {
                    IntruderCaptureScreen(
                        onCaptureSaved = viewModel::saveIntruderCapture,
                        onBack = { navController.popBackStack() }
                    )
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 80.dp)
            )
        }
    }
}
