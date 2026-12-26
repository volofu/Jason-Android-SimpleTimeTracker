package com.example.util.simpletimetracker.feature_pomodoro.tasks

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.setFragmentResult
import androidx.fragment.app.viewModels
import com.example.util.simpletimetracker.core.base.BaseBottomSheetFragment
import com.example.util.simpletimetracker.core.extension.blockContentScroll
import com.example.util.simpletimetracker.core.extension.setFullScreen
import com.example.util.simpletimetracker.core.extension.setSkipCollapsed
import com.example.util.simpletimetracker.feature_views.extension.setOnClick
import com.example.util.simpletimetracker.feature_views.extension.visible
import dagger.hilt.android.AndroidEntryPoint
import com.example.util.simpletimetracker.feature_pomodoro.databinding.TaskSelectionFragmentBinding as Binding

@AndroidEntryPoint
class TaskSelectionDialogFragment : BaseBottomSheetFragment<Binding>() {

    override val inflater: (LayoutInflater, ViewGroup?, Boolean) -> Binding =
        Binding::inflate

    private val viewModel: TaskSelectionViewModel by viewModels()

    private val adapter by lazy { TaskSelectionAdapter(::onTaskClicked) }

    override fun initDialog() {
        setSkipCollapsed()
        setFullScreen()
        blockContentScroll(binding.rvTaskSelection)
    }

    override fun initUi() = with(binding) {
        rvTaskSelection.adapter = adapter
    }

    override fun initUx(): Unit = with(binding) {
        etTaskSelectionSearch.doAfterTextChanged { viewModel.onSearchChanged(it.toString()) }
        btnTaskSelectionCreate.setOnClick(viewModel::onCreateClicked)
    }

    override fun initViewModel() {
        viewModel.state.observe(::setState)
        viewModel.close.observe { dismissAllowingStateLoss() }
    }

    private fun setState(state: TaskSelectionState) = with(binding) {
        adapter.submitList(state.items)
        tvTaskSelectionEmpty.visible = state.items.isEmpty()
        btnTaskSelectionCreate.text = state.createButton
        btnTaskSelectionCreate.visible = state.createButton.isNotEmpty()
    }

    private fun onTaskClicked(taskId: String) {
        setFragmentResult(RESULT_KEY, bundleOf(RESULT_TASK_ID to taskId))
        dismissAllowingStateLoss()
    }

    companion object {
        const val RESULT_KEY = "TASK_SELECTION_RESULT"
        const val RESULT_TASK_ID = "TASK_ID"
        private const val TAG = "TASK_SELECTION"

        fun show(fragmentManager: FragmentManager) {
            if (fragmentManager.isStateSaved || fragmentManager.findFragmentByTag(TAG) != null) return
            TaskSelectionDialogFragment().show(fragmentManager, TAG)
        }
    }
}
