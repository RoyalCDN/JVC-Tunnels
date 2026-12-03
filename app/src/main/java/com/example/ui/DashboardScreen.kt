package com.example.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.Announcement
import com.example.model.VpnConnectionState
import com.example.model.VpnLogItem
import com.example.model.VpnServerConfig
import com.example.model.VpnTelemetry
import com.example.ui.theme.LocalJvcColors
import com.example.ui.theme.MonoFontFamily
import com.example.vpn.VPNManager

@Composable
fun DashboardScreen(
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
    val extra = LocalJvcColors.current
    val colors = MaterialTheme.colorScheme
    var showNotificationsDialog by remember { mutableStateOf(false) }

    val isConnected = telemetry.state == VpnConnectionState.CONNECTED
    val isConnecting = telemetry.state == VpnConnectionState.CONNECTING ||
        telemetry.state == VpnConnectionState.RECONNECTING
    val isDisconnecting = telemetry.state == VpnConnectionState.DISCONNECTING
    val isTransitioning = isConnecting || isDisconnecting

    val infiniteTransition = rememberInfiniteTransition(label = "v2box_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = if (isConnected || isTransitioning) 1.15f else 1.03f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )
    val sweepAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "connect_sweep"
    )
    val buttonScale by animateFloatAsState(
        targetValue = if (isConnected) 1.03f else 1.0f,
        animationSpec = spring(dampingRatio = 0.65f),
        label = "btn_scale"
    )

    val ringColor by animateColorAsState(
        targetValue = when (telemetry.state) {
            VpnConnectionState.CONNECTED -> extra.success
            VpnConnectionState.CONNECTING, VpnConnectionState.RECONNECTING, VpnConnectionState.DISCONNECTING -> extra.warning
            VpnConnectionState.ERROR -> colors.error
            VpnConnectionState.DISCONNECTED -> colors.primary.copy(alpha = 0.28f)
        },
        label = "ring_color"
    )

    val statusText = when (telemetry.state) {
        VpnConnectionState.CONNECTED -> strings.statusConnected
        VpnConnectionState.CONNECTING -> strings.statusConnecting
        VpnConnectionState.RECONNECTING -> strings.statusReconnecting
        VpnConnectionState.DISCONNECTING -> strings.statusDisconnecting
        VpnConnectionState.ERROR -> strings.statusError
        VpnConnectionState.DISCONNECTED -> strings.statusDisconnected
    }

    val statusBg = when (telemetry.state) {
        VpnConnectionState.CONNECTED -> extra.successBg
        VpnConnectionState.CONNECTING, VpnConnectionState.RECONNECTING, VpnConnectionState.DISCONNECTING -> extra.warningBg
        VpnConnectionState.ERROR -> colors.errorContainer
        VpnConnectionState.DISCONNECTED -> extra.surfaceElevated
    }

    val statusFg = when (telemetry.state) {
        VpnConnectionState.CONNECTED -> extra.success
        VpnConnectionState.CONNECTING, VpnConnectionState.RECONNECTING, VpnConnectionState.DISCONNECTING -> extra.warning
        VpnConnectionState.ERROR -> colors.error
        VpnConnectionState.DISCONNECTED -> colors.onSurfaceVariant
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // V2BOX 2026 Top Bar: Branding, User Count & Quick Actions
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
                Surface(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp)),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.35f))
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_jvc_logo_1796175038987),
                        contentDescription = strings.appTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = strings.appTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = colors.primaryContainer
                        ) {
                            Text(
                                text = "XRAY 2026 • TUN",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = colors.surface,
                            border = BorderStroke(1.dp, extra.cardBorder),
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
                                    tint = colors.primary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "$appUserCount ${strings.appUsersLabel}",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.onSurface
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
                            contentDescription = strings.announcementsTitle,
                            tint = colors.onBackground
                        )
                        if (announcements.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .align(Alignment.TopEnd)
                                    .clip(CircleShape)
                                    .background(colors.error)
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
                        contentDescription = strings.refreshServers,
                        tint = colors.onBackground
                    )
                }
                IconButton(
                    onClick = { selectedServer?.let(onToggleFavorite) },
                    enabled = selectedServer != null,
                    modifier = Modifier.testTag("dashboard_favorite_btn")
                ) {
                    Icon(
                        imageVector = if (selectedServer?.favorite == true) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        contentDescription = strings.favorites,
                        tint = if (selectedServer?.favorite == true) extra.warning else colors.onBackground
                    )
                }
            }
        }

        // Announcements Banner
        val topAnnouncement = announcements.firstOrNull()
        if (topAnnouncement != null) {
            Spacer(modifier = Modifier.height(10.dp))
            val bannerBg = when (topAnnouncement.priority) {
                "urgent" -> colors.errorContainer
                "warning" -> extra.warningBg
                else -> extra.surfaceElevated
            }
            val bannerAccent = when (topAnnouncement.priority) {
                "urgent" -> colors.error
                "warning" -> extra.warning
                else -> colors.primary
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
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = topAnnouncement.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (announcements.size > 1) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = colors.surface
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

        Spacer(modifier = Modifier.height(16.dp))

        // V2BOX Central Hero Connect / Disconnect Orbital Button
        Box(
            modifier = Modifier.size(216.dp),
            contentAlignment = Alignment.Center
        ) {
            // Outer Ambient Pulse Halo
            Box(
                modifier = Modifier
                    .size(196.dp)
                    .scale(pulseScale)
                    .clip(CircleShape)
                    .background(ringColor.copy(alpha = if (isConnected || isTransitioning) 0.18f else 0.08f))
            )

            // Animated Connecting Sweep Ring
            if (isTransitioning) {
                Canvas(modifier = Modifier.size(182.dp)) {
                    drawArc(
                        color = ringColor,
                        startAngle = sweepAngle,
                        sweepAngle = 110f,
                        useCenter = false,
                        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .size(164.dp)
                    .scale(buttonScale)
                    .shadow(
                        elevation = if (isConnected) 18.dp else 8.dp,
                        shape = CircleShape,
                        ambientColor = colors.primary.copy(alpha = 0.35f),
                        spotColor = colors.primary.copy(alpha = 0.35f)
                    )
                    .clip(CircleShape)
                    .clickable(enabled = !isDisconnecting, onClick = onPowerClick)
                    .testTag("vpn_power_button"),
                shape = CircleShape,
                color = colors.surface,
                border = BorderStroke(
                    width = 3.5.dp,
                    brush = Brush.linearGradient(
                        colors = when (telemetry.state) {
                            VpnConnectionState.CONNECTED -> listOf(colors.primary, colors.secondary)
                            VpnConnectionState.CONNECTING, VpnConnectionState.RECONNECTING, VpnConnectionState.DISCONNECTING ->
                                listOf(extra.warning, extra.warning.copy(alpha = 0.6f))
                            VpnConnectionState.ERROR -> listOf(colors.error, colors.error.copy(alpha = 0.6f))
                            VpnConnectionState.DISCONNECTED -> listOf(extra.cardBorder, colors.primary.copy(alpha = 0.45f))
                        }
                    )
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            if (isConnected) {
                                Brush.radialGradient(listOf(colors.primaryContainer.copy(alpha = 0.55f), colors.surface))
                            } else {
                                Brush.radialGradient(listOf(colors.surface, extra.surfaceElevated.copy(alpha = 0.55f)))
                            }
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PowerSettingsNew,
                        contentDescription = if (isConnected || isConnecting) strings.tapToDisconnect else strings.tapToConnect,
                        tint = when (telemetry.state) {
                            VpnConnectionState.CONNECTED -> extra.success
                            VpnConnectionState.CONNECTING, VpnConnectionState.RECONNECTING, VpnConnectionState.DISCONNECTING -> extra.warning
                            VpnConnectionState.ERROR -> colors.error
                            VpnConnectionState.DISCONNECTED -> colors.onSurfaceVariant
                        },
                        modifier = Modifier.size(54.dp)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = when {
                            isDisconnecting -> strings.statusDisconnecting
                            isConnected || isConnecting -> strings.tapToDisconnect
                            else -> strings.tapToConnect
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Status Pill + Duration Timer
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
                color = colors.error,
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
            color = colors.onBackground,
            modifier = Modifier.testTag("vpn_duration_timer")
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Live Speed Grid (Download & Upload speeds + Total Traffic)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TelemetryStatCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.ArrowDownward,
                iconTint = extra.success,
                label = strings.downloadSpeed,
                value = VPNManager.formatSpeed(telemetry.downloadBytesPerSec),
                subValue = "${strings.totalDownloaded}: ${VPNManager.formatBytes(telemetry.totalRxBytes)}"
            )
            TelemetryStatCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.ArrowUpward,
                iconTint = extra.telegramAccent,
                label = strings.uploadSpeed,
                value = VPNManager.formatSpeed(telemetry.uploadBytesPerSec),
                subValue = "${strings.totalUploaded}: ${VPNManager.formatBytes(telemetry.totalTxBytes)}"
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Secondary Engine Telemetry Strip (Total Data • Protocol • Ping)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val activeServerRef = telemetry.activeServer ?: selectedServer
            val activePing = telemetry.latencyMs ?: activeServerRef?.latencyMs
            CompactTelemetryTile(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.DataUsage,
                tint = colors.primary,
                label = strings.totalUsage,
                value = VPNManager.formatBytes(telemetry.totalRxBytes + telemetry.totalTxBytes)
            )
            CompactTelemetryTile(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.Shield,
                tint = colors.secondary,
                label = strings.protocolLabel,
                value = activeServerRef?.protocolEnum?.label ?: "—"
            )
            CompactTelemetryTile(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.Speed,
                tint = if (activePing != null && activePing > 0 && activePing < 180) extra.success else extra.warning,
                label = strings.latencyLabel,
                value = if (activePing != null && activePing > 0) "${activePing}ms" else "—"
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Selected Server Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .clickable(onClick = onOpenServerList)
                .testTag("current_server_card"),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = colors.surface),
            border = BorderStroke(1.dp, extra.cardBorder),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(extra.surfaceElevated),
                    contentAlignment = Alignment.Center
                ) {
                    if (selectedServer != null) {
                        Text(
                            text = selectedServer.countryCode.uppercase().take(2),
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.primary,
                            fontSize = 15.sp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Dns,
                            contentDescription = null,
                            tint = colors.primary
                        )
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.currentServer,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant
                    )
                    Text(
                        text = selectedServer?.name ?: strings.noServerSelected,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (selectedServer != null) {
                            "${selectedServer.carrierGroup} • ${selectedServer.protocolEnum.label} • ${selectedServer.transport}/${selectedServer.security}"
                        } else {
                            strings.selectServerPrompt
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val ping = telemetry.latencyMs ?: selectedServer?.latencyMs
                if (ping != null && ping > 0) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.primaryContainer
                    ) {
                        Text(
                            text = "${ping}ms",
                            fontFamily = MonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = strings.navServers,
                    tint = colors.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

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
            colors = CardDefaults.cardColors(containerColor = extra.telegramBg),
            border = BorderStroke(1.dp, extra.telegramAccent.copy(alpha = 0.25f))
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(extra.telegramAccent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Telegram",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.telegramSupportTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.onSurface
                    )
                    Text(
                        text = strings.telegramSupportSub,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = extra.telegramAccent
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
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
                        Text(strings.noAnnouncementsYet, color = colors.onSurfaceVariant)
                    } else {
                        announcements.forEach { ann ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = extra.surfaceElevated,
                                border = BorderStroke(1.dp, extra.cardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(ann.title, fontWeight = FontWeight.Bold, color = colors.onSurface)
                                    Text(ann.message, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    if (recentLogs.isNotEmpty()) {
                        Text("Recent Tunnel Events", fontWeight = FontWeight.Bold, color = colors.onSurface)
                        recentLogs.take(4).forEach { log ->
                            Text(
                                text = "• [${log.tag}] ${log.message}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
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
    value: String,
    subValue: String
) {
    val colors = MaterialTheme.colorScheme
    val extra = LocalJvcColors.current
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        border = BorderStroke(1.dp, extra.cardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(iconTint.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = iconTint,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = value,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subValue,
                fontFamily = MonoFontFamily,
                fontSize = 11.sp,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CompactTelemetryTile(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    tint: Color,
    label: String,
    value: String
) {
    val colors = MaterialTheme.colorScheme
    val extra = LocalJvcColors.current
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        border = BorderStroke(1.dp, extra.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = label,
                    fontSize = 11.sp,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
