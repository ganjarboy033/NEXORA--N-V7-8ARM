package com.nexoracloud.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexoracloud.app.Graph
import com.nexoracloud.app.data.FeatureSwitches
import com.nexoracloud.app.data.GalleryPrefsStore
import com.nexoracloud.app.data.OpenWithStore
import com.nexoracloud.app.data.SettingsCategory
import com.nexoracloud.app.data.SettingsStore
import com.nexoracloud.app.data.automation.AutoOrganizer
import com.nexoracloud.app.data.backup.AutoBackup
import com.nexoracloud.app.data.cloud.CloudSessionValidator
import com.nexoracloud.app.data.cloud.DropboxAuthManager
import com.nexoracloud.app.data.cloud.GitHubAuthManager
import com.nexoracloud.app.data.cloud.GoogleAuthManager
import com.nexoracloud.app.data.index.SmartGalleryIndexer
import com.nexoracloud.app.ui.components.CloudStatusPill
import com.nexoracloud.app.ui.components.GlassSurface
import com.nexoracloud.app.ui.components.PrimaryButton
import com.nexoracloud.app.ui.components.SaveSessionSwitchRow
import com.nexoracloud.app.ui.components.SelectionActionOrderDialog
import com.nexoracloud.app.ui.theme.Nx
import com.nexoracloud.app.util.ShortcutNavigationBus
import kotlinx.coroutines.launch

@Composable
internal fun SettingsSubPageScaffold(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    content: @Composable () -> Unit,
) {
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        PinnedScreenHeader(
            title = title,
            subtitle = subtitle,
            onBack = onBack,
            scrolled = scroll.value > 6,
        )
        Column(
            Modifier
                .weight(1f)
                .clipToBounds()
                .verticalScroll(scroll)
                .navigationBarsPadding()
                .padding(horizontal = 14.dp)
                .padding(top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            content()
        }
    }
}

@Composable
internal fun ResetActionButton(
    label: String,
    tag: String,
    message: String,
    onConfirmReset: () -> Unit,
) {
    val ctx = LocalContext.current
    var showConfirm by remember { mutableStateOf(false) }

    PrimaryButton(
        text = label,
        onClick = { showConfirm = true },
        tonal = true,
        icon = Icons.Rounded.RestartAlt,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag),
    )

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text("$label?", fontWeight = FontWeight.ExtraBold) },
            text = { Text(message) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onConfirmReset()
                        showConfirm = false
                        Toast.makeText(ctx, "$label selesai", Toast.LENGTH_SHORT).show()
                    },
                ) { Text("Reset", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showConfirm = false }) { Text("Batal") }
            },
        )
    }
}

@Composable
internal fun ResetCategoryButton(
    category: SettingsCategory,
    settings: SettingsStore,
    label: String = "Reset ${category.title}",
    onAfterReset: () -> Unit = {},
) {
    ResetActionButton(
        label = label,
        tag = "settings_reset_cat_${category.id}",
        message = "Seluruh sakelar di bagian ini dikembalikan ke nilai bawaan yang aman. Foto, file, brankas, dan sesi cloud Anda tidak akan dihapus.",
        onConfirmReset = {
            settings.resetCategory(category)
            onAfterReset()
        },
    )
}

@Composable
private fun SubPageActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tag: String,
    onClick: () -> Unit,
) {
    val t = Nx.tokens
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(t.accent.copy(alpha = 0.13f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = title, tint = t.accent, modifier = Modifier.size(19.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = t.palette.text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(subtitle, color = t.palette.muted, fontSize = 11.5.sp, lineHeight = 15.sp)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = t.palette.muted)
    }
}

@Composable
fun AppModeSettingsScreen(
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val ctx = LocalContext.current
    var showSantaiSetup by remember { mutableStateOf(false) }

    SettingsSubPageScaffold(
        title = "Mode Aplikasi",
        subtitle = "Preset pengalaman: Ori, Santai, Lengkap, Privasi & Kustom",
        onBack = onBack,
    ) {
        GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
            Column(Modifier.padding(16.dp)) {
                AppModePickerCard(
                    settings = settings,
                    onRequestSantaiSetup = { showSantaiSetup = true },
                )
            }
        }
        ResetCategoryButton(category = SettingsCategory.MODE, settings = settings)
    }

    if (showSantaiSetup) {
        SantaiSetupDialog(
            settings = settings,
            onDismiss = { showSantaiSetup = false },
            onConfirmed = { provider, prefix ->
                showSantaiSetup = false
                settings.setSantaiDefaults(provider, prefix, settings.strSet("ab_buckets"))
                Toast.makeText(ctx, "Mode Santai aktif ($provider • $prefix)", Toast.LENGTH_SHORT).show()
            },
        )
    }
}

