package com.example.util.simpletimetracker.feature_pomodoro.tasks

import android.content.DialogInterface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.setFragmentResult
import androidx.fragment.app.viewModels
import com.example.util.simpletimetracker.core.base.BaseBottomSheetFragment
import com.example.util.simpletimetracker.feature_dialogs.api.TypesSelectionDialogListener
import com.example.util.simpletimetracker.core.extension.setSkipCollapsed
import com.example.util.simpletimetracker.domain.record.model.RecordBase
import com.example.util.simpletimetracker.feature_pomodoro.R
import com.example.util.simpletimetracker.feature_views.extension.setOnClick
import com.example.util.simpletimetracker.feature_views.extension.visible
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import dagger.hilt.android.AndroidEntryPoint
import com.example.util.simpletimetracker.feature_pomodoro.databinding.TaskEditFragmentBinding as Binding

@AndroidEntryPoint
class TaskEditDialogFragment :
    BaseBottomSheetFragment<Binding>(),
    TypesSelectionDialogListener {

    override val inflater: (LayoutInflater, ViewGroup?, Boolean) -> Binding =
        Binding::inflate

    private val viewModel: TaskEditViewModel by viewModels()

    // Views restore their text themselves.
    private var isFilled: Boolean = false
    private var isRestored: Boolean = false

    override fun initDialog() {
        setSkipCollapsed()
    }

    override fun initUx(): Unit = with(binding) {
        etTaskEditEstimate.doAfterTextChanged { if (isFilled) viewModel.onEstimateChanged(it.toString()) }
        btnTaskEditActivity.setOnClick(viewModel::onActivityClicked)
        btnTaskEditActivityReset.setOnClick(viewModel::onActivityResetClicked)
        btnTaskEditSave.setOnClick {
            viewModel.onSaveClicked(
                title = etTaskEditTitle.text?.toString().orEmpty(),
                estimate = etTaskEditEstimate.text?.toString().orEmpty(),
                isDone = cbTaskEditDone.isChecked,
            )
        }
        btnTaskEditDelete.setOnClick(::confirmDelete)
    }

    override fun initViewModel() {
        viewModel.state.observe(::setState)
        viewModel.close.observe { dismissAllowingStateLoss() }
    }

    override fun onDataSelected(
        tag: String,
        dataIds: List<Long>,
        tagValues: List<RecordBase.Tag>,
        selectValueOnStartTagIds: List<Long>,
    ) {
        viewModel.onActivitySelected(tag, dataIds)
    }

    override fun onDismiss(dialog: DialogInterface) {
        if (isAdded && !parentFragmentManager.isStateSaved) setFragmentResult(CHANGED_KEY, bundleOf())
        super.onDismiss(dialog)
    }

    private fun setState(state: TaskEditState) = with(binding) {
        if (!isFilled && state.initial != null) {
            if (!isRestored) {
                etTaskEditTitle.setText(state.initial.title.ifEmpty { arguments?.getString(ARG_TITLE).orEmpty() })
                etTaskEditEstimate.setText(state.initial.estimate)
                cbTaskEditDone.isChecked = state.initial.isDone
            }
            isFilled = true
        }
        tvTaskEditHeader.text = state.header
        tvTaskEditActivity.text = state.activity
        btnTaskEditActivityReset.visible = state.isActivityResetVisible
        tvTaskEditSessionsTitle.text = state.sessionsTitle
        tvTaskEditSessionsTitle.visible = state.sessionsTitle.isNotEmpty()
        tvTaskEditSessions.text = state.sessions
        tvTaskEditSessions.visible = state.sessions.isNotEmpty()
        btnTaskEditDelete.visible = state.isDeleteVisible
    }

    override fun onViewStateRestored(savedInstanceState: Bundle?) {
        super.onViewStateRestored(savedInstanceState)
        isRestored = savedInstanceState != null
    }

    private fun confirmDelete() {
        MaterialAlertDialogBuilder(requireContext(), R.style.AlertDialogRounded)
            .setMessage(R.string.task_edit_delete_message)
            .setPositiveButton(R.string.task_edit_delete) { _, _ -> viewModel.onDeleteConfirmed() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    companion object {
        const val CHANGED_KEY = "TASK_EDIT_CHANGED"
        const val ARG_TASK_ID = "TASK_ID"
        private const val ARG_TITLE = "TITLE"
        private const val TAG = "TASK_EDIT"

        fun show(
            fragmentManager: FragmentManager,
            taskId: String? = null,
            title: String = "",
        ) {
            if (fragmentManager.isStateSaved || fragmentManager.findFragmentByTag(TAG) != null) return
            TaskEditDialogFragment()
                .apply { arguments = bundleOf(ARG_TASK_ID to taskId, ARG_TITLE to title) }
                .show(fragmentManager, TAG)
        }
    }
}
