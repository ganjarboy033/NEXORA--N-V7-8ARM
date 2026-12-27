package com.nexoracloud.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AppShortcut
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nexoracloud.app.data.AppHealthLogger
import com.nexoracloud.app.data.FeatureSwitches
import com.nexoracloud.app.data.SettingsStore
import com.nexoracloud.app.ui.components.GlassField
import com.nexoracloud.app.ui.components.GlassSurface
import com.nexoracloud.app.ui.components.PrimaryButton
import com.nexoracloud.app.ui.theme.Nx
import com.nexoracloud.app.util.AppIdentityManager
import com.nexoracloud.app.util.BatteryOptimizationHelper

@Composable
fun ScreenHeader(title: String, onBack: () -> Unit) {
    val t = Nx.tokens
    Row(
        Modifier.statusBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        GlassSurface(Modifier.size(48.dp), shape = CircleShape, strong = true, onClick = onBack) {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", tint = t.palette.text)
            }
        }
        Text(title, color = t.palette.text, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
    }
}

/** Header tetap di atas area gulir dengan latar kaca buram & inset status bar aman. */
@Composable
fun PinnedScreenHeader(
    title: String,
    onBack: () -> Unit,
    subtitle: String? = null,
    scrolled: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val t = Nx.tokens
    Column(
        Modifier
            .fillMaxWidth()
            .background(t.palette.bg.copy(alpha = if (t.perf.glassEffects) 0.88f else 0.98f))
            .statusBarsPadding(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GlassSurface(
                Modifier.size(48.dp).testTag("header_back_button"),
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
                    title,
                    color = t.palette.text,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 20.sp,
                    maxLines = 1,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        subtitle,
                        color = t.palette.muted,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                    )
                }
            }
            actions()
        }
        if (scrolled) {
            HorizontalDivider(color = t.palette.muted.copy(alpha = 0.16f))
        }
    }
}

private data class SettingsMenuItem(
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val route: String,
    val tag: String,
    val badge: String? = null,
    val keywords: String = "",
)

private data class SettingsSectionGroup(
    val header: String,
    val items: List<SettingsMenuItem>,
)

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        color = Nx.tokens.accent,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 18.dp, bottom = 7.dp),
    )
}

