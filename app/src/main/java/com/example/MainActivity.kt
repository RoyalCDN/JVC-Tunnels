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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AdminRepository
import com.example.data.AuthRepository
import com.example.data.DatabaseHelper
import com.example.data.ServerRepository
import com.example.data.SettingsDataStore
import com.example.data.SubscriptionManager
import com.example.model.UiState
import com.example.ui.AdminPanelScreen
import com.example.ui.AdminViewModel
import com.example.ui.DashboardScreen
import com.example.ui.LogScreen
import com.example.ui.MainViewModel
import com.example.ui.ServerListScreen
import com.example.ui.SettingsScreen
import com.example.ui.WelcomeScreen
import com.example.ui.stringsFor
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.JvcTunnelTheme
import com.example.ui.theme.MintContainer
import com.example.ui.theme.PureWhite
import com.example.ui.theme.TextMuted
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore

private enum class MainTab {
    DASHBOARD, SERVERS, LOGS, SETTINGS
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
            JvcTunnelTheme {
                JvcTunnelApp(
                    authRepository = authRepository,
                    settingsDataStore = settingsDataStore
                )
            }
        }
    }
}

@Composable
private fun JvcTunnelApp(
    authRepository: AuthRepository,
    settingsDataStore: SettingsDataStore
) {
    val context = LocalContext.current
    val currentUser: FirebaseUser? by authRepository.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = null)
    val settings by settingsDataStore.settingsFlow
        .collectAsStateWithLifecycle(initialValue = com.example.model.VpnSettingsState())

    var welcomeLang by rememberSaveable { mutableStateOf(settings.language) }
    LaunchedEffect(settings.language) {
        welcomeLang = settings.language
    }

    LaunchedEffect(Unit) {
        authRepository.attemptAutoSignIn(context)
    }

    val user = currentUser
    if (user == null) {
        WelcomeScreen(
            authRepository = authRepository,
            language = welcomeLang,
            onLanguageChange = { welcomeLang = it },
            onAuthSuccess = {
                // AuthStateListener updates currentUser reactively
            }
        )
    } else {
        key(user.uid) {
            AuthenticatedShell(
                user = user,
                authRepository = authRepository,
                settingsDataStore = settingsDataStore
            )
        }
    }
}

