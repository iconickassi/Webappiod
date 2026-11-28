package com.example.engine.analytics

import com.example.data.local.AgentCommandLogEntity
import com.example.data.local.AutonomousOpsRunEntity
import com.example.data.local.WorkspaceTaskEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

enum class PerformanceTimeWindow(val label: String, val durationMs: Long?, val bucketCount: Int) {
    HOURS_24("24H", 24L * 60L * 60L * 1000L, 6),
    DAYS_7("7D", 7L * 24L * 60L * 60L * 1000L, 7),
    ALL_TIME("All", null, 6)
}

data class PerformanceTimeBucket(
    val index: Int,
    val label: String,
    val startMs: Long,
    val endMs: Long,
    val totalActions: Int,
    val successfulActions: Int,
    val advisoryActions: Int,
    val failedOrBlockedActions: Int,
    val tasksCompleted: Int,
    val tasksCumulativeTotal: Int,
    val efficiencyRatePct: Float,
    val taskCompletionRatePct: Float,
    val avgLatencyMs: Long
)

data class AgentEfficiencyBreakdown(
    val agentName: String,
    val totalActions: Int,
    val successfulActions: Int,
    val failedOrBlockedActions: Int,
    val efficiencyPct: Int,
    val avgLatencyMs: Long
)

data class PerformanceActivitySummary(
    val window: PerformanceTimeWindow,
    val buckets: List<PerformanceTimeBucket>,
    val overallEfficiencyPct: Int,
    val overallTaskCompletionPct: Int,
    val completedTasksCount: Int,
    val totalTasksCount: Int,
    val totalActionsCount: Int,
    val successfulActionsCount: Int,
    val failedOrBlockedCount: Int,
    val avgLatencyMs: Long,
    val efficiencyDeltaPct: Int,
    val agentBreakdowns: List<AgentEfficiencyBreakdown>
)

/**
 * Pure Kotlin analytics engine computing time-bucketed agent efficiency, task completion rates,
 * activity volume, latency telemetry, and per-agent breakdowns for the Management Dashboard charts.
 */
object AgentPerformanceAnalytics {

