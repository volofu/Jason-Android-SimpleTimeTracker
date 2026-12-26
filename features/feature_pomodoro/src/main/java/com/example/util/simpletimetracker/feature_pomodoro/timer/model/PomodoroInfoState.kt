package com.example.util.simpletimetracker.feature_pomodoro.timer.model

import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes

data class PomodoroInfoState(
    val isDeskMode: Boolean,
    val activityName: String,
    val comment: String,
    val isCommentPlaceholder: Boolean,
    // Empty - not visible.
    val task: String,
    val pausedActivity: String,
    val pausedComment: String,
    val entryTimes: String,
    val editButtonVisible: Boolean,
    // Empty - not visible. Activities to start with one tap.
    val quickPicks: List<QuickPick>,
    val stats: Stats,
) {

    data class QuickPick(
        val typeId: Long,
        val name: String,
        @ColorInt val color: Int,
    )

    data class Stats(
        val today: Summary,
        val week: Summary,
        val rows: List<Row>,
        // Shown only when statistics are expanded.
        val expandedRows: List<Row>,
        val includeUnutilized: Boolean,
    )

    /**
     * How much of the work hours was worked.
     */
    data class Summary(
        val percent: String,
        val times: String,
        val segments: List<Segment>,
        val status: Status,
    )

    data class Segment(
        // 0..1
        val fraction: Float,
        @ColorInt val color: Int,
    )

    data class Row(
        val name: String,
        // Color is explained by the name, same color is used in the summary.
        @ColorInt val color: Int? = null,
        @DrawableRes val iconResId: Int? = null,
        val today: Cell,
        val week: Cell,
    )

    data class Cell(
        val text: String,
        // 0..1, length of the bar.
        val fraction: Float,
        @ColorInt val barColor: Int,
        // Null - not a performance measure.
        val status: Status?,
    )

    data class Status(
        val text: String,
        @DrawableRes val iconResId: Int,
        @ColorInt val color: Int,
    )
}
