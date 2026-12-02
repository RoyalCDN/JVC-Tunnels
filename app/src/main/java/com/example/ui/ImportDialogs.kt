package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLink
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.ConfigSourceType
import com.example.model.UserSubscription
import com.example.model.VpnProtocol
import com.example.model.VpnSecurity
import com.example.model.VpnServerConfig
import com.example.model.VpnTransport
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.MintCard
import com.example.ui.theme.PureWhite
import com.example.ui.theme.TextDark
import com.example.ui.theme.TextMuted
import com.example.vpn.ConfigurationParser
import java.util.UUID

@Composable
fun ImportOptionsDialog(
    onImportClipboard: () -> Unit,
    onImportQr: () -> Unit,
    onImportFile: () -> Unit,
    onOpenSubscriptionDialog: () -> Unit,
    onOpenManualDialog: (VpnProtocol) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import Configuration", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ImportOptionButton(Icons.Default.ContentPaste, "Import from Clipboard", onImportClipboard)
                ImportOptionButton(Icons.Default.QrCodeScanner, "Scan QR Code (Camera / Photo)", onImportQr)
                ImportOptionButton(Icons.Default.FolderOpen, "Import Local File (.txt / .json)", onImportFile)
                ImportOptionButton(Icons.Default.AddLink, "Subscriptions (URL / Auto-Update)", onOpenSubscriptionDialog)
                ImportOptionButton(Icons.Default.Edit, "Manual VLESS Configuration") { onOpenManualDialog(VpnProtocol.VLESS) }
                ImportOptionButton(Icons.Default.Edit, "Manual VMess Configuration") { onOpenManualDialog(VpnProtocol.VMESS) }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun ImportOptionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(48.dp),
        shape = RoundedCornerShape(14.dp)
    ) {
        Icon(icon, contentDescription = null, tint = EmeraldPrimary)
        Spacer(Modifier.width(10.dp))
        Text(label, modifier = Modifier.weight(1f), color = TextDark)
    }
}

