package com.example.feature.launcher

import android.content.Context
import com.example.core.common.PreferencesRepository
import com.example.core.database.AppUsageRepository
import com.example.core.database.HiddenAppRepository
import com.example.core.database.HomeLayoutRepository
import com.example.core.database.NoteRepository
import com.example.core.database.SecretVaultDatabase
import com.example.core.database.SecurityEventRepository
import com.example.core.database.WidgetRepository
import com.example.core.security.VaultSecurityManager
import com.example.feature.widgets.WidgetHostController

/**
 * Lightweight constructor-injection dependency container for SECRET VAULT.
 * Keeps Room, DataStore, Keystore, AppDiscovery, and AppWidgetHost singletons scoped cleanly.
 */
class LauncherContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: SecretVaultDatabase = SecretVaultDatabase.getInstance(appContext)
    val preferencesRepository: PreferencesRepository = PreferencesRepository(appContext)
    val hiddenAppRepository: HiddenAppRepository = HiddenAppRepository(database.hiddenAppDao())
    val homeLayoutRepository: HomeLayoutRepository =
        HomeLayoutRepository(database, database.homeItemDao())
    val widgetRepository: WidgetRepository = WidgetRepository(database.widgetPlacementDao())
    val noteRepository: NoteRepository = NoteRepository(database.noteDao())
    val securityEventRepository: SecurityEventRepository =
        SecurityEventRepository(database.securityEventDao())
    val appUsageRepository: AppUsageRepository = AppUsageRepository(database.appUsageDao())

    val securityManager: VaultSecurityManager = VaultSecurityManager(appContext)
    val appDiscoveryManager: AppDiscoveryManager = AppDiscoveryManager(appContext)
    val widgetHostController: WidgetHostController = WidgetHostController(appContext)
}
