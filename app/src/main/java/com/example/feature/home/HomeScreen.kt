package com.example.feature.home

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.R
import com.example.core.common.BatteryState
import com.example.core.common.LauncherPreferences
import com.example.core.common.MediaSessionState
import com.example.core.common.ThemeMode
import com.example.core.common.WallpaperPreset
import com.example.core.database.HomeItemEntity
import com.example.core.database.NoteEntity
import com.example.core.database.WidgetPlacementEntity
import com.example.core.design.StatusPill
import com.example.core.design.VaultSurfaceCard
import com.example.feature.home.media.MediaSessionBridge
import com.example.feature.launcher.AppDiscoveryManager
import com.example.feature.widgets.WidgetHostController
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    preferences: LauncherPreferences,
    homeItems: List<HomeItemEntity>,
    widgetPlacements: List<WidgetPlacementEntity>,
    notes: List<NoteEntity>,
    batteryState: BatteryState,
    mediaState: MediaSessionState,
    isDefaultLauncher: Boolean,
    discoveryManager: AppDiscoveryManager,
    widgetHostController: WidgetHostController,
    homeResetSignal: SharedFlow<Unit>,
    onRequestSetDefaultLauncher: () -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenDrawerSearch: () -> Unit,
    onOpenNotes: () -> Unit,
    onOpenWidgets: () -> Unit,
    onOpenSettings: () -> Unit,
    onTriggerVault: () -> Unit,
    onLaunchApp: (packageName: String, activityName: String, label: String) -> Unit,
    onRemoveHomeItem: (Long) -> Unit,
    onMoveHomeItemPage: (HomeItemEntity, Int) -> Unit,
    onSwapHomeItems: (HomeItemEntity, HomeItemEntity) -> Unit,
    onHideHomeItem: (HomeItemEntity) -> Unit,
    onRemoveWidget: (Int) -> Unit,
    onResizeWidget: (WidgetPlacementEntity, Int, Int) -> Unit,
    onReconfigureWidget: (WidgetPlacementEntity) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pageCount = preferences.homePageCount.coerceIn(1, 5)
    val initialPage = preferences.defaultHomePage.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { pageCount })
    var showLauncherMenu by remember { mutableStateOf(false) }
    var defaultBannerDismissed by remember { mutableStateOf(false) }

    LaunchedEffect(homeResetSignal) {
        homeResetSignal.collect {
            if (pagerState.currentPage != 0) {
                pagerState.animateScrollToPage(0)
            }
        }
    }

    // Live clock that ticks strictly at the next minute boundary to conserve battery
    var currentTimeMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            currentTimeMs = System.currentTimeMillis()
            val delayMs = (60_000L - (currentTimeMs % 60_000L)).coerceAtLeast(1_000L)
            delay(delayMs)
        }
    }

    // Secret three-tap gesture state
    val tapTimestamps = remember { mutableStateListOf<Long>() }
    var lastTapOffset by remember { mutableStateOf(Offset.Zero) }
    val rippleProgress = remember { Animatable(0f) }
    var showVaultRecognizedPulse by remember { mutableStateOf(false) }

    // Drag-and-drop / swap selection state
    var selectedForSwap by remember { mutableStateOf<HomeItemEntity?>(null) }

    val handleEmptyAreaTap: (Offset) -> Unit = { offset ->
        if (selectedForSwap != null) {
            selectedForSwap = null
        } else if (preferences.threeTapEnabled) {
            val now = System.currentTimeMillis()
            val windowMs = preferences.threeTapIntervalMs.toLong()
            tapTimestamps.removeAll { now - it > windowMs }
            tapTimestamps.add(now)
            lastTapOffset = offset
            if (tapTimestamps.size >= 3) {
                tapTimestamps.clear()
                vibratePulse(context)
                showVaultRecognizedPulse = true
                scope.launch {
                    rippleProgress.snapTo(0f)
                    rippleProgress.animateTo(1f, animationSpec = tween(260))
                    showVaultRecognizedPulse = false
                    onTriggerVault()
                }
            }
        }
    }

    val dockItems = remember(homeItems, preferences.dockMaxIcons) {
        homeItems.filter { it.isDock }
            .sortedBy { it.dockOrder }
            .take(preferences.dockMaxIcons)
    }

    var verticalDragTotal by remember { mutableStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .pointerInput(preferences.threeTapEnabled, preferences.threeTapIntervalMs, selectedForSwap) {
                detectTapGestures(
                    onTap = { offset -> handleEmptyAreaTap(offset) },
                    onLongPress = { showLauncherMenu = true }
                )
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { verticalDragTotal = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        verticalDragTotal += dragAmount
                    },
                    onDragEnd = {
                        if (verticalDragTotal < -110f) {
                            onOpenDrawer()
                        } else if (verticalDragTotal > 120f) {
                            onOpenDrawerSearch()
                        }
                        verticalDragTotal = 0f
                    },
                    onDragCancel = { verticalDragTotal = 0f }
                )
            }
            .testTag("home_screen_root")
    ) {
        // Wallpaper layer
        WallpaperBackdrop(preferences = preferences)

        // Subtle dark atmospheric gradient scrim for crisp AMOLED text contrast
        val scrimBase = if (preferences.themeMode == ThemeMode.LIGHT) Color.White else Color(0xFF040507)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to scrimBase.copy(alpha = if (preferences.themeMode == ThemeMode.LIGHT) 0.65f else 0.45f),
                            0.45f to scrimBase.copy(alpha = 0.25f),
                            1.0f to scrimBase.copy(alpha = if (preferences.themeMode == ThemeMode.LIGHT) 0.78f else 0.72f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Reorder/swap active banner
            AnimatedVisibility(
                visible = selectedForSwap != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.SwapHoriz,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Tap another icon to swap with ${selectedForSwap?.label.orEmpty()}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Text(
                            text = "Done",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { selectedForSwap = null }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Multi-page home pager
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { page ->
                val pageApps = homeItems.filter { !it.isDock && it.pageIndex == page }
                val pageWidgets = widgetPlacements.filter { it.pageIndex == page }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(preferences.threeTapEnabled, preferences.threeTapIntervalMs, selectedForSwap) {
                            detectTapGestures(
                                onTap = { offset -> handleEmptyAreaTap(offset) },
                                onLongPress = { showLauncherMenu = true }
                            )
                        },
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (page == 0 && !isDefaultLauncher && !defaultBannerDismissed) {
                        item(key = "default_home_banner") {
                            VaultSurfaceCard(
                                style = preferences.widgetCardStyle,
                                alpha = 0.88f,
                                cornerRadius = 18.dp,
                                onClick = onRequestSetDefaultLauncher,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("home_set_default_banner")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Home,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                "Set as Default Home Launcher",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                "Tap to make this your full Android launcher",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Text(
                                        text = "Later",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { defaultBannerDismissed = true }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                    if (page == 0) {
                        item(key = "hero_clock") {
                            HeroClockAndTelemetry(
                                timeMillis = currentTimeMs,
                                use24Hour = preferences.use24HourClock,
                                stealthModeEnabled = preferences.stealthModeEnabled,
                                batteryState = batteryState,
                                onOpenCalendar = { discoveryManager.openCalendar(currentTimeMs) },
                                onOpenSettings = onOpenSettings,
                                onOpenWidgets = onOpenWidgets,
                                onOpenNotes = onOpenNotes,
                                onSecretTripleTapHint = { handleEmptyAreaTap(Offset(200f, 200f)) }
                            )
                        }

                        item(key = "search_bar") {
                            VaultSurfaceCard(
                                style = preferences.widgetCardStyle,
                                alpha = preferences.widgetTransparency,
                                cornerRadius = 18.dp,
                                onClick = onOpenDrawerSearch,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("home_search_bar")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 13.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Rounded.Search,
                                        contentDescription = "Search applications",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        text = "Search installed applications…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = "DRAWER",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (preferences.showCalendarStrip) {
                            item(key = "calendar_strip") {
                                CalendarInfoCard(
                                    timeMillis = currentTimeMs,
                                    preferences = preferences,
                                    onClick = { discoveryManager.openCalendar(currentTimeMs) }
                                )
                            }
                        }

                        if (preferences.showMusicCard) {
                            item(key = "music_controls") {
                                MusicControlCard(
                                    mediaState = mediaState,
                                    preferences = preferences,
                                    onPlayPause = { MediaSessionBridge.togglePlayPause(context) },
                                    onNext = { MediaSessionBridge.skipNext(context) },
                                    onPrevious = { MediaSessionBridge.skipPrevious(context) },
                                    onOpenMediaAccess = { discoveryManager.openNotificationListenerSettings() }
                                )
                            }
                        }

                        if (preferences.showQuickNotesCard) {
                            item(key = "quick_notes") {
                                QuickNotesHomeCard(
                                    latestNote = notes.firstOrNull(),
                                    noteCount = notes.size,
                                    preferences = preferences,
                                    onClick = onOpenNotes
                                )
                            }
                        }
                    } else {
                        item(key = "page_header_$page") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp, bottom = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "WORKSPACE 0${page + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!preferences.stealthModeEnabled) {
                                    StatusPill(
                                        label = "3-Tap Vault",
                                        icon = Icons.Rounded.Lock,
                                        accent = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        }
                    }

                    // Real hosted Android AppWidgets on this page
                    pageWidgets.forEach { placement ->
                        item(key = "widget_${placement.appWidgetId}") {
                            HostedAppWidgetCard(
                                placement = placement,
                                preferences = preferences,
                                widgetHostController = widgetHostController,
                                onResize = { newX, newY -> onResizeWidget(placement, newX, newY) },
                                onReconfigure = { onReconfigureWidget(placement) },
                                onRemove = { onRemoveWidget(placement.appWidgetId) }
                            )
                        }
                    }

                    // Persistent App Shortcuts Grid
                    if (pageApps.isNotEmpty()) {
                        item(key = "apps_grid_$page") {
                            HomeAppGrid(
                                items = pageApps,
                                columns = preferences.gridColumns,
                                iconSizeDp = preferences.iconSizeDp.dp,
                                showLabels = preferences.showIconLabels,
                                stealthModeEnabled = preferences.stealthModeEnabled,
                                pageCount = pageCount,
                                currentPage = page,
                                selectedForSwap = selectedForSwap,
                                discoveryManager = discoveryManager,
                                onAppClick = { item ->
                                    val pending = selectedForSwap
                                    if (pending != null) {
                                        if (pending.id != item.id) {
                                            onSwapHomeItems(pending, item)
                                        }
                                        selectedForSwap = null
                                    } else {
                                        onLaunchApp(item.packageName, item.activityName, item.label)
                                    }
                                },
                                onStartSwap = { selectedForSwap = it },
                                onMoveToPage = onMoveHomeItemPage,
                                onHide = onHideHomeItem,
                                onRemove = { onRemoveHomeItem(it.id) }
                            )
                        }
                    }

                    // Extra clean negative space specifically inviting the secret 3-tap gesture
                    item(key = "gesture_zone_$page") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(if (page == 0) 96.dp else 220.dp)
                                .pointerInput(preferences.threeTapEnabled, preferences.threeTapIntervalMs) {
                                    detectTapGestures(
                                        onTap = { offset -> handleEmptyAreaTap(offset) },
                                        onLongPress = { showLauncherMenu = true }
                                    )
                                }
                                .testTag("home_empty_gesture_zone_$page"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (page > 0 && pageApps.isEmpty() && pageWidgets.isEmpty()) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        Icons.Rounded.Widgets,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                        modifier = Modifier.size(30.dp)
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = "Add apps from Drawer or widgets from Widget Manager",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Page dots indicator
            if (pageCount > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(pageCount) { index ->
                        val active = pagerState.currentPage == index
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .height(5.dp)
                                .width(if (active) 20.dp else 6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                )
                        )
                    }
                }
            }

            // Favorite App Dock + Drawer Button
            if (preferences.dockEnabled) {
                VaultSurfaceCard(
                    style = preferences.widgetCardStyle,
                    alpha = (preferences.widgetTransparency + 0.08f).coerceAtMost(0.95f),
                    cornerRadius = 26.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        dockItems.forEach { item ->
                            var dockMenuOpen by remember(item.id) { mutableStateOf(false) }
                            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                LauncherAppTile(
                                    packageName = item.packageName,
                                    activityName = item.activityName,
                                    label = item.label,
                                    iconSizeDp = (preferences.iconSizeDp - 4).coerceIn(40, 56).dp,
                                    showLabel = preferences.dockShowLabels,
                                    discoveryManager = discoveryManager,
                                    onClick = {
                                        onLaunchApp(item.packageName, item.activityName, item.label)
                                    },
                                    onLongClick = { dockMenuOpen = true }
                                )
                                DropdownMenu(
                                    expanded = dockMenuOpen,
                                    onDismissRequest = { dockMenuOpen = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Open ${item.label}") },
                                        onClick = {
                                            dockMenuOpen = false
                                            onLaunchApp(item.packageName, item.activityName, item.label)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("App Info") },
                                        onClick = {
                                            dockMenuOpen = false
                                            discoveryManager.openAppDetails(item.packageName)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (preferences.stealthModeEnabled) "Hide App" else "Hide in Vault") },
                                        onClick = {
                                            dockMenuOpen = false
                                            onHideHomeItem(item)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Remove from Dock") },
                                        onClick = {
                                            dockMenuOpen = false
                                            onRemoveHomeItem(item.id)
                                        }
                                    )
                                }
                            }
                        }

                        // Dedicated App Drawer trigger in the dock
                        Surface(
                            onClick = onOpenDrawer,
                            modifier = Modifier
                                .size(50.dp)
                                .testTag("dock_drawer_button"),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.Apps,
                                    contentDescription = "Open App Drawer",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Visual feedback ripple when three-tap stealth vault gesture succeeds
        if (showVaultRecognizedPulse) {
            val accent = MaterialTheme.colorScheme.primary
            Canvas(modifier = Modifier.fillMaxSize()) {
                val p = rippleProgress.value
                drawCircle(
                    color = accent.copy(alpha = (1f - p) * 0.45f),
                    radius = 24f + p * 180f,
                    center = lastTapOffset,
                    style = Stroke(width = 4f)
                )
                drawCircle(
                    color = accent.copy(alpha = (1f - p) * 0.18f),
                    radius = 12f + p * 110f,
                    center = lastTapOffset
                )
            }
        }
        // Long-press empty home-screen launcher options dialog
        if (showLauncherMenu) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showLauncherMenu = false },
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                title = { Text("Home Options", style = MaterialTheme.typography.titleLarge) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        VaultSurfaceCard(
                            alpha = 0.9f,
                            onClick = {
                                showLauncherMenu = false
                                onOpenWidgets()
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Widgets, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(12.dp))
                                Text("Add & Manage Widgets", style = MaterialTheme.typography.titleMedium)
                            }
                        }
                        VaultSurfaceCard(
                            alpha = 0.9f,
                            onClick = {
                                showLauncherMenu = false
                                onOpenSettings()
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(12.dp))
                                Text("Wallpaper & Home Settings", style = MaterialTheme.typography.titleMedium)
                            }
                        }
                        VaultSurfaceCard(
                            alpha = 0.9f,
                            onClick = {
                                showLauncherMenu = false
                                onOpenDrawer()
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Apps, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(12.dp))
                                Text("Open App Drawer", style = MaterialTheme.typography.titleMedium)
                            }
                        }
                        if (!isDefaultLauncher) {
                            VaultSurfaceCard(
                                alpha = 0.9f,
                                onClick = {
                                    showLauncherMenu = false
                                    onRequestSetDefaultLauncher()
                                }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Home, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(12.dp))
                                    Text("Set as Default Launcher", style = MaterialTheme.typography.titleMedium)
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = { showLauncherMenu = false }) {
                        Text("Close")
                    }
                }
            )
        }
    }
}

@Composable
private fun WallpaperBackdrop(preferences: LauncherPreferences) {
    when (preferences.wallpaperPreset) {
        WallpaperPreset.OBSIDIAN -> Image(
            painter = painterResource(R.drawable.img_wallpaper_obsidian),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        WallpaperPreset.GRAPHITE -> Image(
            painter = painterResource(R.drawable.img_wallpaper_graphite),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        WallpaperPreset.AURORA -> Image(
            painter = painterResource(R.drawable.img_wallpaper_aurora),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        WallpaperPreset.PURE_BLACK -> Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        )
        WallpaperPreset.CUSTOM -> {
            val uriString = preferences.customWallpaperUri
            if (!uriString.isNullOrBlank()) {
                AsyncImage(
                    model = Uri.parse(uriString),
                    contentDescription = "Custom wallpaper",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Image(
                    painter = painterResource(R.drawable.img_wallpaper_obsidian),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
        }
    }
}

@Composable
private fun HeroClockAndTelemetry(
    timeMillis: Long,
    use24Hour: Boolean,
    stealthModeEnabled: Boolean,
    batteryState: BatteryState,
    onOpenCalendar: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenWidgets: () -> Unit,
    onOpenNotes: () -> Unit,
    onSecretTripleTapHint: () -> Unit
) {
    val timePattern = if (use24Hour) "HH:mm" else "h:mm"
    val timeFormatted = remember(timeMillis, use24Hour) {
        SimpleDateFormat(timePattern, Locale.getDefault()).format(Date(timeMillis))
    }
    val amPm = remember(timeMillis, use24Hour) {
        if (use24Hour) "" else SimpleDateFormat("a", Locale.getDefault()).format(Date(timeMillis))
    }
    val dateFormatted = remember(timeMillis) {
        SimpleDateFormat("EEEE · d MMMM", Locale.getDefault()).format(Date(timeMillis))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = timeFormatted,
                        style = MaterialTheme.typography.displayLarge.copy(fontSize = 68.sp),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.testTag("home_clock_text")
                    )
                    if (amPm.isNotBlank()) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = amPm,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                    }
                }
                Text(
                    text = dateFormatted,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onOpenCalendar() }
                        .padding(vertical = 2.dp)
                        .testTag("home_date_text")
                )
            }

            // Compact top-right utility action icons (48dp touch targets)
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onOpenNotes,
                    modifier = Modifier.testTag("home_notes_button")
                ) {
                    Icon(
                        Icons.Rounded.EditNote,
                        contentDescription = "Quick Notes",
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(
                    onClick = onOpenWidgets,
                    modifier = Modifier.testTag("home_widgets_button")
                ) {
                    Icon(
                        Icons.Rounded.Widgets,
                        contentDescription = "Widget Manager",
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(21.dp)
                    )
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("home_settings_button")
                ) {
                    Icon(
                        Icons.Rounded.Settings,
                        contentDescription = "Settings",
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val batteryLabel = if (batteryState.percentage >= 0) {
                "${batteryState.percentage}% · ${batteryState.statusLabel}"
            } else {
                "Battery Ready"
            }
            StatusPill(
                label = batteryLabel,
                icon = if (batteryState.isCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                accent = if (batteryState.isCharging) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary,
                modifier = Modifier.testTag("home_battery_pill")
            )
            if (!stealthModeEnabled) {
                StatusPill(
                    label = "Vault Shielded",
                    icon = Icons.Rounded.Lock,
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { onSecretTripleTapHint() }
                )
            }
        }
    }
}

@Composable
private fun CalendarInfoCard(
    timeMillis: Long,
    preferences: LauncherPreferences,
    onClick: () -> Unit
) {
    val cal = remember(timeMillis) { Calendar.getInstance().apply { this.timeInMillis = timeMillis } }
    val dayNumber = cal.get(Calendar.DAY_OF_MONTH).toString()
    val monthYear = remember(timeMillis) {
        SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date(timeMillis)).uppercase()
    }
    val weekday = remember(timeMillis) {
        SimpleDateFormat("EEEE", Locale.getDefault()).format(Date(timeMillis))
    }
    val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)

    VaultSurfaceCard(
        style = preferences.widgetCardStyle,
        alpha = preferences.widgetTransparency,
        cornerRadius = 20.dp,
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_calendar_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = dayNumber,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = monthYear,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "$weekday · Day $dayOfYear of year",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Icon(
                Icons.Rounded.CalendarMonth,
                contentDescription = "Open Calendar",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun MusicControlCard(
    mediaState: MediaSessionState,
    preferences: LauncherPreferences,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onOpenMediaAccess: () -> Unit
) {
    VaultSurfaceCard(
        style = preferences.widgetCardStyle,
        alpha = preferences.widgetTransparency,
        cornerRadius = 20.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_music_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center
            ) {
                val art = mediaState.albumArt
                if (art != null) {
                    Image(
                        bitmap = art.asImageBitmap(),
                        contentDescription = "Album artwork",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(
                        if (mediaState.isPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        mediaState.hasActiveSession -> mediaState.title
                        mediaState.isAccessGranted -> "Ready for Playback"
                        else -> "Media Controls"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = when {
                        mediaState.hasActiveSession && mediaState.artist.isNotBlank() -> mediaState.artist
                        mediaState.isAccessGranted -> "No active media session"
                        else -> "Tap here to enable metadata access"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (!mediaState.isAccessGranted) {
                        Modifier.clickable { onOpenMediaAccess() }
                    } else {
                        Modifier
                    }
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPrevious, modifier = Modifier.testTag("music_prev_button")) {
                    Icon(
                        Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous track",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(onClick = onPlayPause, modifier = Modifier.testTag("music_play_pause_button")) {
                    Icon(
                        if (mediaState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (mediaState.isPlaying) "Pause" else "Play",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                }
                IconButton(onClick = onNext, modifier = Modifier.testTag("music_next_button")) {
                    Icon(
                        Icons.Rounded.SkipNext,
                        contentDescription = "Next track",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickNotesHomeCard(
    latestNote: NoteEntity?,
    noteCount: Int,
    preferences: LauncherPreferences,
    onClick: () -> Unit
) {
    VaultSurfaceCard(
        style = preferences.widgetCardStyle,
        alpha = preferences.widgetTransparency,
        cornerRadius = 20.dp,
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_notes_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (latestNote?.isPinned == true) Icons.Rounded.PushPin else Icons.Rounded.EditNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = latestNote?.title ?: "Quick Notes",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = latestNote?.content?.ifBlank { "Tap to edit note" }
                        ?: "Tap to capture encrypted-local thoughts",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            StatusPill(
                label = "$noteCount",
                accent = MaterialTheme.colorScheme.secondary
            )
        }
    }
}

@Composable
private fun HomeAppGrid(
    items: List<HomeItemEntity>,
    columns: Int,
    iconSizeDp: androidx.compose.ui.unit.Dp,
    showLabels: Boolean,
    stealthModeEnabled: Boolean,
    pageCount: Int,
    currentPage: Int,
    selectedForSwap: HomeItemEntity?,
    discoveryManager: AppDiscoveryManager,
    onAppClick: (HomeItemEntity) -> Unit,
    onStartSwap: (HomeItemEntity) -> Unit,
    onMoveToPage: (HomeItemEntity, Int) -> Unit,
    onHide: (HomeItemEntity) -> Unit,
    onRemove: (HomeItemEntity) -> Unit
) {
    val safeCols = columns.coerceIn(3, 6)
    val rows = items.chunked(safeCols)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                rowItems.forEach { item ->
                    var menuExpanded by remember(item.id) { mutableStateOf(false) }
                    val shortcuts = remember(item.packageName, menuExpanded) {
                        if (menuExpanded) discoveryManager.getAppShortcuts(item.packageName) else emptyList()
                    }
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        LauncherAppTile(
                            packageName = item.packageName,
                            activityName = item.activityName,
                            label = item.label,
                            iconSizeDp = iconSizeDp,
                            showLabel = showLabels,
                            discoveryManager = discoveryManager,
                            isHighlighted = selectedForSwap?.id == item.id,
                            onClick = { onAppClick(item) },
                            onLongClick = { menuExpanded = true }
                        )
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            shortcuts.forEach { shortcut ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            shortcut.shortLabel?.toString() ?: shortcut.longLabel?.toString() ?: "Shortcut"
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        discoveryManager.launchShortcut(shortcut)
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Open") },
                                onClick = {
                                    menuExpanded = false
                                    onAppClick(item)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Move / Swap Position") },
                                onClick = {
                                    menuExpanded = false
                                    onStartSwap(item)
                                }
                            )
                            if (pageCount > 1) {
                                val nextPage = (currentPage + 1) % pageCount
                                DropdownMenuItem(
                                    text = { Text("Send to Page ${nextPage + 1}") },
                                    onClick = {
                                        menuExpanded = false
                                        onMoveToPage(item, nextPage)
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("App Info") },
                                onClick = {
                                    menuExpanded = false
                                    discoveryManager.openAppDetails(item.packageName)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (stealthModeEnabled) "Hide App" else "Hide in Vault") },
                                onClick = {
                                    menuExpanded = false
                                    onHide(item)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Remove Shortcut") },
                                onClick = {
                                    menuExpanded = false
                                    onRemove(item)
                                }
                            )
                        }
                    }
                }
                repeat(safeCols - rowItems.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun HostedAppWidgetCard(
    placement: WidgetPlacementEntity,
    preferences: LauncherPreferences,
    widgetHostController: WidgetHostController,
    onResize: (Int, Int) -> Unit,
    onReconfigure: () -> Unit,
    onRemove: () -> Unit
) {
    val context = LocalContext.current
    var menuExpanded by remember { mutableStateOf(false) }
    val widgetResult = remember(placement.appWidgetId, placement.spanX, placement.spanY) {
        widgetHostController.createHostView(context, placement)
    }
    val targetHeight = (placement.spanY.coerceIn(1, 4) * 84).dp

    VaultSurfaceCard(
        style = preferences.widgetCardStyle,
        alpha = preferences.widgetTransparency,
        cornerRadius = 20.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hosted_widget_${placement.appWidgetId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = placement.label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.alpha(0.75f)
            )
            Box {
                Text(
                    text = "Manage",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { menuExpanded = true }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Taller (+1 Row)") },
                        onClick = {
                            menuExpanded = false
                            onResize(placement.spanX, (placement.spanY + 1).coerceAtMost(4))
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Shorter (-1 Row)") },
                        onClick = {
                            menuExpanded = false
                            onResize(placement.spanX, (placement.spanY - 1).coerceAtLeast(1))
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Configure Widget") },
                        onClick = {
                            menuExpanded = false
                            onReconfigure()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Remove Widget") },
                        onClick = {
                            menuExpanded = false
                            onRemove()
                        }
                    )
                }
            }
        }

        val hostView: AppWidgetHostView? = widgetResult.getOrNull()
        if (hostView != null) {
            AndroidView(
                factory = { hostView },
                update = { view ->
                    widgetHostController.updateSizeOptions(view, placement.spanX, placement.spanY)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(targetHeight)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(80.dp)
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = widgetResult.exceptionOrNull()?.message ?: "Widget failed to load.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

private fun vibratePulse(context: Context) {
    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(VibratorManager::class.java)
            vm?.defaultVibrator?.vibrate(VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(40)
            }
        }
    }
}
