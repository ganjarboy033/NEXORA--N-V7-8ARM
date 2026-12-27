package com.nexoracloud.app.data

import android.Manifest
import android.app.Application
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class MediaItem(
    val id: Long,
    val uri: Uri,
    val name: String,
    val mime: String,
    val dateMs: Long,
    val size: Long,
    val isVideo: Boolean,
    val bucket: String,
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
)

data class NewMediaDetectedEvent(
    val eventId: Long = System.nanoTime(),
    val newMedia: List<MediaItem> = emptyList(),
    val newOtherFiles: List<LocalDeviceFile> = emptyList(),
) {
    val photoCount: Int get() = newMedia.count { !it.isVideo }
    val videoCount: Int get() = newMedia.count { it.isVideo }
    val fileCount: Int get() = newOtherFiles.size
    val totalCount: Int get() = newMedia.size + newOtherFiles.size

    fun formatTitle(): String = when {
        photoCount > 0 && videoCount == 0 && fileCount == 0 -> "$photoCount foto baru ditemukan"
        videoCount > 0 && photoCount == 0 && fileCount == 0 -> "$videoCount video baru ditemukan"
        fileCount > 0 && photoCount == 0 && videoCount == 0 -> "$fileCount file baru ditemukan"
        photoCount > 0 && videoCount > 0 && fileCount == 0 ->
            "${photoCount + videoCount} media baru ditemukan ($photoCount foto, $videoCount video)"
        else -> "$totalCount media & file baru ditemukan"
    }

    fun formatMessage(): String {
        val names = (newMedia.map { it.name } + newOtherFiles.map { it.name }).take(2)
        val preview = names.joinToString(", ")
        return when {
            newMedia.isNotEmpty() && preview.isNotBlank() -> "$preview • Langsung masuk ke Foto & Galeri"
            newMedia.isNotEmpty() -> "Langsung ditambahkan ke Foto & Galeri"
            preview.isNotBlank() -> "$preview • Ketuk Lihat untuk membuka"
            else -> "Berkas baru terdeteksi di penyimpanan perangkat"
        }
    }
}

fun mediaPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= 34 -> arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
    )
    Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

fun hasMediaAccess(ctx: Context): Boolean {
    fun granted(p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED
    return when {
        Build.VERSION.SDK_INT >= 33 ->
            (granted(Manifest.permission.READ_MEDIA_IMAGES) || granted(Manifest.permission.READ_MEDIA_VIDEO)) ||
                (Build.VERSION.SDK_INT >= 34 && granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED))
        else -> granted(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
}

object MediaRepository {
    /** Membaca foto & video perangkat dari MediaStore (urut terbaru). */
    suspend fun load(ctx: Context): List<MediaItem> = withContext(Dispatchers.IO) {
        val out = ArrayList<MediaItem>()
        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.MIME_TYPE,
            MediaStore.Files.FileColumns.DATE_MODIFIED,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.Files.FileColumns.MEDIA_TYPE,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.VideoColumns.DURATION,
            MediaStore.MediaColumns.WIDTH,
            MediaStore.MediaColumns.HEIGHT,
        )
        val selection = if (Build.VERSION.SDK_INT >= 29) {
            "${MediaStore.Files.FileColumns.MEDIA_TYPE} IN (?, ?) AND ${MediaStore.Files.FileColumns.SIZE} > 0 AND ${MediaStore.MediaColumns.IS_PENDING} = 0"
        } else {
            "${MediaStore.Files.FileColumns.MEDIA_TYPE} IN (?, ?) AND ${MediaStore.Files.FileColumns.SIZE} > 0"
        }
        val args = arrayOf(
            MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE.toString(),
            MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString(),
        )
        runCatching {
            ctx.contentResolver.query(
                MediaStore.Files.getContentUri("external"),
                projection, selection, args,
                "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC",
            )?.use { c ->
                val iId = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val iName = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val iMime = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MIME_TYPE)
                val iDate = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_MODIFIED)
                val iSize = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.SIZE)
                val iType = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MEDIA_TYPE)
                val iBucket = c.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                val iDur = c.getColumnIndex(MediaStore.Video.VideoColumns.DURATION)
                val iWidth = c.getColumnIndex(MediaStore.MediaColumns.WIDTH)
                val iHeight = c.getColumnIndex(MediaStore.MediaColumns.HEIGHT)
                while (c.moveToNext()) {
                    val id = c.getLong(iId)
                    val video = c.getInt(iType) == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
                    val base = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    out += MediaItem(
                        id = id,
                        uri = ContentUris.withAppendedId(base, id),
                        name = c.getString(iName) ?: "media_$id",
                        mime = c.getString(iMime) ?: "",
                        dateMs = c.getLong(iDate) * 1000L,
                        size = c.getLong(iSize),
                        isVideo = video,
                        bucket = c.getString(iBucket) ?: "Lainnya",
                        durationMs = if (video && iDur >= 0) c.getLong(iDur).coerceAtLeast(0L) else 0L,
                        width = if (iWidth >= 0) c.getInt(iWidth).coerceAtLeast(0) else 0,
                        height = if (iHeight >= 0) c.getInt(iHeight).coerceAtLeast(0) else 0,
                    )
                }
            }
        }
        out
    }
}

