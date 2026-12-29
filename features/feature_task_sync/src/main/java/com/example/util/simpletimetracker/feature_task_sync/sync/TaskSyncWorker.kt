package com.example.util.simpletimetracker.feature_task_sync.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.util.simpletimetracker.domain.task.interactor.TaskSyncInteractor
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

class TaskSyncWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        EntryPointAccessors
            .fromApplication(applicationContext, WorkerEntryPoint::class.java)
            .taskSyncInteractor()
            .sync()
        // Error is saved, next periodic sync tries again.
        return Result.success()
    }

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface WorkerEntryPoint {
        fun taskSyncInteractor(): TaskSyncInteractor
    }
}
