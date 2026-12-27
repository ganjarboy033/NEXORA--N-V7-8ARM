package com.nexoracloud.app.data

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** Mode warna efek highlight kedip-kedip saat Auto-Locate file. */
enum class FileHighlightMode(
    val id: String,
    val label: String,
    val subtitle: String,
    val previewColor: Color,
) {
    RGB(
        id = "rgb",
        label = "Mode RGB",
        subtitle = "Pelangi berjalan & berdenyut halus",
        previewColor = Color(0xFFFF3CAC),
    ),
    NEON_PURPLE(
        id = "neon_purple",
        label = "Neon Ungu",
        subtitle = "Selaras tema utama Nexora Cloud",
        previewColor = Color(0xFFA855F7),
    ),
    GOLD(
        id = "gold",
        label = "Kuning Emas",
        subtitle = "Kontras tinggi di latar gelap",
        previewColor = Color(0xFFFACC15),
    ),
    CYAN(
        id = "cyan",
        label = "Hijau Cyan",
        subtitle = "Tajam, segar & nyaman di mata",
        previewColor = Color(0xFF06E5C8),
    ),
    CUSTOM(
        id = "custom",
        label = "Warna Kustom",
        subtitle = "Pilih warna favorit atau geser spektrum hue",
        previewColor = Color(0xFF38BDF8),
    ),
    ;

    companion object {
        fun fromId(id: String?): FileHighlightMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: NEON_PURPLE
    }
}

/** Konfigurasi efek highlight file yang disimpan di SettingsStore. */
data class FileHighlightConfig(
    val enabled: Boolean = true,
    val mode: FileHighlightMode = FileHighlightMode.NEON_PURPLE,
    val customColorArgb: Long = 0xFF38BDF8L,
) {
    val customColor: Color
        get() = Color(customColorArgb.toInt())

    fun primaryColor(): Color = when (mode) {
        FileHighlightMode.RGB -> Color(0xFFFF3CAC)
        FileHighlightMode.NEON_PURPLE -> Color(0xFFA855F7)
        FileHighlightMode.GOLD -> Color(0xFFFACC15)
        FileHighlightMode.CYAN -> Color(0xFF06E5C8)
        FileHighlightMode.CUSTOM -> customColor
    }
}

/** Permintaan Auto-Locate file lintas notifikasi, Riwayat Transfer, atau Dual-Pane FM. */
data class FileLocateRequest(
    val requestId: Long = System.nanoTime(),
    val source: GallerySource,
    val folderPath: String = "",
    val fileName: String = "",
    val fileId: String = "",
    val sizeBytes: Long = 0L,
    val checksumSha256: String = "",
    val mime: String = "",
    val timestampMs: Long = 0L,
    val localPathOrUri: String = "",
    val preferDualPane: Boolean = true,
)

/** Kandidat file hasil Smart Fallback Search saat file tidak lagi ditemukan di lokasi lama. */
data class SmartFallbackMatch(
    val source: GallerySource,
    val entryName: String,
    val entryFolder: String,
    val entryId: String,
    val sizeBytes: Long,
    val mime: String,
    val timestampMs: Long,
    val score: Int,
    val reason: String,
)

/** Bus komunikasi global untuk memicu Auto-Locate file dari Notifikasi maupun Riwayat Transfer. */
object FileLocateBus {
    private val _events = MutableSharedFlow<FileLocateRequest>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    @Volatile
    private var pending: FileLocateRequest? = null

    fun emit(request: FileLocateRequest) {
        pending = request
        _events.tryEmit(request)
    }

    fun consumePending(): FileLocateRequest? {
        val cur = pending
        pending = null
        return cur
    }
}

private val RgbRainbow = listOf(
    Color(0xFFFF3CAC),
    Color(0xFF784BA0),
    Color(0xFF2B86C5),
    Color(0xFF06E5C8),
    Color(0xFFFACC15),
    Color(0xFFFF6B35),
    Color(0xFFFF3CAC),
)

