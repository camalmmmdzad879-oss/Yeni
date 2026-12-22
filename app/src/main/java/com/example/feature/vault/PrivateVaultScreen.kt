package com.example.feature.vault

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.common.InstalledApp
import com.example.core.common.LauncherPreferences
import com.example.core.database.HiddenAppEntity
import com.example.core.database.SecurityEventEntity
import com.example.core.design.StatusPill
import com.example.core.design.VaultConfirmDialog
import com.example.core.design.VaultSectionHeader
import com.example.core.design.VaultSurfaceCard
import com.example.core.security.VaultSecurityManager
import com.example.feature.home.LauncherAppTile
import com.example.feature.launcher.AppDiscoveryManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PrivateVaultScreen(
    preferences: LauncherPreferences,
    hiddenApps: List<HiddenAppEntity>,
    visibleApps: List<InstalledApp>,
    isLauncherIconVisible: Boolean,
    securityEvents: List<SecurityEventEntity>,
    discoveryManager: AppDiscoveryManager,
    securityManager: VaultSecurityManager,
    onLaunchHiddenApp: (HiddenAppEntity) -> Unit,
    onHideApps: (List<InstalledApp>) -> Unit,
    onRestoreApp: (HiddenAppEntity) -> Unit,
    onToggleStealthMode: (Boolean) -> Unit,
    onToggleLauncherIconVisible: (Boolean) -> Unit,
    onDeleteSecurityEvent: (SecurityEventEntity) -> Unit,
    onClearSecurityHistory: () -> Unit,
    onOpenChangePin: () -> Unit,
    onOpenIntruderCapture: () -> Unit,
    onLockVault: () -> Unit,
    onBack: () -> Unit
) {
    // Always lock vault automatically when returning to the normal launcher screen
    val lockAndReturn: () -> Unit = {
        onLockVault()
        onBack()
    }

    BackHandler { lockAndReturn() }

    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddAppsDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = lockAndReturn,
                        modifier = Modifier.testTag("vault_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Lock and return")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Private Vault", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            "${hiddenApps.size} hidden apps · ${securityEvents.size} events",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onOpenChangePin,
                        modifier = Modifier.testTag("vault_change_pin_button")
                    ) {
                        Icon(Icons.Rounded.Password, contentDescription = "Change PIN")
                    }
                    IconButton(
                        onClick = lockAndReturn,
                        modifier = Modifier.testTag("vault_lock_now_button")
                    ) {
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = "Lock Vault Now",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                TabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Hidden Apps (${hiddenApps.size})") },
                        modifier = Modifier.testTag("vault_tab_apps")
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Security Log (${securityEvents.size})") },
                        modifier = Modifier.testTag("vault_tab_security")
                    )
                }
            }
        }
    ) { padding ->
        if (selectedTab == 0) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Stealth & Self-Hiding Controls
                item {
                    VaultSectionHeader(
                        title = "Stealth & Launcher Visibility",
                        icon = Icons.Rounded.VisibilityOff
                    )
                    Spacer(Modifier.height(6.dp))
                    VaultSurfaceCard(style = preferences.widgetCardStyle, alpha = 0.86f) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                    Text("Stealth Home Screen", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Hide all vault badges, hints, and hidden counts from the normal launcher & app drawer.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = preferences.stealthModeEnabled,
                                    onCheckedChange = onToggleStealthMode,
                                    modifier = Modifier.testTag("vault_stealth_mode_switch")
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                    Text("Hide App Icon", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Hide SECRET VAULT's standalone icon from other launchers. Keep using 3 taps on Home.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = !isLauncherIconVisible,
                                    onCheckedChange = { shouldHide ->
                                        onToggleLauncherIconVisible(!shouldHide)
                                    },
                                    modifier = Modifier.testTag("vault_hide_icon_switch")
                                )
                            }
                        }
                    }
                }

                // Multi-select Hide & Done buttons
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { showAddAppsDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("vault_add_apps_button")
                        ) {
                            Icon(Icons.Rounded.VisibilityOff, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Select & Hide Apps")
                        }
                        OutlinedButton(
                            onClick = lockAndReturn,
                            modifier = Modifier.testTag("vault_done_lock_button")
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Done")
                        }
                    }
                }

                item {
                    VaultSurfaceCard(style = preferences.widgetCardStyle, alpha = 0.78f) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "Hiding removes apps from SECRET VAULT's home screen and drawer only. It never uninstalls apps, wipes their data, or removes them from Android Settings or other launchers.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (hiddenApps.isEmpty()) {
                    item {
                        VaultSurfaceCard(style = preferences.widgetCardStyle, alpha = 0.7f) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(38.dp)
                                )
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    "No hidden apps yet.",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Tap \"Select & Hide Apps\" above, check the apps you want hidden, and press Hide.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(hiddenApps, key = { it.packageName }) { hidden ->
                        VaultSurfaceCard(
                            style = preferences.widgetCardStyle,
                            alpha = 0.85f,
                            onClick = { onLaunchHiddenApp(hidden) },
                            modifier = Modifier.testTag("vault_app_${hidden.packageName}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                LauncherAppTile(
                                    packageName = hidden.packageName,
                                    activityName = hidden.activityName,
                                    label = hidden.label,
                                    iconSizeDp = 44.dp,
                                    showLabel = false,
                                    discoveryManager = discoveryManager,
                                    onClick = { onLaunchHiddenApp(hidden) }
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(hidden.label, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        hidden.packageName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OutlinedButton(
                                    onClick = { onRestoreApp(hidden) },
                                    modifier = Modifier.testTag("restore_app_${hidden.packageName}")
                                ) {
                                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Restore")
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onOpenIntruderCapture,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("vault_open_camera_capture")
                        ) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Visible Capture")
                        }
                        if (securityEvents.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { showClearConfirm = true },
                                modifier = Modifier.testTag("vault_clear_events_button")
                            ) {
                                Text("Clear Log")
                            }
                        }
                    }
                }

                if (securityEvents.isEmpty()) {
                    item {
                        VaultSurfaceCard(style = preferences.widgetCardStyle, alpha = 0.7f) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    Icons.Rounded.History,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(36.dp)
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "No security events recorded yet.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(securityEvents, key = { it.id }) { event ->
                        val dateText = remember(event.timestamp) {
                            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(event.timestamp))
                        }
                        val captureBitmap = produceState<ImageBitmap?>(null, event.captureFileName) {
                            val name = event.captureFileName
                            if (!name.isNullOrBlank()) {
                                value = withContext(Dispatchers.IO) {
                                    securityManager.loadEncryptedCaptureBitmap(name)?.asImageBitmap()
                                }
                            }
                        }
                        VaultSurfaceCard(style = preferences.widgetCardStyle, alpha = 0.85f) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StatusPill(
                                        label = event.eventType.replace('_', ' '),
                                        accent = if (event.eventType.contains("INTRUDER")) MaterialTheme.colorScheme.error
                                        else MaterialTheme.colorScheme.primary
                                    )
                                    IconButton(onClick = { onDeleteSecurityEvent(event) }) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete security record",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Text(
                                    event.details,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    dateText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val bmp = captureBitmap.value
                                if (bmp != null) {
                                    Spacer(Modifier.height(10.dp))
                                    Image(
                                        bitmap = bmp,
                                        contentDescription = "Encrypted security snapshot",
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(180.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainer),
                                        contentScale = ContentScale.Crop
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddAppsDialog) {
        MultiSelectHideAppsDialog(
            apps = visibleApps,
            discoveryManager = discoveryManager,
            onHideSelected = { selected ->
                onHideApps(selected)
                showAddAppsDialog = false
            },
            onDismiss = { showAddAppsDialog = false }
        )
    }

    if (showClearConfirm) {
        VaultConfirmDialog(
            title = "Clear Security History?",
            message = "This permanently deletes all logged security records and locally encrypted camera snapshots.",
            confirmText = "Clear All",
            isDestructive = true,
            onConfirm = {
                onClearSecurityHistory()
                showClearConfirm = false
            },
            onDismiss = { showClearConfirm = false }
        )
    }
}

@Composable
private fun MultiSelectHideAppsDialog(
    apps: List<InstalledApp>,
    discoveryManager: AppDiscoveryManager,
    onHideSelected: (List<InstalledApp>) -> Unit,
    onDismiss: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    val selectedPackages = remember { mutableStateListOf<String>() }

    val filtered = remember(apps, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) apps
        else apps.filter {
            it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                if (selectedPackages.isEmpty()) "Select Apps to Hide"
                else "Hide ${selectedPackages.size} Selected",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search apps…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hide_dialog_search_input")
                )
                if (filtered.isEmpty()) {
                    Text(
                        "No apps available to hide.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.height(320.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filtered, key = { it.packageName }) { app ->
                            val isSelected = app.packageName in selectedPackages
                            val toggle: () -> Unit = {
                                if (isSelected) selectedPackages.remove(app.packageName)
                                else selectedPackages.add(app.packageName)
                            }
                            VaultSurfaceCard(
                                alpha = if (isSelected) 1.0f else 0.85f,
                                onClick = toggle,
                                modifier = Modifier.testTag("select_hide_${app.packageName}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = { toggle() }
                                    )
                                    LauncherAppTile(
                                        packageName = app.packageName,
                                        activityName = app.activityName,
                                        label = app.label,
                                        iconSizeDp = 36.dp,
                                        showLabel = false,
                                        discoveryManager = discoveryManager,
                                        onClick = toggle
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(app.label, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            app.packageName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val chosen = apps.filter { it.packageName in selectedPackages }
                    onHideSelected(chosen)
                },
                enabled = selectedPackages.isNotEmpty(),
                modifier = Modifier.testTag("confirm_hide_selected_button")
            ) {
                Icon(Icons.Rounded.VisibilityOff, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (selectedPackages.isEmpty()) "Hide" else "Hide (${selectedPackages.size})")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
