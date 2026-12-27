package com.nexoracloud.app.util

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.nexoracloud.app.Graph
import com.nexoracloud.app.MainActivity
import com.nexoracloud.app.transfer.TransferStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class GlobalTaskKind(val label: String) {
    SCAN("Pemindaian"),
    BACKUP("Backup / Unggah"),
    DELETE("Penghapusan"),
}

enum class GlobalTaskStatus {
    RUNNING,
    SUCCESS,
    ERROR,
}

data class GlobalProgressState(
    val taskId: String,
    val kind: GlobalTaskKind,
    val title: String,
    val activeFileName: String = "",
    val doneCount: Int = 0,
    val totalCount: Int = 0,
    val fraction: Float = 0f,
    val doneBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBps: Long = 0L,
    val status: GlobalTaskStatus = GlobalTaskStatus.RUNNING,
    val summaryMessage: String = "",
    val routeTarget: String = "transfers",
    val updatedAtMs: Long = System.currentTimeMillis(),
) {
    val percent: Int get() = (fraction.coerceIn(0f, 1f) * 100f).roundToInt()

    fun formattedMeta(): String = buildString {
        append("$percent%")
        if (totalCount > 0) append(" • $doneCount/$totalCount berkas")
        if (speedBps > 0L) append(" • ${humanSize(speedBps)}/d")
        else if (totalBytes > 0L) append(" • ${humanSize(doneBytes)}/${humanSize(totalBytes)}")
    }
}

/**
 * Koordinator loading progress global untuk operasi latar belakang (Pemindaian, Backup/Unggah, Penghapusan)
 * yang terhubung langsung ke ToastEngine sehingga otomatis mengikuti gaya notifikasi default pengguna:
 * Dynamic Island, Liquid Bar, Classic Notif, atau Native Android Notification.
 */
object GlobalTaskProgressManager {
    private const val PROGRESS_NOTIF_ID = 7820
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow<GlobalProgressState?>(null)
    val state: StateFlow<GlobalProgressState?> = _state.asStateFlow()

    @Volatile
    private var appCtx: Context? = null
    private var autoClearJob: Job? = null
    private var watchedTransferIds: Set<String> = emptySet()
    private var transferWatchJob: Job? = null
    private var toastDismissedByUser = false
    private var activeTaskId: String = ""

    fun start(
        ctx: Context,
        taskId: String,
        kind: GlobalTaskKind,
        title: String,
        totalCount: Int,
        activeFileName: String = "",
        routeTarget: String = "transfers",
    ) {
        val c = ctx.applicationContext
        appCtx = c
        ToastEngine.ensureInit(c)
        autoClearJob?.cancel()
        toastDismissedByUser = false
        activeTaskId = taskId
        val initial = GlobalProgressState(
            taskId = taskId,
            kind = kind,
            title = title,
            activeFileName = activeFileName,
            doneCount = 0,
            totalCount = totalCount.coerceAtLeast(1),
            fraction = 0f,
            status = GlobalTaskStatus.RUNNING,
            routeTarget = routeTarget,
        )
        _state.value = initial
        publishToActiveNotificationMode(c, initial)
    }

    fun update(
        ctx: Context,
        taskId: String,
        doneCount: Int,
        totalCount: Int,
        activeFileName: String,
        fractionOverride: Float? = null,
        doneBytes: Long = 0L,
        totalBytes: Long = 0L,
        speedBps: Long = 0L,
        titleOverride: String? = null,
    ) {
        val c = ctx.applicationContext
        appCtx = c
        val current = _state.value
        if (current == null || current.taskId != taskId) return
        val safeTotal = totalCount.coerceAtLeast(1)
        val frac = (fractionOverride ?: (doneCount.toFloat() / safeTotal)).coerceIn(0f, 1f)
        val next = current.copy(
            title = titleOverride ?: current.title,
            doneCount = doneCount.coerceIn(0, safeTotal),
            totalCount = safeTotal,
            activeFileName = activeFileName,
            fraction = frac,
            doneBytes = doneBytes,
            totalBytes = totalBytes,
            speedBps = speedBps,
            status = GlobalTaskStatus.RUNNING,
            updatedAtMs = System.currentTimeMillis(),
        )
        _state.value = next
        publishToActiveNotificationMode(c, next)
    }

