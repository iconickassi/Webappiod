package com.example.engine.telemetry

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Debug
import android.os.Process
import android.os.SystemClock
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

enum class ResourceImpactLevel(val label: String) {
    LOW("LOW IMPACT"),
    MODERATE("MODERATE"),
    ELEVATED("ELEVATED"),
    HIGH("HIGH LOAD")
}

data class ResourceMetricSample(
    val timestampMs: Long,
    val cpuPercent: Float,
    val ramPercent: Float,
    val batteryTempC: Float,
    val appMemoryMb: Float
)

data class SystemResourceSnapshot(
    val timestampMs: Long = System.currentTimeMillis(),
    val cpuUsagePercent: Float = 0f,
    val appProcessCpuPercent: Float = 0f,
    val cpuCores: Int = Runtime.getRuntime().availableProcessors().coerceAtLeast(1),
    val deviceRamUsedMb: Long = 0L,
    val deviceRamTotalMb: Long = 0L,
    val deviceRamPercent: Float = 0f,
    val appJvmHeapUsedMb: Float = 0f,
    val appJvmHeapMaxMb: Float = 0f,
    val appNativeHeapMb: Float = 0f,
    val isLowMemory: Boolean = false,
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val batteryTempCelsius: Float = 0f,
    val batteryVoltageMv: Int = 0,
    val batteryCurrentMa: Float? = null,
    val impactLevel: ResourceImpactLevel = ResourceImpactLevel.LOW,
    val history: List<ResourceMetricSample> = emptyList()
) {
    val totalAppMemoryMb: Float get() = appJvmHeapUsedMb + appNativeHeapMb
}

/**
 * Real-time Android system resource monitor measuring live CPU overhead, device & app RAM
 * (including native heap used by local .gguf models), and battery/thermal draw using standard
 * Android APIs with zero dangerous permissions.
 */
class SystemResourceMonitor(private val context: Context) {

    private var lastWallTimeMs: Long = SystemClock.elapsedRealtime()
    private var lastAppCpuTimeMs: Long = Process.getElapsedCpuTime()
    private var lastProcStatTotal: Long = -1L
    private var lastProcStatIdle: Long = -1L
    private val rollingHistory = ArrayDeque<ResourceMetricSample>(MAX_HISTORY_POINTS + 1)

    fun observe(intervalMs: Long = 2000L, activeAgentsProvider: () -> Int = { 0 }): Flow<SystemResourceSnapshot> = flow {
        // Emit an immediate baseline sample, then poll smoothly while collected.
        while (currentCoroutineContext().isActive) {
            emit(sampleNow(activeAgentsCount = activeAgentsProvider()))
            delay(intervalMs.coerceAtLeast(1000L))
        }
    }

    fun sampleNow(activeAgentsCount: Int = 0): SystemResourceSnapshot {
        val nowMs = System.currentTimeMillis()
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)

        // 1. Live Process CPU % + optional /proc/stat device CPU %
        val nowWall = SystemClock.elapsedRealtime()
        val nowAppCpu = Process.getElapsedCpuTime()
        val wallDelta = (nowWall - lastWallTimeMs).coerceAtLeast(1L)
        val appCpuDelta = (nowAppCpu - lastAppCpuTimeMs).coerceAtLeast(0L)
        val appCpuPct = ((appCpuDelta.toFloat() / (wallDelta.toFloat() * cores)) * 100f).coerceIn(0f, 100f)
        lastWallTimeMs = nowWall
        lastAppCpuTimeMs = nowAppCpu

        val systemCpuPct = readProcStatCpuPercent() ?: appCpuPct

