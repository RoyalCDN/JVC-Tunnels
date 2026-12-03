package com.example.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLink
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import com.example.model.VpnProtocol
import com.example.model.VpnSecurity
import com.example.model.VpnServerConfig
import com.example.model.VpnTransport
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
        title = { Text("Add / Import Configuration", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ImportOptionButton(Icons.Default.ContentPaste, "Import from Clipboard", onImportClipboard)
                ImportOptionButton(Icons.Default.QrCodeScanner, "Scan QR Code (Camera / Photo)", onImportQr)
                ImportOptionButton(Icons.Default.FolderOpen, "Import Local File (.txt / .json)", onImportFile)
                ImportOptionButton(Icons.Default.AddLink, "Add Subscription URL", onOpenSubscriptionDialog)
                ImportOptionButton(Icons.Default.Edit, "Manual VLESS Configuration") { onOpenManualDialog(VpnProtocol.VLESS) }
                ImportOptionButton(Icons.Default.Edit, "Manual VMess Configuration") { onOpenManualDialog(VpnProtocol.VMESS) }
                ImportOptionButton(Icons.Default.Edit, "Manual Trojan Configuration") { onOpenManualDialog(VpnProtocol.TROJAN) }
                ImportOptionButton(Icons.Default.Edit, "Manual Shadowsocks Configuration") { onOpenManualDialog(VpnProtocol.SHADOWSOCKS) }
                ImportOptionButton(Icons.Default.Edit, "Manual SOCKS5 Proxy") { onOpenManualDialog(VpnProtocol.SOCKS) }
                ImportOptionButton(Icons.Default.Edit, "Manual HTTP Proxy") { onOpenManualDialog(VpnProtocol.HTTP) }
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
    val colors = MaterialTheme.colorScheme
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        shape = RoundedCornerShape(14.dp)
    ) {
        Icon(icon, contentDescription = null, tint = colors.primary)
        Spacer(Modifier.width(10.dp))
        Text(label, modifier = Modifier.weight(1f), color = colors.onSurface)
    }
}

