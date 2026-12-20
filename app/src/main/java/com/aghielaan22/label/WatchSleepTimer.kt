package com.aghielaan22.label

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

internal enum class WatchSleepChoice(val label: String, val minutes: Int = 0) {
    Off("Off"), Fifteen("15 min", 15), Thirty("30 min", 30), Sixty("60 min", 60), End("End of video")
}

internal class WatchSleepTimer {
    var choice by mutableStateOf(WatchSleepChoice.Off)
        private set
    var deadlineMs by mutableStateOf(0L)
        private set

    fun choose(value: WatchSleepChoice) {
        deadlineMs = if (value.minutes > 0) SystemClock.elapsedRealtime() + value.minutes * 60_000L else 0L
        choice = value
    }

    fun preventsAdvance(nowMs: Long) = watchSleepPreventsAdvance(choice, deadlineMs, nowMs)
}

internal fun watchSleepPreventsAdvance(choice: WatchSleepChoice, deadlineMs: Long, nowMs: Long): Boolean =
    choice == WatchSleepChoice.End || deadlineMs > 0L && deadlineMs <= nowMs

internal fun watchSleepVolume(remainingMs: Long): Float = (remainingMs / 7_000f).coerceIn(0f, 1f)
