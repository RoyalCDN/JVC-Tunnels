package com.example.ui

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.model.Announcement
import com.example.model.ServerFolder
import com.example.model.VpnProtocol
import com.example.model.VpnSecurity
import com.example.model.VpnServerConfig
import com.example.model.VpnTransport
import com.example.ui.theme.KhmerFontFamily
import com.example.vpn.ConfigurationParser
import java.util.UUID

@Composable
internal fun AdminServerDialog(
    existing: VpnServerConfig?,
    folders: List<ServerFolder>,
    onSave: (VpnServerConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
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
    var wsHost by remember { mutableStateOf(existing?.wsHost ?: "") }
    var sni by remember { mutableStateOf(existing?.sni ?: "") }
    var publicKey by remember { mutableStateOf(existing?.publicKey ?: "") }
    var shortId by remember { mutableStateOf(existing?.shortId ?: "") }
    var flow by remember { mutableStateOf(existing?.flow ?: "") }
    var method by remember { mutableStateOf(existing?.method ?: "aes-256-gcm") }
    var httpHeaderEnabled by remember { mutableStateOf(existing?.headerType.equals("http", ignoreCase = true)) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val isProxyProtocol = protocol == VpnProtocol.SOCKS || protocol == VpnProtocol.HTTP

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
                if (isProxyProtocol) {
                    OutlinedTextField(value = method, onValueChange = { method = it }, label = { Text("Username (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = uuid, onValueChange = { uuid = it }, label = { Text("Password (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                } else {
                    val credLabel = when (protocol) {
                        VpnProtocol.TROJAN -> "Trojan Password"
                        VpnProtocol.SHADOWSOCKS -> "Shadowsocks Password"
                        else -> "UUID"
                    }
                    OutlinedTextField(value = uuid, onValueChange = { uuid = it }, label = { Text(credLabel) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }

                if (protocol == VpnProtocol.SHADOWSOCKS) {
                    OutlinedTextField(value = method, onValueChange = { method = it }, label = { Text("Cipher Method (e.g. aes-256-gcm)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                if (protocol == VpnProtocol.VLESS) {
                    OutlinedTextField(value = flow, onValueChange = { flow = it }, label = { Text("Flow (optional, e.g. xtls-rprx-vision)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }

                Text("Folder", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val options = if (folders.isNotEmpty()) folders else listOf(
                        ServerFolder(id = "metfone", name = "Metfone", carrierTag = "Metfone"),
                        ServerFolder(id = "cellcard", name = "Cellcard", carrierTag = "Cellcard"),
                        ServerFolder(id = "other", name = "Other", carrierTag = "Other")
                    )
                    options.take(4).forEach { f ->
                        FilterChip(selected = selectedFolder.id == f.id, onClick = { selectedFolder = f }, label = { Text(f.name) })
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VpnProtocol.entries.forEach { p ->
                        FilterChip(
                            selected = protocol == p,
                            onClick = {
                                protocol = p
                                if (p == VpnProtocol.SOCKS || p == VpnProtocol.HTTP) {
                                    transport = VpnTransport.TCP
                                    if (p == VpnProtocol.SOCKS) security = VpnSecurity.NONE
                                    if (method == "aes-256-gcm") method = ""
                                } else if (p == VpnProtocol.SHADOWSOCKS && method.isBlank()) {
                                    method = "aes-256-gcm"
                                }
                            },
                            label = { Text(p.label) }
                        )
                    }
                    listOf("free", "premium").forEach { t ->
                        FilterChip(selected = tier == t, onClick = { tier = t }, label = { Text(t.uppercase()) })
                    }
                }
                if (!isProxyProtocol) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VpnTransport.entries.forEach { tr ->
                            FilterChip(selected = transport == tr, onClick = { transport = tr }, label = { Text(tr.label) })
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val secOptions = if (isProxyProtocol) listOf(VpnSecurity.NONE, VpnSecurity.TLS) else VpnSecurity.entries
                    secOptions.forEach { sc ->
                        FilterChip(selected = security == sc, onClick = { security = sc }, label = { Text(sc.label) })
                    }
                }
                if (!isProxyProtocol && transport == VpnTransport.TCP) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("TCP HTTP Header Payload", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = httpHeaderEnabled, onCheckedChange = { httpHeaderEnabled = it })
                    }
                }
                if (!isProxyProtocol) {
                    if (transport == VpnTransport.GRPC) {
                        OutlinedTextField(value = wsPath, onValueChange = { wsPath = it }, label = { Text("gRPC Service Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = wsHost, onValueChange = { wsHost = it }, label = { Text("gRPC Authority (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    } else if (transport != VpnTransport.TCP || httpHeaderEnabled) {
                        OutlinedTextField(value = wsPath, onValueChange = { wsPath = it }, label = { Text("${transport.label} Path") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = wsHost, onValueChange = { wsHost = it }, label = { Text("Host / Bug Host Header") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                }
                if (security != VpnSecurity.NONE) {
                    OutlinedTextField(value = sni, onValueChange = { sni = it }, label = { Text("SNI") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                if (!isProxyProtocol && security == VpnSecurity.REALITY) {
                    OutlinedTextField(value = publicKey, onValueChange = { publicKey = it }, label = { Text("Reality Public Key (pbk)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = shortId, onValueChange = { shortId = it }, label = { Text("Reality Short ID (sid)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                if (errorMsg != null) {
                    Text(errorMsg.orEmpty(), color = colors.error, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val err = ConfigurationParser.validateManualConfig(
                        name = name,
                        host = host,
                        portText = port,
                        uuid = uuid,
                        security = security,
                        publicKey = publicKey,
                        protocol = protocol,
                        method = method
                    )
                    if (err != null) {
                        errorMsg = err
                        return@Button
                    }
                    val needsPathHost = !isProxyProtocol && (transport != VpnTransport.TCP || httpHeaderEnabled)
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
                            transport = if (isProxyProtocol) VpnTransport.TCP.name else transport.name,
                            security = security.name,
                            uuid = uuid.trim(),
                            wsPath = if (needsPathHost) wsPath.trim().ifEmpty { if (transport == VpnTransport.GRPC) "" else "/" } else null,
                            wsHost = if (needsPathHost) wsHost.trim().ifEmpty { null } else null,
                            sni = if (security != VpnSecurity.NONE) sni.trim().ifEmpty { null } else null,
                            publicKey = if (!isProxyProtocol && security == VpnSecurity.REALITY) publicKey.trim().ifEmpty { null } else null,
                            shortId = if (!isProxyProtocol && security == VpnSecurity.REALITY) shortId.trim().ifEmpty { null } else null,
                            flow = if (protocol == VpnProtocol.VLESS) flow.trim().ifEmpty { null } else null,
                            method = when (protocol) {
                                VpnProtocol.SHADOWSOCKS -> method.trim().ifEmpty { "aes-256-gcm" }
                                VpnProtocol.SOCKS, VpnProtocol.HTTP -> method.trim().ifEmpty { null }
                                else -> null
                            },
                            headerType = if (!isProxyProtocol && transport == VpnTransport.TCP && httpHeaderEnabled) "http" else null,
                            tier = tier,
                            enabled = existing?.enabled ?: true
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary)
            ) { Text("Publish") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
internal fun AdminImportSystemServersDialog(
    folders: List<ServerFolder>,
    isKm: Boolean,
    onImportText: (raw: String, folderId: String, carrier: String, tier: String) -> Unit,
    onImportSubUrl: (url: String, folderId: String, carrier: String, tier: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    var mode by remember { mutableIntStateOf(0) }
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
                        label = { Text("Links / Base64") }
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
                        label = { Text(if (isKm) "បិទភ្ជាប់ vless://, vmess://, trojan://, ss://, socks:// ឬ Base64" else "Paste vless://, vmess://, trojan://, ss://, socks://, or Base64") },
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
                    Text(errorMsg.orEmpty(), color = colors.error, style = MaterialTheme.typography.bodyMedium)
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
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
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
internal fun AdminAnnouncementDialog(
    existing: Announcement?,
    isKm: Boolean,
    onSave: (Announcement) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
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
                    Text(errorMsg.orEmpty(), color = colors.error, style = MaterialTheme.typography.bodyMedium)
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
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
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
