package com.example.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.model.Announcement
import com.example.model.UserProfile
import com.example.model.VpnConnectionState
import com.example.model.VpnLogItem
import com.example.model.VpnServerConfig
import com.example.model.VpnTelemetry
import com.example.ui.theme.EmeraldBright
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
import com.example.ui.theme.TelegramBg
import com.example.ui.theme.TelegramBlue
import com.example.ui.theme.TextDark
import com.example.ui.theme.TextMuted
import com.example.vpn.VPNManager

@Composable
fun DashboardScreen(
    userProfile: UserProfile?,
    fallbackName: String,
    fallbackPhotoUrl: String?,
    telemetry: VpnTelemetry,
    selectedServer: VpnServerConfig?,
    recentLogs: List<VpnLogItem>,
    announcements: List<Announcement> = emptyList(),
    appUserCount: Int = 1,
    strings: AppStrings,
    onPowerClick: () -> Unit,
    onRefreshClick: () -> Unit,
    onToggleFavorite: (VpnServerConfig) -> Unit,
    onOpenServerList: () -> Unit
) {
    val context = LocalContext.current
    var showNotificationsDialog by remember { mutableStateOf(false) }

    val isConnected = telemetry.state == VpnConnectionState.CONNECTED
    val isConnecting = telemetry.state == VpnConnectionState.CONNECTING ||
        telemetry.state == VpnConnectionState.RECONNECTING

    val infiniteTransition = rememberInfiniteTransition(label = "vpn_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = if (isConnected || isConnecting) 1.18f else 1.02f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )
    val buttonScale by animateFloatAsState(
        targetValue = if (isConnected) 1.03f else 1.0f,
        animationSpec = spring(dampingRatio = 0.6f),
        label = "btn_scale"
    )

    val ringColor by animateColorAsState(
        targetValue = when (telemetry.state) {
            VpnConnectionState.CONNECTED -> EmeraldBright
            VpnConnectionState.CONNECTING, VpnConnectionState.RECONNECTING -> StatusAmber
            VpnConnectionState.ERROR -> ErrorCrimson
            VpnConnectionState.DISCONNECTED -> EmeraldPrimary.copy(alpha = 0.3f)
        },
        label = "ring_color"
    )

    val statusText = when (telemetry.state) {
        VpnConnectionState.CONNECTED -> strings.statusConnected
        VpnConnectionState.CONNECTING -> strings.statusConnecting
        VpnConnectionState.RECONNECTING -> strings.statusReconnecting
        VpnConnectionState.ERROR -> strings.statusError
        VpnConnectionState.DISCONNECTED -> strings.statusDisconnected
    }

    val statusBg = when (telemetry.state) {
        VpnConnectionState.CONNECTED -> MintContainer
        VpnConnectionState.CONNECTING, VpnConnectionState.RECONNECTING -> StatusAmberBg
        VpnConnectionState.ERROR -> ErrorBg
        VpnConnectionState.DISCONNECTED -> Color(0xFFEDF2EF)
    }

    val statusFg = when (telemetry.state) {
        VpnConnectionState.CONNECTED -> EmeraldDeep
        VpnConnectionState.CONNECTING, VpnConnectionState.RECONNECTING -> StatusAmber
        VpnConnectionState.ERROR -> ErrorCrimson
        VpnConnectionState.DISCONNECTED -> TextMuted
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MintSurface)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top Header: Profile + Actions (Notification, Refresh, Favorite)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(EmeraldPrimary),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "JVC",
                        color = PureWhite,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = strings.appTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MintContainer
                        ) {
                            Text(
                                text = "VLESS • VMESS",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldDeep,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MintCard,
                            border = BorderStroke(1.dp, SoftBorder),
                            modifier = Modifier.testTag("dashboard_user_count_badge")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Group,
                                    contentDescription = strings.appUsersLabel,
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "$appUserCount ${strings.appUsersLabel}",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldDeep
                                )
                            }
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { showNotificationsDialog = true },
                    modifier = Modifier.testTag("dashboard_notification_btn")
                ) {
                    Box {
                        Icon(
                            imageVector = Icons.Default.Notifications,
                            contentDescription = "Notifications",
                            tint = TextDark
                        )
                        if (announcements.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .align(Alignment.TopEnd)
                                    .clip(CircleShape)
                                    .background(ErrorCrimson)
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onRefreshClick,
                    modifier = Modifier.testTag("dashboard_refresh_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Refresh servers and ping",
                        tint = TextDark
                    )
                }
                IconButton(
                    onClick = { selectedServer?.let(onToggleFavorite) },
                    enabled = selectedServer != null,
                    modifier = Modifier.testTag("dashboard_favorite_btn")
                ) {
                    Icon(
                        imageVector = if (selectedServer?.favorite == true) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        contentDescription = "Toggle favorite server",
                        tint = if (selectedServer?.favorite == true) StatusAmber else TextDark
                    )
                }
            }
        }

        val topAnnouncement = announcements.firstOrNull()
        if (topAnnouncement != null) {
            Spacer(modifier = Modifier.height(10.dp))
            val bannerBg = when (topAnnouncement.priority) {
                "urgent" -> ErrorBg
                "warning" -> StatusAmberBg
                else -> MintCard
            }
            val bannerAccent = when (topAnnouncement.priority) {
                "urgent" -> ErrorCrimson
                "warning" -> StatusAmber
                else -> EmeraldPrimary
            }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .clickable { showNotificationsDialog = true }
                    .testTag("dashboard_announcement_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = bannerBg),
                border = BorderStroke(1.dp, bannerAccent.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(bannerAccent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Campaign,
                            contentDescription = strings.announcementsTitle,
                            tint = bannerAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = topAnnouncement.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = TextDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = topAnnouncement.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (announcements.size > 1) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = PureWhite
                        ) {
                            Text(
                                text = "+${announcements.size - 1}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = bannerAccent,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Large VPN Power Button
        Box(
            modifier = Modifier.size(216.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(196.dp)
                    .scale(pulseScale)
                    .clip(CircleShape)
                    .background(ringColor.copy(alpha = if (isConnected || isConnecting) 0.16f else 0.08f))
            )
            Surface(
                modifier = Modifier
                    .size(164.dp)
                    .scale(buttonScale)
                    .shadow(
                        elevation = if (isConnected) 18.dp else 8.dp,
                        shape = CircleShape,
                        ambientColor = EmeraldPrimary.copy(alpha = 0.35f)
                    )
                    .clip(CircleShape)
                    .clickable(onClick = onPowerClick)
                    .testTag("vpn_power_button"),
                shape = CircleShape,
                color = PureWhite,
                border = BorderStroke(
                    width = 4.dp,
                    brush = Brush.linearGradient(
                        colors = when (telemetry.state) {
                            VpnConnectionState.CONNECTED -> listOf(EmeraldPrimary, EmeraldBright)
                            VpnConnectionState.CONNECTING, VpnConnectionState.RECONNECTING -> listOf(StatusAmber, StatusAmber.copy(alpha = 0.6f))
                            VpnConnectionState.ERROR -> listOf(ErrorCrimson, ErrorCrimson.copy(alpha = 0.6f))
                            VpnConnectionState.DISCONNECTED -> listOf(SoftBorder, EmeraldPrimary.copy(alpha = 0.45f))
                        }
                    )
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            if (isConnected) {
                                Brush.radialGradient(listOf(MintCard, PureWhite))
                            } else {
                                Brush.radialGradient(listOf(PureWhite, MintSurface))
                            }
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PowerSettingsNew,
                        contentDescription = if (isConnected) strings.tapToDisconnect else strings.tapToConnect,
                        tint = when (telemetry.state) {
                            VpnConnectionState.CONNECTED -> EmeraldPrimary
                            VpnConnectionState.CONNECTING, VpnConnectionState.RECONNECTING -> StatusAmber
                            VpnConnectionState.ERROR -> ErrorCrimson
                            VpnConnectionState.DISCONNECTED -> TextMuted
                        },
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (isConnected || isConnecting) strings.tapToDisconnect else strings.tapToConnect,
                        style = MaterialTheme.typography.labelMedium,
                        color = TextMuted
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Connection status pill + timer
        Surface(
            shape = RoundedCornerShape(50),
            color = statusBg
        ) {
            Text(
                text = statusText,
                color = statusFg,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("vpn_status_badge")
            )
        }

        if (!telemetry.errorMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = telemetry.errorMessage,
                color = ErrorCrimson,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = VPNManager.formatDuration(telemetry.durationSeconds),
            fontFamily = MonoFontFamily,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            color = TextDark,
            modifier = Modifier.testTag("vpn_duration_timer")
        )

        Spacer(modifier = Modifier.height(20.dp))

        // Download / Upload / Total Usage Cards
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TelemetryStatCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.ArrowDownward,
                iconTint = EmeraldPrimary,
                label = strings.downloadSpeed,
                value = VPNManager.formatSpeed(telemetry.downloadBytesPerSec)
            )
            TelemetryStatCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.ArrowUpward,
                iconTint = TelegramBlue,
                label = strings.uploadSpeed,
                value = VPNManager.formatSpeed(telemetry.uploadBytesPerSec)
            )
            TelemetryStatCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.DataUsage,
                iconTint = EmeraldDeep,
                label = strings.totalUsage,
                value = VPNManager.formatBytes(telemetry.totalRxBytes + telemetry.totalTxBytes)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Current Server Information Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .clickable(onClick = onOpenServerList)
                .testTag("current_server_card"),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = PureWhite),
            border = BorderStroke(1.dp, SoftBorder),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MintCard),
                    contentAlignment = Alignment.Center
                ) {
                    if (selectedServer != null) {
                        Text(
                            text = selectedServer.countryCode,
                            fontWeight = FontWeight.ExtraBold,
                            color = EmeraldDeep,
                            fontSize = 15.sp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Dns,
                            contentDescription = null,
                            tint = EmeraldPrimary
                        )
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.currentServer,
                        style = MaterialTheme.typography.labelMedium,
                        color = TextMuted
                    )
                    Text(
                        text = selectedServer?.name ?: strings.noServerSelected,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (selectedServer != null) {
                            "${selectedServer.carrierGroup} • ${selectedServer.protocol} • ${selectedServer.transport}/${selectedServer.security}"
                        } else {
                            strings.selectServerPrompt
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val ping = telemetry.latencyMs ?: selectedServer?.latencyMs
                if (ping != null && ping > 0) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MintContainer
                    ) {
                        Text(
                            text = "${ping}ms",
                            fontFamily = MonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldDeep,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Choose server",
                    tint = TextMuted
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Telegram Support Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .clickable {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/CDLSK7"))
                    runCatching { context.startActivity(intent) }
                }
                .testTag("telegram_support_card"),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = TelegramBg),
            border = BorderStroke(1.dp, TelegramBlue.copy(alpha = 0.25f))
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(TelegramBlue),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Telegram",
                        tint = PureWhite,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.telegramSupportTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextDark
                    )
                    Text(
                        text = strings.telegramSupportSub,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = TelegramBlue
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))
    }

    if (showNotificationsDialog) {
        AlertDialog(
            onDismissRequest = { showNotificationsDialog = false },
            title = { Text(strings.announcementsTitle, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (announcements.isEmpty()) {
                        Text(strings.noAnnouncementsYet, color = TextMuted)
                    } else {
                        announcements.forEach { ann ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MintSurface,
                                border = BorderStroke(1.dp, SoftBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(ann.title, fontWeight = FontWeight.Bold, color = TextDark)
                                    Text(ann.message, style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                                }
                            }
                        }
                    }
                    if (recentLogs.isNotEmpty()) {
                        Text("Recent Tunnel Events", fontWeight = FontWeight.Bold, color = TextDark)
                        recentLogs.take(4).forEach { log ->
                            Text(
                                text = "• [${log.tag}] ${log.message}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNotificationsDialog = false }) {
                    Text("OK")
                }
            }
        )
    }
}

@Composable
private fun TelemetryStatCard(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    iconTint: Color,
    label: String,
    value: String
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, SoftBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(iconTint.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = iconTint,
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = value,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = TextDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 11.sp,
                color = TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
