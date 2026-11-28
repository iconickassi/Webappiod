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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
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
import com.example.data.local.AgentCommandLogEntity
import com.example.data.local.AgentStatusLogEntity
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.CrimsonLock
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SovereignEmerald
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Expandable Command Audit Log card for the Operations Dashboard.
 * Tracks every agent action with exact timestamps, status pills, latency, and expandable audit payloads.
 */
@Composable
fun ExpandableCommandLogCard(
    logs: List<AgentCommandLogEntity>,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    var sectionExpanded by rememberSaveable { mutableStateOf(true) }
    var statusFilter by rememberSaveable { mutableStateOf("ALL") }
    var showAllEntries by rememberSaveable { mutableStateOf(false) }
    val expandedRows = remember { mutableStateMapOf<Long, Boolean>() }

    val timeFmt = remember { SimpleDateFormat("MMM d · HH:mm:ss", Locale.US) }
    val filteredLogs = remember(logs, statusFilter) {
        when (statusFilter) {
            "SUCCESS" -> logs.filter { it.status == "SUCCESS" }
            "ISSUES" -> logs.filter { it.status == "FAILED" || it.status == "BLOCKED" }
            "ADVISORY" -> logs.filter { it.status == "ADVISORY" }
            else -> logs
        }
    }
    val visibleLogs = if (showAllEntries) filteredLogs else filteredLogs.take(8)
    val successCount = remember(logs) { logs.count { it.status == "SUCCESS" } }
    val issueCount = remember(logs) { logs.count { it.status == "FAILED" || it.status == "BLOCKED" } }

    SovereignCard(modifier = modifier.fillMaxWidth().testTag("oma_command_log_card")) {
        // Collapsible Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .clickable { sectionExpanded = !sectionExpanded }
                .padding(vertical = 2.dp)
                .testTag("oma_command_log_toggle"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    Icons.Default.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Column {
                    Text(
                        "Command Audit Log (${logs.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "$successCount succeeded · $issueCount flagged · tap any row to inspect",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (logs.isNotEmpty()) {
                    IconButton(
                        onClick = onClearLogs,
                        modifier = Modifier.size(40.dp).testTag("oma_command_log_clear")
                    ) {
                        Icon(
                            Icons.Default.DeleteSweep,
                            contentDescription = "Clear command audit log",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Icon(
                    if (sectionExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (sectionExpanded) "Collapse command log" else "Expand command log",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        AnimatedVisibility(
            visible = sectionExpanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "ALL" to "All (${logs.size})",
                        "SUCCESS" to "Success ($successCount)",
                        "ISSUES" to "Blocked/Failed ($issueCount)",
                        "ADVISORY" to "Advisory"
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = statusFilter == key,
                            onClick = { statusFilter = key },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("oma_cmd_filter_${key.lowercase(Locale.US)}")
                        )
                    }
                }

                if (visibleLogs.isEmpty()) {
                    Text(
                        "No command log entries match this filter yet. Every agent action is recorded here automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        visibleLogs.forEach { entry ->
                            val isRowExpanded = expandedRows[entry.id] == true
                            CommandLogEntryRow(
                                entry = entry,
                                formattedTime = timeFmt.format(Date(entry.createdAt)),
                                expanded = isRowExpanded,
                                onToggleExpand = { expandedRows[entry.id] = !isRowExpanded }
                            )
                        }
                    }

                    if (filteredLogs.size > 8) {
                        TextButton(
                            onClick = { showAllEntries = !showAllEntries },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text(
                                if (showAllEntries) "Show recent 8" else "Show all ${filteredLogs.size} entries",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommandLogEntryRow(
    entry: AgentCommandLogEntity,
    formattedTime: String,
    expanded: Boolean,
    onToggleExpand: () -> Unit
) {
    val (accent, icon) = when (entry.status) {
        "SUCCESS" -> SovereignEmerald to Icons.Default.CheckCircle
        "FAILED" -> CrimsonLock to Icons.Default.ErrorOutline
        "BLOCKED" -> AmberSignal to Icons.Default.WarningAmber
        else -> ElectricCyan to Icons.Default.Info
    }

    Surface(
        onClick = onToggleExpand,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(
            0.75.dp,
            if (expanded) accent.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
        ),
        modifier = Modifier.fillMaxWidth().testTag("oma_command_log_row_${entry.id}")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(icon, contentDescription = entry.status, tint = accent, modifier = Modifier.size(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "${entry.actionType.replace('_', ' ')} · ${entry.agentName}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${entry.target.ifBlank { "Platform" }} · $formattedTime · ${entry.durationMs}ms",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    StatusBeaconPill(label = entry.status, accentColor = accent)
                    Icon(
                        if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "Collapse details" else "Expand details",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Text(
                entry.detailSummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (expanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis
            )

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    if (entry.commandInput.isNotBlank()) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Triggering Command", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text(entry.commandInput, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                    if (entry.auditPayload.isNotBlank()) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(
                                text = entry.auditPayload,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth().padding(10.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Live Agent Status Log card for the Operations Dashboard.
 * Displays current live status beacons per agent and an expandable chronological transition feed.
 */
@Composable
fun AgentStatusLogCard(
    statusLogs: List<AgentStatusLogEntity>,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    var sectionExpanded by rememberSaveable { mutableStateOf(true) }
    var selectedAgent by rememberSaveable { mutableStateOf("ALL") }
    var showAll by rememberSaveable { mutableStateOf(false) }

    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
    val latestByAgent = remember(statusLogs) {
        val map = linkedMapOf<String, AgentStatusLogEntity>()
        statusLogs.forEach { log ->
            if (!map.containsKey(log.agentName)) {
                map[log.agentName] = log
            }
        }
        map.values.toList()
    }
    val filtered = remember(statusLogs, selectedAgent) {
        if (selectedAgent == "ALL") statusLogs else statusLogs.filter { it.agentName == selectedAgent }
    }
    val visible = if (showAll) filtered else filtered.take(8)

    SovereignCard(modifier = modifier.fillMaxWidth().testTag("oma_agent_status_log_card")) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .clickable { sectionExpanded = !sectionExpanded }
                .padding(vertical = 2.dp)
                .testTag("oma_agent_status_log_toggle"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    Icons.Default.Radar,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp)
                )
                Column {
                    Text(
                        "Agent Status Log (${statusLogs.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "${latestByAgent.size} tracked agent(s) · live lifecycle transitions",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (statusLogs.isNotEmpty()) {
                    IconButton(
                        onClick = onClearLogs,
                        modifier = Modifier.size(40.dp).testTag("oma_status_log_clear")
                    ) {
                        Icon(
                            Icons.Default.DeleteSweep,
                            contentDescription = "Clear agent status log",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Icon(
                    if (sectionExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (sectionExpanded) "Collapse status log" else "Expand status log",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Live Agent Current-State Ribbon (always visible even when timeline collapsed)
        if (latestByAgent.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                latestByAgent.forEach { latest ->
                    val statusColor = statusAccentColor(latest.currentStatus)
                    Surface(
                        onClick = {
                            selectedAgent = if (selectedAgent == latest.agentName) "ALL" else latest.agentName
                            sectionExpanded = true
                        },
                        shape = RoundedCornerShape(999.dp),
                        color = if (selectedAgent == latest.agentName) statusColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.background,
                        border = BorderStroke(
                            0.75.dp,
                            if (selectedAgent == latest.agentName) statusColor else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(Modifier.size(7.dp).clip(CircleShape).background(statusColor))
                            Text(
                                "${latest.agentName}: ${latest.currentStatus}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = sectionExpanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (selectedAgent != "ALL") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Filtered: $selectedAgent",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        TextButton(onClick = { selectedAgent = "ALL" }) {
                            Text("Show All Agents", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                if (visible.isEmpty()) {
                    Text(
                        "No agent status transitions recorded yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    visible.forEach { item ->
                        val accent = statusAccentColor(item.currentStatus)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .background(MaterialTheme.colorScheme.background)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 5.dp)
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(accent)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        "${item.agentName} · ${item.previousStatus} → ${item.currentStatus}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (item.activeTask.isNotBlank()) {
                                        Text(
                                            item.activeTask,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (item.detail.isNotBlank()) {
                                        Text(
                                            item.detail,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            Text(
                                timeFmt.format(Date(item.createdAt)),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (filtered.size > 8) {
                        TextButton(
                            onClick = { showAll = !showAll },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text(
                                if (showAll) "Show recent 8" else "Show all ${filtered.size} transitions",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun statusAccentColor(status: String): Color = when (status.uppercase(Locale.US)) {
    "ONLINE", "COMPLETED" -> SovereignEmerald
    "EXECUTING", "THINKING", "SAVING" -> ElectricCyan
    "PAUSED", "IDLE" -> AmberSignal
    "ERROR", "OFFLINE" -> CrimsonLock
    else -> ElectricCyan
}
