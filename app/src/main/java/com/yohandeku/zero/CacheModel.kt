package com.yohandeku.zero

import android.app.*
import android.app.usage.StorageStatsManager
import android.content.Intent
import android.graphics.Bitmap
import android.os.Process
import androidx.compose.runtime.*
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import java.util.concurrent.TimeUnit

data class Entry(val pkg: String, val label: String, val bytes: Long, val icon: Bitmap)
enum class Phase { ACCESS, SCAN, READY, CLEAN }

class CacheModel(private val app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("intro", 0)
    var mode by mutableStateOf(Mode.entries.find { it.name == prefs.getString("mode", null) })
        private set

    fun choose(next: Mode) {
        if (phase == Phase.CLEAN || phase == Phase.SCAN) return
        prefs.edit().putString("mode", next.name).apply()
        mode = next
        if (phase == Phase.ACCESS) scan()
    }

    var phase by mutableStateOf(Phase.ACCESS)
        private set
    var rows by mutableStateOf(emptyList<Entry>())
        private set
    var selected by mutableStateOf(emptySet<String>())
        private set
    var message by mutableStateOf<String?>(null)
    var manual by mutableStateOf(false)
    var report by mutableStateOf<Map<String, Measurement>?>(null)
    var reportNames = emptyMap<String, String>()
    var initial by mutableLongStateOf(0L)
    var remaining by mutableLongStateOf(0L)
    val total by derivedStateOf { rows.sumOf { it.bytes } }
    val chosen by derivedStateOf { rows.sumOf { if (it.pkg in selected) it.bytes else 0L } }
    private val pm = app.packageManager
    private val user = Process.myUserHandle()

    fun toggle(pkg: String) {
        if (phase == Phase.READY)
            selected = if (pkg in selected) selected - pkg else selected + pkg
    }

    fun selectAll() {
        if (phase == Phase.READY)
            selected = if (selected.size == rows.size) emptySet() else rows.map { it.pkg }.toSet()
    }

    fun scan() {
        if (mode == null) return
        if (phase == Phase.CLEAN || phase == Phase.SCAN) return
        val ops = requireNotNull(app.getSystemService(AppOpsManager::class.java))
        if (ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), app.packageName)
            != AppOpsManager.MODE_ALLOWED) {
            phase = Phase.ACCESS
            rows = emptyList()
            selected = emptySet()
            return
        }
        phase = Phase.SCAN
        viewModelScope.launch {
            val before = rows.map { it.pkg }.toSet()
            val old = selected
            var skipped = 0
            val results = runCatching {
                withContext(Dispatchers.IO) {
                    val stats = requireNotNull(app.getSystemService(StorageStatsManager::class.java))
                    val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    val px = (40 * app.resources.displayMetrics.density).toInt()
                    pm.queryIntentActivities(query, 0).map { it.activityInfo.applicationInfo }
                        .distinctBy { it.packageName }.filter { it.uid != Process.myUid() }
                        .mapNotNull { info ->
                            ensureActive()
                            runCatching {
                                val pkg = info.packageName
                                if (pm.getPackagesForUid(info.uid)?.size != 1) return@mapNotNull null
                                val bytes = stats.queryStatsForPackage(info.storageUuid, pkg, user).cacheBytes
                                if (bytes <= 0) return@mapNotNull null
                                Entry(pkg, info.loadLabel(pm).toString(), bytes, info.loadIcon(pm).toBitmap(px, px))
                            }.onFailure { skipped++ }.getOrNull()
                        }.sortedByDescending { it.bytes }
                }
            }
            ensureActive()
            results.onSuccess { list ->
                rows = list
                selected = list.map { it.pkg }.filter { it !in before || it in old }.toSet()
                if (skipped > 0) message = "$skipped aplikasi tidak dapat dibaca."
            }.onFailure { message = "Pemindaian gagal. Periksa akses penggunaan." }
            phase = Phase.READY
        }
    }

    private fun root(command: String): String? = runCatching {
        val proc = ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
        try {
            if (!proc.waitFor(30, TimeUnit.SECONDS) || proc.exitValue() != 0) null
            else proc.inputStream.bufferedReader().use { it.readText().trim() }
        } finally { proc.destroyForcibly() }
    }.getOrNull()

    fun clean() {
        if (phase != Phase.READY || !canClean(mode, selected.size)) return
        val queue = rows.filter { it.pkg in selected }
        remaining = chosen
        initial = chosen
        phase = Phase.CLEAN
        viewModelScope.launch {
            val profileId = Process.myUid() / 100_000 // Android PER_USER_RANGE
            val supported = withContext(Dispatchers.IO) {
                root("id -u") == "0" &&
                    root("/system/bin/pm help | /system/bin/grep -F -- '--cache-only'")?.contains("--cache-only") == true
            }
            if (!supported) {
                phase = Phase.READY
                manual = true
                return@launch
            }
            val stats = app.getSystemService(StorageStatsManager::class.java)
            val labels = queue.associate { it.pkg to it.label }
            initial = chosen
            var first = true
            try {
                val result = withContext(Dispatchers.IO) {
                    verifyCache(
                        packages = labels.keys.toList(),
                        read = { pkg ->
                            runCatching {
                                val info = pm.getApplicationInfo(pkg, 0)
                                stats?.queryStatsForPackage(info.storageUuid, pkg, user)?.cacheBytes
                            }.getOrNull()
                        },
                        clear = { pkg ->
                            runCatching {
                                val info = pm.getApplicationInfo(pkg, 0)
                                info.uid != Process.myUid() &&
                                    pm.getPackagesForUid(info.uid)?.singleOrNull() == pkg &&
                                    root(cacheCommand(pkg, profileId)) == "Success"
                            }.getOrDefault(false)
                        },
                        settle = { delay(900) },
                        progress = { sizes ->
                            withContext(Dispatchers.Main.immediate) {
                                remaining = queue.sumOf { sizes[it.pkg] ?: it.bytes }
                                if (first) {
                                    initial = remaining
                                    first = false
                                }
                            }
                        }
                    )
                }
                // Keep the previous value on a read error and mark it in the report.
                rows = rows.mapNotNull { row ->
                    val size = result[row.pkg]?.after ?: return@mapNotNull row
                    if (size == 0L) null else row.copy(bytes = size)
                }.sortedByDescending { it.bytes }
                selected = selected.intersect(rows.map { it.pkg }.toSet())
                reportNames = labels
                report = result
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                message = "Verifikasi gagal. Scan ulang untuk memperbarui ukuran cache."
            } finally {
                phase = Phase.READY
            }
        }
    }
}
