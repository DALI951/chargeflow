package com.dali951.chargeflow

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryStd
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.dali951.chargeflow.data.battery.DesignCapacityResolver
import com.dali951.chargeflow.data.battery.DesignCapacityResult
import com.dali951.chargeflow.data.export.CsvExporter
import com.dali951.chargeflow.data.prefs.ThemeMode
import com.dali951.chargeflow.data.update.UpdateCheckResult
import com.dali951.chargeflow.data.update.UpdateInfo
import com.dali951.chargeflow.service.BatteryMonitorService
import com.dali951.chargeflow.service.ChargeFlowNotificationListener
import com.dali951.chargeflow.service.ChargingTriggerJobService
import com.dali951.chargeflow.ui.aod.ChargingActivity
import com.dali951.chargeflow.ui.components.AboutDialog
import com.dali951.chargeflow.ui.components.CfTopBar
import com.dali951.chargeflow.ui.components.DesignCapacityDialog
import com.dali951.chargeflow.ui.components.UpdateDialog
import com.dali951.chargeflow.ui.design.DesignScreen
import com.dali951.chargeflow.ui.details.BatteryCareGuideScreen
import com.dali951.chargeflow.ui.details.BatteryHealthInsightsScreen
import com.dali951.chargeflow.ui.details.BatteryLifeScreen
import com.dali951.chargeflow.ui.details.DetailsScreen
import com.dali951.chargeflow.ui.details.ExpandedChargingProfileScreen
import com.dali951.chargeflow.ui.details.ExpandedPowerByLevelScreen
import com.dali951.chargeflow.ui.details.LiveMetricDetailScreen
import com.dali951.chargeflow.ui.details.MetricDetailType
import com.dali951.chargeflow.ui.history.HistoryScreen
import com.dali951.chargeflow.ui.settings.SettingsScreen
import com.dali951.chargeflow.ui.theme.ChargeFlowTheme
import com.dali951.chargeflow.ui.theme.cfColors
import com.dali951.chargeflow.ui.usage.UsageScreen
import com.dali951.chargeflow.ui.widgets.WidgetsGalleryScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private object Routes {
    const val DETAILS = "details"
    const val DESIGN = "design"
    const val HISTORY = "history"
    const val USAGE = "usage"
    const val SETTINGS = "settings"
    const val WIDGETS = "widgets"
    const val METRIC_PREFIX = "metric/"
    const val HEALTH = "health"
    const val BATTERY_LIFE = "battery_life"
    const val POWER_BY_LEVEL = "power_by_level"
    const val CHARGING_PROFILE = "charging_profile"
    const val BATTERY_CARE = "battery_care"

    val mainTabs = setOf(DETAILS, DESIGN, HISTORY, USAGE, SETTINGS)
}

private data class NavTab(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
    val activeIcon: ImageVector,
)

class MainActivity : AppCompatActivity() {

    private val app by lazy { application as ChargeFlowApp }

    @SuppressLint("SourceLockedOrientationActivity")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (resources.configuration.smallestScreenWidthDp < 600) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }

        setContent {
            val prefs by app.prefsRepo.preferences.collectAsState()
            val systemDark = isSystemInDarkTheme()
            val isDark = when (prefs.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> systemDark
            }

            LaunchedEffect(isDark) {
                val style = if (isDark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            ChargeFlowTheme(themeMode = prefs.themeMode) {
                ChargeFlowRoot(app = app)
            }
        }
    }
}

