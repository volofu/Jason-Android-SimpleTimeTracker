package com.example.util.simpletimetracker.feature_pomodoro.timer.mapper

import com.example.util.simpletimetracker.core.repo.ResourceRepo
import com.example.util.simpletimetracker.domain.pomodoro.model.PomodoroCycleSettings
import com.example.util.simpletimetracker.feature_pomodoro.R
import com.example.util.simpletimetracker.feature_pomodoro.timer.model.PomodoroInfo
import com.example.util.simpletimetracker.feature_pomodoro.timer.model.PomodoroInfoState
import com.example.util.simpletimetracker.feature_pomodoro.timer.model.PomodoroStats
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * Colors of groups only tell them apart, colors of statuses only tell how good the result is.
 */
class PomodoroStatsViewDataMapper @Inject constructor(
    private val resourceRepo: ResourceRepo,
) {

    fun map(info: PomodoroInfo): PomodoroInfoState.Stats {
        val palette = if (info.isDarkTheme) GROUP_COLORS_DARK else GROUP_COLORS_LIGHT
        return PomodoroInfoState.Stats(
            today = mapSummary(
                info = info,
                workedMs = info.workTotalTodayMs,
                windowMs = info.dayWindowMs,
                groupsMs = info.workGroups.map { it.todayMs },
                palette = palette,
            ),
            week = mapSummary(
                info = info,
                workedMs = info.workTotalWeekMs,
                windowMs = info.weekWindowMs,
                groupsMs = info.workGroups.map { it.weekMs },
                palette = palette,
            ),
            rows = listOf(
                mapPomodoroRow(info),
                mapBreakRow(info.stats),
            ) + mapWorkRows(info, palette),
            expandedRows = mapPomodoroByActivityRows(info.stats) + mapBreakDetailsRows(info.stats),
            includeUnutilized = info.includeUnutilized,
        )
    }

    private fun mapSummary(
        info: PomodoroInfo,
        workedMs: Long,
        windowMs: Long,
        groupsMs: List<Long>,
        palette: List<Int>,
    ): PomodoroInfoState.Summary {
        val ratio = if (windowMs > 0L) workedMs.coerceAtLeast(0L).toDouble() / windowMs else null

        // Groups can overlap (an activity is in several categories),
        // so segments are based on their sum to always fit in the circle.
        val sum = groupsMs.sumOf { it.coerceAtLeast(0L) }
        val base = if (info.includeUnutilized) maxOf(windowMs, sum) else sum
        val segments = if (base > 0L) {
            groupsMs.mapIndexed { index, value ->
                PomodoroInfoState.Segment(
                    fraction = (value.coerceAtLeast(0L).toDouble() / base).toFloat(),
                    color = getGroupColor(palette, index),
                )
            }
        } else {
            emptyList()
        }

        return PomodoroInfoState.Summary(
            percent = ratio?.let { "${Math.round(it * 100)}%" } ?: "-",
            times = if (windowMs > 0L) {
                resourceRepo.getString(R.string.pomodoro_info_work_hours, formatHm(workedMs), formatHm(windowMs))
            } else {
                resourceRepo.getString(R.string.pomodoro_info_worked, formatHm(workedMs))
            },
            segments = segments,
            // Several first minutes say nothing about the day.
            status = mapStatus(ratio.takeIf { windowMs >= MIN_WINDOW_MS }),
        )
    }

    // Completed out of those that could have been completed in the work hours that have passed.
    private fun mapPomodoroRow(info: PomodoroInfo): PomodoroInfoState.Row {
        fun map(period: PomodoroStats.Period, windowMs: Long): PomodoroInfoState.Cell {
            val possible = getPossiblePomodoros(info.settings, windowMs)
            return mapPerformanceCell(
                text = if (possible > 0) {
                    formatOf(period.completedCount.toString(), possible.toString())
                } else {
                    period.completedCount.toString()
                },
                ratio = if (possible > 0) period.completedCount.toDouble() / possible else null,
            )
        }
        return PomodoroInfoState.Row(
            name = resourceRepo.getString(R.string.pomodoro_info_pomodoros),
            iconResId = R.drawable.pomodoro,
            today = map(info.stats.today, info.dayWindowMs),
            week = map(info.stats.week, info.weekWindowMs),
        )
    }

    private fun getPossiblePomodoros(
        settings: PomodoroCycleSettings,
        windowMs: Long,
    ): Long {
        val periods = settings.periodsUntilLongBreak
        val averageBreakMs = if (periods > 0L) {
            (settings.breakTimeMs * (periods - 1) + settings.longBreakTimeMs) / periods
        } else {
            settings.breakTimeMs
        }
        val cycleMs = settings.focusTimeMs + averageBreakMs
        return if (cycleMs > 0L) windowMs / cycleMs else 0L
    }

    // How much of the break time that pomodoro gave was spent on a break.
    private fun mapBreakRow(stats: PomodoroStats): PomodoroInfoState.Row {
        fun map(period: PomodoroStats.Period): PomodoroInfoState.Cell {
            if (period.plannedBreakMs <= 0L) return mapPerformanceCell(text = "-", ratio = null)
            return mapPerformanceCell(
                text = formatOf(formatHm(period.takenBreakMs), formatHm(period.plannedBreakMs)),
                ratio = period.takenBreakMs.toDouble() / period.plannedBreakMs,
            )
        }
        return PomodoroInfoState.Row(
            name = resourceRepo.getString(R.string.pomodoro_info_breaks_taken),
            iconResId = R.drawable.pomodoro_break_cup,
            today = map(stats.today),
            week = map(stats.week),
        )
    }

    private fun mapWorkRows(
        info: PomodoroInfo,
        palette: List<Int>,
    ): List<PomodoroInfoState.Row> {
        fun map(valueMs: Long, windowMs: Long, color: Int) = PomodoroInfoState.Cell(
            text = formatHm(valueMs),
            fraction = getFraction(valueMs, windowMs),
            barColor = color,
            status = null,
        )

        val groups = info.workGroups.mapIndexed { index, group ->
            val color = getGroupColor(palette, index)
            PomodoroInfoState.Row(
                name = group.name ?: resourceRepo.getString(R.string.pomodoro_info_all_activities),
                color = color,
                today = map(group.todayMs, info.dayWindowMs, color),
                week = map(group.weekMs, info.weekWindowMs, color),
            )
        }
        val activity = info.activity?.let {
            PomodoroInfoState.Row(
                name = it.name.ifEmpty { resourceRepo.getString(R.string.pomodoro_info_no_activity) },
                today = map(info.typeTodayMs, info.dayWindowMs, NEUTRAL_COLOR),
                week = map(info.typeWeekMs, info.weekWindowMs, NEUTRAL_COLOR),
            )
        }
        return groups + listOfNotNull(activity)
    }

    // Bars are relative to the activity with the most pomodoros.
    private fun mapPomodoroByActivityRows(stats: PomodoroStats): List<PomodoroInfoState.Row> {
        val today = stats.today.completedByActivity.associate { it.name to it.count }
        val week = stats.week.completedByActivity.associate { it.name to it.count }

        fun map(count: Int, max: Int) = PomodoroInfoState.Cell(
            text = count.toString(),
            fraction = getFraction(count.toLong(), max.toLong()),
            barColor = NEUTRAL_COLOR,
            status = null,
        )

        return (today.keys + week.keys)
            .sortedByDescending { week[it] ?: 0 }
            .map { name ->
                PomodoroInfoState.Row(
                    name = name.ifEmpty { resourceRepo.getString(R.string.pomodoro_info_no_activity) },
                    iconResId = R.drawable.pomodoro,
                    today = map(today[name] ?: 0, today.values.maxOrNull() ?: 0),
                    week = map(week[name] ?: 0, week.values.maxOrNull() ?: 0),
                )
            }
    }

    private fun mapBreakDetailsRows(stats: PomodoroStats): List<PomodoroInfoState.Row> {
        fun mapRow(nameResId: Int, value: (PomodoroStats.Period) -> Long): PomodoroInfoState.Row {
            fun map(period: PomodoroStats.Period) = PomodoroInfoState.Cell(
                text = formatHm(value(period)),
                fraction = getFraction(value(period), period.plannedBreakMs),
                barColor = NEUTRAL_COLOR,
                status = null,
            )
            return PomodoroInfoState.Row(
                name = resourceRepo.getString(nameResId),
                iconResId = R.drawable.pomodoro_break_cup,
                today = map(stats.today),
                week = map(stats.week),
            )
        }
        return listOf(
            mapRow(R.string.pomodoro_info_short_breaks, PomodoroStats.Period::shortBreakMs),
            mapRow(R.string.pomodoro_info_long_breaks, PomodoroStats.Period::longBreakMs),
            mapRow(R.string.pomodoro_info_break_skipped, PomodoroStats.Period::skippedBreakMs),
        )
    }

    private fun mapPerformanceCell(
        text: String,
        ratio: Double?,
    ): PomodoroInfoState.Cell {
        val status = ratio?.let(::mapStatus)
        return PomodoroInfoState.Cell(
            text = text,
            fraction = ratio?.coerceIn(0.0, 1.0)?.toFloat() ?: 0f,
            barColor = status?.color ?: NEUTRAL_COLOR,
            status = status,
        )
    }

    private fun mapStatus(ratio: Double?): PomodoroInfoState.Status {
        val (text, icon, color) = when {
            ratio == null -> Triple(
                R.string.pomodoro_status_none, R.drawable.ic_remove_circle_outline_24px, NEUTRAL_COLOR,
            )
            ratio >= GOOD_RATIO -> Triple(
                R.string.pomodoro_status_good, R.drawable.ic_check_circle_24px, GOOD_COLOR,
            )
            ratio >= WARNING_RATIO -> Triple(
                R.string.pomodoro_status_warning, R.drawable.ic_report_problem_24px, WARNING_COLOR,
            )
            else -> Triple(
                R.string.pomodoro_status_critical, R.drawable.ic_error_24px, CRITICAL_COLOR,
            )
        }
        return PomodoroInfoState.Status(
            text = resourceRepo.getString(text),
            iconResId = icon,
            color = color,
        )
    }

    private fun getFraction(value: Long, total: Long): Float {
        if (total <= 0L) return 0f
        return (value.toDouble() / total).coerceIn(0.0, 1.0).toFloat()
    }

    private fun formatOf(value: String, total: String): String {
        return resourceRepo.getString(R.string.pomodoro_info_of, value, total)
    }

    private fun getGroupColor(palette: List<Int>, index: Int): Int {
        return palette.getOrElse(index) { NEUTRAL_COLOR }
    }

    // 1:25
    private fun formatHm(durationMs: Long): String {
        val totalMinutes = TimeUnit.MILLISECONDS.toMinutes(durationMs.coerceAtLeast(0L))
        return "${totalMinutes / 60}:${(totalMinutes % 60).toString().padStart(2, '0')}"
    }

    companion object {
        private const val GOOD_RATIO = 0.75
        private const val WARNING_RATIO = 0.5
        private val MIN_WINDOW_MS = TimeUnit.MINUTES.toMillis(15)

        private const val NEUTRAL_COLOR = 0xFF8A8F98.toInt()
        private const val GOOD_COLOR = 0xFF0AAC23.toInt()
        private const val WARNING_COLOR = 0xFFFBB315.toInt()
        private const val CRITICAL_COLOR = 0xFFDC3C3D.toInt()

        // Order matters: colors that are next to each other differ for color blind people too.
        private val GROUP_COLORS_LIGHT = listOf(
            0xFF257DE0, 0xFFF47230, 0xFF00B894, 0xFFF2A600, 0xFFEE7FAC, 0xFF008A17, 0xFF6A4CE2, 0xFFEC4647,
        ).map { it.toInt() }
        private val GROUP_COLORS_DARK = listOf(
            0xFF338CED, 0xFFE76624, 0xFF00A888, 0xFFD28E05, 0xFFE24D8B, 0xFF0AAC23, 0xFF9887EF, 0xFFEB6263,
        ).map { it.toInt() }
    }
}