@Composable
fun WakeLockSettingsScreen(
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val ctx = LocalContext.current
    SettingsSubPageScaffold(
        title = "Wake Lock & Layar",
        subtitle = "Kontrol daya CPU & layar tetap menyala",
        onBack = onBack,
    ) {
        GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
            Column(Modifier.padding(16.dp)) {
                WakeLockSettingsSection(settings = settings)
            }
        }
        ResetActionButton(
            label = "Reset Wake Lock & Layar",
            tag = "settings_reset_wakelock",
            message = "Pengaturan WakeLock CPU, Keep Screen On, dan batas waktu aman akan dikembalikan ke bawaan.",
        ) {
            settings.put(SettingsStore.KEY_WAKE_CPU_GLOBAL, false)
            settings.put(SettingsStore.KEY_KEEP_SCREEN_ON_MODE, SettingsStore.KEEP_SCREEN_OFF)
            settings.put(SettingsStore.KEY_WAKE_AUTO_TRANSFER, true)
            settings.put(SettingsStore.KEY_WAKE_AUTO_BACKUP, true)
            settings.put(SettingsStore.KEY_WAKE_AUTO_AI_INDEX, true)
            settings.put(SettingsStore.KEY_WAKE_TIMEOUT_MINUTES, 30)
            com.nexoracloud.app.util.WakeLockManager.syncGlobal(ctx, settings)
        }
    }
}

