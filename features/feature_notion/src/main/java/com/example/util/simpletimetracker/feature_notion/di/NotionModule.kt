package com.example.util.simpletimetracker.feature_notion.di

import com.example.util.simpletimetracker.domain.task.interactor.TaskSyncInteractor
import com.example.util.simpletimetracker.feature_notion.interactor.NotionTaskSyncInteractorImpl
import com.example.util.simpletimetracker.feature_notion.storage.NotionStorage
import com.example.util.simpletimetracker.feature_notion.storage.NotionStorageImpl
import com.example.util.simpletimetracker.feature_notion.sync.NotionPendingStartNotifier
import com.example.util.simpletimetracker.feature_notion.sync.NotionPendingStartNotifierImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
interface NotionModule {

    @Binds
    @Singleton
    fun bindTaskSyncInteractor(impl: NotionTaskSyncInteractorImpl): TaskSyncInteractor

    @Binds
    @Singleton
    fun bindNotionStorage(impl: NotionStorageImpl): NotionStorage

    @Binds
    fun bindNotionPendingStartNotifier(impl: NotionPendingStartNotifierImpl): NotionPendingStartNotifier
}
