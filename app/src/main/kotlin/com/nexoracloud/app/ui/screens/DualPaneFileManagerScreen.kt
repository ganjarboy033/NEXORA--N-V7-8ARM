package com.nexoracloud.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Splitscreen
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexoracloud.app.data.DualPaneArchiveHelper
import com.nexoracloud.app.data.DualPaneEntry
import com.nexoracloud.app.data.DualPaneRepository
import com.nexoracloud.app.data.FileLocateRequest
import com.nexoracloud.app.data.GallerySource
import com.nexoracloud.app.data.LocalRootOption
import com.nexoracloud.app.data.SettingsStore
import com.nexoracloud.app.data.SmartFallbackMatch
import com.nexoracloud.app.data.blinkHighlight
import com.nexoracloud.app.ui.components.GlassSurface
import com.nexoracloud.app.ui.theme.Nx
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private class PaneState(
    initialSource: GallerySource,
    initialFolder: String = "",
) {
    var source by mutableStateOf(initialSource)
    var folder by mutableStateOf(initialFolder)
    var entries by mutableStateOf<List<DualPaneEntry>>(emptyList())
    var loading by mutableStateOf(false)
    var errorMsg by mutableStateOf<String?>(null)
    var selectedIds by mutableStateOf<Set<String>>(emptySet())
    var highlightKey by mutableStateOf<String?>(null)
    var highlightNonce by mutableIntStateOf(0)
    var visibleLimit by mutableIntStateOf(120)
}

