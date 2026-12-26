package com.example.util.simpletimetracker.feature_notion.api

import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
open class NotionClientFactory @Inject constructor() {

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
    }

    open fun create(token: String): NotionClient {
        return NotionClient(token = token, httpClient = httpClient)
    }

    companion object {
        private const val CALL_TIMEOUT_SECONDS = 60L
    }
}
