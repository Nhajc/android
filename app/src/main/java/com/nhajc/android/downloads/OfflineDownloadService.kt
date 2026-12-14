package com.nhajc.android.downloads

import android.app.Notification
import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.PlatformScheduler
import androidx.media3.exoplayer.scheduler.Scheduler
import com.nhajc.android.MainActivity
import com.nhajc.android.R
import com.nhajc.android.data.repository.DownloadRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@OptIn(UnstableApi::class)
@AndroidEntryPoint
class OfflineDownloadService :
    DownloadService(
        2101,
        DEFAULT_FOREGROUND_NOTIFICATION_UPDATE_INTERVAL,
        "offline-downloads",
        R.string.offline_title,
        0
    ) {
    @Inject lateinit var downloads: DownloadRepository

    override fun getDownloadManager(): DownloadManager = downloads.manager

    override fun getScheduler(): Scheduler = PlatformScheduler(this, 2102)

    override fun getForegroundNotification(downloads: MutableList<Download>, notMetRequirements: Int): Notification {
        val intent = PendingIntent.getActivity(
            this,
            2101,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val active = downloads.filter { it.state == Download.STATE_DOWNLOADING }
        val percent =
            active.map { it.percentDownloaded.coerceAtLeast(0f) }.average().takeUnless { it.isNaN() }?.toInt() ?: 0
        return Notification.Builder(this, "offline-downloads").setSmallIcon(R.drawable.ic_download_status)
            .setContentTitle(getString(R.string.offline_title)).setContentText(
                active.firstOrNull()?.let {
                    getString(R.string.offline_downloading, percent)
                } ?: getString(R.string.offline_queued)
            )
            .setContentIntent(
                intent
            ).setOngoing(true).setOnlyAlertOnce(true).setProgress(100, percent, active.isEmpty()).build()
    }
}
