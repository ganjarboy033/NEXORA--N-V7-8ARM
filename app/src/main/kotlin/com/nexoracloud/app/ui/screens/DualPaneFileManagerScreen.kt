package com.nexoracloud.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SelectAll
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.nexoracloud.app.data.CloudGalleryStore
import com.nexoracloud.app.data.DualPaneArchiveHelper
import com.nexoracloud.app.data.DualPaneBookmark
import com.nexoracloud.app.data.DualPaneBookmarkStore
import com.nexoracloud.app.data.DualPaneEntry
import com.nexoracloud.app.data.DualPaneRepository
import com.nexoracloud.app.data.FileLocateRequest
import com.nexoracloud.app.data.GallerySource
import com.nexoracloud.app.data.LocalRootOption
import com.nexoracloud.app.data.SettingsStore
import com.nexoracloud.app.data.SmartFallbackMatch
import com.nexoracloud.app.data.blinkHighlight
import com.nexoracloud.app.ui.components.DualPaneBookmarksDialog
import com.nexoracloud.app.ui.components.DualPaneMassAction
import com.nexoracloud.app.ui.components.DualPaneMassActionDialog
import com.nexoracloud.app.ui.components.DualPanePropertiesDialog
import com.nexoracloud.app.ui.components.GlassSurface
import com.nexoracloud.app.ui.theme.Nx
import com.nexoracloud.app.util.mimeFromName
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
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
    var showMassActionMenu by remember { mutableStateOf(false) }
    var propertiesTarget by remember { mutableStateOf<List<DualPaneEntry>?>(null) }
    var showBookmarksDialog by remember { mutableStateOf(false) }
    var bookmarks by remember { mutableStateOf(DualPaneBookmarkStore.list(ctx)) }

    val leftListState = rememberLazyListState()
    val rightListState = rememberLazyListState()

    fun loadPane(pane: PaneState, force: Boolean = false, onLoaded: (() -> Unit)? = null) {
        scope.launch {
            pane.loading = true
            pane.errorMsg = null
            try {
                val list = DualPaneRepository.listFolder(ctx, settings, pane.source, pane.folder, forceRefresh = force)
                pane.entries = list
                pane.visibleLimit = 120
                pane.selectedIds = pane.selectedIds.intersect(list.mapTo(HashSet()) { it.id })
                onLoaded?.invoke()
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (err: Throwable) {
                pane.errorMsg = err.message ?: "Gagal memuat folder"
            } finally {
                pane.loading = false
            }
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
                    try {
                        val found = DualPaneRepository.findSmartFallbackMatch(ctx, settings, req)
                        if (found != null) {
                            fallbackMatchDialog = found
                        } else {
                            Toast.makeText(ctx, "File tidak ditemukan di lokasi lama maupun hasil pencarian metadata.", Toast.LENGTH_LONG).show()
                        }
                    } finally {
                        busyLabel = null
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

    BackHandler(enabled = activeSelectedEntries.isNotEmpty()) {
        activePane.selectedIds = emptySet()
    }

    fun runAction(label: String, block: suspend () -> String) {
        scope.launch {
            busyLabel = label
            try {
                val msg = block()
                Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
                leftPane.selectedIds = emptySet()
                rightPane.selectedIds = emptySet()
                loadPane(leftPane, force = leftPane.source != GallerySource.LOCAL)
                loadPane(rightPane, force = rightPane.source != GallerySource.LOCAL)
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (err: Throwable) {
                Toast.makeText(ctx, err.message ?: "Operasi gagal", Toast.LENGTH_LONG).show()
            } finally {
                busyLabel = null
            }
        }
    }

    suspend fun resolveLocalUriForEntry(entry: DualPaneEntry): Pair<Uri, String> {
        val file: File = if (entry.source == GallerySource.LOCAL) {
            entry.localFile ?: error("Berkas lokal tidak ditemukan")
        } else {
            val ci = entry.cloudItem ?: error("Item cloud tidak valid")
            CloudGalleryStore.cacheOffline(ctx, settings, ci)
        }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        val mime = entry.mime.ifBlank { mimeFromName(entry.name) }.ifBlank { "*/*" }
        return uri to mime
    }

    fun executeMassAction(action: DualPaneMassAction) {
        val items = activeSelectedEntries
        if (items.isEmpty()) return
        when (action) {
            DualPaneMassAction.COPY -> {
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
            DualPaneMassAction.MOVE -> {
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
            DualPaneMassAction.LINK -> {
                val links = items.joinToString("\n") { DualPaneBookmarkStore.buildShareLink(settings, it) }
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Nexora Links", links))
                Toast.makeText(ctx, "${items.size} tautan/path disalin ke clipboard", Toast.LENGTH_SHORT).show()
            }
            DualPaneMassAction.RENAME -> {
                if (items.size == 1) {
                    val entry = items.first()
                    renameText = entry.name
                    renameTarget = activeIsLeft to entry
                }
            }
            DualPaneMassAction.DELETE -> {
                confirmDeleteTarget = activeIsLeft to items
            }
            DualPaneMassAction.COMPRESS -> {
                val first = items.first()
                zipNameText = first.name.substringBeforeLast('.').ifBlank { "arsip_nexora" }
                zipDialogTarget = activeIsLeft to items
            }
            DualPaneMassAction.PROPERTIES -> {
                propertiesTarget = items
            }
            DualPaneMassAction.ADD_BOOKMARK -> {
                val targetFolder = if (items.size == 1 && items.first().isDirectory) items.first().fullPath else activePane.folder
                val label = if (items.size == 1 && items.first().isDirectory) items.first().name
                else targetFolder.substringAfterLast('/').ifBlank { activePane.source.displayName }
                bookmarks = DualPaneBookmarkStore.add(ctx, label, activePane.source, targetFolder)
                Toast.makeText(ctx, "Ditambahkan ke bookmark: $label", Toast.LENGTH_SHORT).show()
            }
            DualPaneMassAction.OPEN_WITH -> {
                val entry = items.firstOrNull() ?: return
                if (entry.isDirectory || items.size != 1) return
                scope.launch {
                    busyLabel = "Menyiapkan ${entry.name}…"
                    try {
                        val (uri, mime) = resolveLocalUriForEntry(entry)
                        val intent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, mime)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        ctx.startActivity(Intent.createChooser(intent, "Buka dengan").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (e: Throwable) {
                        Toast.makeText(ctx, e.message ?: "Tidak ada aplikasi untuk membuka berkas ini", Toast.LENGTH_LONG).show()
                    } finally {
                        busyLabel = null
                    }
                }
            }
            DualPaneMassAction.SHARE -> {
                if (items.any { it.isDirectory }) return
                scope.launch {
                    busyLabel = "Menyiapkan berkas untuk dibagikan…"
                    try {
                        val resolved = items.map { resolveLocalUriForEntry(it) }
                        val intent = if (resolved.size == 1) {
                            val (uri, mime) = resolved.first()
                            Intent(Intent.ACTION_SEND).apply {
                                type = mime
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                        } else {
                            val uris = ArrayList<Uri>(resolved.map { it.first })
                            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                                type = "*/*"
                                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                        }
                        ctx.startActivity(Intent.createChooser(intent, "Bagikan ${items.size} file").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (e: Throwable) {
                        Toast.makeText(ctx, e.message ?: "Gagal membagikan berkas", Toast.LENGTH_LONG).show()
                    } finally {
                        busyLabel = null
                    }
                }
            }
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
                modifier = Modifier.size(48.dp).testTag("dp_bookmarks_btn"),
                shape = CircleShape,
                onClick = {
                    bookmarks = DualPaneBookmarkStore.list(ctx)
                    showBookmarksDialog = true
                },
            ) {
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Bookmarks, "Buka bookmark", tint = t.accent, modifier = Modifier.size(20.dp))
                }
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
                    onOpenMassActions = { activeIsLeft = true; showMassActionMenu = true },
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
                    onOpenMassActions = { activeIsLeft = false; showMassActionMenu = true },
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
                    onOpenMassActions = { activeIsLeft = true; showMassActionMenu = true },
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
                    onOpenMassActions = { activeIsLeft = false; showMassActionMenu = true },
                )
            }
        }

        // Bilah Bawah: bertransformasi ke Toolbar Seleksi saat mode seleksi aktif
        val hasSel = activeSelectedEntries.isNotEmpty()
        val canUnzip = activeSelectedEntries.size == 1 && !activeSelectedEntries.first().isDirectory &&
            activeSelectedEntries.first().name.endsWith(".zip", ignoreCase = true)
        GlassSurface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            shape = RoundedCornerShape(18.dp),
            strong = true,
        ) {
            if (hasSel) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("dp_selection_toolbar"),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .clip(CircleShape)
                            .background(t.accent.copy(alpha = 0.18f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text(
                            "${activeSelectedEntries.size} dipilih",
                            color = t.accent,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 11.5.sp,
                        )
                    }
                    ActionDockButton(Icons.Rounded.SelectAll, "Pilih Semua", activePane.entries.isNotEmpty(), tag = "dp_sel_all") {
                        activePane.selectedIds = activePane.entries.mapTo(HashSet()) { it.id }
                    }
                    ActionDockButton(Icons.Rounded.Flip, "Balik", activePane.entries.isNotEmpty(), tag = "dp_sel_invert") {
                        val allIds = activePane.entries.mapTo(HashSet()) { it.id }
                        activePane.selectedIds = allIds - activePane.selectedIds
                    }
                    ActionDockButton(Icons.Rounded.MoreHoriz, "Aksi", true, tag = "dp_sel_actions") {
                        showMassActionMenu = true
                    }
                    ActionDockButton(Icons.Rounded.Close, "Batal", true, tag = "dp_sel_cancel") {
                        activePane.selectedIds = emptySet()
                    }
                }
            } else {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ActionDockButton(Icons.Rounded.ContentCopy, "Salin", hasSel) { executeMassAction(DualPaneMassAction.COPY) }
                    ActionDockButton(Icons.AutoMirrored.Rounded.DriveFileMove, "Pindah", hasSel) { executeMassAction(DualPaneMassAction.MOVE) }
                    ActionDockButton(Icons.Rounded.DriveFileRenameOutline, "Nama", activeSelectedEntries.size == 1) { executeMassAction(DualPaneMassAction.RENAME) }
                    ActionDockButton(Icons.Rounded.Delete, "Hapus", hasSel) { executeMassAction(DualPaneMassAction.DELETE) }
                    ActionDockButton(Icons.Rounded.FolderZip, "ZIP", hasSel) { executeMassAction(DualPaneMassAction.COMPRESS) }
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
    }

    if (showMassActionMenu && activeSelectedEntries.isNotEmpty()) {
        DualPaneMassActionDialog(
            selected = activeSelectedEntries,
            targetLabel = oppositePane.source.displayName,
            onDismiss = { showMassActionMenu = false },
            onAction = { executeMassAction(it) },
        )
    }

    propertiesTarget?.let { entries ->
        DualPanePropertiesDialog(
            entries = entries,
            onDismiss = { propertiesTarget = null },
        )
    }

    if (showBookmarksDialog) {
        DualPaneBookmarksDialog(
            bookmarks = bookmarks,
            onDismiss = { showBookmarksDialog = false },
            onSelect = { bm ->
                activePane.source = bm.source
                activePane.folder = bm.folderPath
                activePane.selectedIds = emptySet()
                loadPane(activePane, force = false)
            },
            onRemove = { bm ->
                bookmarks = DualPaneBookmarkStore.remove(ctx, bm.id)
            },
        )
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
    onOpenMassActions: () -> Unit,
) {
    val t = Nx.tokens
    val haptics = LocalHapticFeedback.current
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
            else -> {
                val curPaged by rememberUpdatedState(paged)
                val curPane by rememberUpdatedState(pane)
                val curListState by rememberUpdatedState(listState)
                val curOpenMassActions by rememberUpdatedState(onOpenMassActions)
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .pointerInput(pane.source, pane.folder) {
                            awaitPointerEventScope {
                                while (true) {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val downTime = System.currentTimeMillis()
                                    val touchSlop = viewConfiguration.touchSlop
                                    var isLongPress = false
                                    while (true) {
                                        val remaining = viewConfiguration.longPressTimeoutMillis - (System.currentTimeMillis() - downTime)
                                        if (remaining <= 0L) {
                                            isLongPress = true
                                            break
                                        }
                                        val ev = withTimeoutOrNull(remaining) { awaitPointerEvent(PointerEventPass.Initial) }
                                        if (ev == null) {
                                            isLongPress = true
                                            break
                                        }
                                        val ch = ev.changes.firstOrNull { it.id == down.id }
                                        if (ch == null || !ch.pressed) break
                                        val dx = ch.position.x - down.position.x
                                        val dy = ch.position.y - down.position.y
                                        if (dx * dx + dy * dy > touchSlop * touchSlop) {
                                            // Geser cepat sebelum long-press -> scroll daftar biasa
                                            break
                                        }
                                    }
                                    if (!isLongPress) continue
                                    val list = curPaged
                                    val visStart = curListState.layoutInfo.visibleItemsInfo
                                    val anchorInfo = visStart.firstOrNull {
                                        down.position.y >= it.offset && down.position.y <= it.offset + it.size
                                    }
                                    val anchorIdx = anchorInfo?.index ?: -1
                                    val anchorEntry = list.getOrNull(anchorIdx) ?: continue

                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onActivate()
                                    val baseSelected = curPane.selectedIds
                                    val wasAlreadySelected = anchorEntry.id in baseSelected
                                    if (!wasAlreadySelected) {
                                        curPane.selectedIds = baseSelected + anchorEntry.id
                                    }

                                    var hasDragged = false
                                    var lastRangeIdx = anchorIdx
                                    while (true) {
                                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                                        val ch = ev.changes.firstOrNull { it.id == down.id }
                                        if (ch == null || !ch.pressed) {
                                            ch?.consume()
                                            break
                                        }
                                        ch.consume()
                                        val dx = ch.position.x - down.position.x
                                        val dy = ch.position.y - down.position.y
                                        if (!hasDragged && dx * dx + dy * dy > touchSlop * touchSlop) {
                                            hasDragged = true
                                        }
                                        if (hasDragged && list.isNotEmpty()) {
                                            val vis = curListState.layoutInfo.visibleItemsInfo
                                            val targetIdx = vis.firstOrNull {
                                                ch.position.y >= it.offset && ch.position.y <= it.offset + it.size
                                            }?.index ?: when {
                                                vis.isEmpty() -> anchorIdx
                                                ch.position.y < vis.first().offset -> vis.first().index
                                                else -> vis.last().index
                                            }
                                            if (targetIdx != lastRangeIdx || curPane.selectedIds.size <= baseSelected.size + 1) {
                                                lastRangeIdx = targetIdx
                                                val lo = minOf(anchorIdx, targetIdx).coerceIn(0, list.lastIndex)
                                                val hi = maxOf(anchorIdx, targetIdx).coerceIn(0, list.lastIndex)
                                                val rangeIds = (lo..hi).mapTo(HashSet()) { list[it].id }
                                                curPane.selectedIds = baseSelected + rangeIds
                                            }
                                        }
                                    }
                                    if (!hasDragged && wasAlreadySelected) {
                                        curOpenMassActions()
                                    }
                                }
                            }
                        },
                    contentPadding = PaddingValues(vertical = 4.dp, horizontal = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    itemsIndexed(
                        items = paged,
                        key = { _, it -> it.id },
                    ) { _, entry ->
                        val isSelected = entry.id in pane.selectedIds
                        val isHl = pane.highlightKey == entry.id
                        val selectionMode = pane.selectedIds.isNotEmpty()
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
                                    if (selectionMode) {
                                        pane.selectedIds = if (isSelected) pane.selectedIds - entry.id else pane.selectedIds + entry.id
                                    } else if (entry.isDirectory) {
                                        onNavigate(entry.fullPath)
                                    } else {
                                        pane.selectedIds = pane.selectedIds + entry.id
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
                            if (!entry.isDirectory || selectionMode) {
                                Icon(
                                    imageVector = if (isSelected) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                    contentDescription = "Pilih ${entry.name}",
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
}

@Composable
private fun ActionDockButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    tag: String = "",
    onClick: () -> Unit,
) {
    val t = Nx.tokens
    val tint = if (enabled) t.palette.text else t.palette.muted.copy(alpha = 0.35f)
    Column(
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .then(if (tag.isNotEmpty()) Modifier.testTag(tag) else Modifier),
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
