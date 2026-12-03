package com.example.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PermDeviceInformation
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.R
import com.example.model.ConnectionSession
import com.example.model.NavStyle
import com.example.model.PublicIpInfo
import com.example.model.RouteMode
import com.example.model.SpeedTestResult
import com.example.model.ThemeMode
import com.example.model.UserProfile
import com.example.model.UserSubscription
import com.example.model.VpnLogItem
import com.example.model.VpnServerConfig
import com.example.model.VpnSettingsState
import com.example.ui.theme.KhmerFontFamily
import com.example.ui.theme.LocalJvcColors
import com.example.ui.theme.MonoFontFamily
import com.example.vpn.V2RayEngine

@Composable
fun ProfileScreen(
    userProfile: UserProfile?,
    userSubscriptions: List<UserSubscription>,
    selectedServer: VpnServerConfig?,
    appUserCount: Int,
    isSignedIn: Boolean,
    isAdmin: Boolean,
    settings: VpnSettingsState,
    publicIpInfo: PublicIpInfo?,
    speedTestResult: SpeedTestResult?,
    isRunningTool: Boolean,
    logs: List<VpnLogItem>,
    history: List<ConnectionSession>,
    strings: AppStrings,
    showSettingsSubScreen: Boolean,
    onShowSettingsSubScreenChange: (Boolean) -> Unit,
    onOpenSubscriptionsTab: () -> Unit,
    onRefreshAllSubscriptions: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onLanguageChange: (String) -> Unit,
    onNavStyleChange: (NavStyle) -> Unit,
    onShowPublicIpChange: (Boolean) -> Unit,
    onCheckPublicIp: () -> Unit,
    onTunModeChange: (Boolean) -> Unit,
    onSaveLocalPorts: (Int, Int) -> Unit,
    onBypassLanChange: (Boolean) -> Unit,
    onIpv6Change: (Boolean) -> Unit,
    onAutoRouteChange: (Boolean) -> Unit,
    onSaveDns: (String, String) -> Unit,
    onSaveRemoteDns: (String) -> Unit,
    onFakeDnsChange: (Boolean) -> Unit,
    onDnsRoutingChange: (Boolean) -> Unit,
    onRouteModeChange: (RouteMode) -> Unit,
    onToggleDisallowedApp: (String) -> Unit,
    onConnectionTimeoutChange: (Int) -> Unit,
    onAutoReconnectChange: (Boolean) -> Unit,
    onNetworkMonitoringChange: (Boolean) -> Unit,
    onLogLevelChange: (String) -> Unit,
    onAllowInsecureTlsChange: (Boolean) -> Unit,
    onPreferredProtocolChange: (String) -> Unit,
    onRunSpeedTest: () -> Unit,
    onPingAll: () -> Unit,
    onClearLogs: () -> Unit,
    onClearCache: () -> Unit,
    onShowMessage: (String) -> Unit,
    onSignInAccount: () -> Unit,
    onSignOutAccount: () -> Unit,
    onOpenAdminPanel: () -> Unit
) {
    if (showSettingsSubScreen) {
        BackHandler { onShowSettingsSubScreenChange(false) }
        SettingsScreen(
            isAdmin = isAdmin,
            settings = settings,
            selectedServer = selectedServer,
            userSubscriptionsCount = userSubscriptions.size,
            publicIpInfo = publicIpInfo,
            speedTestResult = speedTestResult,
            isRunningTool = isRunningTool,
            logs = logs,
            history = history,
            strings = strings,
            onBack = { onShowSettingsSubScreenChange(false) },
            onOpenSubscriptionsTab = {
                onShowSettingsSubScreenChange(false)
                onOpenSubscriptionsTab()
            },
            onRefreshAllSubscriptions = onRefreshAllSubscriptions,
            onThemeModeChange = onThemeModeChange,
            onLanguageChange = onLanguageChange,
            onNavStyleChange = onNavStyleChange,
            onShowPublicIpChange = onShowPublicIpChange,
            onCheckPublicIp = onCheckPublicIp,
            onTunModeChange = onTunModeChange,
            onSaveLocalPorts = onSaveLocalPorts,
            onBypassLanChange = onBypassLanChange,
            onIpv6Change = onIpv6Change,
            onAutoRouteChange = onAutoRouteChange,
            onSaveDns = onSaveDns,
            onSaveRemoteDns = onSaveRemoteDns,
            onFakeDnsChange = onFakeDnsChange,
            onDnsRoutingChange = onDnsRoutingChange,
            onRouteModeChange = onRouteModeChange,
            onToggleDisallowedApp = onToggleDisallowedApp,
            onConnectionTimeoutChange = onConnectionTimeoutChange,
            onAutoReconnectChange = onAutoReconnectChange,
            onNetworkMonitoringChange = onNetworkMonitoringChange,
            onLogLevelChange = onLogLevelChange,
            onAllowInsecureTlsChange = onAllowInsecureTlsChange,
            onPreferredProtocolChange = onPreferredProtocolChange,
            onRunSpeedTest = onRunSpeedTest,
            onPingAll = onPingAll,
            onClearLogs = onClearLogs,
            onClearCache = onClearCache,
            onShowMessage = onShowMessage,
            onOpenAdminPanel = onOpenAdminPanel,
            onSignOutAccount = onSignOutAccount
        )
        return
    }

    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val extra = LocalJvcColors.current
    val coreVer = remember { V2RayEngine().coreVersion() }
    val deviceHardware = remember { "${Build.MANUFACTURER} ${Build.MODEL} • Android ${Build.VERSION.RELEASE}" }

    var activeLegalDialog by remember { mutableStateOf<String?>(null) }

    val displayName = when {
        !userProfile?.displayName.isNullOrBlank() -> userProfile.displayName
        isAdmin -> "JVC Admin"
        else -> "JVC User"
    }
    val accountSubtitle = when {
        !userProfile?.email.isNullOrBlank() -> userProfile.email
        else -> "Direct VPN Access • Optional Sign-In"
    }
    val activeSubs = userSubscriptions.count { sub ->
        sub.expiresAtMillis == null || sub.expiresAtMillis >= System.currentTimeMillis()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top JVC Tunnels Branding + Title
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = strings.profileTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.onBackground
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = colors.surface,
                    border = BorderStroke(1.dp, extra.cardBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_jvc_logo_1796175038987),
                            contentDescription = strings.appTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(20.dp)
                                .clip(RoundedCornerShape(6.dp))
                        )
                        Text(
                            text = strings.appTitle,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.onSurface
                        )
                    }
                }
            }

            // V2BOX User Avatar + Account Card
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = colors.surface),
                border = BorderStroke(1.dp, extra.cardBorder),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        val photo = userProfile?.photoUrl
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(listOf(colors.primary, colors.secondary))
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!photo.isNullOrBlank()) {
                                AsyncImage(
                                    model = photo,
                                    contentDescription = displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = displayName,
                                    tint = colors.onPrimary,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = displayName,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (isAdmin) colors.primaryContainer else extra.successBg
                                ) {
                                    Text(
                                        text = if (isAdmin) "ADMIN" else (userProfile?.planTier?.uppercase() ?: "FREE"),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isAdmin) colors.onPrimaryContainer else extra.success,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = accountSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "$appUserCount ${strings.appUsersLabel} • ID: ${settings.deviceId.take(10).ifBlank { "local" }}",
                                fontFamily = MonoFontFamily,
                                fontSize = 11.sp,
                                color = colors.primary
                            )
                        }
                    }

                    HorizontalDivider(color = extra.cardBorder)

                    // Account & Subscription Summary Strip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ProfileStatTile(
                            modifier = Modifier.weight(1f),
                            label = strings.accountInfoLabel,
                            value = (userProfile?.accountStatus ?: "active").uppercase(),
                            accent = extra.success
                        )
                        ProfileStatTile(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(onClick = onOpenSubscriptionsTab),
                            label = strings.subscriptionStatusLabel,
                            value = if (userSubscriptions.isEmpty()) "0 Feeds" else "$activeSubs/${userSubscriptions.size} Active",
                            accent = colors.primary
                        )
                    }

                    OutlinedButton(
                        onClick = if (isSignedIn) onSignOutAccount else onSignInAccount,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag(if (isSignedIn) "profile_signout_btn" else "profile_signin_btn"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isSignedIn) colors.error.copy(alpha = 0.45f) else colors.primary.copy(alpha = 0.55f)
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = if (isSignedIn) colors.error else colors.primary
                        )
                    ) {
                        Icon(
                            imageVector = if (isSignedIn) Icons.AutoMirrored.Filled.ExitToApp else Icons.Default.Person,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isSignedIn) {
                                if (settings.language == "km") "ចាកចេញពីគណនី" else "Sign Out"
                            } else {
                                if (settings.language == "km") "ចូលគណនី Google" else "Sign in with Google"
                            },
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (isAdmin) {
                // Admin Panel Entry (exclusively shown for server-verified ADMIN accounts inside Profile)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenAdminPanel() }
                        .testTag("admin_panel_entry"),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = colors.primaryContainer.copy(alpha = 0.45f)
                    ),
                    border = BorderStroke(1.dp, colors.primary)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = colors.primary)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.adminPanel, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                            Text(
                                strings.adminPanelSubUnlocked,
                                fontFamily = if (settings.language == "km") KhmerFontFamily else null,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.onSurfaceVariant)
                    }
                }
            }

            // Settings Entry
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onShowSettingsSubScreenChange(true) }
                    .testTag("profile_open_settings_btn"),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = colors.surface),
                border = BorderStroke(1.dp, extra.cardBorder)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(extra.surfaceElevated),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = null, tint = colors.primary)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.openSettingsLabel, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                        Text(strings.openSettingsSub, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.onSurfaceVariant)
                }
            }

            // Language & Appearance Preferences directly in Profile
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = colors.surface),
                border = BorderStroke(1.dp, extra.cardBorder)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.DarkMode, contentDescription = null, tint = colors.primary)
                        Spacer(Modifier.width(10.dp))
                        Text(strings.appearanceLabel, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = settings.themeModeEnum == ThemeMode.SYSTEM,
                            onClick = { onThemeModeChange(ThemeMode.SYSTEM) },
                            label = { Text(strings.themeSystem) }
                        )
                        FilterChip(
                            selected = settings.themeModeEnum == ThemeMode.LIGHT,
                            onClick = { onThemeModeChange(ThemeMode.LIGHT) },
                            label = { Text(strings.themeLight) }
                        )
                        FilterChip(
                            selected = settings.themeModeEnum == ThemeMode.DARK,
                            onClick = { onThemeModeChange(ThemeMode.DARK) },
                            label = { Text(strings.themeDark) }
                        )
                    }

                    HorizontalDivider(color = extra.cardBorder)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Language, contentDescription = null, tint = colors.primary)
                            Spacer(Modifier.width(10.dp))
                            Text(strings.languageLabel, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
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
            }

            // Device Information & Version
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = colors.surface),
                border = BorderStroke(1.dp, extra.cardBorder)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.PermDeviceInformation, contentDescription = null, tint = colors.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(strings.deviceInfoLabel, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                        Text(deviceHardware, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        Text(
                            text = "App v${BuildConfig.VERSION_NAME} • Xray Core $coreVer",
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            }

            // Contact Admin via Telegram
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/CDLSK7")))
                        }
                    }
                    .testTag("profile_telegram_card"),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = extra.telegramBg),
                border = BorderStroke(1.dp, extra.telegramAccent.copy(alpha = 0.28f))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Telegram", tint = extra.telegramAccent)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.telegramSupportTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.onSurface)
                        Text(strings.telegramSupportSub, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = extra.telegramAccent)
                }
            }

            // About, Privacy Policy & Terms of Service
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = colors.surface),
                border = BorderStroke(1.dp, extra.cardBorder)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ProfileMenuRow(
                        icon = Icons.Default.Info,
                        title = strings.aboutJvcTitle,
                        onClick = { activeLegalDialog = "about" },
                        testTag = "profile_about_row"
                    )
                    HorizontalDivider(color = extra.cardBorder)
                    ProfileMenuRow(
                        icon = Icons.Default.PrivacyTip,
                        title = strings.privacyPolicyTitle,
                        onClick = { activeLegalDialog = "privacy" },
                        testTag = "profile_privacy_row"
                    )
                    HorizontalDivider(color = extra.cardBorder)
                    ProfileMenuRow(
                        icon = Icons.Default.Description,
                        title = strings.termsOfServiceTitle,
                        onClick = { activeLegalDialog = "terms" },
                        testTag = "profile_terms_row"
                    )
                }
            }

            if (isAdmin) {
                OutlinedButton(
                    onClick = onSignOutAccount,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("profile_lock_admin_btn"),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.5.dp, colors.error.copy(alpha = 0.45f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = colors.errorContainer.copy(alpha = 0.4f),
                        contentColor = colors.error
                    )
                ) {
                    Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(strings.logout, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    activeLegalDialog?.let { mode ->
        val (title, body) = when (mode) {
            "about" -> strings.aboutJvcTitle to (
                "JVC Tunnels v${BuildConfig.VERSION_NAME} (Xray Core $coreVer)\n\n" +
                    "• Protocols: VLESS, VMess, Trojan, Shadowsocks, SOCKS5, HTTP\n" +
                    "• Transports: TCP, WebSocket, gRPC, HTTPUpgrade, XHTTP, TLS & Reality\n" +
                    "• Direct access without mandatory Google sign-in\n" +
                    "• Bilingual Khmer & English V2BOX-inspired experience\n" +
                    "• Telegram Support: @CDLSK7"
                )
            "privacy" -> strings.privacyPolicyTitle to (
                "JVC Tunnels respects your privacy:\n\n" +
                    "1. Traffic Routing: All tunnel traffic is encrypted between your device and the VPN server you select.\n" +
                    "2. No Browsing Logs: JVC Tunnels does not record browsing history, DNS queries, or destination IP payloads externally.\n" +
                    "3. Local Storage: Server configurations, subscriptions, and tunnel preferences are stored locally on your device.\n" +
                    "4. Telemetry Count: An anonymous device presence ping updates the live app user counter so admins can maintain server capacity."
                )
            else -> strings.termsOfServiceTitle to (
                "Terms of Service — JVC Tunnels\n\n" +
                    "1. Lawful Use: You agree to use JVC Tunnels only for lawful networking, privacy protection, and authorized access.\n" +
                    "2. Server Configurations: Users are responsible for custom nodes and subscription URLs they import.\n" +
                    "3. Service Availability: Public and carrier nodes are maintained on a best-effort basis; contact @CDLSK7 on Telegram for support."
                )
        }
        AlertDialog(
            onDismissRequest = { activeLegalDialog = null },
            title = { Text(title, fontWeight = FontWeight.Bold) },
            text = { Text(body, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant) },
            confirmButton = {
                TextButton(onClick = { activeLegalDialog = null }) { Text("OK") }
            }
        )
    }
}

@Composable
private fun ProfileStatTile(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    accent: Color
) {
    val extra = LocalJvcColors.current
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = extra.surfaceElevated
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, fontSize = 11.sp, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ProfileMenuRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = colors.primary)
        Spacer(Modifier.width(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = colors.onSurface,
            modifier = Modifier.weight(1f)
        )
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.onSurfaceVariant)
    }
}
