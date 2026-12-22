package com.example.feature.appdrawer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.common.InstalledApp
import com.example.core.common.LauncherPreferences
import com.example.core.database.AppUsageEntity
import com.example.core.database.HomeItemEntity
import com.example.core.design.VaultSectionHeader
import com.example.core.design.VaultSurfaceCard
import com.example.feature.home.LauncherAppTile
import com.example.feature.launcher.AppDiscoveryManager

@Composable
fun AppDrawerScreen(
    preferences: LauncherPreferences,
    visibleApps: List<InstalledApp>,
    recentUsage: List<AppUsageEntity>,
    homeItems: List<HomeItemEntity>,
    hiddenCount: Int,
    autoFocusSearch: Boolean = false,
    discoveryManager: AppDiscoveryManager,
    onLaunchApp: (InstalledApp) -> Unit,
    onPinToHome: (InstalledApp) -> Unit,
    onPinToDock: (InstalledApp) -> Unit,
    onHideApp: (InstalledApp) -> Unit,
    onRefreshApps: () -> Unit,
    onOpenAppInfo: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val searchFocusRequester = remember { FocusRequester() }
    LaunchedEffect(autoFocusSearch) {
        if (autoFocusSearch) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    var searchQuery by remember { mutableStateOf("") }
    var showFavoritesOnly by remember { mutableStateOf(false) }

    val favoritePackages = remember(homeItems) {
        homeItems.filter { it.isDock || it.isFavorite }.mapTo(hashSetOf()) { it.packageName }
    }

    val filteredApps = remember(visibleApps, searchQuery, showFavoritesOnly, favoritePackages) {
        val q = searchQuery.trim().lowercase()
        visibleApps.filter { app ->
            val matchesQuery = q.isEmpty() ||
                app.label.lowercase().contains(q) ||
                app.packageName.lowercase().contains(q)
            val matchesFav = !showFavoritesOnly || app.packageName in favoritePackages
            matchesQuery && matchesFav
        }.sortedBy { it.label.lowercase() }
    }

    val recentApps = remember(recentUsage, visibleApps) {
        val appMap = visibleApps.associateBy { it.packageName }
        recentUsage.mapNotNull { appMap[it.packageName] }.take(6)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("drawer_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to Home")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("App Drawer", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            text = if (preferences.stealthModeEnabled) {
                                "${visibleApps.size} apps"
                            } else {
                                "${visibleApps.size} visible · $hiddenCount in vault"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onRefreshApps,
                        modifier = Modifier.testTag("drawer_refresh_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh applications")
                    }
                }

                Spacer(Modifier.height(6.dp))

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search applications…") },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                        .focusRequester(searchFocusRequester)
                        .testTag("drawer_search_input")
                )

                Spacer(Modifier.height(6.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !showFavoritesOnly,
                        onClick = { showFavoritesOnly = false },
                        label = { Text("All (${visibleApps.size})") },
                        modifier = Modifier.testTag("drawer_filter_all")
                    )
                    FilterChip(
                        selected = showFavoritesOnly,
                        onClick = { showFavoritesOnly = true },
                        leadingIcon = {
                            Icon(Icons.Rounded.Star, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("Favorites (${favoritePackages.size})") },
                        modifier = Modifier.testTag("drawer_filter_favorites")
                    )
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
        ) {
            if (preferences.drawerShowRecent && recentApps.isNotEmpty() && searchQuery.isBlank() && !showFavoritesOnly) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    VaultSectionHeader(
                        title = "Recently Used",
                        icon = Icons.Rounded.History
                    )
                    Spacer(Modifier.height(4.dp))
                    VaultSurfaceCard(
                        style = preferences.widgetCardStyle,
                        alpha = 0.72f,
                        cornerRadius = 18.dp
                    ) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(recentApps, key = { "recent_${it.packageName}" }) { app ->
                                LauncherAppTile(
                                    packageName = app.packageName,
                                    activityName = app.activityName,
                                    label = app.label,
                                    iconSizeDp = 44.dp,
                                    showLabel = true,
                                    discoveryManager = discoveryManager,
                                    modifier = Modifier.width(74.dp),
                                    onClick = { onLaunchApp(app) }
                                )
                            }
                        }
                    }
                }
            }

            if (filteredApps.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            if (showFavoritesOnly) Icons.Rounded.Star else Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = when {
                                searchQuery.isNotBlank() -> "No apps matching \"$searchQuery\"."
                                showFavoritesOnly -> "No favorite apps pinned yet. Long-press any app to pin it."
                                else -> "No launchable applications discovered."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(preferences.drawerColumns.coerceIn(3, 5)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("drawer_apps_grid")
                ) {
                    items(filteredApps, key = { it.componentKey }) { app ->
                        var menuOpen by remember(app.packageName) { mutableStateOf(false) }
                        val shortcuts = remember(app.packageName, menuOpen) {
                            if (menuOpen) discoveryManager.getAppShortcuts(app.packageName) else emptyList()
                        }
                        Box(contentAlignment = Alignment.Center) {
                            LauncherAppTile(
                                packageName = app.packageName,
                                activityName = app.activityName,
                                label = app.label,
                                iconSizeDp = preferences.iconSizeDp.dp,
                                showLabel = preferences.showIconLabels,
                                discoveryManager = discoveryManager,
                                onClick = { onLaunchApp(app) },
                                onLongClick = { menuOpen = true }
                            )
                            DropdownMenu(
                                expanded = menuOpen,
                                onDismissRequest = { menuOpen = false }
                            ) {
                                shortcuts.forEach { shortcut ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                shortcut.shortLabel?.toString()
                                                    ?: shortcut.longLabel?.toString()
                                                    ?: "Shortcut"
                                            )
                                        },
                                        onClick = {
                                            menuOpen = false
                                            discoveryManager.launchShortcut(shortcut)
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Open ${app.label}") },
                                    onClick = {
                                        menuOpen = false
                                        onLaunchApp(app)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Add to Home Screen") },
                                    onClick = {
                                        menuOpen = false
                                        onPinToHome(app)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Pin to Dock") },
                                    onClick = {
                                        menuOpen = false
                                        onPinToDock(app)
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(if (preferences.stealthModeEnabled) "Hide App" else "Hide in Private Vault")
                                    },
                                    onClick = {
                                        menuOpen = false
                                        onHideApp(app)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("App Info") },
                                    onClick = {
                                        menuOpen = false
                                        onOpenAppInfo(app.packageName)
                                    }
                                )
                                if (!app.isSystemApp) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                "Uninstall",
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        },
                                        onClick = {
                                            menuOpen = false
                                            discoveryManager.uninstallApp(app.packageName)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
