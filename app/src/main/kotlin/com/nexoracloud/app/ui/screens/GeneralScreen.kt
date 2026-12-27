package com.nexoracloud.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import com.nexoracloud.app.Graph
import com.nexoracloud.app.data.DeviceTagManager
import com.nexoracloud.app.data.SettingsStore
import com.nexoracloud.app.data.ThumbCache
import com.nexoracloud.app.data.vault.PortableCryptoEngine
import com.nexoracloud.app.data.vault.PortableFormat
import com.nexoracloud.app.ui.components.GlassField
import com.nexoracloud.app.ui.components.GlassSurface
import com.nexoracloud.app.ui.components.PrimaryButton
import com.nexoracloud.app.ui.components.TurboDownloadCard
import com.nexoracloud.app.ui.components.pressable
import com.nexoracloud.app.ui.theme.Nx
import com.nexoracloud.app.util.ShortcutNavigationBus
import com.nexoracloud.app.util.authenticate
import com.nexoracloud.app.util.humanSize
import java.io.File

private fun dirSize(f: File): Long = if (!f.exists()) 0L else if (f.isFile) f.length() else f.listFiles()?.sumOf { dirSize(it) } ?: 0L

@Composable
private fun Card(title: String, hint: String? = null, content: @Composable () -> Unit) {
    GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, color = Nx.tokens.palette.text, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                if (!hint.isNullOrBlank()) {
                    Text(hint, color = Nx.tokens.palette.muted, fontSize = 12.sp, lineHeight = 16.5.sp)
                }
            }
            content()
        }
    }
}

@Composable
private fun Toggle(label: String, hint: String, checked: Boolean, tag: String = "", onChange: (Boolean) -> Unit) {
    val t = Nx.tokens
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(label, color = t.palette.text, fontWeight = FontWeight.SemiBold)
            Text(hint, color = t.palette.muted, fontSize = 12.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            modifier = if (tag.isNotBlank()) Modifier.testTag(tag) else Modifier,
        )
    }
}

