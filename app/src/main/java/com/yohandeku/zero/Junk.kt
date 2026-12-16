package com.yohandeku.zero

import java.io.File
import java.nio.file.*
import java.nio.file.attribute.BasicFileAttributes
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

enum class Kind(val title: String) { BIN("Sampah"), TEMP("Temp"), EMPTY("Kosong") }
data class Candidate(val relative: String, val kind: Kind, val bytes: Long, val modified: Long, val key: String?)
data class Report(val items: List<Candidate>, val skipped: Int)

private val bins = setOf(".trash", ".trash-1000", ".recyclebin", "recycle.bin", "\$recycle.bin", ".recycle_bin")
private val reserved = setOf("android","dcim","documents","download","pictures","movies","music",
    "notifications","alarms","audiobooks","podcasts","recordings","ringtones","lost.dir","miui")
private const val week = 7L * 86400000

class JunkScanner(base: File) {
    private val root = base.canonicalFile.toPath()
    private fun attrs(p: Path) = Files.readAttributes(p, BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS)
    private fun excluded(p: Path): Boolean {
        val name = p.fileName.toString().lowercase()
        return name == "android" || name == "lost.dir" || name == ".thumbnails" ||
            (name.startsWith(".") && name !in bins && !name.startsWith(".trashed-"))
    }

    private fun classify(p: Path, a: BasicFileAttributes, now: Long, empty: Boolean): Candidate? {
        val rel = root.relativize(p)
        val name = p.fileName.toString().lowercase()
        val modified = a.lastModifiedTime().toMillis()
        val bin = rel.any { it.toString().lowercase() in bins }
        val kind = when {
            a.isDirectory && empty && !bin && name !in reserved && !name.startsWith(".") -> Kind.EMPTY
            !a.isRegularFile -> return null
            name == ".nomedia" -> return null
            bin || Regex("^\\.trashed-[0-9]+-.+").matches(name) -> Kind.BIN
            (name.endsWith(".tmp") || name.endsWith(".temp")) && modified in 1..(now - week) -> Kind.TEMP
            else -> return null
        }
        return Candidate(rel.toString(), kind, if (a.isDirectory) 0L else a.size(), modified, a.fileKey()?.toString())
    }

    suspend fun scan(now: Long = System.currentTimeMillis()): Report {
        val result = mutableListOf<Candidate>()
        val todo = ArrayDeque<Path>()
        todo.add(root)
        var skipped = 0
        while (todo.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            val p = todo.removeLast()
            try {
                if (p != root && excluded(p)) continue
                val a = attrs(p)
                if (a.isSymbolicLink) continue
                var empty = false
                if (a.isDirectory) {
                    val children = p.toFile().listFiles()
                    if (children == null) {
                        if (p == root) error("Penyimpanan tidak dapat dibaca")
                        skipped++
                        continue
                    }
                    empty = children.isEmpty()
                    children.forEach { todo.add(it.toPath()) }
                }
                if (p != root) classify(p, a, now, empty)?.let(result::add)
            } catch (_: java.io.IOException) { if (p == root) error("Gagal membaca penyimpanan"); skipped++ }
              catch (_: SecurityException) { if (p == root) error("Izin ditolak"); skipped++ }
        }
        return Report(result.sortedByDescending { it.bytes }, skipped)
    }

    // Never recursively remove a directory. Recheck the original entry immediately before deletion.
    fun remove(item: Candidate): Boolean = runCatching {
        val p = root.resolve(item.relative).normalize()
        if (p == root || !p.startsWith(root) || p.toRealPath() != p) return false
        var current = root
        for (part in root.relativize(p)) {
            current = current.resolve(part)
            if (excluded(current) || Files.isSymbolicLink(current)) return false
        }
        val a = attrs(p)
        val empty = a.isDirectory && p.toFile().list()?.isEmpty() == true
        if (classify(p, a, System.currentTimeMillis(), empty) != item) return false
        Files.delete(p)
        true
    }.getOrDefault(false)
}
