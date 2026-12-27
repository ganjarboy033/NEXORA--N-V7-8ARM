package com.nexoracloud.app.data

import android.content.Context
import android.net.Uri
import android.os.Environment
import com.nexoracloud.app.Graph
import com.nexoracloud.app.data.tdlib.TelegramFolderFilter
import com.nexoracloud.app.transfer.UploadRequest
import com.nexoracloud.app.util.mimeFromName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Representasi seragam satu item folder/file di Mode Dual-Pane File Manager. */
data class DualPaneEntry(
    val id: String,
    val source: GallerySource,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long = 0L,
    val dateMs: Long = 0L,
    val extension: String = "",
    val mime: String = "",
    val fullPath: String = "",
    val parentFolder: String = "",
    val localFile: File? = null,
    val cloudItem: CloudMediaItem? = null,
    val checksumHint: String = "",
)

/** Pilihan akar penyimpanan lokal (Internal, SD Card, USB OTG). */
data class LocalRootOption(
    val label: String,
    val path: String,
    val kind: String, // "internal" | "sd" | "otg"
)

object DualPaneRepository {

    /** Menemukan penyimpanan Internal, SD Card, dan USB OTG yang terpasang. */
    fun discoverLocalRoots(ctx: Context): List<LocalRootOption> {
        val out = ArrayList<LocalRootOption>()
        val seen = HashSet<String>()
        val internal = Environment.getExternalStorageDirectory()
        if (internal != null && seen.add(internal.absolutePath)) {
            out += LocalRootOption("Internal", internal.absolutePath, "internal")
        }
        runCatching {
            ctx.getExternalFilesDirs(null).filterNotNull().forEach { appDir ->
                val raw = appDir.absolutePath
                val rootPath = raw.substringBefore("/Android/data/")
                if (rootPath.isNotBlank() && rootPath != raw && seen.add(rootPath)) {
                    val lower = rootPath.lowercase(Locale.ROOT)
                    val isOtg = lower.contains("usb") || lower.contains("otg")
                    val label = if (isOtg) "USB OTG" else "SD Card"
                    out += LocalRootOption(label, rootPath, if (isOtg) "otg" else "sd")
                }
            }
        }
        return out
    }

