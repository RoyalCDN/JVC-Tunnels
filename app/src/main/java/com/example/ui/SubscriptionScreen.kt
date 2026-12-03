package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.PublishedSubscription
import com.example.model.UserSubscription
import com.example.ui.theme.LocalJvcColors
import com.example.ui.theme.MonoFontFamily
import com.example.vpn.VPNManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SubscriptionScreen(
    userSubscriptions: List<UserSubscription>,
    publishedSubscriptions: List<PublishedSubscription>,
    isBusy: Boolean,
    strings: AppStrings,
    onAddSubscription: (String, String, String, Boolean, Long) -> Unit,
    onRefreshSubscription: (UserSubscription) -> Unit,
    onRefreshAll: () -> Unit,
    onToggleAutoUpdate: (UserSubscription) -> Unit,
    onDeleteSubscription: (String) -> Unit,
    onSyncPublishedSubscription: (PublishedSubscription) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val extra = LocalJvcColors.current
    val dateFormatter = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
    var showAddDialog by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = strings.subscriptionsTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.onBackground
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onRefreshAll,
                        enabled = !isBusy && userSubscriptions.isNotEmpty(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("update_all_subscriptions_btn")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.updateAll, maxLines = 1)
                    }
                    Button(
                        onClick = { showAddDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primary,
                            contentColor = colors.onPrimary
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("add_subscription_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add", maxLines = 1)
                    }
                }
            }

            if (isBusy) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.primary
                )
            }

            Spacer(Modifier.height(12.dp))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 84.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (userSubscriptions.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = colors.surface),
                            border = BorderStroke(1.dp, extra.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    Icons.Default.RssFeed,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(44.dp)
                                )
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = strings.noSubscriptionsYet,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.onSurface
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Add a V2Ray, Xray, Clash, or Base64 subscription link to sync servers, quotas, and expiration info automatically.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurfaceVariant
                                )
                                Spacer(Modifier.height(14.dp))
                                Button(
                                    onClick = { showAddDialog = true },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.primary,
                                        contentColor = colors.onPrimary
                                    )
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text(strings.addSubscription)
                                }
                            }
                        }
                    }
                } else {
                    items(userSubscriptions, key = { it.id }) { sub ->
                        UserSubscriptionCard(
                            sub = sub,
                            dateFormatter = dateFormatter,
                            strings = strings,
                            onRefresh = { onRefreshSubscription(sub) },
                            onToggleAutoUpdate = { onToggleAutoUpdate(sub) },
                            onDelete = { onDeleteSubscription(sub.id) }
                        )
                    }
                }

                if (publishedSubscriptions.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = strings.officialFeedsTitle,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.onSurfaceVariant
                        )
                    }
                    items(publishedSubscriptions, key = { it.id }) { pub ->
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = colors.surface),
                            border = BorderStroke(1.dp, extra.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(colors.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.CloudDownload, contentDescription = null, tint = colors.primary)
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pub.name, fontWeight = FontWeight.Bold, color = colors.onSurface)
                                    Text(
                                        text = pub.url,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                OutlinedButton(
                                    onClick = { onSyncPublishedSubscription(pub) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Sync")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddSubscriptionDialog(
            strings = strings,
            onAdd = { name, url, carrier, auto, hours ->
                showAddDialog = false
                onAddSubscription(name, url, carrier, auto, hours)
            },
            onDismiss = { showAddDialog = false }
        )
    }
}

