package com.example.ui

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.AdminSession
import com.example.data.AdminSessionManager
import com.example.data.AuthRepository
import com.example.data.DatabaseHelper
import com.example.data.ServerRepository
import com.example.data.SettingsDataStore
import com.example.data.SubscriptionManager
import com.example.data.UserRole
import com.example.data.VpnLogEntity
import com.example.data.observeDomainLogs
import com.example.data.unwrapFirestoreError
import com.example.model.Announcement
import com.example.model.ConfigSourceType
import com.example.model.ConnectionSession
import com.example.model.LogLevel
import com.example.model.NavStyle
import com.example.model.PublicIpInfo
import com.example.model.PublishedSubscription
import com.example.model.RouteMode
import com.example.model.ServerFolder
import com.example.model.SpeedTestResult
import com.example.model.ThemeMode
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.model.UserSubscription
import com.example.model.VpnLogItem
import com.example.model.VpnServerConfig
import com.example.model.VpnSettingsState
import com.example.model.VpnTelemetry
import com.example.vpn.ConfigurationParser
import com.example.vpn.VPNManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(
    private val currentUserId: String,
    private val isCloudSignedIn: Boolean,
    private val authRepository: AuthRepository,
    private val serverRepository: ServerRepository,
    private val subscriptionManager: SubscriptionManager,
    private val settingsDataStore: SettingsDataStore,
    private val dbHelper: DatabaseHelper,
    private val adminSessionManager: AdminSessionManager
) : ViewModel() {

    val telemetry: StateFlow<VpnTelemetry> = VPNManager.telemetry
    val latencies: StateFlow<Map<String, Int>> = VPNManager.latencies

    val settings: StateFlow<VpnSettingsState> = settingsDataStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), VpnSettingsState())

    val adminSession: StateFlow<AdminSession?> = adminSessionManager.sessionFlow

    val userProfile: StateFlow<UiState<UserProfile?>> = if (isCloudSignedIn) {
        authRepository.observeUserProfile(currentUserId)
            .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
            .catch { error ->
                val root = unwrapFirestoreError(error)
                Log.w(TAG, "Profile error", root)
                emit(UiState.Error(root.localizedMessage ?: "Failed to load profile"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)
    } else {
        flowOf<UiState<UserProfile?>>(
            UiState.Success(
                UserProfile(
                    id = currentUserId,
                    userId = currentUserId,
                    displayName = "JVC User",
                    email = "JVC Tunnel • Direct Access",
                    planTier = "free",
                    accountStatus = "active",
                    role = "user"
                )
            )
        ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)
    }

    val folders: StateFlow<List<ServerFolder>> = combine(
        serverRepository.observePublishedFolders().catch { unwrapFirestoreError(it); emit(emptyList()) },
        serverRepository.observeLocalFolders().catch { emit(emptyList()) }
    ) { cloud, local ->
        if (cloud.isNotEmpty()) cloud else local
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val publishedServers: StateFlow<List<VpnServerConfig>> = combine(
        serverRepository.observePublishedServers().catch { unwrapFirestoreError(it); emit(emptyList()) },
        serverRepository.observeLocalSystemServers().catch { emit(emptyList()) }
    ) { cloudPub, localSys ->
        if (cloudPub.isNotEmpty()) {
            val cloudIds = cloudPub.map { it.id }.toSet()
            cloudPub + localSys.filterNot { it.id in cloudIds }
        } else {
            localSys
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val userLocalConfigs: StateFlow<List<VpnServerConfig>> = (
        if (isCloudSignedIn) serverRepository.observeUserLocalConfigs(currentUserId)
        else serverRepository.observeLocalGuestConfigs(currentUserId)
        )
        .catch { error ->
            unwrapFirestoreError(error)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val userSubscriptions: StateFlow<List<UserSubscription>> = (
        if (isCloudSignedIn) serverRepository.observeUserSubscriptions(currentUserId)
        else serverRepository.observeLocalSubscriptions(currentUserId)
        )
        .catch { error ->
            unwrapFirestoreError(error)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val publishedSubscriptions: StateFlow<List<PublishedSubscription>> =
        serverRepository.observePublishedSubscriptions()
            .catch { error ->
                unwrapFirestoreError(error)
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val appUserCount: StateFlow<Int> = serverRepository.observeAppUserCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 1)

    val announcements: StateFlow<List<Announcement>> = combine(
        serverRepository.observePublishedAnnouncements().catch { unwrapFirestoreError(it); emit(emptyList()) },
        serverRepository.observeLocalAnnouncements().catch { emit(emptyList()) }
    ) { cloud, local ->
        if (cloud.isNotEmpty()) cloud else local
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val connectionHistory: StateFlow<List<ConnectionSession>> = (
        if (isCloudSignedIn) serverRepository.observeConnectionHistory(currentUserId)
        else serverRepository.observeLocalHistory(currentUserId)
        )
        .catch { error ->
            unwrapFirestoreError(error)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _localFavoritePublishedIds = MutableStateFlow<Set<String>>(emptySet())
    val localFavoritePublishedIds: StateFlow<Set<String>> = _localFavoritePublishedIds.asStateFlow()

    val allServers: StateFlow<List<VpnServerConfig>> = combine(
        publishedServers,
        userLocalConfigs,
        _localFavoritePublishedIds,
        latencies
    ) { pub, local, favPubIds, latencyMap ->
        val merged = (pub.map { it.copy(favorite = it.favorite || it.id in favPubIds) } + local)
        merged.map { srv -> srv.copy(latencyMs = latencyMap[srv.id] ?: srv.latencyMs) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val selectedServer: StateFlow<VpnServerConfig?> = combine(
        allServers,
        settings
    ) { list, prefs ->
        list.firstOrNull { it.id == prefs.selectedServerId } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val logs: StateFlow<List<VpnLogItem>> = combine(
        VPNManager.logs,
        dbHelper.vpnLogDao().observeDomainLogs()
    ) { memLogs, dbLogs ->
        if (memLogs.isNotEmpty()) memLogs else dbLogs
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _verifiedServerRole = MutableStateFlow(UserRole.USER)
    val userRole: StateFlow<UserRole> = combine(
        _verifiedServerRole,
        adminSessionManager.userRoleFlow,
        adminSessionManager.sessionFlow
    ) { serverRole, sessionRole, session ->
        val fbUser = authRepository.currentUserOrNull()
        val valid = isCloudSignedIn &&
            fbUser != null &&
            fbUser.uid == currentUserId &&
            serverRole == UserRole.ADMIN &&
            sessionRole == UserRole.ADMIN &&
            session?.isValidFor(fbUser.uid, fbUser.email) == true
        if (valid) UserRole.ADMIN else UserRole.USER
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UserRole.USER)

    val isAdmin: StateFlow<Boolean> = userRole
        .map { it == UserRole.ADMIN }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _publicIpInfo = MutableStateFlow<PublicIpInfo?>(null)
    val publicIpInfo: StateFlow<PublicIpInfo?> = _publicIpInfo.asStateFlow()

    private val _speedTestResult = MutableStateFlow<SpeedTestResult?>(null)
    val speedTestResult: StateFlow<SpeedTestResult?> = _speedTestResult.asStateFlow()

    private val _isRunningTool = MutableStateFlow(false)
    val isRunningTool: StateFlow<Boolean> = _isRunningTool.asStateFlow()

    init {
        if (!isCloudSignedIn) {
            adminSessionManager.revokeSession("Direct access user")
            _verifiedServerRole.value = UserRole.USER
        } else {
            viewModelScope.launch {
                val role = authRepository.establishVerifiedSession(adminSessionManager, forceTokenRefresh = false)
                _verifiedServerRole.value = role
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            serverRepository.ensureLocalDefaultFolders()
            val deviceId = settingsDataStore.getOrCreateDeviceId()
            val lang = settingsDataStore.settingsFlow.first().language
            serverRepository.registerDevicePresence(deviceId, BuildConfig.VERSION_NAME, lang)
            val savedLogs = dbHelper.vpnLogDao().getRecentLogs().map {
                VpnLogItem(
                    it.id,
                    it.timestampMillis,
                    LogLevel.entries.firstOrNull { l -> l.name == it.level } ?: LogLevel.INFO,
                    it.tag,
                    it.message
                )
            }
            VPNManager.loadInitialLogs(savedLogs)

            // Auto-refresh any subscriptions past their configured interval
            val currentSubs = if (isCloudSignedIn) {
                runCatching { serverRepository.observeUserSubscriptions(currentUserId).first() }.getOrDefault(emptyList())
            } else {
                runCatching { serverRepository.observeLocalSubscriptions(currentUserId).first() }.getOrDefault(emptyList())
            }
            if (currentSubs.isNotEmpty()) {
                val updated = subscriptionManager.autoRefreshDueSubscriptions(currentUserId, currentSubs)
                if (updated > 0) {
                    VPNManager.appendLog(LogLevel.INFO, "Subscription", "Auto-refreshed $updated due subscription feed(s)")
                }
            }
        }
        VPNManager.onLogPersisted = { item ->
            viewModelScope.launch(Dispatchers.IO) {
                dbHelper.vpnLogDao().insertLog(
                    VpnLogEntity(
                        timestampMillis = item.timestampMillis,
                        level = item.level.name,
                        tag = item.tag,
                        message = item.message
                    )
                )
            }
        }
        VPNManager.onSessionCompleted = { snapshot ->
            viewModelScope.launch {
                serverRepository.recordConnectionSession(currentUserId, snapshot)
            }
        }
    }

    fun signInAccount(activity: Activity) {
        viewModelScope.launch {
            _isBusy.value = true
            authRepository.signInWithGoogleInteractive(activity)
                .onSuccess { fbUser ->
                    val verifiedRole = authRepository.establishVerifiedSession(
                        sessionManager = adminSessionManager,
                        forceTokenRefresh = true
                    )
                    _verifiedServerRole.value = verifiedRole
                    _bannerMessage.value = if (settings.value.language == "km") {
                        "បានចូលគណនី ${fbUser.email.orEmpty()}"
                    } else {
                        "Signed in as ${fbUser.email.orEmpty()}"
                    }
                }
                .onFailure { err ->
                    _verifiedServerRole.value = UserRole.USER
                    adminSessionManager.revokeSession("Sign-in failed")
                    _bannerMessage.value = authRepository.formatAuthError(err, settings.value.language)
                }
            _isBusy.value = false
        }
    }

    fun signOutAccount(context: Context) {
        viewModelScope.launch {
            _verifiedServerRole.value = UserRole.USER
            authRepository.signOut(context, adminSessionManager)
            _bannerMessage.value = if (settings.value.language == "km") {
                "បានចាកចេញពីគណនី និងបិទសម័យប្រើប្រាស់"
            } else {
                "Signed out and revoked session"
            }
        }
    }

    fun ensureValidAdminSession(): Boolean {
        if (!isCloudSignedIn || _verifiedServerRole.value != UserRole.ADMIN) {
            adminSessionManager.revokeSession("Unauthorized route access attempt")
            return false
        }
        val fbUser = authRepository.currentUserOrNull()
        val ok = fbUser != null &&
            fbUser.uid == currentUserId &&
            adminSessionManager.isSessionValid(fbUser.uid, fbUser.email)
        if (!ok) {
            _verifiedServerRole.value = UserRole.USER
        }
        return ok
    }

    fun selectServer(server: VpnServerConfig) {
        viewModelScope.launch {
            settingsDataStore.setSelectedServerId(server.id)
        }
    }

    fun toggleFavorite(server: VpnServerConfig) {
        viewModelScope.launch {
            if (server.isUserOwned) {
                serverRepository.toggleUserConfigFavorite(currentUserId, server)
            } else {
                val cur = _localFavoritePublishedIds.value
                _localFavoritePublishedIds.value = if (server.id in cur) cur - server.id else cur + server.id
            }
        }
    }

    fun connectOrDisconnect(context: Context, onNeedsVpnPermission: (android.content.Intent) -> Unit) {
        val currentState = telemetry.value.state
        if (currentState == com.example.model.VpnConnectionState.CONNECTED ||
            currentState == com.example.model.VpnConnectionState.CONNECTING ||
            currentState == com.example.model.VpnConnectionState.RECONNECTING
        ) {
            VPNManager.disconnect(context)
            return
        }

        val target = selectedServer.value
        if (target == null) {
            _bannerMessage.value = "Please select or import a VPN server first."
            return
        }

        val prepareIntent = VPNManager.prepareVpnIntent(context)
        if (prepareIntent != null) {
            onNeedsVpnPermission(prepareIntent)
        } else {
            VPNManager.connect(context, target, settings.value)
        }
    }

    fun startVpnAfterPermission(context: Context) {
        val target = selectedServer.value ?: return
        VPNManager.connect(context, target, settings.value)
    }

    fun pingServer(server: VpnServerConfig) {
        viewModelScope.launch { VPNManager.pingServer(server) }
    }

    fun pingAllServers() {
        viewModelScope.launch {
            _isBusy.value = true
            VPNManager.pingAllServers(allServers.value)
            _isBusy.value = false
        }
    }

    fun importConfigsFromText(rawText: String, sourceType: ConfigSourceType, carrierGroup: String = "Other") {
        viewModelScope.launch {
            val parsed = ConfigurationParser.parseBatch(
                rawContent = rawText,
                sourceType = sourceType,
                defaultCarrierGroup = carrierGroup,
                defaultFolderId = carrierGroup.lowercase().replace(" ", "_")
            )
            if (parsed.isEmpty()) {
                _bannerMessage.value = "No valid VLESS, VMess, Trojan, or Shadowsocks configurations found."
                return@launch
            }
            var saved = 0
            parsed.forEach { cfg ->
                if (serverRepository.saveUserConfig(currentUserId, cfg).isSuccess) {
                    saved++
                }
            }
            if (parsed.isNotEmpty()) {
                settingsDataStore.setSelectedServerId(parsed.first().id)
            }
            VPNManager.appendLog(LogLevel.SUCCESS, "Import", "Imported $saved ${sourceType.name} configuration(s)")
            _bannerMessage.value = "Imported $saved server configuration(s)."
        }
    }

    fun saveManualConfig(config: VpnServerConfig) {
        viewModelScope.launch {
            val result = serverRepository.saveUserConfig(currentUserId, config)
            if (result.isSuccess) {
                settingsDataStore.setSelectedServerId(config.id)
                VPNManager.appendLog(LogLevel.SUCCESS, "Config", "Saved manual server ${config.name}")
                _bannerMessage.value = "Saved ${config.name}"
            } else {
                _bannerMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Failed to save server"
            }
        }
    }

    fun deleteUserConfig(configId: String) {
        viewModelScope.launch {
            serverRepository.deleteUserConfig(currentUserId, configId)
        }
    }

    fun duplicateConfig(config: VpnServerConfig) {
        viewModelScope.launch {
            val copyId = "cfg_${java.util.UUID.randomUUID().toString().replace("-", "").take(14)}"
            val duplicated = config.copy(
                id = copyId,
                name = "${config.name} (Copy)",
                favorite = false,
                latencyMs = null,
                sourceType = ConfigSourceType.MANUAL.name
            )
            val result = serverRepository.saveUserConfig(currentUserId, duplicated)
            if (result.isSuccess) {
                settingsDataStore.setSelectedServerId(copyId)
                VPNManager.appendLog(LogLevel.INFO, "Config", "Duplicated ${config.name} -> ${duplicated.name}")
                _bannerMessage.value = "Duplicated ${config.name}"
            } else {
                _bannerMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Failed to duplicate configuration"
            }
        }
    }

    fun addSubscription(name: String, url: String, carrierGroup: String, autoUpdate: Boolean, hours: Long) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = subscriptionManager.addAndSyncSubscription(currentUserId, name, url, carrierGroup, autoUpdate, hours)
            _isBusy.value = false
            res.onSuccess { count ->
                VPNManager.appendLog(LogLevel.SUCCESS, "Subscription", "Added '$name' with $count nodes")
                _bannerMessage.value = "Synced $count servers from $name"
            }.onFailure { err ->
                VPNManager.appendLog(LogLevel.ERROR, "Subscription", "Sync failed: ${err.localizedMessage}")
                _bannerMessage.value = err.localizedMessage ?: "Failed to fetch subscription"
            }
        }
    }

    fun refreshSubscription(sub: UserSubscription) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = subscriptionManager.updateSubscription(currentUserId, sub)
            _isBusy.value = false
            res.onSuccess { count ->
                _bannerMessage.value = "Updated ${sub.name}: $count servers"
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Subscription refresh failed"
            }
        }
    }

    fun syncPublishedSubscription(sub: PublishedSubscription) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = subscriptionManager.fetchAndParseSubscription(sub.url, sub.folderId)
            res.onSuccess { configs ->
                configs.forEachIndexed { idx, cfg ->
                    serverRepository.saveUserConfig(
                        currentUserId,
                        cfg.copy(id = "pub_${sub.id}_$idx", folderId = sub.folderId)
                    )
                }
                _bannerMessage.value = "Imported ${configs.size} servers from ${sub.name}"
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Failed to sync subscription"
            }
            _isBusy.value = false
        }
    }

    fun refreshAllSubscriptions() {
        val subs = userSubscriptions.value
        if (subs.isEmpty()) {
            _bannerMessage.value = "No subscriptions to update."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            var updated = 0
            subs.forEach { sub ->
                if (subscriptionManager.updateSubscription(currentUserId, sub).isSuccess) {
                    updated++
                }
            }
            _isBusy.value = false
            _bannerMessage.value = "Updated $updated of ${subs.size} subscription(s)."
        }
    }

    fun toggleSubscriptionAutoUpdate(sub: UserSubscription) {
        viewModelScope.launch {
            subscriptionManager.updateSubscription(
                currentUserId,
                sub.copy(autoUpdate = !sub.autoUpdate)
            )
        }
    }

    fun deleteSubscription(subId: String) {
        viewModelScope.launch {
            subscriptionManager.deleteSubscription(currentUserId, subId)
        }
    }

    fun clearLogs() {
        VPNManager.clearLogs()
        viewModelScope.launch(Dispatchers.IO) {
            dbHelper.vpnLogDao().clearAll()
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsDataStore.setThemeMode(mode) }
    }

    fun setLanguage(lang: String) {
        viewModelScope.launch {
            settingsDataStore.setLanguage(lang)
            if (isCloudSignedIn) {
                authRepository.updatePreferredLanguage(currentUserId, lang)
            }
            launch(Dispatchers.IO) {
                val deviceId = settingsDataStore.getOrCreateDeviceId()
                serverRepository.registerDevicePresence(deviceId, BuildConfig.VERSION_NAME, lang)
            }
        }
    }

    fun setNavStyle(style: NavStyle) {
        viewModelScope.launch { settingsDataStore.setNavStyle(style) }
    }

    fun setShowPublicIp(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setShowPublicIp(enabled)
            if (enabled && _publicIpInfo.value == null) {
                checkPublicIp()
            }
        }
    }

    fun checkPublicIp() {
        viewModelScope.launch {
            _isRunningTool.value = true
            VPNManager.fetchPublicIpInfo(settings.value)
                .onSuccess { info ->
                    _publicIpInfo.value = info
                    _bannerMessage.value = "Public IP: ${info.ip}" +
                        if (info.country.isNotBlank()) " (${info.country})" else ""
                }
                .onFailure { err ->
                    _bannerMessage.value = err.localizedMessage ?: "Failed to resolve public IP"
                }
            _isRunningTool.value = false
        }
    }

    fun runSpeedTest() {
        viewModelScope.launch {
            _isRunningTool.value = true
            VPNManager.runSpeedTest(settings.value)
                .onSuccess { res ->
                    _speedTestResult.value = res
                    _bannerMessage.value = "${res.serverLabel}: ↓ ${VPNManager.formatSpeed(res.downloadBps)} • ${res.latencyMs}ms"
                }
                .onFailure { err ->
                    _bannerMessage.value = err.localizedMessage ?: "Speed test failed"
                }
            _isRunningTool.value = false
        }
    }

    fun clearCache(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            val cleared = VPNManager.clearAppCache(context.applicationContext)
            _bannerMessage.value = "Cleared ${VPNManager.formatBytes(cleared)} from cache"
        }
    }

    fun setTunMode(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setTunMode(enabled) }
    }

    fun setLocalPorts(socksPort: Int, httpPort: Int) {
        viewModelScope.launch { settingsDataStore.setLocalPorts(socksPort, httpPort) }
    }

    fun setBypassLan(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setBypassLan(enabled) }
    }

    fun setIpv6Enabled(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setIpv6Enabled(enabled) }
    }

    fun setAutoRoute(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setAutoRoute(enabled) }
    }

    fun setAutoReconnect(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setAutoReconnect(enabled) }
    }

    fun setNetworkMonitoring(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setNetworkMonitoring(enabled) }
    }

    fun setConnectionTimeoutSec(seconds: Int) {
        viewModelScope.launch { settingsDataStore.setConnectionTimeoutSec(seconds) }
    }

    fun setLogLevel(level: String) {
        viewModelScope.launch { settingsDataStore.setLogLevel(level) }
    }

    fun setAllowInsecureTls(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setAllowInsecureTls(enabled) }
    }

    fun setDns(primary: String, secondary: String) {
        viewModelScope.launch { settingsDataStore.setDnsServers(primary, secondary) }
    }

    fun setRemoteDns(remoteDns: String) {
        viewModelScope.launch { settingsDataStore.setRemoteDns(remoteDns) }
    }

    fun setFakeDns(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setFakeDns(enabled) }
    }

    fun setDnsRouting(enabled: Boolean) {
        viewModelScope.launch { settingsDataStore.setDnsRouting(enabled) }
    }

    fun setRouteMode(mode: RouteMode) {
        viewModelScope.launch { settingsDataStore.setRouteMode(mode) }
    }

    fun toggleDisallowedApp(packageName: String) {
        viewModelScope.launch { settingsDataStore.toggleDisallowedApp(packageName) }
    }

    fun setPreferredProtocol(protocol: String) {
        viewModelScope.launch { settingsDataStore.setPreferredProtocol(protocol) }
    }

    fun showBanner(message: String) {
        _bannerMessage.value = message
    }

    fun consumeBanner() {
        _bannerMessage.value = null
    }

    companion object {
        private const val TAG = "MainVM"
    }
}