@Composable
fun GallerySettingsScreen(
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val t = Nx.tokens
    val ctx = LocalContext.current
    val f = settings.appFlags
    var showFolderCounts by remember {
        mutableStateOf(settings.featureEnabled(FeatureSwitches.SHOW_FOLDER_MEDIA_COUNTS))
    }
    var liveMediaDetect by remember {
        mutableStateOf(settings.featureEnabled(FeatureSwitches.LIVE_NEW_MEDIA_DETECTION))
    }
    var showSelCfg by remember { mutableStateOf(false) }

    SettingsSubPageScaffold(
        title = "Kontrol & Tampilan Galeri",
        subtitle = "Pengelompokan, filter, gestur & mode pilih",
        onBack = onBack,
    ) {
        GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                CategorySwitchRow("Tampilkan bilah kontrol galeri", "Tampilkan opsi kelompok, urutkan, filter & tampilan di galeri", f.galleryControlsVisible, "flag_gal_controls") {
                    settings.updateAppFlags { copy(galleryControlsVisible = it) }
                }
                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.12f))
                CategorySwitchRow("Kelompokkan (hari / bulan / tahun)", "Aktifkan pilihan pengelompokan tanggal header", f.galleryGroupByEnabled, "flag_gal_group") {
                    settings.updateAppFlags { copy(galleryGroupByEnabled = it) }
                }
                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.12f))
                CategorySwitchRow("Urutkan & balik arah", "Tanggal & jam, nama, ukuran, dan jenis berkas", f.gallerySortEnabled, "flag_gal_sort") {
                    settings.updateAppFlags { copy(gallerySortEnabled = it) }
                }
                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.12f))
                CategorySwitchRow("Saring galeri", "Filter jenis, sumber, rentang tanggal, dan ukuran", f.galleryFilterEnabled, "flag_gal_filter") {
                    settings.updateAppFlags { copy(galleryFilterEnabled = it) }
                }
                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.12f))
                CategorySwitchRow("Mode tampilan (ori/daftar/grid/mosaik)", "Termasuk semi daftar-grid, ringkas & ingat per album", f.galleryViewModesEnabled, "flag_gal_view_modes") {
                    settings.updateAppFlags { copy(galleryViewModesEnabled = it) }
                }
                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.12f))
                CategorySwitchRow("Cubit untuk ubah kolom & penggulir cepat", "Gestur pinch 2–5 kolom dan fast scroller", f.galleryPinchColumnsEnabled && f.galleryFastScrollerEnabled, "flag_gal_pinch_fast") {
                    settings.updateAppFlags { copy(galleryPinchColumnsEnabled = it, galleryFastScrollerEnabled = it) }
                }
                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.12f))
                CategorySwitchRow("Ingat posisi gulir", "Kembali ke posisi terakhir saat berpindah album/tab", f.galleryRememberScrollEnabled, "flag_gal_scroll") {
                    settings.updateAppFlags { copy(galleryRememberScrollEnabled = it) }
                }
                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.12f))
                CategorySwitchRow("Mode pilih lanjut (geser & aksi kustom)", "Drag select, pratinjau tanpa batal pilihan & Urungkan", f.selectDragEnabled && f.selectBulkActionsEnabled, "flag_sel_advanced") {
                    settings.updateAppFlags { copy(selectDragEnabled = it, selectPreviewKeepSelection = it, selectBulkActionsEnabled = it, selectUndoEnabled = it) }
                }
                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.12f))
                CategorySwitchRow("Getar halus saat memilih", "Umpan balik haptik ringan pada interaksi pilih", f.selectHapticFeedback, "flag_sel_haptic") {
                    settings.updateAppFlags { copy(selectHapticFeedback = it) }
                }
                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.12f))
                CategorySwitchRow(
                    "Tampilkan jumlah media per folder",
                    "Tampilkan statistik foto, video, dokumen & audio di setiap folder sumber Telegram",
                    showFolderCounts,
                    "flag_show_folder_media_counts",
                ) {
                    showFolderCounts = it
                    settings.setFeatureEnabled(FeatureSwitches.SHOW_FOLDER_MEDIA_COUNTS, it)
                }
                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.12f))
                CategorySwitchRow(
                    "Deteksi media baru otomatis",
                    "Langsung tampilkan foto, video & file baru ke galeri beserta notifikasi saat app dibuka",
                    liveMediaDetect,
                    "flag_live_new_media_detection",
                ) {
                    liveMediaDetect = it
                    settings.setFeatureEnabled(FeatureSwitches.LIVE_NEW_MEDIA_DETECTION, it)
                }
            }
        }

        GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                SubPageActionRow(
                    icon = Icons.Rounded.Tune,
                    title = "Atur Tombol & Urutan Aksi Pilih",
                    subtitle = "Pilih & urutkan Buka dengan, Bagikan, Unggah, Pindah, dll.",
                    tag = "cat_gal_sel_actions",
                    onClick = { showSelCfg = true },
                )
                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.12f), modifier = Modifier.padding(horizontal = 4.dp))
                SubPageActionRow(
                    icon = Icons.Rounded.RestartAlt,
                    title = "Reset Tampilan Per-Album & Gulir",
                    subtitle = "Hapus semua tampilan khusus album & riwayat gulir",
                    tag = "cat_gal_reset_album_prefs",
                    onClick = {
                        GalleryPrefsStore.resetAll(ctx)
                        Toast.makeText(ctx, "Preferensi tampilan galeri & gulir direset", Toast.LENGTH_SHORT).show()
                    },
                )
            }
        }

        ResetCategoryButton(
            category = SettingsCategory.GALERI,
            settings = settings,
            label = "Reset Kontrol & Tampilan Galeri",
            onAfterReset = {
                showFolderCounts = settings.featureEnabled(FeatureSwitches.SHOW_FOLDER_MEDIA_COUNTS)
                liveMediaDetect = settings.featureEnabled(FeatureSwitches.LIVE_NEW_MEDIA_DETECTION)
            },
        )
    }

    if (showSelCfg) {
        SelectionActionOrderDialog(
            initialOrder = GalleryPrefsStore.loadSelectionActionsOrder(ctx),
            initialEnabled = GalleryPrefsStore.loadEnabledSelectionActions(ctx),
            onDismiss = { showSelCfg = false },
            onSave = { ord, en ->
                GalleryPrefsStore.saveSelectionActions(ctx, ord, en)
                showSelCfg = false
                Toast.makeText(ctx, "Urutan tombol aksi disimpan", Toast.LENGTH_SHORT).show()
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutomationSettingsScreen(
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val t = Nx.tokens
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val f = settings.appFlags
    val tgAuth by Graph.td.auth.collectAsState()
    val sessionStates by CloudSessionValidator.states.collectAsState()
    var saveSessionGlobal by remember { mutableStateOf(settings.isSaveSessionGlobal()) }
    var confirmClearSessions by remember { mutableStateOf(false) }
    var wipingSessions by remember { mutableStateOf(false) }

    SettingsSubPageScaffold(
        title = "Otomatisasi & Sesi Cloud",
        subtitle = "Aturan latar belakang, rapikan cepat & status sesi",
        onBack = onBack,
    ) {
        GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                SubPageActionRow(
                    icon = Icons.Rounded.CloudUpload,
                    title = "Jalankan Auto-Backup",
                    subtitle = "Mulai cadangan latar belakang sekarang",
                    tag = "cat_auto_backup_now",
                    onClick = {
                        AutoBackup.runNow(ctx)
                        Toast.makeText(ctx, "Auto-backup dimulai di latar belakang", Toast.LENGTH_SHORT).show()
                    },
                )
                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.12f), modifier = Modifier.padding(horizontal = 4.dp))
                SubPageActionRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "Rapikan Downloads Sekarang",
                    subtitle = "Pindahkan APK, foto & dok ke subfolder Nexora",
                    tag = "cat_auto_org_now",
                    onClick = {
                        scope.launch {
                            val res = AutoOrganizer.organizeDownloads(ctx, dryRun = false)
                            Toast.makeText(
                                ctx,
                                if (res.totalFound == 0) "Downloads sudah rapi"
                                else "Dirapikan ${res.totalMoved}/${res.totalFound} (APK ${res.apkCount}, Foto ${res.photoCount}, Dok ${res.docCount})",
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                )
                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.12f), modifier = Modifier.padding(horizontal = 4.dp))
                SubPageActionRow(
                    icon = Icons.Rounded.RestartAlt,
                    title = "Buka Ringkasan Beresin",
                    subtitle = "Periksa duplikat, aman dihapus & cache",
                    tag = "cat_auto_beresin_now",
                    onClick = { ShortcutNavigationBus.emit(ShortcutNavigationBus.ACTION_BERESIN) },
                )
            }
        }

        GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                CategorySwitchRow("Unggah otomatis per folder", "Berjalan di latar belakang; mati akan menghentikan antrean otomatis", f.autoUploadEnabled, "flag_auto_upload") {
                    settings.updateAppFlags { copy(autoUploadEnabled = it) }
                }
                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.12f))
                CategorySwitchRow("Hanya saat WiFi", "Batasi unggah otomatis di jaringan tanpa kuota seluler", f.autoUploadWifiOnly, "flag_auto_wifi", enabled = f.autoUploadEnabled) {
                    settings.updateAppFlags { copy(autoUploadWifiOnly = it) }
                }
                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.12f))
                CategorySwitchRow("Hanya saat diisi daya", "Tunggu perangkat tersambung pengisi daya", f.autoUploadChargingOnly, "flag_auto_charging", enabled = f.autoUploadEnabled) {
                    settings.updateAppFlags { copy(autoUploadChargingOnly = it) }
                }
                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.12f))
                CategorySwitchRow("Rapikan otomatis (APK/foto/dokumen)", "Kelompokkan berkas ke folder masing-masing", f.autoOrganizeEnabled, "flag_auto_org") {
                    settings.updateAppFlags { copy(autoOrganizeEnabled = it) }
                }
                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.12f))
                CategorySwitchRow("Tombol Beresin (duplikat, aman dihapus, sampah)", "Tampilkan ringkasan dulu sebelum membersihkan", f.cleanupBeresinEnabled, "flag_beresin") {
                    settings.updateAppFlags { copy(cleanupBeresinEnabled = it) }
                }
                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.12f))
                CategorySwitchRow("Bagikan sekali ketuk ke cloud favorit", "Aksi cepat menuju cloud pilihan Anda", f.quickShareFavEnabled, "flag_quick_fav") {
                    settings.updateAppFlags { copy(quickShareFavEnabled = it) }
                }
                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.12f))
                CategorySwitchRow("Notifikasi masalah (login/backup/kuota)", "Peringatan jika token kedaluwarsa, gagal backup, atau kuota penuh", f.issueNotificationsEnabled, "flag_issue_notif") {
                    settings.updateAppFlags { copy(issueNotificationsEnabled = it) }
                }
                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.12f))
                CategorySwitchRow("Widget & Quick Settings Tile", "Aktifkan pintasan layar utama dan panel cepat sistem", f.widgetEnabled && f.quickSettingsTileEnabled, "flag_widget_qs") {
                    settings.updateAppFlags { copy(widgetEnabled = it, quickSettingsTileEnabled = it) }
                }
            }
        }

        GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Sesi Cloud", color = t.accent, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                SaveSessionSwitchRow(
                    label = "Simpan Sesi Cloud (Global)",
                    subtitle = if (saveSessionGlobal) "Aktif (Default) — sesi tersimpan terenkripsi per layanan."
                    else "Nonaktif — semua layanan hanya memakai memori RAM hingga app ditutup.",
                    checked = saveSessionGlobal,
                    testTag = "settings_save_session_global",
                    onCheckedChange = {
                        saveSessionGlobal = it
                        settings.setSaveSessionGlobal(it)
                    },
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CloudStatusPill(connected = tgAuth.ready, label = "Telegram", sessionState = sessionStates[SettingsStore.PROVIDER_TELEGRAM])
                    CloudStatusPill(connected = settings.isProviderConnected(SettingsStore.PROVIDER_GDRIVE), label = "Drive", sessionState = sessionStates[SettingsStore.PROVIDER_GDRIVE])
                    CloudStatusPill(connected = settings.isProviderConnected(SettingsStore.PROVIDER_GITHUB), label = "GitHub", sessionState = sessionStates[SettingsStore.PROVIDER_GITHUB])
                    CloudStatusPill(connected = settings.isProviderConnected(SettingsStore.PROVIDER_WEBDAV), label = "WebDAV", sessionState = sessionStates[SettingsStore.PROVIDER_WEBDAV])
                    CloudStatusPill(connected = settings.isProviderConnected(SettingsStore.PROVIDER_FTP), label = "FTP/SFTP", sessionState = sessionStates[SettingsStore.PROVIDER_FTP])
                    CloudStatusPill(connected = settings.isProviderConnected(SettingsStore.PROVIDER_S3), label = "S3/R2", sessionState = sessionStates[SettingsStore.PROVIDER_S3])
                    CloudStatusPill(connected = settings.isProviderConnected(SettingsStore.PROVIDER_DROPBOX), label = "Dropbox", sessionState = sessionStates[SettingsStore.PROVIDER_DROPBOX])
                }
                PrimaryButton(
                    text = "Hapus Semua Sesi Cloud",
                    onClick = { confirmClearSessions = true },
                    tonal = true,
                    icon = Icons.AutoMirrored.Rounded.Logout,
                    modifier = Modifier.fillMaxWidth().testTag("settings_clear_all_sessions_btn"),
                )
            }
        }

        ResetCategoryButton(
            category = SettingsCategory.OTOMATISASI,
            settings = settings,
            label = "Reset Otomatisasi & Sesi Cloud",
            onAfterReset = { saveSessionGlobal = settings.isSaveSessionGlobal() },
        )
    }

    if (confirmClearSessions) {
        AlertDialog(
            onDismissRequest = { if (!wipingSessions) confirmClearSessions = false },
            title = { Text("Hapus Semua Sesi Cloud?", fontWeight = FontWeight.ExtraBold) },
            text = {
                Text("Seluruh sesi login, token, dan kredensial Telegram, Google Drive, GitHub, WebDAV, FTP/SFTP, S3/R2, dan Dropbox di perangkat ini akan dihapus tanpa menghapus file asli Anda di server cloud.")
            },
            confirmButton = {
                TextButton(
                    enabled = !wipingSessions,
                    colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFEF4444)),
                    onClick = {
                        wipingSessions = true
                        scope.launch {
                            runCatching { Graph.td.logoutAndWipe { settings.clearTelegramAuthData() } }
                            runCatching { GoogleAuthManager.signOutProvider(ctx, settings, SettingsStore.PROVIDER_GDRIVE) }
                            runCatching { GitHubAuthManager.logout(settings) }
                            runCatching { DropboxAuthManager.logout(settings) }
                            settings.clearAllCloudSessions()
                            wipingSessions = false
                            confirmClearSessions = false
                            Toast.makeText(ctx, "Semua sesi cloud berhasil diputuskan", Toast.LENGTH_LONG).show()
                        }
                    },
                ) { Text("Ya, Hapus Semua Sesi", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(enabled = !wipingSessions, onClick = { confirmClearSessions = false }) { Text("Batal") }
            },
        )
    }
}

