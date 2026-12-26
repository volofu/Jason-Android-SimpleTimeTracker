package com.example.util.simpletimetracker.feature_notion.sync

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.util.simpletimetracker.core.utils.PendingIntents
import com.example.util.simpletimetracker.feature_notion.R
import com.example.util.simpletimetracker.navigation.Router
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

class NotionPendingStartNotifierImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val router: Router,
) : NotionPendingStartNotifier {

    // Permission is checked by areNotificationsEnabled.
    @SuppressLint("MissingPermission")
    override fun show(taskTitle: String) {
        val notificationManager = NotificationManagerCompat.from(context)
        if (!notificationManager.areNotificationsEnabled()) return
        createChannel(notificationManager)

        val startIntent = router.getMainStartIntent().apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle(context.getString(R.string.notion_pending_title, taskTitle))
            .setContentText(context.getString(R.string.notion_pending_text))
            .setSmallIcon(R.drawable.ic_add_task_24px)
            .setContentIntent(PendingIntent.getActivity(context, 0, startIntent, PendingIntents.getFlags()))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        notificationManager.notify(NOTIFICATION_TAG, NOTIFICATION_ID, notification)
    }

    private fun createChannel(notificationManager: NotificationManagerCompat) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notion_title),
            NotificationManager.IMPORTANCE_HIGH,
        ).let(notificationManager::createNotificationChannel)
    }

    companion object {
        private const val CHANNEL_ID = "NOTION"
        private const val NOTIFICATION_TAG = "notion_pending_start"
        private const val NOTIFICATION_ID = 0
    }
}