@Composable
private fun SettingsMenuRow(
    item: SettingsMenuItem,
    onClick: () -> Unit,
) {
    val t = Nx.tokens
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag(item.tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(t.accent.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = item.title,
                tint = t.accent,
                modifier = Modifier.size(19.dp),
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = item.title,
                color = t.palette.text,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.subtitle,
                color = t.palette.muted,
                fontSize = 12.sp,
                lineHeight = 15.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!item.badge.isNullOrBlank()) {
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(t.accent.copy(alpha = 0.14f))
                    .padding(horizontal = 9.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = item.badge,
                    color = t.accent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    maxLines = 1,
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = t.palette.muted.copy(alpha = 0.8f),
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
fun SettingsScreen(
    settings: SettingsStore,
    padding: PaddingValues,
    onBack: () -> Unit,
    onRoute: (String) -> Unit,
    scrollState: ScrollState = rememberScrollState(),
    hoistedSearchQuery: String? = null,
    onHoistedSearchQueryChange: ((String) -> Unit)? = null,
) {
    val t = Nx.tokens
    val ctx = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var batteryIgnored by remember { mutableStateOf(BatteryOptimizationHelper.isIgnoringBatteryOptimizations(ctx)) }
    val isMiui = remember { BatteryOptimizationHelper.isMiuiOrHyperOs(ctx) }
    val showBatteryBanner = settings.featureEnabled(FeatureSwitches.BATTERY_BANNER_ENABLED)
    var localSearchQuery by remember { mutableStateOf("") }
    val searchQuery = hoistedSearchQuery ?: localSearchQuery
    val setSearchQuery: (String) -> Unit = { q ->
        if (onHoistedSearchQueryChange != null) onHoistedSearchQueryChange(q) else localSearchQuery = q
    }
    var confirmResetAll by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) {
                batteryIgnored = BatteryOptimizationHelper.isIgnoringBatteryOptimizations(ctx)
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val verName = settings.appVersionName
    val verCode = settings.appVersionCode
    val activePerfLabel = settings.performancePreset.label
    val activeIcon = AppIdentityManager.iconOption(settings.str(SettingsStore.KEY_APP_ICON_ID, AppIdentityManager.DEFAULT_ICON_ID))
    val effectiveName = AppIdentityManager.effectiveAppName(settings)
    val effectiveTagline = AppIdentityManager.effectiveTagline(settings)
    val hasHealthErrors = remember { AppHealthLogger.hasErrors(ctx) }

    val sections = remember(activePerfLabel, verName, verCode) {
        listOf(
            SettingsSectionGroup(
                header = "PERFORMA & PERILAKU",
                items = listOf(
                    SettingsMenuItem(
                        icon = Icons.Rounded.Speed,
                        title = "Mode Performa & Efek Visual",
                        subtitle = "Lite, Standar, Ekstra, Premium & switch manual",
                        route = "performance",
                        tag = "settings_row_performance",
                        badge = activePerfLabel,
                        keywords = "performa lite standar ekstra premium animasi efek visual fps lag kustom tier",
                    ),
                    SettingsMenuItem(
                        icon = Icons.Rounded.Settings,
                        title = "Umum & Folder Unduhan",
                        subtitle = "Lokasi SD/OTG, awalan unggahan & penanda HP",
                        route = "general",
                        tag = "settings_row_general",
                        keywords = "umum folder unduhan sd card otg saf awalan unggahan perangkat device tag",
                    ),
                    SettingsMenuItem(
                        icon = Icons.Rounded.SwapVert,
                        title = "Perilaku & Download Turbo",
                        subtitle = "Dual-lane turbo, retry, OAuth & hapus ke Aman",
                        route = "behavior",
                        tag = "settings_row_behavior",
                        keywords = "perilaku turbo dual lane download retry oauth baterai animasi kaca anti kill notifikasi progres",
                    ),
                    SettingsMenuItem(
                        icon = Icons.Rounded.Bolt,
                        title = "Wake Lock & Layar",
                        subtitle = "Jaga CPU aktif, Keep Screen On & timeout",
                        route = "wakelock",
                        tag = "settings_row_wakelock",
                        keywords = "wake lock wakelock cpu layar menyala keep screen on timeout cas baterai",
                    ),
                ),
            ),
            SettingsSectionGroup(
                header = "TAMPILAN & GALERI",
                items = listOf(
                    SettingsMenuItem(
                        icon = Icons.Rounded.Palette,
                        title = "Tampilan & Tema",
                        subtitle = "8 tema kaca, gerak, kolom grid, label jam & kualitas foto",
                        route = "appearance",
                        tag = "settings_row_appearance",
                        keywords = "tema gelap terang liquid glass animasi kolom grid label jam kualitas foto transparansi",
                    ),
                    SettingsMenuItem(
                        icon = Icons.Rounded.AppShortcut,
                        title = "Ikon & Nama Aplikasi",
                        subtitle = "4 ikon adaptif, preset nama & privasi launcher",
                        route = "app_identity",
                        tag = "settings_row_app_identity",
                        keywords = "ikon nama aplikasi launcher alias adaptif privasi penyamaran",
                    ),
                    SettingsMenuItem(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "Cosmic Storage Orbit",
                        subtitle = "Aktif/nonaktif, geometri, partikel, cincin, gestur & FPS",
                        route = "orbit_settings",
                        tag = "settings_row_orbit",
                        keywords = "cosmic orbit radial partikel cincin blur fps tab foto area kosong tekan lama",
                    ),
                    SettingsMenuItem(
                        icon = Icons.Rounded.NotificationsActive,
                        title = "Notifikasi & Toast Engine",
                        subtitle = "Gaya visual, posisi layar, durasi & haptic",
                        route = "toast_settings",
                        tag = "settings_row_toast",
                        keywords = "notifikasi toast engine gaya posisi durasi haptic fallback",
                    ),
                    SettingsMenuItem(
                        icon = Icons.Rounded.PhotoLibrary,
                        title = "Kontrol & Tampilan Galeri",
                        subtitle = "Kelompok, urut, filter, gestur, jumlah media & aksi pilih",
                        route = "gallery_settings",
                        tag = "settings_row_gallery",
                        keywords = "galeri kontrol kelompok hari bulan tahun urut filter saring mosaik pinch cubit gulir drag select haptik jumlah folder aksi pilih reset album",
                    ),
                    SettingsMenuItem(
                        icon = Icons.Rounded.OpenInNew,
                        title = "Penampil Berkas & Pemutar",
                        subtitle = "Buka dengan, VideoView/ExoPlayer & tipe berkas",
                        route = "open_with_settings",
                        tag = "settings_row_open_with",
                        keywords = "buka dengan pemutar videoview mediaplayer exoplayer gambar video musik audio arsip zip teks kode pdf magic bytes selalu pakai ini",
                    ),
                    SettingsMenuItem(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "Highlight File & Auto-Locate",
                        subtitle = "Efek kedip 5 detik, Mode RGB, Neon Ungu & warna kustom",
                        route = "highlight_settings",
                        tag = "settings_row_highlight",
                        keywords = "highlight kedip rgb pelangi neon ungu kuning emas cyan auto locate lihat file notifikasi riwayat",
                    ),
                ),
            ),
            SettingsSectionGroup(
                header = "CLOUD & TRANSFER",
                items = listOf(
                    SettingsMenuItem(
                        icon = Icons.Rounded.PhoneAndroid,
                        title = "Folder HP & Channel Pribadi",
                        subtitle = "Penandaan nama HP & catatan/file channel",
                        route = "device_channels",
                        tag = "settings_row_device_channels",
                        keywords = "folder hp perangkat device channel pribadi catatan",
                    ),
                    SettingsMenuItem(
                        icon = Icons.AutoMirrored.Rounded.Send,
                        title = "Telegram & Channel",
                        subtitle = "Login nomor HP/OTP, folder & multi-channel",
                        route = "cloud",
                        tag = "settings_row_cloud",
                        keywords = "telegram login otp channel tdlib akun",
                    ),
                    SettingsMenuItem(
                        icon = Icons.Rounded.Cloud,
                        title = "Google Drive, OAuth & GitHub",
                        subtitle = "Koneksi cloud, WebDAV, FTP, S3 & Dropbox",
                        route = "sources",
                        tag = "settings_row_sources",
                        keywords = "google drive oauth client id github pat webdav ftp sftp s3 r2 dropbox",
                    ),
                    SettingsMenuItem(
                        icon = Icons.Rounded.SwapVert,
                        title = "Transfer & Antrean",
                        subtitle = "Progres unggah/unduh, riwayat & arsip",
                        route = "transfers",
                        tag = "settings_row_transfers",
                        keywords = "transfer antrean unggah unduh riwayat arsip",
                    ),
                    SettingsMenuItem(
                        icon = Icons.Rounded.Speed,
                        title = "Transfer & Performa Lanjutan",
                        subtitle = "Bandwidth, cooling suhu, keep-alive & checksum",
                        route = "transfer_advanced",
                        tag = "settings_row_transfer_advanced",
                        keywords = "bandwidth pembatas kecepatan cooling suhu keep alive wifilock jadwal checksum sha256",
                    ),
                ),
            ),
            SettingsSectionGroup(
                header = "CADANGAN & PENYIMPANAN",
                items = listOf(
                    SettingsMenuItem(
                        icon = Icons.Rounded.AutoMode,
                        title = "Auto-Backup & Enkripsi",
                        subtitle = "Target cloud, jadwal jam & pilihan album",
                        route = "backup",
                        tag = "settings_row_backup",
                        keywords = "auto backup enkripsi jadwal target cloud album",
                    ),
                    SettingsMenuItem(
                        icon = Icons.Rounded.Folder,
                        title = "Aturan Backup & Restore Folder",
                        subtitle = "Mirror 1:1, mapping, auto-sort & dry-run",
                        route = "folder_rules",
                        tag = "settings_row_folder_rules",
                        keywords = "aturan folder mirror mapping auto sort dry run restore",
                    ),
                    SettingsMenuItem(
                        icon = Icons.Rounded.SwapVert,
                        title = "Deteksi Beda Folder",
                        subtitle = "Pindai lokasi berbeda lokal vs cloud",
                        route = "cross_folder",
                        tag = "settings_row_cross_folder",
                        keywords = "deteksi beda folder cross folder scanner selaraskan",
                    ),
                    SettingsMenuItem(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "Otomatisasi & Sesi Cloud",
                        subtitle = "Aturan latar, rapikan cepat & status 7 sesi",
                        route = "automation_settings",
                        tag = "settings_row_automation",
                        keywords = "otomatisasi unggah otomatis wifi cas rapikan downloads beresin bagikan cepat widget tile notifikasi masalah sesi cloud global hapus sesi",
                    ),
                    SettingsMenuItem(
                        icon = Icons.Rounded.Shield,
                        title = "Scan Sinkronisasi & Aman Dihapus",
                        subtitle = "Verifikasi anti-korup lintas cloud sebelum hapus",
                        route = "sync_scan",
                        tag = "settings_row_sync_scan",
                        keywords = "scan sinkronisasi aman dihapus anti korup verifikasi",
                    ),
                    SettingsMenuItem(
                        icon = Icons.Rounded.ContentCopy,
                        title = "Deteksi Duplikat",
                        subtitle = "Lintas folder, cloud & perangkat (SHA-256)",
                        route = "duplicates",
                        tag = "settings_row_duplicates",
                        keywords = "duplikat sha256 kembar preview",
                    ),
                    SettingsMenuItem(
                        icon = Icons.Rounded.Delete,
                        title = "Sampah",
                        subtitle = "Pulihkan berkas dalam 30 hari",
                        route = "trash",
                        tag = "settings_row_trash",
                        keywords = "sampah trash pulihkan hapus 30 hari",
                    ),
                    SettingsMenuItem(
                        icon = Icons.Rounded.PieChart,
                        title = "Storage & Analitik",
                        subtitle = "Analitik multi-cloud, Magic Bytes & kapasitas volume",
                        route = "storage",
                        tag = "settings_row_storage",
                        keywords = "storage analitik multi cloud magic bytes kapasitas volume sd otg",
                    ),
                    SettingsMenuItem(
                        icon = Icons.Rounded.Storage,
                        title = "Memori & Penyimpanan",
                        subtitle = "Cache aplikasi, TDLib & brankas lokal",
                        route = "memory",
                        tag = "settings_row_memory",
                        keywords = "memori penyimpanan cache thumbnail tdlib bersihkan",
                    ),
                ),
            ),
            SettingsSectionGroup(
                header = "KEAMANAN & DATA",
                items = listOf(
                    SettingsMenuItem(
                        icon = Icons.Rounded.Shield,
                        title = "Privasi & Brankas Aman",
                        subtitle = "Biometrik, Flip-to-Lock, RAM-only, PIN & enkripsi",
                        route = "privacy",
                        tag = "settings_row_privacy",
                        keywords = "privasi keamanan kunci biometrik flip to lock konfirmasi hapus ram only brankas aman pin sandi portabel xor zip",
                    ),
                    SettingsMenuItem(
                        icon = Icons.Rounded.VerifiedUser,
                        title = "Izin & Scope API",
                        subtitle = "Scope modular OAuth Google & GitHub",
                        route = "api_scopes",
                        tag = "settings_row_api_scopes",
                        keywords = "izin scope api oauth google github",
                    ),
                    SettingsMenuItem(
                        icon = Icons.Rounded.FolderZip,
                        title = "Data & Konfigurasi Lokal",
                        subtitle = "Ekspor/impor JSON, folder SAF & reset lokal total",
                        route = "local_data",
                        tag = "settings_row_local_data",
                        keywords = "simpan konfigurasi pulihkan json ekspor impor rahasia backup eksternal saf buang data reset lokal total",
                    ),
                ),
            ),
            SettingsSectionGroup(
                header = "DIAGNOSTIK & INFO",
                items = listOf(
                    SettingsMenuItem(
                        icon = Icons.Rounded.BugReport,
                        title = "Debug & Diagnostik Center",
                        subtitle = "RAM/JVM detail, Tokeninfo, HTTP, TDLib & SHA-1",
                        route = "debug",
                        tag = "settings_row_debug",
                        keywords = "debug diagnostik ram jvm tokeninfo http tdlib sha1",
                    ),
                    SettingsMenuItem(
                        icon = Icons.Rounded.BugReport,
                        title = "Log Error & Diagnostik Modul",
                        subtitle = "Pantau catatan startup & error modul lokal",
                        route = "health_logs",
                        tag = "settings_row_health_logs",
                        keywords = "log error diagnostik modul startup crash",
                    ),
                    SettingsMenuItem(
                        icon = Icons.Rounded.Memory,
                        title = "Opsi Developer & ML Kit",
                        subtitle = "HUD RAM, debug melayang & indeks lokal",
                        route = "developer_options",
                        tag = "settings_row_developer_options",
                        keywords = "developer hud ram jvm debug melayang pantau ml kit indeks pintar",
                    ),
                    SettingsMenuItem(
                        icon = Icons.Rounded.History,
                        title = "Riwayat Aktivitas",
                        subtitle = "Catatan aksi pengguna & transfer",
                        route = "activity",
                        tag = "settings_row_activity",
                        keywords = "riwayat aktivitas log transfer",
                    ),
                    SettingsMenuItem(
                        icon = Icons.Rounded.Info,
                        title = "Tentang Aplikasi & Developer",
                        subtitle = "Nexora Cloud v$verName (Build $verCode) • GANDZAR",
                        route = "about",
                        tag = "settings_row_about",
                        keywords = "tentang aplikasi versi build gandzar lisensi",
                    ),
                ),
            ),
        )
    }

    val filteredSections = remember(sections, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) {
            sections
        } else {
            sections.mapNotNull { group ->
                val matched = group.items.filter { item ->
                    group.header.lowercase().contains(q) ||
                        item.title.lowercase().contains(q) ||
                        item.subtitle.lowercase().contains(q) ||
                        item.keywords.contains(q)
                }
                if (matched.isEmpty()) null else group.copy(items = matched)
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        PinnedScreenHeader(
            title = "Pengaturan",
            onBack = onBack,
            scrolled = scrollState.value > 6,
        )
        Column(
            Modifier
                .weight(1f)
                .clipToBounds()
                .verticalScroll(scrollState)
                .navigationBarsPadding()
                .padding(horizontal = 14.dp)
                .padding(top = 6.dp, bottom = 28.dp),
        ) {
            // Hero identitas ringkas & tenang
            GlassSurface(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                shape = RoundedCornerShape(22.dp),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Image(
                        painter = painterResource(activeIcon.previewRes),
                        contentDescription = "Ikon aplikasi $effectiveName",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(17.dp))
                            .border(1.5.dp, t.accent.copy(alpha = 0.4f), RoundedCornerShape(17.dp)),
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            effectiveName,
                            color = t.palette.text,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            effectiveTagline,
                            color = t.palette.muted,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "v$verName • Build $verCode",
                            color = t.accent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                        )
                    }
                }
            }

            // Peringatan hanya muncul bila memang ada error startup modul
            if (hasHealthErrors) {
                GlassSurface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                        .testTag("settings_health_warning_card"),
                    shape = RoundedCornerShape(18.dp),
                    strong = true,
                    onClick = { onRoute("health_logs") },
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Rounded.BugReport, contentDescription = "Peringatan diagnostik", tint = MaterialTheme.colorScheme.error)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Peringatan Diagnostik Modul", fontWeight = FontWeight.Bold, color = t.palette.text, fontSize = 14.sp)
                            Text("Ditemukan error saat inisialisasi startup modul.", color = t.palette.muted, fontSize = 12.sp)
                        }
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.error) {
                            Text(
                                text = "!",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                color = MaterialTheme.colorScheme.onError,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
            }

            // Pencarian langsung antar menu (tanpa accordion)
            GlassField(
                value = searchQuery,
                onValueChange = setSearchQuery,
                label = "Cari pengaturan atau menu…",
                modifier = Modifier
                    .padding(bottom = 6.dp)
                    .testTag("settings_search_input"),
            )

            // Banner optimasi baterai kondisional
            if (showBatteryBanner && !batteryIgnored) {
                val accentColor = Color(0xFFF59E0B)
                GlassSurface(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 4.dp)
                        .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                        .testTag("settings_battery_banner"),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(
                                Modifier.size(36.dp).clip(CircleShape).background(accentColor.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.BatteryAlert, contentDescription = null, tint = accentColor)
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Optimasi Baterai Masih Aktif",
                                    color = t.palette.text,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.sp,
                                )
                                Text(
                                    "Abaikan agar transfer latar belakang tidak diputus sistem.",
                                    color = t.palette.muted,
                                    fontSize = 11.5.sp,
                                )
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PrimaryButton(
                                text = "Abai Optimasi",
                                onClick = { BatteryOptimizationHelper.requestIgnoreBatteryOptimizations(ctx) },
                                modifier = Modifier.weight(1f).testTag("settings_ignore_battery_btn"),
                            )
                            PrimaryButton(
                                text = if (isMiui) "Autostart MIUI" else "Izin Latar",
                                onClick = { BatteryOptimizationHelper.openMiuiAutostartSettings(ctx) },
                                tonal = true,
                                modifier = Modifier.weight(1f).testTag("settings_miui_autostart_btn"),
                            )
                        }
                    }
                }
            }

            if (filteredSections.isEmpty()) {
                GlassSurface(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("Tidak ada menu yang cocok", color = t.palette.text, fontWeight = FontWeight.Bold)
                        Text(
                            "Coba kata kunci lain seperti Telegram, Galeri, Orbit, Wake Lock, atau Backup.",
                            color = t.palette.muted,
                            fontSize = 12.sp,
                        )
                    }
                }
            } else {
                filteredSections.forEach { group ->
                    SettingsSectionHeader(group.header)
                    GlassSurface(
                        Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            group.items.forEachIndexed { idx, item ->
                                SettingsMenuRow(
                                    item = item,
                                    onClick = { onRoute(item.route) },
                                )
                                if (idx < group.items.lastIndex) {
                                    HorizontalDivider(
                                        color = t.palette.muted.copy(alpha = 0.12f),
                                        modifier = Modifier.padding(start = 62.dp, end = 14.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            PrimaryButton(
                text = "Reset Semua Pengaturan (Data Aman)",
                onClick = { confirmResetAll = true },
                tonal = true,
                icon = Icons.Rounded.RestartAlt,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 20.dp)
                    .testTag("settings_reset_all_prefs"),
            )
            Spacer(Modifier.height(6.dp))
        }
    }

    if (confirmResetAll) {
        AlertDialog(
            onDismissRequest = { confirmResetAll = false },
            title = { Text("Reset Semua Pengaturan?", fontWeight = FontWeight.ExtraBold) },
            text = {
                Text("Semua sakelar dan mode kembali ke bawaan (Mode Ori yang bersih & luas). Tidak ada foto, file, brankas Aman, atau sesi cloud yang dihapus.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        settings.resetAllPreferences()
                        confirmResetAll = false
                        Toast.makeText(ctx, "Seluruh pengaturan dikembalikan ke bawaan", Toast.LENGTH_SHORT).show()
                    },
                ) { Text("Ya, Reset Pengaturan", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmResetAll = false }) { Text("Batal") }
            },
        )
    }
}
