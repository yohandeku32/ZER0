package com.yohandeku.zero

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color

@Composable
private fun RowScope.Tile(title: String, value: String, icon: ImageVector, active: Boolean,
                          enabled: Boolean, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Surface(onClick = onClick, enabled = enabled,
        modifier = Modifier.weight(1f).heightIn(min = 106.dp),
        shape = RoundedCornerShape(18.dp),
        color = if (active) Color(0xFF343D30) else Color(0xFF303336),
        border = if (active) BorderStroke(1.dp, accent) else null) {
        Column(Modifier.padding(horizontal = 15.dp, vertical = 12.dp)) {
            Icon(icon, null, Modifier.size(24.dp), tint = accent)
            Spacer(Modifier.height(6.dp))
            Text(value, fontWeight = FontWeight.Bold, fontSize = 21.sp, color = Color.White)
            Text(title, color = Color(0xFFD1D1D4), fontSize = 14.sp)
        }
    }
}

@Composable
fun FileDashboard(
    locked: Boolean, cacheValue: String, cacheOpen: Boolean, showCache: (Boolean) -> Unit,
    content: @Composable (Boolean, Long, Boolean, () -> Unit, LazyListScope.() -> Unit) -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    fun granted() = if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
        else ctx.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) == 0
    var access by remember { mutableStateOf(granted()) }
    var report by remember { mutableStateOf<Report?>(null) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf<Kind?>(null) }
    var explain by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val picks = remember { mutableStateMapOf<Candidate, Boolean>() }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { access = granted() }
    val legacy = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { access = granted() }

    fun runScan(batch: List<Candidate> = emptyList()) {
        if (busy) return
        access = granted()
        if (!access) { note = ""; report = null; picks.clear(); return }
        busy = true
        note = if (batch.isEmpty()) "Memindai…" else "Menghapus dan memindai ulang…"
        scope.launch {
            var removed = 0
            try {
                val result = withContext(Dispatchers.IO) {
                    val scanner = JunkScanner(Environment.getExternalStorageDirectory())
                    for (item in batch) {
                        ensureActive()
                        if (scanner.remove(item)) removed++
                    }
                    scanner.scan()
                }
                report = result
                note = (if (batch.isEmpty()) "" else "Dihapus: $removed/${batch.size}. ") +
                    "${result.items.size} kandidat • ${result.skipped} gagal dibaca"
            } catch (e: CancellationException) { throw e }
              catch (_: Exception) {
                report = null
                note = "Dihapus: $removed. Pemindaian gagal. Periksa izin berkas."
                access = granted()
            } finally { picks.clear(); busy = false }
        }
    }
    LaunchedEffect(access) { if (access && report == null) runScan() }

    val groups = remember(report) { report?.items.orEmpty().groupBy { it.kind } }
    val totals = remember(groups) { groups.mapValues { (_, rows) -> rows.sumOf { it.bytes } } }
    val disabled = locked || busy
    content(busy, totals.values.sum(), picks.isNotEmpty(), { runScan() }) {
        item("dashboard-grid") {
            fun toggle(kind: Kind) {
                if (!access) { explain = true; return }
                showCache(false)
                expanded = if (expanded == kind) null else kind
            }
            fun amount(kind: Kind) = when {
                !access -> "Beri akses"
                busy -> "…"
                report == null -> "Scan ulang"
                kind == Kind.EMPTY -> "${groups[kind]?.size ?: 0} folder"
                else -> sizeText(totals[kind] ?: 0L)
            }
            Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Tile("Cache aplikasi", cacheValue, Icons.Outlined.Layers, cacheOpen, !disabled) {
                        expanded = null
                        showCache(!cacheOpen)
                    }
                    Tile("File sementara", amount(Kind.TEMP), Icons.Outlined.Schedule,
                        expanded == Kind.TEMP, !disabled) { toggle(Kind.TEMP) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Tile("Sampah", amount(Kind.BIN), Icons.Outlined.Delete,
                        expanded == Kind.BIN, !disabled) { toggle(Kind.BIN) }
                    Tile("Folder kosong", amount(Kind.EMPTY), Icons.Outlined.Folder,
                        expanded == Kind.EMPTY, !disabled) { toggle(Kind.EMPTY) }
                }
            }
        }
        if (access && !cacheOpen) {
            for (kind in Kind.entries) {
                val group = groups[kind].orEmpty()
                if (expanded == kind) {
                    item("hint-$kind") {
                        Text(if (group.isEmpty()) "Tidak ada kandidat." else when (kind) {
                            Kind.BIN -> "Berkas di sampah mungkin masih bisa dipulihkan."
                            Kind.TEMP -> "Tidak berubah ≥ 7 hari. File mungkin masih dipakai."
                            Kind.EMPTY -> "Folder kosong tidak membebaskan ruang file."
                        }, Modifier.padding(8.dp), fontSize = 14.sp)
                    }
                    items(group, key = { "file:" + it.relative }) { item ->
                        Row(Modifier.fillMaxWidth().clickable(enabled = !disabled) {
                            if (item in picks) picks.remove(item) else picks[item] = true
                        }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(item.relative, fontSize = 15.sp)
                                Text(sizeText(item.bytes) + " • " + java.text.DateFormat.getDateInstance()
                                    .format(java.util.Date(item.modified)), fontSize = 13.sp)
                            }
                            Checkbox(item in picks, null)
                        }
                        HorizontalDivider()
                    }
                }
            }

            if (note.isNotBlank() && (note.startsWith("Dihapus") || report?.skipped != 0))
                item("file-status") { Text(note, fontSize = 13.sp) }
        }
    }
    if (picks.isNotEmpty()) {
        Button({ confirm = true }, Modifier.fillMaxWidth().padding(vertical = 14.dp).height(56.dp),
            enabled = !disabled) {
            Text("Tinjau ${picks.size} berkas/folder • ${sizeText(picks.keys.sumOf { it.bytes })}")
        }
    }
    if (explain) AlertDialog(onDismissRequest = { explain = false },
        title = { Text("Akses berkas") },
        text = { Text("Untuk mencari sampah, file sementara dan folder kosong, ZER0 memerlukan akses luas untuk membaca dan menghapus berkas di penyimpanan bersama. Pemindaian dilakukan di perangkat. Tidak ada berkas yang dipilih otomatis. $note") },
        dismissButton = { TextButton({ explain = false }) { Text("Batal") } },
        confirmButton = {
            TextButton({
                explain = false
                    if (Build.VERSION.SDK_INT >= 30) {
                        runCatching { launcher.launch(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                            Uri.parse("package:${ctx.packageName}"))) }.onFailure {
                            runCatching { launcher.launch(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
                                .onFailure { note = "Buka Pengaturan → Akses semua file → ZER0." }
                        }
                    } else legacy.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)

            }) { Text("Atur akses") }
        })
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text("Hapus permanen ${picks.size} item?") },
        text = { Column {
            Text("Semua pilihan di bawah akan dihapus tanpa masuk sampah. Tindakan ini tidak bisa dibatalkan.")
            LazyColumn(Modifier.heightIn(max = 250.dp)) {
                items(picks.keys.toList()) { Text("• ${it.relative}", Modifier.padding(top = 8.dp)) }
            }
        } },
        confirmButton = { TextButton({ confirm = false; runScan(picks.keys.toList()) }) { Text("Hapus permanen") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Batal") } })
}
