package com.example.dynamicisland.core

import android.content.Context
import android.os.SystemClock
import com.example.dynamicisland.data.Cfg
import com.example.dynamicisland.util.Haptics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

enum class TimerKind { STOPWATCH, FOCUS, BREAK }
enum class TimerStatus { IDLE, RUNNING, PAUSED, DONE }

data class TimerState(
    val kind: TimerKind = TimerKind.FOCUS,
    val status: TimerStatus = TimerStatus.IDLE,
    val baseMs: Long = 0,
    val startedAt: Long = 0,
    val totalMs: Long = 25 * 60_000L,
)

/** Pomodoro + Stopwatch. بيشتغل جوه العملية فمش بيتأثر بقفل التطبيق. */
object TimerEngine {
    val state = MutableStateFlow(TimerState())

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private var app: Context? = null

    fun init(ctx: Context) {
        app = ctx.applicationContext
    }

    fun elapsedAt(s: TimerState, now: Long): Long =
        if (s.status == TimerStatus.RUNNING) s.baseMs + (now - s.startedAt) else s.baseMs

    fun select(kind: TimerKind, totalMs: Long) {
        job?.cancel()
        state.value = TimerState(kind, TimerStatus.IDLE, 0, 0, totalMs)
    }

    fun start() {
        val s = state.value
        if (s.status == TimerStatus.RUNNING) return
        val base = if (s.status == TimerStatus.DONE) 0L else s.baseMs
        state.value = s.copy(status = TimerStatus.RUNNING, baseMs = base, startedAt = SystemClock.elapsedRealtime())
        job?.cancel()
        if (s.kind != TimerKind.STOPWATCH) {
            val left = (s.totalMs - base).coerceAtLeast(0)
            job = scope.launch {
                delay(left)
                finish()
            }
        }
    }

    fun pause() {
        val s = state.value
        if (s.status != TimerStatus.RUNNING) return
        job?.cancel()
        state.value = s.copy(
            status = TimerStatus.PAUSED,
            baseMs = elapsedAt(s, SystemClock.elapsedRealtime())
        )
    }

    fun reset() {
        job?.cancel()
        state.value = state.value.copy(status = TimerStatus.IDLE, baseMs = 0, startedAt = 0)
    }

    private fun finish() {
        val s = state.value
        state.value = s.copy(status = TimerStatus.DONE, baseMs = s.totalMs)
        app?.let { Haptics.pulse(it, longArrayOf(0, 400, 200, 400, 200, 400)) }
        job = scope.launch {
            delay(20_000)
            nextPhase()
        }
    }

    fun dismissDone() {
        if (state.value.status == TimerStatus.DONE) {
            job?.cancel()
            nextPhase()
        }
    }

    private fun nextPhase() {
        val s = state.value
        val c = Cfg.value
        val next = if (s.kind == TimerKind.FOCUS) TimerKind.BREAK else TimerKind.FOCUS
        val min = if (next == TimerKind.FOCUS) c.focusMin else c.breakMin
        select(next, min * 60_000L)
    }
}