    fun finish(
        ctx: Context,
        taskId: String,
        success: Boolean,
        title: String,
        message: String,
        routeTarget: String = "transfers",
        actionLabel: String = if (routeTarget == "transfers") "Riwayat" else "Tinjau",
    ) {
        val c = ctx.applicationContext
        appCtx = c
        ToastEngine.ensureInit(c)
        val current = _state.value
        if (current != null && current.taskId != taskId && current.status == GlobalTaskStatus.RUNNING) {
            return
        }
        val finalState = (current ?: GlobalProgressState(
            taskId = taskId,
            kind = GlobalTaskKind.DELETE,
            title = title,
            routeTarget = routeTarget,
        )).copy(
            title = title,
            fraction = if (success) 1f else current?.fraction ?: 0f,
            status = if (success) GlobalTaskStatus.SUCCESS else GlobalTaskStatus.ERROR,
            summaryMessage = message,
            routeTarget = routeTarget,
            updatedAtMs = System.currentTimeMillis(),
        )
        _state.value = finalState
        toastDismissedByUser = false
        cancelNativeProgressNotif(c)
        ToastEngine.show(
            title = title,
            message = message,
            kind = if (success) ToastKind.SUCCESS else ToastKind.ERROR,
            progress = null,
            actions = listOf(
                ToastAction(
                    label = actionLabel,
                    tag = "global_progress_review_btn",
                    routeTarget = routeTarget,
                ),
            ),
            durationOverrideMs = 5500L,
            routeHint = routeTarget,
            ctx = c,
        )
        autoClearJob?.cancel()
        autoClearJob = scope.launch {
            delay(5800L)
            if (_state.value?.taskId == taskId) {
                _state.value = null
            }
        }
    }

    /** Dipanggil saat pengguna menekan X pada overlay notifikasi — pill ringkas tetap bisa terlihat. */
    fun onOverlayDismissedByUser() {
        if (_state.value?.status == GlobalTaskStatus.RUNNING) {
            toastDismissedByUser = true
        }
    }

    /** Buka kembali tampilan notifikasi progress aktif sesuai mode default pengguna. */
    fun reopenOverlay(ctx: Context) {
        toastDismissedByUser = false
        val st = _state.value ?: return
        publishToActiveNotificationMode(ctx.applicationContext, st)
    }

    /**
     * Pantau sekumpulan Transfer ID yang baru diantrekan dari dialog "Aman Dihapus"
     * agar persentase %, jumlah berkas selesai/total, kecepatan, dan nama file aktif
     * selalu tampil sinkron di mode notifikasi default pengguna.
     */
    fun watchSafeDeleteUploads(ctx: Context, transferIds: List<String>, label: String = "Backup dari Aman Dihapus") {
        if (transferIds.isEmpty()) return
        val c = ctx.applicationContext
        appCtx = c
        val taskId = "sd_backup_${System.currentTimeMillis()}"
        watchedTransferIds = watchedTransferIds + transferIds
        val totalWatched = watchedTransferIds
        start(
            ctx = c,
            taskId = taskId,
            kind = GlobalTaskKind.BACKUP,
            title = "$label (${totalWatched.size} berkas)",
            totalCount = totalWatched.size,
            activeFileName = "Menyiapkan antrean unggah…",
            routeTarget = "transfers",
        )

        transferWatchJob?.cancel()
        transferWatchJob = scope.launch {
            Graph.transfers.transfers.collect { all ->
                val tracked = all.filter { it.id in watchedTransferIds }
                if (tracked.isEmpty()) return@collect

                val doneList = tracked.filter { it.status == TransferStatus.DONE }
                val failList = tracked.filter { it.status == TransferStatus.FAILED }
                val cancelList = tracked.filter { it.status == TransferStatus.CANCELED }
                val finishedCount = doneList.size + failList.size + cancelList.size
                val totalCount = watchedTransferIds.size.coerceAtLeast(tracked.size)
                val totalBytes = tracked.sumOf { it.total }
                val doneBytes = tracked.sumOf { if (it.status == TransferStatus.DONE) it.total else it.done }
                val speedSum = tracked.filter { it.status == TransferStatus.RUNNING }.sumOf { it.speedBps }
                val active = tracked.firstOrNull { it.status == TransferStatus.RUNNING }
                    ?: tracked.firstOrNull { it.status == TransferStatus.QUEUED }
                val frac = if (totalBytes > 0L) {
                    doneBytes.toFloat() / totalBytes.toFloat()
                } else {
                    finishedCount.toFloat() / totalCount.toFloat()
                }

                if (finishedCount >= totalCount) {
                    val ok = doneList.size
                    val fail = failList.size
                    val canceled = cancelList.size
                    watchedTransferIds = emptySet()
                    val msg = buildString {
                        append("$ok/$totalCount berkas berhasil di-backup")
                        if (fail > 0) append(", $fail gagal")
                        if (canceled > 0) append(", $canceled dibatalkan")
                    }
                    finish(
                        ctx = c,
                        taskId = taskId,
                        success = fail == 0 && ok > 0,
                        title = if (fail == 0) "Backup Selesai" else "Backup Selesai dengan Catatan",
                        message = msg,
                        routeTarget = "transfers",
                        actionLabel = "Riwayat",
                    )
                    transferWatchJob?.cancel()
                    return@collect
                }

                update(
                    ctx = c,
                    taskId = taskId,
                    doneCount = doneList.size,
                    totalCount = totalCount,
                    activeFileName = active?.name ?: "Memproses unggahan…",
                    fractionOverride = frac,
                    doneBytes = doneBytes,
                    totalBytes = totalBytes,
                    speedBps = speedSum,
                    titleOverride = "Mengunggah Backup ($finishedCount/$totalCount)",
                )
            }
        }
    }