@Composable
fun DualPaneFileManagerScreen(
    settings: SettingsStore,
    padding: PaddingValues,
    initialLeftSource: GallerySource = GallerySource.LOCAL,
    initialRightSource: GallerySource = GallerySource.TELEGRAM,
    locateRequest: FileLocateRequest? = null,
    onLocateConsumed: () -> Unit = {},
    onBack: () -> Unit,
) {
    val t = Nx.tokens
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val localRoots = remember(ctx) { DualPaneRepository.discoverLocalRoots(ctx) }
    val defaultLocalPath = localRoots.firstOrNull()?.path ?: "/storage/emulated/0"

    val leftPane = remember {
        PaneState(
            initialSource = initialLeftSource,
            initialFolder = if (initialLeftSource == GallerySource.LOCAL) defaultLocalPath else "",
        )
    }
    val rightPane = remember {
        PaneState(
            initialSource = initialRightSource,
            initialFolder = if (initialRightSource == GallerySource.LOCAL) defaultLocalPath else "",
        )
    }

    var activeIsLeft by remember { mutableStateOf(false) }
    var stackedLayout by remember { mutableStateOf(false) } // Default: kiri-kanan berdampingan
    var busyLabel by remember { mutableStateOf<String?>(null) }

    var renameTarget by remember { mutableStateOf<Pair<Boolean, DualPaneEntry>?>(null) }
    var renameText by remember { mutableStateOf("") }
    var confirmDeleteTarget by remember { mutableStateOf<Pair<Boolean, List<DualPaneEntry>>?>(null) }
    var zipDialogTarget by remember { mutableStateOf<Pair<Boolean, List<DualPaneEntry>>?>(null) }
    var zipNameText by remember { mutableStateOf("arsip_nexora") }
    var fallbackMatchDialog by remember { mutableStateOf<SmartFallbackMatch?>(null) }

    val leftListState = rememberLazyListState()
    val rightListState = rememberLazyListState()

    fun loadPane(pane: PaneState, force: Boolean = false, onLoaded: (() -> Unit)? = null) {
        scope.launch {
            pane.loading = true
            pane.errorMsg = null
            runCatching {
                DualPaneRepository.listFolder(ctx, settings, pane.source, pane.folder, forceRefresh = force)
            }.onSuccess { list ->
                pane.entries = list
                pane.visibleLimit = 120
                pane.selectedIds = pane.selectedIds.intersect(list.map { it.id }.toSet())
                onLoaded?.invoke()
            }.onFailure { err ->
                pane.errorMsg = err.message ?: "Gagal memuat folder"
            }
            pane.loading = false
        }
    }

    LaunchedEffect(Unit) {
        loadPane(leftPane)
        loadPane(rightPane)
    }

    // Auto-Locate + Highlight 5 detik + Smart Fallback Search jika file tidak ditemukan di path lama
    LaunchedEffect(locateRequest?.requestId) {
        val req = locateRequest ?: return@LaunchedEffect
        val targetPane = if (req.source == GallerySource.LOCAL) leftPane else rightPane
        val targetListState = if (req.source == GallerySource.LOCAL) leftListState else rightListState
        activeIsLeft = req.source == GallerySource.LOCAL
        targetPane.source = req.source
        targetPane.folder = when {
            req.source == GallerySource.LOCAL && req.folderPath.startsWith("/") -> req.folderPath
            req.source == GallerySource.LOCAL -> defaultLocalPath
            else -> req.folderPath.trim('/')
        }
        onLocateConsumed()
        loadPane(targetPane, force = true) {
            val matchIdx = targetPane.entries.indexOfFirst { e ->
                (req.fileName.isNotBlank() && e.name.equals(req.fileName, ignoreCase = true)) ||
                    (req.fileId.isNotBlank() && (e.id == req.fileId || e.cloudItem?.id == req.fileId))
            }
            if (matchIdx >= 0) {
                val targetEntry = targetPane.entries[matchIdx]
                if (matchIdx >= targetPane.visibleLimit) targetPane.visibleLimit = matchIdx + 40
                targetPane.highlightKey = targetEntry.id
                targetPane.highlightNonce++
                scope.launch { targetListState.animateScrollToItem(matchIdx) }
            } else {
                // Smart Fallback Search (nama berubah atau dipindah)
                scope.launch {
                    busyLabel = "Mencari file dengan metadata serupa…"
                    val found = DualPaneRepository.findSmartFallbackMatch(ctx, settings, req)
                    busyLabel = null
                    if (found != null) {
                        fallbackMatchDialog = found
                    } else {
                        Toast.makeText(ctx, "File tidak ditemukan di lokasi lama maupun hasil pencarian metadata.", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    val activePane = if (activeIsLeft) leftPane else rightPane
    val oppositePane = if (activeIsLeft) rightPane else leftPane
    val activeSelectedEntries = remember(activePane.entries, activePane.selectedIds) {
        activePane.entries.filter { it.id in activePane.selectedIds }
    }

    fun runAction(label: String, block: suspend () -> String) {
        scope.launch {
            busyLabel = label
            runCatching { block() }
                .onSuccess { msg ->
                    Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
                    leftPane.selectedIds = emptySet()
                    rightPane.selectedIds = emptySet()
                    loadPane(leftPane, force = leftPane.source != GallerySource.LOCAL)
                    loadPane(rightPane, force = rightPane.source != GallerySource.LOCAL)
                }
                .onFailure { err ->
                    Toast.makeText(ctx, err.message ?: "Operasi gagal", Toast.LENGTH_LONG).show()
                }
            busyLabel = null
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(t.palette.bg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Header Dual-Pane
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GlassSurface(
                modifier = Modifier.size(48.dp).testTag("dp_back_btn"),
                shape = CircleShape,
                strong = true,
                onClick = onBack,
            ) {
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", tint = t.palette.text)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    "Dual-Pane File Manager",
                    color = t.palette.text,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (stackedLayout) "Mode Atas-Bawah • Lazy Load" else "Mode Kiri-Kanan • Lazy Load",
                    color = t.palette.muted,
                    fontSize = 11.sp,
                    maxLines = 1,
                )
            }
            GlassSurface(
                modifier = Modifier.size(48.dp).testTag("dp_swap_btn"),
                shape = CircleShape,
                onClick = {
                    val tmpSrc = leftPane.source
                    val tmpFld = leftPane.folder
                    leftPane.source = rightPane.source
                    leftPane.folder = rightPane.folder
                    rightPane.source = tmpSrc
                    rightPane.folder = tmpFld
                    loadPane(leftPane)
                    loadPane(rightPane)
                },
            ) {
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.SwapHoriz, "Tukar panel", tint = t.accent, modifier = Modifier.size(20.dp))
                }
            }
            GlassSurface(
                modifier = Modifier.size(48.dp).testTag("dp_layout_toggle_btn"),
                shape = CircleShape,
                onClick = { stackedLayout = !stackedLayout },
            ) {
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        if (stackedLayout) Icons.Rounded.ViewAgenda else Icons.Rounded.Splitscreen,
                        "Ubah tata letak panel",
                        tint = t.accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        if (busyLabel != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(t.accent.copy(alpha = 0.14f))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = t.accent)
                Text(busyLabel!!, color = t.palette.text, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
            }
        }

        // Area Dua Panel (Kiri-Kanan default atau Atas-Bawah)
        if (stackedLayout) {
            Column(
                Modifier.weight(1f).padding(horizontal = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PaneContainer(
                    pane = leftPane,
                    listState = leftListState,
                    active = activeIsLeft,
                    localRoots = localRoots,
                    highlightConfig = settings.fileHighlightConfig,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    onActivate = { activeIsLeft = true },
                    onSelectSource = { src, customPath ->
                        leftPane.source = src
                        leftPane.folder = customPath ?: if (src == GallerySource.LOCAL) defaultLocalPath else ""
                        leftPane.selectedIds = emptySet()
                        loadPane(leftPane, force = true)
                    },
                    onNavigate = { nextFolder ->
                        activeIsLeft = true
                        leftPane.folder = nextFolder
                        leftPane.selectedIds = emptySet()
                        loadPane(leftPane)
                    },
                    onRefresh = { loadPane(leftPane, force = true) },
                )
                PaneContainer(
                    pane = rightPane,
                    listState = rightListState,
                    active = !activeIsLeft,
                    localRoots = localRoots,
                    highlightConfig = settings.fileHighlightConfig,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    onActivate = { activeIsLeft = false },
                    onSelectSource = { src, customPath ->
                        rightPane.source = src
                        rightPane.folder = customPath ?: if (src == GallerySource.LOCAL) defaultLocalPath else ""
                        rightPane.selectedIds = emptySet()
                        loadPane(rightPane, force = true)
                    },
                    onNavigate = { nextFolder ->
                        activeIsLeft = false
                        rightPane.folder = nextFolder
                        rightPane.selectedIds = emptySet()
                        loadPane(rightPane)
                    },
                    onRefresh = { loadPane(rightPane, force = true) },
                )
            }
        } else {
            Row(
                Modifier.weight(1f).padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                PaneContainer(
                    pane = leftPane,
                    listState = leftListState,
                    active = activeIsLeft,
                    localRoots = localRoots,
                    highlightConfig = settings.fileHighlightConfig,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onActivate = { activeIsLeft = true },
                    onSelectSource = { src, customPath ->
                        leftPane.source = src
                        leftPane.folder = customPath ?: if (src == GallerySource.LOCAL) defaultLocalPath else ""
                        leftPane.selectedIds = emptySet()
                        loadPane(leftPane, force = true)
                    },
                    onNavigate = { nextFolder ->
                        activeIsLeft = true
                        leftPane.folder = nextFolder
                        leftPane.selectedIds = emptySet()
                        loadPane(leftPane)
                    },
                    onRefresh = { loadPane(leftPane, force = true) },
                )
                PaneContainer(
                    pane = rightPane,
                    listState = rightListState,
                    active = !activeIsLeft,
                    localRoots = localRoots,
                    highlightConfig = settings.fileHighlightConfig,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onActivate = { activeIsLeft = false },
                    onSelectSource = { src, customPath ->
                        rightPane.source = src
                        rightPane.folder = customPath ?: if (src == GallerySource.LOCAL) defaultLocalPath else ""
                        rightPane.selectedIds = emptySet()
                        loadPane(rightPane, force = true)
                    },
                    onNavigate = { nextFolder ->
                        activeIsLeft = false
                        rightPane.folder = nextFolder
                        rightPane.selectedIds = emptySet()
                        loadPane(rightPane)
                    },
                    onRefresh = { loadPane(rightPane, force = true) },
                )
            }
        }

        // Bilah Aksi Lintas Panel (Copy/Upload, Move, Rename, Delete, ZIP, UNZIP)
        val hasSel = activeSelectedEntries.isNotEmpty()
        val canUnzip = activeSelectedEntries.size == 1 && activeSelectedEntries.first().name.endsWith(".zip", ignoreCase = true)
        GlassSurface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            shape = RoundedCornerShape(18.dp),
            strong = true,
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ActionDockButton(Icons.Rounded.ContentCopy, "Salin", hasSel) {
                    val items = activeSelectedEntries
                    val destSrc = oppositePane.source
                    val destFolder = oppositePane.folder
                    runAction("Menyalin ${items.size} item ke ${destSrc.displayName}…") {
                        var ok = 0
                        for (it in items) {
                            DualPaneRepository.transferEntry(ctx, settings, it, destSrc, destFolder, isMove = false)
                            ok++
                        }
                        "$ok item disalin ke ${destSrc.displayName}"
                    }
                }
                ActionDockButton(Icons.AutoMirrored.Rounded.DriveFileMove, "Pindah", hasSel) {
                    val items = activeSelectedEntries
                    val destSrc = oppositePane.source
                    val destFolder = oppositePane.folder
                    runAction("Memindahkan ${items.size} item ke ${destSrc.displayName}…") {
                        var ok = 0
                        for (it in items) {
                            DualPaneRepository.transferEntry(ctx, settings, it, destSrc, destFolder, isMove = true)
                            ok++
                        }
                        "$ok item dipindahkan ke ${destSrc.displayName}"
                    }
                }
                ActionDockButton(Icons.Rounded.DriveFileRenameOutline, "Nama", activeSelectedEntries.size == 1) {
                    val entry = activeSelectedEntries.first()
                    renameText = entry.name
                    renameTarget = activeIsLeft to entry
                }
                ActionDockButton(Icons.Rounded.Delete, "Hapus", hasSel) {
                    confirmDeleteTarget = activeIsLeft to activeSelectedEntries
                }
                ActionDockButton(Icons.Rounded.FolderZip, "ZIP", hasSel) {
                    val first = activeSelectedEntries.first()
                    zipNameText = first.name.substringBeforeLast('.').ifBlank { "arsip_nexora" }
                    zipDialogTarget = activeIsLeft to activeSelectedEntries
                }
                ActionDockButton(Icons.Rounded.Unarchive, "Unzip", canUnzip) {
                    val entry = activeSelectedEntries.first()
                    val destSrc = activePane.source
                    val destFolder = activePane.folder
                    runAction("Mengekstrak ${entry.name}…") {
                        DualPaneArchiveHelper.unzipEntry(ctx, settings, entry, destSrc, destFolder)
                    }
                }
            }
        }
    }

    // Dialog Rename
    renameTarget?.let { (_, entry) ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Ganti Nama", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    label = { Text("Nama baru") },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val target = renameText.trim()
                    renameTarget = null
                    if (target.isNotEmpty()) {
                        runAction("Mengganti nama…") {
                            DualPaneRepository.renameEntry(ctx, settings, entry, target)
                        }
                    }
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Batal") } },
        )
    }

    // Dialog Konfirmasi Hapus
    confirmDeleteTarget?.let { (_, items) ->
        AlertDialog(
            onDismissRequest = { confirmDeleteTarget = null },
            title = { Text("Hapus ${items.size} item?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    if (items.size == 1) "Hapus '${items.first().name}' dari ${items.first().source.displayName}?"
                    else "Hapus ${items.size} item terpilih secara permanen?",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteTarget = null
                    runAction("Menghapus ${items.size} item…") {
                        var ok = 0
                        for (it in items) {
                            DualPaneRepository.deleteEntry(ctx, settings, it)
                            ok++
                        }
                        "$ok item dihapus"
                    }
                }) { Text("Hapus", color = Color(0xFFEF4444)) }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteTarget = null }) { Text("Batal") } },
        )
    }

    // Dialog ZIP
    zipDialogTarget?.let { (_, items) ->
        AlertDialog(
            onDismissRequest = { zipDialogTarget = null },
            title = { Text("Kompres ke .ZIP", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "${items.size} item akan dikompres ke folder aktif (${activePane.source.displayName}).",
                        fontSize = 12.5.sp,
                    )
                    OutlinedTextField(
                        value = zipNameText,
                        onValueChange = { zipNameText = it },
                        singleLine = true,
                        label = { Text("Nama arsip (tanpa .zip)") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val name = zipNameText.trim()
                    val destSrc = activePane.source
                    val destFolder = activePane.folder
                    zipDialogTarget = null
                    runAction("Mengompres ${items.size} item menjadi .zip…") {
                        DualPaneArchiveHelper.zipEntries(ctx, settings, items, name, destSrc, destFolder)
                    }
                }) { Text("Kompres") }
            },
            dismissButton = { TextButton(onClick = { zipDialogTarget = null }) { Text("Batal") } },
        )
    }

    // Dialog Konfirmasi Smart Fallback Search (Anti-Lost File)
    fallbackMatchDialog?.let { match ->
        val folderLabel = match.entryFolder.ifBlank { "/" }
        AlertDialog(
            onDismissRequest = { fallbackMatchDialog = null },
            title = { Text("File Ditemukan di Lokasi Baru", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "File tidak ditemukan di lokasi lama. Ditemukan file dengan ciri sama: " +
                        "${match.entryName} di $folderLabel (${match.reason}). Apakah ini file yang Anda maksud?",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        fallbackMatchDialog = null
                        val pane = if (match.source == GallerySource.LOCAL) leftPane else rightPane
                        val ls = if (match.source == GallerySource.LOCAL) leftListState else rightListState
                        activeIsLeft = match.source == GallerySource.LOCAL
                        pane.source = match.source
                        pane.folder = match.entryFolder
                        loadPane(pane) {
                            val idx = pane.entries.indexOfFirst {
                                it.id == match.entryId || it.name.equals(match.entryName, ignoreCase = true)
                            }
                            if (idx >= 0) {
                                if (idx >= pane.visibleLimit) pane.visibleLimit = idx + 40
                                pane.highlightKey = pane.entries[idx].id
                                pane.highlightNonce++
                                scope.launch { ls.animateScrollToItem(idx) }
                            }
                        }
                    },
                    modifier = Modifier.testTag("fallback_confirm_btn"),
                ) { Text("Buka & Sorot") }
            },
            dismissButton = {
                TextButton(onClick = { fallbackMatchDialog = null }) { Text("Batal") }
            },
        )
    }
}