/**
 * Modifier highlight border/glow kedip-kedip otomatis selama [durationMs] (default 5 detik)
 * lalu berhenti dan memudar lembut tanpa memblokir interaksi pengguna.
 */
fun Modifier.blinkHighlight(
    active: Boolean,
    config: FileHighlightConfig,
    shape: Shape,
    durationMs: Long = 5_000L,
    key: Any? = null,
): Modifier = composed {
    if (!active || !config.enabled) return@composed this

    var alive by remember(key, active) { mutableStateOf(true) }
    LaunchedEffect(key, active, durationMs) {
        alive = true
        delay(durationMs)
        alive = false
    }
    if (!alive) return@composed this

    val inf = rememberInfiniteTransition(label = "file_highlight")
    val pulse by inf.animateFloat(
        initialValue = 0.22f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 420, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "hl_pulse",
    )
    val phase by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "hl_phase",
    )

    if (config.mode == FileHighlightMode.RGB) {
        val rotated = remember(phase, pulse) {
            val shift = (phase * (RgbRainbow.size - 1)).toInt().coerceIn(0, RgbRainbow.size - 2)
            buildList {
                for (i in 0 until RgbRainbow.size) {
                    add(RgbRainbow[(i + shift) % RgbRainbow.size].copy(alpha = (0.35f + 0.65f * pulse).coerceIn(0f, 1f)))
                }
            }
        }
        val glow = RgbRainbow[((phase * (RgbRainbow.size - 1)).toInt()) % RgbRainbow.size]
        this
            .shadow(
                elevation = (2f + 10f * pulse).dp,
                shape = shape,
                ambientColor = glow.copy(alpha = 0.55f * pulse),
                spotColor = glow.copy(alpha = 0.75f * pulse),
            )
            .border(width = (1.5f + 1.5f * pulse).dp, brush = Brush.linearGradient(rotated), shape = shape)
    } else {
        val base = config.primaryColor()
        this
            .shadow(
                elevation = (2f + 10f * pulse).dp,
                shape = shape,
                ambientColor = base.copy(alpha = 0.5f * pulse),
                spotColor = base.copy(alpha = 0.72f * pulse),
            )
            .border(
                width = (1.5f + 1.5f * pulse).dp,
                color = base.copy(alpha = (0.30f + 0.70f * pulse).coerceIn(0f, 1f)),
                shape = shape,
            )
    }
}

/** Mengonversi target string transfer (`telegram`, `gdrive`, dll.) ke [GallerySource]. */
fun gallerySourceFromTransferTarget(target: String): GallerySource = when (target.trim().lowercase()) {
    "telegram", "tg" -> GallerySource.TELEGRAM
    "gdrive", "google_drive", "drive" -> GallerySource.GOOGLE_DRIVE
    "github", "gh" -> GallerySource.GITHUB
    "webdav" -> GallerySource.WEBDAV
    "ftp", "sftp", "ftp_sftp", "ftps" -> GallerySource.FTP_SFTP
    "s3", "r2" -> GallerySource.S3
    "dropbox" -> GallerySource.DROPBOX
    "local", "lokal" -> GallerySource.LOCAL
    else -> GallerySource.TELEGRAM
}

/** Mengonversi [GallerySource] ke target string transfer untuk UploadRequest / CloudFileManager. */
fun transferTargetFromGallerySource(source: GallerySource): String = when (source) {
    GallerySource.LOCAL -> "local"
    GallerySource.TELEGRAM -> "telegram"
    GallerySource.GOOGLE_DRIVE -> "gdrive"
    GallerySource.GITHUB -> "github"
    GallerySource.WEBDAV -> "webdav"
    GallerySource.FTP_SFTP -> "ftp"
    GallerySource.S3 -> "s3"
    GallerySource.DROPBOX -> "dropbox"
}