@Composable
fun OpenWithSettingsScreen(
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val t = Nx.tokens
    val ctx = LocalContext.current
    val f = settings.appFlags

    SettingsSubPageScaffold(
        title = "Penampil Berkas & Pemutar",
        subtitle = "Menu Buka dengan, VideoView/ExoPlayer & tipe berkas",
        onBack = onBack,
    ) {
        GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                CategorySwitchRow("Aktifkan menu Buka dengan", "Pilih penampil internal/eksternal dengan 'Selalu pakai ini'", f.openWithMenuEnabled, "flag_ow_menu") {
                    settings.updateAppFlags { copy(openWithMenuEnabled = it) }
                }
                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.12f))
                CategorySwitchRow("Pemutar bawaan Android (VideoView/MediaPlayer)", "Gunakan mesin ringan bawaan Android; nonaktif memakai ExoPlayer", f.playerUseNativeAndroid, "flag_player_native") {
                    settings.updateAppFlags { copy(playerUseNativeAndroid = it) }
                }
                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.12f))
                CategorySwitchRow("Izinkan cadangan ExoPlayer saat gagal", "Tawarkan tombol coba ExoPlayer bila format tak didukung", f.playerFallbackExoAllowed, "flag_player_fallback") {
                    settings.updateAppFlags { copy(playerFallbackExoAllowed = it) }
                }
                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.12f))
                CategorySwitchRow("Tampilkan Gambar", "Penampil foto bawaan Nexora", f.openWithShowImage, "flag_ow_image") {
                    settings.updateAppFlags { copy(openWithShowImage = it) }
                }
                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.12f))
                CategorySwitchRow("Tampilkan Video / Musik", "Pemutar video & audio internal", f.openWithShowVideoAudio, "flag_ow_video") {
                    settings.updateAppFlags { copy(openWithShowVideoAudio = it) }
                }
                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.12f))
                CategorySwitchRow("Tampilkan Arsip (termasuk terpecah)", "Inspeksi isi ZIP & deteksi .001/.part/.z01", f.openWithShowArchive, "flag_ow_archive") {
                    settings.updateAppFlags { copy(openWithShowArchive = it) }
                }
                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.12f))
                CategorySwitchRow("Tampilkan Teks / Kode", "Pratinjau cepat teks, JSON, XML & kode", f.openWithShowText, "flag_ow_text") {
                    settings.updateAppFlags { copy(openWithShowText = it) }
                }
                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.12f))
                CategorySwitchRow("Tampilkan PDF", "Penampil dokumen PDF bawaan Android", f.openWithShowPdf, "flag_ow_pdf") {
                    settings.updateAppFlags { copy(openWithShowPdf = it) }
                }
                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.12f))
                CategorySwitchRow("Tampilkan Info + Magic Bytes", "Periksa metadata & keaslian tipe berkas", f.openWithShowInfoMagic, "flag_ow_info_magic") {
                    settings.updateAppFlags { copy(openWithShowInfoMagic = it) }
                }
                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.12f))
                CategorySwitchRow("Tampilkan Aplikasi lain", "Buka berkas menggunakan aplikasi eksternal", f.openWithShowExternal, "flag_ow_external") {
                    settings.updateAppFlags { copy(openWithShowExternal = it) }
                }
            }
        }

        GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                SubPageActionRow(
                    icon = Icons.Rounded.RestartAlt,
                    title = "Reset Pilihan 'Selalu pakai ini'",
                    subtitle = "Tampilkan kembali menu Buka dengan untuk semua jenis berkas",
                    tag = "cat_ow_reset_defaults",
                    onClick = {
                        OpenWithStore.clearAll(ctx)
                        Toast.makeText(ctx, "Pilihan bawaan Buka dengan direset", Toast.LENGTH_SHORT).show()
                    },
                )
            }
        }

        ResetCategoryButton(
            category = SettingsCategory.BUKA_DENGAN,
            settings = settings,
            label = "Reset Penampil Berkas & Pemutar",
        )
    }
}