@Composable
private fun AuthenticatedShell(
    user: FirebaseUser,
    authRepository: AuthRepository,
    settingsDataStore: SettingsDataStore
) {
    val context = LocalContext.current
    val uid = user.uid

    val mainViewModel: MainViewModel = viewModel(
        key = uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                val dbHelper = DatabaseHelper.getInstance(app)
                val serverRepo = ServerRepository(db, dbHelper)
                val subMgr = SubscriptionManager(db, serverRepo)
                MainViewModel(
                    currentUserId = uid,
                    authRepository = authRepository,
                    serverRepository = serverRepo,
                    subscriptionManager = subMgr,
                    settingsDataStore = settingsDataStore,
                    dbHelper = dbHelper
                )
            }
        }
    )

    val telemetry by mainViewModel.telemetry.collectAsStateWithLifecycle()
    val settings by mainViewModel.settings.collectAsStateWithLifecycle()
    val profileState by mainViewModel.userProfile.collectAsStateWithLifecycle()
    val folders by mainViewModel.folders.collectAsStateWithLifecycle()
    val allServers by mainViewModel.allServers.collectAsStateWithLifecycle()
    val selectedServer by mainViewModel.selectedServer.collectAsStateWithLifecycle()
    val userSubscriptions by mainViewModel.userSubscriptions.collectAsStateWithLifecycle()
    val publishedSubscriptions by mainViewModel.publishedSubscriptions.collectAsStateWithLifecycle()
    val logs by mainViewModel.logs.collectAsStateWithLifecycle()
    val history by mainViewModel.connectionHistory.collectAsStateWithLifecycle()
    val isAdmin by mainViewModel.isAdmin.collectAsStateWithLifecycle()
    val bannerMessage by mainViewModel.bannerMessage.collectAsStateWithLifecycle()

    val strings = remember(settings.language) { stringsFor(settings.language) }
    val snackbarHostState = remember { SnackbarHostState() }
    var activeTab by rememberSaveable { mutableStateOf(MainTab.DASHBOARD) }
    var showAdminPanel by rememberSaveable { mutableStateOf(false) }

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

    if (showAdminPanel && isAdmin) {
        val adminViewModel: AdminViewModel = viewModel(
            key = "admin_$uid",
            factory = viewModelFactory {
                initializer {
                    val app = checkNotNull(this[APPLICATION_KEY])
                    val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                    AdminViewModel(AdminRepository(db))
                }
            }
        )
        AdminPanelScreen(
            adminViewModel = adminViewModel,
            onBack = { showAdminPanel = false }
        )
        return
    }

    if (activeTab != MainTab.DASHBOARD) {
        BackHandler { activeTab = MainTab.DASHBOARD }
    }

    val isExpandedWidth = LocalConfiguration.current.screenWidthDp >= 640
    val navItems = remember(strings) {
        listOf(
            NavSpec(MainTab.DASHBOARD, strings.navDashboard, Icons.Filled.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
            NavSpec(MainTab.SERVERS, strings.navServers, Icons.Filled.Dns, Icons.Outlined.Dns, "nav_servers"),
            NavSpec(MainTab.LOGS, strings.navLogs, Icons.Filled.Terminal, Icons.Outlined.Terminal, "nav_logs"),
            NavSpec(MainTab.SETTINGS, strings.navSettings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
        )
    }

    val profile = (profileState as? UiState.Success)?.data
    val fallbackName = user.displayName ?: user.email?.substringBefore("@") ?: "JVC User"
    val fallbackEmail = user.email ?: ""
    val fallbackPhoto = user.photoUrl?.toString()

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            if (!isExpandedWidth) {
                NavigationBar(containerColor = PureWhite) {
                    navItems.forEach { item ->
                        val selected = activeTab == item.tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = { activeTab = item.tab },
                            icon = {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = item.label
                                )
                            },
                            label = { Text(item.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = EmeraldDeep,
                                selectedTextColor = EmeraldPrimary,
                                indicatorColor = MintContainer,
                                unselectedIconColor = TextMuted,
                                unselectedTextColor = TextMuted
                            ),
                            modifier = Modifier.testTag(item.tag)
                        )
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
                NavigationRail(containerColor = PureWhite) {
                    navItems.forEach { item ->
                        val selected = activeTab == item.tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = { activeTab = item.tab },
                            icon = {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = item.label
                                )
                            },
                            label = { Text(item.label) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = EmeraldDeep,
                                selectedTextColor = EmeraldPrimary,
                                indicatorColor = MintContainer,
                                unselectedIconColor = TextMuted,
                                unselectedTextColor = TextMuted
                            ),
                            modifier = Modifier.testTag(item.tag)
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                when (activeTab) {
                    MainTab.DASHBOARD -> DashboardScreen(
                        userProfile = profile,
                        fallbackName = fallbackName,
                        fallbackPhotoUrl = fallbackPhoto,
                        telemetry = telemetry,
                        selectedServer = selectedServer,
                        recentLogs = logs,
                        strings = strings,
                        onPowerClick = {
                            mainViewModel.connectOrDisconnect(context) { prepIntent ->
                                vpnPermissionLauncher.launch(prepIntent)
                            }
                        },
                        onRefreshClick = { mainViewModel.pingAllServers() },
                        onToggleFavorite = { mainViewModel.toggleFavorite(it) },
                        onOpenServerList = { activeTab = MainTab.SERVERS }
                    )
                    MainTab.SERVERS -> ServerListScreen(
                        servers = allServers,
                        folders = folders,
                        selectedServerId = selectedServer?.id,
                        connectionState = telemetry.state,
                        userSubscriptions = userSubscriptions,
                        publishedSubscriptions = publishedSubscriptions,
                        strings = strings,
                        onSelectServer = { srv ->
                            mainViewModel.selectServer(srv)
                            activeTab = MainTab.DASHBOARD
                        },
                        onToggleFavorite = { mainViewModel.toggleFavorite(it) },
                        onPingServer = { mainViewModel.pingServer(it) },
                        onPingAll = { mainViewModel.pingAllServers() },
                        onImportConfigs = { raw, src, carrier ->
                            mainViewModel.importConfigsFromText(raw, src, carrier)
                        },
                        onSaveManualConfig = { mainViewModel.saveManualConfig(it) },
                        onDeleteUserConfig = { mainViewModel.deleteUserConfig(it) },
                        onAddSubscription = { n, u, c, a, h ->
                            mainViewModel.addSubscription(n, u, c, a, h)
                        },
                        onRefreshSubscription = { mainViewModel.refreshSubscription(it) },
                        onSyncPublishedSubscription = { mainViewModel.syncPublishedSubscription(it) },
                        onDeleteSubscription = { mainViewModel.deleteSubscription(it) },
                        onShowMessage = { msg ->
                            // Route through log / snackbar
                            com.example.vpn.VPNManager.appendLog(com.example.model.LogLevel.INFO, "ServerList", msg)
                        }
                    )
                    MainTab.LOGS -> LogScreen(
                        logs = logs,
                        history = history,
                        strings = strings,
                        onClearLogs = { mainViewModel.clearLogs() },
                        onShowMessage = { msg ->
                            com.example.vpn.VPNManager.appendLog(com.example.model.LogLevel.INFO, "Logs", msg)
                        }
                    )
                    MainTab.SETTINGS -> SettingsScreen(
                        userProfile = profile,
                        fallbackName = fallbackName,
                        fallbackEmail = fallbackEmail,
                        fallbackPhoto = fallbackPhoto,
                        isAdmin = isAdmin,
                        settings = settings,
                        strings = strings,
                        onLanguageChange = { mainViewModel.setLanguage(it) },
                        onTunModeChange = { mainViewModel.setTunMode(it) },
                        onAutoRouteChange = { mainViewModel.setAutoRoute(it) },
                        onAutoReconnectChange = { mainViewModel.setAutoReconnect(it) },
                        onAllowInsecureTlsChange = { mainViewModel.setAllowInsecureTls(it) },
                        onSaveDns = { p, s -> mainViewModel.setDns(p, s) },
                        onPreferredProtocolChange = { mainViewModel.setPreferredProtocol(it) },
                        onOpenAdminPanel = { showAdminPanel = true },
                        onLogout = { mainViewModel.signOut(context) }
                    )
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
