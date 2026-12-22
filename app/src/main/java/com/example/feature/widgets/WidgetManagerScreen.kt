package com.example.feature.widgets

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.common.LauncherPreferences
import com.example.core.database.WidgetPlacementEntity
import com.example.core.design.StatusPill
import com.example.core.design.VaultSectionHeader
import com.example.core.design.VaultSurfaceCard
import com.example.feature.launcher.PendingWidgetAdd

@Composable
fun WidgetManagerScreen(
    preferences: LauncherPreferences,
    availableProviders: List<DiscoveredWidgetProvider>,
    activePlacements: List<WidgetPlacementEntity>,
    widgetHostController: WidgetHostController,
    onRefreshProviders: () -> Unit,
    onSaveWidget: (
        appWidgetId: Int,
        provider: ComponentName,
        label: String,
        pageIndex: Int,
        spanX: Int,
        spanY: Int,
        info: android.appwidget.AppWidgetProviderInfo?
    ) -> Unit,
    onUpdatePlacement: (WidgetPlacementEntity) -> Unit,
    onRemoveWidget: (Int) -> Unit,
    onShowMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    var searchQuery by remember { mutableStateOf("") }
    var targetPage by remember { mutableIntStateOf(0) }
    var pendingWidget by remember { mutableStateOf<PendingWidgetAdd?>(null) }

    val configureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val pending = pendingWidget ?: return@rememberLauncherForActivityResult
        pendingWidget = null
        if (result.resultCode == Activity.RESULT_OK) {
            onSaveWidget(
                pending.appWidgetId,
                ComponentName(pending.provider.providerPackage, pending.provider.providerClass),
                pending.provider.label,
                pending.pageIndex,
                pending.provider.defaultSpanX,
                pending.provider.defaultSpanY,
                pending.provider.info
            )
        } else {
            widgetHostController.deleteWidgetId(pending.appWidgetId)
            onShowMessage("Widget configuration cancelled.")
        }
    }

    val bindLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val pending = pendingWidget ?: return@rememberLauncherForActivityResult
        if (result.resultCode == Activity.RESULT_OK) {
            val info = widgetHostController.getProviderInfo(pending.appWidgetId) ?: pending.provider.info
            val configIntent = widgetHostController.createConfigureIntent(pending.appWidgetId, info)
            if (configIntent != null) {
                runCatching { configureLauncher.launch(configIntent) }
                    .onFailure {
                        pendingWidget = null
                        onSaveWidget(
                            pending.appWidgetId,
                            ComponentName(pending.provider.providerPackage, pending.provider.providerClass),
                            pending.provider.label,
                            pending.pageIndex,
                            pending.provider.defaultSpanX,
                            pending.provider.defaultSpanY,
                            info
                        )
                    }
            } else {
                pendingWidget = null
                onSaveWidget(
                    pending.appWidgetId,
                    ComponentName(pending.provider.providerPackage, pending.provider.providerClass),
                    pending.provider.label,
                    pending.pageIndex,
                    pending.provider.defaultSpanX,
                    pending.provider.defaultSpanY,
                    info
                )
            }
        } else {
            pendingWidget = null
            widgetHostController.deleteWidgetId(pending.appWidgetId)
            onShowMessage("Widget bind permission denied.")
        }
    }

    fun startAddWidget(provider: DiscoveredWidgetProvider) {
        val idResult = widgetHostController.allocateWidgetId()
        val id = idResult.getOrElse {
            onShowMessage("Unable to allocate widget ID.")
            return
        }
        val component = ComponentName(provider.providerPackage, provider.providerClass)
        val pending = PendingWidgetAdd(id, provider, targetPage)
        if (widgetHostController.tryBindWidget(id, component)) {
            val info = widgetHostController.getProviderInfo(id) ?: provider.info
            val configIntent = widgetHostController.createConfigureIntent(id, info)
            if (configIntent != null) {
                pendingWidget = pending
                runCatching { configureLauncher.launch(configIntent) }
                    .onFailure {
                        pendingWidget = null
                        onSaveWidget(
                            id, component, provider.label, targetPage,
                            provider.defaultSpanX, provider.defaultSpanY, info
                        )
                    }
            } else {
                onSaveWidget(
                    id, component, provider.label, targetPage,
                    provider.defaultSpanX, provider.defaultSpanY, info
                )
            }
        } else {
            pendingWidget = pending
            runCatching { bindLauncher.launch(widgetHostController.createBindIntent(id, component)) }
                .onFailure {
                    pendingWidget = null
                    widgetHostController.deleteWidgetId(id)
                    onShowMessage("Unable to request widget bind permission.")
                }
        }
    }

    val filteredProviders = remember(availableProviders, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) availableProviders
        else availableProviders.filter {
            it.label.lowercase().contains(q) || it.appLabel.lowercase().contains(q)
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
                IconButton(onClick = onBack, modifier = Modifier.testTag("widgets_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Widget Manager", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Real Android AppWidgetHost · ${availableProviders.size} providers",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onRefreshProviders,
                    modifier = Modifier.testTag("widgets_refresh_button")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh widgets")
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Target home page selector
            item {
                VaultSectionHeader(
                    title = "Target Home Page",
                    icon = Icons.Rounded.Widgets
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(preferences.homePageCount.coerceIn(1, 5)) { idx ->
                        FilterChip(
                            selected = targetPage == idx,
                            onClick = { targetPage = idx },
                            label = { Text("Page ${idx + 1}") },
                            modifier = Modifier.testTag("widget_target_page_$idx")
                        )
                    }
                }
            }

            // Currently placed widgets
            if (activePlacements.isNotEmpty()) {
                item {
                    VaultSectionHeader(
                        title = "Placed Widgets (${activePlacements.size})",
                        icon = Icons.Rounded.Tune
                    )
                }
                items(activePlacements, key = { "active_${it.appWidgetId}" }) { placement ->
                    VaultSurfaceCard(
                        style = preferences.widgetCardStyle,
                        alpha = 0.85f
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(placement.label, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Page ${placement.pageIndex + 1} · Size ${placement.spanX}×${placement.spanY}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { onRemoveWidget(placement.appWidgetId) },
                                    modifier = Modifier.testTag("remove_widget_${placement.appWidgetId}")
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Remove widget",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = {
                                    onUpdatePlacement(
                                        placement.copy(spanY = (placement.spanY + 1).coerceAtMost(4))
                                    )
                                }) { Text("+ Height") }
                                TextButton(onClick = {
                                    onUpdatePlacement(
                                        placement.copy(spanY = (placement.spanY - 1).coerceAtLeast(1))
                                    )
                                }) { Text("- Height") }
                                if (preferences.homePageCount > 1) {
                                    TextButton(onClick = {
                                        val next = (placement.pageIndex + 1) % preferences.homePageCount
                                        onUpdatePlacement(placement.copy(pageIndex = next))
                                    }) { Text("Next Page") }
                                }
                            }
                        }
                    }
                }
            }

            // Provider search
            item {
                Spacer(Modifier.height(6.dp))
                VaultSectionHeader(
                    title = "Available Installed Widgets",
                    icon = Icons.Rounded.Add
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search widget providers…") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("widget_search_input")
                )
            }

            if (filteredProviders.isEmpty()) {
                item {
                    VaultSurfaceCard(style = preferences.widgetCardStyle, alpha = 0.7f) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Rounded.Widgets,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "No matching widget providers found on this device.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(
                    items = filteredProviders,
                    key = { "${it.providerPackage}/${it.providerClass}" }
                ) { provider ->
                    VaultSurfaceCard(
                        style = preferences.widgetCardStyle,
                        alpha = 0.78f
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(provider.label, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${provider.appLabel} · ${provider.minWidthDp}×${provider.minHeightDp}dp",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(4.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (provider.hasConfiguration) {
                                        StatusPill(label = "Configurable")
                                    }
                                    if (provider.isResizable) {
                                        StatusPill(
                                            label = "Resizable",
                                            accent = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Button(
                                onClick = { startAddWidget(provider) },
                                modifier = Modifier.testTag("add_widget_button_${provider.providerClass.takeLast(12)}")
                            ) {
                                Text("Add")
                            }
                        }
                    }
                }
            }
        }
    }
}
