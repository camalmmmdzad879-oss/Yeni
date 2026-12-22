package com.example.feature.launcher

import android.app.role.RoleManager
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.content.pm.ShortcutInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.CalendarContract
import android.provider.Settings
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.core.common.IconPackInfo
import com.example.core.common.InstalledApp

/**
 * Discovers launchable apps, icon packs, default launcher state, and dispatches
 * Android-compliant launch and system intents without QUERY_ALL_PACKAGES.
 */
class AppDiscoveryManager(private val context: Context) {

    private val appContext = context.applicationContext
    private val pm: PackageManager = appContext.packageManager
    private val iconCache = LruCache<String, ImageBitmap>(160)

    fun discoverLaunchableApps(): Result<List<InstalledApp>> = runCatching {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos: List<ResolveInfo> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }

        resolveInfos
            .mapNotNull { info ->
                val activityInfo = info.activityInfo ?: return@mapNotNull null
                val pkg = activityInfo.packageName ?: return@mapNotNull null
                if (pkg == appContext.packageName) return@mapNotNull null
                val label = runCatching { info.loadLabel(pm).toString() }
                    .getOrDefault(pkg)
                    .ifBlank { pkg }
                val launchIntent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                    component = ComponentName(pkg, activityInfo.name)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
                }
                val isSystem = (activityInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                InstalledApp(
                    packageName = pkg,
                    activityName = activityInfo.name,
                    label = label,
                    icon = null,
                    launchIntent = launchIntent,
                    isSystemApp = isSystem
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    fun loadAppIcon(packageName: String, activityName: String, targetSizePx: Int = 128): ImageBitmap? {
        val key = "$packageName/$activityName"
        iconCache.get(key)?.let { return it }
        return runCatching {
            val drawable: Drawable = runCatching {
                pm.getActivityIcon(ComponentName(packageName, activityName))
            }.getOrElse {
                pm.getApplicationIcon(packageName)
            }
            val bitmap = drawableToBitmap(drawable, targetSizePx).asImageBitmap()
            iconCache.put(key, bitmap)
            bitmap
        }.getOrNull()
    }

    fun clearIconCache() {
        iconCache.evictAll()
    }

    fun discoverIconPacks(): List<IconPackInfo> {
        val actions = listOf("org.adw.launcher.THEMES", "com.novalauncher.THEME")
        val found = linkedMapOf<String, IconPackInfo>()
        actions.forEach { action ->
            val intent = Intent(action)
            val list = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    pm.queryIntentActivities(intent, 0)
                }
            }.getOrDefault(emptyList())
            list.forEach { ri ->
                val pkg = ri.activityInfo?.packageName ?: return@forEach
                if (pkg !in found) {
                    val label = runCatching { ri.loadLabel(pm).toString() }.getOrDefault(pkg)
                    found[pkg] = IconPackInfo(pkg, label)
                }
            }
        }
        return found.values.sortedBy { it.label.lowercase() }
    }

    fun isDefaultLauncher(): Boolean {
        return runCatching {
            val intent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_HOME) }
            val resolveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.resolveActivity(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            }
            resolveInfo?.activityInfo?.packageName == appContext.packageName
        }.getOrDefault(false)
    }

    fun launchApp(packageName: String, activityName: String): Result<Unit> = runCatching {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            component = ComponentName(packageName, activityName)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
        }
        val fallback = pm.getLaunchIntentForPackage(packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
        }
        val target = intent.takeIf { it.resolveActivity(pm) != null } ?: fallback
            ?: throw IllegalStateException("App cannot be launched on this device.")
        appContext.startActivity(target)
    }

    fun openDefaultHomeSettings(): Result<Unit> = runCatching {
        val homeSettings = Intent(Settings.ACTION_HOME_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val fallback = Intent(Settings.ACTION_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        appContext.startActivity(if (homeSettings.resolveActivity(pm) != null) homeSettings else fallback)
    }

    fun openAppDetails(packageName: String): Result<Unit> = runCatching {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        appContext.startActivity(intent)
    }

    fun openCalendar(epochMillis: Long = System.currentTimeMillis()): Result<Unit> = runCatching {
        val builder = CalendarContract.CONTENT_URI.buildUpon().appendPath("time")
        ContentUris.appendId(builder, epochMillis)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            data = builder.build()
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        appContext.startActivity(intent)
    }

    fun openNotificationListenerSettings(): Result<Unit> = runCatching {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        appContext.startActivity(intent)
    }

    fun createRequestDefaultLauncherIntent(): Intent {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = appContext.getSystemService(RoleManager::class.java)
            if (roleManager != null &&
                roleManager.isRoleAvailable(RoleManager.ROLE_HOME) &&
                !roleManager.isRoleHeld(RoleManager.ROLE_HOME)
            ) {
                return roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME)
            }
        }
        val homeSettings = Intent(Settings.ACTION_HOME_SETTINGS)
        return if (homeSettings.resolveActivity(pm) != null) {
            homeSettings
        } else {
            Intent(Settings.ACTION_SETTINGS)
        }
    }

    fun uninstallApp(packageName: String): Result<Unit> = runCatching {
        val intent = Intent(Intent.ACTION_DELETE).apply {
            data = Uri.fromParts("package", packageName, null)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        appContext.startActivity(intent)
    }

    fun getAppShortcuts(packageName: String): List<ShortcutInfo> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return emptyList()
        return runCatching {
            val launcherApps = appContext.getSystemService(LauncherApps::class.java) ?: return emptyList()
            if (!launcherApps.hasShortcutHostPermission()) return emptyList()
            val query = LauncherApps.ShortcutQuery().apply {
                setPackage(packageName)
                setQueryFlags(
                    LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
                )
            }
            launcherApps.getShortcuts(query, Process.myUserHandle()).orEmpty().take(4)
        }.getOrDefault(emptyList())
    }

    fun launchShortcut(shortcut: ShortcutInfo): Result<Unit> = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
            val launcherApps = appContext.getSystemService(LauncherApps::class.java)
                ?: throw IllegalStateException("LauncherApps unavailable")
            launcherApps.startShortcut(shortcut.`package`, shortcut.id, null, null, Process.myUserHandle())
        }
    }

    fun isLauncherIconVisible(): Boolean {
        return runCatching {
            val alias = ComponentName(appContext.packageName, "${appContext.packageName}.LauncherIconAlias")
            val state = pm.getComponentEnabledSetting(alias)
            state != PackageManager.COMPONENT_ENABLED_STATE_DISABLED &&
                state != PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER
        }.getOrDefault(true)
    }

    fun setLauncherIconVisible(visible: Boolean): Result<Unit> = runCatching {
        val alias = ComponentName(appContext.packageName, "${appContext.packageName}.LauncherIconAlias")
        val newState = if (visible) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
        pm.setComponentEnabledSetting(alias, newState, PackageManager.DONT_KILL_APP)
    }

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return drawable.bitmap
        }
        val w = if (drawable.intrinsicWidth > 0) drawable.intrinsicWidth.coerceAtMost(sizePx) else sizePx
        val h = if (drawable.intrinsicHeight > 0) drawable.intrinsicHeight.coerceAtMost(sizePx) else sizePx
        val bitmap = Bitmap.createBitmap(w.coerceAtLeast(1), h.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }
}