    private fun publishToActiveNotificationMode(ctx: Context, state: GlobalProgressState) {
        val style = ToastEngine.config.value.style
        val meta = state.formattedMeta()
        val msg = if (state.activeFileName.isNotBlank()) state.activeFileName else meta
        if (style == ToastStyle.NATIVE || !ToastEngine.isAppInForeground) {
            postNativeProgressNotif(ctx, state, meta)
            return
        }
        cancelNativeProgressNotif(ctx)
        if (toastDismissedByUser && state.status == GlobalTaskStatus.RUNNING) return
        ToastEngine.showProgress(
            title = state.title,
            message = msg,
            progress = state.fraction,
            progressMeta = meta,
            kind = when (state.kind) {
                GlobalTaskKind.BACKUP -> ToastKind.TRANSFER
                GlobalTaskKind.DELETE -> ToastKind.WARNING
                GlobalTaskKind.SCAN -> ToastKind.INFO
            },
            actions = listOf(
                ToastAction(
                    label = if (state.routeTarget == "transfers") "Riwayat" else "Tinjau",
                    tag = "global_progress_open_btn",
                    routeTarget = state.routeTarget,
                ),
            ),
            routeHint = state.routeTarget,
            ctx = ctx,
        )
    }

    private fun postNativeProgressNotif(ctx: Context, state: GlobalProgressState, meta: String) {
        runCatching {
            ensureAlertsChannel(ctx)
            val intent = Intent(ctx, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(ToastEngine.EXTRA_NAV_ROUTE, state.routeTarget)
            }
            val pi = PendingIntent.getActivity(
                ctx,
                7821,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val body = if (state.activeFileName.isNotBlank()) "${state.activeFileName} • $meta" else meta
            val notif = NotificationCompat.Builder(ctx, ALERTS_CHANNEL)
                .setSmallIcon(
                    when (state.kind) {
                        GlobalTaskKind.BACKUP -> android.R.drawable.stat_sys_upload
                        GlobalTaskKind.DELETE -> android.R.drawable.ic_menu_delete
                        GlobalTaskKind.SCAN -> android.R.drawable.ic_menu_search
                    },
                )
                .setContentTitle(state.title)
                .setContentText(body)
                .setProgress(100, state.percent, state.fraction <= 0f)
                .setOngoing(state.status == GlobalTaskStatus.RUNNING)
                .setOnlyAlertOnce(true)
                .setContentIntent(pi)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build()
            ctx.getSystemService(NotificationManager::class.java).notify(PROGRESS_NOTIF_ID, notif)
        }
    }

    private fun cancelNativeProgressNotif(ctx: Context) {
        runCatching {
            ctx.getSystemService(NotificationManager::class.java).cancel(PROGRESS_NOTIF_ID)
        }
    }
}
