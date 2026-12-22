package com.example.feature.settings

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.common.AccentPreset
import com.example.core.common.FontPreset
import com.example.core.common.IconPackInfo
import com.example.core.common.LauncherPreferences
import com.example.core.common.ThemeMode
import com.example.core.common.WallpaperPreset
import com.example.core.common.WidgetCardStyle
import com.example.core.design.StatusPill
import com.example.core.design.VaultSectionHeader
import com.example.core.design.VaultSurfaceCard
import com.example.core.security.BiometricAvailability
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(
    preferences: LauncherPreferences,
    isDefaultLauncher: Boolean,
    isPinConfigured: Boolean,
    hiddenCount: Int,
    widgetCount: Int,
    securityEventCount: Int,
    biometricAvailability: BiometricAvailability,
    iconPacks: List<IconPackInfo>,
    onUpdatePreferences: ((LauncherPreferences) -> LauncherPreferences) -> Unit,
    onOpenDefaultLauncherSettings: () -> Unit,
    onOpenVault: () -> Unit,
    onOpenChangePin: () -> Unit,
    onOpenWidgets: () -> Unit,
    onOpenIntruderCapture: () -> Unit,
    onOpenAbout: () -> Unit,
    onExportBackupJson: suspend () -> String,
    onImportBackupJson: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Zero-permission Android Photo Picker for custom wallpaper selection
    val wallpaperPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            onUpdatePreferences {
                it.copy(
                    wallpaperPreset = WallpaperPreset.CUSTOM,
                    customWallpaperUri = uri.toString()
                )
            }
            onShowMessage("Custom wallpaper applied.")
        }
    }

    // Storage Access Framework JSON Backup Export
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val json = onExportBackupJson()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { stream ->
                            stream.write(json.toByteArray(Charsets.UTF_8))
                        } ?: throw IllegalStateException("Cannot open destination file.")
                    }
                }.onSuccess {
                    onShowMessage("Launcher backup exported (secrets excluded).")
                }.onFailure {
                    onShowMessage("Backup export failed: ${it.message}")
                }
            }
        }
    }

    // Storage Access Framework JSON Backup Import
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            stream.bufferedReader(Charsets.UTF_8).readText()
                        } ?: throw IllegalStateException("Cannot read backup file.")
                    }
                }.onSuccess { content ->
                    onImportBackupJson(content)
                }.onFailure {
                    onShowMessage("Backup import failed: ${it.message}")
                }
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Settings", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Launcher, vault, appearance & security",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onOpenAbout, modifier = Modifier.testTag("settings_about_button")) {
                    Icon(Icons.Rounded.Info, contentDescription = "About SECRET VAULT")
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // A. LAUNCHER SETTINGS
            item {
                VaultSectionHeader(title = "A. Launcher Settings", icon = Icons.Rounded.Home)
                Spacer(Modifier.height(6.dp))
                VaultSurfaceCard(style = preferences.widgetCardStyle, alpha = 0.85f) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Default Launcher Status", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    if (isDefaultLauncher) "SECRET VAULT is your active Home app."
                                    else "Select SECRET VAULT in Android Default Home Settings.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusPill(
                                label = if (isDefaultLauncher) "Active" else "Not Set",
                                accent = if (isDefaultLauncher) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenDefaultLauncherSettings,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_default_launcher_button")
                        ) {
                            Text("Open Android Default Launcher Settings")
                        }

                        LabeledSliderRow(
                            label = "Home Pages",
                            valueText = "${preferences.homePageCount}",
                            value = preferences.homePageCount.toFloat(),
                            range = 1f..5f,
                            steps = 3,
                            onValueChange = { v ->
                                onUpdatePreferences { it.copy(homePageCount = v.toInt()) }
                            }
                        )
                        LabeledSliderRow(
                            label = "Home Grid Columns",
                            valueText = "${preferences.gridColumns}",
                            value = preferences.gridColumns.toFloat(),
                            range = 3f..6f,
                            steps = 2,
                            onValueChange = { v ->
                                onUpdatePreferences { it.copy(gridColumns = v.toInt()) }
                            }
                        )
                        LabeledSliderRow(
                            label = "App Drawer Columns",
                            valueText = "${preferences.drawerColumns}",
                            value = preferences.drawerColumns.toFloat(),
                            range = 3f..5f,
                            steps = 1,
                            onValueChange = { v ->
                                onUpdatePreferences { it.copy(drawerColumns = v.toInt()) }
                            }
                        )
                        LabeledSwitchRow(
                            title = "Show Favorite Dock",
                            checked = preferences.dockEnabled,
                            onCheckedChange = { c -> onUpdatePreferences { it.copy(dockEnabled = c) } }
                        )
                        LabeledSwitchRow(
                            title = "Show Icon Labels",
                            checked = preferences.showIconLabels,
                            onCheckedChange = { c -> onUpdatePreferences { it.copy(showIconLabels = c) } }
                        )
                        LabeledSwitchRow(
                            title = "Show Dock Labels",
                            checked = preferences.dockShowLabels,
                            onCheckedChange = { c -> onUpdatePreferences { it.copy(dockShowLabels = c) } }
                        )
                        LabeledSwitchRow(
                            title = "Show Recent Row in Drawer",
                            checked = preferences.drawerShowRecent,
                            onCheckedChange = { c -> onUpdatePreferences { it.copy(drawerShowRecent = c) } }
                        )
                        LabeledSwitchRow(
                            title = "Show Calendar Strip",
                            checked = preferences.showCalendarStrip,
                            onCheckedChange = { c -> onUpdatePreferences { it.copy(showCalendarStrip = c) } }
                        )
                        LabeledSwitchRow(
                            title = "Show Music Controls",
                            checked = preferences.showMusicCard,
                            onCheckedChange = { c -> onUpdatePreferences { it.copy(showMusicCard = c) } }
                        )
                        LabeledSwitchRow(
                            title = "Show Quick Notes Card",
                            checked = preferences.showQuickNotesCard,
                            onCheckedChange = { c -> onUpdatePreferences { it.copy(showQuickNotesCard = c) } }
                        )
                        LabeledSwitchRow(
                            title = "24-Hour Digital Clock",
                            checked = preferences.use24HourClock,
                            onCheckedChange = { c -> onUpdatePreferences { it.copy(use24HourClock = c) } }
                        )
                    }
                }
            }

            // B. VAULT SETTINGS
            item {
                VaultSectionHeader(title = "B. Vault Settings", icon = Icons.Rounded.Lock)
                Spacer(Modifier.height(6.dp))
                VaultSurfaceCard(style = preferences.widgetCardStyle, alpha = 0.85f) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (!preferences.stealthModeEnabled) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onOpenVault,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("settings_open_vault_button")
                                ) {
                                    Text("Open Vault ($hiddenCount)")
                                }
                                OutlinedButton(
                                    onClick = onOpenChangePin,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("settings_change_pin_button")
                                ) {
                                    Text(if (isPinConfigured) "Change PIN" else "Set PIN")
                                }
                            }
                        }

                        LabeledSwitchRow(
                            title = "Stealth Home Mode",
                            subtitle = "Hide vault labels and hidden counts from the launcher screen & drawer (use 3 taps on Home to unlock)",
                            checked = preferences.stealthModeEnabled,
                            onCheckedChange = { c -> onUpdatePreferences { it.copy(stealthModeEnabled = c) } }
                        )
                        LabeledSwitchRow(
                            title = "Three-Tap Stealth Access",
                            subtitle = "Tap empty home screen space 3 times to unlock vault",
                            checked = preferences.threeTapEnabled,
                            onCheckedChange = { c -> onUpdatePreferences { it.copy(threeTapEnabled = c) } }
                        )
                        LabeledSliderRow(
                            label = "Three-Tap Window",
                            valueText = "${preferences.threeTapIntervalMs} ms",
                            value = preferences.threeTapIntervalMs.toFloat(),
                            range = 400f..1500f,
                            steps = 10,
                            onValueChange = { v ->
                                onUpdatePreferences { it.copy(threeTapIntervalMs = v.toInt()) }
                            }
                        )
                        LabeledSwitchRow(
                            title = "Biometric Authentication",
                            subtitle = when (biometricAvailability) {
                                BiometricAvailability.AVAILABLE -> "Available and ready"
                                BiometricAvailability.NOT_ENROLLED -> "Enroll fingerprint/face in Android Settings"
                                BiometricAvailability.NO_HARDWARE -> "Hardware unavailable on this device"
                                BiometricAvailability.UNSUPPORTED_API -> "Requires Android 9+"
                            },
                            checked = preferences.biometricEnabled,
                            onCheckedChange = { c -> onUpdatePreferences { it.copy(biometricEnabled = c) } }
                        )

                        Text("Auto-Lock Timeout", style = MaterialTheme.typography.titleMedium)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                15 to "15s",
                                30 to "30s",
                                60 to "1m",
                                300 to "5m",
                                0 to "Manual"
                            ).forEach { (sec, label) ->
                                FilterChip(
                                    selected = preferences.autoLockSeconds == sec,
                                    onClick = { onUpdatePreferences { it.copy(autoLockSeconds = sec) } },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }
            }

            // C. APPEARANCE & CUSTOMIZATION
            item {
                VaultSectionHeader(title = "C. Appearance & Customization", icon = Icons.Rounded.Palette)
                Spacer(Modifier.height(6.dp))
                VaultSurfaceCard(style = preferences.widgetCardStyle, alpha = 0.85f) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Theme Mode", style = MaterialTheme.typography.titleMedium)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = preferences.themeMode == mode,
                                    onClick = { onUpdatePreferences { it.copy(themeMode = mode) } },
                                    label = { Text(mode.label) },
                                    modifier = Modifier.testTag("theme_chip_${mode.name}")
                                )
                            }
                        }

                        Text("Accent Lighting", style = MaterialTheme.typography.titleMedium)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AccentPreset.entries.forEach { preset ->
                                val selected = preferences.accentPreset == preset
                                val c = Color(preset.colorHex)
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(c)
                                        .border(
                                            width = if (selected) 3.dp else 1.dp,
                                            color = if (selected) MaterialTheme.colorScheme.onBackground else Color.Transparent,
                                            shape = CircleShape
                                        )
                                        .clickable {
                                            onUpdatePreferences { it.copy(accentPreset = preset) }
                                        }
                                        .testTag("accent_${preset.name}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Icon(
                                            Icons.Rounded.Check,
                                            contentDescription = preset.label,
                                            tint = Color.Black,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Text("Wallpaper", style = MaterialTheme.typography.titleMedium)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            WallpaperPreset.entries.filter { it != WallpaperPreset.CUSTOM }.forEach { preset ->
                                FilterChip(
                                    selected = preferences.wallpaperPreset == preset,
                                    onClick = { onUpdatePreferences { it.copy(wallpaperPreset = preset) } },
                                    label = { Text(preset.label) }
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                wallpaperPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pick_custom_wallpaper_button")
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Choose Custom Wallpaper (Photo Picker)")
                        }

                        Text("Typography", style = MaterialTheme.typography.titleMedium)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FontPreset.entries.forEach { font ->
                                FilterChip(
                                    selected = preferences.fontPreset == font,
                                    onClick = { onUpdatePreferences { it.copy(fontPreset = font) } },
                                    label = { Text(font.label) }
                                )
                            }
                        }

                        Text("Widget Card Style", style = MaterialTheme.typography.titleMedium)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            WidgetCardStyle.entries.forEach { style ->
                                FilterChip(
                                    selected = preferences.widgetCardStyle == style,
                                    onClick = { onUpdatePreferences { it.copy(widgetCardStyle = style) } },
                                    label = { Text(style.label) }
                                )
                            }
                        }

                        LabeledSliderRow(
                            label = "Icon Size",
                            valueText = "${preferences.iconSizeDp} dp",
                            value = preferences.iconSizeDp.toFloat(),
                            range = 40f..68f,
                            steps = 13,
                            onValueChange = { v ->
                                onUpdatePreferences { it.copy(iconSizeDp = v.toInt()) }
                            }
                        )
                        LabeledSliderRow(
                            label = "Widget Opacity",
                            valueText = "${(preferences.widgetTransparency * 100).toInt()}%",
                            value = preferences.widgetTransparency,
                            range = 0.2f..1.0f,
                            steps = 7,
                            onValueChange = { v ->
                                onUpdatePreferences { it.copy(widgetTransparency = v) }
                            }
                        )
                        LabeledSwitchRow(
                            title = "Launcher Animations",
                            checked = preferences.animationsEnabled,
                            onCheckedChange = { c -> onUpdatePreferences { it.copy(animationsEnabled = c) } }
                        )

                        Text(
                            text = if (iconPacks.isEmpty()) "Icon Packs: None detected on device"
                            else "Icon Packs Detected: ${iconPacks.joinToString { it.label }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // D. WIDGET SETTINGS
            item {
                VaultSectionHeader(title = "D. Widget Settings", icon = Icons.Rounded.Widgets)
                Spacer(Modifier.height(6.dp))
                VaultSurfaceCard(style = preferences.widgetCardStyle, alpha = 0.85f) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "$widgetCount active real Android widget(s) hosted via AppWidgetHost.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = onOpenWidgets,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_open_widgets_button")
                        ) {
                            Text("Open Widget Manager")
                        }
                    }
                }
            }

            // E. SECURITY
            item {
                VaultSectionHeader(title = "E. Security & Intruder Detection", icon = Icons.Rounded.Security)
                Spacer(Modifier.height(6.dp))
                VaultSurfaceCard(style = preferences.widgetCardStyle, alpha = 0.85f) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        LabeledSliderRow(
                            label = "Intruder Alert Threshold",
                            valueText = "${preferences.intruderThreshold} wrong attempts",
                            value = preferences.intruderThreshold.toFloat(),
                            range = 2f..5f,
                            steps = 2,
                            onValueChange = { v ->
                                onUpdatePreferences { it.copy(intruderThreshold = v.toInt()) }
                            }
                        )
                        Text(
                            "$securityEventCount security record(s) stored locally. Camera capture is always explicit and visible — never silent.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onOpenIntruderCapture,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Camera Screen")
                            }
                            if (!preferences.stealthModeEnabled) {
                                Button(
                                    onClick = onOpenVault,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("View History")
                                }
                            }
                        }
                    }
                }
            }

            // F. BACKUP & RESTORE
            item {
                VaultSectionHeader(title = "F. Backup & Restore", icon = Icons.Rounded.Backup)
                Spacer(Modifier.height(6.dp))
                VaultSurfaceCard(style = preferences.widgetCardStyle, alpha = 0.85f) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "Exports launcher preferences, home-screen layout, dock items, and notes as JSON. Plaintext PINs, hashes, salts, recovery codes, and Keystore keys are never exported.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    exportLauncher.launch("secret_vault_backup.json")
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_export_backup_button")
                            ) {
                                Text("Export JSON")
                            }
                            OutlinedButton(
                                onClick = {
                                    importLauncher.launch(arrayOf("application/json", "text/plain"))
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_import_backup_button")
                            ) {
                                Text("Restore JSON")
                            }
                        }
                    }
                }
            }

            // About Entry
            item {
                VaultSurfaceCard(
                    style = preferences.widgetCardStyle,
                    alpha = 0.82f,
                    onClick = onOpenAbout,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_open_about_card")
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("About SECRET VAULT", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Camal Məmmədzadə · Version 1.0 · Recovery Guide",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LabeledSwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun LabeledSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(
                valueText,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            steps = steps
        )
    }
}
