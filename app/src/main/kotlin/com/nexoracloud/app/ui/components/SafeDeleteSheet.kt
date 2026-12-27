package com.nexoracloud.app.ui.components

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.nexoracloud.app.Graph
import com.nexoracloud.app.data.CloudGalleryStore
import com.nexoracloud.app.data.DeviceTagManager
import com.nexoracloud.app.data.GallerySource
import com.nexoracloud.app.data.MagicBytesInspector
import com.nexoracloud.app.data.SettingsStore
import com.nexoracloud.app.data.gallerySourceFromTransferTarget
import com.nexoracloud.app.data.sync.CopyLocation
import com.nexoracloud.app.data.sync.SafeDeleteTarget
import com.nexoracloud.app.data.sync.SyncCategory
import com.nexoracloud.app.data.sync.SyncedFileEntry
import com.nexoracloud.app.transfer.TransferStatus
import com.nexoracloud.app.transfer.UploadRequest
import com.nexoracloud.app.ui.screens.CloudThumb
import com.nexoracloud.app.ui.theme.Nx
import com.nexoracloud.app.util.GlobalTaskProgressManager
import com.nexoracloud.app.util.humanSize
import kotlinx.coroutines.launch

private val SafeGreen = Color(0xFF10B981)
private val WarnAmber = Color(0xFFF59E0B)
private val CloudBlue = Color(0xFF0EA5E9)
private val DangerRed = Color(0xFFEF4444)