    /** Memuat isi SATU folder saja secara lazy (tidak memuat seluruh pohon direktori sekaligus). */
    suspend fun listFolder(
        ctx: Context,
        settings: SettingsStore,
        source: GallerySource,
        folderPath: String,
        forceRefresh: Boolean = false,
    ): List<DualPaneEntry> = withContext(Dispatchers.IO) {
        if (source == GallerySource.LOCAL) {
            val targetPath = folderPath.ifBlank {
                Environment.getExternalStorageDirectory()?.absolutePath ?: "/storage/emulated/0"
            }
            val dir = File(targetPath)
            val children = runCatching { dir.listFiles()?.toList().orEmpty() }.getOrDefault(emptyList())
            val entries = children.map { f ->
                val isDir = f.isDirectory
                val ext = if (isDir) "" else f.extension.lowercase(Locale.ROOT)
                DualPaneEntry(
                    id = f.absolutePath,
                    source = GallerySource.LOCAL,
                    name = f.name,
                    isDirectory = isDir,
                    sizeBytes = if (isDir) 0L else f.length().coerceAtLeast(0L),
                    dateMs = f.lastModified(),
                    extension = ext,
                    mime = if (isDir) "" else mimeFromName(f.name),
                    fullPath = f.absolutePath,
                    parentFolder = targetPath,
                    localFile = f,
                )
            }
            return@withContext entries.sortedWith(
                compareByDescending<DualPaneEntry> { it.isDirectory }
                    .thenBy { it.name.lowercase(Locale.ROOT) },
            )
        }

        // Cloud & Telegram (TDLib): tampilkan SEMUA jenis file termasuk dokumen, APK, ZIP, kode, audio, media.
        val state = CloudGalleryStore.stateOf(source)
        if (forceRefresh || state.items.isEmpty()) {
            CloudGalleryStore.load(source, settings, force = forceRefresh)
        }
        val allItems = CloudGalleryStore.stateOf(source).items
        val normCurrent = folderPath.trim('/')
        val subDirs = LinkedHashMap<String, DualPaneEntry>()
        val files = ArrayList<DualPaneEntry>()

        for (item in allItems) {
            val itemFolder = TelegramFolderFilter.normalizeFolderPath(item.folder)
            if (normCurrent.isEmpty()) {
                if (itemFolder.isEmpty()) {
                    files += item.toDualPaneEntry(normCurrent)
                } else {
                    val top = itemFolder.substringBefore('/')
                    subDirs.putIfAbsent(top, DualPaneEntry(
                        id = "dir:$source:$top",
                        source = source,
                        name = top,
                        isDirectory = true,
                        dateMs = item.dateMs,
                        fullPath = top,
                        parentFolder = "",
                    ))
                }
            } else {
                val curLower = normCurrent.lowercase(Locale.ROOT)
                val folderLower = itemFolder.lowercase(Locale.ROOT)
                if (folderLower == curLower) {
                    files += item.toDualPaneEntry(normCurrent)
                } else if (folderLower.startsWith("$curLower/")) {
                    val rest = itemFolder.substring(normCurrent.length + 1)
                    val nextSeg = rest.substringBefore('/')
                    val nextPath = "$normCurrent/$nextSeg"
                    subDirs.putIfAbsent(nextSeg.lowercase(Locale.ROOT), DualPaneEntry(
                        id = "dir:$source:$nextPath",
                        source = source,
                        name = nextSeg,
                        isDirectory = true,
                        dateMs = item.dateMs,
                        fullPath = nextPath,
                        parentFolder = normCurrent,
                    ))
                }
            }
        }

        val sortedDirs = subDirs.values.sortedBy { it.name.lowercase(Locale.ROOT) }
        val sortedFiles = files.sortedByDescending { it.dateMs }
        sortedDirs + sortedFiles
    }

    private fun CloudMediaItem.toDualPaneEntry(parentFolder: String): DualPaneEntry {
        val ext = name.substringAfterLast('.', "").takeIf { it.length <= 8 }?.lowercase(Locale.ROOT).orEmpty()
        return DualPaneEntry(
            id = "${source.name}:$id",
            source = source,
            name = name,
            isDirectory = false,
            sizeBytes = sizeBytes,
            dateMs = dateMs,
            extension = ext,
            mime = mime.ifBlank { mimeFromName(name) },
            fullPath = listOf(folder.trim('/'), name).filter { it.isNotEmpty() }.joinToString("/"),
            parentFolder = parentFolder,
            cloudItem = this,
        )
    }