class NexoraViewModel(app: Application) : AndroidViewModel(app) {
    var media by mutableStateOf<List<MediaItem>>(emptyList()); private set
    var loading by mutableStateOf(false); private set
    var newlyDetectedHighlightIds by mutableStateOf<Set<Long>>(emptySet()); private set
    var newlyDetectedHighlightNonce by mutableStateOf(0); private set

    private val scanMutex = Mutex()
    private var hasBaseline = false
    private var knownMediaIds: Set<Long> = emptySet()
    private var knownOtherFileIds: Set<Long> = emptySet()

    private val _newMediaEvents = MutableSharedFlow<NewMediaDetectedEvent>(extraBufferCapacity = 8)
    val newMediaEvents: SharedFlow<NewMediaDetectedEvent> = _newMediaEvents.asSharedFlow()

    fun highlightNewMediaIds(ids: Set<Long>) {
        if (ids.isEmpty()) return
        newlyDetectedHighlightIds = ids
        newlyDetectedHighlightNonce++
    }

    fun refresh() {
        viewModelScope.launch {
            scanMutex.withLock {
                loading = true
                try {
                    val ctx = getApplication<Application>()
                    val loaded = MediaRepository.load(ctx)
                    val otherFiles = loadNonMediaFiles(ctx)
                    media = loaded
                    knownMediaIds = loaded.mapTo(HashSet(loaded.size)) { it.id }
                    knownOtherFileIds = otherFiles.mapTo(HashSet(otherFiles.size)) { it.id }
                    hasBaseline = true
                    loading = false
                    withContext(Dispatchers.IO) {
                        val magicMap = loaded.mapNotNull { m ->
                            MagicBytesInspector.getCachedLocal(m.id, m.size)?.let { m.id to it }
                        }.toMap()
                        runCatching { com.nexoracloud.app.Graph.indexDb.upsertLocalItems(loaded, magicMap) }
                    }
                } finally {
                    loading = false
                }
            }
        }
    }

