package com.example.util.simpletimetracker.feature_notification.pomodoro.breathing

import android.content.Context
import android.content.Intent
import com.example.util.simpletimetracker.core.utils.EVENT_POMODORO_BREATHING
import com.example.util.simpletimetracker.core.utils.EXTRA_POMODORO_BREATHING_DEVICE
import com.example.util.simpletimetracker.domain.pomodoro.interactor.PomodoroBreathingInteractor
import com.example.util.simpletimetracker.domain.pomodoro.model.PomodoroBreathingDevice
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/**
 * Samsung Health has no public way to open a breathing exercise. Here the choice is sent as an event
 * for an automation app (MacroDroid), which gets to the exercise itself.
 * On the phone Samsung Health is also opened right away, which is useful without the automation too.
 */
class PomodoroBreathingInteractorImpl @Inject constructor(
    @ApplicationContext private val context: Context,
) : PomodoroBreathingInteractor {

    override fun start(device: PomodoroBreathingDevice) {
        if (device == PomodoroBreathingDevice.PHONE) openSamsungHealth()
        Intent(EVENT_POMODORO_BREATHING)
            .putExtra(EXTRA_POMODORO_BREATHING_DEVICE, device.dataValue)
            .let(context::sendBroadcast)
    }

    private fun openSamsungHealth() {
        val intent = context.packageManager
            .getLaunchIntentForPackage(SAMSUNG_HEALTH_PACKAGE)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ?: return
        runCatching { context.startActivity(intent) }
    }

    companion object {
        private const val SAMSUNG_HEALTH_PACKAGE = "com.sec.android.app.shealth"
    }
}
