package com.yohandeku.zero

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files

class JunkTest {
    @get:Rule val dir = TemporaryFolder()
    @Test fun reviewAndRevalidate() = runBlocking {
        val scanner = JunkScanner(dir.root)
        val empty = dir.newFolder("empty")
        dir.newFolder("Download")
        dir.newFolder("Android", "data", "empty")
        dir.newFile("new.tmp")
        dir.newFile("keep.jpg")
        dir.newFile(".trashed-1777777777-photo.jpg")
        dir.newFolder(".Trash")
        val trash = dir.newFile(".Trash/item")
        val old = dir.newFile("old.TEMP")
        old.setLastModified(System.currentTimeMillis() - 8L * 86400000)
        Files.createSymbolicLink(dir.root.resolve("alias.tmp").toPath(), old.toPath())
        val rows = scanner.scan().items
        assertEquals(4, rows.size)
        empty.resolve("new.txt").writeText("keep")
        old.writeText("changed")
        assertFalse(scanner.remove(rows.single { it.kind == Kind.EMPTY }))
        assertFalse(scanner.remove(rows.single { it.kind == Kind.TEMP }))
        assertTrue(scanner.remove(rows.single { it.relative == ".Trash/item" }))
        assertFalse(trash.exists())
        assertTrue(empty.resolve("new.txt").exists())
        assertTrue(old.exists())
    }
}
