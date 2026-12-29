package com.example.util.simpletimetracker.feature_task_sync.di

import com.example.util.simpletimetracker.domain.task.interactor.TaskSyncInteractor
import com.example.util.simpletimetracker.feature_task_sync.interactor.TaskSyncInteractorImpl
import com.example.util.simpletimetracker.feature_task_sync.storage.TaskSyncStorage
import com.example.util.simpletimetracker.feature_task_sync.storage.TaskSyncStorageImpl
import com.example.util.simpletimetracker.feature_task_sync.sync.TaskPendingStartNotifier
import com.example.util.simpletimetracker.feature_task_sync.sync.TaskPendingStartNotifierImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
interface TaskSyncModule {

    @Binds
    @Singleton
    fun bindTaskSyncInteractor(impl: TaskSyncInteractorImpl): TaskSyncInteractor

    @Binds
    @Singleton
    fun bindTaskSyncStorage(impl: TaskSyncStorageImpl): TaskSyncStorage

    @Binds
    fun bindTaskPendingStartNotifier(impl: TaskPendingStartNotifierImpl): TaskPendingStartNotifier
}
