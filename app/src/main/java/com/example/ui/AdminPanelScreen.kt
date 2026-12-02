package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import com.example.model.Announcement
import com.example.model.PublishedSubscription
import com.example.model.ServerFolder
import com.example.model.VpnProtocol
import com.example.model.VpnSecurity
import com.example.model.VpnServerConfig
import com.example.model.VpnTransport
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ErrorBg
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.KhmerFontFamily
import com.example.ui.theme.MintContainer
import com.example.ui.theme.MintSurface
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftBorder
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusAmberBg
import com.example.ui.theme.TextDark
import com.example.ui.theme.TextMuted
import com.example.vpn.ConfigurationParser
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminPanelScreen(
    adminViewModel: AdminViewModel,
    language: String = "en",
    onConnectCloudSync: () -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val isKm = language == "km"
    val folders by adminViewModel.folders.collectAsStateWithLifecycle()
    val servers by adminViewModel.servers.collectAsStateWithLifecycle()
    val subscriptions by adminViewModel.subscriptions.collectAsStateWithLifecycle()
    val announcements by adminViewModel.announcements.collectAsStateWithLifecycle()
    val isCloudSyncActive by adminViewModel.isCloudSyncActive.collectAsStateWithLifecycle()
    val appUserCount by adminViewModel.appUserCount.collectAsStateWithLifecycle()
    val statusMsg by adminViewModel.statusMessage.collectAsStateWithLifecycle()
    val isBusy by adminViewModel.isBusy.collectAsStateWithLifecycle()

    var tabIndex by remember { mutableIntStateOf(0) }
    var editingServer by remember { mutableStateOf<VpnServerConfig?>(null) }
    var showCreateServer by remember { mutableStateOf(false) }
    var showImportSystemServers by remember { mutableStateOf(false) }
    var showCreateFolder by remember { mutableStateOf(false) }
    var showCreateSub by remember { mutableStateOf(false) }
    var editingAnnouncement by remember { mutableStateOf<Announcement?>(null) }
    var showCreateAnnouncement by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (isKm) "ផ្ទាំងគ្រប់គ្រង Admin Panel" else "JVC Admin Panel",
                        fontFamily = if (isKm) KhmerFontFamily else null,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("admin_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = PureWhite)
            )
        },
        containerColor = MintSurface
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (isBusy) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = EmeraldPrimary
                )
            }

            if (statusMsg != null) {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, EmeraldPrimary)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(statusMsg.orEmpty(), color = TextDark, modifier = Modifier.weight(1f))
                        TextButton(onClick = { adminViewModel.consumeStatus() }) { Text("OK") }
                    }
                }
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, if (isCloudSyncActive) EmeraldPrimary.copy(alpha = 0.4f) else StatusAmber.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MintContainer,
                            modifier = Modifier.testTag("admin_user_count_badge")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Group,
                                    contentDescription = "App users",
                                    tint = EmeraldDeep,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (isKm) "អ្នកប្រើប្រាស់ក្នុង App: $appUserCount" else "App Users: $appUserCount",
                                    fontFamily = if (isKm) KhmerFontFamily else null,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = EmeraldDeep
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (isCloudSyncActive) Icons.Default.CloudDone else Icons.Default.CloudOff,
                                contentDescription = null,
                                tint = if (isCloudSyncActive) EmeraldPrimary else StatusAmber,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = when {
                                    isCloudSyncActive && isKm -> "Cloud Sync ដំណើរការ (ផ្ញើទៅអ្នកប្រើគ្រប់គ្នា)"
                                    isCloudSyncActive -> "Cloud Sync Active • Updates reach all users"
                                    isKm -> "ភ្ជាប់ Google Admin ដើម្បីផ្ញើ Server ទៅអ្នកប្រើគ្រប់គ្នា"
                                    else -> "Connect Cloud Sync (sovannloch@gmail.com) to update all users"
                                },
                                fontFamily = if (isKm) KhmerFontFamily else null,
                                fontSize = 11.sp,
                                color = if (isCloudSyncActive) EmeraldDeep else TextDark
                            )
                        }
                    }

                    Spacer(Modifier.width(8.dp))

                    if (isCloudSyncActive) {
                        OutlinedButton(
                            onClick = { adminViewModel.syncLocalToCloud() },
                            border = BorderStroke(1.dp, EmeraldPrimary),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldDeep),
                            modifier = Modifier.testTag("admin_sync_now_btn")
                        ) {
                            Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isKm) "Sync" else "Sync", fontSize = 12.sp)
                        }
                    } else {
                        Button(
                            onClick = onConnectCloudSync,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = StatusAmberBg,
                                contentColor = TextDark
                            ),
                            border = BorderStroke(1.dp, StatusAmber),
                            modifier = Modifier.testTag("admin_connect_cloud_btn")
                        ) {
                            Text(
                                text = if (isKm) "ភ្ជាប់ Cloud" else "Connect",
                                fontFamily = if (isKm) KhmerFontFamily else null,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            TabRow(selectedTabIndex = tabIndex, containerColor = PureWhite) {
                Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("Servers (${servers.size})", fontSize = 12.sp, maxLines = 1) })
                Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("Folders (${folders.size})", fontSize = 12.sp, maxLines = 1) })
                Tab(selected = tabIndex == 2, onClick = { tabIndex = 2 }, text = { Text("Subs (${subscriptions.size})", fontSize = 12.sp, maxLines = 1) })
                Tab(
                    selected = tabIndex == 3,
                    onClick = { tabIndex = 3 },
                    modifier = Modifier.testTag("admin_tab_announcements"),
                    text = {
                        Text(
                            if (isKm) "ប្រកាស (${announcements.size})" else "Notices (${announcements.size})",
                            fontFamily = if (isKm) KhmerFontFamily else null,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                )
            }

            when (tabIndex) {
                0 -> {
                    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { showCreateServer = true },
                                modifier = Modifier.weight(1f).testTag("admin_add_server_btn"),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = PureWhite)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    if (isKm) "បន្ថែម Server" else "Add Server",
                                    fontFamily = if (isKm) KhmerFontFamily else null,
                                    fontSize = 13.sp
                                )
                            }
                            OutlinedButton(
                                onClick = { showImportSystemServers = true },
                                modifier = Modifier.weight(1f).testTag("admin_import_servers_btn"),
                                border = BorderStroke(1.dp, EmeraldPrimary),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldDeep)
                            ) {
                                Icon(Icons.Default.UploadFile, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    if (isKm) "នាំចូល System" else "Import System",
                                    fontFamily = if (isKm) KhmerFontFamily else null,
                                    fontSize = 13.sp
                                )
                            }
                        }

                        if (servers.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(
                                    onClick = {
                                        val exported = servers.joinToString("\n") { ConfigurationParser.buildShareUri(it) }
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("JVC System Servers", exported))
                                        adminViewModel.notifyStatus(
                                            if (isKm) "បានចម្លង System Server ចំនួន ${servers.size}"
                                            else "Copied ${servers.size} system server URI(s) to clipboard"
                                        )
                                    }
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (isKm) "ចម្លង System Server ទាំងអស់" else "Copy All System Servers")
                                }
                            }
                        } else {
                            Spacer(Modifier.height(10.dp))
                        }

                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = 24.dp)
                        ) {
                            items(servers, key = { it.id }) { srv ->
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                                    border = BorderStroke(1.dp, SoftBorder)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(srv.name, fontWeight = FontWeight.Bold, color = TextDark)
                                            Text(
                                                "${srv.carrierGroup} • ${srv.protocol} • ${srv.host}:${srv.port} • ${srv.tier.uppercase()}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = TextMuted
                                            )
                                        }
                                        Switch(
                                            checked = srv.enabled,
                                            onCheckedChange = { adminViewModel.toggleServerEnabled(srv.id, it) }
                                        )
                                        IconButton(onClick = { editingServer = srv }) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit server", tint = EmeraldPrimary)
                                        }
                                        IconButton(
                                            onClick = { adminViewModel.deleteServer(srv.id) },
                                            modifier = Modifier.testTag("admin_delete_server_${srv.id}")
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete server", tint = ErrorCrimson)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                        Button(
                            onClick = { showCreateFolder = true },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = PureWhite)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Create Server Folder")
                        }
                        Spacer(Modifier.height(10.dp))
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(folders, key = { it.id }) { f ->
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                                    border = BorderStroke(1.dp, SoftBorder)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(f.name, fontWeight = FontWeight.Bold, color = TextDark)
                                            Text("Carrier tag: ${f.carrierTag} • Order ${f.sortOrder}", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                                        }
                                        Switch(
                                            checked = f.enabled,
                                            onCheckedChange = { adminViewModel.saveFolder(f.copy(enabled = it)) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                        Button(
                            onClick = { showCreateSub = true },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = PureWhite)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Publish Subscription Feed")
                        }
                        Spacer(Modifier.height(10.dp))
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(subscriptions, key = { it.id }) { sub ->
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                                    border = BorderStroke(1.dp, SoftBorder)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(sub.name, fontWeight = FontWeight.Bold, color = TextDark)
                                            Text(sub.url, style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                                        }
                                        IconButton(onClick = { adminViewModel.deletePublishedSubscription(sub.id) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = ErrorCrimson)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                3 -> {
                    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                        Button(
                            onClick = { showCreateAnnouncement = true },
                            modifier = Modifier.fillMaxWidth().testTag("admin_add_announcement_btn"),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = PureWhite)
                        ) {
                            Icon(Icons.Default.Campaign, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (isKm) "បង្កើតការប្រកាសថ្មី" else "Create Announcement",
                                fontFamily = if (isKm) KhmerFontFamily else null
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        if (announcements.isEmpty()) {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = PureWhite),
                                border = BorderStroke(1.dp, SoftBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (isKm) "មិនទាន់មានសេចក្តីប្រកាសនៅឡើយទេ។ ចុចប៊ូតុងខាងលើដើម្បីប្រកាសទៅអ្នកប្រើប្រាស់ទាំងអស់។"
                                    else "No announcements yet. Tap above to broadcast a notice to all users.",
                                    color = TextMuted,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(bottom = 24.dp)
                            ) {
                                items(announcements, key = { it.id }) { ann ->
                                    val badgeBg = when (ann.priority) {
                                        "urgent" -> ErrorBg
                                        "warning" -> StatusAmberBg
                                        else -> MintContainer
                                    }
                                    val badgeFg = when (ann.priority) {
                                        "urgent" -> ErrorCrimson
                                        "warning" -> StatusAmber
                                        else -> EmeraldDeep
                                    }
                                    Card(
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                                        border = BorderStroke(1.dp, SoftBorder)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(50),
                                                    color = badgeBg
                                                ) {
                                                    Text(
                                                        text = ann.priority.uppercase(),
                                                        color = badgeFg,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 10.sp,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                    )
                                                }
                                                Text(ann.title, fontWeight = FontWeight.Bold, color = TextDark)
                                                Text(ann.message, style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                                            }
                                            Switch(
                                                checked = ann.enabled,
                                                onCheckedChange = { adminViewModel.toggleAnnouncementEnabled(ann.id, it) }
                                            )
                                            IconButton(onClick = { editingAnnouncement = ann }) {
                                                Icon(Icons.Default.Edit, contentDescription = "Edit announcement", tint = EmeraldPrimary)
                                            }
                                            IconButton(
                                                onClick = { adminViewModel.deleteAnnouncement(ann.id) },
                                                modifier = Modifier.testTag("admin_delete_announcement_${ann.id}")
                                            ) {
                                                Icon(Icons.Default.Delete, contentDescription = "Delete announcement", tint = ErrorCrimson)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateAnnouncement || editingAnnouncement != null) {
        AdminAnnouncementDialog(
            existing = editingAnnouncement,
            isKm = isKm,
            onSave = { ann ->
                adminViewModel.saveAnnouncement(ann)
                showCreateAnnouncement = false
                editingAnnouncement = null
            },
            onDismiss = {
                showCreateAnnouncement = false
                editingAnnouncement = null
            }
        )
    }

    if (showCreateServer || editingServer != null) {
        AdminServerDialog(
            existing = editingServer,
            folders = folders,
            onSave = { srv ->
                adminViewModel.saveServer(srv)
                showCreateServer = false
                editingServer = null
            },
            onDismiss = {
                showCreateServer = false
                editingServer = null
            }
        )
    }

    if (showImportSystemServers) {
        AdminImportSystemServersDialog(
            folders = folders,
            isKm = isKm,
            onImportText = { raw, folderId, carrier, tier ->
                adminViewModel.importSystemServersFromText(raw, folderId, carrier, tier)
                showImportSystemServers = false
            },
            onImportSubUrl = { url, folderId, carrier, tier ->
                adminViewModel.importSystemSubscriptionUrl(url, folderId, carrier, tier)
                showImportSystemServers = false
            },
            onDismiss = { showImportSystemServers = false }
        )
    }

    if (showCreateFolder) {
        var name by remember { mutableStateOf("") }
        var tag by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateFolder = false },
            title = { Text("New Server Folder", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Folder Name") }, singleLine = true)
                    OutlinedTextField(value = tag, onValueChange = { tag = it }, label = { Text("Carrier Tag (e.g. Metfone, Smart)") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            adminViewModel.saveFolder(
                                ServerFolder(
                                    name = name.trim(),
                                    carrierTag = tag.trim().ifEmpty { name.trim() },
                                    sortOrder = (folders.size + 1).toLong(),
                                    enabled = true
                                )
                            )
                            showCreateFolder = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = PureWhite)
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreateFolder = false }) { Text("Cancel") } }
        )
    }

    if (showCreateSub) {
        var subName by remember { mutableStateOf("") }
        var subUrl by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateSub = false },
            title = { Text("Publish Subscription URL", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = subName, onValueChange = { subName = it }, label = { Text("Feed Name") }, singleLine = true)
                    OutlinedTextField(value = subUrl, onValueChange = { subUrl = it }, label = { Text("HTTPS URL") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (subName.isNotBlank() && subUrl.trim().startsWith("http")) {
                            adminViewModel.savePublishedSubscription(
                                PublishedSubscription(
                                    name = subName.trim(),
                                    url = subUrl.trim(),
                                    folderId = folders.firstOrNull()?.id ?: "other",
                                    enabled = true,
                                    autoUpdateHours = 24L
                                )
                            )
                            showCreateSub = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = PureWhite)
                ) { Text("Publish") }
            },
            dismissButton = { TextButton(onClick = { showCreateSub = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun AdminServerDialog(
    existing: VpnServerConfig?,
    folders: List<ServerFolder>,
    onSave: (VpnServerConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var host by remember { mutableStateOf(existing?.host ?: "") }
    var port by remember { mutableStateOf((existing?.port ?: 443L).toString()) }
    var uuid by remember { mutableStateOf(existing?.uuid ?: "") }
    var countryCode by remember { mutableStateOf(existing?.countryCode ?: "SG") }
    var protocol by remember { mutableStateOf(existing?.protocolEnum ?: VpnProtocol.VLESS) }
    var transport by remember { mutableStateOf(existing?.transportEnum ?: VpnTransport.WS) }
    var security by remember { mutableStateOf(existing?.securityEnum ?: VpnSecurity.TLS) }
    var tier by remember { mutableStateOf(existing?.tier ?: "free") }
    var selectedFolder by remember {
        mutableStateOf(
            folders.firstOrNull { it.id == existing?.folderId }
                ?: folders.firstOrNull()
                ?: ServerFolder(id = "metfone", name = "Metfone", carrierTag = "Metfone")
        )
    }
    var wsPath by remember { mutableStateOf(existing?.wsPath ?: "/vless") }
    var sni by remember { mutableStateOf(existing?.sni ?: "") }
    var publicKey by remember { mutableStateOf(existing?.publicKey ?: "") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Publish VPN Server" else "Edit VPN Server", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Server Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Host / IP") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = port, onValueChange = { port = it.filter(Char::isDigit) }, label = { Text("Port") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = countryCode, onValueChange = { countryCode = it.uppercase().take(4) }, label = { Text("Country") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = uuid, onValueChange = { uuid = it }, label = { Text("UUID") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                Text("Folder", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val options = if (folders.isNotEmpty()) folders else listOf(
                        ServerFolder(id = "metfone", name = "Metfone", carrierTag = "Metfone"),
                        ServerFolder(id = "cellcard", name = "Cellcard", carrierTag = "Cellcard"),
                        ServerFolder(id = "other", name = "Other", carrierTag = "Other")
                    )
                    options.take(4).forEach { f ->
                        FilterChip(selected = selectedFolder.id == f.id, onClick = { selectedFolder = f }, label = { Text(f.name) })
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VpnProtocol.entries.forEach { p ->
                        FilterChip(selected = protocol == p, onClick = { protocol = p }, label = { Text(p.label) })
                    }
                    listOf("free", "premium").forEach { t ->
                        FilterChip(selected = tier == t, onClick = { tier = t }, label = { Text(t.uppercase()) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VpnTransport.entries.forEach { tr ->
                        FilterChip(selected = transport == tr, onClick = { transport = tr }, label = { Text(tr.label) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VpnSecurity.entries.forEach { sc ->
                        FilterChip(selected = security == sc, onClick = { security = sc }, label = { Text(sc.label) })
                    }
                }
                if (transport == VpnTransport.WS) {
                    OutlinedTextField(value = wsPath, onValueChange = { wsPath = it }, label = { Text("WebSocket Path") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                if (security != VpnSecurity.NONE) {
                    OutlinedTextField(value = sni, onValueChange = { sni = it }, label = { Text("SNI") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                if (security == VpnSecurity.REALITY) {
                    OutlinedTextField(value = publicKey, onValueChange = { publicKey = it }, label = { Text("Reality Public Key") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                if (errorMsg != null) {
                    Text(errorMsg.orEmpty(), color = ErrorCrimson, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val err = ConfigurationParser.validateManualConfig(name, host, port, uuid, security, publicKey)
                    if (err != null) {
                        errorMsg = err
                        return@Button
                    }
                    onSave(
                        (existing ?: VpnServerConfig()).copy(
                            id = existing?.id?.takeIf { it.isNotBlank() } ?: "srv_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                            name = name.trim(),
                            folderId = selectedFolder.id,
                            carrierGroup = selectedFolder.carrierTag.ifBlank { selectedFolder.name },
                            countryCode = countryCode.ifBlank { "SG" },
                            host = host.trim(),
                            port = port.toLong(),
                            protocol = protocol.name,
                            transport = transport.name,
                            security = security.name,
                            uuid = uuid.trim(),
                            wsPath = if (transport == VpnTransport.WS) wsPath.trim().ifEmpty { "/" } else null,
                            sni = if (security != VpnSecurity.NONE) sni.trim().ifEmpty { null } else null,
                            publicKey = if (security == VpnSecurity.REALITY) publicKey.trim().ifEmpty { null } else null,
                            tier = tier,
                            enabled = existing?.enabled ?: true
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = PureWhite)
            ) { Text("Publish") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun AdminImportSystemServersDialog(
    folders: List<ServerFolder>,
    isKm: Boolean,
    onImportText: (raw: String, folderId: String, carrier: String, tier: String) -> Unit,
    onImportSubUrl: (url: String, folderId: String, carrier: String, tier: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var mode by remember { mutableIntStateOf(0) } // 0 = VLESS/VMess Text, 1 = Subscription URL
    var rawText by remember { mutableStateOf("") }
    var subUrl by remember { mutableStateOf("") }
    var tier by remember { mutableStateOf("free") }
    val folderOptions = remember(folders) {
        if (folders.isNotEmpty()) folders else listOf(
            ServerFolder(id = "metfone", name = "Metfone", carrierTag = "Metfone"),
            ServerFolder(id = "cellcard", name = "Cellcard", carrierTag = "Cellcard"),
            ServerFolder(id = "other", name = "Other", carrierTag = "Other")
        )
    }
    var selectedFolder by remember { mutableStateOf(folderOptions.first()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (isKm) "នាំចូល System Server ទៅអ្នកប្រើប្រាស់" else "Import System Servers for Users",
                fontFamily = if (isKm) KhmerFontFamily else null,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = mode == 0,
                        onClick = { mode = 0; errorMsg = null },
                        label = { Text("VLESS / VMess Links") }
                    )
                    FilterChip(
                        selected = mode == 1,
                        onClick = { mode = 1; errorMsg = null },
                        label = { Text("Sub URL") }
                    )
                }

                if (mode == 0) {
                    OutlinedTextField(
                        value = rawText,
                        onValueChange = { rawText = it; errorMsg = null },
                        label = { Text(if (isKm) "បិទភ្ជាប់ vless://, vmess:// ឬ Base64" else "Paste vless://, vmess://, or Base64") },
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth().testTag("admin_import_text_input")
                    )
                    TextButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = cm.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                            if (clip.isNotBlank()) rawText = clip
                        }
                    ) {
                        Icon(Icons.Default.ContentPaste, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (isKm) "បិទភ្ជាប់ពី Clipboard" else "Paste from Clipboard")
                    }
                } else {
                    OutlinedTextField(
                        value = subUrl,
                        onValueChange = { subUrl = it; errorMsg = null },
                        label = { Text("Subscription HTTPS URL") },
                        placeholder = { Text("https://example.com/sub") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_import_sub_url_input")
                    )
                }

                Text(if (isKm) "ថតគោលដៅ (Folder)" else "Target Folder", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    folderOptions.take(4).forEach { f ->
                        FilterChip(
                            selected = selectedFolder.id == f.id,
                            onClick = { selectedFolder = f },
                            label = { Text(f.name) }
                        )
                    }
                }

                Text(if (isKm) "កម្រិតប្រើប្រាស់ (Tier)" else "Access Tier", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("free", "premium").forEach { t ->
                        FilterChip(
                            selected = tier == t,
                            onClick = { tier = t },
                            label = { Text(t.uppercase()) }
                        )
                    }
                }

                if (errorMsg != null) {
                    Text(errorMsg.orEmpty(), color = ErrorCrimson, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val carrier = selectedFolder.carrierTag.ifBlank { selectedFolder.name }
                    if (mode == 0) {
                        if (rawText.isBlank()) {
                            errorMsg = if (isKm) "សូមបញ្ចូល Link Server" else "Please paste VLESS/VMess links or Base64"
                        } else {
                            onImportText(rawText, selectedFolder.id, carrier, tier)
                        }
                    } else {
                        val trimmedUrl = subUrl.trim()
                        if (!trimmedUrl.startsWith("http://") && !trimmedUrl.startsWith("https://")) {
                            errorMsg = if (isKm) "សូមបញ្ចូល URL ត្រឹមត្រូវ" else "Please enter a valid http/https subscription URL"
                        } else {
                            onImportSubUrl(trimmedUrl, selectedFolder.id, carrier, tier)
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = PureWhite),
                modifier = Modifier.testTag("admin_import_confirm_btn")
            ) {
                Text(if (isKm) "នាំចូលទៅអ្នកប្រើប្រាស់" else "Import for Users")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isKm) "បោះបង់" else "Cancel") }
        }
    )
}

@Composable
private fun AdminAnnouncementDialog(
    existing: Announcement?,
    isKm: Boolean,
    onSave: (Announcement) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var message by remember { mutableStateOf(existing?.message ?: "") }
    var priority by remember { mutableStateOf(existing?.priority ?: "info") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (existing == null) {
                    if (isKm) "បង្កើតការប្រកាសថ្មី" else "Publish Announcement"
                } else {
                    if (isKm) "កែសម្រួលការប្រកាស" else "Edit Announcement"
                },
                fontFamily = if (isKm) KhmerFontFamily else null,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; errorMsg = null },
                    label = { Text(if (isKm) "ចំណងជើងការប្រកាស" else "Announcement Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("admin_announcement_title_input")
                )
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it; errorMsg = null },
                    label = { Text(if (isKm) "ខ្លឹមសារការប្រកាស" else "Message to all users") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth().testTag("admin_announcement_message_input")
                )
                Text(if (isKm) "កម្រិតអាទិភាព" else "Priority", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("info", "warning", "urgent").forEach { level ->
                        FilterChip(
                            selected = priority == level,
                            onClick = { priority = level },
                            label = { Text(level.uppercase()) }
                        )
                    }
                }
                if (errorMsg != null) {
                    Text(errorMsg.orEmpty(), color = ErrorCrimson, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isBlank() || message.isBlank()) {
                        errorMsg = if (isKm) "សូមបញ្ចូលចំណងជើង និងខ្លឹមសារ" else "Title and message are required"
                        return@Button
                    }
                    onSave(
                        (existing ?: Announcement()).copy(
                            id = existing?.id?.takeIf { it.isNotBlank() }
                                ?: "ann_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                            title = title.trim(),
                            message = message.trim(),
                            priority = priority,
                            enabled = existing?.enabled ?: true
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = PureWhite),
                modifier = Modifier.testTag("admin_announcement_save_btn")
            ) {
                Text(if (isKm) "ផ្សាយការប្រកាស" else "Publish")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isKm) "បោះបង់" else "Cancel") }
        }
    )
}

