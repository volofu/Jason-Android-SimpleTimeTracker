package com.example.util.simpletimetracker.domain.prefs.repo

import com.example.util.simpletimetracker.domain.widget.model.GridWidgetData
import com.example.util.simpletimetracker.domain.widget.model.StatisticsWidgetData
import com.example.util.simpletimetracker.domain.widget.model.QuickSettingsWidgetType

interface PrefsRepo {

    var recordTypesFilteredOnList: Set<String>
    var categoriesFilteredOnList: Set<String>
    var tagsFilteredOnList: Set<String>
    var listFilterType: Int

    var recordTypesFilteredOnChart: Set<String>
    var categoriesFilteredOnChart: Set<String>
    var tagsFilteredOnChart: Set<String>
    var chartFilterType: Int

    var cardOrder: Int
    val hasCardOrder: Boolean
    var categoryOrder: Int
    var tagOrder: Int

    var cardOrderManual: Set<String>
    var categoryOrderManual: Set<String>
    var tagOrderManual: Set<String>
    var shortcutOrderManual: Set<String>

    var statisticsRange: Int
    var statisticsRangeCustomStart: Long
    var statisticsRangeCustomEnd: Long
    var statisticsRangeLastDays: Int

    var statisticsDetailRange: Int
    var statisticsDetailRangeCustomStart: Long
    var statisticsDetailRangeCustomEnd: Long
    var statisticsDetailRangeLastDays: Int

    var statisticsDetailTagValueSettings: Set<String>

    var fileExportRange: Int
    var fileExportRangeCustomStart: Long
    var fileExportRangeCustomEnd: Long
    var fileExportRangeLastDays: Int

    var csvExportDateTimeFormat: Int

    var csvExportCustomFileName: String
    var icsExportCustomFileName: String

    var keepStatisticsRange: Boolean

    var retroactiveTrackingMode: Boolean

    var retroactiveMultitaskingHintWasHidden: Boolean

    var firstDayOfWeek: Int

    var startOfDayShift: Long // in milliseconds

    var showUntrackedInRecords: Boolean

    var showUntrackedInStatistics: Boolean

    var showRecordsCalendar: Boolean

    var reverseOrderInCalendar: Boolean

    var daysInCalendar: Int

    var showActivityFilters: Boolean

    var isActivityFiltersCollapsed: Boolean

    var allowMultipleActivityFilters: Boolean

    var showCategoriesAsPredefinedFilters: Boolean

    var selectedPredefinedFilters: Set<String>

    var enableRepeatButton: Boolean

    var enableSearchOnMain: Boolean

    var enablePomodoroMode: Boolean

    var pomodoroModeStartedTimestamp: Long // in milliseconds, 0 - disabled

    var pomodoroModePausedTimestamp: Long // in milliseconds, 0 - disabled

    var pomodoroFocusTime: Long // in seconds, 0 - disabled

    var pomodoroBreakTime: Long // in seconds, 0 - disabled

    var pomodoroLongBreakTime: Long // in seconds, 0 - disabled

    var pomodoroPeriodsUntilLongBreak: Long // 0 - disabled

    var pomodoroShowMoreControls: Boolean

    // Working hours per day of week, used for pomodoro statistics.
    // Format: "startMin-endMin" for every day, Sunday first, joined by ",". Empty - default.
    var pomodoroWorkSchedule: String

    // Activities and categories (their activities) that count as work in pomodoro statistics.
    var pomodoroWorkActivities: Set<String>

    var pomodoroWorkCategories: Set<String>

    // Pie chart in pomodoro statistics: show a slice for work hours that were not used.
    var pomodoroPieIncludeUnutilized: Boolean

    // Show count-up timer screen for activities without pomodoro during work hours.
    var pomodoroCountUpDuringWorkHours: Boolean

    // Finished pomodoro cycles, see PomodoroCycleLogMapper.
    var pomodoroCycleLog: String

    // Time in the current pomodoro (without pauses) up to which the cycles are in the log.
    var pomodoroLoggedVirtualTime: Long // in milliseconds

    // Activity category with activities that are real breaks.
    var pomodoroBreakCategoryId: Long // 0 - not created yet

    // Start of the current pomodoro entry. Unlike started timestamp it is not shifted by pauses.
    var pomodoroEntryStartedTimestamp: Long // in milliseconds, 0 - disabled

    // Total time of pauses in the current pomodoro entry, not including current one.
    var pomodoroPauseTotal: Long // in milliseconds

    // Activity that was paused and should be resumed on play.
    var pomodoroResumeTypeId: Long // 0 - none

    var pomodoroResumeComment: String

    // Format: "tagId:numericValue" joined by ",", value can be empty.
    var pomodoroResumeTags: String

    // Pomodoro is the main screen and time without an activity is counted as a delay.
    var deskModeEnabled: Boolean

    // When the delay before the next pomodoro started, 0 - no delay to account for.
    var deskModeDelayStarted: Long

    // Activity to start when desk mode is turned off, 0 - none.
    var deskModeOffTypeId: Long

