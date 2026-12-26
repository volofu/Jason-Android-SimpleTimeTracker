package com.example.util.simpletimetracker.feature_pomodoro.notion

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
import com.example.util.simpletimetracker.feature_pomodoro.databinding.NotionSettingsFragmentBinding as Binding

@AndroidEntryPoint
class NotionSettingsDialogFragment : BaseBottomSheetFragment<Binding>() {

    override val inflater: (LayoutInflater, ViewGroup?, Boolean) -> Binding =
        Binding::inflate

    private val viewModel: NotionSettingsViewModel by viewModels()

    private var isLinkFilled: Boolean = false

    override fun initDialog() {
        setSkipCollapsed()
        // Token should not be on screenshots and in the list of recent apps.
        dialog?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    override fun initUx() = with(binding) {
        btnNotionSettingsConnect.setOnClick {
            viewModel.onConnectClicked(
                token = etNotionSettingsToken.text?.toString().orEmpty(),
                databaseLink = etNotionSettingsLink.text?.toString().orEmpty(),
            )
        }
        btnNotionSettingsSync.setOnClick(viewModel::onSyncClicked)
        btnNotionSettingsDisconnect.setOnClick(viewModel::onDisconnectClicked)
    }

    override fun initViewModel() {
        viewModel.state.observe(::setState)
    }

    override fun onDismiss(dialog: DialogInterface) {
        if (isAdded && !parentFragmentManager.isStateSaved) setFragmentResult(CHANGED_KEY, bundleOf())
        super.onDismiss(dialog)
    }

    private fun setState(state: NotionSettingsState) = with(binding) {
        tvNotionSettingsStatus.text = state.status
        tvNotionSettingsError.text = state.error
        tvNotionSettingsError.visible = state.error.isNotEmpty()
        if (!isLinkFilled) {
            isLinkFilled = true
            if (etNotionSettingsLink.text.isNullOrEmpty()) etNotionSettingsLink.setText(state.databaseLink)
        }
        if (state.isConnected && !state.isInProgress && state.error.isEmpty()) etNotionSettingsToken.text = null
        layoutNotionSettingsToken.hint = getString(
            if (state.isConnected) R.string.notion_settings_token_saved else R.string.notion_settings_token,
        )
        btnNotionSettingsConnect.setText(
            if (state.isConnected) R.string.notion_settings_reconnect else R.string.notion_settings_connect,
        )
        listOf(btnNotionSettingsConnect, btnNotionSettingsSync, btnNotionSettingsDisconnect)
            .forEach { it.isEnabled = !state.isInProgress }
        btnNotionSettingsSync.visible = state.isConnected
        btnNotionSettingsDisconnect.visible = state.isConnected
    }

    companion object {
        const val CHANGED_KEY = "NOTION_SETTINGS_CHANGED"
        private const val TAG = "NOTION_SETTINGS"

        fun show(fragmentManager: FragmentManager) {
            if (fragmentManager.isStateSaved || fragmentManager.findFragmentByTag(TAG) != null) return
            NotionSettingsDialogFragment().show(fragmentManager, TAG)
        }
    }
}
