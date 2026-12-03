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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentCopy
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
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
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
import com.example.model.Announcement
import com.example.model.PublishedSubscription
import com.example.model.ServerFolder
import com.example.model.VpnServerConfig
import com.example.ui.theme.KhmerFontFamily
import com.example.ui.theme.LocalJvcColors
import com.example.vpn.ConfigurationParser

@Composable
fun AdminAccessDeniedScreen(
    language: String = "en",
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val colors = MaterialTheme.colorScheme
    val isKm = language == "km"
    Scaffold(
        containerColor = colors.background,
        modifier = Modifier.testTag("admin_access_denied")
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.Block,
                contentDescription = "Access Denied",
                tint = colors.error,
                modifier = Modifier.size(64.dp)
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = if (isKm) "403 • ការចូលប្រើត្រូវបានបដិសេធ" else "403 • Access Denied",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = colors.error
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (isKm) {
                    "Admin Panel ត្រូវការការផ្ទៀងផ្ទាត់សិទ្ធិអ្នកគ្រប់គ្រងពីម៉ាស៊ីនមេ (Server RBAC)។"
                } else {
                    "Administrator role verified by the server is required to access this route."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant
            )
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = onBack,
                modifier = Modifier.testTag("admin_denied_back_btn"),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary)
            ) {
                Text(if (isKm) "ត្រឡប់ក្រោយ" else "Return")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminPanelScreen(
    adminViewModel: AdminViewModel,
    language: String = "en",
    isAuthorizedAdmin: Boolean = true,
    onConnectCloudSync: () -> Unit = {},
    onLogoutAdmin: () -> Unit = {},
    onBack: () -> Unit
) {
    if (!isAuthorizedAdmin || !adminViewModel.isAuthorizedAdmin()) {
        AdminAccessDeniedScreen(language = language, onBack = onBack)
        return
    }

    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val extra = LocalJvcColors.current
    val isKm = language == "km"
    val folders by adminViewModel.folders.collectAsStateWithLifecycle()
    val servers by adminViewModel.servers.collectAsStateWithLifecycle()
    val subscriptions by adminViewModel.subscriptions.collectAsStateWithLifecycle()
    val announcements by adminViewModel.announcements.collectAsStateWithLifecycle()
    val users by adminViewModel.users.collectAsStateWithLifecycle()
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
                actions = {
                    IconButton(
                        onClick = onLogoutAdmin,
                        modifier = Modifier.testTag("admin_logout_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                            contentDescription = "Admin Logout",
                            tint = colors.error
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.surface)
            )
        },
        containerColor = colors.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (isBusy) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.primary
                )
            }

            if (statusMsg != null) {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    border = BorderStroke(1.dp, colors.primary)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(statusMsg.orEmpty(), color = colors.onSurface, modifier = Modifier.weight(1f))
                        TextButton(onClick = { adminViewModel.consumeStatus() }) { Text("OK") }
                    }
                }
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = colors.surface),
                border = BorderStroke(1.dp, if (isCloudSyncActive) colors.primary.copy(alpha = 0.4f) else extra.warning.copy(alpha = 0.5f))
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
                            color = colors.primaryContainer,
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
                                    tint = colors.onPrimaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (isKm) "អ្នកប្រើប្រាស់ក្នុង App: $appUserCount" else "App Users: $appUserCount",
                                    fontFamily = if (isKm) KhmerFontFamily else null,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = colors.onPrimaryContainer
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
                                tint = if (isCloudSyncActive) colors.primary else extra.warning,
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
                                color = if (isCloudSyncActive) colors.onPrimaryContainer else colors.onSurface
                            )
                        }
                    }

                    Spacer(Modifier.width(8.dp))

                    if (isCloudSyncActive) {
                        OutlinedButton(
                            onClick = { adminViewModel.syncLocalToCloud() },
                            border = BorderStroke(1.dp, colors.primary),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primary),
                            modifier = Modifier.testTag("admin_sync_now_btn")
                        ) {
                            Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sync", fontSize = 12.sp)
                        }
                    } else {
                        Button(
                            onClick = onConnectCloudSync,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = extra.warningBg,
                                contentColor = extra.warning
                            ),
                            border = BorderStroke(1.dp, extra.warning),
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

            ScrollableTabRow(
                selectedTabIndex = tabIndex,
                containerColor = colors.surface,
                edgePadding = 8.dp
            ) {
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
                Tab(
                    selected = tabIndex == 4,
                    onClick = { tabIndex = 4 },
                    modifier = Modifier.testTag("admin_tab_users"),
                    text = {
                        Text(
                            if (isKm) "អ្នកប្រើ (${users.size})" else "Users (${users.size})",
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
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary)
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
                                border = BorderStroke(1.dp, colors.primary),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primary)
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
                                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                                    border = BorderStroke(1.dp, extra.cardBorder)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(srv.name, fontWeight = FontWeight.Bold, color = colors.onSurface)
                                            Text(
                                                "${srv.carrierGroup} • ${srv.protocol} • ${srv.host}:${srv.port} • ${srv.tier.uppercase()}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = colors.onSurfaceVariant
                                            )
                                        }
                                        Switch(
                                            checked = srv.enabled,
                                            onCheckedChange = { adminViewModel.toggleServerEnabled(srv.id, it) }
                                        )
                                        IconButton(onClick = { editingServer = srv }) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit server", tint = colors.primary)
                                        }
                                        IconButton(
                                            onClick = { adminViewModel.deleteServer(srv.id) },
                                            modifier = Modifier.testTag("admin_delete_server_${srv.id}")
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete server", tint = colors.error)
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
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary)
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
                                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                                    border = BorderStroke(1.dp, extra.cardBorder)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(f.name, fontWeight = FontWeight.Bold, color = colors.onSurface)
                                            Text("Carrier tag: ${f.carrierTag} • Order ${f.sortOrder}", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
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
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary)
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
                                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                                    border = BorderStroke(1.dp, extra.cardBorder)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(sub.name, fontWeight = FontWeight.Bold, color = colors.onSurface)
                                            Text(sub.url, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                                        }
                                        IconButton(onClick = { adminViewModel.deletePublishedSubscription(sub.id) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = colors.error)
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
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary)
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
                                colors = CardDefaults.cardColors(containerColor = colors.surface),
                                border = BorderStroke(1.dp, extra.cardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (isKm) "មិនទាន់មានសេចក្តីប្រកាសនៅឡើយទេ។ ចុចប៊ូតុងខាងលើដើម្បីប្រកាសទៅអ្នកប្រើប្រាស់ទាំងអស់។"
                                    else "No announcements yet. Tap above to broadcast a notice to all users.",
                                    color = colors.onSurfaceVariant,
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
                                        "urgent" -> colors.errorContainer
                                        "warning" -> extra.warningBg
                                        else -> colors.primaryContainer
                                    }
                                    val badgeFg = when (ann.priority) {
                                        "urgent" -> colors.error
                                        "warning" -> extra.warning
                                        else -> colors.onPrimaryContainer
                                    }
                                    Card(
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                                        border = BorderStroke(1.dp, extra.cardBorder)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Surface(shape = RoundedCornerShape(50), color = badgeBg) {
                                                    Text(
                                                        text = ann.priority.uppercase(),
                                                        color = badgeFg,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 10.sp,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                    )
                                                }
                                                Text(ann.title, fontWeight = FontWeight.Bold, color = colors.onSurface)
                                                Text(ann.message, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                                            }
                                            Switch(
                                                checked = ann.enabled,
                                                onCheckedChange = { adminViewModel.toggleAnnouncementEnabled(ann.id, it) }
                                            )
                                            IconButton(onClick = { editingAnnouncement = ann }) {
                                                Icon(Icons.Default.Edit, contentDescription = "Edit announcement", tint = colors.primary)
                                            }
                                            IconButton(
                                                onClick = { adminViewModel.deleteAnnouncement(ann.id) },
                                                modifier = Modifier.testTag("admin_delete_announcement_${ann.id}")
                                            ) {
                                                Icon(Icons.Default.Delete, contentDescription = "Delete announcement", tint = colors.error)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                4 -> {
                    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = colors.primaryContainer.copy(alpha = 0.45f)),
                            border = BorderStroke(1.dp, extra.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isKm) "ចំនួនអ្នកប្រើសកម្មសរុប៖ $appUserCount" else "Total Active App Users: $appUserCount",
                                    fontFamily = if (isKm) KhmerFontFamily else null,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.onSurface
                                )
                                Text(
                                    text = "${users.size} synced",
                                    fontSize = 12.sp,
                                    color = colors.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        if (users.isEmpty()) {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = colors.surface),
                                border = BorderStroke(1.dp, extra.cardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = if (isKm) {
                                            "មិនទាន់មានទិន្នន័យគណនីអ្នកប្រើប្រាស់ពី Cloud នៅឡើយទេ។"
                                        } else {
                                            "No cloud user records loaded yet."
                                        },
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.onSurface
                                    )
                                    Text(
                                        text = if (isKm) {
                                            "អ្នកប្រើប្រាស់ទូទៅចូលប្រើ VPN ដោយផ្ទាល់ដោយមិនបាច់គណនី Google។ ភ្ជាប់ Cloud Sync ខាងលើដើម្បីគ្រប់គ្រងគណនីដែលបានចុះឈ្មោះ។"
                                        } else {
                                            "Regular users connect directly without creating Google accounts. Connect Cloud Sync above to manage synced cloud user profiles."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(bottom = 24.dp)
                            ) {
                                items(users, key = { it.userId.ifBlank { it.id } }) { user ->
                                    val uidKey = user.userId.ifBlank { user.id }
                                    val isPremium = user.planTier.equals("premium", ignoreCase = true)
                                    val isActive = !user.accountStatus.equals("suspended", ignoreCase = true)
                                    Card(
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                                        border = BorderStroke(1.dp, extra.cardBorder),
                                        modifier = Modifier.testTag("admin_user_card_$uidKey")
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = user.displayName.ifBlank { "JVC User" },
                                                        fontWeight = FontWeight.Bold,
                                                        color = colors.onSurface
                                                    )
                                                    Text(
                                                        text = user.email.ifBlank { uidKey },
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = colors.onSurfaceVariant
                                                    )
                                                }
                                                Surface(
                                                    shape = RoundedCornerShape(50),
                                                    color = if (user.role == "admin") colors.primaryContainer else extra.surfaceElevated
                                                ) {
                                                    Text(
                                                        text = user.role.uppercase(),
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (user.role == "admin") colors.onPrimaryContainer else colors.onSurfaceVariant,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                    )
                                                }
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                FilterChip(
                                                    selected = isPremium,
                                                    onClick = {
                                                        val nextTier = if (isPremium) "free" else "premium"
                                                        adminViewModel.updateUserAccess(uidKey, nextTier, user.accountStatus)
                                                    },
                                                    label = { Text(if (isPremium) "PRO Tier" else "FREE Tier") }
                                                )
                                                FilterChip(
                                                    selected = isActive,
                                                    onClick = {
                                                        val nextStatus = if (isActive) "suspended" else "active"
                                                        adminViewModel.updateUserAccess(uidKey, user.planTier, nextStatus)
                                                    },
                                                    label = { Text(if (isActive) "Active" else "Suspended") }
                                                )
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
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary)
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
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary)
                ) { Text("Publish") }
            },
            dismissButton = { TextButton(onClick = { showCreateSub = false }) { Text("Cancel") } }
        )
    }
}
