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

@Composable
fun FilesScreen(close: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    fun granted() = if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
        else ctx.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) == 0
    var access by remember { mutableStateOf(granted()) }
    var report by remember { mutableStateOf<Report?>(null) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf(Kind.BIN) }
    var confirm by remember { mutableStateOf(false) }
    val picks = remember { mutableStateMapOf<Candidate, Boolean>() }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { access = granted() }
    val legacy = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { access = granted() }

    fun runScan(batch: List<Candidate> = emptyList()) {
        if (busy) return
        access = granted()
        if (!access) { report = null; picks.clear(); return }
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
                if (batch.isEmpty()) tab = result.items.firstOrNull()?.kind ?: Kind.BIN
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
    BackHandler { if (!busy) close() }
    Column(Modifier.safeDrawingPadding().fillMaxSize().padding(horizontal = 18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(close, enabled = !busy) { Text("‹ Kembali") }
            Text("Berkas", Modifier.weight(1f), fontSize = 22.sp, fontWeight = FontWeight.Bold)
            if (access) TextButton({ runScan() }, enabled = !busy) { Text("Pindai ulang") }
        }
        if (!access) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Pindai penyimpanan bersama", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(14.dp))
                Text("ZER0 perlu akses berkas untuk mencari isi folder sampah, file .tmp dan .temp yang tidak berubah selama 7 hari, serta folder kosong. Izin ini luas dan memungkinkan pembacaan serta penghapusan berkas. Semua diproses di perangkat. Tidak ada yang dipilih otomatis.")
                Spacer(Modifier.height(16.dp))
                Button({
                    if (Build.VERSION.SDK_INT >= 30) {
                        runCatching { launcher.launch(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                            Uri.parse("package:${ctx.packageName}"))) }.onFailure {
                            runCatching { launcher.launch(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
                                .onFailure { note = "Buka Pengaturan → Akses semua file → ZER0." }
                        }
                    } else legacy.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                }, Modifier.fillMaxWidth()) { Text("Atur akses berkas") }
                Text(note)
            }
        } else {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(note, fontSize = 14.sp)
            val all = report?.items.orEmpty()
            val groups = remember(all) { all.groupBy { it.kind } }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Kind.entries.forEach { k ->
                    FilterChip(selected = k == tab, onClick = { tab = k }, label = {
                        Text("${k.title} ${groups[k]?.size ?: 0}", fontSize = 12.sp)
                    }, colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.background))
                }
            }
            Text(when(tab) {
                Kind.BIN -> "Periksa sebelum menghapus. File di sampah mungkin masih bisa dipulihkan."
                Kind.TEMP -> "Tidak berubah ≥ 7 hari. File sementara mungkin masih dipakai."
                Kind.EMPTY -> "Folder kosong tidak membebaskan ruang file."
            }, fontSize = 14.sp)
            val rows = groups[tab].orEmpty()
            key(tab) {
                LazyColumn(Modifier.weight(1f)) {
                    if (!busy && rows.isEmpty()) item { Text("Tidak ada kandidat.", Modifier.padding(vertical = 20.dp)) }
                    items(rows, key = { it.relative }) { item ->
                        Row(Modifier.fillMaxWidth().clickable(enabled = !busy) {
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
            Button({ confirm = true }, Modifier.fillMaxWidth().padding(vertical = 12.dp).height(54.dp),
                enabled = !busy && picks.isNotEmpty()) {
                Text("Tinjau ${picks.size} pilihan • ${sizeText(picks.keys.sumOf { it.bytes })}")
            }
        }
    }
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