    /** Copy atau Move satu item lintas panel (Lokal↔Lokal, Lokal↔Cloud, Cloud↔Cloud). */
    suspend fun transferEntry(
        ctx: Context,
        settings: SettingsStore,
        entry: DualPaneEntry,
        targetSource: GallerySource,
        targetFolder: String,
        isMove: Boolean,
    ): String = withContext(Dispatchers.IO) {
        if (entry.source == GallerySource.LOCAL && targetSource == GallerySource.LOCAL) {
            val src = entry.localFile ?: error("Berkas lokal tidak valid")
            val destDir = File(targetFolder).apply { mkdirs() }
            val dest = File(destDir, src.name)
            if (src.absolutePath == dest.absolutePath) return@withContext "Lokasi sama"
            if (src.isDirectory) {
                if (isMove && src.renameTo(dest)) return@withContext "Folder dipindahkan"
                src.copyRecursively(dest, overwrite = true)
                if (isMove) src.deleteRecursively()
                return@withContext if (isMove) "Folder dipindahkan" else "Folder disalin"
            } else {
                if (isMove && src.renameTo(dest)) return@withContext "File dipindahkan"
                src.copyTo(dest, overwrite = true)
                if (isMove) src.delete()
                return@withContext if (isMove) "File dipindahkan" else "File disalin"
            }
        }

        if (entry.source == GallerySource.LOCAL && targetSource != GallerySource.LOCAL) {
            val src = entry.localFile ?: error("Berkas lokal tidak valid")
            if (src.isDirectory) error("Pilih file atau kompres ke ZIP terlebih dahulu untuk upload folder")
            val targetName = transferTargetFromGallerySource(targetSource)
            Graph.transfers.uploadNow(
                UploadRequest(
                    uri = Uri.fromFile(src),
                    name = src.name,
                    folder = targetFolder.trim('/'),
                    chatId = settings.cloudChatId,
                    size = src.length(),
                    target = targetName,
                    mime = mimeFromName(src.name),
                ),
            )
            if (isMove) src.delete()
            return@withContext if (isMove) "Diunggah & dihapus dari asal" else "Berhasil diunggah ke ${targetSource.displayName}"
        }

        if (entry.source != GallerySource.LOCAL && targetSource == GallerySource.LOCAL) {
            val ci = entry.cloudItem ?: error("Item cloud tidak valid")
            val cached = CloudGalleryStore.cacheOffline(ctx, settings, ci)
            val destDir = File(targetFolder).apply { mkdirs() }
            val dest = File(destDir, ci.name)
            cached.copyTo(dest, overwrite = true)
            if (isMove) {
                CloudFileManager.deleteCloudItems(ctx, settings, listOf(ci))
            }
            return@withContext if (isMove) "Diunduh & dihapus dari cloud" else "Berhasil diunduh ke Lokal"
        }

        // Cloud -> Cloud
        val ci = entry.cloudItem ?: error("Item cloud tidak valid")
        if (entry.source == targetSource) {
            val res = CloudFileManager.moveOrCopyCloudItems(
                ctx = ctx,
                settings = settings,
                items = listOf(ci),
                targetFolder = targetFolder.trim('/'),
                isCopy = !isMove,
            )
            if (res.failed > 0 && res.succeeded == 0) {
                error(res.errors.firstOrNull() ?: "Operasi gagal")
            }
        } else {
            // Lintas cloud berbeda: stream lewat cache sementara -> unggah ke tujuan -> bersihkan
            val cached = CloudGalleryStore.cacheOffline(ctx, settings, ci)
            Graph.transfers.uploadNow(
                UploadRequest(
                    uri = Uri.fromFile(cached),
                    name = ci.name,
                    folder = targetFolder.trim('/'),
                    chatId = settings.cloudChatId,
                    size = cached.length(),
                    target = transferTargetFromGallerySource(targetSource),
                    mime = ci.mime.ifBlank { mimeFromName(ci.name) },
                ),
            )
            if (isMove) {
                CloudFileManager.deleteCloudItems(ctx, settings, listOf(ci))
            }
        }
        if (isMove) "Berhasil dipindahkan ke ${targetSource.displayName}" else "Berhasil disalin ke ${targetSource.displayName}"
    }

    /** Rename satu file atau folder. */
    suspend fun renameEntry(
        ctx: Context,
        settings: SettingsStore,
        entry: DualPaneEntry,
        newName: String,
    ): String = withContext(Dispatchers.IO) {
        val clean = DeviceTagManager.sanitizeSegment(newName).ifBlank { error("Nama tidak boleh kosong") }
        if (entry.source == GallerySource.LOCAL) {
            val src = entry.localFile ?: error("Berkas lokal tidak valid")
            val dest = File(src.parentFile, clean)
            if (!src.renameTo(dest)) error("Gagal mengganti nama")
            return@withContext "Nama diubah ke $clean"
        }
        val ci = entry.cloudItem ?: error("Item cloud tidak valid")
        val res = CloudFileManager.renameCloudItems(ctx, settings, listOf(ci), clean)
        if (res.failed > 0 && res.succeeded == 0) error(res.errors.firstOrNull() ?: "Gagal ganti nama")
        "Nama diubah ke $clean"
    }

