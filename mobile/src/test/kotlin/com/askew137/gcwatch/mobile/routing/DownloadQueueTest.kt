package com.askew137.gcwatch.mobile.routing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadQueueTest {

    @Test
    fun handsOutInOrderWithoutDuplicates() {
        val queue = DownloadQueue()
        queue.add("E10_N50", false)
        queue.add("E15_N50", false)
        queue.add("E10_N50", false)
        assertEquals("E10_N50", queue.next()?.tile)
        queue.add("E10_N50", false) // already being downloaded
        assertEquals(listOf("E15_N50"), queue.waiting)
        assertEquals("E15_N50", queue.next()?.tile)
        assertNull(queue.next())
        assertNull(queue.current)
    }

    @Test
    fun consentForMobileDataIsKept() {
        val queue = DownloadQueue()
        queue.add("E10_N50", false)
        queue.add("E10_N50", true)
        queue.add("E10_N50", false)
        assertTrue(queue.next()!!.allowMetered)
    }

    @Test
    fun updateIsOfferedOnlyForClearlyNewerData() {
        val day = 24L * 60 * 60 * 1000
        val local = 100 * day
        assertFalse(SegmentRepository.isOutdated(local, null))
        assertFalse(SegmentRepository.isOutdated(local, local + 7 * day))
        assertTrue(SegmentRepository.isOutdated(local, local + 31 * day))
    }
}
