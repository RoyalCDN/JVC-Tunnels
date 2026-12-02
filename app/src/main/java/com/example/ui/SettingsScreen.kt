package com.example.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.model.UserProfile
import com.example.model.VpnSettingsState
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ErrorBg
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.KhmerFontFamily
import com.example.ui.theme.MintCard
import com.example.ui.theme.MintContainer
import com.example.ui.theme.MintSurface
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftBorder
import com.example.ui.theme.TelegramBg
import com.example.ui.theme.TelegramBlue
import com.example.ui.theme.TextDark
import com.example.ui.theme.TextMuted
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun SettingsScreen(
    userProfile: UserProfile?,
    fallbackName: String,
    fallbackEmail: String,
    fallbackPhoto: String?,
    isAdmin: Boolean,
    settings: VpnSettingsState,
    strings: AppStrings,
    onLanguageChange: (String) -> Unit,
    onTunModeChange: (Boolean) -> Unit,
    onAutoRouteChange: (Boolean) -> Unit,
    onAutoReconnectChange: (Boolean) -> Unit,
    onAllowInsecureTlsChange: (Boolean) -> Unit,
    onSaveDns: (String, String) -> Unit,
    onPreferredProtocolChange: (String) -> Unit,
    onOpenAdminPanel: () -> Unit,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    var showDnsDialog by remember { mutableStateOf(false) }
    var showHelpDialog by remember { mutableStateOf(false) }
    var showAdminDeniedDialog by remember { mutableStateOf(false) }

    val dateFormatter = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MintSurface)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 620.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = strings.settingsTitle,
                style = MaterialTheme.typography.headlineMedium,
                color = TextDark
            )

            // Account Information Card
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, SoftBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(strings.accountSection, style = MaterialTheme.typography.labelMedium, color = EmeraldPrimary)
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val photo = userProfile?.photoUrl ?: fallbackPhoto
                        val name = userProfile?.displayName?.takeIf { it.isNotBlank() } ?: fallbackName
                        if (!photo.isNullOrBlank()) {
                            AsyncImage(
                                model = photo,
                                contentDescription = "Profile photo",
                                modifier = Modifier.size(54.dp).clip(CircleShape),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Box(
                                modifier = Modifier.size(54.dp).clip(CircleShape).background(EmeraldPrimary),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(name.firstOrNull()?.uppercase() ?: "J", color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(name, style = MaterialTheme.typography.titleMedium, color = TextDark)
                            Text(userProfile?.email?.ifBlank { fallbackEmail } ?: fallbackEmail, style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Surface(shape = RoundedCornerShape(8.dp), color = MintContainer) {
                                    Text(
                                        text = "Plan: ${(userProfile?.planTier ?: "free").uppercase()}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = EmeraldDeep,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                                val expiryText = userProfile?.expiresAt?.toDate()?.let { dateFormatter.format(it) } ?: "No expiry"
                                Surface(shape = RoundedCornerShape(8.dp), color = MintCard) {
                                    Text(
                                        text = "Exp: $expiryText",
                                        fontSize = 11.sp,
                                        color = TextMuted,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Language Card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, SoftBorder)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Language, contentDescription = null, tint = EmeraldPrimary)
                        Spacer(Modifier.width(10.dp))
                        Text(strings.languageLabel, style = MaterialTheme.typography.titleMedium, color = TextDark)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = settings.language == "en",
                            onClick = { onLanguageChange("en") },
                            label = { Text("EN") }
                        )
                        FilterChip(
                            selected = settings.language == "km",
                            onClick = { onLanguageChange("km") },
                            label = { Text("ខ្មែរ", fontFamily = KhmerFontFamily) }
                        )
                    }
                }
            }

            // Protocol & Tunnel Settings Card
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, SoftBorder)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = EmeraldPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.protocolSection, style = MaterialTheme.typography.titleMedium, color = TextDark)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("AUTO", "VLESS", "VMESS").forEach { proto ->
                            FilterChip(
                                selected = settings.preferredProtocol == proto,
                                onClick = { onPreferredProtocolChange(proto) },
                                label = { Text(proto) }
                            )
                        }
                    }

                    SettingToggleRow(strings.tunMode, settings.tunModeEnabled, onTunModeChange)
                    SettingToggleRow(strings.autoRoute, settings.autoRouteEnabled, onAutoRouteChange)
                    SettingToggleRow(strings.autoReconnect, settings.autoReconnectEnabled, onAutoReconnectChange)
                    SettingToggleRow(strings.allowInsecureTls, settings.allowInsecureTls, onAllowInsecureTlsChange)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showDnsDialog = true }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Dns, contentDescription = null, tint = EmeraldPrimary)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.dnsServers, fontWeight = FontWeight.SemiBold, color = TextDark)
                            Text("${settings.primaryDns} / ${settings.secondaryDns}", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TextMuted)
                    }
                }
            }

            // Admin Panel Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (isAdmin) onOpenAdminPanel() else showAdminDeniedDialog = true
                    }
                    .testTag("admin_panel_entry"),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = if (isAdmin) MintCard else PureWhite),
                border = BorderStroke(1.dp, if (isAdmin) EmeraldPrimary else SoftBorder)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = EmeraldPrimary)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.adminPanel, style = MaterialTheme.typography.titleMedium, color = TextDark)
                        Text(
                            if (isAdmin) "Verified Administrator • Manage servers, folders & users"
                            else "Restricted to authorized administrator accounts",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted
                        )
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TextMuted)
                }
            }

            // Telegram Support
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/CDLSK7")))
                        }
                    },
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = TelegramBg),
                border = BorderStroke(1.dp, TelegramBlue.copy(alpha = 0.25f))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = TelegramBlue)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.telegramSupportTitle, style = MaterialTheme.typography.titleMedium, color = TextDark)
                        Text(strings.telegramSupportSub, style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TelegramBlue)
                }
            }

            // Help & Info
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showHelpDialog = true },
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, SoftBorder)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = EmeraldPrimary)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.helpAndInfo, style = MaterialTheme.typography.titleMedium, color = TextDark)
                        Text("JVC Tunnel v1.0 • V2Ray / VMess / VLESS Core", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TextMuted)
                }
            }

            // Logout
            OutlinedButton(
                onClick = onLogout,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("logout_button"),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.5.dp, ErrorCrimson.copy(alpha = 0.45f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = ErrorBg.copy(alpha = 0.4f),
                    contentColor = ErrorCrimson
                )
            ) {
                Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(strings.logout, fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    if (showDnsDialog) {
        var primary by remember { mutableStateOf(settings.primaryDns) }
        var secondary by remember { mutableStateOf(settings.secondaryDns) }
        AlertDialog(
            onDismissRequest = { showDnsDialog = false },
            title = { Text("Configure Custom DNS", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = primary, onValueChange = { primary = it }, label = { Text("Primary DNS") }, singleLine = true)
                    OutlinedTextField(value = secondary, onValueChange = { secondary = it }, label = { Text("Secondary DNS") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveDns(primary, secondary)
                        showDnsDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = PureWhite)
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showDnsDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showHelpDialog) {
        AlertDialog(
            onDismissRequest = { showHelpDialog = false },
            title = { Text("JVC Tunnel Information", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "JVC Tunnel supports VLESS and VMess over TCP, WebSocket, TLS, and Reality using Android VpnService TUN routing.\n\n" +
                        "• Khmer & English bilingual interface\n" +
                        "• Import via Clipboard, QR, File, Subscription URL, or Manual form\n" +
                        "• Telegram Support: @CDLSK7"
                )
            },
            confirmButton = {
                TextButton(onClick = { showHelpDialog = false }) { Text("OK") }
            }
        )
    }

    if (showAdminDeniedDialog) {
        AlertDialog(
            onDismissRequest = { showAdminDeniedDialog = false },
            title = { Text("Administrator Access", fontWeight = FontWeight.Bold) },
            text = {
                Text("Admin Panel access is verified by Firebase Authentication and Firestore role rules. Please sign in with an authorized administrator Google account.")
            },
            confirmButton = {
                TextButton(onClick = { showAdminDeniedDialog = false }) { Text("OK") }
            }
        )
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = TextDark, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
