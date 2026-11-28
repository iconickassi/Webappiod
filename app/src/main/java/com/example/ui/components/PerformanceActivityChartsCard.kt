package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AgentCommandLogEntity
import com.example.data.local.AutonomousOpsRunEntity
import com.example.data.local.WorkspaceTaskEntity
import com.example.engine.analytics.AgentEfficiencyBreakdown
import com.example.engine.analytics.AgentPerformanceAnalytics
import com.example.engine.analytics.PerformanceActivitySummary
import com.example.engine.analytics.PerformanceTimeBucket
import com.example.engine.analytics.PerformanceTimeWindow
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.CrimsonLock
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SovereignEmerald
import java.util.Locale
import kotlin.math.roundToInt

private enum class PerformanceChartMode(val label: String, val icon: ImageVector) {
    TREND("Trend", Icons.Default.ShowChart),
    VOLUME("Volume", Icons.Default.BarChart),
    AGENTS("Agents", Icons.Default.Groups)
}

/**
 * Interactive visual performance & activity summary on the Management Dashboard.
 * Built with native 60fps Jetpack Compose Canvas charts showing Agent Efficiency (%)
 * and Task Completion Rate (%) over time, activity volume breakdowns, and per-agent metrics.
 */
@Composable
fun PerformanceActivityChartsCard(
    commandLogs: List<AgentCommandLogEntity>,
    tasks: List<WorkspaceTaskEntity>,
    opsRuns: List<AutonomousOpsRunEntity>,
    modifier: Modifier = Modifier
) {
    var selectedWindowName by rememberSaveable { mutableStateOf(PerformanceTimeWindow.HOURS_24.name) }
    var selectedModeName by rememberSaveable { mutableStateOf(PerformanceChartMode.TREND.name) }

    val selectedWindow = PerformanceTimeWindow.entries.find { it.name == selectedWindowName }
        ?: PerformanceTimeWindow.HOURS_24
    val selectedMode = PerformanceChartMode.entries.find { it.name == selectedModeName }
        ?: PerformanceChartMode.TREND

    val summary = remember(commandLogs, tasks, opsRuns, selectedWindow) {
        AgentPerformanceAnalytics.computeSummary(
            commandLogs = commandLogs,
            tasks = tasks,
            opsRuns = opsRuns,
            window = selectedWindow
        )
    }

    var selectedBucketIndex by remember(selectedWindow, summary.buckets.size) {
        mutableIntStateOf((summary.buckets.lastIndex).coerceAtLeast(0))
    }

    val efficiencyColor = MaterialTheme.colorScheme.primary
    val completionColor = MaterialTheme.colorScheme.secondary
    val surfaceBorder = MaterialTheme.colorScheme.outlineVariant

    SovereignCard(modifier = modifier.fillMaxWidth().testTag("performance_activity_card")) {
        // Header + Window Switcher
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
                Icon(
                    imageVector = Icons.Default.Insights,
                    contentDescription = "Performance and activity summary",
                    tint = efficiencyColor,
                    modifier = Modifier.size(18.dp)
                )
                Column {
                    Text(
                        text = "Performance & Activity",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Agent efficiency & task completion over time",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Time Window Segmented Control (24H / 7D / All)
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(0.75.dp, surfaceBorder.copy(alpha = 0.7f))
            ) {
                Row(
                    modifier = Modifier.padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    PerformanceTimeWindow.entries.forEach { win ->
                        val active = win == selectedWindow
                        Surface(
                            onClick = { selectedWindowName = win.name },
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) efficiencyColor else Color.Transparent,
                            modifier = Modifier.testTag("perf_window_${win.name.lowercase(Locale.US)}")
                        ) {
                            Text(
                                text = win.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Top 3 Compact KPI Metric Pills
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PerfSummaryTile(
                label = "Efficiency",
                value = "${summary.overallEfficiencyPct}%",
                detail = when {
                    summary.efficiencyDeltaPct > 0 -> "+${summary.efficiencyDeltaPct}% trend"
                    summary.efficiencyDeltaPct < 0 -> "${summary.efficiencyDeltaPct}% trend"
                    else -> "${summary.successfulActionsCount}/${summary.totalActionsCount} ok"
                },
                accent = efficiencyColor,
                showPositiveTrend = summary.efficiencyDeltaPct > 0,
                showNegativeTrend = summary.efficiencyDeltaPct < 0,
                modifier = Modifier.weight(1f)
            )
            PerfSummaryTile(
                label = "Tasks Done",
                value = "${summary.overallTaskCompletionPct}%",
                detail = if (summary.totalTasksCount > 0) {
                    "${summary.completedTasksCount}/${summary.totalTasksCount} tasks"
                } else {
                    "${summary.totalActionsCount} ops"
                },
                accent = completionColor,
                modifier = Modifier.weight(1f)
            )
            PerfSummaryTile(
                label = "Avg Latency",
                value = if (summary.avgLatencyMs > 0L) "${summary.avgLatencyMs}ms" else "—",
                detail = if (summary.failedOrBlockedCount > 0) "${summary.failedOrBlockedCount} alert(s)" else "0 errors",
                accent = if (summary.failedOrBlockedCount > 0) AmberSignal else SovereignEmerald,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(12.dp))

        // Chart Mode Selector (Trend | Volume | Agents)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PerformanceChartMode.entries.forEach { mode ->
                val active = mode == selectedMode
                Surface(
                    onClick = { selectedModeName = mode.name },
                    shape = RoundedCornerShape(999.dp),
                    color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.background,
                    border = BorderStroke(
                        0.75.dp,
                        if (active) efficiencyColor.copy(alpha = 0.65f) else surfaceBorder.copy(alpha = 0.7f)
                    ),
                    modifier = Modifier.testTag("perf_mode_${mode.name.lowercase(Locale.US)}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = mode.icon,
                            contentDescription = null,
                            tint = if (active) efficiencyColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Main Interactive Visualization Surface
        AnimatedContent(targetState = selectedMode, label = "perf_chart_mode_anim") { mode ->
            when (mode) {
                PerformanceChartMode.TREND -> {
                    EfficiencyAndTaskTrendChart(
                        summary = summary,
                        selectedBucketIndex = selectedBucketIndex.coerceIn(0, (summary.buckets.lastIndex).coerceAtLeast(0)),
                        onSelectBucket = { selectedBucketIndex = it },
                        efficiencyColor = efficiencyColor,
                        completionColor = completionColor
                    )
                }

                PerformanceChartMode.VOLUME -> {
                    ActivityVolumeBarChart(
                        summary = summary,
                        selectedBucketIndex = selectedBucketIndex.coerceIn(0, (summary.buckets.lastIndex).coerceAtLeast(0)),
                        onSelectBucket = { selectedBucketIndex = it }
                    )
                }

                PerformanceChartMode.AGENTS -> {
                    AgentBreakdownBars(
                        breakdowns = summary.agentBreakdowns,
                        primaryColor = efficiencyColor
                    )
                }
            }
        }
    }
}

@Composable
private fun PerfSummaryTile(
    label: String,
    value: String,
    detail: String,
    accent: Color,
    showPositiveTrend: Boolean = false,
    showNegativeTrend: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(accent))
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
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                if (showPositiveTrend) {
                    Icon(Icons.Default.TrendingUp, contentDescription = null, tint = SovereignEmerald, modifier = Modifier.size(12.dp))
                } else if (showNegativeTrend) {
                    Icon(Icons.Default.TrendingDown, contentDescription = null, tint = CrimsonLock, modifier = Modifier.size(12.dp))
                }
                Text(
                    text = detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        showPositiveTrend -> SovereignEmerald
                        showNegativeTrend -> CrimsonLock
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun EfficiencyAndTaskTrendChart(
    summary: PerformanceActivitySummary,
    selectedBucketIndex: Int,
    onSelectBucket: (Int) -> Unit,
    efficiencyColor: Color,
    completionColor: Color
) {
    val buckets = summary.buckets
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val surfaceBg = MaterialTheme.colorScheme.background
    val selectedBucket = buckets.getOrNull(selectedBucketIndex)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Selected Bucket Inspection Callout Bar
        if (selectedBucket != null) {
            BucketInspectionPill(
                bucket = selectedBucket,
                efficiencyColor = efficiencyColor,
                completionColor = completionColor
            )
        }

        // Interactive Multi-Series Bezier Area + Line Canvas
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = surfaceBg,
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(start = 10.dp, end = 12.dp, top = 12.dp, bottom = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(164.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Y-Axis Scale Labels
                    Column(
                        modifier = Modifier.height(152.dp).padding(end = 6.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.End
                    ) {
                        Text("100%", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("50%", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("0%", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    // Interactive Chart Canvas
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(156.dp)
                            .testTag("perf_trend_canvas")
                            .pointerInput(buckets.size) {
                                detectTapGestures { offset ->
                                    if (buckets.size > 1 && size.width > 0) {
                                        val ratio = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                        val idx = (ratio * (buckets.size - 1)).roundToInt().coerceIn(0, buckets.lastIndex)
                                        onSelectBucket(idx)
                                    }
                                }
                            }
                            .pointerInput(buckets.size) {
                                detectHorizontalDragGestures { change, _ ->
                                    if (buckets.size > 1 && size.width > 0) {
                                        val ratio = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                        val idx = (ratio * (buckets.size - 1)).roundToInt().coerceIn(0, buckets.lastIndex)
                                        onSelectBucket(idx)
                                    }
                                }
                            }
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val padTop = 10.dp.toPx()
                            val padBottom = 10.dp.toPx()
                            val padHorizontal = 8.dp.toPx()
                            val chartWidth = (size.width - padHorizontal * 2).coerceAtLeast(1f)
                            val chartHeight = (size.height - padTop - padBottom).coerceAtLeast(1f)

                            // Horizontal dashed gridlines at 0%, 50%, 100%
                            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                            listOf(0f, 0.5f, 1f).forEach { frac ->
                                val y = padTop + chartHeight * frac
                                drawLine(
                                    color = gridColor,
                                    start = Offset(padHorizontal, y),
                                    end = Offset(padHorizontal + chartWidth, y),
                                    strokeWidth = 1.dp.toPx(),
                                    pathEffect = if (frac == 1f) null else dashEffect
                                )
                            }

                            if (buckets.size < 2) return@Canvas
                            val stepX = chartWidth / (buckets.size - 1).toFloat()

                            fun pointsFor(selector: (PerformanceTimeBucket) -> Float): List<Offset> =
                                buckets.mapIndexed { idx, b ->
                                    val x = padHorizontal + idx * stepX
                                    val pct = selector(b).coerceIn(0f, 100f) / 100f
                                    val y = padTop + chartHeight * (1f - pct)
                                    Offset(x, y)
                                }

                            val effPoints = pointsFor { it.efficiencyRatePct }
                            val taskPoints = pointsFor { it.taskCompletionRatePct }

                            fun buildSmoothPath(pts: List<Offset>): Path {
                                val p = Path()
                                if (pts.isEmpty()) return p
                                p.moveTo(pts.first().x, pts.first().y)
                                for (i in 0 until pts.lastIndex) {
                                    val cur = pts[i]
                                    val next = pts[i + 1]
                                    val ctrlX = (cur.x + next.x) / 2f
                                    p.cubicTo(ctrlX, cur.y, ctrlX, next.y, next.x, next.y)
                                }
                                return p
                            }

                            val baselineY = padTop + chartHeight

                            // Series 2 (Task Completion Rate) subtle translucent area + dashed/solid curve
                            val taskLine = buildSmoothPath(taskPoints)
                            val taskArea = Path().apply {
                                addPath(taskLine)
                                lineTo(taskPoints.last().x, baselineY)
                                lineTo(taskPoints.first().x, baselineY)
                                close()
                            }
                            drawPath(
                                path = taskArea,
                                brush = Brush.verticalGradient(
                                    colors = listOf(completionColor.copy(alpha = 0.16f), Color.Transparent),
                                    startY = padTop,
                                    endY = baselineY
                                )
                            )
                            drawPath(
                                path = taskLine,
                                color = completionColor,
                                style = Stroke(
                                    width = 2.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )

                            // Series 1 (Agent Efficiency) rich area gradient + primary line
                            val effLine = buildSmoothPath(effPoints)
                            val effArea = Path().apply {
                                addPath(effLine)
                                lineTo(effPoints.last().x, baselineY)
                                lineTo(effPoints.first().x, baselineY)
                                close()
                            }
                            drawPath(
                                path = effArea,
                                brush = Brush.verticalGradient(
                                    colors = listOf(efficiencyColor.copy(alpha = 0.24f), Color.Transparent),
                                    startY = padTop,
                                    endY = baselineY
                                )
                            )
                            drawPath(
                                path = effLine,
                                color = efficiencyColor,
                                style = Stroke(
                                    width = 2.5.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )

                            // Interactive Vertical Crosshair & Highlighted Nodes
                            val selIdx = selectedBucketIndex.coerceIn(0, buckets.lastIndex)
                            val selX = effPoints[selIdx].x
                            drawLine(
                                color = efficiencyColor.copy(alpha = 0.4f),
                                start = Offset(selX, padTop),
                                end = Offset(selX, baselineY),
                                strokeWidth = 1.25.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                            )

                            // Draw subtle nodes for all buckets & crisp rings for active bucket
                            effPoints.forEachIndexed { idx, pt ->
                                val isSel = idx == selIdx
                                if (isSel) {
                                    drawCircle(color = efficiencyColor.copy(alpha = 0.22f), radius = 8.dp.toPx(), center = pt)
                                    drawCircle(color = surfaceBg, radius = 4.5.dp.toPx(), center = pt)
                                    drawCircle(color = efficiencyColor, radius = 3.dp.toPx(), center = pt)
                                } else if (buckets[idx].totalActions > 0) {
                                    drawCircle(color = efficiencyColor, radius = 2.5.dp.toPx(), center = pt)
                                }
                            }
                            taskPoints.forEachIndexed { idx, pt ->
                                val isSel = idx == selIdx
                                if (isSel) {
                                    drawCircle(color = completionColor.copy(alpha = 0.22f), radius = 7.dp.toPx(), center = pt)
                                    drawCircle(color = surfaceBg, radius = 4.dp.toPx(), center = pt)
                                    drawCircle(color = completionColor, radius = 2.5.dp.toPx(), center = pt)
                                } else if (buckets[idx].tasksCumulativeTotal > 0 || buckets[idx].totalActions > 0) {
                                    drawCircle(color = completionColor, radius = 2.dp.toPx(), center = pt)
                                }
                            }
                        }
                    }
                }

                // X-Axis Time Labels
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 34.dp, top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    buckets.forEachIndexed { idx, b ->
                        val active = idx == selectedBucketIndex
                        Text(
                            text = b.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            color = if (active) efficiencyColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Clean Legend Row + Interaction Hint
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                ChartLegendItem("Agent Efficiency", efficiencyColor)
                ChartLegendItem("Task Completion", completionColor)
            }
            Text(
                text = "Tap or scrub chart",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ActivityVolumeBarChart(
    summary: PerformanceActivitySummary,
    selectedBucketIndex: Int,
    onSelectBucket: (Int) -> Unit
) {
    val buckets = summary.buckets
    val maxTotal = (buckets.maxOfOrNull { it.totalActions } ?: 1).coerceAtLeast(1)
    val selectedBucket = buckets.getOrNull(selectedBucketIndex)
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    val highlightBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (selectedBucket != null) {
            BucketInspectionPill(
                bucket = selectedBucket,
                efficiencyColor = SovereignEmerald,
                completionColor = ElectricCyan
            )
        }

        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(152.dp)
                        .testTag("perf_volume_canvas")
                        .pointerInput(buckets.size) {
                            detectTapGestures { offset ->
                                if (buckets.isNotEmpty() && size.width > 0) {
                                    val idx = ((offset.x / size.width.toFloat()) * buckets.size)
                                        .toInt()
                                        .coerceIn(0, buckets.lastIndex)
                                    onSelectBucket(idx)
                                }
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val padTop = 8.dp.toPx()
                        val padBottom = 6.dp.toPx()
                        val chartH = (size.height - padTop - padBottom).coerceAtLeast(1f)
                        val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                        listOf(0f, 0.5f, 1f).forEach { frac ->
                            val y = padTop + chartH * frac
                            drawLine(
                                color = gridColor,
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = if (frac == 1f) null else dash
                            )
                        }

                        if (buckets.isEmpty()) return@Canvas
                        val slotW = size.width / buckets.size.toFloat()
                        val barW = (slotW * 0.44f).coerceIn(12.dp.toPx(), 34.dp.toPx())
                        val corner = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        val baseY = padTop + chartH

                        buckets.forEachIndexed { idx, b ->
                            val centerX = slotW * idx + slotW / 2f
                            if (idx == selectedBucketIndex) {
                                drawRoundRect(
                                    color = highlightBg,
                                    topLeft = Offset(slotW * idx + 2.dp.toPx(), padTop),
                                    size = Size(slotW - 4.dp.toPx(), chartH),
                                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                                )
                            }

                            if (b.totalActions <= 0) {
                                drawRoundRect(
                                    color = gridColor,
                                    topLeft = Offset(centerX - barW / 2f, baseY - 3.dp.toPx()),
                                    size = Size(barW, 3.dp.toPx()),
                                    cornerRadius = corner
                                )
                            } else {
                                val totalH = ((b.totalActions.toFloat() / maxTotal.toFloat()) * chartH).coerceAtLeast(8.dp.toPx())
                                var currentBottom = baseY

                                // Bottom segment: Success (Emerald)
                                if (b.successfulActions > 0) {
                                    val h = totalH * (b.successfulActions.toFloat() / b.totalActions.toFloat())
                                    drawRoundRect(
                                        color = SovereignEmerald,
                                        topLeft = Offset(centerX - barW / 2f, currentBottom - h),
                                        size = Size(barW, h),
                                        cornerRadius = corner
                                    )
                                    currentBottom -= h
                                }
                                // Middle segment: Advisory (Cyan)
                                if (b.advisoryActions > 0) {
                                    val h = (totalH * (b.advisoryActions.toFloat() / b.totalActions.toFloat())).coerceAtLeast(4.dp.toPx())
                                    drawRoundRect(
                                        color = ElectricCyan,
                                        topLeft = Offset(centerX - barW / 2f, currentBottom - h),
                                        size = Size(barW, h),
                                        cornerRadius = corner
                                    )
                                    currentBottom -= h
                                }
                                // Top segment: Failed / Blocked (Crimson)
                                if (b.failedOrBlockedActions > 0) {
                                    val h = (totalH * (b.failedOrBlockedActions.toFloat() / b.totalActions.toFloat())).coerceAtLeast(4.dp.toPx())
                                    drawRoundRect(
                                        color = CrimsonLock,
                                        topLeft = Offset(centerX - barW / 2f, currentBottom - h),
                                        size = Size(barW, h),
                                        cornerRadius = corner
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    buckets.forEachIndexed { idx, b ->
                        val active = idx == selectedBucketIndex
                        Text(
                            text = b.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            ChartLegendItem("Success", SovereignEmerald)
            ChartLegendItem("Advisory", ElectricCyan)
            ChartLegendItem("Blocked / Error", CrimsonLock)
        }
    }
}

@Composable
private fun AgentBreakdownBars(
    breakdowns: List<AgentEfficiencyBreakdown>,
    primaryColor: Color
) {
    if (breakdowns.isEmpty()) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "No agent execution telemetry recorded in this window yet. Issue a command to OMa or Primary Operator to populate per-agent efficiency metrics.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(14.dp)
            )
        }
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        breakdowns.take(6).forEach { agent ->
            val targetProgress = (agent.efficiencyPct / 100f).coerceIn(0f, 1f)
            val animProgress by animateFloatAsState(
                targetValue = targetProgress,
                animationSpec = tween(durationMillis = 450),
                label = "agent_eff_bar"
            )
            val barColor = when {
                agent.efficiencyPct >= 85 -> SovereignEmerald
                agent.efficiencyPct >= 60 -> primaryColor
                else -> AmberSignal
            }

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = agent.agentName,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${agent.efficiencyPct}% · ${agent.totalActions} ops · ${agent.avgLatencyMs}ms",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = barColor
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(animProgress)
                                .height(7.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(barColor)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BucketInspectionPill(
    bucket: PerformanceTimeBucket,
    efficiencyColor: Color,
    completionColor: Color
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = bucket.label,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Eff ${bucket.efficiencyRatePct.roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    fontWeight = FontWeight.SemiBold,
                    color = efficiencyColor
                )
                Text(
                    text = "Tasks ${bucket.taskCompletionRatePct.roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    fontWeight = FontWeight.SemiBold,
                    color = completionColor
                )
                Text(
                    text = "${bucket.totalActions} ops",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ChartLegendItem(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
