package com.example.ui

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.ConnectionSession
import com.example.model.VpnLogItem
import com.example.ui.theme.LocalJvcColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun CustomDnsDialog(
    initialPrimary: String,
    initialSecondary: String,
    onSave: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var primary by remember { mutableStateOf(initialPrimary) }
    var secondary by remember { mutableStateOf(initialSecondary) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Configure Custom DNS", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = primary == "1.1.1.1" && secondary == "8.8.8.8",
                        onClick = { primary = "1.1.1.1"; secondary = "8.8.8.8" },
                        label = { Text("Cloudflare") }
                    )
                    FilterChip(
                        selected = primary == "8.8.8.8" && secondary == "8.8.4.4",
                        onClick = { primary = "8.8.8.8"; secondary = "8.8.4.4" },
                        label = { Text("Google") }
                    )
                    FilterChip(
                        selected = primary == "94.140.14.14",
                        onClick = { primary = "94.140.14.14"; secondary = "94.140.15.15" },
                        label = { Text("AdGuard") }
                    )
                }
                OutlinedTextField(value = primary, onValueChange = { primary = it }, label = { Text("Primary DNS") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = secondary, onValueChange = { secondary = it }, label = { Text("Secondary DNS") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(primary, secondary) },
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary)
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
internal fun RemoteDnsDialog(
    initialRemoteDns: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var remoteDns by remember { mutableStateOf(initialRemoteDns) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Remote DNS", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = remoteDns == "tcp://1.1.1.1",
                        onClick = { remoteDns = "tcp://1.1.1.1" },
                        label = { Text("tcp://1.1.1.1") }
                    )
                    FilterChip(
                        selected = remoteDns == "https://dns.google/dns-query",
                        onClick = { remoteDns = "https://dns.google/dns-query" },
                        label = { Text("DoH Google") }
                    )
                }
                OutlinedTextField(
                    value = remoteDns,
                    onValueChange = { remoteDns = it },
                    label = { Text("Remote DNS Server / DoH URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(remoteDns) },
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary)
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
internal fun LocalPortsDialog(
    initialSocksPort: Int,
    initialHttpPort: Int,
    onSave: (Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var socksText by remember { mutableStateOf(initialSocksPort.toString()) }
    var httpText by remember { mutableStateOf(initialHttpPort.toString()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Local Proxy Ports", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = socksText,
                    onValueChange = { socksText = it.filter(Char::isDigit); errorMsg = null },
                    label = { Text("Local SOCKS5 Port") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = httpText,
                    onValueChange = { httpText = it.filter(Char::isDigit); errorMsg = null },
                    label = { Text("Local HTTP Proxy Port") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMsg != null) {
                    Text(errorMsg.orEmpty(), color = colors.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val s = socksText.toIntOrNull()
                    val h = httpText.toIntOrNull()
                    if (s == null || h == null || s !in 1024..65534 || h !in 1024..65535 || s == h) {
                        errorMsg = "Ports must be distinct numbers between 1024 and 65535."
                    } else {
                        onSave(s, h)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary)
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private data class InstalledAppEntry(
    val label: String,
    val packageName: String
)

@Composable
internal fun AppRoutingDialog(
    disallowedApps: Set<String>,
    onToggleApp: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val extra = LocalJvcColors.current
    var query by remember { mutableStateOf("") }

    val installedApps by produceState<List<InstalledAppEntry>>(initialValue = emptyList(), context) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val pm = context.packageManager
                val selfPkg = context.packageName
                pm.getInstalledApplications(PackageManager.GET_META_DATA)
                    .filter { info ->
                        info.packageName != selfPkg &&
                            (info.flags and ApplicationInfo.FLAG_SYSTEM) == 0
                    }
                    .map { info ->
                        InstalledAppEntry(
                            label = pm.getApplicationLabel(info).toString(),
                            packageName = info.packageName
                        )
                    }
                    .sortedBy { it.label.lowercase() }
            }.getOrDefault(emptyList())
        }
    }

    val filtered = remember(installedApps, query, disallowedApps) {
        installedApps
            .filter {
                query.isBlank() ||
                    it.label.contains(query, ignoreCase = true) ||
                    it.packageName.contains(query, ignoreCase = true)
            }
            .sortedByDescending { it.packageName in disallowedApps }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Bypass VPN per App (${disallowedApps.size})", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Checked apps will bypass the VPN tunnel directly.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search installed apps...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (filtered.isEmpty()) {
                    Text(
                        "No matching user applications found.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(filtered, key = { it.packageName }) { app ->
                            val bypassed = app.packageName in disallowedApps
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (bypassed) colors.primaryContainer.copy(alpha = 0.45f) else colors.surface,
                                border = BorderStroke(1.dp, extra.cardBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggleApp(app.packageName) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = bypassed,
                                        onCheckedChange = { onToggleApp(app.packageName) }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(app.label, fontWeight = FontWeight.SemiBold, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(app.packageName, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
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

@Composable
internal fun DiagnosticsModal(
    logs: List<VpnLogItem>,
    history: List<ConnectionSession>,
    strings: AppStrings,
    onClearLogs: () -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            LogScreen(
                logs = logs,
                history = history,
                strings = strings,
                onClearLogs = onClearLogs,
                onShowMessage = onShowMessage,
                onClose = onDismiss
            )
        }
    }
}