@Composable
fun ManualServerDialog(
    initialProtocol: VpnProtocol,
    existing: VpnServerConfig? = null,
    onSave: (VpnServerConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var host by remember { mutableStateOf(existing?.host ?: "") }
    var port by remember {
        mutableStateOf(
            (existing?.port ?: when (initialProtocol) {
                VpnProtocol.SHADOWSOCKS -> 8388L
                VpnProtocol.SOCKS -> 1080L
                VpnProtocol.HTTP -> 8080L
                else -> 443L
            }).toString()
        )
    }
    var countryCode by remember { mutableStateOf(existing?.countryCode ?: "SG") }
    var uuid by remember { mutableStateOf(existing?.uuid ?: "") }
    var alterId by remember { mutableStateOf((existing?.alterId ?: 0L).toString()) }
    var protocol by remember { mutableStateOf(existing?.protocolEnum ?: initialProtocol) }
    var transport by remember { mutableStateOf(existing?.transportEnum ?: VpnTransport.TCP) }
    var security by remember {
        mutableStateOf(
            existing?.securityEnum ?: when (initialProtocol) {
                VpnProtocol.SHADOWSOCKS, VpnProtocol.SOCKS, VpnProtocol.HTTP -> VpnSecurity.NONE
                else -> VpnSecurity.TLS
            }
        )
    }
    var carrierGroup by remember { mutableStateOf(existing?.carrierGroup ?: "Other") }
    var wsPath by remember { mutableStateOf(existing?.wsPath ?: "/") }
    var wsHost by remember { mutableStateOf(existing?.wsHost ?: "") }
    var sni by remember { mutableStateOf(existing?.sni ?: "") }
    var publicKey by remember { mutableStateOf(existing?.publicKey ?: "") }
    var shortId by remember { mutableStateOf(existing?.shortId ?: "") }
    var flow by remember { mutableStateOf(existing?.flow ?: "") }
    var method by remember {
        mutableStateOf(
            existing?.method ?: if (initialProtocol == VpnProtocol.SHADOWSOCKS) "aes-256-gcm" else ""
        )
    }
    var httpHeaderEnabled by remember { mutableStateOf(existing?.headerType.equals("http", ignoreCase = true)) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val isProxyProtocol = protocol == VpnProtocol.SOCKS || protocol == VpnProtocol.HTTP

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (existing == null) "Manual ${protocol.label} Config" else "Edit ${existing.name}",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VpnProtocol.entries.forEach { p ->
                        FilterChip(
                            selected = protocol == p,
                            onClick = {
                                protocol = p
                                if (p == VpnProtocol.SHADOWSOCKS && method.isBlank()) {
                                    method = "aes-256-gcm"
                                }
                                if (p == VpnProtocol.SOCKS || p == VpnProtocol.HTTP) {
                                    transport = VpnTransport.TCP
                                    if (p == VpnProtocol.SOCKS) security = VpnSecurity.NONE
                                }
                            },
                            label = { Text(p.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Server Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it },
                    label = { Text("Host / IP") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = port,
                        onValueChange = { port = it.filter(Char::isDigit) },
                        label = { Text("Port") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = countryCode,
                        onValueChange = { countryCode = it.uppercase().take(4) },
                        label = { Text("Country") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (protocol == VpnProtocol.VMESS) {
                    OutlinedTextField(
                        value = alterId,
                        onValueChange = { alterId = it.filter(Char::isDigit) },
                        label = { Text("AlterID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (isProxyProtocol) {
                    OutlinedTextField(
                        value = method,
                        onValueChange = { method = it },
                        label = { Text("Username (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = uuid,
                        onValueChange = { uuid = it },
                        label = { Text("Password (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    val credentialLabel = when (protocol) {
                        VpnProtocol.TROJAN -> "Trojan Password"
                        VpnProtocol.SHADOWSOCKS -> "Shadowsocks Password"
                        else -> "UUID"
                    }
                    OutlinedTextField(
                        value = uuid,
                        onValueChange = { uuid = it },
                        label = { Text(credentialLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (protocol == VpnProtocol.SHADOWSOCKS) {
                    OutlinedTextField(
                        value = method,
                        onValueChange = { method = it },
                        label = { Text("Cipher Method (e.g. aes-256-gcm, chacha20-ietf-poly1305)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (protocol == VpnProtocol.VLESS) {
                    OutlinedTextField(
                        value = flow,
                        onValueChange = { flow = it },
                        label = { Text("Flow (optional, e.g. xtls-rprx-vision)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Text("Carrier Folder", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Metfone", "Cellcard", "Smart", "Other").forEach { c ->
                        FilterChip(
                            selected = carrierGroup == c,
                            onClick = { carrierGroup = c },
                            label = { Text(c) }
                        )
                    }
                }

                if (!isProxyProtocol) {
                    Text("Transport", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VpnTransport.entries.forEach { t ->
                            FilterChip(selected = transport == t, onClick = { transport = t }, label = { Text(t.label) })
                        }
                    }
                }

                Text("Security", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val secOptions = if (isProxyProtocol) listOf(VpnSecurity.NONE, VpnSecurity.TLS) else VpnSecurity.entries
                    secOptions.forEach { s ->
                        FilterChip(selected = security == s, onClick = { security = s }, label = { Text(s.label) })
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

                if (validationError != null) {
                    Text(validationError.orEmpty(), color = colors.error, style = MaterialTheme.typography.bodyMedium)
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
                        validationError = err
                        return@Button
                    }
                    val needsPathHost = !isProxyProtocol && (transport != VpnTransport.TCP || httpHeaderEnabled)
                    val cfg = (existing ?: VpnServerConfig()).copy(
                        id = existing?.id?.takeIf { it.isNotBlank() } ?: "cfg_${UUID.randomUUID().toString().replace("-", "").take(14)}",
                        name = name.trim(),
                        folderId = carrierGroup.lowercase(),
                        carrierGroup = carrierGroup,
                        countryCode = countryCode.trim().ifBlank { "SG" },
                        host = host.trim(),
                        port = port.toLong(),
                        protocol = protocol.name,
                        transport = if (isProxyProtocol) VpnTransport.TCP.name else transport.name,
                        security = security.name,
                        uuid = uuid.trim(),
                        alterId = (alterId.toLongOrNull() ?: 0L).coerceIn(0L, 64L),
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
                        sourceType = existing?.sourceType ?: ConfigSourceType.MANUAL.name
                    )
                    onSave(cfg)
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary)
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