        // 2. Real Device RAM + App JVM Heap + Native Heap (.gguf / C++ buffers)
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memInfo)

        val totalRamMb = (memInfo.totalMem / BYTES_PER_MB).coerceAtLeast(1L)
        val availRamMb = (memInfo.availMem / BYTES_PER_MB).coerceIn(0L, totalRamMb)
        val usedRamMb = (totalRamMb - availRamMb).coerceAtLeast(0L)
        val ramPercent = if (memInfo.totalMem > 0L) {
            ((usedRamMb.toFloat() / totalRamMb.toFloat()) * 100f).coerceIn(0f, 100f)
        } else 0f

        val rt = Runtime.getRuntime()
        val jvmUsedMb = ((rt.totalMemory() - rt.freeMemory()).toFloat() / BYTES_PER_MB).coerceAtLeast(0f)
        val jvmMaxMb = (rt.maxMemory().toFloat() / BYTES_PER_MB).coerceAtLeast(1f)
        val nativeUsedMb = (Debug.getNativeHeapAllocatedSize().toFloat() / BYTES_PER_MB).coerceAtLeast(0f)

        // 3. Live Battery Level, Charging State, Thermal °C, Voltage & Live Current Draw (mA)
        val batteryIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()

        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) ((level * 100f) / scale).roundToInt().coerceIn(0, 100) else 100
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val tempC = (tempTenths / 10f).coerceIn(0f, 85f)
        val voltageMv = (batteryIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0).coerceAtLeast(0)

        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val currentUa = runCatching {
            batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        }.getOrNull()
        val currentMa = if (currentUa != null && currentUa != Int.MIN_VALUE && currentUa != 0) {
            // Samsung devices report microamps (sometimes milliamps on older kernels)
            val absVal = abs(currentUa).toFloat()
            if (absVal > 10_000f) absVal / 1000f else absVal
        } else null

        val impact = classifyImpact(
            cpuPercent = systemCpuPct,
            appCpuPercent = appCpuPct,
            deviceRamPercent = ramPercent,
            appMemoryMb = jvmUsedMb + nativeUsedMb,
            batteryTempC = tempC,
            isLowMemory = memInfo.lowMemory,
            activeAgentsCount = activeAgentsCount
        )

        val point = ResourceMetricSample(
            timestampMs = nowMs,
            cpuPercent = systemCpuPct,
            ramPercent = ramPercent,
            batteryTempC = tempC,
            appMemoryMb = jvmUsedMb + nativeUsedMb
        )
        rollingHistory.addLast(point)
        while (rollingHistory.size > MAX_HISTORY_POINTS) {
            rollingHistory.removeFirst()
        }

        return SystemResourceSnapshot(
            timestampMs = nowMs,
            cpuUsagePercent = systemCpuPct,
            appProcessCpuPercent = appCpuPct,
            cpuCores = cores,
            deviceRamUsedMb = usedRamMb,
            deviceRamTotalMb = totalRamMb,
            deviceRamPercent = ramPercent,
            appJvmHeapUsedMb = jvmUsedMb,
            appJvmHeapMaxMb = jvmMaxMb,
            appNativeHeapMb = nativeUsedMb,
            isLowMemory = memInfo.lowMemory,
            batteryPercent = batteryPct,
            isCharging = isCharging,
            batteryTempCelsius = tempC,
            batteryVoltageMv = voltageMv,
            batteryCurrentMa = currentMa,
            impactLevel = impact,
            history = rollingHistory.toList()
        )
    }

    private fun readProcStatCpuPercent(): Float? {
        return runCatching {
            val file = File("/proc/stat")
            if (!file.canRead()) return null
            val firstLine = file.bufferedReader().use { it.readLine() } ?: return null
            if (!firstLine.startsWith("cpu ")) return null
            val parts = firstLine.trim().split(Regex("\\s+")).drop(1).mapNotNull { it.toLongOrNull() }
            if (parts.size < 4) return null
            val idle = parts[3] + (parts.getOrNull(4) ?: 0L)
            val total = parts.sum()
            val prevTotal = lastProcStatTotal
            val prevIdle = lastProcStatIdle
            lastProcStatTotal = total
            lastProcStatIdle = idle
            if (prevTotal < 0L || total <= prevTotal) return null
            val deltaTotal = (total - prevTotal).coerceAtLeast(1L)
            val deltaIdle = (idle - prevIdle).coerceAtLeast(0L)
            (((deltaTotal - deltaIdle).toFloat() / deltaTotal.toFloat()) * 100f).coerceIn(0f, 100f)
        }.getOrNull()
    }

    companion object {
        private const val BYTES_PER_MB = 1024L * 1024L
        private const val MAX_HISTORY_POINTS = 24

        fun classifyImpact(
            cpuPercent: Float,
            appCpuPercent: Float,
            deviceRamPercent: Float,
            appMemoryMb: Float,
            batteryTempC: Float,
            isLowMemory: Boolean,
            activeAgentsCount: Int
        ): ResourceImpactLevel {
            var score = 0
            if (cpuPercent >= 75f || appCpuPercent >= 45f) score += 3
            else if (cpuPercent >= 45f || appCpuPercent >= 20f) score += 2
            else if (cpuPercent >= 20f || appCpuPercent >= 8f) score += 1

            if (isLowMemory || deviceRamPercent >= 88f || appMemoryMb >= 512f) score += 3
            else if (deviceRamPercent >= 72f || appMemoryMb >= 256f) score += 2
            else if (deviceRamPercent >= 55f) score += 1

            if (batteryTempC >= 42f) score += 2
            else if (batteryTempC >= 38f) score += 1

            if (activeAgentsCount >= 2) score += 1

            return when {
                score >= 6 -> ResourceImpactLevel.HIGH
                score >= 4 -> ResourceImpactLevel.ELEVATED
                score >= 2 -> ResourceImpactLevel.MODERATE
                else -> ResourceImpactLevel.LOW
            }
        }
    }
}
