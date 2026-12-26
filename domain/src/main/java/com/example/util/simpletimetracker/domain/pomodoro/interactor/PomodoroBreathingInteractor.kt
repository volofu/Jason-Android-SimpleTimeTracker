package com.example.util.simpletimetracker.domain.pomodoro.interactor

import com.example.util.simpletimetracker.domain.pomodoro.model.PomodoroBreathingDevice

/**
 * Starts a breathing exercise during a pomodoro break.
 */
interface PomodoroBreathingInteractor {

    fun start(device: PomodoroBreathingDevice)
}
