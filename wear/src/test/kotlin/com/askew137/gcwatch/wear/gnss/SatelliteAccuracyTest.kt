package com.askew137.gcwatch.wear.gnss

import com.askew137.gcwatch.wear.gnss.SatelliteAccuracy.Satellite
import com.askew137.gcwatch.wear.gnss.SatelliteAccuracy.horizontalMeters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SatelliteAccuracyTest {

    /** One satellite overhead and [count] around, [elevation] degrees high. */
    private fun sky(count: Int, elevation: Float, signal: Float) =
        List(count) { Satellite(it * 360f / count, elevation, signal) } + Satellite(0f, 90f, signal)

    @Test
    fun matchesTheKnownDilutionOfPrecision() {
        // Four satellites on the horizon and one overhead: horizontal dilution exactly 1, so the result is the
        // error of one distance: sqrt(5² + 22500 / 10^4.5) m.
        assertEquals(5.07f, horizontalMeters(sky(4, 0f, 45f))!!, 0.01f)
    }

    @Test
    fun weakSignalsAndFewSatellitesMakeItWorse() {
        val open = horizontalMeters(sky(12, 40f, 42f))!!
        val forest = horizontalMeters(sky(7, 40f, 22f))!!
        assertTrue("$open", open in 3f..6f)
        assertTrue("$forest", forest in 8f..25f)
        // All satellites in one half of the sky, as under a cliff.
        val cliff = List(6) { Satellite(it * 30f, 35f + 5 * (it % 3), 30f) }
        assertTrue(horizontalMeters(cliff)!! > horizontalMeters(sky(5, 35f, 30f))!!)
    }

    @Test
    fun countsOnAnOrdinarySkyWhenDirectionsAreMissing() {
        fun blind(count: Int, signal: Float) = horizontalMeters(List(count) { Satellite(0f, 0f, signal) })!!
        assertEquals(horizontalMeters(sky(9, 40f, 35f))!!, blind(10, 35f), 0.1f)
        assertTrue(blind(6, 22f) > blind(12, 40f))
    }

    @Test
    fun saysNothingWithoutAPosition() {
        assertNull(horizontalMeters(emptyList()))
        assertNull(horizontalMeters(sky(2, 40f, 40f)))
        // All in one direction.
        assertNull(horizontalMeters(List(10) { Satellite(120f, 30f, 35f) }))
        assertNull(horizontalMeters(List(6) { Satellite(Float.NaN, 40f, 35f) }))
    }
}