@Composable
fun DeveloperOptionsScreen(
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val t = Nx.tokens
    val ctx = LocalContext.current
    var ramHud by remember { mutableStateOf(settings.featureEnabled(FeatureSwitches.DEBUG_RAM_HUD)) }
    var floatingDebug by remember { mutableStateOf(settings.featureEnabled(FeatureSwitches.FLOATING_DEBUG_BUTTON)) }
    var ramMonitor by remember { mutableStateOf(settings.featureEnabled(FeatureSwitches.DEBUG_RAM_MONITOR_ENABLED)) }
    var smartAi by remember { mutableStateOf(settings.featureEnabled(FeatureSwitches.SMART_GALLERY_AI_INDEXING)) }
    var activityLogOn by remember { mutableStateOf(settings.featureEnabled(FeatureSwitches.ACTIVITY_LOG_ENABLED)) }
    var healthDiagOn by remember { mutableStateOf(settings.featureEnabled(FeatureSwitches.HEALTH_DIAGNOSTICS_ENABLED)) }

    SettingsSubPageScaffold(
        title = "Opsi Developer & ML Kit",
        subtitle = "Pisahkan sakelar mesin latar (hemat RAM & baterai) dari widget melayang",
        onBack = onBack,
    ) {
        GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Visibilitas Widget Melayang (UI)", color = t.accent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
                CategorySwitchRow("Widget RAM Melayang (Draggable)", "Tampilkan/sembunyikan kapsul RAM yang bisa digeser bebas", ramHud, "settings_switch_ram_hud") {
                    ramHud = it
                    settings.setFeatureEnabled(FeatureSwitches.DEBUG_RAM_HUD, it)
                }
                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.12f))
                CategorySwitchRow("Tombol Debug Melayang", "Tampilkan/sembunyikan pintasan Debug Center yang bisa digeser", floatingDebug, "settings_switch_floating_debug") {
                    floatingDebug = it
                    settings.setFeatureEnabled(FeatureSwitches.FLOATING_DEBUG_BUTTON, it)
                }
            }
        }

        GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Mesin & Pencatatan Latar (Hemat RAM & Baterai)", color = t.accent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
                CategorySwitchRow("Pantau RAM Real-Time", "Matikan untuk menghentikan loop pemantauan RAM secara penuh", ramMonitor, "cat_dev_ram_mon") {
                    ramMonitor = it
                    settings.setFeatureEnabled(FeatureSwitches.DEBUG_RAM_MONITOR_ENABLED, it)
                }
                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.12f))
                CategorySwitchRow("Pencatatan Log Aktivitas", "Matikan untuk menghentikan perekaman riwayat aktivitas di latar", activityLogOn, "cat_dev_activity_log") {
                    activityLogOn = it
                    settings.setFeatureEnabled(FeatureSwitches.ACTIVITY_LOG_ENABLED, it)
                }
                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.12f))
                CategorySwitchRow("Log Error & Diagnostik Otomatis", "Matikan untuk menghentikan perekaman error & diagnostik di latar", healthDiagOn, "cat_dev_health_diag") {
                    healthDiagOn = it
                    settings.setFeatureEnabled(FeatureSwitches.HEALTH_DIAGNOSTICS_ENABLED, it)
                }
                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.12f))
                CategorySwitchRow("Indeks Pintar AI Lokal (ML Kit)", "Matikan untuk menghentikan pekerja indeks di latar", smartAi, "cat_dev_smart_ai") {
                    smartAi = it
                    settings.setFeatureEnabled(FeatureSwitches.SMART_GALLERY_AI_INDEXING, it)
                    SmartGalleryIndexer.schedule(ctx, settings, immediate = it)
                }
            }
        }

        ResetActionButton(
            label = "Reset Opsi Developer & ML Kit",
            tag = "settings_reset_cat_developer",
            message = "Sakelar widget melayang, pantau RAM, log aktivitas, log diagnostik, dan indeks lokal ML Kit dikembalikan ke bawaan.",
        ) {
            settings.setFeatureEnabled(FeatureSwitches.DEBUG_RAM_HUD, false)
            settings.setFeatureEnabled(FeatureSwitches.FLOATING_DEBUG_BUTTON, false)
            settings.setFeatureEnabled(FeatureSwitches.DEBUG_RAM_MONITOR_ENABLED, true)
            settings.setFeatureEnabled(FeatureSwitches.ACTIVITY_LOG_ENABLED, true)
            settings.setFeatureEnabled(FeatureSwitches.HEALTH_DIAGNOSTICS_ENABLED, true)
            settings.setFeatureEnabled(FeatureSwitches.SMART_GALLERY_AI_INDEXING, true)
            SmartGalleryIndexer.schedule(ctx, settings)
            ramHud = false
            floatingDebug = false
            ramMonitor = true
            activityLogOn = true
            healthDiagOn = true
            smartAi = true
        }
        Spacer(Modifier.height(4.dp))
    }
}