/** kind: general | behavior | privacy | memory */
@Composable
fun GeneralScreen(kind: String, settings: SettingsStore, padding: PaddingValues, onBack: () -> Unit) {
    val t = Nx.tokens
    val ctx = LocalContext.current
    val title = when (kind) {
        "general" -> "Umum"
        "behavior" -> "Perilaku"
        "privacy" -> "Privasi & Keamanan"
        "memory" -> "Memori & Penyimpanan"
        else -> "Pengaturan"
    }

    val scrollState = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        PinnedScreenHeader(title, onBack, scrolled = scrollState.value > 6)
        Column(
            Modifier
                .weight(1f)
                .clipToBounds()
                .verticalScroll(scrollState)
                .navigationBarsPadding()
                .padding(horizontal = 14.dp)
                .padding(top = 6.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (kind) {
                "general" -> {
                    var prefix by remember { mutableStateOf(settings.str("upload_prefix", "Cadangan")) }
                    var dlLabel by remember { mutableStateOf(com.nexoracloud.app.util.DownloadStorageManager.currentLocationLabel(settings)) }
                    var askDl by remember { mutableStateOf(settings.askDownloadLocation) }
                    val pickDownloadTree = androidx.activity.compose.rememberLauncherForActivityResult(
                        androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree(),
                    ) { treeUri ->
                        if (treeUri != null) {
                            val label = com.nexoracloud.app.util.DownloadStorageManager.persistTreePermission(ctx, treeUri)
                            settings.setCustomDownloadTree(treeUri.toString(), label)
                            dlLabel = label
                            Toast.makeText(ctx, "Folder unduhan diatur ke $label", Toast.LENGTH_SHORT).show()
                        }
                    }

                    Card(
                        "Folder Unduhan Kustom (SD Card / USB OTG / Internal)",
                        "Keterangan: Pilih folder tempat hasil unduhan dari seluruh cloud disimpan, termasuk Kartu SD atau USB OTG melalui Storage Access Framework (SAF).",
                    ) {
                        Text("Lokasi saat ini: $dlLabel", color = t.palette.text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PrimaryButton(
                                text = "Pilih Folder (SD/OTG)",
                                onClick = { pickDownloadTree.launch(null) },
                                modifier = Modifier.weight(1.3f).testTag("general_pick_download_tree"),
                            )
                            if (settings.downloadTreeUri.isNotBlank()) {
                                PrimaryButton(
                                    text = "Reset Default",
                                    onClick = {
                                        settings.clearCustomDownloadTree()
                                        dlLabel = com.nexoracloud.app.util.DownloadStorageManager.currentLocationLabel(settings)
                                    },
                                    tonal = true,
                                    modifier = Modifier.weight(1f).testTag("general_reset_download_tree"),
                                )
                            }
                        }
                        Toggle(
                            label = "Selalu Tanya Lokasi Unduhan",
                            hint = "Tampilkan pilihan folder (Internal, SD Card, USB OTG) setiap kali mengunduh dari cloud",
                            checked = askDl,
                            tag = "general_ask_download_switch",
                        ) { enabled ->
                            askDl = enabled
                            settings.setAskDownloadLocation(enabled)
                        }
                    }

                    Card(
                        "Folder unggahan & Penandaan Perangkat",
                        "Keterangan: Mengatur awalan folder otomatis dan penandaan nama HP agar unggahan dari tiap perangkat masuk ke folder HP masing-masing dalam satu cloud.",
                    ) {
                        var devTagEnabled by remember { mutableStateOf(DeviceTagManager.isEnabled(settings)) }
                        var devTagMode by remember { mutableStateOf(DeviceTagManager.mode(settings)) }
                        var devCustomName by remember { mutableStateOf(DeviceTagManager.customName(settings)) }
                        val autoDetected = remember { DeviceTagManager.detectAutoDeviceName(ctx) }
                        val activeName = if (devTagMode == SettingsStore.DEVICE_TAG_MODE_CUSTOM && devCustomName.isNotBlank()) {
                            DeviceTagManager.sanitizeSegment(devCustomName)
                        } else autoDetected

                        Text("Foto yang diunggah dari galeri diletakkan di <awalan>/<Nama HP>/<nama album>.", color = t.palette.muted, fontSize = 12.5.sp)
                        GlassField(prefix, { prefix = it; settings.put("upload_prefix", it.trim().ifEmpty { "Cadangan" }) }, "Awalan folder")
                        Toggle(
                            label = "Otomatis Kelompokkan Berdasarkan Nama HP",
                            hint = "Aktifkan untuk menandai unggahan sesuai perangkat ini ($activeName)",
                            checked = devTagEnabled,
                            tag = "general_device_tag_switch",
                        ) { enabled ->
                            devTagEnabled = enabled
                            DeviceTagManager.setEnabled(settings, enabled)
                        }
                        if (devTagEnabled) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PrimaryButton(
                                    text = "Auto ($autoDetected)",
                                    onClick = {
                                        devTagMode = SettingsStore.DEVICE_TAG_MODE_AUTO
                                        DeviceTagManager.setMode(settings, SettingsStore.DEVICE_TAG_MODE_AUTO)
                                    },
                                    tonal = devTagMode != SettingsStore.DEVICE_TAG_MODE_AUTO,
                                    modifier = Modifier.weight(1f).testTag("general_dev_mode_auto"),
                                )
                                PrimaryButton(
                                    text = "Nama Custom",
                                    onClick = {
                                        devTagMode = SettingsStore.DEVICE_TAG_MODE_CUSTOM
                                        DeviceTagManager.setMode(settings, SettingsStore.DEVICE_TAG_MODE_CUSTOM)
                                    },
                                    tonal = devTagMode != SettingsStore.DEVICE_TAG_MODE_CUSTOM,
                                    modifier = Modifier.weight(1f).testTag("general_dev_mode_custom"),
                                )
                            }
                            if (devTagMode == SettingsStore.DEVICE_TAG_MODE_CUSTOM) {
                                GlassField(
                                    value = devCustomName,
                                    onValueChange = {
                                        devCustomName = it
                                        DeviceTagManager.setCustomName(settings, it)
                                    },
                                    label = "Nama HP Custom (contoh: Galaxy S24 Kerja)",
                                )
                            }
                        }
                    }
                    Card(
                        "Tujuan Telegram",
                        "Keterangan: Channel/Chat aktif yang menerima berkas unggahan baru dari Nexora Cloud.",
                    ) {
                        Text(settings.cloudChatTitle, color = t.palette.text, fontWeight = FontWeight.SemiBold)
                        Text("Ubah di Pengaturan → Telegram & Channel.", color = t.palette.muted, fontSize = 12.sp)
                    }
                    ResetActionButton(
                        label = "Reset Umum & Folder Unduhan",
                        tag = "reset_general_btn",
                        message = "Awalan folder unggahan, penanda nama HP, dan folder unduhan kustom akan dikembalikan ke bawaan. File Anda tidak dihapus.",
                    ) {
                        settings.put("upload_prefix", "Cadangan")
                        settings.clearCustomDownloadTree()
                        settings.setAskDownloadLocation(false)
                        DeviceTagManager.setEnabled(settings, true)
                        DeviceTagManager.setMode(settings, SettingsStore.DEVICE_TAG_MODE_AUTO)
                        prefix = "Cadangan"
                        dlLabel = com.nexoracloud.app.util.DownloadStorageManager.currentLocationLabel(settings)
                        askDl = false
                    }
                }

                "behavior" -> {
                    var delOrig by remember { mutableStateOf(settings.bool("vault_delete_original")) }
                    var bgAntiKill by remember { mutableStateOf(settings.featureEnabled(com.nexoracloud.app.data.FeatureSwitches.BG_TRANSFER_ANTIKILL)) }
                    var notifControls by remember { mutableStateOf(settings.featureEnabled(com.nexoracloud.app.data.FeatureSwitches.TRANSFER_NOTIF_CONTROLS)) }
                    var httpRetry by remember { mutableStateOf(settings.featureEnabled(com.nexoracloud.app.data.FeatureSwitches.HTTP_AUTO_RETRY)) }
                    var oauthRefresh by remember { mutableStateOf(settings.featureEnabled(com.nexoracloud.app.data.FeatureSwitches.OAUTH_AUTO_REFRESH)) }
                    var batteryBanner by remember { mutableStateOf(settings.featureEnabled(com.nexoracloud.app.data.FeatureSwitches.BATTERY_BANNER_ENABLED)) }
                    var smoothGlass by remember { mutableStateOf(settings.featureEnabled(com.nexoracloud.app.data.FeatureSwitches.SMOOTH_GLASS_ANIMATIONS)) }

                    Card(
                        "Perilaku aplikasi",
                        "Keterangan: Mengatur perlindungan tambahan saat memindahkan media ke brankas Aman.",
                    ) {
                        Toggle(
                            "Hapus asli setelah ke Aman",
                            "Minta izin menghapus foto/video asli di galeri publik setelah diamankan di partisi Aman Lokal",
                            delOrig,
                        ) { delOrig = it; settings.put("vault_delete_original", it) }
                    }

                    TurboDownloadCard(settings)

                    Card(
                        "Kontrol Fitur Sistem & Transfer",
                        "Keterangan: Hidupkan atau matikan fitur latar belakang, notifikasi progres, retry jaringan, auto-refresh OAuth, banner baterai, dan animasi kaca.",
                    ) {
                        Toggle(
                            "Transfer Latar Belakang Anti-Kill",
                            "Foreground Service + WakeLock + antrean disk + WorkManager agar tetap jalan saat layar mati atau swipe Recent Apps",
                            bgAntiKill,
                            tag = "behavior_switch_bg_antikill",
                        ) {
                            bgAntiKill = it
                            settings.setFeatureEnabled(com.nexoracloud.app.data.FeatureSwitches.BG_TRANSFER_ANTIKILL, it)
                        }
                        Toggle(
                            "Notifikasi Progres & Kontrol Jeda/Batal",
                            "Tampilkan persentase, kecepatan transfer, serta tombol Jeda, Lanjutkan, dan Batal di notifikasi sistem",
                            notifControls,
                            tag = "behavior_switch_notif_controls",
                        ) {
                            notifControls = it
                            settings.setFeatureEnabled(com.nexoracloud.app.data.FeatureSwitches.TRANSFER_NOTIF_CONTROLS, it)
                        }
                        Toggle(
                            "Auto-Retry 3x Jaringan",
                            "Coba ulang otomatis dengan jeda bertingkat jika koneksi terputus atau server mengembalikan HTTP 429/5xx",
                            httpRetry,
                            tag = "behavior_switch_http_retry",
                        ) {
                            httpRetry = it
                            settings.setFeatureEnabled(com.nexoracloud.app.data.FeatureSwitches.HTTP_AUTO_RETRY, it)
                        }
                        Toggle(
                            "Auto-Refresh Token Google OAuth",
                            "Segarkan Access Token Google otomatis sebelum kedaluwarsa atau ketika terjadi HTTP 401",
                            oauthRefresh,
                            tag = "behavior_switch_oauth_refresh",
                        ) {
                            oauthRefresh = it
                            settings.setFeatureEnabled(com.nexoracloud.app.data.FeatureSwitches.OAUTH_AUTO_REFRESH, it)
                        }
                        Toggle(
                            "Banner Optimasi Baterai & MIUI/HyperOS",
                            "Tampilkan status pembatasan baterai & tombol Autostart MIUI/HyperOS di Transfer dan Pengaturan",
                            batteryBanner,
                            tag = "behavior_switch_battery_banner",
                        ) {
                            batteryBanner = it
                            settings.setFeatureEnabled(com.nexoracloud.app.data.FeatureSwitches.BATTERY_BANNER_ENABLED, it)
                        }
                        Toggle(
                            "Animasi Kartu & Efek Glass Halus",
                            "Aktifkan animasi spring progres transfer dan kilau bingkai emas kartu developer GANDZAR",
                            smoothGlass,
                            tag = "behavior_switch_smooth_glass",
                        ) {
                            smoothGlass = it
                            settings.setFeatureEnabled(com.nexoracloud.app.data.FeatureSwitches.SMOOTH_GLASS_ANIMATIONS, it)
                        }
                    }

                    ResetActionButton(
                        label = "Reset Perilaku & Download Turbo",
                        tag = "reset_behavior_btn",
                        message = "Sakelar sistem transfer, retry jaringan, banner baterai, dan animasi kaca dikembalikan ke bawaan.",
                    ) {
                        settings.put("vault_delete_original", false)
                        settings.setFeatureEnabled(com.nexoracloud.app.data.FeatureSwitches.BG_TRANSFER_ANTIKILL, true)
                        settings.setFeatureEnabled(com.nexoracloud.app.data.FeatureSwitches.TRANSFER_NOTIF_CONTROLS, true)
                        settings.setFeatureEnabled(com.nexoracloud.app.data.FeatureSwitches.HTTP_AUTO_RETRY, true)
                        settings.setFeatureEnabled(com.nexoracloud.app.data.FeatureSwitches.OAUTH_AUTO_REFRESH, true)
                        settings.setFeatureEnabled(com.nexoracloud.app.data.FeatureSwitches.BATTERY_BANNER_ENABLED, true)
                        settings.setFeatureEnabled(com.nexoracloud.app.data.FeatureSwitches.SMOOTH_GLASS_ANIMATIONS, true)
                        delOrig = false
                        bgAntiKill = true
                        notifControls = true
                        httpRetry = true
                        oauthRefresh = true
                        batteryBanner = true
                        smoothGlass = true
                    }
                }

                "privacy" -> {
                    val safeEntries by Graph.safeRegistry.entries.collectAsState()
                    val flags = settings.appFlags
                    var lock by remember { mutableStateOf(settings.bool("app_lock")) }
                    var confirmDelete by remember { mutableStateOf(settings.bool("confirm_delete", true)) }
                    var perPartition by remember { mutableStateOf(Graph.safeRegistry.usePerPartitionPin) }
                    var bioSafe by remember { mutableStateOf(Graph.safeRegistry.biometricUnlockEnabled) }
                    var format by remember { mutableStateOf(Graph.safeRegistry.portableFormat) }

                    Card(
                        "Kunci aplikasi & Perlindungan",
                        "Keterangan: Mengunci seluruh layar aplikasi dengan biometrik atau kunci layar Android setiap kali app dibuka kembali.",
                    ) {
                        Toggle(
                            "Kunci saat dibuka",
                            "Minta sidik jari / wajah / kunci layar setiap membuka atau kembali ke aplikasi",
                            lock,
                            tag = "cat_sec_lock",
                        ) { want ->
                            if (!want) {
                                lock = false
                                settings.put("app_lock", false)
                                settings.updateAppFlags { copy(privacyEnforceFlipToLock = false) }
                            } else {
                                val act = ctx as? FragmentActivity
                                if (act == null) {
                                    Toast.makeText(ctx, "Verifikasi tidak tersedia", Toast.LENGTH_SHORT).show()
                                } else {
                                    authenticate(act, "Aktifkan kunci aplikasi") { ok, err ->
                                        if (ok) {
                                            lock = true
                                            settings.put("app_lock", true)
                                        } else {
                                            Toast.makeText(ctx, err ?: "Dibatalkan", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            }
                        }
                        Toggle(
                            "Konfirmasi hapus permanen",
                            "Bawaan aktif untuk mencegah terhapus tidak sengaja",
                            confirmDelete,
                            tag = "cat_sec_confirm_del",
                        ) {
                            confirmDelete = it
                            settings.put("confirm_delete", it)
                        }
                        Toggle(
                            "Utamakan sesi RAM-only",
                            "Sesi cloud hanya di memori aktif (aktif di Mode Privasi)",
                            flags.privacyEnforceRamOnly,
                            tag = "flag_priv_ram",
                        ) {
                            settings.updateAppFlags { copy(privacyEnforceRamOnly = it) }
                        }
                        Toggle(
                            "Paksa Flip-to-Lock saat kunci aktif",
                            "Balik ponsel menghadap bawah untuk mengunci seketika",
                            flags.privacyEnforceFlipToLock,
                            tag = "flag_priv_flip",
                        ) {
                            settings.updateAppFlags { copy(privacyEnforceFlipToLock = it) }
                        }
                    }

                    Card(
                        "Keamanan Brankas Aman Multi-Partisi",
                        "Keterangan: Default memakai 1 Master PIN/Password untuk seluruh partisi (Lokal, Drive, GitHub, Telegram, WebDAV, FTP/SFTP, S3, Dropbox). Aktifkan opsi di bawah jika ingin memisahkan sandi per partisi.",
                    ) {
                        Toggle(
                            "Gunakan Sandi Berbeda per Partisi",
                            "Atur PIN/sandi terpisah khusus untuk masing-masing sumber di halaman Aman",
                            perPartition,
                            tag = "privacy_per_partition_switch",
                        ) { enabled ->
                            perPartition = enabled
                            Graph.safeRegistry.usePerPartitionPin = enabled
                            Graph.safeRegistry.lock(null)
                        }
                        Toggle(
                            "Buka Brankas dengan Biometrik",
                            "Izinkan membuka partisi Aman dengan sidik jari/wajah (setelah sandi dibuat)",
                            bioSafe,
                            tag = "privacy_biometric_safe_switch",
                        ) { enabled ->
                            bioSafe = enabled
                            Graph.safeRegistry.biometricUnlockEnabled = enabled
                        }
                    }

                    Card(
                        "Format Enkripsi Portabel (Aman Lokal)",
                        "Keterangan: Pilih metode enkripsi ringan untuk file lokal agar super cepat pada video besar sekaligus mudah didekripsi di PC, MT Manager, atau skrip Python tanpa bergantung pada aplikasi.",
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PortableFormat.entries.forEach { pf ->
                                val sel = format == pf
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(CircleShape)
                                        .background(if (sel) t.accent else t.accent.copy(alpha = 0.14f))
                                        .pressable {
                                            format = pf
                                            Graph.safeRegistry.portableFormat = pf
                                        }
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        if (pf == PortableFormat.NXENC_XOR) "XOR (.nxenc)" else "ZIP Store (.zip)",
                                        color = if (sel) Color.White else t.accent,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp,
                                    )
                                }
                            }
                        }
                        Text(format.hint, color = t.palette.muted, fontSize = 12.sp)
                        PrimaryButton(
                            text = "Salin Skrip Dekripsi Python (.nxenc)",
                            onClick = {
                                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Nexora Python Decrypt", PortableCryptoEngine.pythonDecryptSnippet()))
                                Toast.makeText(ctx, "Skrip dekripsi Python 3 disalin", Toast.LENGTH_SHORT).show()
                            },
                            tonal = true,
                            icon = Icons.Rounded.Code,
                        )
                    }

                    Card(
                        "Isolasi Cloud Tanpa Unduh Ulang",
                        "Keterangan: Media dari Google Drive, GitHub, Telegram, WebDAV, FTP/SFTP, S3, dan Dropbox yang dipindah ke Aman tetap utuh di server cloud, namun ID-nya disembunyikan total dari Foto, Video, Album, dan Pencarian melalui Safe Registry lokal terenkripsi.",
                    ) {
                        Text(
                            "• Terproteksi di Safe Registry saat ini: ${safeEntries.size} item.\n• Database TDLib tetap dienkripsi dengan kunci acak per-instalasi.",
                            color = t.palette.muted,
                            fontSize = 12.5.sp,
                        )
                    }

                    ResetActionButton(
                        label = "Reset Privasi & Brankas Aman",
                        tag = "reset_privacy_btn",
                        message = "Konfirmasi hapus, sesi RAM-only, dan Flip-to-Lock dikembalikan ke bawaan. PIN & file di brankas Aman tidak dihapus.",
                    ) {
                        settings.put("confirm_delete", true)
                        confirmDelete = true
                        settings.updateAppFlags {
                            copy(privacyEnforceRamOnly = false, privacyEnforceFlipToLock = false)
                        }
                    }
                }

                "memory" -> {
                    var tick by remember { mutableLongStateOf(0L) }
                    val cache = remember(tick) { dirSize(ctx.cacheDir) }
                    val td = remember(tick) { com.nexoracloud.app.data.tdlib.TelegramAccountStore.totalStorageBytes(ctx) }
                    val safeLocal = remember(tick) { dirSize(File(ctx.filesDir, "safe_local")) }
                    val offline = remember(tick) { dirSize(File(ctx.filesDir, "cloud_offline_cache")) }
                    val vault = remember(tick) { dirSize(File(ctx.filesDir, "vault")) }
                    Card(
                        "Pemakaian penyimpanan app",
                        "Keterangan: Membersihkan cache sementara tidak menghapus media cloud maupun file terenkripsi di brankas Aman.",
                    ) {
                        Text(
                            "• Cache sementara & pratinjau: ${humanSize(cache)}\n" +
                                "• Cache offline cloud: ${humanSize(offline)}\n" +
                                "• Data TDLib (sesi + berkas): ${humanSize(td)}\n" +
                                "• Brankas Aman Lokal: ${humanSize(safeLocal + vault)}",
                            color = t.palette.text,
                            fontSize = 13.5.sp,
                            lineHeight = 20.sp,
                        )
                        PrimaryButton("Bersihkan cache & thumbnail", {
                            ThumbCache.clear()
                            com.nexoracloud.app.util.ImageQualityManager.clearCache()
                            Graph.vault.clearCache()
                            ctx.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
                            tick++
                            Toast.makeText(ctx, "Cache dibersihkan", Toast.LENGTH_SHORT).show()
                        }, tonal = true)
                    }
                }
            }
        }
    }
}