    /** Hapus satu file atau folder. */
    suspend fun deleteEntry(
        ctx: Context,
        settings: SettingsStore,
        entry: DualPaneEntry,
    ): String = withContext(Dispatchers.IO) {
        if (entry.source == GallerySource.LOCAL) {
            val src = entry.localFile ?: error("Berkas lokal tidak valid")
            val ok = if (src.isDirectory) src.deleteRecursively() else src.delete()
            if (!ok) error("Gagal menghapus")
            return@withContext "Berhasil dihapus"
        }
        val ci = entry.cloudItem ?: error("Item cloud tidak valid")
        val res = CloudFileManager.deleteCloudItems(ctx, settings, listOf(ci))
        if (res.failed > 0 && res.succeeded == 0) error(res.errors.firstOrNull() ?: "Gagal menghapus")
        "Berhasil dihapus"
    }

    /** Smart Fallback Search: cari kandidat file berdasarkan SHA-256, ukuran, MIME, id, dan timestamp. */
    suspend fun findSmartFallbackMatch(
        ctx: Context,
        settings: SettingsStore,
        req: FileLocateRequest,
    ): SmartFallbackMatch? = withContext(Dispatchers.IO) {
        val candidates = ArrayList<SmartFallbackMatch>()
        if (req.source == GallerySource.LOCAL) {
            val rootDir = File(
                req.folderPath.takeIf { it.startsWith("/") }
                    ?: Environment.getExternalStorageDirectory()?.absolutePath
                    ?: "/storage/emulated/0",
            )
            val start = if (rootDir.isDirectory) rootDir.parentFile ?: rootDir else rootDir
            val queue = ArrayDeque<Pair<File, Int>>()
            queue.add(start to 0)
            var visited = 0
            while (queue.isNotEmpty() && visited < 400) {
                val (dir, depth) = queue.removeFirst()
                val list = runCatching { dir.listFiles().orEmpty() }.getOrDefault(emptyArray())
                for (f in list) {
                    if (f.isDirectory && depth < 3) {
                        queue.add(f to depth + 1)
                    } else if (f.isFile) {
                        visited++
                        val score = scoreMatch(
                            req = req,
                            candName = f.name,
                            candId = f.absolutePath,
                            candSize = f.length(),
                            candMime = mimeFromName(f.name),
                            candTs = f.lastModified(),
                            shaCompute = {
                                if (req.checksumSha256.isNotBlank() && f.length() == req.sizeBytes && f.length() < 80L * 1024L * 1024L) {
                                    sha256File(f)
                                } else ""
                            },
                        )
                        if (score.first >= 45) {
                            candidates += SmartFallbackMatch(
                                source = GallerySource.LOCAL,
                                entryName = f.name,
                                entryFolder = f.parentFile?.absolutePath.orEmpty(),
                                entryId = f.absolutePath,
                                sizeBytes = f.length(),
                                mime = mimeFromName(f.name),
                                timestampMs = f.lastModified(),
                                score = score.first,
                                reason = score.second,
                            )
                        }
                    }
                }
            }
        } else {
            val state = CloudGalleryStore.stateOf(req.source)
            if (state.items.isEmpty()) CloudGalleryStore.load(req.source, settings, force = true)
            for (item in CloudGalleryStore.stateOf(req.source).items) {
                val score = scoreMatch(
                    req = req,
                    candName = item.name,
                    candId = item.id,
                    candSize = item.sizeBytes,
                    candMime = item.mime.ifBlank { mimeFromName(item.name) },
                    candTs = item.dateMs,
                    shaCompute = { "" },
                )
                if (score.first >= 45) {
                    candidates += SmartFallbackMatch(
                        source = req.source,
                        entryName = item.name,
                        entryFolder = item.folder,
                        entryId = item.id,
                        sizeBytes = item.sizeBytes,
                        mime = item.mime.ifBlank { mimeFromName(item.name) },
                        timestampMs = item.dateMs,
                        score = score.first,
                        reason = score.second,
                    )
                }
            }
        }
        candidates.maxByOrNull { it.score }
    }

