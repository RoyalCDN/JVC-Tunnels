package com.example

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.RssFeed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AdminRepository
import com.example.data.AdminSessionManager
import com.example.data.AuthRepository
import com.example.data.DatabaseHelper
import com.example.data.ServerRepository
import com.example.data.SettingsDataStore
import com.example.data.SubscriptionManager
import com.example.data.findActivity
import com.example.model.LogLevel
import com.example.model.NavStyle
import com.example.model.UiState
import com.example.ui.AdminAccessDeniedScreen
import com.example.ui.AdminPanelScreen
import com.example.ui.AdminViewModel
import com.example.ui.DashboardScreen
import com.example.ui.MainViewModel
import com.example.ui.ProfileScreen
import com.example.ui.ServerListScreen
import com.example.ui.SubscriptionScreen
import com.example.ui.stringsFor
import com.example.ui.theme.JvcTunnelTheme
import com.example.ui.theme.LocalJvcColors
import com.example.vpn.VPNManager
import com.google.firebase.firestore.FirebaseFirestore

private enum class MainTab {
    HOME, CONFIGURATIONS, SUBSCRIPTION, PROFILE
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val databaseId = getString(R.string.firestore_database_id)
        val firestore = FirebaseFirestore.getInstance(databaseId)
        val authRepository = AuthRepository(firestore)
        val settingsDataStore = SettingsDataStore(applicationContext)

        setContent {
            JvcTunnelShell(
                authRepository = authRepository,
                settingsDataStore = settingsDataStore
            )
        }
    }
}

