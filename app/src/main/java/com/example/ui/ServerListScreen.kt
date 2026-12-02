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
import androidx.compose.material.icons.filled.Delete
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
import com.example.model.UserSubscription
import com.example.model.VpnConnectionState
import com.example.model.VpnProtocol
import com.example.model.VpnServerConfig
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ErrorBg
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.MintCard
import com.example.ui.theme.MintContainer
import com.example.ui.theme.MintSurface
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftBorder
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusAmberBg
import com.example.ui.theme.TextDark
import com.example.ui.theme.TextMuted
import com.example.vpn.ConfigurationParser
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter

@Composable
fun ServerListScreen(
    servers: List<VpnServerConfig>,
    folders: List<ServerFolder>,
    selectedServerId: String?,
    connectionState: VpnConnectionState,
    userSubscriptions: List<UserSubscription>,
    publishedSubscriptions: List<PublishedSubscription>,
    strings: AppStrings,
    onSelectServer: (VpnServerConfig) -> Unit,
    onToggleFavorite: (VpnServerConfig) -> Unit,
    onPingServer: (VpnServerConfig) -> Unit,
    onPingAll: () -> Unit,
    onImportConfigs: (String, ConfigSourceType, String) -> Unit,
    onSaveManualConfig: (VpnServerConfig) -> Unit,
    onDeleteUserConfig: (String) -> Unit,
    onAddSubscription: (String, String, String, Boolean, Long) -> Unit,
    onRefreshSubscription: (UserSubscription) -> Unit,
    onSyncPublishedSubscription: (PublishedSubscription) -> Unit,
    onDeleteSubscription: (String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var activeFolderFilter by remember { mutableStateOf("ALL") }

    var showImportOptions by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }
    var showSubscriptions by remember { mutableStateOf(false) }
    var manualProtocol by remember { mutableStateOf<VpnProtocol?>(null) }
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

    val folderChoices = remember(folders, servers) {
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
            .background(MintSurface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            // Search & Action Header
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
                    modifier = Modifier.weight(1f).testTag("ping_all_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Speed, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("${strings.pingAll} (${servers.size})", color = TextDark)
                }
                Button(
                    onClick = { showImportOptions = true },
                    modifier = Modifier.weight(1f).testTag("import_config_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = PureWhite)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.importConfig)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Folder Filters with Server Counts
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
                            selectedContainerColor = MintContainer,
                            selectedLabelColor = EmeraldDeep,
                            selectedLeadingIconColor = EmeraldPrimary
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
                            color = MintCard,
                            border = BorderStroke(1.dp, SoftBorder),
                            modifier = Modifier.clickable { onSyncPublishedSubscription(sub) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Sync, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Sync ${sub.name}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = EmeraldDeep)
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
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, SoftBorder)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Default.Folder, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(44.dp))
                        Spacer(Modifier.height(10.dp))
                        Text("No servers in this folder", style = MaterialTheme.typography.titleMedium, color = TextDark)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Tap Import to paste VLESS/VMess links, scan a QR code, load a file, or sync a subscription URL.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 84.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredServers, key = { it.id }) { srv ->
                        val isSelected = srv.id == selectedServerId
                        val isActiveConnected = isSelected && connectionState == VpnConnectionState.CONNECTED
                        ServerItemCard(
                            server = srv,
                            isSelected = isSelected,
                            isConnected = isActiveConnected,
                            onSelect = { onSelectServer(srv) },
                            onToggleFavorite = { onToggleFavorite(srv) },
                            onPing = { onPingServer(srv) },
                            onShowQr = { qrPreviewServer = srv },
                            onDelete = if (srv.isUserOwned) ({ onDeleteUserConfig(srv.id) }) else null
                        )
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showImportOptions = true },
            containerColor = EmeraldPrimary,
            contentColor = PureWhite,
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
                showSubscriptions = true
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

    if (showSubscriptions) {
        SubscriptionsDialog(
            subscriptions = userSubscriptions,
            onAddSubscription = onAddSubscription,
            onRefreshSubscription = onRefreshSubscription,
            onDeleteSubscription = onDeleteSubscription,
            onDismiss = { showSubscriptions = false }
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
                        color = TextMuted,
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
    onSelect: () -> Unit,
    onToggleFavorite: () -> Unit,
    onPing: () -> Unit,
    onShowQr: () -> Unit,
    onDelete: (() -> Unit)?
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .testTag("server_card_${server.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = if (isSelected) MintCard else PureWhite),
        border = BorderStroke(if (isSelected) 2.dp else 1.dp, if (isSelected) EmeraldPrimary else SoftBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isSelected) 4.dp else 2.dp)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isSelected) EmeraldPrimary else MintCard),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = server.countryCode,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isSelected) PureWhite else EmeraldDeep
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = server.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isConnected) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Connected",
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${server.carrierGroup} • ${server.protocol} • ${server.transport}/${server.security}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (server.tier == "premium") StatusAmberBg else MintContainer
                    ) {
                        Text(
                            text = server.tier.uppercase(),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (server.tier == "premium") StatusAmber else EmeraldDeep,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    server.latencyMs?.let { ms ->
                        val (bg, fg, txt) = when {
                            ms < 0 -> Triple(ErrorBg, ErrorCrimson, "Timeout")
                            ms < 150 -> Triple(MintContainer, EmeraldDeep, "${ms}ms")
                            else -> Triple(StatusAmberBg, StatusAmber, "${ms}ms")
                        }
                        Surface(shape = RoundedCornerShape(8.dp), color = bg) {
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

            IconButton(onClick = onPing) {
                Icon(Icons.Default.Speed, contentDescription = "Ping server", tint = EmeraldPrimary)
            }
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (server.favorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    contentDescription = "Favorite",
                    tint = if (server.favorite) StatusAmber else TextMuted
                )
            }
            IconButton(onClick = onShowQr) {
                Icon(Icons.Default.QrCode2, contentDescription = "Share QR", tint = TextMuted)
            }
            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete config", tint = ErrorCrimson)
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