@Composable
private fun ChargeFlowRoot(app: ChargeFlowApp) {
    val colors = MaterialTheme.cfColors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val prefs by app.prefsRepo.preferences.collectAsState()
    val snapshot by app.liveSnapshot.collectAsState()
    val isServiceRunning by app.isServiceRunning.collectAsState()
    val designCapacity by app.designCapacity.collectAsState()
    val estimatedCap by app.estimatedCapacityMah.collectAsState()
    val effectiveCap by app.effectiveCapacityMah.collectAsState()
    val healthPct by app.healthPercent.collectAsState()

    val dao = app.database.dao()
    val recentSamples by dao.observeRecentSamples(600).collectAsState(initial = emptyList())
    val activeSession by dao.observeActiveSession().collectAsState(initial = null)
    val completedSessions by dao.observeCompletedSessions(200).collectAsState(initial = emptyList())
    val chargeSessions by dao.observeRecentChargeSessions().collectAsState(initial = emptyList())
    val powerBuckets by dao.observeAllBuckets().collectAsState(initial = emptyList())
    val allTimeProfile by dao.observeAllTimeChargingProfile().collectAsState(initial = emptyList())
    val healthMeasurements by dao.observeHealthMeasurements().collectAsState(initial = emptyList())
    val aodNotifications by ChargeFlowNotificationListener.notifications.collectAsState()
    val mediaState by ChargeFlowNotificationListener.mediaState.collectAsState()

    var selectedProfileSessionId by remember { mutableStateOf<Long?>(null) }
    val sessionProfile by remember(selectedProfileSessionId) {
        val id = selectedProfileSessionId
        if (id != null) dao.observeSessionChargingProfile(id) else dao.observeAllTimeChargingProfile()
    }.collectAsState(initial = emptyList())

    var availableUpdate by remember { mutableStateOf<UpdateInfo?>(null) }
    var updateStatusSub by remember { mutableStateOf<String?>(null) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showDesignCapDialog by remember { mutableStateOf(false) }

    val autoDualCell = remember(snapshot.rawVoltageMv) {
        app.capacityResolver.isLikelyDualCell(DesignCapacityResolver.currentModel(), snapshot.rawVoltageMv)
    }
    val isDualCell = prefs.dualCellOverride ?: autoDualCell

    val notifPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (prefs.monitoringEnabled) BatteryMonitorService.start(context)
    }

    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val count = withContext(Dispatchers.IO) {
                val all = dao.getAllCompletedSessions()
                val csv = CsvExporter.buildSessionsCsv(all, isDualCell)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(csv.toByteArray(Charsets.UTF_8))
                }
                all.size
            }
            snackbarHostState.showSnackbar("Exported $count sessions to CSV")
        }
    }

    // Sync background service vs zero-notification mode ONLY after DataStore loads
    LaunchedEffect(Unit) {
        val loaded = app.prefsRepo.awaitPreferences()
        if (loaded.monitoringEnabled) {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            BatteryMonitorService.start(context)
        } else {
            // Stop any legacy persistent foreground service so there is no stuck notification
            BatteryMonitorService.stop(context)
            ChargingTriggerJobService.schedule(context)
        }
    }

    // Refresh live battery telemetry immediately whenever the app resumes
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scope.launch(Dispatchers.IO) {
                    app.telemetryRecorder.sampleAndRecord()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Record live samples, sessions, health, and widgets in-app whenever 24/7 service is off
    LaunchedEffect(isServiceRunning) {
        if (!isServiceRunning) {
            while (true) {
                withContext(Dispatchers.IO) {
                    app.telemetryRecorder.sampleAndRecord()
                }
                delay(1_000L)
            }
        }
    }

    fun runUpdateCheck(silent: Boolean) {
        scope.launch {
            if (!silent) updateStatusSub = "Checking GitHub Releases…"
            val result = app.updateRepo.checkForUpdate()
            app.prefsRepo.setLastUpdateCheckMs(System.currentTimeMillis())
            when (result) {
                is UpdateCheckResult.Available -> {
                    updateStatusSub = "Update available: ${result.info.tagName}"
                    availableUpdate = result.info
                }
                is UpdateCheckResult.UpToDate -> {
                    updateStatusSub = "Version ${result.currentVersion} · Up to date"
                    if (!silent) snackbarHostState.showSnackbar("ChargeFlow v${result.currentVersion} is up to date")
                }
                is UpdateCheckResult.Error -> {
                    updateStatusSub = "Version ${BuildConfig.VERSION_NAME} · Check failed"
                    if (!silent) snackbarHostState.showSnackbar("Update check failed: ${result.message}")
                }
            }
        }
    }

    // Throttled automatic update check once every 12h after DataStore loads
    LaunchedEffect(Unit) {
        val loaded = app.prefsRepo.awaitPreferences()
        val now = System.currentTimeMillis()
        if (loaded.autoCheckUpdates && now - loaded.lastUpdateCheckMs >= 12 * 3_600_000L) {
            delay(2_500L)
            runUpdateCheck(silent = true)
        }
    }

    val navBackStack by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStack?.destination?.route ?: Routes.DETAILS
    val isMainTab = currentRoute in Routes.mainTabs

    val tabs = remember {
        listOf(
            NavTab(Routes.DETAILS, R.string.nav_details, Icons.Outlined.BatteryStd, Icons.Rounded.BatteryStd),
            NavTab(Routes.DESIGN, R.string.nav_design, Icons.Outlined.Palette, Icons.Rounded.Palette),
            NavTab(Routes.HISTORY, R.string.nav_history, Icons.Outlined.History, Icons.Rounded.History),
            NavTab(Routes.USAGE, R.string.nav_usage, Icons.Outlined.Timeline, Icons.Rounded.Timeline),
            NavTab(Routes.SETTINGS, R.string.nav_settings, Icons.Outlined.Settings, Icons.Rounded.Settings),
        )
    }

    Scaffold(
        containerColor = colors.bg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (isMainTab) {
                Box(modifier = Modifier.background(colors.bg).statusBarsPadding()) {
                    CfTopBar(
                        title = stringResource(R.string.app_name),
                        onWidgetsClick = { navController.navigate(Routes.WIDGETS) },
                        onPreviewAodClick = { ChargingActivity.launchPreview(context) },
                        onCheckUpdatesClick = { runUpdateCheck(silent = false) },
                        onExportCsvClick = {
                            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                            csvLauncher.launch("chargeflow_history_$stamp.csv")
                        },
                        onAboutClick = { showAboutDialog = true },
                    )
                }
            }
        },
        bottomBar = {
            if (isMainTab) {
                CfBottomNavBar(
                    tabs = tabs,
                    selectedRoute = currentRoute,
                    onSelect = { route ->
                        if (route != currentRoute) {
                            navController.navigate(route) {
                                popUpTo(Routes.DETAILS) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    },
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .then(if (!isMainTab) Modifier.statusBarsPadding().navigationBarsPadding() else Modifier),
        ) {
            NavHost(
                navController = navController,
                startDestination = Routes.DETAILS,
            ) {
                composable(Routes.DETAILS) {
                    DetailsScreen(
                        snapshot = snapshot,
                        prefs = prefs,
                        isDualCell = isDualCell,
                        isServiceRunning = isServiceRunning,
                        recentSamples = recentSamples,
                        activeSession = activeSession,
                        designCapacity = designCapacity,
                        estimatedCapacityMah = estimatedCap,
                        healthPercent = healthPct,
                        powerBuckets = powerBuckets,
                        profilePoints = allTimeProfile,
                        onToggleMonitoring = { enable ->
                            scope.launch {
                                app.prefsRepo.setMonitoringEnabled(enable)
                                if (enable) {
                                    if (Build.VERSION.SDK_INT >= 33 &&
                                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                    ) {
                                        notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                    BatteryMonitorService.start(context)
                                } else {
                                    BatteryMonitorService.stop(context)
                                    ChargingTriggerJobService.schedule(context)
                                }
                            }
                        },
                        onOpenMetricDetail = { type -> navController.navigate("${Routes.METRIC_PREFIX}${type.name}") },
                        onOpenHealthInsights = { navController.navigate(Routes.HEALTH) },
                        onOpenBatteryLife = { navController.navigate(Routes.BATTERY_LIFE) },
                        onOpenPowerByLevel = { navController.navigate(Routes.POWER_BY_LEVEL) },
                        onOpenChargingProfile = { navController.navigate(Routes.CHARGING_PROFILE) },
                        onOpenBatteryCare = { navController.navigate(Routes.BATTERY_CARE) },
                        onEditDesignCapacity = { showDesignCapDialog = true },
                    )
                }
                composable(Routes.DESIGN) {
                    DesignScreen(
                        snapshot = snapshot,
                        prefs = prefs,
                        prefsRepo = app.prefsRepo,
                        effectiveCapacityMah = effectiveCap,
                        activeSession = activeSession,
                        notifications = aodNotifications,
                        mediaState = mediaState,
                        onOpenWidgets = { navController.navigate(Routes.WIDGETS) },
                        onPreviewAod = { ChargingActivity.launchPreview(context) },
                    )
                }
                composable(Routes.HISTORY) {
                    HistoryScreen(
                        snapshot = snapshot,
                        prefs = prefs,
                        isDualCell = isDualCell,
                        activeSession = activeSession,
                        completedSessions = completedSessions,
                        onDeleteSession = { id -> scope.launch(Dispatchers.IO) { dao.deleteSession(id) } },
                    )
                }
                composable(Routes.USAGE) {
                    UsageScreen(
                        usageRepo = app.usageRepo,
                        effectiveCapacityMah = effectiveCap,
                    )
                }
                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        prefs = prefs,
                        prefsRepo = app.prefsRepo,
                        autoDetectedDualCell = autoDualCell,
                        isDualCellActive = isDualCell,
                        designCapacity = designCapacity,
                        hasUsagePermission = { app.usageRepo.hasUsagePermission() },
                        updateStatusSubtitle = updateStatusSub,
                        onCheckUpdates = { runUpdateCheck(silent = false) },
                        onEditDesignCapacity = { showDesignCapDialog = true },
                        onClearHistory = {
                            scope.launch(Dispatchers.IO) {
                                dao.clearCompletedSessions()
                                dao.clearBuckets()
                                dao.clearChargingProfiles()
                                dao.clearHealthMeasurements()
                                withContext(Dispatchers.Main) {
                                    snackbarHostState.showSnackbar("Charge history cleared")
                                }
                            }
                        },
                    )
                }
                composable(Routes.WIDGETS) {
                    WidgetsGalleryScreen(
                        snapshot = snapshot,
                        samples = recentSamples,
                        useFahrenheit = prefs.useFahrenheit,
                        isDualCell = isDualCell,
                        healthPercent = healthPct,
                        effectiveCapacityMah = effectiveCap,
                        onBack = { navController.popBackStack() },
                    )
                }
                composable("${Routes.METRIC_PREFIX}{type}") { backStackEntry ->
                    val raw = backStackEntry.arguments?.getString("type").orEmpty()
                    val type = MetricDetailType.entries.firstOrNull { it.name == raw } ?: MetricDetailType.VOLTAGE
                    LiveMetricDetailScreen(
                        type = type,
                        snapshot = snapshot,
                        samples = recentSamples,
                        isDualCell = isDualCell,
                        useFahrenheit = prefs.useFahrenheit,
                        onBack = { navController.popBackStack() },
                    )
                }
                composable(Routes.HEALTH) {
                    BatteryHealthInsightsScreen(
                        snapshot = snapshot,
                        designCapacity = designCapacity,
                        estimatedCapacityMah = estimatedCap,
                        healthPercent = healthPct,
                        measurements = healthMeasurements,
                        onEditDesignCapacity = { showDesignCapDialog = true },
                        onBack = { navController.popBackStack() },
                    )
                }
                composable(Routes.BATTERY_LIFE) {
                    BatteryLifeScreen(
                        snapshot = snapshot,
                        activeSession = activeSession,
                        effectiveCapacityMah = effectiveCap,
                        completedSessions = completedSessions,
                        onBack = { navController.popBackStack() },
                    )
                }
                composable(Routes.POWER_BY_LEVEL) {
                    ExpandedPowerByLevelScreen(
                        buckets = powerBuckets,
                        isDualCell = isDualCell,
                        onResetBuckets = {
                            scope.launch(Dispatchers.IO) {
                                dao.clearBuckets()
                                withContext(Dispatchers.Main) {
                                    snackbarHostState.showSnackbar("Power curves reset")
                                }
                            }
                        },
                        onBack = { navController.popBackStack() },
                    )
                }
                composable(Routes.CHARGING_PROFILE) {
                    ExpandedChargingProfileScreen(
                        allTimePoints = allTimeProfile,
                        chargeSessions = chargeSessions,
                        selectedSessionId = selectedProfileSessionId,
                        sessionPoints = sessionProfile,
                        isDualCell = isDualCell,
                        useFahrenheit = prefs.useFahrenheit,
                        onSelectSession = { selectedProfileSessionId = it },
                        onBack = { navController.popBackStack() },
                    )
                }
                composable(Routes.BATTERY_CARE) {
                    BatteryCareGuideScreen(onBack = { navController.popBackStack() })
                }
            }
        }
    }

    availableUpdate?.let { info ->
        UpdateDialog(
            info = info,
            updateRepo = app.updateRepo,
            onDismiss = { availableUpdate = null },
        )
    }

    if (showAboutDialog) {
        AboutDialog(
            repoUrl = app.updateRepo.repoUrl,
            onOpenRepo = {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(app.updateRepo.repoUrl)))
                }
            },
            onCheckUpdates = { runUpdateCheck(silent = false) },
            onDismiss = { showAboutDialog = false },
        )
    }

    if (showDesignCapDialog) {
        DesignCapacityDialog(
            currentMah = designCapacity.mahOrNull,
            isManual = (designCapacity as? DesignCapacityResult.Known)?.source == DesignCapacityResult.Source.MANUAL,
            onSave = { mah -> scope.launch { app.prefsRepo.setManualDesignCapacity(mah) } },
            onDismiss = { showDesignCapDialog = false },
        )
    }
}

@Composable
private fun CfBottomNavBar(
    tabs: List<NavTab>,
    selectedRoute: String,
    onSelect: (String) -> Unit,
) {
    val colors = MaterialTheme.cfColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.card)
            .navigationBarsPadding()
            .height(70.dp)
            .padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { tab ->
            val selected = tab.route == selectedRoute
            val interaction = remember { MutableInteractionSource() }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(interactionSource = interaction, indication = null) { onSelect(tab.route) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(58.dp)
                        .height(32.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) colors.navPill else Color.Transparent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (selected) tab.activeIcon else tab.icon,
                        contentDescription = stringResource(tab.labelRes),
                        tint = if (selected) colors.navIconActive else colors.onSurfaceVariant,
                        modifier = Modifier.size(21.dp),
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(tab.labelRes),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    ),
                    color = if (selected) colors.onSurface else colors.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}
