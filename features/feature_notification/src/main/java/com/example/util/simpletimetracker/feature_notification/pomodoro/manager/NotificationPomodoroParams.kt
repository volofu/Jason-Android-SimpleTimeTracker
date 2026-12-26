package com.example.util.simpletimetracker.feature_notification.pomodoro.manager

import com.example.util.simpletimetracker.domain.pomodoro.model.PomodoroBreathingDevice
import com.example.util.simpletimetracker.domain.pomodoro.model.PomodoroCycleType

data class NotificationPomodoroParams(
    val title: String,
    val subtitle: String,
    val cycleType: PomodoroCycleType,
    val isDarkTheme: Boolean,
    // Buttons that start a breathing exercise.
    val breathingActions: List<BreathingAction>,
) {

    data class BreathingAction(
        val title: String,
        val device: PomodoroBreathingDevice,
    )
}
