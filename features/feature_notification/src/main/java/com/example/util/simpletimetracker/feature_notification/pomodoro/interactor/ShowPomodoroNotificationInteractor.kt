package com.example.util.simpletimetracker.feature_notification.pomodoro.interactor

import com.example.util.simpletimetracker.core.repo.ResourceRepo
import com.example.util.simpletimetracker.domain.pomodoro.interactor.GetPomodoroSettingsInteractor
import com.example.util.simpletimetracker.domain.pomodoro.model.PomodoroBreathingDevice
import com.example.util.simpletimetracker.domain.pomodoro.model.PomodoroCycleType
import com.example.util.simpletimetracker.domain.prefs.interactor.PrefsInteractor
import com.example.util.simpletimetracker.feature_notification.R
import com.example.util.simpletimetracker.feature_notification.pomodoro.manager.NotificationPomodoroManager
import com.example.util.simpletimetracker.feature_notification.pomodoro.manager.NotificationPomodoroParams
import com.example.util.simpletimetracker.feature_notification.pomodoro.mapper.NotificationPomodoroMapper
import javax.inject.Inject

class ShowPomodoroNotificationInteractor @Inject constructor(
    private val resourceRepo: ResourceRepo,
    private val manager: NotificationPomodoroManager,
    private val prefsInteractor: PrefsInteractor,
    private val mapper: NotificationPomodoroMapper,
    private val getPomodoroSettingsInteractor: GetPomodoroSettingsInteractor,
) {

    suspend fun show(
        cycleTypeExtra: Long?,
    ) {
        manager.hide()
        val cycleType = mapper.mapCycleType(cycleTypeExtra)
        NotificationPomodoroParams(
            title = resourceRepo.getString(R.string.running_records_pomodoro),
            subtitle = mapper.mapSubtitle(
                cycleType = cycleType,
                settings = getPomodoroSettingsInteractor.execute(),
            ),
            cycleType = cycleType,
            isDarkTheme = prefsInteractor.getDarkMode(),
            breathingActions = getBreathingActions(cycleType),
        ).let(manager::show)
    }

    private suspend fun getBreathingActions(
        cycleType: PomodoroCycleType,
    ): List<NotificationPomodoroParams.BreathingAction> {
        if (cycleType is PomodoroCycleType.Focus) return emptyList()
        if (!prefsInteractor.getPomodoroBreathingEnabled()) return emptyList()
        return listOf(
            NotificationPomodoroParams.BreathingAction(
                title = resourceRepo.getString(R.string.pomodoro_breathing_notification_phone),
                device = PomodoroBreathingDevice.PHONE,
            ),
            NotificationPomodoroParams.BreathingAction(
                title = resourceRepo.getString(R.string.pomodoro_breathing_notification_watch),
                device = PomodoroBreathingDevice.WATCH,
            ),
        )
    }
}
