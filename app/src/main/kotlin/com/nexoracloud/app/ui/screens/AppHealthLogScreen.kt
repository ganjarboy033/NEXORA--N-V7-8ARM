package com.nexoracloud.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexoracloud.app.Graph
import com.nexoracloud.app.data.AppHealthLogger
import com.nexoracloud.app.data.CloudGalleryStore
import com.nexoracloud.app.data.FeatureSwitches
import com.nexoracloud.app.data.GallerySource
import com.nexoracloud.app.data.SettingsStore
import com.nexoracloud.app.data.hasMediaAccess
import com.nexoracloud.app.data.tdlib.TelegramAccountStore
import com.nexoracloud.app.transfer.TransferStatus
import com.nexoracloud.app.ui.components.GlassSurface
import com.nexoracloud.app.ui.components.PrimaryButton
import com.nexoracloud.app.ui.theme.Nx
import com.nexoracloud.app.util.DebugLogger
import com.nexoracloud.app.util.RamMonitor
import com.nexoracloud.app.util.humanSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class DiagnosticCheckItem(
    val title: String,
    val status: String,
    val detail: String,
    val healthy: Boolean,
)

private fun folderBytes(f: File): Long =
    if (!f.exists()) 0L else if (f.isFile) f.length() else f.listFiles()?.sumOf { folderBytes(it) } ?: 0L

