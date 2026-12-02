package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AdminRepository
import com.example.data.unwrapFirestoreError
import com.example.model.PublishedSubscription
import com.example.model.ServerFolder
import com.example.model.UserProfile
import com.example.model.VpnServerConfig
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AdminViewModel(
    private val adminRepository: AdminRepository
) : ViewModel() {

    val folders: StateFlow<List<ServerFolder>> = adminRepository.observeAllFolders()
        .catch { error -> unwrapFirestoreError(error); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val servers: StateFlow<List<VpnServerConfig>> = adminRepository.observeAllServers()
        .catch { error -> unwrapFirestoreError(error); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val users: StateFlow<List<UserProfile>> = adminRepository.observeAllUsers()
        .catch { error -> unwrapFirestoreError(error); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val subscriptions: StateFlow<List<PublishedSubscription>> = adminRepository.observeAllSubscriptions()
        .catch { error -> unwrapFirestoreError(error); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    init {
        viewModelScope.launch {
            adminRepository.ensureDefaultFoldersExist()
        }
    }

    fun saveFolder(folder: ServerFolder) {
        viewModelScope.launch {
            adminRepository.saveFolder(folder)
                .onSuccess { _statusMessage.value = "Folder '${folder.name}' saved" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to save folder" }
        }
    }

    fun saveServer(server: VpnServerConfig) {
        viewModelScope.launch {
            adminRepository.saveServer(server)
                .onSuccess { _statusMessage.value = "Published server '${server.name}'" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to publish server" }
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
                .onSuccess { _statusMessage.value = "Server removed" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to delete server" }
        }
    }

    fun savePublishedSubscription(sub: PublishedSubscription) {
        viewModelScope.launch {
            adminRepository.savePublishedSubscription(sub)
                .onSuccess { _statusMessage.value = "Subscription '${sub.name}' published" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to publish subscription" }
        }
    }

    fun deletePublishedSubscription(subId: String) {
        viewModelScope.launch {
            adminRepository.deletePublishedSubscription(subId)
        }
    }

    fun updateUserAccess(userId: String, planTier: String, accountStatus: String, expiresAt: Timestamp?) {
        viewModelScope.launch {
            adminRepository.updateUserAccess(userId, planTier, accountStatus, expiresAt)
                .onSuccess { _statusMessage.value = "Updated user account access" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to update user" }
        }
    }

    fun consumeStatus() {
        _statusMessage.value = null
    }
}