@Composable
fun ManualServerDialog(
    initialProtocol: VpnProtocol,
    existing: VpnServerConfig? = null,
    onSave: (VpnServerConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var host by remember { mutableStateOf(existing?.host ?: "") }
    var port by remember { mutableStateOf((existing?.port ?: 443L).toString()) }
    var uuid by remember { mutableStateOf(existing?.uuid ?: "") }
    var alterId by remember { mutableStateOf((existing?.alterId ?: 0L).toString()) }
    var protocol by remember { mutableStateOf(existing?.protocolEnum ?: initialProtocol) }
    var transport by remember { mutableStateOf(existing?.transportEnum ?: VpnTransport.TCP) }
    var security by remember { mutableStateOf(existing?.securityEnum ?: VpnSecurity.TLS) }
    var carrierGroup by remember { mutableStateOf(existing?.carrierGroup ?: "Metfone") }
    var wsPath by remember { mutableStateOf(existing?.wsPath ?: "/") }
    var wsHost by remember { mutableStateOf(existing?.wsHost ?: "") }
    var sni by remember { mutableStateOf(existing?.sni ?: "") }
    var publicKey by remember { mutableStateOf(existing?.publicKey ?: "") }
    var shortId by remember { mutableStateOf(existing?.shortId ?: "") }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Manual ${protocol.label} Config" else "Edit Server", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VpnProtocol.entries.forEach { p ->
                        FilterChip(
                            selected = protocol == p,
                            onClick = { protocol = p },
                            label = { Text(p.label) }
                        )
                    }
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Server Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Host / IP") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = port, onValueChange = { port = it.filter(Char::isDigit) }, label = { Text("Port") }, singleLine = true, modifier = Modifier.weight(1f))
                    if (protocol == VpnProtocol.VMESS) {
                        OutlinedTextField(value = alterId, onValueChange = { alterId = it.filter(Char::isDigit) }, label = { Text("AlterID") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                }
                OutlinedTextField(value = uuid, onValueChange = { uuid = it }, label = { Text("UUID") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                Text("Carrier Folder", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Metfone", "Cellcard", "Other").forEach { c ->
                        FilterChip(
                            selected = carrierGroup == c,
                            onClick = { carrierGroup = c },
                            label = { Text(c) }
                        )
                    }
                }

                Text("Transport", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VpnTransport.entries.forEach { t ->
                        FilterChip(selected = transport == t, onClick = { transport = t }, label = { Text(t.label) })
                    }
                }

                Text("Security", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VpnSecurity.entries.forEach { s ->
                        FilterChip(selected = security == s, onClick = { security = s }, label = { Text(s.label) })
                    }
                }

                if (transport == VpnTransport.WS) {
                    OutlinedTextField(value = wsPath, onValueChange = { wsPath = it }, label = { Text("WS Path") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = wsHost, onValueChange = { wsHost = it }, label = { Text("WS Host") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                if (security != VpnSecurity.NONE) {
                    OutlinedTextField(value = sni, onValueChange = { sni = it }, label = { Text("SNI") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                if (security == VpnSecurity.REALITY) {
                    OutlinedTextField(value = publicKey, onValueChange = { publicKey = it }, label = { Text("Reality Public Key (pbk)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = shortId, onValueChange = { shortId = it }, label = { Text("Reality Short ID (sid)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }

                if (validationError != null) {
                    Text(validationError.orEmpty(), color = ErrorCrimson, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val err = ConfigurationParser.validateManualConfig(name, host, port, uuid, security, publicKey)
                    if (err != null) {
                        validationError = err
                        return@Button
                    }
                    val cfg = (existing ?: VpnServerConfig()).copy(
                        id = existing?.id?.takeIf { it.isNotBlank() } ?: "cfg_${UUID.randomUUID().toString().replace("-", "").take(14)}",
                        name = name.trim(),
                        folderId = carrierGroup.lowercase(),
                        carrierGroup = carrierGroup,
                        host = host.trim(),
                        port = port.toLong(),
                        protocol = protocol.name,
                        transport = transport.name,
                        security = security.name,
                        uuid = uuid.trim(),
                        alterId = (alterId.toLongOrNull() ?: 0L).coerceIn(0L, 64L),
                        wsPath = if (transport == VpnTransport.WS) wsPath.trim().ifEmpty { "/" } else null,
                        wsHost = if (transport == VpnTransport.WS) wsHost.trim().ifEmpty { null } else null,
                        sni = if (security != VpnSecurity.NONE) sni.trim().ifEmpty { null } else null,
                        publicKey = if (security == VpnSecurity.REALITY) publicKey.trim().ifEmpty { null } else null,
                        shortId = if (security == VpnSecurity.REALITY) shortId.trim().ifEmpty { null } else null,
                        sourceType = existing?.sourceType ?: ConfigSourceType.MANUAL.name
                    )
                    onSave(cfg)
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = PureWhite)
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun SubscriptionsDialog(
    subscriptions: List<UserSubscription>,
    onAddSubscription: (name: String, url: String, carrierGroup: String, autoUpdate: Boolean, hours: Long) -> Unit,
    onRefreshSubscription: (UserSubscription) -> Unit,
    onDeleteSubscription: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var carrierGroup by remember { mutableStateOf("Other") }
    var autoUpdate by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Manage Subscriptions", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Subscription Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Subscription URL (https://...)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Metfone", "Cellcard", "Other").forEach { c ->
                        FilterChip(selected = carrierGroup == c, onClick = { carrierGroup = c }, label = { Text(c) })
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Auto Update (24h)", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = autoUpdate, onCheckedChange = { autoUpdate = it })
                }
                if (errorMsg != null) {
                    Text(errorMsg.orEmpty(), color = ErrorCrimson, style = MaterialTheme.typography.bodyMedium)
                }
                Button(
                    onClick = {
                        if (name.isBlank() || !url.trim().startsWith("http")) {
                            errorMsg = "Enter a valid name and http(s) URL"
                            return@Button
                        }
                        errorMsg = null
                        onAddSubscription(name.trim(), url.trim(), carrierGroup, autoUpdate, 24L)
                        name = ""
                        url = ""
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = PureWhite)
                ) {
                    Text("Add & Sync Subscription")
                }

                if (subscriptions.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text("Saved Subscriptions", style = MaterialTheme.typography.titleMedium)
                    subscriptions.forEach { sub ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MintCard),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(sub.name, fontWeight = FontWeight.Bold)
                                    Text("${sub.carrierGroup} • ${sub.serverCount} servers", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                                }
                                IconButton(onClick = { onRefreshSubscription(sub) }) {
                                    Icon(Icons.Default.Refresh, contentDescription = "Refresh subscription", tint = EmeraldPrimary)
                                }
                                IconButton(onClick = { onDeleteSubscription(sub.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete subscription", tint = ErrorCrimson)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}
