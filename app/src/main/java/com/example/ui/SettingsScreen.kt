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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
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
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun SettingsScreen(
    userProfile: UserProfile?,
    fallbackName: String,
    fallbackEmail: String,
    fallbackPhoto: String?,
    isCloudSignedIn: Boolean,
    isAdmin: Boolean,
    hasLocalAdmin: Boolean,
    localAdminEmail: String?,
    settings: VpnSettingsState,
    strings: AppStrings,
    onLanguageChange: (String) -> Unit,
    onTunModeChange: (Boolean) -> Unit,
    onAutoRouteChange: (Boolean) -> Unit,
    onAutoReconnectChange: (Boolean) -> Unit,
    onAllowInsecureTlsChange: (Boolean) -> Unit,
    onSaveDns: (String, String) -> Unit,
    onPreferredProtocolChange: (String) -> Unit,
    onRegisterLocalAdmin: suspend (String, String) -> Result<Unit>,
    onVerifyLocalAdmin: suspend (String, String) -> Boolean,
    onLinkGoogleAccount: () -> Unit,
    onOpenAdminPanel: () -> Unit,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showDnsDialog by remember { mutableStateOf(false) }
    var showHelpDialog by remember { mutableStateOf(false) }
    var showAdminAuthDialog by remember { mutableStateOf(false) }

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
                            Text(
                                userProfile?.email?.ifBlank { fallbackEmail } ?: fallbackEmail,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextMuted
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Surface(shape = RoundedCornerShape(8.dp), color = MintContainer) {
                                    Text(
                                        text = if (isCloudSignedIn) "Plan: ${(userProfile?.planTier ?: "free").uppercase()}" else "Mode: DIRECT",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = EmeraldDeep,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                                val expiryText = userProfile?.expiresAt?.toDate()?.let { dateFormatter.format(it) } ?: "No expiry"
                                Surface(shape = RoundedCornerShape(8.dp), color = MintCard) {
                                    Text(
                                        text = if (isCloudSignedIn) "Exp: $expiryText" else "Local Device",
                                        fontSize = 11.sp,
                                        color = TextMuted,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (!isCloudSignedIn) {
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = onLinkGoogleAccount,
                            modifier = Modifier.fillMaxWidth().testTag("link_google_btn"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldDeep)
                        ) {
                            Text(strings.signInGoogle, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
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

            // Admin Panel Card (always visible; opens Gmail & Password gate if locked)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (isAdmin) onOpenAdminPanel() else showAdminAuthDialog = true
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
                            if (isAdmin) strings.adminPanelSubUnlocked else strings.adminPanelSubLocked,
                            fontFamily = if (settings.language == "km") KhmerFontFamily else null,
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
                        "• Direct VPN access without requiring a Google account\n" +
                        "• Khmer & English bilingual interface\n" +
                        "• Import via Clipboard, QR, File, Subscription URL, or Manual form\n" +
                        "• Admin Panel protected by Admin Gmail & Password\n" +
                        "• Telegram Support: @CDLSK7"
                )
            },
            confirmButton = {
                TextButton(onClick = { showHelpDialog = false }) { Text("OK") }
            }
        )
    }

    if (showAdminAuthDialog) {
        val isKm = settings.language == "km"
        var emailInput by remember { mutableStateOf(localAdminEmail ?: "") }
        var passwordInput by remember { mutableStateOf("") }
        var confirmPassword by remember { mutableStateOf("") }
        var showPassword by remember { mutableStateOf(false) }
        var errorText by remember { mutableStateOf<String?>(null) }
        var isSubmitting by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showAdminAuthDialog = false },
            title = {
                Text(
                    text = when {
                        !hasLocalAdmin && isKm -> "បង្កើតគណនី Admin (Gmail & ពាក្យសម្ងាត់)"
                        !hasLocalAdmin -> "Setup Admin Account (Gmail & Password)"
                        isKm -> "ចូលគណនី Admin Panel"
                        else -> "Admin Login (Gmail & Password)"
                    },
                    fontFamily = if (isKm) KhmerFontFamily else null,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = when {
                            !hasLocalAdmin && isKm -> "កំណត់ Gmail និងពាក្យសម្ងាត់ Admin សម្រាប់គ្រប់គ្រង លុប និងនាំចូល System Server ទៅអ្នកប្រើប្រាស់។"
                            !hasLocalAdmin -> "Set up your Admin Gmail and password to manage, delete, and import system servers for users."
                            isKm -> "សូមបញ្ចូល Gmail និងពាក្យសម្ងាត់ Admin ដើម្បីចូលគ្រប់គ្រង Server។"
                            else -> "Enter your registered Admin Gmail and password to manage system servers."
                        },
                        fontFamily = if (isKm) KhmerFontFamily else null,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )

                    OutlinedTextField(
                        value = emailInput,
                        onValueChange = { emailInput = it; errorText = null },
                        label = { Text("Gmail / Email") },
                        placeholder = { Text("admin@gmail.com") },
                        leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth().testTag("admin_email_input")
                    )

                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it; errorText = null },
                        label = { Text(if (isKm) "ពាក្យសម្ងាត់ (យ៉ាងតិច 6 តួ)" else "Password (min 6 chars)") },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = "Toggle password"
                                )
                            }
                        },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth().testTag("admin_password_input")
                    )

                    if (!hasLocalAdmin) {
                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = { confirmPassword = it; errorText = null },
                            label = { Text(if (isKm) "បញ្ជាក់ពាក្យសម្ងាត់" else "Confirm Password") },
                            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier.fillMaxWidth().testTag("admin_confirm_password_input")
                        )
                    }

                    if (errorText != null) {
                        Text(
                            text = errorText.orEmpty(),
                            color = ErrorCrimson,
                            fontFamily = if (isKm) KhmerFontFamily else null,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }

                    if (!isCloudSignedIn) {
                        HorizontalDivider(color = SoftBorder)
                        TextButton(
                            onClick = {
                                showAdminAuthDialog = false
                                onLinkGoogleAccount()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                if (isKm) "ឬចូលដោយ Google Admin សម្រាប់ Cloud Sync"
                                else "Or sign in with Cloud Admin Google Account",
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isSubmitting,
                    onClick = {
                        if (!hasLocalAdmin && passwordInput != confirmPassword) {
                            errorText = if (isKm) "ពាក្យសម្ងាត់ទាំងពីរមិនដូចគ្នាទេ" else "Passwords do not match"
                            return@Button
                        }
                        isSubmitting = true
                        scope.launch {
                            if (!hasLocalAdmin) {
                                val regRes = onRegisterLocalAdmin(emailInput, passwordInput)
                                isSubmitting = false
                                regRes.onSuccess {
                                    showAdminAuthDialog = false
                                    onOpenAdminPanel()
                                }.onFailure { err ->
                                    errorText = err.localizedMessage ?: "Registration failed"
                                }
                            } else {
                                val ok = onVerifyLocalAdmin(emailInput, passwordInput)
                                isSubmitting = false
                                if (ok) {
                                    showAdminAuthDialog = false
                                    onOpenAdminPanel()
                                } else {
                                    errorText = if (isKm) "Gmail ឬពាក្យសម្ងាត់មិនត្រឹមត្រូវទេ" else "Invalid Admin Gmail or password"
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = PureWhite),
                    modifier = Modifier.testTag("admin_login_submit_btn")
                ) {
                    Text(
                        when {
                            !hasLocalAdmin && isKm -> "បង្កើត & ចូល"
                            !hasLocalAdmin -> "Save & Open Admin"
                            isKm -> "ចូលគណនី Admin"
                            else -> "Unlock Admin Panel"
                        }
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showAdminAuthDialog = false }) {
                    Text(if (isKm) "បោះបង់" else "Cancel")
                }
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
