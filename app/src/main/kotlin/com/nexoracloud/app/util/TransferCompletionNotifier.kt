package com.nexoracloud.app.util

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.nexoracloud.app.MainActivity
import com.nexoracloud.app.data.SettingsStore
import com.nexoracloud.app.data.gallerySourceFromTransferTarget
import com.nexoracloud.app.transfer.Transfer
import java.util.concurrent.atomic.AtomicInteger

/**
 * Notifikasi selesai upload/transfer dengan 2 tombol aksi langsung:
 * 1) "Riwayat Transfer" -> membuka halaman History / Data Transfer
 * 2) "Lihat File" -> langsung membuka folder lokasi file, auto-scroll & highlight kedip-kedip
 *
 * Upload satuan tampil per file; antrean batch tampil 1 notifikasi ringkasan.
 */
object TransferCompletionNotifier {
    const val ACTION_OPEN_HISTORY = "com.nexoracloud.app.action.OPEN_TRANSFER_HISTORY"
    const val ACTION_LOCATE_FILE = "com.nexoracloud.app.action.LOCATE_UPLOADED_FILE"

    const val EXTRA_TARGET_SOURCE = "loc_source"
    const val EXTRA_TARGET_FOLDER = "loc_folder"
    const val EXTRA_TARGET_NAME = "loc_name"
    const val EXTRA_TARGET_ID = "loc_id"
    const val EXTRA_TARGET_SIZE = "loc_size"
    const val EXTRA_TARGET_SHA = "loc_sha"
    const val EXTRA_TARGET_MIME = "loc_mime"
    const val EXTRA_TARGET_TS = "loc_ts"
    const val EXTRA_TARGET_LOCAL = "loc_local"

    private const val BATCH_NOTIF_ID = 7400
    private val singleSeq = AtomicInteger(7410)
    private val batchLock = Any()
    private var batchDoneCount = 0
    private var batchLastResetMs = 0L

    fun notifyCompleted(ctx: Context, transfer: Transfer, remainingActive: Int) {
        val appCtx = ctx.applicationContext
        val s = runCatching { SettingsStore.getCached(appCtx) }.getOrNull()
        if (s != null && !s.featureEnabled(com.nexoracloud.app.data.FeatureSwitches.TRANSFER_NOTIF_CONTROLS)) return
        ensureAlertsChannel(appCtx)

        val now = System.currentTimeMillis()
        val isBatch: Boolean
        val completedInBatch: Int
        synchronized(batchLock) {
            if (remainingActive > 0 || (now - batchLastResetMs < 15_000L && batchDoneCount > 0)) {
                batchDoneCount++
                batchLastResetMs = now
                isBatch = batchDoneCount > 1 || remainingActive > 0
                completedInBatch = batchDoneCount
            } else {
                batchDoneCount = 1
                batchLastResetMs = now
                isBatch = false
                completedInBatch = 1
            }
        }

        val src = if (!transfer.upload && transfer.savedUri != null) {
            "LOCAL"
        } else {
            gallerySourceFromTransferTarget(transfer.target).name
        }
        val displayName = transfer.savedDisplayName.ifBlank { transfer.name }
        val folderPath = if (!transfer.upload) {
            transfer.localPathOrUri.substringBeforeLast('/', "").ifBlank { "Download/Nexora Cloud" }
        } else {
            transfer.remoteFolderPath
        }

        val historyIntent = Intent(appCtx, MainActivity::class.java).apply {
            action = ACTION_OPEN_HISTORY
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val historyPi = PendingIntent.getActivity(
            appCtx,
            if (isBatch) 9101 else singleSeq.get() + 1000,
            historyIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val locateIntent = Intent(appCtx, MainActivity::class.java).apply {
            action = ACTION_LOCATE_FILE
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_TARGET_SOURCE, src)
            putExtra(EXTRA_TARGET_FOLDER, folderPath)
            putExtra(EXTRA_TARGET_NAME, displayName)
            putExtra(EXTRA_TARGET_ID, transfer.id)
            putExtra(EXTRA_TARGET_SIZE, transfer.total)
            putExtra(EXTRA_TARGET_SHA, transfer.checksumSha256)
            putExtra(EXTRA_TARGET_MIME, transfer.mime)
            putExtra(EXTRA_TARGET_TS, transfer.timestampMs)
            putExtra(EXTRA_TARGET_LOCAL, transfer.savedUri ?: transfer.localPathOrUri)
        }
        val locatePi = PendingIntent.getActivity(
            appCtx,
            if (isBatch) 9102 else singleSeq.get() + 2000,
            locateIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = when {
            isBatch && remainingActive > 0 -> "$completedInBatch file selesai ($remainingActive masih antre)"
            isBatch -> "$completedInBatch file selesai diproses"
            transfer.upload -> "Upload selesai"
            else -> "Unduhan selesai"
        }
        val targetLabel = gallerySourceFromTransferTarget(transfer.target).displayName
        val body = if (isBatch) {
            "Terakhir: $displayName • $targetLabel"
        } else {
            val dest = if (folderPath.isNotBlank()) "$targetLabel/$folderPath" else targetLabel
            "$displayName → $dest"
        }

        val notif = NotificationCompat.Builder(appCtx, ALERTS_CHANNEL)
            .setSmallIcon(
                if (transfer.upload) android.R.drawable.stat_sys_upload_done
                else android.R.drawable.stat_sys_download_done,
            )
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(locatePi)
            .addAction(0, "Riwayat Transfer", historyPi)
            .addAction(0, "Lihat File", locatePi)
            .build()

        val notifId = if (isBatch) BATCH_NOTIF_ID else singleSeq.incrementAndGet()
        runCatching {
            appCtx.getSystemService(NotificationManager::class.java).notify(notifId, notif)
        }

        if (remainingActive == 0 && isBatch) {
            synchronized(batchLock) {
                batchDoneCount = 0
            }
        }
    }
}
