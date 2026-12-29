package com.example.util.simpletimetracker.feature_task_sync.api

import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
open class TaskSyncClientFactory @Inject constructor() {

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
    }

    open fun create(address: String, token: String): TaskSyncClient {
        return TaskSyncClient(address = address, token = token, httpClient = httpClient)
    }

    companion object {
        private const val CALL_TIMEOUT_SECONDS = 60L
    }
}