    fun computeSummary(
        commandLogs: List<AgentCommandLogEntity>,
        tasks: List<WorkspaceTaskEntity>,
        opsRuns: List<AutonomousOpsRunEntity> = emptyList(),
        window: PerformanceTimeWindow = PerformanceTimeWindow.HOURS_24,
        nowMs: Long = System.currentTimeMillis()
    ): PerformanceActivitySummary {
        // Unify command logs + autonomous ops runs into normalized action records
        val allActions = buildList {
            commandLogs.forEach { log ->
                add(
                    NormalizedAction(
                        agentName = log.agentName.ifBlank { "OMa" },
                        status = normalizeCommandStatus(log.status),
                        durationMs = log.durationMs.coerceAtLeast(1L),
                        timestampMs = log.createdAt
                    )
                )
            }
            opsRuns.forEach { run ->
                val mappedStatus = when (run.status.uppercase(Locale.US)) {
                    "SUCCEEDED" -> ActionOutcome.SUCCESS
                    "PENDING_APPROVAL", "RUNNING" -> ActionOutcome.ADVISORY
                    else -> ActionOutcome.ERROR
                }
                val dur = if (run.completedAt > run.createdAt) run.completedAt - run.createdAt else 120L
                add(
                    NormalizedAction(
                        agentName = run.assignedAgent.ifBlank { "Autonomous DevOps" },
                        status = mappedStatus,
                        durationMs = dur,
                        timestampMs = if (run.completedAt > 0L) run.completedAt else run.createdAt
                    )
                )
            }
        }

        val windowStartMs = when {
            window.durationMs != null -> nowMs - window.durationMs
            else -> {
                val minAction = allActions.minOfOrNull { it.timestampMs }
                val minTask = tasks.minOfOrNull { it.createdAt }
                val earliest = listOfNotNull(minAction, minTask).minOrNull() ?: (nowMs - 6L * 3600_000L)
                // Ensure at least a 6-minute span so buckets never collapse to 0ms width
                minOf(earliest, nowMs - 6L * 60_000L)
            }
        }

        val bucketCount = window.bucketCount.coerceAtLeast(2)
        val spanMs = (nowMs - windowStartMs).coerceAtLeast(bucketCount * 1000L)
        val bucketWidthMs = spanMs / bucketCount
        val timeFmt = when (window) {
            PerformanceTimeWindow.HOURS_24 -> SimpleDateFormat("HH:mm", Locale.US)
            PerformanceTimeWindow.DAYS_7 -> SimpleDateFormat("EEE", Locale.US)
            PerformanceTimeWindow.ALL_TIME -> {
                if (spanMs > 36L * 3600_000L) SimpleDateFormat("MMM d", Locale.US)
                else SimpleDateFormat("HH:mm", Locale.US)
            }
        }

        val windowActions = allActions.filter { it.timestampMs >= windowStartMs }
        val totalActionsCount = windowActions.size
        val successfulActionsCount = windowActions.count { it.status == ActionOutcome.SUCCESS }
        val advisoryActionsCount = windowActions.count { it.status == ActionOutcome.ADVISORY }
        val failedOrBlockedCount = windowActions.count { it.status == ActionOutcome.ERROR }

        // Efficiency = (Success + 0.65 * Advisory) / Total, or 100% if no errors yet & >0 actions
        val overallEfficiencyPct = computeEfficiencyPercent(
            total = totalActionsCount,
            success = successfulActionsCount,
            advisory = advisoryActionsCount
        )

        val totalTasksCount = tasks.size
        val completedTasksCount = tasks.count { it.status.equals("DONE", ignoreCase = true) }
        val overallTaskCompletionPct = if (totalTasksCount > 0) {
            ((completedTasksCount.toFloat() / totalTasksCount.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
        } else {
            // Fall back to action success completion if no explicit tasks are created yet
            if (totalActionsCount > 0) ((successfulActionsCount.toFloat() / totalActionsCount) * 100f).roundToInt() else 0
        }

        val avgLatencyMs = if (windowActions.isNotEmpty()) {
            windowActions.map { it.durationMs }.average().roundToLong()
        } else 0L

        var lastKnownEfficiency = if (totalActionsCount > 0) overallEfficiencyPct.toFloat() else 0f
        var lastKnownTaskRate = 0f

        val buckets = (0 until bucketCount).map { idx ->
            val bStart = windowStartMs + idx * bucketWidthMs
            val bEnd = if (idx == bucketCount - 1) nowMs + 1L else windowStartMs + (idx + 1) * bucketWidthMs

            val bActions = windowActions.filter { it.timestampMs in bStart until bEnd }
            val bSuccess = bActions.count { it.status == ActionOutcome.SUCCESS }
            val bAdvisory = bActions.count { it.status == ActionOutcome.ADVISORY }
            val bError = bActions.count { it.status == ActionOutcome.ERROR }

            val bEfficiency = if (bActions.isNotEmpty()) {
                val eff = computeEfficiencyPercent(bActions.size, bSuccess, bAdvisory).toFloat()
                lastKnownEfficiency = eff
                eff
            } else {
                // Carry forward prior efficiency smoothly once activity begins, else 0
                if (idx == 0) 0f else lastKnownEfficiency
            }

            // Cumulative task completion rate up through the end of this time bucket
            val tasksUpToBucket = tasks.filter { it.createdAt < bEnd }
            val doneUpToBucket = tasksUpToBucket.count {
                it.status.equals("DONE", ignoreCase = true) && it.updatedAt < bEnd
            }
            val bTaskCompletionPct = if (tasksUpToBucket.isNotEmpty()) {
                val pct = (doneUpToBucket.toFloat() / tasksUpToBucket.size.toFloat()) * 100f
                lastKnownTaskRate = pct
                pct.coerceIn(0f, 100f)
            } else if (tasks.isEmpty() && bActions.isNotEmpty()) {
                val pct = (bSuccess.toFloat() / bActions.size.toFloat()) * 100f
                lastKnownTaskRate = pct
                pct.coerceIn(0f, 100f)
            } else {
                lastKnownTaskRate
            }

            val bLatency = if (bActions.isNotEmpty()) {
                bActions.map { it.durationMs }.average().roundToLong()
            } else 0L

            PerformanceTimeBucket(
                index = idx,
                label = timeFmt.format(Date(if (idx == bucketCount - 1) nowMs else bStart + bucketWidthMs / 2)),
                startMs = bStart,
                endMs = bEnd,
                totalActions = bActions.size,
                successfulActions = bSuccess,
                advisoryActions = bAdvisory,
                failedOrBlockedActions = bError,
                tasksCompleted = doneUpToBucket,
                tasksCumulativeTotal = tasksUpToBucket.size,
                efficiencyRatePct = bEfficiency,
                taskCompletionRatePct = bTaskCompletionPct,
                avgLatencyMs = bLatency
            )
        }

        // Compute efficiency trend delta between second half and first half of active buckets
        val activeBuckets = buckets.filter { it.totalActions > 0 }
        val efficiencyDeltaPct = if (activeBuckets.size >= 2) {
            val mid = activeBuckets.size / 2
            val firstHalfAvg = activeBuckets.take(mid).map { it.efficiencyRatePct }.average()
            val secondHalfAvg = activeBuckets.drop(mid).map { it.efficiencyRatePct }.average()
            (secondHalfAvg - firstHalfAvg).roundToInt()
        } else 0

        val breakdowns = windowActions
            .groupBy { it.agentName }
            .map { (name, items) ->
                val succ = items.count { it.status == ActionOutcome.SUCCESS }
                val adv = items.count { it.status == ActionOutcome.ADVISORY }
                val err = items.count { it.status == ActionOutcome.ERROR }
                AgentEfficiencyBreakdown(
                    agentName = name,
                    totalActions = items.size,
                    successfulActions = succ,
                    failedOrBlockedActions = err,
                    efficiencyPct = computeEfficiencyPercent(items.size, succ, adv),
                    avgLatencyMs = items.map { it.durationMs }.average().roundToLong()
                )
            }
            .sortedByDescending { it.totalActions }

        return PerformanceActivitySummary(
            window = window,
            buckets = buckets,
            overallEfficiencyPct = overallEfficiencyPct,
            overallTaskCompletionPct = overallTaskCompletionPct,
            completedTasksCount = completedTasksCount,
            totalTasksCount = totalTasksCount,
            totalActionsCount = totalActionsCount,
            successfulActionsCount = successfulActionsCount,
            failedOrBlockedCount = failedOrBlockedCount,
            avgLatencyMs = avgLatencyMs,
            efficiencyDeltaPct = efficiencyDeltaPct,
            agentBreakdowns = breakdowns
        )
    }

    private fun computeEfficiencyPercent(total: Int, success: Int, advisory: Int): Int {
        if (total <= 0) return 0
        val weighted = (success.toDouble() + advisory.toDouble() * 0.70) / total.toDouble()
        return (weighted * 100.0).roundToInt().coerceIn(0, 100)
    }

    private fun normalizeCommandStatus(status: String): ActionOutcome =
        when (status.uppercase(Locale.US)) {
            "SUCCESS", "EXECUTED", "COMPLETED" -> ActionOutcome.SUCCESS
            "ADVISORY", "PENDING" -> ActionOutcome.ADVISORY
            else -> ActionOutcome.ERROR
        }

    private fun Double.roundToLong(): Long = kotlin.math.round(this).toLong()

    private enum class ActionOutcome { SUCCESS, ADVISORY, ERROR }

    private data class NormalizedAction(
        val agentName: String,
        val status: ActionOutcome,
        val durationMs: Long,
        val timestampMs: Long
    )
}
