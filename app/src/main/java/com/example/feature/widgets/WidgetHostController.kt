package com.example.feature.widgets

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import com.example.core.database.WidgetPlacementEntity

data class DiscoveredWidgetProvider(
    val info: AppWidgetProviderInfo,
    val providerPackage: String,
    val providerClass: String,
    val label: String,
    val appLabel: String,
    val minWidthDp: Int,
    val minHeightDp: Int,
    val defaultSpanX: Int,
    val defaultSpanY: Int,
    val hasConfiguration: Boolean,
    val isResizable: Boolean
)

/**
 * Manages real Android AppWidgetHost & AppWidgetManager lifecycle, provider discovery,
 * binding consent intents, configuration activities, view creation, resizing, and cleanup.
 */
class WidgetHostController(private val context: Context) {

    private val appContext = context.applicationContext
    val appWidgetManager: AppWidgetManager? = runCatching {
        AppWidgetManager.getInstance(appContext)
    }.getOrNull()

    val appWidgetHost: AppWidgetHost = AppWidgetHost(appContext, APPWIDGET_HOST_ID)
    private var listening = false

    fun startListening() {
        if (!listening) {
            runCatching {
                appWidgetHost.startListening()
                listening = true
            }
        }
    }

    fun stopListening() {
        if (listening) {
            runCatching {
                appWidgetHost.stopListening()
            }
            listening = false
        }
    }

    fun discoverProviders(): List<DiscoveredWidgetProvider> {
        val manager = appWidgetManager ?: return emptyList()
        val pm = appContext.packageManager
        return runCatching {
            manager.installedProviders.mapNotNull { info ->
                val provider = info.provider ?: return@mapNotNull null
                val label = runCatching {
                    info.loadLabel(pm).ifBlank { provider.shortClassName }
                }.getOrDefault(provider.shortClassName)
                val appLabel = runCatching {
                    val appInfo = pm.getApplicationInfo(provider.packageName, 0)
                    pm.getApplicationLabel(appInfo).toString()
                }.getOrDefault(provider.packageName)

                val minWDp = info.minWidth.coerceAtLeast(40)
                val minHDp = info.minHeight.coerceAtLeast(40)
                val spanX = ((minWDp + 30) / 70).coerceIn(1, 4)
                val spanY = ((minHDp + 30) / 70).coerceIn(1, 4)

                DiscoveredWidgetProvider(
                    info = info,
                    providerPackage = provider.packageName,
                    providerClass = provider.className,
                    label = label,
                    appLabel = appLabel,
                    minWidthDp = minWDp,
                    minHeightDp = minHDp,
                    defaultSpanX = spanX,
                    defaultSpanY = spanY,
                    hasConfiguration = info.configure != null,
                    isResizable = info.resizeMode != AppWidgetProviderInfo.RESIZE_NONE
                )
            }.sortedWith(compareBy({ it.appLabel.lowercase() }, { it.label.lowercase() }))
        }.getOrDefault(emptyList())
    }

    fun allocateWidgetId(): Result<Int> = runCatching {
        appWidgetHost.allocateAppWidgetId()
    }

    fun deleteWidgetId(appWidgetId: Int) {
        runCatching {
            appWidgetHost.deleteAppWidgetId(appWidgetId)
        }
    }

    fun getProviderInfo(appWidgetId: Int): AppWidgetProviderInfo? {
        return runCatching { appWidgetManager?.getAppWidgetInfo(appWidgetId) }.getOrNull()
    }

    fun tryBindWidget(appWidgetId: Int, provider: ComponentName): Boolean {
        val manager = appWidgetManager ?: return false
        return runCatching {
            manager.bindAppWidgetIdIfAllowed(appWidgetId, provider)
        }.getOrDefault(false)
    }

    fun createBindIntent(appWidgetId: Int, provider: ComponentName): Intent {
        return Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider)
        }
    }

    fun createConfigureIntent(appWidgetId: Int, info: AppWidgetProviderInfo): Intent? {
        val configureComponent = info.configure ?: return null
        return Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).apply {
            component = configureComponent
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        }
    }

    fun createHostView(
        viewContext: Context,
        placement: WidgetPlacementEntity
    ): Result<AppWidgetHostView> = runCatching {
        val manager = appWidgetManager ?: throw IllegalStateException("AppWidgetManager unavailable.")
        val info = manager.getAppWidgetInfo(placement.appWidgetId)
            ?: throw IllegalStateException("Widget provider is no longer installed.")
        val hostView = appWidgetHost.createView(viewContext, placement.appWidgetId, info)
            ?: throw IllegalStateException("Could not inflate widget view.")
        hostView.setAppWidget(placement.appWidgetId, info)
        updateSizeOptions(hostView, placement.spanX, placement.spanY)
        hostView
    }

    fun updateSizeOptions(hostView: AppWidgetHostView, spanX: Int, spanY: Int) {
        runCatching {
            val widthDp = (spanX.coerceIn(1, 4) * 86).coerceAtLeast(80)
            val heightDp = (spanY.coerceIn(1, 4) * 76).coerceAtLeast(64)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                hostView.updateAppWidgetSize(
                    Bundle(),
                    listOf(android.util.SizeF(widthDp.toFloat(), heightDp.toFloat()))
                )
            } else {
                @Suppress("DEPRECATION")
                hostView.updateAppWidgetSize(Bundle(), widthDp, heightDp, widthDp, heightDp)
            }
        }
    }

    companion object {
        const val APPWIDGET_HOST_ID = 0x5641554C // "VAUL"
    }
}
