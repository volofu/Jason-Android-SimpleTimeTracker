package com.example.util.simpletimetracker.feature_pomodoro.timer.model

data class PomodoroTimerState(
    val maxProgress: Int,
    val progress: Int,
    val timerUpdateMs: Long,
    // 24:59 or 1:24:59
    val time: String,
    val currentCycleHint: String,
    // Not null in pause mode: 0 - white, 1 - red.
    val pauseBackgroundFraction: Float? = null,
)
