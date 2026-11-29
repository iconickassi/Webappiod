package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.telemetry.ResourceImpactLevel
import com.example.engine.telemetry.ResourceMetricSample
import com.example.engine.telemetry.SystemResourceSnapshot
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.CrimsonLock
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SovereignEmerald
import java.util.Locale

/**
 * Real-time System Resource Monitor widget for the Management Dashboard.
 * Displays live Samsung/Android CPU overhead, device & app RAM (including native .gguf heap),
 * and battery/thermal impact of running autonomous agents.
 */
@Composable
fun SystemResourceMonitorCard(
    snapshot: SystemResourceSnapshot,
    activeAutonomousTasks: Int,
    isPaused: Boolean,
    onTogglePause: () -> Unit,
    modifier: Modifier = Modifier
) {
    val impactColor = when (snapshot.impactLevel) {
        ResourceImpactLevel.LOW -> SovereignEmerald
        ResourceImpactLevel.MODERATE -> ElectricCyan
        ResourceImpactLevel.ELEVATED -> AmberSignal
        ResourceImpactLevel.HIGH -> CrimsonLock
    }

    SovereignCard(modifier = modifier.fillMaxWidth().testTag("system_resource_monitor_card")) {
        // Header row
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
                        text = "System Resource Monitor",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    StatusBeaconPill(
                        label = if (isPaused) "PAUSED" else snapshot.impactLevel.label,
                        accentColor = if (isPaused) MaterialTheme.colorScheme.outline else impactColor
                    )
                }
                Text(
                    text = if (activeAutonomousTasks > 0) {
                        "$activeAutonomousTasks active agent worker(s) · live CPU, RAM & battery impact"
                    } else {
                        "Agents idle · tracking real-time device & process overhead"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onTogglePause,
                modifier = Modifier.size(48.dp).testTag("resource_monitor_pause_toggle")
            ) {
                Icon(
                    imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                    contentDescription = if (isPaused) "Resume live resource telemetry" else "Pause live resource telemetry",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // 3 Live Telemetry Tiles: CPU, RAM, Battery Impact
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // CPU Tile
            ResourceMetricTile(
                icon = Icons.Default.Speed,
                title = "CPU",
                primaryValue = "${String.format(Locale.US, "%.1f", snapshot.cpuUsagePercent)}%",
                secondaryLine = "App ${String.format(Locale.US, "%.1f", snapshot.appProcessCpuPercent)}% · ${snapshot.cpuCores}c",
                progress = (snapshot.cpuUsagePercent / 100f).coerceIn(0f, 1f),
                accent = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f).testTag("resource_cpu_tile")
            )

            // RAM Tile
            ResourceMetricTile(
                icon = Icons.Default.Memory,
                title = "RAM",
                primaryValue = "${String.format(Locale.US, "%.0f", snapshot.deviceRamPercent)}%",
                secondaryLine = "App ${String.format(Locale.US, "%.0f", snapshot.totalAppMemoryMb)}MB",
                progress = (snapshot.deviceRamPercent / 100f).coerceIn(0f, 1f),
                accent = if (snapshot.isLowMemory) CrimsonLock else MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f).testTag("resource_ram_tile")
            )

            // Battery Impact Tile
            val batteryTint = when {
                snapshot.batteryPercent <= 15 && !snapshot.isCharging -> CrimsonLock
                snapshot.batteryTempCelsius >= 40f -> AmberSignal
                snapshot.isCharging -> SovereignEmerald
                else -> impactColor
            }
            val batteryDetail = buildString {
                if (snapshot.batteryTempCelsius > 0f) {
                    append("${String.format(Locale.US, "%.1f", snapshot.batteryTempCelsius)}°C")
                }
                if (snapshot.batteryCurrentMa != null && snapshot.batteryCurrentMa > 0f) {
                    if (isNotEmpty()) append(" · ")
                    append("${String.format(Locale.US, "%.0f", snapshot.batteryCurrentMa)}mA")
                } else if (isEmpty()) {
                    append(if (snapshot.isCharging) "Charging" else "On Battery")
                }
            }
            ResourceMetricTile(
                icon = if (snapshot.isCharging) Icons.Default.BatteryChargingFull else Icons.Default.BatteryStd,
                title = "Battery",
                primaryValue = "${snapshot.batteryPercent}%",
                secondaryLine = batteryDetail,
                progress = (snapshot.batteryPercent / 100f).coerceIn(0f, 1f),
                accent = batteryTint,
                modifier = Modifier.weight(1f).testTag("resource_battery_tile")
            )
        }

        Spacer(Modifier.height(12.dp))

        // Live Rolling Sparkline Canvas (CPU + RAM curves)
        ResourceLiveSparkline(
            samples = snapshot.history,
            cpuColor = MaterialTheme.colorScheme.primary,
            ramColor = MaterialTheme.colorScheme.secondary,
            gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
        )

        Spacer(Modifier.height(10.dp))

        // Detailed Footprint Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SparklineLegendDot("CPU", MaterialTheme.colorScheme.primary)
                SparklineLegendDot("RAM", MaterialTheme.colorScheme.secondary)
            }
            Text(
                text = "JVM ${String.format(Locale.US, "%.0f", snapshot.appJvmHeapUsedMb)}MB · Native ${String.format(Locale.US, "%.0f", snapshot.appNativeHeapMb)}MB · Device ${snapshot.deviceRamUsedMb}/${snapshot.deviceRamTotalMb}MB",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = JetBrainsMonoFontFamily,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ResourceMetricTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    primaryValue: String,
    secondaryLine: String,
    progress: Float,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = primaryValue,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(999.dp)),
                color = accent,
                trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            )
            Text(
                text = secondaryLine,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ResourceLiveSparkline(
    samples: List<ResourceMetricSample>,
    cpuColor: Color,
    ramColor: Color,
    gridColor: Color
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(74.dp)
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            // Subtle 25/50/75% horizontal guide lines
            listOf(0.25f, 0.5f, 0.75f).forEach { ratio ->
                val y = size.height * ratio
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            if (samples.isEmpty()) return@Canvas

            val count = samples.size
            val stepX = if (count <= 1) size.width else size.width / (count - 1).toFloat()

            // RAM curve
            val ramPath = Path()
            samples.forEachIndexed { idx, s ->
                val x = if (count == 1) size.width else idx * stepX
                val y = size.height * (1f - (s.ramPercent / 100f).coerceIn(0f, 1f))
                if (idx == 0) ramPath.moveTo(x, y) else ramPath.lineTo(x, y)
            }
            if (count > 1) {
                drawPath(
                    path = ramPath,
                    color = ramColor.copy(alpha = 0.85f),
                    style = Stroke(width = 1.75.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            // CPU curve + soft fill gradient
            val cpuPath = Path()
            val fillPath = Path()
            samples.forEachIndexed { idx, s ->
                val x = if (count == 1) size.width else idx * stepX
                val y = size.height * (1f - (s.cpuPercent / 100f).coerceIn(0f, 1f))
                if (idx == 0) {
                    cpuPath.moveTo(x, y)
                    fillPath.moveTo(x, size.height)
                    fillPath.lineTo(x, y)
                } else {
                    cpuPath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            if (count > 1) {
                fillPath.lineTo((count - 1) * stepX, size.height)
                fillPath.close()
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(listOf(cpuColor.copy(alpha = 0.24f), Color.Transparent))
                )
                drawPath(
                    path = cpuPath,
                    color = cpuColor,
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            // Highlight latest live dots
            val last = samples.last()
            val lastX = if (count == 1) size.width * 0.5f else size.width
            val lastCpuY = size.height * (1f - (last.cpuPercent / 100f).coerceIn(0f, 1f))
            val lastRamY = size.height * (1f - (last.ramPercent / 100f).coerceIn(0f, 1f))
            drawCircle(color = ramColor, radius = 3.dp.toPx(), center = Offset(lastX, lastRamY))
            drawCircle(color = cpuColor, radius = 3.5.dp.toPx(), center = Offset(lastX, lastCpuY))
        }
    }
}

@Composable
private fun SparklineLegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(color))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
