package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.PermDeviceInformation
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.model.ConnectionSession
import com.example.model.NavStyle
import com.example.model.PublicIpInfo
import com.example.model.RouteMode
import com.example.model.SpeedTestResult
import com.example.model.ThemeMode
import com.example.model.VpnLogItem
import com.example.model.VpnServerConfig
import com.example.model.VpnSettingsState
import com.example.ui.theme.KhmerFontFamily
import com.example.ui.theme.LocalJvcColors
import com.example.ui.theme.MonoFontFamily
import com.example.vpn.V2RayEngine
import com.example.vpn.VPNManager

@Composable
fun SettingsScreen(
    isAdmin: Boolean,
    settings: VpnSettingsState,
    selectedServer: VpnServerConfig? = null,
    userSubscriptionsCount: Int = 0,
    publicIpInfo: PublicIpInfo?,
    speedTestResult: SpeedTestResult?,
    isRunningTool: Boolean,
    logs: List<VpnLogItem>,
    history: List<ConnectionSession>,
    strings: AppStrings,
    onBack: (() -> Unit)? = null,
    onOpenSubscriptionsTab: () -> Unit = {},
    onRefreshAllSubscriptions: () -> Unit = {},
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
    onOpenAdminPanel: () -> Unit,
    onSignOutAccount: () -> Unit
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val extra = LocalJvcColors.current
    val coreVer = remember { V2RayEngine().coreVersion() }
    val deviceHardware = remember { "${Build.MANUFACTURER} ${Build.MODEL} • Android ${Build.VERSION.RELEASE}" }
    val deviceAbi = remember { Build.SUPPORTED_ABIS.firstOrNull().orEmpty() }

    var showDnsDialog by remember { mutableStateOf(false) }
    var showRemoteDnsDialog by remember { mutableStateOf(false) }
    var showPortsDialog by remember { mutableStateOf(false) }
    var showAppRoutingDialog by remember { mutableStateOf(false) }
    var showDiagnosticsModal by remember { mutableStateOf(false) }
    var showHelpDialog by remember { mutableStateOf(false) }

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
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = colors.onBackground
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    text = strings.settingsTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.onBackground
                )
            }

            // 1. GENERAL
            SettingsSectionHeader(strings.sectionGeneral)
            SettingsCard {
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
                        label = { Text(strings.themeSystem) },
                        modifier = Modifier.testTag("theme_system_chip")
                    )
                    FilterChip(
                        selected = settings.themeModeEnum == ThemeMode.LIGHT,
                        onClick = { onThemeModeChange(ThemeMode.LIGHT) },
                        label = { Text(strings.themeLight) },
                        modifier = Modifier.testTag("theme_light_chip")
                    )
                    FilterChip(
                        selected = settings.themeModeEnum == ThemeMode.DARK,
                        onClick = { onThemeModeChange(ThemeMode.DARK) },
                        label = { Text(strings.themeDark) },
                        modifier = Modifier.testTag("theme_dark_chip")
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
                            label = { Text("EN") },
                            modifier = Modifier.testTag("lang_en_chip")
                        )
                        FilterChip(
                            selected = settings.language == "km",
                            onClick = { onLanguageChange("km") },
                            label = { Text("ខ្មែរ", fontFamily = KhmerFontFamily) },
                            modifier = Modifier.testTag("lang_km_chip")
                        )
                    }
                }

                HorizontalDivider(color = extra.cardBorder)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Navigation, contentDescription = null, tint = colors.primary)
                        Spacer(Modifier.width(10.dp))
                        Text(strings.navStyleLabel, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = settings.navStyleEnum == NavStyle.CURVE,
                            onClick = { onNavStyleChange(NavStyle.CURVE) },
                            label = { Text(strings.navCurve) },
                            modifier = Modifier.testTag("nav_curve_chip")
                        )
                        FilterChip(
                            selected = settings.navStyleEnum == NavStyle.FLAT,
                            onClick = { onNavStyleChange(NavStyle.FLAT) },
                            label = { Text(strings.navFlat) },
                            modifier = Modifier.testTag("nav_flat_chip")
                        )
                    }
                }
            }

            // 2. DEVICE
            SettingsSectionHeader(strings.sectionDevice)
            SettingsCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.PermDeviceInformation, contentDescription = null, tint = colors.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.deviceIdLabel, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                        Text(
                            text = settings.deviceId.ifBlank { "Generating..." },
                            fontFamily = MonoFontFamily,
                            fontSize = 12.sp,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("Device ID", settings.deviceId))
                        onShowMessage("Device ID copied")
                    }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy Device ID", tint = colors.primary)
                    }
                }

                HorizontalDivider(color = extra.cardBorder)
                SettingToggleRow(strings.publicIpVisibility, settings.showPublicIp, onShowPublicIpChange)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = !isRunningTool) { onCheckPublicIp() }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Public, contentDescription = null, tint = colors.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.checkPublicIp, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                        val ipText = when {
                            !settings.showPublicIp -> "Hidden (enable visibility or tap to resolve)"
                            publicIpInfo == null -> "Tap to inspect current egress IP"
                            else -> "${publicIpInfo.ip} • ${publicIpInfo.country} ${if (publicIpInfo.isp.isNotBlank()) "(${publicIpInfo.isp})" else ""}"
                        }
                        Text(ipText, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    if (isRunningTool) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.onSurfaceVariant)
                    }
                }

                HorizontalDivider(color = extra.cardBorder)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Key, contentDescription = null, tint = colors.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.publicKeyLabel, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                        val pbk = selectedServer?.publicKey?.takeIf { it.isNotBlank() }
                        Text(
                            text = pbk ?: "Auto / None (select a Reality server to inspect pbk)",
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                HorizontalDivider(color = extra.cardBorder)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(strings.deviceInfoLabel, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                    Text(
                        text = "$deviceHardware • ABI $deviceAbi",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                    Text(
                        text = "Xray Core $coreVer • App v${BuildConfig.VERSION_NAME}",
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        color = colors.onSurfaceVariant
                    )
                }
            }

            // 3. TUNNEL & PROXY
            SettingsSectionHeader(strings.sectionTunnelProxy)
            SettingsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = colors.primary)
                    Spacer(Modifier.width(10.dp))
                    Text("Preferred Protocol Filter", fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("AUTO", "VLESS", "VMESS", "TROJAN", "SHADOWSOCKS", "SOCKS", "HTTP").forEach { proto ->
                        FilterChip(
                            selected = settings.preferredProtocol == proto,
                            onClick = { onPreferredProtocolChange(proto) },
                            label = { Text(if (proto == "SHADOWSOCKS") "SS" else proto) }
                        )
                    }
                }
                SettingToggleRow(strings.tunMode, settings.tunModeEnabled, onTunModeChange)
                SettingToggleRow(strings.bypassLan, settings.bypassLan, onBypassLanChange)
                SettingToggleRow(strings.ipv6Support, settings.ipv6Enabled, onIpv6Change)
                SettingToggleRow(strings.autoRoute, settings.autoRouteEnabled, onAutoRouteChange)
                SettingsNavRow(
                    icon = Icons.Default.SettingsEthernet,
                    title = strings.localProxyPorts,
                    subtitle = "SOCKS5 :${settings.localSocksPort}  •  HTTP :${settings.localHttpPort}",
                    onClick = { showPortsDialog = true },
                    testTag = "local_ports_row"
                )
            }

            // 4. DNS SETTINGS
            SettingsSectionHeader(strings.sectionDns)
            SettingsCard {
                SettingsNavRow(
                    icon = Icons.Default.Dns,
                    title = strings.dnsServers,
                    subtitle = "${settings.primaryDns} / ${settings.secondaryDns}",
                    onClick = { showDnsDialog = true },
                    testTag = "custom_dns_row"
                )
                HorizontalDivider(color = extra.cardBorder)
                SettingsNavRow(
                    icon = Icons.Default.Dns,
                    title = strings.remoteDnsLabel,
                    subtitle = settings.remoteDns,
                    onClick = { showRemoteDnsDialog = true },
                    testTag = "remote_dns_row"
                )
                HorizontalDivider(color = extra.cardBorder)
                SettingToggleRow(strings.fakeDnsLabel, settings.fakeDnsEnabled, onFakeDnsChange)
                SettingToggleRow(strings.dnsRoutingLabel, settings.dnsRoutingEnabled, onDnsRoutingChange)
            }

            // 5. ROUTE SETTINGS
            SettingsSectionHeader(strings.sectionRoute)
            SettingsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Route, contentDescription = null, tint = colors.primary)
                    Spacer(Modifier.width(10.dp))
                    Text(strings.routeModeLabel, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        RouteMode.RULE to strings.routeRule,
                        RouteMode.GLOBAL to strings.routeGlobal,
                        RouteMode.DIRECT to strings.routeDirect,
                        RouteMode.BLOCK to strings.routeBlock
                    ).forEach { (mode, label) ->
                        FilterChip(
                            selected = settings.routeModeEnum == mode,
                            onClick = { onRouteModeChange(mode) },
                            label = { Text(label) },
                            modifier = Modifier.testTag("route_mode_${mode.key}")
                        )
                    }
                }
                HorizontalDivider(color = extra.cardBorder)
                SettingsNavRow(
                    icon = Icons.Default.Apps,
                    title = strings.appRoutingLabel,
                    subtitle = if (settings.disallowedApps.isEmpty()) "All apps routed through VPN" else "${settings.disallowedApps.size} app(s) bypassed",
                    onClick = { showAppRoutingDialog = true },
                    testTag = "app_routing_row"
                )
            }

            // 5B. SUBSCRIPTION SETTINGS
            SettingsSectionHeader(strings.subscriptionSettingsSection)
            SettingsCard {
                SettingsNavRow(
                    icon = Icons.Default.RssFeed,
                    title = strings.subscriptionsTitle,
                    subtitle = "$userSubscriptionsCount configured feed(s) • Manage feeds, expiration & intervals",
                    onClick = onOpenSubscriptionsTab,
                    testTag = "settings_manage_subscriptions_row"
                )
                HorizontalDivider(color = extra.cardBorder)
                SettingsNavRow(
                    icon = Icons.Default.Refresh,
                    title = strings.updateAll,
                    subtitle = "Sync all user subscription feeds immediately",
                    onClick = onRefreshAllSubscriptions,
                    testTag = "settings_refresh_all_subs_row"
                )
            }

            // 6. ADVANCED
            SettingsSectionHeader(strings.sectionAdvanced)
            SettingsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Tune, contentDescription = null, tint = colors.primary)
                    Spacer(Modifier.width(10.dp))
                    Text("${strings.connectionTimeoutLabel} (${settings.connectionTimeoutSec}s)", fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(3, 6, 10, 15, 30).forEach { sec ->
                        FilterChip(
                            selected = settings.connectionTimeoutSec == sec,
                            onClick = { onConnectionTimeoutChange(sec) },
                            label = { Text("${sec}s") }
                        )
                    }
                }
                SettingToggleRow(strings.autoReconnect, settings.autoReconnectEnabled, onAutoReconnectChange)
                SettingToggleRow(strings.networkMonitoringLabel, settings.networkMonitoringEnabled, onNetworkMonitoringChange)
                SettingToggleRow(strings.allowInsecureTls, settings.allowInsecureTls, onAllowInsecureTlsChange)

                HorizontalDivider(color = extra.cardBorder)
                Text(strings.logLevelLabel, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("warning", "info", "debug", "error", "none").forEach { lvl ->
                        FilterChip(
                            selected = settings.logLevel == lvl,
                            onClick = { onLogLevelChange(lvl) },
                            label = { Text(lvl.uppercase()) }
                        )
                    }
                }
            }

            // 7. TOOLS
            SettingsSectionHeader(strings.sectionTools)
            SettingsCard {
                SettingsNavRow(
                    icon = Icons.Default.Speed,
                    title = strings.speedTestLabel,
                    subtitle = speedTestResult?.let {
                        "${it.serverLabel}: ↓ ${VPNManager.formatSpeed(it.downloadBps)} • ${it.latencyMs}ms"
                    } ?: "Measure real download throughput & latency",
                    onClick = { if (!isRunningTool) onRunSpeedTest() },
                    testTag = "speed_test_row"
                )
                HorizontalDivider(color = extra.cardBorder)
                SettingsNavRow(
                    icon = Icons.AutoMirrored.Filled.AltRoute,
                    title = strings.pingTestLabel,
                    subtitle = "Measure TCP latency across all configured servers",
                    onClick = onPingAll,
                    testTag = "ping_test_row"
                )
                HorizontalDivider(color = extra.cardBorder)
                SettingsNavRow(
                    icon = Icons.Default.Terminal,
                    title = strings.diagnosticsLabel,
                    subtitle = "${logs.size} log events • ${history.size} recorded session(s)",
                    onClick = { showDiagnosticsModal = true },
                    testTag = "diagnostics_logs_row"
                )
                HorizontalDivider(color = extra.cardBorder)
                SettingsNavRow(
                    icon = Icons.Default.CleaningServices,
                    title = strings.clearCacheLabel,
                    subtitle = "Free temporary runtime logs & app cache files",
                    onClick = onClearCache,
                    testTag = "clear_cache_row"
                )
            }

            if (isAdmin) {
                // Admin Panel Entry (strictly visible only to server-verified ADMIN accounts)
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
                        Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = colors.primary)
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
                colors = CardDefaults.cardColors(containerColor = extra.telegramBg),
                border = BorderStroke(1.dp, extra.telegramAccent.copy(alpha = 0.25f))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = extra.telegramAccent)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.telegramSupportTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.onSurface)
                        Text(strings.telegramSupportSub, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = extra.telegramAccent)
                }
            }

            // Help & Info
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showHelpDialog = true },
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = colors.surface),
                border = BorderStroke(1.dp, extra.cardBorder)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = colors.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.helpAndInfo, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.onSurface)
                        Text(
                            "JVC Tunnels v${BuildConfig.VERSION_NAME} • Xray $coreVer",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.onSurfaceVariant)
                }
            }

            if (isAdmin) {
                OutlinedButton(
                    onClick = onSignOutAccount,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("logout_button"),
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

    if (showDnsDialog) {
        CustomDnsDialog(
            initialPrimary = settings.primaryDns,
            initialSecondary = settings.secondaryDns,
            onSave = { p, s -> onSaveDns(p, s); showDnsDialog = false },
            onDismiss = { showDnsDialog = false }
        )
    }

    if (showRemoteDnsDialog) {
        RemoteDnsDialog(
            initialRemoteDns = settings.remoteDns,
            onSave = { onSaveRemoteDns(it); showRemoteDnsDialog = false },
            onDismiss = { showRemoteDnsDialog = false }
        )
    }

    if (showPortsDialog) {
        LocalPortsDialog(
            initialSocksPort = settings.localSocksPort,
            initialHttpPort = settings.localHttpPort,
            onSave = { s, h -> onSaveLocalPorts(s, h); showPortsDialog = false },
            onDismiss = { showPortsDialog = false }
        )
    }

    if (showAppRoutingDialog) {
        AppRoutingDialog(
            disallowedApps = settings.disallowedApps,
            onToggleApp = onToggleDisallowedApp,
            onDismiss = { showAppRoutingDialog = false }
        )
    }

    if (showDiagnosticsModal) {
        DiagnosticsModal(
            logs = logs,
            history = history,
            strings = strings,
            onClearLogs = onClearLogs,
            onShowMessage = onShowMessage,
            onDismiss = { showDiagnosticsModal = false }
        )
    }

    if (showHelpDialog) {
        AlertDialog(
            onDismissRequest = { showHelpDialog = false },
            title = { Text("JVC Tunnels Information", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "JVC Tunnels supports VLESS, VMess, Trojan, Shadowsocks, SOCKS5, and HTTP proxy over TCP, WebSocket, gRPC, HTTPUpgrade, XHTTP, TLS, and Reality using Android VpnService & HEV SOCKS5 Tunnel.\n\n" +
                        "• Direct VPN access without requiring a Google account\n" +
                        "• Khmer & English bilingual interface • Light & Dark themes\n" +
                        "• Split-tunnel App Routing, Custom/Remote DNS & FakeDNS\n" +
                        "• Telegram Support: @CDLSK7"
                )
            },
            confirmButton = {
                TextButton(onClick = { showHelpDialog = false }) { Text("OK") }
            }
        )
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
    )
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    val extra = LocalJvcColors.current
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        border = BorderStroke(1.dp, extra.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
    }
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = colors.primary)
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.onSurfaceVariant)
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
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