    private fun scoreMatch(
        req: FileLocateRequest,
        candName: String,
        candId: String,
        candSize: Long,
        candMime: String,
        candTs: Long,
        shaCompute: () -> String,
    ): Pair<Int, String> {
        var score = 0
        val reasons = ArrayList<String>()
        if (req.fileId.isNotBlank() && req.fileId == candId) {
            score += 90
            reasons += "ID file sama"
        }
        if (req.sizeBytes > 0L && req.sizeBytes == candSize) {
            score += 40
            reasons += "ukuran sama"
        }
        if (req.mime.isNotBlank() && req.mime.equals(candMime, ignoreCase = true)) {
            score += 15
            reasons += "tipe MIME sama"
        }
        if (req.timestampMs > 0L && kotlin.math.abs(req.timestampMs - candTs) <= 120_000L) {
            score += 15
            reasons += "waktu berdekatan"
        }
        if (req.fileName.isNotBlank() && req.fileName.equals(candName, ignoreCase = true)) {
            score += 35
            reasons += "nama file sama"
        }
        if (req.checksumSha256.isNotBlank() && req.sizeBytes == candSize) {
            val candSha = runCatching { shaCompute() }.getOrDefault("")
            if (candSha.isNotBlank() && candSha.equals(req.checksumSha256, ignoreCase = true)) {
                score += 80
                reasons += "hash SHA-256 identik"
            }
        }
        return score to reasons.joinToString(", ").ifBlank { "metadata mirip" }
    }

