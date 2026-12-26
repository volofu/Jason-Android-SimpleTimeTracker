package com.example.util.simpletimetracker.data_local.file

import com.example.util.simpletimetracker.domain.category.model.Category
import com.example.util.simpletimetracker.domain.daysOfWeek.model.DayOfWeek
import com.example.util.simpletimetracker.domain.pomodoro.model.PomodoroCycleLogEntry
import com.example.util.simpletimetracker.domain.pomodoro.model.PomodoroCycleSettings
import com.example.util.simpletimetracker.domain.pomodoro.model.PomodoroCycleType
import com.example.util.simpletimetracker.domain.pomodoro.model.PomodoroWorkSchedule
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * Data for the analysis of the time log that is not in the records themselves:
 * what counts as work, what is a break and the history of pomodoro cycles.
 * Extra rows start with "#" and are ignored by the csv import.
 */
class CsvAnalysisMapper @Inject constructor() {

    data class WorkDefinition(
        val categoryIds: Set<Long>,
        val typeIds: Set<Long>,
    ) {
        val isDefined: Boolean get() = categoryIds.isNotEmpty() || typeIds.isNotEmpty()
    }

    /**
     * Extra columns of a record row: work (1/0), work group, pomodoro break (1/0).
     * If work is not defined, all activities count as work, like on the pomodoro screen.
     */
    fun mapRecordColumns(
        typeId: Long,
        typeCategories: List<Category>,
        work: WorkDefinition,
        breakCategoryId: Long,
    ): List<String> {
        val isBreak = breakCategoryId != 0L && typeCategories.any { it.id == breakCategoryId }
        val workCategories = typeCategories.filter { it.id in work.categoryIds }
        val (isWork, group) = when {
            !work.isDefined -> true to ""
            workCategories.isNotEmpty() -> true to workCategories.joinToString(separator = "; ") { it.name }
            typeId in work.typeIds -> true to OTHER_WORK
            else -> false to ""
        }
        return listOf(isWork.toFlag(), group, isBreak.toFlag())
    }

    fun mapSections(
        cycles: List<PomodoroCycleLogEntry>,
        settings: PomodoroCycleSettings,
        schedule: PomodoroWorkSchedule,
        workCategoryNames: List<String>,
        workActivityNames: List<String>,
        formatDateTime: (Long) -> String,
    ): List<List<String>> {
        val result = mutableListOf<List<String>>()

        result.add(emptyList())
        result.add(listOf(MARKER_SETTINGS, "setting", "value"))
        result.add(listOf(MARKER_SETTINGS, "focus seconds", seconds(settings.focusTimeMs)))
        result.add(listOf(MARKER_SETTINGS, "break seconds", seconds(settings.breakTimeMs)))
        result.add(listOf(MARKER_SETTINGS, "long break seconds", seconds(settings.longBreakTimeMs)))
        result.add(listOf(MARKER_SETTINGS, "periods until long break", settings.periodsUntilLongBreak.toString()))

        result.add(emptyList())
        result.add(listOf(MARKER_WORK_HOURS, "day", "start", "end"))
        WORK_HOURS_DAYS.forEach { day ->
            val window = schedule.get(day)
            result.add(listOf(
                MARKER_WORK_HOURS,
                day.name.lowercase(),
                formatMinute(window.startMinute),
                formatMinute(window.endMinute),
            ))
        }

        result.add(emptyList())
        result.add(listOf(MARKER_WORK_DEFINITION, "kind", "name"))
        workCategoryNames.forEach { result.add(listOf(MARKER_WORK_DEFINITION, "category", it)) }
        workActivityNames.forEach { result.add(listOf(MARKER_WORK_DEFINITION, "activity", it)) }

        result.add(emptyList())
        result.add(listOf(MARKER_CYCLE, "cycle", "actual seconds", "planned seconds", "completed", "time ended"))
        cycles.sortedBy { it.endMs }.forEach {
            result.add(listOf(
                MARKER_CYCLE,
                when (it.type) {
                    PomodoroCycleType.Focus -> "focus"
                    PomodoroCycleType.Break -> "break"
                    PomodoroCycleType.LongBreak -> "long break"
                },
                seconds(it.actualMs),
                seconds(it.plannedMs),
                it.isCompleted.toFlag(),
                formatDateTime(it.endMs),
            ))
        }

        return result
    }

    private fun seconds(ms: Long): String = TimeUnit.MILLISECONDS.toSeconds(ms).toString()

    private fun Boolean.toFlag(): String = if (this) "1" else "0"

    private fun formatMinute(minuteOfDay: Int): String {
        return "${(minuteOfDay / 60).toString().padStart(2, '0')}:${(minuteOfDay % 60).toString().padStart(2, '0')}"
    }

    companion object {
        const val OTHER_WORK = "Other work"
        const val MARKER_SETTINGS = "#pomodoro settings"
        const val MARKER_WORK_HOURS = "#work hours"
        const val MARKER_WORK_DEFINITION = "#work definition"
        const val MARKER_CYCLE = "#pomodoro cycles"

        // Monday first.
        private val WORK_HOURS_DAYS = listOf(
            DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY,
            DayOfWeek.FRIDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY,
        )
    }
}
