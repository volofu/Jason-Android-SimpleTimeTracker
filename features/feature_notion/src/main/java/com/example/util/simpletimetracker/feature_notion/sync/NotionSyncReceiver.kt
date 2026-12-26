package com.example.util.simpletimetracker.feature_notion.sync

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.util.simpletimetracker.core.utils.ACTION_EXTERNAL_SYNC_NOTION
import com.example.util.simpletimetracker.domain.task.interactor.TaskSyncInteractor
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class NotionSyncReceiver : BroadcastReceiver() {

    @Inject
    lateinit var taskSyncInteractor: TaskSyncInteractor

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_EXTERNAL_SYNC_NOTION) taskSyncInteractor.requestSync()
    }
}
