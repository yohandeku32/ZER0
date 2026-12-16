package com.yohandeku.zero

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

data class Measurement(val before: Long?, val after: Long?, val failed: Boolean) {
    val known get() = before != null && after != null
    val issue: String? get() = when {
        !known -> "Pengukuran tidak lengkap"
        failed -> "Perintah gagal"
        after != 0L -> "Cache tersisa"
        else -> null
    }
}

// Measure the whole selection after each pass, including apps already at zero.
// A missing reading must never be treated as zero or trigger another deletion.
suspend fun verifyCache(
    packages: List<String>,
    read: (String) -> Long?,
    clear: (String) -> Boolean,
    settle: suspend () -> Unit,
    progress: suspend (Map<String, Long?>) -> Unit
): Map<String, Measurement> {
    suspend fun measure() = packages.associateWith {
        currentCoroutineContext().ensureActive()
        read(it)?.takeIf { n -> n >= 0L }
    }
    val before = measure()
    progress(before)
    var values = before
    val failures = mutableSetOf<String>()
    var pending = packages.filter { (before[it] ?: 0) > 0 }
    for (pass in 1..3) {
        if (pending.isEmpty()) break
        for (pkg in pending) {
            currentCoroutineContext().ensureActive()
            if (!clear(pkg)) failures.add(pkg)
        }
        settle()
        values = measure()
        progress(values)
        pending = pending.filter { it !in failures && (values[it] ?: 0) > 0 }
    }
    return packages.associateWith { Measurement(before[it], values[it], it in failures) }
}
