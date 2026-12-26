package com.example.util.simpletimetracker.feature_pomodoro.timer.view

import android.animation.ValueAnimator
import android.content.res.ColorStateList
import android.graphics.Color
import android.widget.TextView
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import androidx.core.graphics.ColorUtils
import androidx.core.view.children
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.fragment.app.viewModels
import com.example.util.simpletimetracker.core.base.BaseFragment
import com.example.util.simpletimetracker.core.utils.InsetConfiguration
import com.example.util.simpletimetracker.domain.record.model.RecordBase
import com.example.util.simpletimetracker.feature_dialogs.api.StandardDialogListener
import com.example.util.simpletimetracker.feature_dialogs.api.TypesSelectionDialogListener
import com.example.util.simpletimetracker.feature_pomodoro.timer.model.PomodoroButtonState
import com.example.util.simpletimetracker.feature_pomodoro.databinding.PomodoroStatsCellBinding
import com.example.util.simpletimetracker.feature_pomodoro.databinding.PomodoroStatsRowBinding
import com.example.util.simpletimetracker.feature_pomodoro.databinding.PomodoroStatsSummaryBinding
import com.example.util.simpletimetracker.feature_pomodoro.timer.model.PomodoroInfoState
import com.example.util.simpletimetracker.feature_pomodoro.timer.model.PomodoroTimerState
import com.example.util.simpletimetracker.feature_pomodoro.timer.viewModel.PomodoroViewModel
import com.example.util.simpletimetracker.feature_pomodoro.R
import com.example.util.simpletimetracker.feature_pomodoro.tasks.TaskSelectionDialogFragment
import com.example.util.simpletimetracker.feature_views.extension.getThemedAttr
import com.example.util.simpletimetracker.feature_views.extension.setOnClick
import com.example.util.simpletimetracker.feature_views.extension.visible
import com.google.android.material.chip.Chip
import dagger.hilt.android.AndroidEntryPoint
import java.util.WeakHashMap
import com.example.util.simpletimetracker.feature_pomodoro.databinding.PomodoroFragmentBinding as Binding

