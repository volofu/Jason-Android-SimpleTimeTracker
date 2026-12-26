package com.example.util.simpletimetracker.domain.pomodoro.model

enum class PomodoroBreathingDevice(
    // Part of the external event, automations depend on it.
    val dataValue: String,
) {
    PHONE("phone"),
    WATCH("watch"),
}
