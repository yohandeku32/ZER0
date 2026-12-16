package com.yohandeku.zero

import org.junit.Assert.*
import org.junit.Test

class PolicyTest {
    @Test fun modeGate() {
        assertFalse(canClean(null, 5))
        assertFalse(canClean(Mode.MANUAL, 5))
        assertFalse(canClean(Mode.ROOT, 0))
        assertTrue(canClean(Mode.ROOT, 1))
    }
    @Test fun cacheOnly() {
        assertEquals("/system/bin/pm clear --cache-only --user 10 com.example.app", cacheCommand("com.example.app",10))
        for (bad in listOf("", "--user", "com.app;id", "com.app\nid", "a.b c"))
            assertTrue(runCatching { cacheCommand(bad,0) }.isFailure)
    }
    @Test fun format() {
        assertEquals("2,48 GB", sizeText(2480000000L))
        assertEquals("820 MB", sizeText(820000000))
        assertEquals("0 B", sizeText(0))
    }
}