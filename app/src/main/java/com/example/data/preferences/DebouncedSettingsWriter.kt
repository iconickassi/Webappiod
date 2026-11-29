package com.example.data.preferences

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Coalesces rapid preference mutations (such as 60fps HSV color-picker drags or quick font/slider tweaks)
 * into a single debounced write to local DataStore to reduce battery wakeups and flash storage I/O.
 */
class DebouncedSettingsWriter<T : Any>(
    private val scope: CoroutineScope,
    private val onFlush: suspend (T) -> Unit
) {
    private var pendingJob: Job? = null
    private var pendingValue: T? = null

    private val _isPending = MutableStateFlow(false)
    val isPending: StateFlow<Boolean> = _isPending.asStateFlow()

    private val _scheduledCount = MutableStateFlow(0)
    val scheduledCount: StateFlow<Int> = _scheduledCount.asStateFlow()

    private val _flushedCount = MutableStateFlow(0)
    val flushedCount: StateFlow<Int> = _flushedCount.asStateFlow()

    fun schedule(value: T, debounceMs: Long) {
        val safeDelayMs = debounceMs.coerceIn(100L, 10_000L)
        pendingJob?.cancel()
        pendingValue = value
        _scheduledCount.value += 1
        _isPending.value = true
        pendingJob = scope.launch {
            try {
                delay(safeDelayMs)
                val toPersist = pendingValue ?: return@launch
                pendingValue = null
                onFlush(toPersist)
                _flushedCount.value += 1
                if (pendingValue == null) {
                    _isPending.value = false
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                if (pendingValue == null) {
                    _isPending.value = false
                }
            }
        }
    }

    suspend fun flushNow() {
        pendingJob?.cancel()
        pendingJob = null
        val toPersist = pendingValue
        pendingValue = null
        _isPending.value = false
        if (toPersist != null) {
            onFlush(toPersist)
            _flushedCount.value += 1
        }
    }

    fun cancel() {
        pendingJob?.cancel()
        pendingJob = null
        pendingValue = null
        _isPending.value = false
    }
}
