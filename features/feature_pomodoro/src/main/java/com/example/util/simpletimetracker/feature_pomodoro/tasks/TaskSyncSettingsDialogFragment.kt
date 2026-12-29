package com.example.util.simpletimetracker.feature_pomodoro.tasks

import android.content.DialogInterface
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.WindowManager
import androidx.core.os.bundleOf
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.setFragmentResult
import androidx.fragment.app.viewModels
import com.example.util.simpletimetracker.core.base.BaseBottomSheetFragment
import com.example.util.simpletimetracker.core.extension.setSkipCollapsed
import com.example.util.simpletimetracker.feature_pomodoro.R
import com.example.util.simpletimetracker.feature_views.extension.setOnClick
import com.example.util.simpletimetracker.feature_views.extension.visible
import dagger.hilt.android.AndroidEntryPoint
import com.example.util.simpletimetracker.feature_pomodoro.databinding.TaskSyncSettingsFragmentBinding as Binding

@AndroidEntryPoint
class TaskSyncSettingsDialogFragment : BaseBottomSheetFragment<Binding>() {

    override val inflater: (LayoutInflater, ViewGroup?, Boolean) -> Binding =
        Binding::inflate

    private val viewModel: TaskSyncSettingsViewModel by viewModels()

    private var isAddressFilled: Boolean = false

    override fun initDialog() {
        setSkipCollapsed()
        // Token should not be on screenshots and in the list of recent apps.
        dialog?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    override fun initUx() = with(binding) {
        btnTaskSyncSettingsConnect.setOnClick {
            viewModel.onConnectClicked(
                token = etTaskSyncSettingsToken.text?.toString().orEmpty(),
                address = etTaskSyncSettingsAddress.text?.toString().orEmpty(),
            )
        }
        btnTaskSyncSettingsSync.setOnClick(viewModel::onSyncClicked)
        btnTaskSyncSettingsDisconnect.setOnClick(viewModel::onDisconnectClicked)
    }

    override fun initViewModel() {
        viewModel.state.observe(::setState)
    }

    override fun onDismiss(dialog: DialogInterface) {
        if (isAdded && !parentFragmentManager.isStateSaved) setFragmentResult(CHANGED_KEY, bundleOf())
        super.onDismiss(dialog)
    }

    private fun setState(state: TaskSyncSettingsState) = with(binding) {
        tvTaskSyncSettingsStatus.text = state.status
        tvTaskSyncSettingsError.text = state.error
        tvTaskSyncSettingsError.visible = state.error.isNotEmpty()
        if (!isAddressFilled) {
            isAddressFilled = true
            if (etTaskSyncSettingsAddress.text.isNullOrEmpty()) etTaskSyncSettingsAddress.setText(state.address)
        }
        if (state.isConnected && !state.isInProgress && state.error.isEmpty()) etTaskSyncSettingsToken.text = null
        layoutTaskSyncSettingsToken.hint = getString(
            if (state.isConnected) R.string.task_settings_token_saved else R.string.task_settings_token,
        )
        btnTaskSyncSettingsConnect.setText(
            if (state.isConnected) R.string.task_settings_reconnect else R.string.task_settings_connect,
        )
        listOf(btnTaskSyncSettingsConnect, btnTaskSyncSettingsSync, btnTaskSyncSettingsDisconnect)
            .forEach { it.isEnabled = !state.isInProgress }
        btnTaskSyncSettingsSync.visible = state.isConnected
        btnTaskSyncSettingsDisconnect.visible = state.isConnected
    }

    companion object {
        const val CHANGED_KEY = "TASK_SYNC_SETTINGS_CHANGED"
        private const val TAG = "TASK_SYNC_SETTINGS"

        fun show(fragmentManager: FragmentManager) {
            if (fragmentManager.isStateSaved || fragmentManager.findFragmentByTag(TAG) != null) return
            TaskSyncSettingsDialogFragment().show(fragmentManager, TAG)
        }
    }
}
