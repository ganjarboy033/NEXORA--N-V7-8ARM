package com.nexoracloud.app.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.nexoracloud.app.Graph
import com.nexoracloud.app.data.SettingsCategory
import com.nexoracloud.app.data.SettingsStore
import com.nexoracloud.app.data.backup.AutoBackup
import com.nexoracloud.app.data.backup.BackupCodec
import com.nexoracloud.app.data.backup.BackupImportPreview
import com.nexoracloud.app.data.backup.BackupManager
import com.nexoracloud.app.data.backup.ExternalBackupStorage
import com.nexoracloud.app.ui.components.BackupDecryptPasswordDialog
import com.nexoracloud.app.ui.components.BackupExportChoiceDialog
import com.nexoracloud.app.ui.components.BackupImportConfirmDialog
import com.nexoracloud.app.ui.components.GlassSurface
import com.nexoracloud.app.ui.components.PrimaryButton
import com.nexoracloud.app.ui.components.isEncryptedBackupJson
import com.nexoracloud.app.ui.components.pressable
import com.nexoracloud.app.ui.theme.Nx
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.text.DateFormat
import java.util.Date

@Composable
fun LocalDataSettingsScreen(
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val t = Nx.tokens
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var withSecrets by remember { mutableStateOf(true) }
    var confirmWipe by remember { mutableStateOf(false) }
    var wiping by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var exportToExternalFolder by remember { mutableStateOf(false) }
    var pendingExportPass by remember { mutableStateOf("") }
    var pendingEncryptedImportRaw by remember { mutableStateOf<String?>(null) }
    var importDecryptError by remember { mutableStateOf<String?>(null) }
    var pendingConfirmImport by remember { mutableStateOf<Pair<JSONObject, BackupImportPreview>?>(null) }
    var externalFolderTick by remember { mutableStateOf(0) }

    val saveConfigLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val pass = pendingExportPass
        pendingExportPass = ""
        if (uri != null) {
            scope.launch {
                runCatching {
                    val json = withContext(Dispatchers.Default) {
                        BackupCodec.encode(BackupManager.build(settings, includeSecrets = withSecrets), pass)
                    }
                    withContext(Dispatchers.IO) {
                        ctx.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                    }
                }.onSuccess {
                    Graph.log.ok("Konfigurasi ${if (pass.isNotBlank()) "terenkripsi" else "JSON standar"} disimpan")
                    Toast.makeText(ctx, "Konfigurasi tersimpan ke .json", Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(ctx, "Gagal menyimpan: ${it.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val externalFolderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            val label = ExternalBackupStorage.persistFolderPermission(ctx, uri)
            settings.setExternalBackupTree(uri.toString(), label)
            externalFolderTick++
            Toast.makeText(ctx, "Folder backup eksternal dipilih: $label", Toast.LENGTH_SHORT).show()
        }
    }

    suspend fun writeExternalBackup(pass: String) {
        val json = withContext(Dispatchers.Default) {
            BackupCodec.encode(BackupManager.build(settings, includeSecrets = withSecrets), pass)
        }
        val fileName = ExternalBackupStorage.defaultBackupFileName(pass.isNotBlank())
        withContext(Dispatchers.IO) {
            ExternalBackupStorage.writeBackupJson(ctx, settings.backupTreeUri, fileName, json)
        }.onSuccess { savedName ->
            settings.markExternalBackupSaved()
            Graph.log.ok("Backup konfigurasi eksternal tersimpan: $savedName (${settings.backupTreeLabel})")
            Toast.makeText(ctx, "Tersimpan ke folder eksternal: $savedName", Toast.LENGTH_LONG).show()
        }.onFailure { err ->
            Toast.makeText(ctx, "Gagal menulis ke folder eksternal: ${err.message}", Toast.LENGTH_LONG).show()
        }
    }

    suspend fun previewBackupJson(raw: String, pass: String) {
        val obj = withContext(Dispatchers.Default) { BackupCodec.decode(raw, pass) }
        val preview = withContext(Dispatchers.Default) { BackupManager.inspectPreview(obj) }
        if (!preview.isRecognized) {
            Toast.makeText(ctx, "Tidak ada data yang dikenali di file ini.", Toast.LENGTH_LONG).show()
        } else {
            pendingConfirmImport = obj to preview
        }
    }

    fun applyConfirmedBackup(obj: JSONObject, replaceAll: Boolean) {
        val msg = BackupManager.apply(settings, obj, replaceAll = replaceAll)
        AutoBackup.apply(ctx, settings)
        Graph.log.ok(msg)
        Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
    }

    val restoreConfigLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val raw = withContext(Dispatchers.IO) {
                        ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
                    }
                    if (isEncryptedBackupJson(raw)) {
                        pendingEncryptedImportRaw = raw
                        importDecryptError = null
                    } else {
                        previewBackupJson(raw, "")
                    }
                }.onFailure {
                    Toast.makeText(ctx, "Gagal memulihkan: ${it.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val folderConfigured = settings.backupTreeUri.isNotBlank()
    val folderWritable = remember(settings.backupTreeUri, externalFolderTick) {
        ExternalBackupStorage.isFolderWritable(ctx, settings.backupTreeUri)
    }
    val lastExt = settings.backupLastExternalMs

    SettingsSubPageScaffold(
        title = "Data & Konfigurasi Lokal",
        subtitle = "Ekspor/impor konfigurasi JSON, folder SAF & reset lokal",
        onBack = onBack,
    ) {
        GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Cadangkan & Pulihkan", color = t.accent, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                CategorySwitchRow(
                    title = "Sertakan rahasia",
                    subtitle = "Ikutkan Token, App Password, Key S3/FTP & multi-akun",
                    checked = withSecrets,
                    tag = "settings_backup_include_secrets",
                ) { withSecrets = it }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton(
                        text = "Simpan Konfigurasi",
                        onClick = {
                            exportToExternalFolder = false
                            showExportDialog = true
                        },
                        modifier = Modifier.weight(1f).testTag("settings_save_config"),
                        icon = Icons.Rounded.Save,
                    )
                    PrimaryButton(
                        text = "Pulihkan",
                        onClick = { restoreConfigLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.weight(0.75f).testTag("settings_restore_config"),
                        tonal = true,
                        icon = Icons.Rounded.Download,
                    )
                }
                Text(
                    "'Simpan Konfigurasi' & 'Backup ke Folder' mencadangkan seluruh kredensial Telegram, Drive, GitHub, WebDAV, FTP, S3 & Dropbox dalam satu file JSON.",
                    color = t.palette.muted,
                    fontSize = 11.5.sp,
                    lineHeight = 15.5.sp,
                )
            }
        }

        GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Folder Backup Eksternal (SAF)",
                    color = t.palette.text,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                )
                Text(
                    if (!folderConfigured) "Simpan JSON langsung ke folder eksternal pilihan Anda (Downloads/Documents) di luar folder data app."
                    else if (folderWritable) "Folder: ${settings.backupTreeLabel.ifBlank { "Folder Eksternal" }}" +
                        if (lastExt > 0L) "  •  Terakhir: ${DateFormat.getDateTimeInstance().format(Date(lastExt))}" else ""
                    else "Izin folder '${settings.backupTreeLabel}' perlu diperbarui.",
                    color = if (folderConfigured && !folderWritable) Color(0xFFF59E0B) else t.palette.muted,
                    fontSize = 11.5.sp,
                    lineHeight = 15.5.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton(
                        text = if (folderConfigured) "Ganti Folder" else "Pilih Folder Eksternal",
                        onClick = { externalFolderLauncher.launch(null) },
                        modifier = Modifier.weight(1f).testTag("settings_pick_external_folder"),
                        tonal = true,
                        icon = if (folderConfigured) Icons.Rounded.FolderOpen else Icons.Rounded.CreateNewFolder,
                    )
                    if (folderConfigured && folderWritable) {
                        PrimaryButton(
                            text = "Backup ke Folder",
                            onClick = {
                                exportToExternalFolder = true
                                showExportDialog = true
                            },
                            modifier = Modifier.weight(1f).testTag("settings_save_external_backup"),
                            icon = Icons.Rounded.Save,
                        )
                    }
                }
                if (folderConfigured) {
                    TextButton(
                        onClick = {
                            settings.clearExternalBackupTree()
                            externalFolderTick++
                            Toast.makeText(ctx, "Tautan folder eksternal dihapus", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier
                            .testTag("backup_clear_external_folder_btn"),
                    ) {
                        Text("Lepas Tautan Folder Eksternal", fontSize = 12.sp)
                    }
                }
            }
        }

        GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Zona Reset Lokal", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFEF4444).copy(alpha = 0.14f))
                        .pressable(enabled = !wiping) { confirmWipe = true }
                        .testTag("settings_wipe_data"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(Icons.Rounded.DeleteForever, "Buang Data", tint = Color(0xFFEF4444), modifier = Modifier.size(20.dp))
                    Text(
                        if (wiping) "Membersihkan data…" else "Buang Data (Reset Lokal Total)",
                        color = Color(0xFFEF4444),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
                Text(
                    "'Buang Data' membersihkan cache, sesi cloud & indeks lokal tanpa menghapus media asli di server cloud Anda.",
                    color = t.palette.muted,
                    fontSize = 11.5.sp,
                    lineHeight = 15.5.sp,
                )
            }
        }

        ResetActionButton(
            label = "Reset Data & Konfigurasi Lokal",
            tag = "settings_reset_local_data",
            message = "Opsi sertakan rahasia dan tautan folder backup eksternal (SAF) akan direset. Data & sesi cloud Anda tidak dihapus.",
        ) {
            withSecrets = true
            settings.clearExternalBackupTree()
            externalFolderTick++
        }
    }

    if (confirmWipe) {
        AlertDialog(
            onDismissRequest = { if (!wiping) confirmWipe = false },
            title = { Text("Buang Seluruh Data Lokal?", fontWeight = FontWeight.ExtraBold) },
            text = {
                Text(
                    "Semua sesi login Telegram, token Google & GitHub, pengaturan aplikasi, log diagnostik, cache offline, dan brankas Aman lokal di perangkat ini akan dihapus bersih.\n\nDisarankan klik 'Simpan Konfigurasi' terlebih dahulu jika Anda masih memerlukan setelan saat ini.",
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !wiping,
                    colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFEF4444)),
                    onClick = {
                        wiping = true
                        scope.launch {
                            BackupManager.wipeAllData(ctx, settings)
                            wiping = false
                            confirmWipe = false
                            Toast.makeText(ctx, "Semua data lokal berhasil dibuang", Toast.LENGTH_LONG).show()
                        }
                    },
                ) { Text("Ya, Buang Semua", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(enabled = !wiping, onClick = { confirmWipe = false }) { Text("Batal") }
            },
        )
    }

    if (showExportDialog) {
        BackupExportChoiceDialog(
            onDismiss = {
                showExportDialog = false
                exportToExternalFolder = false
            },
            onExportEncrypted = { pass ->
                val toFolder = exportToExternalFolder
                showExportDialog = false
                exportToExternalFolder = false
                if (toFolder) {
                    scope.launch { writeExternalBackup(pass) }
                } else {
                    pendingExportPass = pass
                    saveConfigLauncher.launch("nexora-konfigurasi-terenkripsi-${System.currentTimeMillis()}.json")
                }
            },
            onExportPlain = {
                val toFolder = exportToExternalFolder
                showExportDialog = false
                exportToExternalFolder = false
                if (toFolder) {
                    scope.launch { writeExternalBackup("") }
                } else {
                    pendingExportPass = ""
                    saveConfigLauncher.launch("nexora-konfigurasi-${System.currentTimeMillis()}.json")
                }
            },
        )
    }

    pendingEncryptedImportRaw?.let { rawJson ->
        BackupDecryptPasswordDialog(
            errorText = importDecryptError,
            onDismiss = {
                pendingEncryptedImportRaw = null
                importDecryptError = null
            },
            onDecrypt = { pass ->
                scope.launch {
                    runCatching { previewBackupJson(rawJson, pass) }
                        .onSuccess {
                            pendingEncryptedImportRaw = null
                            importDecryptError = null
                        }
                        .onFailure {
                            importDecryptError = "Password salah atau file konfigurasi rusak."
                        }
                }
            },
        )
    }

    pendingConfirmImport?.let { (obj, preview) ->
        BackupImportConfirmDialog(
            preview = preview,
            onDismiss = { pendingConfirmImport = null },
            onConfirm = { replaceAll ->
                pendingConfirmImport = null
                applyConfirmedBackup(obj, replaceAll)
            },
        )
    }
}
