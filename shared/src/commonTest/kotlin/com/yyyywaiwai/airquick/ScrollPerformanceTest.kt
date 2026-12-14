package com.yyyywaiwai.airquick

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ScrollPerformanceTest {
    @Test
    fun licenseChunksRejoinIntoTheOriginalText() {
        val text = (1..230).joinToString("\n") { if (it % 9 == 0) "" else "line $it of the notice" } + "\n"
        val chunks = licenseChunks(text)
        assertEquals(text, chunks.joinToString("\n"))
        assertTrue(chunks.size > 1, "a long notice must be split")
        assertTrue(chunks.all { it.split('\n').size <= 48 }, "no chunk may exceed the line cap")
        // Paragraph breaks are preferred once a chunk is long enough.
        assertTrue(chunks.dropLast(1).all { it.endsWith("\n") || it.split('\n').size == 48 })
    }

    @Test
    fun shortAndEmptyNoticesStayInOneChunk() {
        assertEquals(listOf(""), licenseChunks(""))
        assertEquals(listOf("MIT\n\nCopyright"), licenseChunks("MIT\n\nCopyright"))
    }

    @Test
    fun pulseBreathesBetweenItsBoundsEvery2400ms() {
        assertEquals(.65f, pulseScale(0), 0.0001f)
        assertEquals(1f, pulseScale(1200), 0.0001f)
        assertEquals(.65f, pulseScale(2400), 0.0001f)
        assertEquals(pulseScale(300), pulseScale(2100), 0.0001f)
        val rising = (0..1200 step 50).map { pulseScale(it.toLong()) }
        assertTrue(rising.zipWithNext().all { (a, b) -> b >= a }, "the pulse must grow during the first half")
        assertEquals(.65f, pulseScale(-5), 0.0001f)
    }

    @Test
    fun logEntriesAreKeyedByTheirPosition() {
        val bridge = AppBridge()
        bridge.update("""{"type":"logs","entries":[{"time":1,"level":"error","category":"a","message":"one"},{"time":2,"message":""},{"time":3,"category":"b","message":"two"}]}""")
        assertEquals(listOf(0, 1), bridge.logs.map { it.id })
        assertEquals(listOf("one", "two"), bridge.logs.map { it.message })
    }
}