    // If the activity above (or none) was already chosen.
    var deskModeOffTypeChosen: Boolean

    // Empty - no task.
    var pomodoroResumeTaskId: String

    // Activity for tasks that are longer than one pomodoro, 0 - not chosen.
    var taskLongTypeId: Long

    // Same for the tasks that fit into one pomodoro.
    var taskShortTypeId: Long

    // Task to start when it is known what the delay was spent on, empty - none.
    var taskPendingId: String

    // When it was requested.
    var taskPendingTimestampMs: Long

    // Offer a breathing exercise when a pomodoro break starts.
    var pomodoroBreathingEnabled: Boolean

    var showGoalsSeparately: Boolean

    var hideFinishedGoals: Boolean

    var allowMultitasking: Boolean

    var showNotifications: Boolean

    var showNotificationsControls: Boolean

    var showNotificationEvenWithNoTimers: Boolean

    var inactivityReminderDuration: Long // in seconds

    var inactivityReminderRecurrent: Boolean

    var inactivityReminderDaysOfWeek: String

    var inactivityReminderDoNotDisturbStart: Long // in milliseconds

    var inactivityReminderDoNotDisturbEnd: Long // in milliseconds

    var activityReminderDuration: Long // in seconds

    var activityReminderRecurrent: Boolean

    var activityReminderDaysOfWeek: String

    var activityReminderDoNotDisturbStart: Long // in milliseconds

    var activityReminderDoNotDisturbEnd: Long // in milliseconds

    var ignoreShortRecordsDuration: Long // in seconds

    var ignoreShortUntrackedDuration: Long // in seconds

    var untrackedDaysOfWeek: String

    var untrackedRangeEnabled: Boolean

    var untrackedRangeStart: Long // in milliseconds

    var untrackedRangeEnd: Long // in milliseconds

    var darkMode: Int

    var numberOfCards: Int

    var useMilitaryTimeFormat: Boolean

    var useMonthDayTimeFormat: Boolean

    var calendarType: String

    var durationFormat: Int

    var showSeconds: Boolean

    var keepScreenOn: Boolean

    var startTimerByLongClick: Boolean

    var showRecordTagSelection: Boolean

    var recordTagSelectionCloseAfterOne: Boolean

    var recordTagSelectionExcludeActivities: Set<String>

    var closeAfterOneTagExcludeActivities: Set<String>

    var showCommentInput: Boolean

    var commentInputExcludeActivities: Set<String>

    var autostartPomodoroActivities: Set<String>

    var automatedTrackingSendEvents: Boolean

    var automatedTrackingReceiveQueries: Boolean

    var automaticBackupUri: String

    var automaticBackupError: Boolean

    var automaticBackupLastSaveTime: Long

    var automaticBackupTriggerTime: Long

    var automaticBackupInterval: Long

    var automaticExportUri: String

    var automaticExportError: Boolean

    var automaticExportLastSaveTime: Long

    var automaticExportTriggerTime: Long

    var automaticExportInterval: Long

    var repeatButtonType: Int

    var widgetBackgroundTransparencyPercent: Long

    var alwaysShowWidgetActivityColors: Boolean

    var defaultTypesHidden: Boolean

    var isNavBarAtTheBottom: Boolean

    var isCategoriesSearchEnabled: Boolean
    var isCategoriesRelationsEnabled: Boolean

    var isArchiveSearchEnabled: Boolean

    var isTagSearchEnabled: Boolean

    var isShowAllTagsEnabled: Boolean

    var hiddenCommentFilters: Set<String>

    var durationSuggestionsWasPrepopulated: Boolean

    var typeAdditionalFieldsShown: Boolean

    var categoryAdditionalFieldsShown: Boolean

    var tagAdditionalFieldsShown: Boolean

    var statisticsDetailStreakType: Int

    var hiddenContainerOptions: Set<String>

    fun setWidget(widgetId: Int, recordType: Long)

    fun getWidget(widgetId: Int): Long

    fun removeWidget(widgetId: Int)

    fun setStatisticsWidget(widgetId: Int, data: StatisticsWidgetData)

    fun getStatisticsWidget(widgetId: Int): StatisticsWidgetData

    fun getStatisticsWidgetLastDays(widgetId: Int): Int

    fun removeStatisticsWidget(widgetId: Int)

    fun setQuickSettingsWidget(widgetId: Int, data: QuickSettingsWidgetType)

    fun getQuickSettingsWidget(widgetId: Int): QuickSettingsWidgetType

    fun removeQuickSettingsWidget(widgetId: Int)

    fun setGridWidget(widgetId: Int, page: Int)

    fun getGridWidget(widgetId: Int): Int

    fun setGridWidgetData(widgetId: Int, data: GridWidgetData)

    fun getGridWidgetData(widgetId: Int): GridWidgetData

    fun removeGridWidget(widgetId: Int)

    fun clear()
    fun clearDefaultTypesHidden()
    fun clearRetroactiveMultitaskingHidden()
    fun clearPomodoroSettingsClick()
    fun clearDurationSuggestionsPrepopulated()

    fun hasValueSaved(key: String): Boolean
}