package com.example.ui

import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ConfigSourceType
import com.example.model.PublishedSubscription
import com.example.model.ServerFolder
import com.example.model.VpnConnectionState
import com.example.model.VpnProtocol
import com.example.model.VpnServerConfig
import com.example.ui.theme.LocalJvcColors
import com.example.ui.theme.MonoFontFamily
import com.example.vpn.ConfigurationParser
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter

@Composable
fun ServerListScreen(
    servers: List<VpnServerConfig>,
    folders: List<ServerFolder>,
    selectedServerId: String?,
    connectionState: VpnConnectionState,
    publishedSubscriptions: List<PublishedSubscription>,
    strings: AppStrings,
    onSelectServer: (VpnServerConfig) -> Unit,
    onToggleFavorite: (VpnServerConfig) -> Unit,
    onPingServer: (VpnServerConfig) -> Unit,
    onPingAll: () -> Unit,
    onImportConfigs: (String, ConfigSourceType, String) -> Unit,
    onSaveManualConfig: (VpnServerConfig) -> Unit,
    onDuplicateConfig: (VpnServerConfig) -> Unit,
    onDeleteUserConfig: (String) -> Unit,
    onSyncPublishedSubscription: (PublishedSubscription) -> Unit,
    onOpenSubscriptionsTab: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val extra = LocalJvcColors.current

    var searchQuery by remember { mutableStateOf("") }
    var activeFolderFilter by remember { mutableStateOf("ALL") }

    var showImportOptions by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }
    var manualProtocol by remember { mutableStateOf<VpnProtocol?>(null) }
    var editingServer by remember { mutableStateOf<VpnServerConfig?>(null) }
    var qrPreviewServer by remember { mutableStateOf<VpnServerConfig?>(null) }

    val fileImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val text = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
            }.getOrNull()
            if (!text.isNullOrBlank()) {
                onImportConfigs(text, ConfigSourceType.FILE, "Other")
            } else {
                onShowMessage("Could not read configuration file.")
            }
        }
    }

    val folderChoices = remember(folders, servers, strings) {
        val base = linkedMapOf(
            "ALL" to Pair(strings.allServers, servers.size),
            "FAV" to Pair(strings.favorites, servers.count { it.favorite }),
            "Metfone" to Pair("Metfone", servers.count { it.carrierGroup.equals("Metfone", ignoreCase = true) }),
            "Cellcard" to Pair("Cellcard", servers.count { it.carrierGroup.equals("Cellcard", ignoreCase = true) }),
            "Other" to Pair("Other", servers.count {
                !it.carrierGroup.equals("Metfone", ignoreCase = true) &&
                    !it.carrierGroup.equals("Cellcard", ignoreCase = true)
            })
        )
        folders.forEach { f ->
            val tag = f.carrierTag.ifBlank { f.name }
            if (!base.containsKey(tag)) {
                base[tag] = Pair(f.name, servers.count {
                    it.folderId == f.id || it.carrierGroup.equals(tag, ignoreCase = true)
                })
            }
        }
        base
    }

    val filteredServers = remember(servers, searchQuery, activeFolderFilter) {
        servers.filter { srv ->
            val matchesSearch = searchQuery.isBlank() ||
                srv.name.contains(searchQuery, ignoreCase = true) ||
                srv.host.contains(searchQuery, ignoreCase = true) ||
                srv.countryCode.contains(searchQuery, ignoreCase = true) ||
                srv.carrierGroup.contains(searchQuery, ignoreCase = true) ||
                srv.protocol.contains(searchQuery, ignoreCase = true)
            val matchesFolder = when (activeFolderFilter) {
                "ALL" -> true
                "FAV" -> srv.favorite
                "Other" -> !srv.carrierGroup.equals("Metfone", ignoreCase = true) &&
                    !srv.carrierGroup.equals("Cellcard", ignoreCase = true)
                else -> srv.carrierGroup.equals(activeFolderFilter, ignoreCase = true) ||
                    srv.folderId.equals(activeFolderFilter, ignoreCase = true)
            }
            matchesSearch && matchesFolder
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(
                text = strings.navServers,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = colors.onBackground
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(strings.searchServers) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("server_search_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onPingAll,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("ping_all_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Speed, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("${strings.pingAll} (${servers.size})", color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    onClick = { showImportOptions = true },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("import_config_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.importConfig, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                folderChoices.forEach { (key, info) ->
                    val (label, count) = info
                    FilterChip(
                        selected = activeFolderFilter == key,
                        onClick = { activeFolderFilter = key },
                        leadingIcon = {
                            Icon(
                                imageVector = if (key == "FAV") Icons.Default.Star else Icons.Default.Folder,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text("$label ($count)", fontWeight = FontWeight.SemiBold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.primaryContainer,
                            selectedLabelColor = colors.onPrimaryContainer,
                            selectedLeadingIconColor = colors.primary
                        ),
                        modifier = Modifier.testTag("folder_chip_$key")
                    )
                }
            }

            if (publishedSubscriptions.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    publishedSubscriptions.forEach { sub ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.primaryContainer.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, extra.cardBorder),
                            modifier = Modifier.clickable { onSyncPublishedSubscription(sub) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Sync, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Sync ${sub.name}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.onPrimaryContainer)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (filteredServers.isEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    border = BorderStroke(1.dp, extra.cardBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Default.Folder, contentDescription = null, tint = colors.primary, modifier = Modifier.size(44.dp))
                        Spacer(Modifier.height(10.dp))
                        Text("No servers in this folder", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Tap Add / Import to paste VLESS, VMess, Trojan, Shadowsocks, SOCKS5, HTTP links, scan QR, load a file, or add a subscription.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredServers, key = { it.id }) { srv ->
                        val isSelected = srv.id == selectedServerId
                        val isActiveConnected = isSelected && connectionState == VpnConnectionState.CONNECTED
                        ServerItemCard(
                            server = srv,
                            isSelected = isSelected,
                            isConnected = isActiveConnected,
                            strings = strings,
                            onSelect = { onSelectServer(srv) },
                            onToggleFavorite = { onToggleFavorite(srv) },
                            onPing = { onPingServer(srv) },
                            onShowQr = { qrPreviewServer = srv },
                            onDuplicate = { onDuplicateConfig(srv) },
                            onEdit = if (srv.isUserOwned) ({ editingServer = srv }) else null,
                            onDelete = if (srv.isUserOwned) ({ onDeleteUserConfig(srv.id) }) else null
                        )
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showImportOptions = true },
            containerColor = colors.primary,
            contentColor = colors.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("fab_import_server")
        ) {
            Icon(Icons.Default.Add, contentDescription = "Add or import server")
        }
    }

    if (showImportOptions) {
        ImportOptionsDialog(
            onImportClipboard = {
                showImportOptions = false
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                if (clipText.isBlank()) {
                    onShowMessage("Clipboard is empty.")
                } else {
                    onImportConfigs(clipText, ConfigSourceType.CLIPBOARD, "Other")
                }
            },
            onImportQr = {
                showImportOptions = false
                showQrScanner = true
            },
            onImportFile = {
                showImportOptions = false
                fileImportLauncher.launch(arrayOf("text/plain", "application/json", "*/*"))
            },
            onOpenSubscriptionDialog = {
                showImportOptions = false
                onOpenSubscriptionsTab()
            },
            onOpenManualDialog = { proto ->
                showImportOptions = false
                manualProtocol = proto
            },
            onDismiss = { showImportOptions = false }
        )
    }

    if (showQrScanner) {
        QrScannerDialog(
            onQrDecoded = { text ->
                showQrScanner = false
                onImportConfigs(text, ConfigSourceType.QR, "Other")
            },
            onDismiss = { showQrScanner = false }
        )
    }

    manualProtocol?.let { proto ->
        ManualServerDialog(
            initialProtocol = proto,
            onSave = { cfg ->
                manualProtocol = null
                onSaveManualConfig(cfg)
            },
            onDismiss = { manualProtocol = null }
        )
    }

    editingServer?.let { srv ->
        ManualServerDialog(
            initialProtocol = srv.protocolEnum,
            existing = srv,
            onSave = { cfg ->
                editingServer = null
                onSaveManualConfig(cfg)
            },
            onDismiss = { editingServer = null }
        )
    }

    qrPreviewServer?.let { srv ->
        val uri = remember(srv) { ConfigurationParser.buildShareUri(srv) }
        val qrBitmap = remember(uri) { generateQrBitmap(uri) }
        AlertDialog(
            onDismissRequest = { qrPreviewServer = null },
            title = { Text(srv.name, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (qrBitmap != null) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "Server QR Code",
                            modifier = Modifier.size(200.dp)
                        )
                    }
                    Text(
                        text = uri,
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        color = colors.onSurfaceVariant,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { qrPreviewServer = null }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun ServerItemCard(
    server: VpnServerConfig,
    isSelected: Boolean,
    isConnected: Boolean,
    strings: AppStrings,
    onSelect: () -> Unit,
    onToggleFavorite: () -> Unit,
    onPing: () -> Unit,
    onShowQr: () -> Unit,
    onDuplicate: () -> Unit,
    onEdit: (() -> Unit)?,
    onDelete: (() -> Unit)?
) {
    val colors = MaterialTheme.colorScheme
    val extra = LocalJvcColors.current
    val protoBadgeBg = when (server.protocolEnum) {
        VpnProtocol.VLESS -> colors.primaryContainer
        VpnProtocol.VMESS -> extra.telegramBg
        VpnProtocol.TROJAN -> extra.warningBg
        VpnProtocol.SHADOWSOCKS -> extra.surfaceElevated
        VpnProtocol.SOCKS -> colors.secondaryContainer
        VpnProtocol.HTTP -> colors.errorContainer.copy(alpha = 0.6f)
    }
    val protoBadgeFg = when (server.protocolEnum) {
        VpnProtocol.VLESS -> colors.onPrimaryContainer
        VpnProtocol.VMESS -> extra.telegramAccent
        VpnProtocol.TROJAN -> extra.warning
        VpnProtocol.SHADOWSOCKS -> colors.primary
        VpnProtocol.SOCKS -> colors.onSecondaryContainer
        VpnProtocol.HTTP -> colors.error
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .testTag("server_card_${server.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) colors.primaryContainer.copy(alpha = 0.35f) else colors.surface
        ),
        border = BorderStroke(if (isSelected) 1.8.dp else 1.dp, if (isSelected) colors.primary else extra.cardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isSelected) 3.dp else 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) colors.primary else extra.surfaceElevated),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = server.countryCode.uppercase().take(2),
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isSelected) colors.onPrimary else colors.primary
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = server.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isConnected) {
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = strings.statusConnected,
                                tint = extra.success,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${server.host}:${server.port} • ${server.carrierGroup}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(shape = RoundedCornerShape(7.dp), color = protoBadgeBg) {
                            Text(
                                text = server.protocolEnum.label,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = protoBadgeFg,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        Surface(shape = RoundedCornerShape(7.dp), color = extra.surfaceElevated) {
                            Text(
                                text = "${server.transport}/${server.security}",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        if (server.tier == "premium") {
                            Surface(shape = RoundedCornerShape(7.dp), color = extra.warningBg) {
                                Text(
                                    text = "PRO",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = extra.warning,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        server.latencyMs?.let { ms ->
                            val (bg, fg, txt) = when {
                                ms < 0 -> Triple(colors.errorContainer, colors.error, "Timeout")
                                ms < 160 -> Triple(extra.successBg, extra.success, "${ms}ms")
                                else -> Triple(extra.warningBg, extra.warning, "${ms}ms")
                            }
                            Surface(shape = RoundedCornerShape(7.dp), color = bg) {
                                Text(
                                    text = txt,
                                    fontFamily = MonoFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = fg,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPing, modifier = Modifier.testTag("ping_server_${server.id}")) {
                    Icon(Icons.Default.Speed, contentDescription = "Ping server", tint = colors.primary)
                }
                IconButton(onClick = onToggleFavorite, modifier = Modifier.testTag("fav_server_${server.id}")) {
                    Icon(
                        imageVector = if (server.favorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        contentDescription = strings.favorites,
                        tint = if (server.favorite) extra.warning else colors.onSurfaceVariant
                    )
                }
                IconButton(onClick = onShowQr, modifier = Modifier.testTag("qr_server_${server.id}")) {
                    Icon(Icons.Default.QrCode2, contentDescription = "Share QR", tint = colors.onSurfaceVariant)
                }
                IconButton(onClick = onDuplicate, modifier = Modifier.testTag("duplicate_server_${server.id}")) {
                    Icon(Icons.Default.ContentCopy, contentDescription = strings.duplicateLabel, tint = colors.onSurfaceVariant)
                }
                if (onEdit != null) {
                    IconButton(onClick = onEdit, modifier = Modifier.testTag("edit_server_${server.id}")) {
                        Icon(Icons.Default.Edit, contentDescription = strings.editLabel, tint = colors.primary)
                    }
                }
                if (onDelete != null) {
                    IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_server_${server.id}")) {
                        Icon(Icons.Default.Delete, contentDescription = strings.deleteLabel, tint = colors.error)
                    }
                }
            }
        }
    }
}

private fun generateQrBitmap(content: String): Bitmap? {
    return runCatching {
        val size = 512
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
        for (x in 0 until size) {
            for (y in 0 until size) {
                bmp.setPixel(x, y, if (matrix[x, y]) AndroidColor.BLACK else AndroidColor.WHITE)
            }
        }
        bmp
    }.getOrNull()
}
