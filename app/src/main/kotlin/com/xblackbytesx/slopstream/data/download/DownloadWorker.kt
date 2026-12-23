package com.xblackbytesx.slopstream.data.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.xblackbytesx.slopstream.data.db.DownloadEntity
import com.xblackbytesx.slopstream.data.db.DownloadState
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Works the download queue in the foreground (a progress notification), so it carries on with
 * the screen off. Needs a network; when it goes away mid-file the worker retries later and
 * the part files are continued.
 */
@HiltWorker
class DownloadWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val downloads: Downloads,
) : CoroutineWorker(context, params) {

    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val startedAt = System.currentTimeMillis()
    private var lastNotified = 0L

    override suspend fun doWork(): Result {
        channel()
        // Refused when the app is in the background on Android 12+: the work still runs.
        runCatching { setForeground(info(null, 0)) }
        val finished = downloads.runQueue { row, done ->
            val now = System.currentTimeMillis()
            if (now - lastNotified >= 1_000) {
                lastNotified = now
                runCatching { setForeground(info(row, done)) }
            }
        }
        notifyFinished()
        return if (finished) Result.success() else Result.retry()
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = info(null, 0)

    private fun info(row: DownloadEntity?, done: Long): ForegroundInfo {
        val b = NotificationCompat.Builder(applicationContext, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(row?.title ?: "Downloading")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
        if (row != null && row.sizeBytes > 0) {
            val percent = (done * 100 / row.sizeBytes).toInt().coerceIn(0, 100)
            b.setProgress(100, percent, false).setContentText("$percent %")
        } else {
            b.setProgress(0, 0, true)
        }
        return ForegroundInfo(PROGRESS_ID, b.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    }

    /** One quiet line once the queue is empty: what is ready to watch offline. */
    private suspend fun notifyFinished() {
        // Covers the Android 13+ permission and a user who turned the app's notifications off.
        if (!NotificationManagerCompat.from(applicationContext).areNotificationsEnabled()) return
        val done = downloads.finishedSince(startedAt)
        if (done.isEmpty()) return
        val text = if (done.size == 1) done.single().title else "${done.size} videos"
        val n = NotificationCompat.Builder(applicationContext, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Downloaded")
            .setContentText(text)
            .setAutoCancel(true)
            .build()
        notifications.notify(DONE_ID, n)
    }

    private fun channel() {
        notifications.createNotificationChannel(NotificationChannel(CHANNEL, "Downloads", NotificationManager.IMPORTANCE_LOW))
    }

    companion object {
        private const val NAME = "downloads"
        private const val CHANNEL = "downloads"
        private const val PROGRESS_ID = 4201
        private const val DONE_ID = 4202

        /**
         * Runs the queue; a worker already running picks new downloads up itself. One waiting
         * out its retry delay (up to hours after a bad connection) is replaced, or a download
         * just asked for would wait behind it.
         */
        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<DownloadWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            val work = WorkManager.getInstance(context)
            val current = work.getWorkInfosForUniqueWork(NAME)
            current.addListener({
                val busy = runCatching { current.get().any { it.state == WorkInfo.State.RUNNING } }.getOrDefault(true)
                work.enqueueUniqueWork(NAME, if (busy) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE, request)
            }, Runnable::run)
        }
    }
}

/** The finished ones among [rows], for the notification. */
internal fun List<DownloadEntity>.finishedAfter(at: Long) = filter { it.state == DownloadState.DONE.name && (it.finishedAt ?: 0) >= at }