@AndroidEntryPoint
class PomodoroFragment :
    BaseFragment<Binding>(),
    TypesSelectionDialogListener,
    StandardDialogListener {

    override val inflater: (LayoutInflater, ViewGroup?, Boolean) -> Binding =
        Binding::inflate

    override var insetConfiguration: InsetConfiguration =
        InsetConfiguration.ApplyToView { binding.root }

    private val viewModel: PomodoroViewModel by viewModels()

    private var timerUpdateAnimator: ValueAnimator? = null

    // Text colors are changed on pause background, so default ones are remembered to restore.
    // Views can be recreated, so they are not held strongly.
    private val defaultTextColors = WeakHashMap<TextView, ColorStateList>()
    private var pauseBackgroundApplied: Boolean = false

    // What is shown now.
    private var quickPicks: List<PomodoroInfoState.QuickPick>? = null
    private var stats: Pair<PomodoroInfoState.Stats, Boolean>? = null

    override fun initUi() {
        // View was recreated.
        quickPicks = null
        stats = null
        pauseBackgroundApplied = false

        childFragmentManager.setFragmentResultListener(
            TaskSelectionDialogFragment.RESULT_KEY,
            viewLifecycleOwner,
        ) { _, result ->
            result.getString(TaskSelectionDialogFragment.RESULT_TASK_ID)?.let(viewModel::onTaskSelected)
        }
    }

    override fun initUx() = with(binding) {
        btnPomodoroSettings.setOnClick(viewModel::onSettingsClicked)
        btnPomodoroStart.setOnClick(viewModel::onStartStopClicked)
        btnPomodoroRestart.setOnClick(viewModel::onRestartClicked)
        btnPomodoroPause.setOnClick(viewModel::onPauseClicked)
        btnPomodoroPrev.setOnClick(viewModel::onPrevClicked)
        btnPomodoroNext.setOnClick(viewModel::onNextClicked)
        btnPomodoroEditEntry.setOnClick(viewModel::onEditEntryClicked)
        btnPomodoroExpand.setOnClick(viewModel::onExpandClicked)
        btnPomodoroSwitchActivity.setOnClick(viewModel::onSwitchActivityClicked)
        btnPomodoroTask.setOnClick(viewModel::onTaskClicked)
    }

    override fun initViewModel() = with(viewModel) {
        buttonState.observe(::setButtonState)
        timerState.observe(::setTimerState)
        infoState.observe(::setInfoState)
        openTasks.observe { TaskSelectionDialogFragment.show(childFragmentManager) }
        statsExpanded.observe { expanded -> stats?.let { bindStats(it.first, expanded) } }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onVisible()
    }

    override fun onPause() {
        super.onPause()
        viewModel.onHidden()
    }

    override fun onDataSelected(
        tag: String,
        dataIds: List<Long>,
        tagValues: List<RecordBase.Tag>,
        selectValueOnStartTagIds: List<Long>,
    ) {
        viewModel.onDataSelected(tag, dataIds)
    }

    override fun onPositiveClick(tag: String?, data: Any?) {
        viewModel.onPositiveClick(tag)
    }

    override fun onNegativeClick(tag: String?, data: Any?) {
        viewModel.onNegativeClick(tag)
    }

    private fun setInfoState(state: PomodoroInfoState) = with(binding) {
        // Listeners are removed to not trigger them by state update.
        switchPomodoroDeskMode.setOnCheckedChangeListener(null)
        switchPomodoroDeskMode.isChecked = state.isDeskMode
        switchPomodoroDeskMode.setOnCheckedChangeListener { _, isChecked ->
            viewModel.onDeskModeChanged(isChecked)
        }

        tvPomodoroActivityName.text = state.activityName
        tvPomodoroComment.text = state.comment
        tvPomodoroComment.alpha = if (state.isCommentPlaceholder) 0.7f else 1f
        btnPomodoroTask.text = state.task
        btnPomodoroTask.visible = state.task.isNotEmpty()
        tvPomodoroPausedTask.text = state.pausedActivity
        tvPomodoroPausedTask.visible = state.pausedActivity.isNotEmpty()
        tvPomodoroPausedComment.text = state.pausedComment
        tvPomodoroPausedComment.visible = state.pausedComment.isNotEmpty()
        tvPomodoroEntryTimes.text = state.entryTimes
        tvPomodoroEntryTimes.visible = state.entryTimes.isNotEmpty()
        btnPomodoroEditEntry.visible = state.editButtonVisible

        bindQuickPicks(state.quickPicks)
        bindStats(state.stats, viewModel.statsExpanded.value == true)
    }

    private fun bindQuickPicks(data: List<PomodoroInfoState.QuickPick>) = with(binding) {
        // State is updated every second, do not recreate a view that is being clicked.
        if (data == quickPicks) return@with
        quickPicks = data
        groupPomodoroQuickPicks.visible = data.isNotEmpty()
        groupPomodoroQuickPicks.removeAllViews()
        if (data.isEmpty()) return@with

        val iconColor = requireContext().getThemedAttr(R.attr.appIconColor)
        data.forEach { item ->
            addQuickPick(
                name = item.name,
                backgroundColor = item.color,
                textColor = if (ColorUtils.calculateLuminance(item.color) > TEXT_LUMINANCE_THRESHOLD) {
                    Color.BLACK
                } else {
                    Color.WHITE
                },
                onClick = { viewModel.onQuickPickClicked(item.typeId) },
            )
        }
        addQuickPick(
            name = getString(R.string.desk_mode_more_activities),
            backgroundColor = requireContext().getThemedAttr(R.attr.appInactiveColor),
            textColor = iconColor,
            onClick = viewModel::onQuickPickMoreClicked,
        )
    }

    private fun addQuickPick(
        name: String,
        backgroundColor: Int,
        textColor: Int,
        onClick: () -> Unit,
    ) {
        Chip(requireContext()).apply {
            text = name
            textSize = QUICK_PICK_TEXT_SIZE_SP
            chipBackgroundColor = ColorStateList.valueOf(backgroundColor)
            setTextColor(textColor)
            setOnClick(onClick)
        }.let(binding.groupPomodoroQuickPicks::addView)
    }

    private fun bindStats(
        state: PomodoroInfoState.Stats,
        expanded: Boolean,
    ) = with(binding) {
        if (state to expanded == stats) return@with
        stats = state to expanded

        bindSummary(summaryPomodoroToday, R.string.pomodoro_info_today, state.today)
        bindSummary(summaryPomodoroWeek, R.string.pomodoro_info_week, state.week)
        containerPomodoroStatsRows.removeAllViews()
        val rows = state.rows + if (expanded) state.expandedRows else emptyList()
        rows.forEach(::addStatsRow)

        btnPomodoroExpand.setText(
            if (expanded) R.string.pomodoro_info_collapse_stats else R.string.pomodoro_info_expand,
        )
        cbPomodoroUnutilized.visible = expanded
        cbPomodoroUnutilized.setOnCheckedChangeListener(null)
        cbPomodoroUnutilized.isChecked = state.includeUnutilized
        cbPomodoroUnutilized.setOnCheckedChangeListener { _, isChecked ->
            viewModel.onIncludeUnutilizedChanged(isChecked)
        }
    }

    private fun bindSummary(
        view: PomodoroStatsSummaryBinding,
        titleResId: Int,
        state: PomodoroInfoState.Summary,
    ) = with(view) {
        val cardColor = requireContext().getThemedAttr(R.attr.appCardBackgroundColor)
        cardPomodoroSummary.setCardBackgroundColor(
            ColorUtils.blendARGB(cardColor, state.status.color, SUMMARY_TINT),
        )
        cardPomodoroSummary.strokeColor = state.status.color
        tvPomodoroSummaryTitle.setText(titleResId)
        tvPomodoroSummaryPercent.text = state.percent
        tvPomodoroSummaryTimes.text = state.times
        viewPomodoroSummaryDonut.segments = state.segments
        tvPomodoroSummaryStatus.text = state.status.text
        ivPomodoroSummaryStatus.setImageResource(state.status.iconResId)
        ivPomodoroSummaryStatus.imageTintList = ColorStateList.valueOf(state.status.color)
    }

    private fun addStatsRow(row: PomodoroInfoState.Row) {
        val container = binding.containerPomodoroStatsRows
        PomodoroStatsRowBinding.inflate(layoutInflater, container, true).apply {
            tvPomodoroStatsName.text = row.name
            row.color?.let {
                viewPomodoroStatsDot.visible = true
                viewPomodoroStatsDot.backgroundTintList = ColorStateList.valueOf(it)
            }
            row.iconResId?.let {
                ivPomodoroStatsIcon.visible = true
                ivPomodoroStatsIcon.setImageResource(it)
            }
            bindCell(cellPomodoroStatsToday, row.today)
            bindCell(cellPomodoroStatsWeek, row.week)
        }
    }

    private fun bindCell(
        view: PomodoroStatsCellBinding,
        state: PomodoroInfoState.Cell,
    ) = with(view) {
        tvPomodoroStatsCell.text = state.text
        viewPomodoroStatsBar.setData(state.fraction, state.barColor)
        ivPomodoroStatsCell.visible = state.status != null
        state.status?.let {
            ivPomodoroStatsCell.setImageResource(it.iconResId)
            ivPomodoroStatsCell.contentDescription = it.text
            ivPomodoroStatsCell.imageTintList = ColorStateList.valueOf(it.color)
        }
    }

    private fun setButtonState(state: PomodoroButtonState) = with(binding) {
        ivPomodoroButton.setImageResource(state.iconResId)

        listOf(
            PomodoroButtonState.Button.Restart,
            PomodoroButtonState.Button.Pause,
            PomodoroButtonState.Button.Prev,
            PomodoroButtonState.Button.Next,
        ).forEach {
            if (it in state.buttons) {
                // Invisible to preserve Start button position.
                mapToView(it).isInvisible = !state.additionalButtonsVisible
            } else {
                mapToView(it).isVisible = false
            }
        }
    }

    private fun setTimerState(state: PomodoroTimerState) = with(binding) {
        tvPomodoroTimerTime.text = state.time
        tvPomodoroCycleHint.text = state.currentCycleHint
        setPauseBackground(state.pauseBackgroundFraction)

        viewPomodoroTimer.max = state.maxProgress
        val currentProgress = viewPomodoroTimer.progress
        val updateDuration = state.timerUpdateMs
        val from = if (state.progress < currentProgress) 0 else currentProgress
        val to = state.progress
        timerUpdateAnimator?.cancel()
        timerUpdateAnimator = ValueAnimator.ofInt(from, to).apply {
            this.interpolator = LinearInterpolator()
            this.duration = updateDuration
            addUpdateListener {
                val value = it.animatedValue as? Int ?: return@addUpdateListener
                viewPomodoroTimer.progress = value
            }
            start()
        }
    }

    // White at the start of a pause, red when pause is as long as a focus cycle.
    private fun setPauseBackground(fraction: Float?) = with(binding) {
        if (fraction == null && !pauseBackgroundApplied) return@with
        pauseBackgroundApplied = fraction != null
        val textViews = collectTextViews(containerPomodoroHeader)

        if (fraction == null) {
            root.background = null
            textViews.forEach { view -> defaultTextColors[view]?.let(view::setTextColor) }
            setTimerColors(
                indicator = requireContext().getThemedAttr(R.attr.colorSecondary),
                track = requireContext().getThemedAttr(R.attr.appDividerColor),
                icon = requireContext().getThemedAttr(R.attr.appTextPrimaryColor),
            )
            return@with
        }

        val background = ColorUtils.blendARGB(Color.WHITE, PAUSE_COLOR_FULL, fraction)
        val textColor = if (ColorUtils.calculateLuminance(background) > TEXT_LUMINANCE_THRESHOLD) {
            Color.BLACK
        } else {
            Color.WHITE
        }
        root.setBackgroundColor(background)
        textViews.forEach { view ->
            if (view !in defaultTextColors) defaultTextColors[view] = view.textColors
            view.setTextColor(textColor)
        }
        setTimerColors(
            indicator = textColor,
            track = ColorUtils.setAlphaComponent(textColor, PAUSE_TRACK_ALPHA),
            icon = textColor,
        )
    }

    private fun setTimerColors(indicator: Int, track: Int, icon: Int) = with(binding) {
        // Setting colors restarts drawing, so only if changed.
        if (viewPomodoroTimer.indicatorColor.firstOrNull() == indicator) return@with
        viewPomodoroTimer.setIndicatorColor(indicator)
        viewPomodoroTimer.trackColor = track
        ivPomodoroSwitchActivity.imageTintList = ColorStateList.valueOf(icon)
        btnPomodoroSettings.imageTintList = ColorStateList.valueOf(icon)
    }

    private fun collectTextViews(view: View): List<TextView> {
        return when (view) {
            is TextView -> listOf(view)
            is ViewGroup -> view.children.flatMap { collectTextViews(it) }.toList()
            else -> emptyList()
        }
    }

    private fun mapToView(button: PomodoroButtonState.Button): View = with(binding) {
        return@with when (button) {
            is PomodoroButtonState.Button.Start -> btnPomodoroStart
            is PomodoroButtonState.Button.Restart -> btnPomodoroRestart
            is PomodoroButtonState.Button.Pause -> btnPomodoroPause
            is PomodoroButtonState.Button.Prev -> btnPomodoroPrev
            is PomodoroButtonState.Button.Next -> btnPomodoroNext
        }
    }

    companion object {
        private const val PAUSE_COLOR_FULL = 0xFFD32F2F.toInt()
        private const val TEXT_LUMINANCE_THRESHOLD = 0.4
        private const val PAUSE_TRACK_ALPHA = 64
        private const val SUMMARY_TINT = 0.16f
        private const val QUICK_PICK_TEXT_SIZE_SP = 16f
    }
}
