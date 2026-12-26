package com.example.util.simpletimetracker.feature_notification.pomodoro.breathing

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import com.example.util.simpletimetracker.domain.pomodoro.interactor.PomodoroBreathingInteractor
import com.example.util.simpletimetracker.domain.pomodoro.model.PomodoroBreathingDevice
import com.example.util.simpletimetracker.feature_notification.pomodoro.manager.NotificationPomodoroManager
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Invisible, handles notification buttons. A receiver is not enough because
 * it can't open other apps from a notification since Android 12.
 */
@AndroidEntryPoint
class PomodoroBreathingActivity : ComponentActivity() {

    @Inject
    lateinit var pomodoroBreathingInteractor: PomodoroBreathingInteractor

    @Inject
    lateinit var notificationPomodoroManager: NotificationPomodoroManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PomodoroBreathingDevice.entries
            .firstOrNull { it.dataValue == intent?.getStringExtra(EXTRA_DEVICE) }
            ?.let(pomodoroBreathingInteractor::start)
        notificationPomodoroManager.hide()
        finish()
    }

    companion object {
        private const val EXTRA_DEVICE = "extra_device"

        fun getIntent(context: Context, device: PomodoroBreathingDevice): Intent {
            return Intent(context, PomodoroBreathingActivity::class.java)
                .putExtra(EXTRA_DEVICE, device.dataValue)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        }
    }
}
