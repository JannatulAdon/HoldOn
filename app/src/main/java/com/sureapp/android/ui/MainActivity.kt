package com.sureapp.android.ui

import android.Manifest
import android.app.AlarmManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sureapp.android.BuildConfig
import com.sureapp.android.data.SureRepository
import com.sureapp.android.service.ServiceBridge
import com.sureapp.android.service.SureAccessibilityService
import com.sureapp.android.ui.screens.CategoriesScreen
import com.sureapp.android.ui.screens.DashboardScreen
import com.sureapp.android.ui.screens.HistoryScreen
import com.sureapp.android.ui.screens.SettingsScreen
import com.sureapp.android.ui.theme.SureTheme
import kotlinx.coroutines.launch

private enum class MainTab(val label: String) {
    DASHBOARD("Dashboard"),
    CATEGORIES("Categories"),
    HISTORY("History"),
    SETTINGS("Settings"),
}

class MainActivity : ComponentActivity() {

    private lateinit var repository: SureRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        repository = SureRepository.getInstance(applicationContext)
        handleDebugIntent(intent)

        setContent {
            val darkTheme = isSystemInDarkTheme()
            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT,
                        )
                    },
                    navigationBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT,
                        )
                    },
                )
                onDispose {}
            }

            SureTheme(darkTheme = darkTheme) {
                var selectedTab by rememberSaveable { mutableStateOf(MainTab.DASHBOARD) }
                var isAccessibilityEnabled by remember {
                    mutableStateOf(checkAccessibilityEnabled(this))
                }
                var hasNotificationPermission by remember {
                    mutableStateOf(checkNotificationPermission(this))
                }
                var canExactAlarms by remember {
                    mutableStateOf(checkExactAlarms(this))
                }
                var isIgnoringBatteryOptimizations by remember {
                    mutableStateOf(checkIgnoringBatteryOptimizations(this))
                }

                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            isAccessibilityEnabled = checkAccessibilityEnabled(this@MainActivity)
                            hasNotificationPermission = checkNotificationPermission(this@MainActivity)
                            canExactAlarms = checkExactAlarms(this@MainActivity)
                            isIgnoringBatteryOptimizations =
                                checkIgnoringBatteryOptimizations(this@MainActivity)
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                val notificationLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) { granted ->
                    hasNotificationPermission = granted || checkNotificationPermission(this)
                }

                val categories by repository.categories.collectAsState()
                val settings by repository.settings.collectAsState()
                val history by repository.history.collectAsState()
                val isServiceConnected by ServiceBridge.isServiceConnected.collectAsState()
                val activeSession by ServiceBridge.activeSession.collectAsState()
                val remainingSeconds by ServiceBridge.remainingSeconds.collectAsState()

                val snackbarHostState = remember { SnackbarHostState() }
                val uiScope = rememberCoroutineScope()

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = MaterialTheme.colorScheme.background,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            NavigationBarItem(
                                selected = selectedTab == MainTab.DASHBOARD,
                                onClick = { selectedTab = MainTab.DASHBOARD },
                                icon = { Icon(Icons.Rounded.Home, contentDescription = null) },
                                label = { Text(MainTab.DASHBOARD.label) },
                            )
                            NavigationBarItem(
                                selected = selectedTab == MainTab.CATEGORIES,
                                onClick = { selectedTab = MainTab.CATEGORIES },
                                icon = { Icon(Icons.Rounded.Category, contentDescription = null) },
                                label = { Text(MainTab.CATEGORIES.label) },
                            )
                            NavigationBarItem(
                                selected = selectedTab == MainTab.HISTORY,
                                onClick = { selectedTab = MainTab.HISTORY },
                                icon = { Icon(Icons.Rounded.History, contentDescription = null) },
                                label = { Text(MainTab.HISTORY.label) },
                            )
                            NavigationBarItem(
                                selected = selectedTab == MainTab.SETTINGS,
                                onClick = { selectedTab = MainTab.SETTINGS },
                                icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                                label = { Text(MainTab.SETTINGS.label) },
                            )
                        }
                    },
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    ) {
                        when (selectedTab) {
                            MainTab.DASHBOARD -> DashboardScreen(
                                isAccessibilityEnabled = isAccessibilityEnabled,
                                isServiceConnected = isServiceConnected,
                                hasNotificationPermission = hasNotificationPermission,
                                canScheduleExactAlarms = canExactAlarms,
                                isIgnoringBatteryOptimizations = isIgnoringBatteryOptimizations,
                                activeSession = activeSession,
                                remainingSeconds = remainingSeconds,
                                settings = settings,
                                history = history,
                                onRequestNotificationPermission = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                },
                                onTestGate = {
                                    if (!ServiceBridge.triggerTestGate()) {
                                        uiScope.launch {
                                            snackbarHostState.showSnackbar("Enable HoldOn Accessibility Service first.")
                                        }
                                    }
                                },
                                onEndAndLockNow = { ServiceBridge.endAndLockNow() },
                                onPauseConfirmed = { minutes ->
                                    val clamped = minutes.coerceIn(1, SureRepository.MAX_PAUSE_MINUTES)
                                    repository.pauseForMinutes(clamped)
                                    ServiceBridge.onPaused()
                                    uiScope.launch {
                                        snackbarHostState.showSnackbar("HoldOn paused for ${clamped}m.")
                                    }
                                },
                                onResumeProtection = {
                                    repository.clearPause()
                                    uiScope.launch {
                                        snackbarHostState.showSnackbar("HoldOn protection resumed.")
                                    }
                                },
                                onViewAllHistory = { selectedTab = MainTab.HISTORY },
                            )

                            MainTab.CATEGORIES -> CategoriesScreen(
                                categories = categories,
                                activeSessionCategoryId = activeSession?.categoryId,
                                onSaveCategory = { repository.upsertCategory(it) },
                                onDeleteCategory = { repository.deleteCategory(it) },
                                onResetDefaults = { repository.resetDefaultCategories() },
                            )

                            MainTab.HISTORY -> HistoryScreen(
                                history = history,
                                onClearHistory = { repository.clearHistory() },
                            )

                            MainTab.SETTINGS -> SettingsScreen(
                                settings = settings,
                                canScheduleExactAlarms = canExactAlarms,
                                isIgnoringBatteryOptimizations = isIgnoringBatteryOptimizations,
                                hasNotificationPermission = hasNotificationPermission,
                                onRequestNotificationPermission = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                },
                                onUpdateSettings = { transform -> repository.updateSettings(transform) },
                                onResetSettings = {
                                    repository.resetDefaultSettings()
                                    uiScope.launch {
                                        snackbarHostState.showSnackbar("Settings restored to defaults.")
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDebugIntent(intent)
    }

    private fun handleDebugIntent(intent: Intent?) {
        if (!BuildConfig.DEBUG || intent == null) return
        val shortSecs = intent.getIntExtra(EXTRA_DEBUG_SHORT_SESSION, 0)
        if (shortSecs > 0) {
            intent.removeExtra(EXTRA_DEBUG_SHORT_SESSION)
            ServiceBridge.startDebugShortSession(shortSecs)
        }
    }

    private fun checkAccessibilityEnabled(context: Context): Boolean {
        val expected = ComponentName(context, SureAccessibilityService::class.java).flattenToString()
        val shortExpected = "${context.packageName}/.service.${SureAccessibilityService::class.java.simpleName}"
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false
        return enabled.split(':').any { entry ->
            entry.equals(expected, ignoreCase = true) ||
                entry.equals(shortExpected, ignoreCase = true)
        }
    }

    private fun checkNotificationPermission(context: Context): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
    }

    private fun checkExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return alarmManager.canScheduleExactAlarms()
    }

    private fun checkIgnoringBatteryOptimizations(context: Context): Boolean {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return powerManager.isIgnoringBatteryOptimizations(context.packageName)
    }

    companion object {
        const val EXTRA_DEBUG_SHORT_SESSION = "debug_short_session"
    }
}
