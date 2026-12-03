package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AdminRepository
import com.example.data.SubscriptionManager
import com.example.data.unwrapFirestoreError
import com.example.model.Announcement
import com.example.model.ConfigSourceType
import com.example.model.PublishedSubscription
import com.example.model.ServerFolder
import com.example.model.UserProfile
import com.example.model.VpnServerConfig
import com.example.vpn.ConfigurationParser
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class AdminViewModel(
    private val adminRepository: AdminRepository,
    private val subscriptionManager: SubscriptionManager
) : ViewModel() {

    val isCloudSyncActive: StateFlow<Boolean> = adminRepository.cloudAdminActiveFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), adminRepository.isCloudAdminActive())

    val appUserCount: StateFlow<Int> = adminRepository.observeAppUserCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 1)

    val folders: StateFlow<List<ServerFolder>> = isCloudSyncActive
        .flatMapLatest {
            adminRepository.observeAllFolders()
                .catch { error -> unwrapFirestoreError(error); emit(emptyList()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val servers: StateFlow<List<VpnServerConfig>> = isCloudSyncActive
        .flatMapLatest {
            adminRepository.observeAllServers()
                .catch { error -> unwrapFirestoreError(error); emit(emptyList()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val subscriptions: StateFlow<List<PublishedSubscription>> = isCloudSyncActive
        .flatMapLatest {
            adminRepository.observeAllSubscriptions()
                .catch { error -> unwrapFirestoreError(error); emit(emptyList()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val announcements: StateFlow<List<Announcement>> = isCloudSyncActive
        .flatMapLatest {
            adminRepository.observeAllAnnouncements()
                .catch { error -> unwrapFirestoreError(error); emit(emptyList()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val users: StateFlow<List<UserProfile>> = isCloudSyncActive
        .flatMapLatest {
            adminRepository.observeAllUsers()
                .catch { error -> unwrapFirestoreError(error); emit(emptyList()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    init {
        viewModelScope.launch {
            if (adminRepository.isCloudAdminActive()) {
                adminRepository.ensureDefaultFoldersExist()
            }
        }
    }

    fun isAuthorizedAdmin(): Boolean = adminRepository.isCloudAdminActive()

    private fun cloudSuffix(): String = if (isCloudSyncActive.value) {
        " • Synced to all app users"
    } else {
        " (HTTP 403 Forbidden: Admin verification required)"
    }

    fun syncLocalToCloud() {
        viewModelScope.launch {
            _isBusy.value = true
            adminRepository.syncLocalSystemToCloud()
                .onSuccess { count ->
                    _statusMessage.value = "Cloud Sync active: $count server(s) pushed to all app users."
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Cloud sync failed."
                }
            _isBusy.value = false
        }
    }

    fun saveFolder(folder: ServerFolder) {
        viewModelScope.launch {
            adminRepository.saveFolder(folder)
                .onSuccess { _statusMessage.value = "Folder '${folder.name}' saved${cloudSuffix()}" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to save folder" }
        }
    }

    fun saveServer(server: VpnServerConfig) {
        viewModelScope.launch {
            adminRepository.saveServer(server)
                .onSuccess { _statusMessage.value = "Saved server '${server.name}'${cloudSuffix()}" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to publish server" }
        }
    }

    fun importSystemServersFromText(
        rawText: String,
        folderId: String,
        carrierGroup: String,
        tier: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val parsed = ConfigurationParser.parseBatch(
                rawContent = rawText,
                sourceType = ConfigSourceType.PUBLISHED,
                defaultCarrierGroup = carrierGroup,
                defaultFolderId = folderId
            )
            if (parsed.isEmpty()) {
                _isBusy.value = false
                _statusMessage.value = "No valid VLESS, VMess, Trojan, or Shadowsocks nodes found in pasted text."
                return@launch
            }
            adminRepository.importSystemServers(parsed, folderId, carrierGroup, tier)
                .onSuccess { count ->
                    _statusMessage.value = "Imported $count system server(s) to $carrierGroup ($tier)${cloudSuffix()}"
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to import system servers."
                }
            _isBusy.value = false
        }
    }

    fun importSystemSubscriptionUrl(
        url: String,
        folderId: String,
        carrierGroup: String,
        tier: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val fetched = subscriptionManager.fetchAndParseSubscription(url, folderId)
            fetched.onSuccess { configs ->
                if (configs.isEmpty()) {
                    _statusMessage.value = "Subscription returned 0 valid VPN servers."
                } else {
                    adminRepository.importSystemServers(configs, folderId, carrierGroup, tier)
                        .onSuccess { count ->
                            _statusMessage.value = "Imported $count system server(s) from subscription${cloudSuffix()}"
                        }
                        .onFailure { err ->
                            _statusMessage.value = err.localizedMessage ?: "Failed to save imported servers."
                        }
                }
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Failed to fetch subscription URL."
            }
            _isBusy.value = false
        }
    }

    fun toggleServerEnabled(serverId: String, enabled: Boolean) {
        viewModelScope.launch {
            adminRepository.toggleServerEnabled(serverId, enabled)
        }
    }

    fun deleteServer(serverId: String) {
        viewModelScope.launch {
            adminRepository.deleteServer(serverId)
                .onSuccess { _statusMessage.value = "Server removed${cloudSuffix()}" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to delete server" }
        }
    }

    fun savePublishedSubscription(sub: PublishedSubscription) {
        viewModelScope.launch {
            adminRepository.savePublishedSubscription(sub)
                .onSuccess { _statusMessage.value = "Subscription '${sub.name}' published to all users" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to publish subscription" }
        }
    }

    fun deletePublishedSubscription(subId: String) {
        viewModelScope.launch {
            adminRepository.deletePublishedSubscription(subId)
        }
    }

    fun saveAnnouncement(announcement: Announcement) {
        viewModelScope.launch {
            adminRepository.saveAnnouncement(announcement)
                .onSuccess { _statusMessage.value = "Announcement '${announcement.title}' published${cloudSuffix()}" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to publish announcement" }
        }
    }

    fun toggleAnnouncementEnabled(announcementId: String, enabled: Boolean) {
        viewModelScope.launch {
            adminRepository.toggleAnnouncementEnabled(announcementId, enabled)
        }
    }

    fun deleteAnnouncement(announcementId: String) {
        viewModelScope.launch {
            adminRepository.deleteAnnouncement(announcementId)
                .onSuccess { _statusMessage.value = "Announcement removed${cloudSuffix()}" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to delete announcement" }
        }
    }

    fun updateUserAccess(targetUserId: String, planTier: String, accountStatus: String) {
        viewModelScope.launch {
            adminRepository.updateUserAccess(targetUserId, planTier, accountStatus, null)
                .onSuccess { _statusMessage.value = "Updated user access ($planTier / $accountStatus)" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to update user" }
        }
    }

    fun notifyStatus(message: String) {
        _statusMessage.value = message
    }

    fun consumeStatus() {
        _statusMessage.value = null
    }
}