@Composable
private fun JvcTunnelShell(
    authRepository: AuthRepository,
    settingsDataStore: SettingsDataStore
) {
    val context = LocalContext.current
    val firebaseUser by authRepository.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = authRepository.currentUserOrNull())
    val uid = firebaseUser?.uid ?: ServerRepository.GUEST_USER_ID
    val isCloudSignedIn = firebaseUser != null
    val sessionManager = remember(context) { AdminSessionManager.getInstance(context) }

    val mainViewModel: MainViewModel = viewModel(
        key = "session_$uid",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                val dbHelper = DatabaseHelper.getInstance(app)
                val serverRepo = ServerRepository(db, dbHelper)
                val subMgr = SubscriptionManager(db, serverRepo, dbHelper)
                MainViewModel(
                    currentUserId = uid,
                    isCloudSignedIn = isCloudSignedIn,
                    authRepository = authRepository,
                    serverRepository = serverRepo,
                    subscriptionManager = subMgr,
                    settingsDataStore = settingsDataStore,
                    dbHelper = dbHelper,
                    adminSessionManager = sessionManager
                )
            }
        }
    )

    val settings by mainViewModel.settings.collectAsStateWithLifecycle()

    JvcTunnelTheme(themeMode = settings.themeModeEnum) {
        val telemetry by mainViewModel.telemetry.collectAsStateWithLifecycle()
        val folders by mainViewModel.folders.collectAsStateWithLifecycle()
        val allServers by mainViewModel.allServers.collectAsStateWithLifecycle()
        val selectedServer by mainViewModel.selectedServer.collectAsStateWithLifecycle()
        val userSubscriptions by mainViewModel.userSubscriptions.collectAsStateWithLifecycle()
        val publishedSubscriptions by mainViewModel.publishedSubscriptions.collectAsStateWithLifecycle()
        val logs by mainViewModel.logs.collectAsStateWithLifecycle()
        val history by mainViewModel.connectionHistory.collectAsStateWithLifecycle()
        val isAdmin by mainViewModel.isAdmin.collectAsStateWithLifecycle()
        val appUserCount by mainViewModel.appUserCount.collectAsStateWithLifecycle()
        val announcements by mainViewModel.announcements.collectAsStateWithLifecycle()
        val userProfileState by mainViewModel.userProfile.collectAsStateWithLifecycle()
        val userProfile = (userProfileState as? UiState.Success)?.data
        val bannerMessage by mainViewModel.bannerMessage.collectAsStateWithLifecycle()
        val isBusy by mainViewModel.isBusy.collectAsStateWithLifecycle()
        val publicIpInfo by mainViewModel.publicIpInfo.collectAsStateWithLifecycle()
        val speedTestResult by mainViewModel.speedTestResult.collectAsStateWithLifecycle()
        val isRunningTool by mainViewModel.isRunningTool.collectAsStateWithLifecycle()

        val strings = remember(settings.language) { stringsFor(settings.language) }
        val snackbarHostState = remember { SnackbarHostState() }
        var activeTab by rememberSaveable { mutableStateOf(MainTab.HOME) }
        var showSettingsSubScreen by rememberSaveable { mutableStateOf(false) }
        var showAdminPanel by rememberSaveable { mutableStateOf(false) }

        LaunchedEffect(isAdmin, isCloudSignedIn) {
            if (!isCloudSignedIn || !isAdmin) {
                showAdminPanel = false
            }
        }

        val notificationPermissionLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) { _ -> }

        val vpnPermissionLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.StartActivityForResult()
        ) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                mainViewModel.startVpnAfterPermission(context)
            }
        }

        LaunchedEffect(Unit) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }

        LaunchedEffect(bannerMessage) {
            val msg = bannerMessage ?: return@LaunchedEffect
            snackbarHostState.showSnackbar(msg)
            mainViewModel.consumeBanner()
        }

        if (showAdminPanel) {
            val hasAdminAccess = isCloudSignedIn && isAdmin && mainViewModel.ensureValidAdminSession()
            if (!hasAdminAccess) {
                AdminAccessDeniedScreen(
                    language = settings.language,
                    onBack = { showAdminPanel = false }
                )
            } else {
                val adminViewModel: AdminViewModel = viewModel(
                    key = "admin_$uid",
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY])
                            val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                            val dbHelper = DatabaseHelper.getInstance(app)
                            val serverRepo = ServerRepository(db, dbHelper)
                            AdminViewModel(
                                adminRepository = AdminRepository(
                                    db = db,
                                    dbHelper = dbHelper,
                                    sessionManager = sessionManager
                                ),
                                subscriptionManager = SubscriptionManager(db, serverRepo, dbHelper)
                            )
                        }
                    }
                )
                AdminPanelScreen(
                    adminViewModel = adminViewModel,
                    language = settings.language,
                    isAuthorizedAdmin = isAdmin,
                    onConnectCloudSync = {
                        adminViewModel.syncLocalToCloud()
                    },
                    onLogoutAdmin = {
                        showAdminPanel = false
                        mainViewModel.signOutAccount(context)
                    },
                    onBack = { showAdminPanel = false }
                )
            }
            return@JvcTunnelTheme
        }

        if (activeTab != MainTab.HOME && !showSettingsSubScreen) {
            BackHandler { activeTab = MainTab.HOME }
        }

        val isExpandedWidth = LocalConfiguration.current.screenWidthDp >= 640
        val navItems = remember(strings) {
            listOf(
                NavSpec(MainTab.HOME, strings.navHome, Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
                NavSpec(MainTab.CONFIGURATIONS, strings.navServers, Icons.Filled.Dns, Icons.Outlined.Dns, "nav_servers"),
                NavSpec(MainTab.SUBSCRIPTION, strings.navSubscription, Icons.Filled.RssFeed, Icons.Outlined.RssFeed, "nav_subscription"),
                NavSpec(MainTab.PROFILE, strings.navProfile, Icons.Filled.Person, Icons.Outlined.Person, "nav_profile")
            )
        }
        val colors = MaterialTheme.colorScheme
        val extra = LocalJvcColors.current

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = colors.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!isExpandedWidth) {
                    if (settings.navStyleEnum == NavStyle.CURVE) {
                        CurveBottomNavBar(
                            items = navItems,
                            activeTab = activeTab,
                            onSelect = { tab ->
                                if (tab != MainTab.PROFILE) showSettingsSubScreen = false
                                activeTab = tab
                            }
                        )
                    } else {
                        NavigationBar(
                            containerColor = colors.surface,
                            tonalElevation = 0.dp
                        ) {
                            navItems.forEach { item ->
                                val selected = activeTab == item.tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        if (item.tab != MainTab.PROFILE) showSettingsSubScreen = false
                                        activeTab = item.tab
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = item.label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = item.label,
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = colors.onPrimaryContainer,
                                        selectedTextColor = colors.primary,
                                        indicatorColor = colors.primaryContainer,
                                        unselectedIconColor = colors.onSurfaceVariant,
                                        unselectedTextColor = colors.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag(item.tag)
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isExpandedWidth) {
                    NavigationRail(containerColor = colors.surface) {
                        navItems.forEach { item ->
                            val selected = activeTab == item.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    if (item.tab != MainTab.PROFILE) showSettingsSubScreen = false
                                    activeTab = item.tab
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label, maxLines = 1) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = colors.onPrimaryContainer,
                                    selectedTextColor = colors.primary,
                                    indicatorColor = colors.primaryContainer,
                                    unselectedIconColor = colors.onSurfaceVariant,
                                    unselectedTextColor = colors.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(item.tag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    AnimatedContent(
                        targetState = activeTab,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "tab_transition"
                    ) { tab ->
                        when (tab) {
                            MainTab.HOME -> DashboardScreen(
                                telemetry = telemetry,
                                selectedServer = selectedServer,
                                recentLogs = logs,
                                announcements = announcements,
                                appUserCount = appUserCount,
                                strings = strings,
                                onPowerClick = {
                                    mainViewModel.connectOrDisconnect(context) { prepIntent ->
                                        vpnPermissionLauncher.launch(prepIntent)
                                    }
                                },
                                onRefreshClick = { mainViewModel.pingAllServers() },
                                onToggleFavorite = { mainViewModel.toggleFavorite(it) },
                                onOpenServerList = { activeTab = MainTab.CONFIGURATIONS }
                            )
                            MainTab.CONFIGURATIONS -> ServerListScreen(
                                servers = allServers,
                                folders = folders,
                                selectedServerId = selectedServer?.id,
                                connectionState = telemetry.state,
                                publishedSubscriptions = publishedSubscriptions,
                                strings = strings,
                                onSelectServer = { srv ->
                                    mainViewModel.selectServer(srv)
                                    activeTab = MainTab.HOME
                                },
                                onToggleFavorite = { mainViewModel.toggleFavorite(it) },
                                onPingServer = { mainViewModel.pingServer(it) },
                                onPingAll = { mainViewModel.pingAllServers() },
                                onImportConfigs = { raw, src, carrier ->
                                    mainViewModel.importConfigsFromText(raw, src, carrier)
                                },
                                onSaveManualConfig = { mainViewModel.saveManualConfig(it) },
                                onDuplicateConfig = { mainViewModel.duplicateConfig(it) },
                                onDeleteUserConfig = { mainViewModel.deleteUserConfig(it) },
                                onSyncPublishedSubscription = { mainViewModel.syncPublishedSubscription(it) },
                                onOpenSubscriptionsTab = { activeTab = MainTab.SUBSCRIPTION },
                                onShowMessage = { msg ->
                                    VPNManager.appendLog(LogLevel.INFO, "ServerList", msg)
                                    mainViewModel.showBanner(msg)
                                }
                            )
                            MainTab.SUBSCRIPTION -> SubscriptionScreen(
                                userSubscriptions = userSubscriptions,
                                publishedSubscriptions = publishedSubscriptions,
                                isBusy = isBusy,
                                strings = strings,
                                onAddSubscription = { n, u, c, a, h ->
                                    mainViewModel.addSubscription(n, u, c, a, h)
                                },
                                onRefreshSubscription = { mainViewModel.refreshSubscription(it) },
                                onRefreshAll = { mainViewModel.refreshAllSubscriptions() },
                                onToggleAutoUpdate = { mainViewModel.toggleSubscriptionAutoUpdate(it) },
                                onDeleteSubscription = { mainViewModel.deleteSubscription(it) },
                                onSyncPublishedSubscription = { mainViewModel.syncPublishedSubscription(it) }
                            )
                            MainTab.PROFILE -> ProfileScreen(
                                userProfile = userProfile,
                                userSubscriptions = userSubscriptions,
                                selectedServer = selectedServer,
                                appUserCount = appUserCount,
                                isSignedIn = isCloudSignedIn,
                                isAdmin = isAdmin,
                                settings = settings,
                                publicIpInfo = publicIpInfo,
                                speedTestResult = speedTestResult,
                                isRunningTool = isRunningTool,
                                logs = logs,
                                history = history,
                                strings = strings,
                                showSettingsSubScreen = showSettingsSubScreen,
                                onShowSettingsSubScreenChange = { showSettingsSubScreen = it },
                                onOpenSubscriptionsTab = { activeTab = MainTab.SUBSCRIPTION },
                                onRefreshAllSubscriptions = { mainViewModel.refreshAllSubscriptions() },
                                onThemeModeChange = { mainViewModel.setThemeMode(it) },
                                onLanguageChange = { mainViewModel.setLanguage(it) },
                                onNavStyleChange = { mainViewModel.setNavStyle(it) },
                                onShowPublicIpChange = { mainViewModel.setShowPublicIp(it) },
                                onCheckPublicIp = { mainViewModel.checkPublicIp() },
                                onTunModeChange = { mainViewModel.setTunMode(it) },
                                onSaveLocalPorts = { s, h -> mainViewModel.setLocalPorts(s, h) },
                                onBypassLanChange = { mainViewModel.setBypassLan(it) },
                                onIpv6Change = { mainViewModel.setIpv6Enabled(it) },
                                onAutoRouteChange = { mainViewModel.setAutoRoute(it) },
                                onSaveDns = { p, s -> mainViewModel.setDns(p, s) },
                                onSaveRemoteDns = { mainViewModel.setRemoteDns(it) },
                                onFakeDnsChange = { mainViewModel.setFakeDns(it) },
                                onDnsRoutingChange = { mainViewModel.setDnsRouting(it) },
                                onRouteModeChange = { mainViewModel.setRouteMode(it) },
                                onToggleDisallowedApp = { mainViewModel.toggleDisallowedApp(it) },
                                onConnectionTimeoutChange = { mainViewModel.setConnectionTimeoutSec(it) },
                                onAutoReconnectChange = { mainViewModel.setAutoReconnect(it) },
                                onNetworkMonitoringChange = { mainViewModel.setNetworkMonitoring(it) },
                                onLogLevelChange = { mainViewModel.setLogLevel(it) },
                                onAllowInsecureTlsChange = { mainViewModel.setAllowInsecureTls(it) },
                                onPreferredProtocolChange = { mainViewModel.setPreferredProtocol(it) },
                                onRunSpeedTest = { mainViewModel.runSpeedTest() },
                                onPingAll = { mainViewModel.pingAllServers() },
                                onClearLogs = { mainViewModel.clearLogs() },
                                onClearCache = { mainViewModel.clearCache(context) },
                                onShowMessage = { msg -> mainViewModel.showBanner(msg) },
                                onSignInAccount = {
                                    val hostActivity = context.findActivity()
                                    if (hostActivity == null) {
                                        mainViewModel.showBanner("Unable to launch Google Sign-In from this screen.")
                                    } else {
                                        mainViewModel.signInAccount(hostActivity)
                                    }
                                },
                                onSignOutAccount = {
                                    showAdminPanel = false
                                    mainViewModel.signOutAccount(context)
                                },
                                onOpenAdminPanel = {
                                    if (mainViewModel.ensureValidAdminSession()) {
                                        showAdminPanel = true
                                    } else {
                                        mainViewModel.showBanner("HTTP 403 Forbidden: Administrator authorization required.")
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CurveBottomNavBar(
    items: List<NavSpec>,
    activeTab: MainTab,
    onSelect: (MainTab) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val extra = LocalJvcColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 10.dp,
                    shape = RoundedCornerShape(28.dp),
                    ambientColor = colors.primary.copy(alpha = 0.16f),
                    spotColor = colors.primary.copy(alpha = 0.16f)
                ),
            shape = RoundedCornerShape(28.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, extra.cardBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { item ->
                    val selected = activeTab == item.tab
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (selected) colors.primaryContainer else colors.surface)
                            .clickable { onSelect(item.tab) }
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                            .testTag(item.tag),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                            contentDescription = item.label,
                            tint = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = item.label,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) colors.primary else colors.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

private data class NavSpec(
    val tab: MainTab,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)
