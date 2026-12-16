package com.yohandeku.zero

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class VerificationTest {
    @Test fun verifyEachPass() = runBlocking {
        val samples = mapOf(
            "clear" to listOf(100L, 0L, 0L, 5L),
            "partial" to listOf(90L, 10L, 0L, 0L),
            "unchanged" to listOf(60L, 60L, 60L, 60L),
            "failure" to listOf(80L, 80L, 80L, 80L),
            "unknown" to listOf(20L, null, null, null),
            "empty" to listOf(0L, 0L, 0L, 0L)
        )
        var pass = 0
        val calls = mutableListOf<String>()
        val readings = mutableListOf<Long?>()
        val results = verifyCache(samples.keys.toList(),
            { samples.getValue(it)[pass] }, { calls.add(it); it != "failure" },
            { pass++ }, { readings.add(it["failure"]) })
        assertEquals(3, pass)
        assertEquals(listOf(80L, 80L, 80L, 80L), readings)
        assertEquals(mapOf("clear" to 1, "partial" to 2, "unchanged" to 3,
            "failure" to 1, "unknown" to 1), calls.groupingBy { it }.eachCount())
        assertEquals(5L, results.getValue("clear").after)
        assertNull(results.getValue("partial").issue)
        assertTrue(results.getValue("failure").failed)
        assertFalse(results.getValue("unknown").known)
        assertNotNull(results.getValue("unchanged").issue)
    }

    @Test fun unreadableIsNotZero() = runBlocking {
        val result = verifyCache(listOf("app"), { null }, { error("must not clear") },
            { error("no retry") }, {}).getValue("app")
        assertFalse(result.known)
        assertNull(result.after)
    }
}