    /**
     * Memindai perubahan MediaStore secara senyap (tanpa spinner loading) ketika aplikasi sedang dibuka.
     * Jika ditemukan foto/video/berkas baru setelah baseline awal terbentuk, daftar galeri langsung
     * diperbarui dan event notifikasi dipancarkan.
     */
    fun detectNewMediaSilently(notifyIfDetected: Boolean = true) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            if (!hasMediaAccess(ctx)) return@launch
            scanMutex.withLock {
                val loaded = MediaRepository.load(ctx)
                val otherFiles = loadNonMediaFiles(ctx)
                if (!hasBaseline) {
                    media = loaded
                    knownMediaIds = loaded.mapTo(HashSet(loaded.size)) { it.id }
                    knownOtherFileIds = otherFiles.mapTo(HashSet(otherFiles.size)) { it.id }
                    hasBaseline = true
                    return@withLock
                }

                val hidden = runCatching { com.nexoracloud.app.Graph.safeRegistry.hiddenLocalIds() }.getOrDefault(emptySet())
                val newMedia = loaded.filter { it.id !in knownMediaIds && it.id !in hidden }
                val newOtherFiles = otherFiles.filter { it.id !in knownOtherFileIds && it.id !in hidden }

                knownMediaIds = loaded.mapTo(HashSet(loaded.size)) { it.id }
                knownOtherFileIds = otherFiles.mapTo(HashSet(otherFiles.size)) { it.id }

                if (loaded != media) {
                    media = loaded
                    if (newMedia.isNotEmpty()) {
                        withContext(Dispatchers.IO) {
                            val magicMap = newMedia.mapNotNull { m ->
                                MagicBytesInspector.getCachedLocal(m.id, m.size)?.let { m.id to it }
                            }.toMap()
                            runCatching { com.nexoracloud.app.Graph.indexDb.upsertLocalItems(newMedia, magicMap) }
                        }
                    }
                }

                if (notifyIfDetected && (newMedia.isNotEmpty() || newOtherFiles.isNotEmpty())) {
                    _newMediaEvents.tryEmit(
                        NewMediaDetectedEvent(
                            newMedia = newMedia,
                            newOtherFiles = newOtherFiles,
                        ),
                    )
                }
            }
        }
    }

    private suspend fun loadNonMediaFiles(ctx: Context): List<LocalDeviceFile> =
        runCatching {
            LocalFilesRepository.loadNonMediaFiles(ctx)
        }.getOrDefault(emptyList())

    fun removeLocalIds(ids: Set<Long>) {
        if (ids.isEmpty()) return
        media = media.filterNot { it.id in ids }
        knownMediaIds = knownMediaIds - ids
        knownOtherFileIds = knownOtherFileIds - ids
        newlyDetectedHighlightIds = newlyDetectedHighlightIds - ids
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                com.nexoracloud.app.Graph.indexDb.removeItems(
                    ids.map { com.nexoracloud.app.data.index.NexoraIndexDb.localItemKey(it) },
                )
            }
        }
    }
}

object ThumbCache {
    private fun budgetKb(): Int =
        ((Runtime.getRuntime().maxMemory() / 1024L) / PerformanceRuntime.config.cacheBudgetDivisor()).toInt()
            .coerceAtLeast(6 * 1024)

    private val cache = object : LruCache<String, Bitmap>(budgetKb()) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    fun syncBudget() {
        runCatching { cache.resize(budgetKb()) }
    }

    fun get(key: String): Bitmap? = cache.get(key)
    fun clear() = cache.evictAll()

    @Suppress("DEPRECATION")
    suspend fun load(ctx: Context, item: MediaItem, px: Int): Bitmap? {
        val key = "${item.id}:$px"
        cache.get(key)?.let { return it }
        val bmp = withContext(Dispatchers.IO) {
            val settings = runCatching { SettingsStore.getCached(ctx) }.getOrNull()
            val crisp = PerformanceRuntime.config.highResGridThumbs &&
                com.nexoracloud.app.util.ImageQualityManager.crispGridThumbs(settings)
            val autoRotate = com.nexoracloud.app.util.ImageQualityManager.exifAutoRotate(settings)
            val thumb = runCatching {
                if (Build.VERSION.SDK_INT >= 29) {
                    ctx.contentResolver.loadThumbnail(item.uri, Size(px, px), null)
                } else if (item.isVideo) {
                    MediaStore.Video.Thumbnails.getThumbnail(ctx.contentResolver, item.id, MediaStore.Video.Thumbnails.MINI_KIND, null)
                } else {
                    MediaStore.Images.Thumbnails.getThumbnail(ctx.contentResolver, item.id, MediaStore.Images.Thumbnails.MINI_KIND, null)
                }
            }.getOrNull()
            val tooSmall = !item.isVideo && thumb != null &&
                kotlin.math.max(thumb.width, thumb.height) < (px * 0.65f).toInt() &&
                (item.width <= 0 || kotlin.math.max(item.width, item.height) >= px)
            if (!item.isVideo && (thumb == null || (crisp && tooSmall))) {
                com.nexoracloud.app.util.ImageQualityManager.decodeUriThumbFallback(ctx, item.uri, px, autoRotate) ?: thumb
            } else {
                thumb
            }
        }
        if (bmp != null) cache.put(key, bmp)
        return bmp
    }
}