/**
 * Dialog / Bottom Sheet Glass UI gelap "Aman Dihapus" (1 dialog dengan 2 Tab):
 * - Tab 1: Aman Dihapus (X) — berkas >= 2 salinan dengan opsi radio Lokal / Cloud / Semua.
 * - Tab 2: Tunggal / Belum Aman (Y) — badge akurat ("Hanya di Cloud" vs "Belum Ter-backup (Hanya di Lokal)"),
 *   checkbox per thumbnail, tombol Backup / Unggah langsung (tetap menjaga state dialog),
 *   dan proteksi tegas saat hapus permanen.
 * - Dialog pengaman tombol Kembali & tap luar: "Tutup Tinjauan Hapus?".
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SafeDeleteSheet(
    entries: List<SyncedFileEntry>,
    settings: SettingsStore,
    initialTarget: SafeDeleteTarget? = null,
    onDismiss: () -> Unit,
    onExecute: (SafeDeleteTarget) -> Unit,
    onExecuteEntries: ((List<SyncedFileEntry>, SafeDeleteTarget) -> Unit)? = null,
    onRequestTelegramLogin: (() -> Unit)? = null,
) {
    if (entries.isEmpty()) {
        onDismiss()
        return
    }
    val t = Nx.tokens
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    val state = remember { SafeDeleteSessionState(entries, initialTarget) }
    LaunchedEffect(entries) {
        state.syncIncomingEntries(entries)
    }

    // Pantau antrean transfer agar file lokal yang baru selesai di-backup otomatis pindah ke Tab 1
    val transfers by Graph.transfers.transfers.collectAsState()
    LaunchedEffect(transfers, state.activeBackupMap) {
        if (state.activeBackupMap.isEmpty()) return@LaunchedEffect
        val doneEntries = state.activeBackupMap.entries.mapNotNull { (trId, entryId) ->
            val tr = transfers.firstOrNull { it.id == trId } ?: return@mapNotNull null
            if (tr.status == TransferStatus.DONE) Triple(trId, entryId, tr)
            else if (tr.status == TransferStatus.FAILED || tr.status == TransferStatus.CANCELED) Triple(trId, entryId, tr)
            else null
        }
        if (doneEntries.isEmpty()) return@LaunchedEffect
        var nextMap = state.activeBackupMap
        doneEntries.forEach { (trId, entryId, tr) ->
            nextMap = nextMap - trId
            if (tr.status == TransferStatus.DONE) {
                val existing = state.entries.firstOrNull { it.entryId == entryId }
                val localItem = existing?.previewLocal
                if (existing != null && localItem != null) {
                    val src = gallerySourceFromTransferTarget(tr.target)
                    val refreshed = CloudGalleryStore.stateOf(src).items.firstOrNull {
                        it.name.equals(tr.savedDisplayName.ifBlank { tr.name }, ignoreCase = true) ||
                            (it.sizeBytes > 0L && it.sizeBytes == localItem.size)
                    }
                    val cloudLoc = CopyLocation(
                        source = src,
                        itemKey = "uploaded_${tr.id}",
                        cloudItem = refreshed,
                        detail = tr.remoteFolderPath.ifBlank { src.displayName },
                    )
                    state.applyUpdatedEntry(
                        existing.copy(
                            category = SyncCategory.SAFE_IN_CLOUD,
                            matchMethod = "Baru Di-backup",
                            locations = existing.locations + cloudLoc,
                        ),
                    )
                }
            }
        }
        state.activeBackupMap = nextMap
    }

    val safeList = state.safeEntries
    val singleList = state.singleEntries

    fun dispatchExecute(targets: List<SyncedFileEntry>, target: SafeDeleteTarget) {
        if (targets.isEmpty()) return
        onDismiss()
        if (onExecuteEntries != null) {
            onExecuteEntries(targets, target)
        } else {
            onExecute(target)
        }
    }

    Dialog(
        onDismissRequest = {
            if (state.showUploadSheet) state.showUploadSheet = false
            else if (state.showSinglePermanentWarning) state.showSinglePermanentWarning = false
            else if (state.showExitConfirm) state.showExitConfirm = false
            else state.showExitConfirm = true
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        BackHandler {
            when {
                state.showUploadSheet -> state.showUploadSheet = false
                state.showSinglePermanentWarning -> state.showSinglePermanentWarning = false
                state.showExitConfirm -> state.showExitConfirm = false
                else -> state.showExitConfirm = true
            }
        }

        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.62f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { state.showExitConfirm = true },
            contentAlignment = Alignment.BottomCenter,
        ) {
            AnimatedVisibility(
                visible = true,
                enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 5 },
                exit = fadeOut(tween(140)),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .widthIn(max = 580.dp)
                        .heightIn(max = 760.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { /* cegah tap di dalam dialog memicu outside touch */ }
                        .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xF5191627),
                                    Color(0xFA120F1D),
                                ),
                            ),
                        )
                        .border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                        )
                        .navigationBarsPadding()
                        .testTag("safe_delete_sheet_root"),
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                    ) {
                        // Drag handle visual
                        Box(
                            Modifier
                                .align(Alignment.CenterHorizontally)
                                .width(40.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.22f)),
                        )
                        Spacer(Modifier.height(10.dp))

                        // Header
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            val headerSafe = safeList.isNotEmpty() && singleList.isEmpty()
                            Box(
                                Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background((if (headerSafe) SafeGreen else WarnAmber).copy(alpha = 0.16f))
                                    .border(1.dp, (if (headerSafe) SafeGreen else WarnAmber).copy(alpha = 0.35f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    if (headerSafe) Icons.Rounded.Shield else Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = if (headerSafe) SafeGreen else WarnAmber,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Tinjauan Aman Dihapus",
                                    color = Color(0xFFF8F6FF),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 17.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "${state.entries.size} berkas ditinjau • Lokal & Cloud dipisahkan",
                                    color = Color(0xFFB5AECE),
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Box(
                                Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable { state.showExitConfirm = true }
                                    .testTag("safe_delete_close_btn"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.Close, "Tutup tinjauan", tint = Color(0xFFC4BEDB), modifier = Modifier.size(20.dp))
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        // 2 TAB: Aman Dihapus (X) | Tunggal / Belum Aman (Y)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White.copy(alpha = 0.06f))
                                .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(16.dp))
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            SafeDeleteTabButton(
                                label = "Aman Dihapus (${safeList.size})",
                                selected = state.activeTab == SafeDeleteTab.SAFE_MULTI_COPY,
                                activeColor = SafeGreen,
                                tag = "safe_delete_tab_safe",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    state.activeTab = SafeDeleteTab.SAFE_MULTI_COPY
                                    state.doubleConfirmArmed = false
                                },
                            )
                            SafeDeleteTabButton(
                                label = "Tunggal / Belum Aman (${singleList.size})",
                                selected = state.activeTab == SafeDeleteTab.SINGLE_UNBACKED,
                                activeColor = WarnAmber,
                                tag = "safe_delete_tab_single",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    state.activeTab = SafeDeleteTab.SINGLE_UNBACKED
                                    state.doubleConfirmArmed = false
                                },
                            )
                        }

                        Spacer(Modifier.height(10.dp))

                        // Konten scrollable sesuai tab aktif
                        Column(
                            Modifier
                                .weight(1f, fill = false)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp)
                                .padding(bottom = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (state.activeTab == SafeDeleteTab.SAFE_MULTI_COPY) {
                                SafeTabContent(
                                    items = safeList,
                                    state = state,
                                    settings = settings,
                                    onExecute = { dispatchExecute(safeList, state.safeTarget) },
                                    onSwitchToSingle = { state.activeTab = SafeDeleteTab.SINGLE_UNBACKED },
                                )
                            } else {
                                SingleTabContent(
                                    items = singleList,
                                    state = state,
                                    settings = settings,
                                    onOpenBackup = { targets ->
                                        state.pendingUploadTargets = targets
                                        state.showUploadSheet = true
                                    },
                                    onRequestPermanentDelete = { targets ->
                                        state.pendingSingleDeleteTargets = targets
                                        state.showSinglePermanentWarning = true
                                    },
                                    onSwitchToSafe = { state.activeTab = SafeDeleteTab.SAFE_MULTI_COPY },
                                )
                            }

                            TextButton(
                                onClick = { state.showExitConfirm = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("safe_delete_cancel"),
                            ) {
                                Text("Batal / Tutup", color = Color(0xFFB5AECE), fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    // Menu Unggah Standar (CosmicDestinationSheet) di atas dialog — TIDAK menutup atau me-reset dialog Aman Dihapus!
    if (state.showUploadSheet && state.pendingUploadTargets.isNotEmpty()) {
        val uploadTargets = state.pendingUploadTargets
        val localItems = uploadTargets.mapNotNull { it.previewLocal }
        CosmicDestinationSheet(
            title = if (localItems.size == 1) "Backup 1 Berkas Lokal" else "Backup ${localItems.size} Berkas Lokal",
            itemCount = localItems.size,
            mode = CosmicTransferMode.UPLOAD,
            settings = settings,
            defaultFolder = localItems.firstOrNull()?.bucket?.let { "Cadangan/$it" } ?: "Cadangan",
            onRequestTelegramLogin = {
                state.showUploadSheet = false
                if (onRequestTelegramLogin != null) {
                    onRequestTelegramLogin()
                } else {
                    Toast.makeText(ctx, "Silakan hubungkan Telegram di Pengaturan → Sumber", Toast.LENGTH_LONG).show()
                }
            },
            onDismiss = {
                state.showUploadSheet = false
                state.pendingUploadTargets = emptyList()
            },
            onConfirm = { dest ->
                state.showUploadSheet = false
                state.pendingUploadTargets = emptyList()
                val requests = localItems.map { m ->
                    val resolved = dest.folder.ifBlank {
                        DeviceTagManager.resolveUploadFolder(ctx, settings, "Cadangan/${m.bucket}")
                    }
                    UploadRequest(
                        uri = m.uri,
                        name = m.name,
                        folder = resolved,
                        chatId = dest.chatId,
                        size = m.size,
                        target = dest.provider,
                        mime = m.mime,
                        folderModeLabel = dest.folderMode.label,
                        conflictPolicyLabel = dest.conflictPolicy.label,
                    )
                }
                if (requests.isNotEmpty()) {
                    val createdIds = Graph.transfers.enqueueUploadsTracked(requests, suppressInitialToast = true)
                    val newLinks = LinkedHashMap<String, String>(state.activeBackupMap)
                    val localEntries = uploadTargets.filter { it.previewLocal != null }
                    createdIds.forEachIndexed { idx, trId ->
                        localEntries.getOrNull(idx)?.let { e -> newLinks[trId] = e.entryId }
                    }
                    state.activeBackupMap = newLinks
                    GlobalTaskProgressManager.watchSafeDeleteUploads(
                        ctx = ctx,
                        transferIds = createdIds,
                        label = "Backup dari Aman Dihapus",
                    )
                    Toast.makeText(
                        ctx,
                        "${requests.size} berkas mulai di-backup di latar belakang",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            },
        )
    }

    // Dialog Konfirmasi Tegas Hapus Permanen untuk Tab Tunggal
    if (state.showSinglePermanentWarning && state.pendingSingleDeleteTargets.isNotEmpty()) {
        val targets = state.pendingSingleDeleteTargets
        val onlyCloud = targets.all { it.isCloudOnlySingle }
        val onlyLocal = targets.all { it.isLocalOnlySingle }
        val warningText = when {
            onlyCloud -> "${targets.size} berkas ini hanya tersimpan di Cloud dan TIDAK memiliki salinan di HP Anda. Setelah dihapus permanen, berkas tidak bisa dipulihkan."
            onlyLocal -> "${targets.size} berkas ini belum ter-backup dan hanya ada di HP Anda. Setelah dihapus permanen, berkas tidak memiliki cadangan di lokasi lain."
            else -> "${targets.size} berkas yang dipilih adalah salinan tunggal tanpa cadangan di lokasi lain. Penghapusan bersifat permanen."
        }
        SafeDeleteGuardDialog(
            title = "Hapus Permanen Salinan Tunggal?",
            message = warningText,
            icon = Icons.Rounded.DeleteForever,
            iconTint = DangerRed,
            dismissText = "Batal",
            confirmText = "Hapus Permanen",
            confirmColor = DangerRed,
            dismissTag = "single_perm_cancel_btn",
            confirmTag = "single_perm_confirm_btn",
            onDismiss = { state.showSinglePermanentWarning = false },
            onConfirm = {
                state.showSinglePermanentWarning = false
                val targetMode = when {
                    onlyCloud -> SafeDeleteTarget.CLOUD_ONLY
                    onlyLocal -> SafeDeleteTarget.LOCAL_ONLY
                    else -> SafeDeleteTarget.ALL_LOCATIONS
                }
                dispatchExecute(targets, targetMode)
            },
        )
    }

    // Dialog Pengaman Tombol Kembali / Outside Touch (Anti-Salah Pencet)
    if (state.showExitConfirm) {
        SafeDeleteGuardDialog(
            title = "Tutup Tinjauan Hapus?",
            message = "Pilihan berkas yang sudah Anda tandai akan direset jika keluar sekarang.",
            icon = Icons.Rounded.WarningAmber,
            iconTint = WarnAmber,
            dismissText = "Lanjut Meninjau",
            confirmText = "Keluar",
            confirmColor = DangerRed,
            dismissTag = "safe_delete_guard_stay",
            confirmTag = "safe_delete_guard_exit",
            onDismiss = { state.showExitConfirm = false },
            onConfirm = {
                state.showExitConfirm = false
                onDismiss()
            },
        )
    }
}

@Composable
private fun SafeDeleteTabButton(
    label: String,
    selected: Boolean,
    activeColor: Color,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) activeColor.copy(alpha = 0.22f) else Color.Transparent)
            .border(
                width = if (selected) 1.dp else 0.dp,
                color = if (selected) activeColor.copy(alpha = 0.65f) else Color.Transparent,
                shape = RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (selected) Color.White else Color(0xFFB5AECE),
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
            fontSize = 11.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SafeTabContent(
    items: List<SyncedFileEntry>,
    state: SafeDeleteSessionState,
    settings: SettingsStore,
    onExecute: () -> Unit,
    onSwitchToSingle: () -> Unit,
) {
    if (items.isEmpty()) {
        EmptyTabCard(
            icon = Icons.Rounded.CloudOff,
            color = WarnAmber,
            title = "Belum Ada Berkas Multi-Salinan",
            subtitle = "Semua berkas saat ini hanya tersimpan di 1 lokasi. Periksa tab Tunggal / Belum Aman untuk mem-backup terlebih dahulu.",
            actionLabel = "Buka Tab Tunggal",
            onAction = onSwitchToSingle,
        )
        return
    }

    val scope = rememberCoroutineScope()
    val safeIndex = state.safePageIndex.coerceIn(0, items.lastIndex)
    val pager = rememberPagerState(initialPage = safeIndex) { items.size }
    LaunchedEffect(pager.currentPage) { state.safePageIndex = pager.currentPage }

    val current = items[pager.currentPage.coerceIn(0, items.lastIndex)]
    val hasAnyLocal = remember(items) { items.any { it.hasLocal } }
    val hasAnyCloud = remember(items) { items.any { it.hasCloud } }
    val totalLocalFreed = remember(items) { items.filter { it.hasLocal }.sumOf { it.sizeBytes } }
    val camouflageCount = remember(items) { items.count(::isCamouflageEntry) }

    // Pratinjau Glass UI + Swipe
    PreviewPagerCard(
        items = items,
        pagerState = pager,
        settings = settings,
        badgeContent = { entry ->
            Row(
                Modifier
                    .clip(CircleShape)
                    .background(SafeGreen.copy(alpha = 0.92f))
                    .padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(Icons.Rounded.CloudDone, null, tint = Color.White, modifier = Modifier.size(12.dp))
                Text(entry.statusBadgeLabel, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 10.5.sp)
            }
        },
        thumbStrip = {
            if (items.size > 1) {
                LazyRow(
                    contentPadding = PaddingValues(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    itemsIndexed(items, key = { idx, e -> "safe_${idx}_${e.entryId}" }) { idx, entry ->
                        val active = idx == pager.currentPage
                        Box(
                            Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    width = if (active) 2.5.dp else 1.dp,
                                    color = if (active) SafeGreen else Color.White.copy(alpha = 0.2f),
                                    shape = RoundedCornerShape(12.dp),
                                )
                                .clickable { scope.launch { pager.animateScrollToPage(idx) } },
                            contentAlignment = Alignment.Center,
                        ) {
                            SafeDeletePreviewSurface(entry, settings, large = false)
                        }
                    }
                }
            }
        },
    )

    // Banner ringkasan aman
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SafeGreen.copy(alpha = 0.14f))
            .border(1.dp, SafeGreen.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Rounded.CheckCircle, null, tint = SafeGreen, modifier = Modifier.size(20.dp))
        Text(
            "${items.size} berkas memiliki 2+ salinan (${humanSize(totalLocalFreed)} ruang lokal). Pilih lokasi yang ingin dihapus:",
            color = Color(0xFFF3F0FC),
            fontSize = 12.sp,
            lineHeight = 16.5.sp,
            fontWeight = FontWeight.Medium,
        )
    }

    // 3 Pilihan Radio Button (Tab Aman)
    if (hasAnyLocal && hasAnyCloud) {
        TargetOptionRow(
            selected = state.safeTarget == SafeDeleteTarget.LOCAL_ONLY,
            title = "Hapus di Lokal Saja (Pertahankan Cloud)",
            subtitle = "Kosongkan ${humanSize(totalLocalFreed)} ruang HP, salinan cloud tetap aman",
            accentColor = SafeGreen,
            tag = "safe_delete_opt_local",
        ) {
            state.safeTarget = SafeDeleteTarget.LOCAL_ONLY
            state.doubleConfirmArmed = false
        }
        TargetOptionRow(
            selected = state.safeTarget == SafeDeleteTarget.CLOUD_ONLY,
            title = "Hapus di Cloud Saja",
            subtitle = "Hapus salinan cloud, pertahankan berkas asli di perangkat",
            accentColor = CloudBlue,
            tag = "safe_delete_opt_cloud",
        ) {
            state.safeTarget = SafeDeleteTarget.CLOUD_ONLY
            state.doubleConfirmArmed = false
        }
        TargetOptionRow(
            selected = state.safeTarget == SafeDeleteTarget.ALL_LOCATIONS,
            title = "Hapus di Semua Lokasi",
            subtitle = "Hapus sekaligus di Lokal & seluruh Cloud (tanpa sisa salinan)",
            accentColor = DangerRed,
            tag = "safe_delete_opt_all",
        ) {
            state.safeTarget = SafeDeleteTarget.ALL_LOCATIONS
            state.doubleConfirmArmed = false
        }
    } else if (hasAnyLocal) {
        TargetOptionRow(
            selected = true,
            title = "Hapus Duplikat Lokal",
            subtitle = "Tersedia salinan ganda di perangkat (${humanSize(totalLocalFreed)})",
            accentColor = SafeGreen,
            tag = "safe_delete_opt_local",
        ) {
            state.safeTarget = SafeDeleteTarget.LOCAL_ONLY
            state.doubleConfirmArmed = false
        }
    } else if (hasAnyCloud) {
        TargetOptionRow(
            selected = true,
            title = "Hapus di Cloud Saja",
            subtitle = "Berkas memiliki salinan ganda di cloud",
            accentColor = CloudBlue,
            tag = "safe_delete_opt_cloud",
        ) {
            state.safeTarget = SafeDeleteTarget.CLOUD_ONLY
            state.doubleConfirmArmed = false
        }
    }

    if (camouflageCount > 0) {
        CamouflageWarningBanner(camouflageCount)
    }

    val requiresSlideConfirm = camouflageCount > 0 || state.safeTarget == SafeDeleteTarget.ALL_LOCATIONS
    if (requiresSlideConfirm) {
        if (!state.doubleConfirmArmed) {
            PrimaryButton(
                text = if (camouflageCount > 0) "Verifikasi Ganda Arsip Kamuflase ($camouflageCount)…"
                else "Lanjutkan Hapus Semua Lokasi (${items.size})…",
                onClick = { state.doubleConfirmArmed = true },
                modifier = Modifier.testTag("safe_delete_arm_confirm"),
            )
        } else {
            Text(
                if (camouflageCount > 0) "Konfirmasi Ganda Wajib: Pastikan arsip kamuflase benar-benar ingin dihapus."
                else "Konfirmasi Ganda: Seluruh salinan di Lokal & Cloud akan dihapus permanen.",
                color = DangerRed,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            SlideToDeleteTrack(
                label = "Geser untuk hapus (${items.size})",
                accentDanger = DangerRed,
                onConfirmed = onExecute,
            )
        }
    } else {
        PrimaryButton(
            text = when (state.safeTarget) {
                SafeDeleteTarget.LOCAL_ONLY -> "Hapus di Lokal Saja (${items.size})"
                SafeDeleteTarget.CLOUD_ONLY -> "Hapus di Cloud Saja (${items.size})"
                SafeDeleteTarget.ALL_LOCATIONS -> "Hapus Semua Lokasi (${items.size})"
            },
            onClick = onExecute,
            icon = Icons.Rounded.DeleteForever,
            modifier = Modifier.testTag("safe_delete_execute_btn"),
        )
    }
    Spacer(Modifier.height(2.dp))
    // Hint lokasi file aktif
    Text(
        "Lokasi aktif: ${current.locationSummary()}",
        color = Color(0xFF9F97BB),
        fontSize = 11.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SingleTabContent(
    items: List<SyncedFileEntry>,
    state: SafeDeleteSessionState,
    settings: SettingsStore,
    onOpenBackup: (List<SyncedFileEntry>) -> Unit,
    onRequestPermanentDelete: (List<SyncedFileEntry>) -> Unit,
    onSwitchToSafe: () -> Unit,
) {
    if (items.isEmpty()) {
        EmptyTabCard(
            icon = Icons.Rounded.Shield,
            color = SafeGreen,
            title = "Semua Berkas Sudah Aman",
            subtitle = "Tidak ada berkas tunggal tersisa. Semua file sudah memiliki minimal 2 salinan atau selesai di-backup.",
            actionLabel = "Lihat Tab Aman Dihapus",
            onAction = onSwitchToSafe,
        )
        return
    }

    val scope = rememberCoroutineScope()
    val safeIndex = state.singlePageIndex.coerceIn(0, items.lastIndex)
    val pager = rememberPagerState(initialPage = safeIndex) { items.size }
    LaunchedEffect(pager.currentPage) { state.singlePageIndex = pager.currentPage }

    val current = items[pager.currentPage.coerceIn(0, items.lastIndex)]
    val localOnlyCount = remember(items) { items.count { it.isLocalOnlySingle } }
    val cloudOnlyCount = remember(items) { items.count { it.isCloudOnlySingle } }
    val checkedTargets = state.resolveActionTargetsForSingle(current)
    val backupTargets = state.resolveBackupTargetsForSingle(current)
    val camouflageCount = remember(checkedTargets) { checkedTargets.count(::isCamouflageEntry) }

    PreviewPagerCard(
        items = items,
        pagerState = pager,
        settings = settings,
        badgeContent = { entry ->
            val isUploading = state.isUploading(entry.entryId)
            val isCloudOnly = entry.isCloudOnlySingle
            val badgeColor = when {
                isUploading -> Nx.tokens.accent
                isCloudOnly -> CloudBlue
                else -> WarnAmber
            }
            Row(
                Modifier
                    .clip(CircleShape)
                    .background(badgeColor.copy(alpha = 0.94f))
                    .padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (isUploading) {
                    CircularProgressIndicator(Modifier.size(11.dp), color = Color.White, strokeWidth = 1.6.dp)
                } else {
                    Icon(
                        if (isCloudOnly) Icons.Rounded.CloudDone else Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(12.dp),
                    )
                }
                Text(
                    if (isUploading) "Mengunggah…" else entry.statusBadgeLabel,
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        thumbStrip = {
            // Bilah kontrol cepat checkbox
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                QuickSelectChip(
                    label = if (state.selectedSingleKeys.size == items.size) "Batalkan Semua" else "Pilih Semua (${items.size})",
                    active = state.selectedSingleKeys.size == items.size,
                    tag = "single_select_all_chip",
                ) {
                    if (state.selectedSingleKeys.size == items.size) state.clearSingleSelection()
                    else state.selectAllSingle()
                }
                if (localOnlyCount > 0) {
                    QuickSelectChip(
                        label = "Hanya Lokal ($localOnlyCount)",
                        active = false,
                        tag = "single_select_local_chip",
                    ) { state.selectAllLocalOnlySingle() }
                }
                if (state.selectedSingleKeys.isNotEmpty()) {
                    QuickSelectChip(
                        label = "Reset (${state.selectedSingleKeys.size})",
                        active = false,
                        tag = "single_clear_sel_chip",
                    ) { state.clearSingleSelection() }
                }
            }

            // Thumbnail strip dengan CHECKBOX di masing-masing thumbnail
            LazyRow(
                contentPadding = PaddingValues(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(items, key = { idx, e -> "single_${idx}_${e.entryId}" }) { idx, entry ->
                    val active = idx == pager.currentPage
                    val checked = entry.entryId in state.selectedSingleKeys
                    val isUploading = state.isUploading(entry.entryId)
                    val dotColor = if (entry.isCloudOnlySingle) CloudBlue else WarnAmber
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Box(
                            Modifier
                                .size(68.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .border(
                                    width = if (checked) 2.5.dp else if (active) 2.dp else 1.dp,
                                    color = when {
                                        checked -> Nx.tokens.accent
                                        active -> dotColor
                                        else -> Color.White.copy(alpha = 0.22f)
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                )
                                .clickable { scope.launch { pager.animateScrollToPage(idx) } },
                            contentAlignment = Alignment.Center,
                        ) {
                            SafeDeletePreviewSurface(entry, settings, large = false)
                            // Indikator status kecil sudut kiri atas
                            Box(
                                Modifier
                                    .align(Alignment.TopStart)
                                    .padding(4.dp)
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(if (isUploading) SafeGreen else dotColor),
                            )
                            // Checkbox 48dp touch target di sudut kanan bawah/tengah
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .size(48.dp)
                                    .clickable { state.toggleSingleSelection(entry.entryId) }
                                    .testTag("single_thumb_check_$idx"),
                                contentAlignment = Alignment.TopEnd,
                            ) {
                                Box(
                                    Modifier
                                        .padding(3.dp)
                                        .size(22.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (checked) Nx.tokens.accent else Color.Black.copy(alpha = 0.68f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        if (checked) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                        contentDescription = if (checked) "Hapus centang" else "Pilih berkas",
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                        Text(
                            if (entry.isCloudOnlySingle) "Cloud" else "Lokal",
                            color = dotColor,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        },
    )

    // Info ringkas Tab Tunggal (Cloud-only vs Lokal-only)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background((if (localOnlyCount > 0) WarnAmber else CloudBlue).copy(alpha = 0.14f))
            .border(1.dp, (if (localOnlyCount > 0) WarnAmber else CloudBlue).copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            if (localOnlyCount > 0) Icons.Rounded.WarningAmber else Icons.Rounded.CloudDone,
            null,
            tint = if (localOnlyCount > 0) WarnAmber else CloudBlue,
            modifier = Modifier.size(20.dp),
        )
        Text(
            buildString {
                if (localOnlyCount > 0) append("$localOnlyCount berkas Belum Ter-backup (Hanya di Lokal)")
                if (localOnlyCount > 0 && cloudOnlyCount > 0) append(" • ")
                if (cloudOnlyCount > 0) append("$cloudOnlyCount berkas Hanya di Cloud")
                append(". Centang berkas untuk memilih sebagian atau backup langsung ke cloud.")
            },
            color = Color(0xFFF3F0FC),
            fontSize = 12.sp,
            lineHeight = 16.5.sp,
            fontWeight = FontWeight.Medium,
        )
    }

    if (camouflageCount > 0) {
        CamouflageWarningBanner(camouflageCount)
    }

    // Tombol Backup / Unggah langsung (muncul jika berkas aktif atau yang dicentang adalah Hanya di Lokal)
    if (backupTargets.isNotEmpty()) {
        val label = if (backupTargets.size == 1) "Backup / Unggah Berkas Ini"
        else "Backup / Unggah (${backupTargets.size} Lokal)"
        PrimaryButton(
            text = label,
            onClick = { onOpenBackup(backupTargets) },
            icon = Icons.Rounded.CloudUpload,
            modifier = Modifier.testTag("single_backup_upload_btn"),
        )
    }

    // Tombol Hapus Permanen (wajib dialog konfirmasi tegas + proteksi salinan tunggal)
    val delLabel = if (state.selectedSingleKeys.isNotEmpty()) {
        "Hapus Permanen (${checkedTargets.size} Dipilih)…"
    } else {
        "Hapus Permanen Berkas Ini…"
    }
    Box(
        Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 50.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(DangerRed.copy(alpha = 0.16f))
            .border(1.2.dp, DangerRed.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
            .clickable { onRequestPermanentDelete(checkedTargets) }
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("single_permanent_delete_btn"),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.DeleteForever, null, tint = DangerRed, modifier = Modifier.size(19.dp))
            Text(delLabel, color = Color(0xFFFCA5A5), fontWeight = FontWeight.ExtraBold, fontSize = 13.5.sp)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PreviewPagerCard(
    items: List<SyncedFileEntry>,
    pagerState: androidx.compose.foundation.pager.PagerState,
    settings: SettingsStore,
    badgeContent: @Composable (SyncedFileEntry) -> Unit,
    thumbStrip: @Composable () -> Unit,
) {
    val current = items[pagerState.currentPage.coerceIn(0, items.lastIndex)]
    GlassSurface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        strong = true,
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(185.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black.copy(alpha = 0.35f)),
                pageSpacing = 8.dp,
                key = { items[it].entryId },
            ) { page ->
                val item = items[page]
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    SafeDeletePreviewSurface(item, settings, large = true)
                    Row(
                        Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.68f))
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${page + 1} / ${items.size}",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                        )
                    }
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp),
                    ) {
                        badgeContent(item)
                    }
                }
            }

            Text(
                current.primaryName,
                color = Color(0xFFF8F6FF),
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                current.distinctSources.forEach { src ->
                    val isLocal = src == GallerySource.LOCAL
                    val chipColor = if (isLocal) Nx.tokens.accent else SafeGreen
                    Row(
                        Modifier
                            .clip(CircleShape)
                            .background(chipColor.copy(alpha = 0.16f))
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            if (isLocal) Icons.Rounded.PhoneAndroid else src.icon,
                            contentDescription = null,
                            tint = chipColor,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            if (isLocal) "Lokal" else src.displayName,
                            color = chipColor,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                        )
                    }
                }
                Row(
                    Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                ) {
                    Text(
                        "${humanSize(current.sizeBytes)} • ${current.matchMethod}",
                        color = Color(0xFFC4BEDB),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            thumbStrip()
        }
    }
}

@Composable
private fun QuickSelectChip(
    label: String,
    active: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    val accent = Nx.tokens.accent
    Box(
        Modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(CircleShape)
            .background(if (active) accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.08f))
            .border(1.dp, if (active) accent.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.14f), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Color(0xFFF3F0FC), fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun EmptyTabCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    title: String,
    subtitle: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), strong = true) {
        Column(
            Modifier.fillMaxWidth().padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier.size(56.dp).clip(CircleShape).background(color.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = color, modifier = Modifier.size(28.dp))
            }
            Text(title, color = Color(0xFFF8F6FF), fontWeight = FontWeight.ExtraBold, fontSize = 15.5.sp, textAlign = TextAlign.Center)
            Text(subtitle, color = Color(0xFFB5AECE), fontSize = 12.5.sp, lineHeight = 17.sp, textAlign = TextAlign.Center)
            PrimaryButton(text = actionLabel, onClick = onAction, tonal = true)
        }
    }
}

@Composable
private fun CamouflageWarningBanner(count: Int) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF9333EA).copy(alpha = 0.16f))
            .border(1.dp, Color(0xFF9333EA).copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(12.dp)
            .testTag("safe_delete_camouflage_warning"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Rounded.FolderZip, "Arsip kamuflase", tint = Color(0xFFC084FC), modifier = Modifier.size(20.dp))
        Text(
            "Proteksi Aktif: $count berkas terdeteksi sebagai arsip kamuflase (.zip.mp4 / arsip tersembunyi). Wajib konfirmasi ganda.",
            color = Color(0xFFF3F0FC),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 16.sp,
        )
    }
}

@Composable
private fun SafeDeleteGuardDialog(
    title: String,
    message: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    dismissText: String,
    confirmText: String,
    confirmColor: Color,
    dismissTag: String,
    confirmTag: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = true),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFA1B172A))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(24.dp))
                .padding(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        Modifier.size(42.dp).clip(CircleShape).background(iconTint.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(icon, null, tint = iconTint, modifier = Modifier.size(22.dp))
                    }
                    Text(title, color = Color(0xFFF8F6FF), fontWeight = FontWeight.ExtraBold, fontSize = 16.5.sp)
                }
                Text(message, color = Color(0xFFCBC4E2), fontSize = 13.sp, lineHeight = 18.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                            .clickable(onClick = onDismiss)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag(dismissTag),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(dismissText, color = Color(0xFFF3F0FC), fontWeight = FontWeight.Bold, fontSize = 13.sp, textAlign = TextAlign.Center)
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(confirmColor)
                            .clickable(onClick = onConfirm)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag(confirmTag),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(confirmText, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

@Composable
private fun TargetOptionRow(
    selected: Boolean,
    title: String,
    subtitle: String,
    accentColor: Color,
    tag: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) accentColor.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.05f))
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) accentColor else Color.White.copy(alpha = 0.08f),
                shape = RoundedCornerShape(18.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
            colors = RadioButtonDefaults.colors(
                selectedColor = accentColor,
                unselectedColor = Color(0xFF9F97BB),
            ),
        )
        Column(Modifier.weight(1f)) {
            Text(title, color = Color(0xFFF8F6FF), fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text(subtitle, color = Color(0xFFB5AECE), fontSize = 11.5.sp, lineHeight = 15.5.sp)
        }
    }
}

private fun isCamouflageEntry(e: SyncedFileEntry): Boolean =
    MagicBytesInspector.isArchiveNameOrLabel(
        e.primaryName,
        e.previewCloud?.magic ?: e.previewLocal?.let {
            MagicBytesInspector.getCachedLocal(it.id, it.size) ?: MagicBytesInspector.quickFilenameCheck(it.name)
        },
    )

@Composable
private fun SafeDeletePreviewSurface(
    entry: SyncedFileEntry,
    settings: SettingsStore,
    large: Boolean,
) {
    val t = Nx.tokens
    val local = entry.previewLocal
    val cloud = entry.previewCloud
    val isArchive = isCamouflageEntry(entry)
    when {
        isArchive -> Box(
            Modifier.fillMaxSize().background(t.accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.FolderZip,
                entry.primaryName,
                tint = t.accent,
                modifier = Modifier.size(if (large) 48.dp else 22.dp),
            )
        }
        local != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            MediaThumb(
                local,
                px = if (large) 640 else 160,
                modifier = Modifier.fillMaxSize(),
                contentScale = if (large) ContentScale.Fit else ContentScale.Crop,
            )
            if (local.isVideo && large) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.PlayArrow, "Video", tint = Color.White, modifier = Modifier.size(28.dp))
                }
            }
        }
        cloud != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CloudThumb(
                cloud,
                settings = settings,
                px = if (large) 640 else 160,
                modifier = Modifier.fillMaxSize(),
                contentScale = if (large) ContentScale.Fit else ContentScale.Crop,
            )
            if (cloud.isVideo && large) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.PlayArrow, "Video", tint = Color.White, modifier = Modifier.size(28.dp))
                }
            }
        }
        else -> Box(
            Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.06f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.CloudOff, null, tint = Color(0xFF9F97BB))
        }
    }
}
