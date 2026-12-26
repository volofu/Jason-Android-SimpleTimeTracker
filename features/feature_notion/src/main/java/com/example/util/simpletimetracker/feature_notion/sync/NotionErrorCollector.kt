package com.example.util.simpletimetracker.feature_notion.sync

import com.example.util.simpletimetracker.feature_notion.api.NotionException

/**
 * Problem with one page should not stop everything else.
 */
class NotionErrorCollector {

    var first: NotionException? = null
        private set

    suspend fun collect(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: NotionException) {
            val isPageProblem = e.type == NotionException.Type.NOT_FOUND ||
                e.type == NotionException.Type.INVALID_REQUEST
            if (!isPageProblem) throw e
            if (first == null) first = e
        }
    }
}