@Composable
private fun PaneContainer(
    pane: PaneState,
    listState: androidx.compose.foundation.lazy.LazyListState,
    active: Boolean,
    localRoots: List<LocalRootOption>,
    highlightConfig: com.nexoracloud.app.data.FileHighlightConfig,
    modifier: Modifier = Modifier,
    onActivate: () -> Unit,
    onSelectSource: (GallerySource, String?) -> Unit,
    onNavigate: (String) -> Unit,
    onRefresh: () -> Unit,
) {
    val t = Nx.tokens
    var menuExpanded by remember { mutableStateOf(false) }

    val paged = remember(pane.entries, pane.visibleLimit) {
        if (pane.entries.size <= pane.visibleLimit) pane.entries else pane.entries.subList(0, pane.visibleLimit)
    }
    val nearEnd by remember(listState, paged.size, pane.entries.size) {
        derivedStateOf {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = listState.layoutInfo.totalItemsCount
            paged.size < pane.entries.size && total > 0 && last >= total - 15
        }
    }
    LaunchedEffect(nearEnd, pane.entries.size) {
        if (nearEnd) {
            pane.visibleLimit = (pane.visibleLimit + 100).coerceAtMost(pane.entries.size)
        }
    }

    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(t.palette.surface.copy(alpha = if (t.isDark) 0.92f else 0.96f))
            .border(
                width = if (active) 1.5.dp else 1.dp,
                color = if (active) t.accent.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.10f),
                shape = shape,
            )
            .clickable { onActivate() },
    ) {
        // Baris pilih penyimpanan + refresh
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (active) t.accent.copy(alpha = 0.12f) else t.palette.variant.copy(alpha = 0.5f))
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { menuExpanded = true }
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        pane.source.displayName,
                        color = t.palette.text,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(Icons.Rounded.KeyboardArrowDown, "Pilih penyimpanan", tint = t.palette.muted, modifier = Modifier.size(16.dp))
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    localRoots.forEach { lr ->
                        DropdownMenuItem(
                            text = { Text("Lokal • ${lr.label}") },
                            onClick = {
                                menuExpanded = false
                                onSelectSource(GallerySource.LOCAL, lr.path)
                            },
                        )
                    }
                    GallerySource.entries.filter { it != GallerySource.LOCAL }.forEach { gs ->
                        DropdownMenuItem(
                            text = { Text(gs.displayName) },
                            onClick = {
                                menuExpanded = false
                                onSelectSource(gs, "")
                            },
                        )
                    }
                }
            }
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable { onRefresh() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Refresh, "Muat ulang", tint = t.palette.text, modifier = Modifier.size(16.dp))
            }
        }

        // Baris breadcrumb path + tombol naik folder
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val canGoUp = if (pane.source == GallerySource.LOCAL) {
                pane.folder.count { it == '/' } > 1
            } else {
                pane.folder.isNotBlank()
            }
            if (canGoUp) {
                Box(
                    Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(t.palette.variant.copy(alpha = 0.7f))
                        .clickable {
                            val parent = if (pane.source == GallerySource.LOCAL) {
                                pane.folder.substringBeforeLast('/', "/storage/emulated/0").ifBlank { "/" }
                            } else {
                                pane.folder.trim('/').substringBeforeLast('/', "")
                            }
                            onNavigate(parent)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.ArrowUpward, "Naik folder", tint = t.accent, modifier = Modifier.size(14.dp))
                }
            }
            Text(
                text = pane.folder.ifBlank { "/" },
                color = t.palette.muted,
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (pane.selectedIds.isNotEmpty()) {
                Text(
                    "${pane.selectedIds.size}✓",
                    color = t.accent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.5.sp,
                )
            }
        }
        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

        // Daftar file lazy-loaded
        when {
            pane.loading -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = t.accent)
            }
            pane.errorMsg != null -> Box(Modifier.weight(1f).fillMaxWidth().padding(10.dp), contentAlignment = Alignment.Center) {
                Text(pane.errorMsg!!, color = Color(0xFFF87171), fontSize = 11.5.sp)
            }
            paged.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth().padding(10.dp), contentAlignment = Alignment.Center) {
                Text("Folder kosong", color = t.palette.muted, fontSize = 12.sp)
            }
            else -> LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 4.dp, horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                itemsIndexed(
                    items = paged,
                    key = { _, it -> it.id },
                ) { _, entry ->
                    val isSelected = entry.id in pane.selectedIds
                    val isHl = pane.highlightKey == entry.id
                    val rowShape = RoundedCornerShape(10.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .blinkHighlight(
                                active = isHl,
                                config = highlightConfig,
                                shape = rowShape,
                                durationMs = 5_000L,
                                key = "${entry.id}:${pane.highlightNonce}",
                            )
                            .clip(rowShape)
                            .background(
                                when {
                                    isSelected -> t.accent.copy(alpha = 0.20f)
                                    else -> Color.Transparent
                                },
                            )
                            .clickable {
                                onActivate()
                                if (entry.isDirectory) {
                                    onNavigate(entry.fullPath)
                                } else {
                                    pane.selectedIds = if (isSelected) pane.selectedIds - entry.id else pane.selectedIds + entry.id
                                }
                            }
                            .padding(horizontal = 6.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = iconForEntry(entry),
                            contentDescription = entry.name,
                            tint = if (entry.isDirectory) Color(0xFFFBBF24) else t.accent,
                            modifier = Modifier.size(18.dp),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                entry.name,
                                color = t.palette.text,
                                fontWeight = FontWeight.Medium,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                metaLine(entry),
                                color = t.palette.muted,
                                fontSize = 9.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (!entry.isDirectory) {
                            Icon(
                                imageVector = if (isSelected) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                contentDescription = "Pilih",
                                tint = if (isSelected) t.accent else t.palette.muted.copy(alpha = 0.55f),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionDockButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val t = Nx.tokens
    val tint = if (enabled) t.palette.text else t.palette.muted.copy(alpha = 0.35f)
    Column(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, label, tint = if (enabled) t.accent else tint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.height(1.dp))
        Text(label, color = tint, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

private fun iconForEntry(entry: DualPaneEntry): ImageVector {
    if (entry.isDirectory) return Icons.Rounded.Folder
    val ext = entry.extension
    return when {
        ext == "apk" -> Icons.Rounded.Android
        ext in setOf("zip", "rar", "7z", "tar", "gz") -> Icons.Rounded.FolderZip
        ext == "pdf" -> Icons.Rounded.PictureAsPdf
        ext in setOf("kt", "java", "py", "js", "ts", "json", "xml", "html", "css", "sh", "md") -> Icons.Rounded.Code
        entry.mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "heic") -> Icons.Rounded.Image
        entry.mime.startsWith("video/") || ext in setOf("mp4", "mkv", "mov", "webm") -> Icons.Rounded.VideoFile
        entry.mime.startsWith("audio/") || ext in setOf("mp3", "m4a", "wav", "ogg", "flac") -> Icons.Rounded.AudioFile
        else -> Icons.AutoMirrored.Rounded.InsertDriveFile
    }
}

private fun metaLine(entry: DualPaneEntry): String {
    if (entry.isDirectory) return "Folder"
    val sizeLabel = formatBytesCompact(entry.sizeBytes)
    val dateLabel = if (entry.dateMs > 0L) {
        SimpleDateFormat("dd/MM/yy", Locale.US).format(Date(entry.dateMs))
    } else ""
    val extLabel = entry.extension.uppercase(Locale.ROOT)
    return listOf(sizeLabel, extLabel, dateLabel).filter { it.isNotEmpty() }.joinToString(" • ")
}

private fun formatBytesCompact(bytes: Long): String = when {
    bytes >= 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> "${bytes / 1024L} KB"
    else -> "$bytes B"
}
