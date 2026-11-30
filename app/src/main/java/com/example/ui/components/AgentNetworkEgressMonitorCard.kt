package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PublicOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.telemetry.AgentEgressEvent
import com.example.engine.telemetry.AgentEgressProfile
import com.example.engine.telemetry.AgentNetworkEgressMonitor
import com.example.engine.telemetry.EgressAlertSeverity
import com.example.engine.telemetry.NetworkEgressSnapshot
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.CrimsonLock
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SovereignEmerald
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Zero-Trust Network Usage & Outgoing Egress Monitor widget for the OMa Management Dashboard.
 * Tracks exact outgoing data bytes per autonomous agent, cross-checks kernel TrafficStats TX bytes,
 * highlights blocked egress attempts, and alerts immediately on unexpected egress.
 */
@Composable
fun AgentNetworkEgressMonitorCard(
    snapshot: NetworkEgressSnapshot,
    onRefreshTrafficStats: () -> Unit,
    onResetCounters: () -> Unit,
    onEngageAirGapLock: () -> Unit,
    onUpdateAlertThreshold: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var showRecentStream by rememberSaveable { mutableStateOf(false) }

    val severityColor = when (snapshot.overallSeverity) {
        EgressAlertSeverity.CLEAN -> SovereignEmerald
        EgressAlertSeverity.MONITORED -> ElectricCyan
        EgressAlertSeverity.WARNING -> AmberSignal
        EgressAlertSeverity.UNEXPECTED -> CrimsonLock
    }

    val maxAgentBytes = remember(snapshot.agents) {
        snapshot.agents.maxOfOrNull { it.outgoingBytes }?.coerceAtLeast(1L) ?: 1L
    }

    SovereignCard(modifier = modifier.fillMaxWidth().testTag("agent_network_egress_monitor_card")) {
        // Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Agent Network Egress Monitor",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    StatusBeaconPill(
                        label = snapshot.overallSeverity.label,
                        accentColor = severityColor
                    )
                }
                Text(
                    text = if (snapshot.airGapEnforced) {
                        "Air-Gap ON · zero external bytes permitted across ${snapshot.agents.size} agents"
                    } else {
                        "Zero-Trust TX metering · ${snapshot.totalRequests} reqs · ${snapshot.totalBlockedAttempts} blocked"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onRefreshTrafficStats,
                    modifier = Modifier.size(48.dp).testTag("egress_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Poll kernel TrafficStats",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = onResetCounters,
                    modifier = Modifier.size(48.dp).testTag("egress_reset_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.RestartAlt,
                        contentDescription = "Reset network egress counters",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Unexpected Egress Zero-Trust Warning Banner
        AnimatedVisibility(
            visible = snapshot.overallSeverity == EgressAlertSeverity.UNEXPECTED,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column {
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CrimsonLock.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, CrimsonLock.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth().testTag("unexpected_egress_alert_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.GppBad,
                                contentDescription = "Unexpected egress alert",
                                tint = CrimsonLock,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Unexpected Outgoing Egress Detected",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = CrimsonLock
                            )
                        }
                        Text(
                            text = buildString {
                                if (snapshot.unexpectedEgressEvents > 0) {
                                    append("${snapshot.unexpectedEgressEvents} flagged agent egress event(s). ")
                                }
                                if (snapshot.unaccountedOsTxBytes > 0L) {
                                    append("Kernel TrafficStats detected ${AgentNetworkEgressMonitor.formatBytes(snapshot.unaccountedOsTxBytes)} unattributed outgoing bytes.")
                                }
                            }.ifBlank { "An agent exceeded its Zero-Trust outgoing byte policy." },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (!snapshot.airGapEnforced) {
                            Button(
                                onClick = onEngageAirGapLock,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CrimsonLock,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier.fillMaxWidth().testTag("egress_emergency_airgap_button")
                            ) {
                                Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Engage Master Air-Gap Lock Now")
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // 3-Column Summary Telemetry Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EgressSummaryTile(
                label = "TOTAL TX",
                value = AgentNetworkEgressMonitor.formatBytes(snapshot.totalOutgoingBytes),
                sublabel = "${snapshot.totalRequests} out · ${AgentNetworkEgressMonitor.formatBytes(snapshot.totalIncomingBytes)} RX",
                accent = if (snapshot.totalOutgoingBytes == 0L) SovereignEmerald else ElectricCyan,
                icon = Icons.Default.Upload,
                modifier = Modifier.weight(1f)
            )
            EgressSummaryTile(
                label = "EXTERNAL",
                value = AgentNetworkEgressMonitor.formatBytes(snapshot.totalExternalOutgoingBytes),
                sublabel = if (snapshot.airGapEnforced) "Air-Gap 0B" else "Limit ${AgentNetworkEgressMonitor.formatBytes(snapshot.alertThresholdBytes)}",
                accent = when {
                    snapshot.totalExternalOutgoingBytes == 0L -> SovereignEmerald
                    snapshot.totalExternalOutgoingBytes >= snapshot.alertThresholdBytes -> CrimsonLock
                    else -> AmberSignal
                },
                icon = if (snapshot.airGapEnforced) Icons.Default.PublicOff else Icons.Default.Security,
                modifier = Modifier.weight(1f)
            )
            EgressSummaryTile(
                label = "OS KERNEL TX",
                value = if (snapshot.osUidTxBytesSupported) {
                    AgentNetworkEgressMonitor.formatBytes(snapshot.osUidTxBytesSession)
                } else {
                    "N/A"
                },
                sublabel = if (snapshot.unaccountedOsTxBytes > 0L) {
                    "+${AgentNetworkEgressMonitor.formatBytes(snapshot.unaccountedOsTxBytes)} drift"
                } else {
                    "0 B unattributed"
                },
                accent = if (snapshot.unaccountedOsTxBytes > 4096L) CrimsonLock else SovereignEmerald,
                icon = Icons.Default.VerifiedUser,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(12.dp))

        // Per-Agent Outgoing Data Breakdown
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Per-Agent Outgoing Bytes",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${snapshot.agents.size} monitored",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = JetBrainsMonoFontFamily,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(8.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            snapshot.agents.forEach { agent ->
                AgentEgressRow(
                    agent = agent,
                    maxBytes = maxAgentBytes
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // Alert Threshold Selector Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Spike Alert Limit",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val presets = listOf(
                    64L * 1024L to "64 KB",
                    256L * 1024L to "256 KB",
                    1024L * 1024L to "1 MB",
                    5L * 1024L * 1024L to "5 MB"
                )
                presets.forEach { (bytes, label) ->
                    val selected = snapshot.alertThresholdBytes == bytes
                    Surface(
                        onClick = { onUpdateAlertThreshold(bytes) },
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(
                            0.75.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.testTag("egress_threshold_${label.replace(" ", "_").lowercase(Locale.US)}")
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

        // Expandable Outgoing Egress Stream
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showRecentStream = !showRecentStream }
                .padding(vertical = 10.dp)
                .testTag("egress_stream_toggle"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Recent Outgoing Egress Audit (${snapshot.recentEvents.size})",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Icon(
                imageVector = if (showRecentStream) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = if (showRecentStream) "Collapse egress log" else "Expand egress log",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        AnimatedVisibility(
            visible = showRecentStream,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            if (snapshot.recentEvents.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "0 outgoing requests recorded this session. All autonomous agents are operating strictly offline with zero egress.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    snapshot.recentEvents.take(12).forEach { event ->
                        EgressEventRow(event = event)
                    }
                }
            }
        }
    }
}

@Composable
private fun EgressSummaryTile(
    label: String,
    value: String,
    sublabel: String,
    accent: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(0.75.dp, accent.copy(alpha = 0.4f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sublabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AgentEgressRow(
    agent: AgentEgressProfile,
    maxBytes: Long
) {
    val accent = when (agent.status) {
        EgressAlertSeverity.CLEAN -> SovereignEmerald
        EgressAlertSeverity.MONITORED -> ElectricCyan
        EgressAlertSeverity.WARNING -> AmberSignal
        EgressAlertSeverity.UNEXPECTED -> CrimsonLock
    }
    val progress = if (agent.outgoingBytes <= 0L) 0f else {
        (agent.outgoingBytes.toFloat() / maxBytes.toFloat()).coerceIn(0.05f, 1f)
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(
            0.75.dp,
            if (agent.status == EgressAlertSeverity.UNEXPECTED) CrimsonLock.copy(alpha = 0.65f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
        ),
        modifier = Modifier.fillMaxWidth().testTag("agent_egress_row_${agent.agentId}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = agent.agentName,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append(agent.role)
                                if (agent.lastHost.isNotBlank()) {
                                    append(" · ")
                                    append(agent.lastHost)
                                }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = AgentNetworkEgressMonitor.formatBytes(agent.outgoingBytes),
                        style = MaterialTheme.typography.labelLarge,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                    val meta = buildString {
                        append("${agent.requestCount} tx")
                        if (agent.blockedCount > 0) append(" · ${agent.blockedCount} blk")
                        if (agent.unexpectedCount > 0) append(" · ${agent.unexpectedCount} alert")
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = if (agent.unexpectedCount > 0) CrimsonLock else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = accent,
                trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
            )
        }
    }
}

@Composable
private fun EgressEventRow(event: AgentEgressEvent) {
    val timeText = remember(event.timestampMs) {
        SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(event.timestampMs))
    }
    val badgeColor = when {
        event.unexpected -> CrimsonLock
        event.blocked -> AmberSignal
        else -> SovereignEmerald
    }
    val badgeLabel = when {
        event.unexpected -> "UNEXPECTED"
        event.blocked -> "BLOCKED"
        else -> event.scope.label.uppercase(Locale.US)
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$timeText · ${event.agentName}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (event.blocked) badgeLabel else "${AgentNetworkEgressMonitor.formatBytes(event.outgoingBytes)} · $badgeLabel",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = badgeColor
                )
            }
            Text(
                text = "${event.method} ${event.endpointPreview}",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = JetBrainsMonoFontFamily,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (event.reason.isNotBlank()) {
                Text(
                    text = event.reason,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (event.unexpected) CrimsonLock else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
