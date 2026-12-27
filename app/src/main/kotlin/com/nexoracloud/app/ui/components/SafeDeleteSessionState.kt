package com.nexoracloud.app.ui.components

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nexoracloud.app.data.sync.SafeDeleteTarget
import com.nexoracloud.app.data.sync.SyncedFileEntry

enum class SafeDeleteTab {
    SAFE_MULTI_COPY,
    SINGLE_UNBACKED,
}

/**
 * State holder (tahan terhadap navigasi sementara ke menu unggah / CosmicDestinationSheet)
 * untuk menyimpan tab aktif, posisi halaman, pilihan checkbox, status backup langsung,
 * dan dialog pengaman selama siklus hidup dialog "Aman Dihapus".
 */
@Stable
class SafeDeleteSessionState(
    initialEntries: List<SyncedFileEntry>,
    initialTarget: SafeDeleteTarget?,
) {
    var entries by mutableStateOf(initialEntries)
    val safeEntries: List<SyncedFileEntry>
        get() = entries.filter { it.isSafeMultiCopy }
    val singleEntries: List<SyncedFileEntry>
        get() = entries.filter { it.isSingleCopy }

    var activeTab by mutableStateOf(
        if (initialEntries.any { it.isSafeMultiCopy }) SafeDeleteTab.SAFE_MULTI_COPY
        else SafeDeleteTab.SINGLE_UNBACKED,
    )

    var safePageIndex by mutableIntStateOf(0)
    var singlePageIndex by mutableIntStateOf(0)

    /** Checkbox centang per-file di Tab 2 (Tunggal / Belum Aman). */
    var selectedSingleKeys by mutableStateOf(emptySet<String>())

    /** Pilihan radio button di Tab 1 (Aman Dihapus). */
    var safeTarget by mutableStateOf(
        resolveInitialTarget(initialEntries.filter { it.isSafeMultiCopy }, initialTarget),
    )

    var doubleConfirmArmed by mutableStateOf(false)
    var showUploadSheet by mutableStateOf(false)
    var showExitConfirm by mutableStateOf(false)
    var showSinglePermanentWarning by mutableStateOf(false)

    /** Map TransferId -> EntryId untuk memantau file lokal yang sedang di-backup dari dialog ini. */
    var activeBackupMap by mutableStateOf(emptyMap<String, String>())
    /** Map EntryId -> pesan status sukses terakhir ("Berhasil di-backup ke ..."). */
    var completedBackupIds by mutableStateOf(emptySet<String>())

    /** Daftar file lokal yang akan dikirim ke menu unggah standar (CosmicDestinationSheet). */
    var pendingUploadTargets by mutableStateOf(emptyList<SyncedFileEntry>())

    /** Snapshot target penghapusan yang sedang menunggu konfirmasi hapus permanen di Tab Tunggal. */
    var pendingSingleDeleteTargets by mutableStateOf(emptyList<SyncedFileEntry>())

    fun syncIncomingEntries(latest: List<SyncedFileEntry>) {
        // Pertahankan lokasi baru dari update backup yang sudah selesai, sembari sinkronisasi bila sumber berubah
        if (latest.size != entries.size || latest.map { it.entryId }.toSet() != entries.map { it.entryId }.toSet()) {
            entries = latest
            val validSingleKeys = singleEntries.map { it.entryId }.toSet()
            selectedSingleKeys = selectedSingleKeys intersect validSingleKeys
            if (safeEntries.isEmpty() && singleEntries.isNotEmpty()) {
                activeTab = SafeDeleteTab.SINGLE_UNBACKED
            }
            safeTarget = resolveInitialTarget(safeEntries, safeTarget)
        }
    }

    fun toggleSingleSelection(entryId: String) {
        selectedSingleKeys = if (entryId in selectedSingleKeys) {
            selectedSingleKeys - entryId
        } else {
            selectedSingleKeys + entryId
        }
        doubleConfirmArmed = false
    }

    fun selectAllSingle() {
        selectedSingleKeys = singleEntries.map { it.entryId }.toSet()
        doubleConfirmArmed = false
    }

    fun selectAllLocalOnlySingle() {
        selectedSingleKeys = singleEntries.filter { it.isLocalOnlySingle }.map { it.entryId }.toSet()
        doubleConfirmArmed = false
    }

    fun clearSingleSelection() {
        selectedSingleKeys = emptySet()
        doubleConfirmArmed = false
    }

    fun isUploading(entryId: String): Boolean = activeBackupMap.values.contains(entryId)

    /** Terapkan update untuk entry lokal yang baru saja selesai di-backup ke cloud. */
    fun applyUpdatedEntry(updated: SyncedFileEntry) {
        entries = entries.map { if (it.entryId == updated.entryId) updated else it }
        completedBackupIds = completedBackupIds + updated.entryId
        // Jika sekarang sudah punya salinan cloud, hapus dari centang Tab Tunggal
        if (updated.isSafeMultiCopy) {
            selectedSingleKeys = selectedSingleKeys - updated.entryId
        }
        safeTarget = resolveInitialTarget(safeEntries, safeTarget)
    }

    fun resolveActionTargetsForSingle(currentSingle: SyncedFileEntry?): List<SyncedFileEntry> {
        val checked = singleEntries.filter { it.entryId in selectedSingleKeys }
        if (checked.isNotEmpty()) return checked
        return listOfNotNull(currentSingle)
    }

    fun resolveBackupTargetsForSingle(currentSingle: SyncedFileEntry?): List<SyncedFileEntry> {
        val checkedLocal = singleEntries.filter { it.entryId in selectedSingleKeys && it.isLocalOnlySingle }
        if (checkedLocal.isNotEmpty()) return checkedLocal
        return if (currentSingle?.isLocalOnlySingle == true) listOf(currentSingle) else emptyList()
    }

    companion object {
        fun resolveInitialTarget(
            safeList: List<SyncedFileEntry>,
            initialTarget: SafeDeleteTarget?,
        ): SafeDeleteTarget {
            val hasLoc = safeList.any { it.hasLocal }
            val hasCld = safeList.any { it.hasCloud }
            return when {
                initialTarget == SafeDeleteTarget.ALL_LOCATIONS && hasLoc && hasCld -> SafeDeleteTarget.ALL_LOCATIONS
                initialTarget == SafeDeleteTarget.CLOUD_ONLY && hasCld -> SafeDeleteTarget.CLOUD_ONLY
                initialTarget == SafeDeleteTarget.LOCAL_ONLY && hasLoc -> SafeDeleteTarget.LOCAL_ONLY
                hasLoc && hasCld -> SafeDeleteTarget.LOCAL_ONLY
                hasLoc -> SafeDeleteTarget.LOCAL_ONLY
                else -> SafeDeleteTarget.CLOUD_ONLY
            }
        }
    }
}
