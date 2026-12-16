package com.yohandeku.zero

import java.util.Locale

fun sizeText(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> String.format(Locale.forLanguageTag("id-ID"), "%.2f GB", bytes / 1e9)
    bytes >= 1_000_000 -> "${bytes / 1_000_000} MB"
    bytes >= 1000 -> "${bytes / 1000} KB"
    else -> "$bytes B"
}

fun cacheCommand(pkg: String, user: Int): String {
    require(user >= 0 && Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+").matches(pkg))
    return "/system/bin/pm clear --cache-only --user $user $pkg"
}

enum class Mode(val title: String, val detail: String) {
    MANUAL("Non-root", "Ketuk aplikasi untuk membuka Info aplikasi, lalu pilih Penyimpanan & cache → Hapus cache. Tanpa izin root."),
    ROOT("Root", "Bersihkan beberapa aplikasi sekaligus. ZER0 meminta izin root saat kamu mengonfirmasi pembersihan.")
}

fun canClean(mode: Mode?, count: Int) = mode == Mode.ROOT && count > 0