@Composable
private fun UserSubscriptionCard(
    sub: UserSubscription,
    dateFormatter: SimpleDateFormat,
    strings: AppStrings,
    onRefresh: () -> Unit,
    onToggleAutoUpdate: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val extra = LocalJvcColors.current
    val expiryText = remember(sub.expiresAtMillis) {
        sub.expiresAtMillis?.let { exp ->
            val diffDays = ((exp - System.currentTimeMillis()) / 86_400_000L)
            when {
                diffDays < 0 -> "Expired"
                diffDays == 0L -> "Expires today"
                else -> "${strings.expiresLabel}: ${diffDays}d (${dateFormatter.format(Date(exp)).substringBefore(" ")})"
            }
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("subscription_card_${sub.id}"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        border = BorderStroke(1.dp, extra.cardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = sub.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        val isExpired = sub.expiresAtMillis != null && sub.expiresAtMillis < System.currentTimeMillis()
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isExpired) colors.errorContainer else extra.successBg
                        ) {
                            Text(
                                text = if (isExpired) "EXPIRED" else "ACTIVE",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isExpired) colors.error else extra.success,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        if (sub.autoUpdate) {
                            Surface(shape = RoundedCornerShape(8.dp), color = extra.surfaceElevated) {
                                Text(
                                    text = "AUTO",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.primary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Surface(shape = RoundedCornerShape(8.dp), color = colors.primaryContainer) {
                            Text(
                                text = "${sub.serverCount} ${strings.serverCountLabel}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = sub.url,
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onRefresh, modifier = Modifier.testTag("refresh_sub_${sub.id}")) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh subscription", tint = colors.primary)
                }
                IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_sub_${sub.id}")) {
                    Icon(Icons.Default.Delete, contentDescription = strings.deleteLabel, tint = colors.error)
                }
            }

            if (sub.totalBytes != null && sub.totalBytes > 0L) {
                val used = (sub.usedBytes ?: 0L).coerceAtLeast(0L)
                val ratio = (used.toFloat() / sub.totalBytes.toFloat()).coerceIn(0f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Traffic: ${VPNManager.formatBytes(used)} / ${VPNManager.formatBytes(sub.totalBytes)}",
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp,
                            color = colors.onSurfaceVariant
                        )
                        Text(
                            text = "${(ratio * 100).toInt()}%",
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.primary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { ratio },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50)),
                        color = if (ratio > 0.9f) colors.error else colors.primary,
                        trackColor = extra.surfaceElevated
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    val updatedDate = sub.updatedAt?.toDate()
                    Text(
                        text = "${strings.lastUpdatedLabel}: ${if (updatedDate != null) dateFormatter.format(updatedDate) else "Never"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                    if (expiryText != null) {
                        Text(
                            text = expiryText,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (expiryText == "Expired") colors.error else extra.warning
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "${strings.autoRefreshLabel} (${sub.autoUpdateHours}h)",
                        fontSize = 11.sp,
                        color = colors.onSurfaceVariant
                    )
                    Switch(
                        checked = sub.autoUpdate,
                        onCheckedChange = { onToggleAutoUpdate() }
                    )
                }
            }
        }
    }
}

@Composable
private fun AddSubscriptionDialog(
    strings: AppStrings,
    onAdd: (name: String, url: String, carrier: String, autoUpdate: Boolean, hours: Long) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var carrier by remember { mutableStateOf("Other") }
    var autoUpdate by remember { mutableStateOf(true) }
    var intervalHours by remember { mutableLongStateOf(24L) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.addSubscription, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorMsg = null },
                    label = { Text("Subscription Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it; errorMsg = null },
                    label = { Text("Subscription HTTPS URL") },
                    placeholder = { Text("https://example.com/sub") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Carrier Group", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Metfone", "Cellcard", "Smart", "Other").forEach { c ->
                        FilterChip(selected = carrier == c, onClick = { carrier = c }, label = { Text(c) })
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(strings.autoRefreshLabel)
                    Switch(checked = autoUpdate, onCheckedChange = { autoUpdate = it })
                }
                if (autoUpdate) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(6L, 12L, 24L, 72L).forEach { hrs ->
                            FilterChip(
                                selected = intervalHours == hrs,
                                onClick = { intervalHours = hrs },
                                label = { Text("${hrs}h") }
                            )
                        }
                    }
                }
                if (errorMsg != null) {
                    Text(errorMsg.orEmpty(), color = colors.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedUrl = url.trim()
                    if (name.isBlank() || (!trimmedUrl.startsWith("https://") && !trimmedUrl.startsWith("http://"))) {
                        errorMsg = "Enter a valid name and http/https subscription URL."
                    } else {
                        onAdd(name.trim(), trimmedUrl, carrier, autoUpdate, intervalHours)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary)
            ) {
                Text("Add & Sync")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