@Composable
fun AppHealthLogScreen(
    settings: SettingsStore,
    padding: PaddingValues = PaddingValues(),
    onBack: () -> Unit,
) {
    val t = Nx.tokens
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()) }

    var errors by remember { mutableStateOf(AppHealthLogger.getErrors(ctx)) }
    var diagEnabled by remember { mutableStateOf(settings.featureEnabled(FeatureSwitches.HEALTH_DIAGNOSTICS_ENABLED)) }
    var scanning by remember { mutableStateOf(false) }
    var lastScanAt by remember { mutableStateOf<Long?>(null) }
    var checkItems by remember { mutableStateOf<List<DiagnosticCheckItem>>(emptyList()) }

    fun runManualDiagnosticScan() {
        if (scanning) return
        scanning = true
        scope.launch {
            try {
                val report = withContext(Dispatchers.IO) {
                    val ram = RamMonitor.capture(ctx)
                    val cacheBytes = folderBytes(ctx.cacheDir)
                    val safeBytes = folderBytes(File(ctx.filesDir, "safe_local"))
                    val offlineBytes = folderBytes(File(ctx.filesDir, "cloud_offline_cache"))
                    val tdBytes = TelegramAccountStore.totalStorageBytes(ctx)
                    val mediaPerm = hasMediaAccess(ctx)
                    val tgAuth = Graph.td.auth.value
                    val activeTransfers = Graph.transfers.transfers.value.count {
                        it.status == TransferStatus.RUNNING || it.status == TransferStatus.QUEUED
                    }
                    val failedTransfers = Graph.transfers.transfers.value.count { it.status == TransferStatus.FAILED }
                    val connectedProviders = buildList {
                        if (tgAuth.ready) add("Telegram")
                        if (settings.isProviderConnected(SettingsStore.PROVIDER_GDRIVE)) add("Drive")
                        if (settings.isProviderConnected(SettingsStore.PROVIDER_GITHUB)) add("GitHub")
                        if (settings.isProviderConnected(SettingsStore.PROVIDER_WEBDAV)) add("WebDAV")
                        if (settings.isProviderConnected(SettingsStore.PROVIDER_FTP)) add("FTP/SFTP")
                        if (settings.isProviderConnected(SettingsStore.PROVIDER_S3)) add("S3/R2")
                        if (settings.isProviderConnected(SettingsStore.PROVIDER_DROPBOX)) add("Dropbox")
                    }
                    val cloudErrors = GallerySource.entries
                        .filter { it != GallerySource.LOCAL }
                        .mapNotNull { src -> CloudGalleryStore.stateOf(src).error?.let { "${src.displayName}: $it" } }
                    val currentHealthErrors = AppHealthLogger.getErrors(ctx)
                    val recentDebugErrors = DebugLogger.entries.value.count { it.level == "ERROR" }

                    listOf(
                        DiagnosticCheckItem(
                            title = "Memori & JVM (${Build.MODEL})",
                            status = if (ram.lowMemory) "LOW MEM" else "Normal (${(ram.systemUsedFraction * 100).toInt()}%)",
                            detail = "App PSS ${humanSize(ram.appPssBytes)} • JVM ${humanSize(ram.jvmUsedBytes)}/${humanSize(ram.jvmMaxBytes)} • Tersedia ${humanSize(ram.systemAvailBytes)}",
                            healthy = !ram.lowMemory && ram.systemUsedFraction < 0.90f,
                        ),
                        DiagnosticCheckItem(
                            title = "Ruang Cache & Brankas Aman",
                            status = humanSize(cacheBytes + offlineBytes + safeBytes + tdBytes),
                            detail = "Cache: ${humanSize(cacheBytes)} • Offline Cloud: ${humanSize(offlineBytes)} • Aman: ${humanSize(safeBytes)} • TDLib: ${humanSize(tdBytes)}",
                            healthy = true,
                        ),
                        DiagnosticCheckItem(
                            title = "Izin Akses Media Lokal",
                            status = if (mediaPerm) "Diizinkan" else "Perlu Izin",
                            detail = if (mediaPerm) "Pembacaan MediaStore & penyimpanan internal siap." else "Izin media belum aktif; galeri lokal tidak dapat dimuat.",
                            healthy = mediaPerm,
                        ),
                        DiagnosticCheckItem(
                            title = "Koneksi Cloud & Sesi",
                            status = if (connectedProviders.isEmpty()) "0 Terhubung" else "${connectedProviders.size} Aktif",
                            detail = if (connectedProviders.isEmpty()) "Belum ada layanan cloud aktif." else "Aktif: ${connectedProviders.joinToString(", ")}" +
                                if (cloudErrors.isNotEmpty()) "\nPeringatan: ${cloudErrors.joinToString(" | ")}" else "",
                            healthy = cloudErrors.isEmpty(),
                        ),
                        DiagnosticCheckItem(
                            title = "Antrean Transfer & Error Log",
                            status = if (currentHealthErrors.isEmpty() && failedTransfers == 0) "Bersih" else "${currentHealthErrors.size} Error • $failedTransfers Gagal",
                            detail = "Transfer aktif: $activeTransfers • Log Debug ERROR: $recentDebugErrors • Safe Vault: ${Graph.safeRegistry.entries.value.size} item",
                            healthy = currentHealthErrors.isEmpty() && failedTransfers == 0,
                        ),
                    )
                }
                checkItems = report
                errors = AppHealthLogger.getErrors(ctx)
                lastScanAt = System.currentTimeMillis()
            } finally {
                scanning = false
            }
        }
    }

    val listState = rememberLazyListState()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(t.palette.bg)
            .navigationBarsPadding(),
    ) {
        PinnedScreenHeader(
            title = "Log Error & Diagnostik",
            onBack = onBack,
            scrolled = listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 6,
        )

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .clipToBounds(),
            contentPadding = PaddingValues(
                start = 14.dp,
                end = 14.dp,
                top = 8.dp,
                bottom = padding.calculateBottomPadding() + 20.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), strong = true) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Rounded.HealthAndSafety, contentDescription = null, tint = t.accent, modifier = Modifier.size(22.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Pencatatan Error & Diagnostik Latar",
                                    color = t.palette.text,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                )
                                Text(
                                    if (diagEnabled) "Aktif: mencatat error modul & jejak diagnostik."
                                    else "Nonaktif: pengumpulan log latar dihentikan (hemat RAM/baterai).",
                                    color = if (diagEnabled) t.palette.muted else Color(0xFFF59E0B),
                                    fontSize = 11.5.sp,
                                )
                            }
                            Switch(
                                checked = diagEnabled,
                                onCheckedChange = {
                                    diagEnabled = it
                                    settings.setFeatureEnabled(FeatureSwitches.HEALTH_DIAGNOSTICS_ENABLED, it)
                                },
                                modifier = Modifier.testTag("health_diag_toggle"),
                            )
                        }

                        PrimaryButton(
                            text = if (scanning) "Memindai Kondisi Aplikasi…" else "Scan Kondisi Aplikasi (Manual)",
                            onClick = { runManualDiagnosticScan() },
                            icon = Icons.Rounded.Radar,
                            loading = scanning,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("health_manual_scan_btn"),
                        )

                        lastScanAt?.let { ts ->
                            Text(
                                "Pemindaian manual terakhir: ${dateFormat.format(Date(ts))}",
                                color = t.palette.muted,
                                fontSize = 11.sp,
                            )
                        }
                    }
                }
            }

            if (checkItems.isNotEmpty()) {
                item {
                    Text(
                        "Hasil Pemeriksaan Sistem & Modul",
                        color = t.accent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                }
                items(checkItems) { chk ->
                    val statusColor = if (chk.healthy) Color(0xFF10B981) else Color(0xFFF59E0B)
                    GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                        Row(
                            Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                if (chk.healthy) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                                contentDescription = chk.status,
                                tint = statusColor,
                                modifier = Modifier.padding(top = 2.dp).size(20.dp),
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(chk.title, color = t.palette.text, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                                    Box(
                                        Modifier
                                            .clip(CircleShape)
                                            .background(statusColor.copy(alpha = 0.16f))
                                            .padding(horizontal = 8.dp, vertical = 2.dp),
                                    ) {
                                        Text(chk.status, color = statusColor, fontWeight = FontWeight.Bold, fontSize = 10.5.sp)
                                    }
                                }
                                Text(chk.detail, color = t.palette.muted, fontSize = 11.5.sp, lineHeight = 16.sp)
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = {
                            val header = if (checkItems.isEmpty()) "" else checkItems.joinToString("\n") {
                                "[SCAN] ${it.title}: ${it.status} -> ${it.detail}"
                            } + "\n\n"
                            val text = header + errors.joinToString("\n\n") {
                                "[${dateFormat.format(Date(it.timestampMs))}] [${it.module}] ${it.message}"
                            }
                            val clipboard = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("Nexora Health Logs", text.ifBlank { "Tidak ada error tercatat." }))
                            Toast.makeText(ctx, "Log Diagnostik disalin ke clipboard", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Salin Log")
                    }

                    Button(
                        onClick = {
                            AppHealthLogger.clear(ctx)
                            errors = AppHealthLogger.getErrors(ctx)
                            Toast.makeText(ctx, "Log Diagnostik dibersihkan", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                    ) {
                        Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Hapus Log")
                    }
                }
            }

            if (errors.isEmpty()) {
                item {
                    GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 22.dp, horizontal = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF10B981),
                                modifier = Modifier.size(44.dp),
                            )
                            Text(
                                text = "Semua Modul Sehat",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = t.palette.text,
                            )
                            Text(
                                text = if (checkItems.isEmpty()) "Tidak ada error tercatat. Tekan tombol Scan di atas untuk pemeriksaan manual lengkap."
                                else "Tidak ada error modul yang tersimpan.",
                                style = MaterialTheme.typography.bodySmall,
                                color = t.palette.muted,
                            )
                        }
                    }
                }
            } else {
                items(errors) { err ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.errorContainer,
                                ) {
                                    Text(
                                        text = err.module,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                Text(
                                    text = dateFormat.format(Date(err.timestampMs)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = t.palette.muted,
                                    fontSize = 11.sp,
                                )
                            }
                            Text(
                                text = err.message,
                                style = MaterialTheme.typography.bodyMedium,
                                fontFamily = FontFamily.Monospace,
                                color = t.palette.text,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}