    private fun sha256File(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { inp ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = inp.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}

/**
 * Helper ZIP & UNZIP streaming hemat memori (aman dari OutOfMemoryError & Zip Slip).
 * Untuk konteks Cloud: unduh ke cache sementara -> zip/unzip -> unggah kembali -> hapus cache di finally.
 */
object DualPaneArchiveHelper {

    suspend fun zipEntries(
        ctx: Context,
        settings: SettingsStore,
        entries: List<DualPaneEntry>,
        archiveName: String,
        targetSource: GallerySource,
        targetFolder: String,
    ): String = withContext(Dispatchers.IO) {
        val safeBase = archiveName.removeSuffix(".zip").ifBlank { "arsip_nexora" }
        val finalZipName = "$safeBase.zip"
        val tmpRoot = File(ctx.cacheDir, "nx_zip_${System.nanoTime()}").apply { mkdirs() }
        val outZipFile = if (targetSource == GallerySource.LOCAL) {
            File(File(targetFolder).apply { mkdirs() }, finalZipName)
        } else {
            File(tmpRoot, finalZipName)
        }
        try {
            ZipOutputStream(BufferedOutputStream(FileOutputStream(outZipFile), 16 * 1024)).use { zos ->
                for (entry in entries) {
                    if (entry.source == GallerySource.LOCAL) {
                        val f = entry.localFile ?: continue
                        writeFileOrDirToZip(zos, f, f.parentFile?.absolutePath.orEmpty())
                    } else {
                        val ci = entry.cloudItem ?: continue
                        val cached = runCatching { CloudGalleryStore.cacheOffline(ctx, settings, ci) }.getOrNull() ?: continue
                        writeSingleFileToZip(zos, cached, ci.name)
                    }
                }
            }
            if (targetSource != GallerySource.LOCAL) {
                Graph.transfers.uploadNow(
                    UploadRequest(
                        uri = Uri.fromFile(outZipFile),
                        name = finalZipName,
                        folder = targetFolder.trim('/'),
                        chatId = settings.cloudChatId,
                        size = outZipFile.length(),
                        target = transferTargetFromGallerySource(targetSource),
                        mime = "application/zip",
                    ),
                )
            }
            "Berhasil dikompres menjadi $finalZipName"
        } finally {
            runCatching { tmpRoot.deleteRecursively() }
        }
    }

    suspend fun unzipEntry(
        ctx: Context,
        settings: SettingsStore,
        entry: DualPaneEntry,
        targetSource: GallerySource,
        targetFolder: String,
    ): String = withContext(Dispatchers.IO) {
        val tmpRoot = File(ctx.cacheDir, "nx_unzip_${System.nanoTime()}").apply { mkdirs() }
        try {
            val zipFile = if (entry.source == GallerySource.LOCAL) {
                entry.localFile ?: error("File ZIP tidak ditemukan")
            } else {
                val ci = entry.cloudItem ?: error("Item ZIP cloud tidak valid")
                CloudGalleryStore.cacheOffline(ctx, settings, ci)
            }
            val subName = entry.name.removeSuffix(".zip").ifBlank { "ekstrak" }
            val extractDir = if (targetSource == GallerySource.LOCAL) {
                File(File(targetFolder).apply { mkdirs() }, subName).apply { mkdirs() }
            } else {
                File(tmpRoot, subName).apply { mkdirs() }
            }
            val canonicalBase = extractDir.canonicalPath
            var count = 0
            ZipInputStream(BufferedInputStream(FileInputStream(zipFile), 16 * 1024)).use { zis ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val ze = zis.nextEntry ?: break
                    val outFile = File(extractDir, ze.name)
                    // Proteksi Zip Slip (cegah path traversal ../ keluar folder tujuan)
                    if (!outFile.canonicalPath.startsWith(canonicalBase)) {
                        zis.closeEntry()
                        continue
                    }
                    if (ze.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        FileOutputStream(outFile).use { fos ->
                            while (true) {
                                val n = zis.read(buf)
                                if (n <= 0) break
                                fos.write(buf, 0, n)
                            }
                        }
                        count++
                    }
                    zis.closeEntry()
                }
            }
            if (targetSource != GallerySource.LOCAL) {
                val targetName = transferTargetFromGallerySource(targetSource)
                val destRoot = listOf(targetFolder.trim('/'), subName).filter { it.isNotEmpty() }.joinToString("/")
                extractDir.walkTopDown().filter { it.isFile }.forEach { f ->
                    val relParent = f.parentFile?.relativeToOrNull(extractDir)?.path?.replace('\\', '/').orEmpty()
                    val remoteFolder = listOf(destRoot, relParent).filter { it.isNotEmpty() }.joinToString("/")
                    Graph.transfers.uploadNow(
                        UploadRequest(
                            uri = Uri.fromFile(f),
                            name = f.name,
                            folder = remoteFolder,
                            chatId = settings.cloudChatId,
                            size = f.length(),
                            target = targetName,
                            mime = mimeFromName(f.name),
                        ),
                    )
                }
            }
            "Berhasil mengekstrak $count file ke $subName"
        } finally {
            runCatching { tmpRoot.deleteRecursively() }
        }
    }

    private fun writeFileOrDirToZip(zos: ZipOutputStream, f: File, rootPath: String) {
        if (f.isDirectory) {
            f.listFiles()?.forEach { child -> writeFileOrDirToZip(zos, child, rootPath) }
            return
        }
        val rel = f.absolutePath.removePrefix(rootPath).trimStart('/', '\\').ifBlank { f.name }
        writeSingleFileToZip(zos, f, rel)
    }

    private fun writeSingleFileToZip(zos: ZipOutputStream, file: File, entryName: String) {
        val buf = ByteArray(16 * 1024)
        zos.putNextEntry(ZipEntry(entryName))
        BufferedInputStream(FileInputStream(file), 16 * 1024).use { inp ->
            while (true) {
                val n = inp.read(buf)
                if (n <= 0) break
                zos.write(buf, 0, n)
            }
        }
        zos.closeEntry()
    }
}
