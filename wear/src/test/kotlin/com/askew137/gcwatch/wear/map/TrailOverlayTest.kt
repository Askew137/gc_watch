package com.askew137.gcwatch.wear.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class TrailOverlayTest {

    private fun wellFormed(xml: String) {
        DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml.byteInputStream())
    }

    private fun builtIn(name: String) =
        javaClass.getResourceAsStream("/assets/mapsforge/$name.xml")!!.bufferedReader().readText()

    /** Contours above the area fills but under the roads, trail marks above the roads. */
    private fun assertOrder(theme: String, forest: String, roadsStart: String, afterRoads: String) {
        val result = TrailOverlay.trails(TrailOverlay.contours(theme, night = false), night = false)
        wellFormed(result)
        val contours = result.indexOf("contour_ext")
        val marks = result.indexOf("osmc_color")
        assertTrue(contours > result.lastIndexOf(forest))
        assertTrue(contours < result.indexOf(roadsStart))
        assertTrue(marks > result.indexOf(roadsStart))
        assertTrue(marks < result.indexOf(afterRoads))
    }

    @Test
    fun rulesLandBetweenTheRightLayersOfBothBuiltInStyles() {
        assertOrder(builtIn("osmarender"), "patterns/wood", "<!-- highway casings -->", "<!-- man_made features -->")
        assertOrder(builtIn("default"), "patterns/military", "<!-- highway casings -->", "<!-- highway captions etc. -->")
    }

    @Test
    fun contoursAndTrailMarksAreIndependent() {
        val night = File("src/main/assets/themes/night_theme.xml").readText()
        for ((theme, isNight) in listOf(builtIn("osmarender") to false, builtIn("default") to false, night to true)) {
            val contours = TrailOverlay.contours(theme, isNight)
            assertTrue("contour_ext" in contours && "osmc_color" !in contours)
            val trails = TrailOverlay.trails(theme, isNight)
            assertTrue("osmc_color" in trails && "contour_ext" !in trails)
        }
    }

    @Test
    fun invertedColoursKeepTransparencyAndHue() {
        assertEquals("fill=\"#80ffffff\"", MapTint.recolor("fill=\"#80000000\"", MapTint::inverted))
        assertEquals("fill=\"#0000ff\"", MapTint.recolor("fill=\"#0000FF\"", MapTint::inverted))
        assertEquals("fill=\"#c9e4ff\"", MapTint.recolor("fill=\"#001b36\"", MapTint::inverted))
    }

    @Test
    fun nightThemeGetsTheRulesAtItsEnd() {
        val theme = File("src/main/assets/themes/night_theme.xml").readText()
        val result = TrailOverlay.trails(TrailOverlay.contours(theme, night = true), night = true)
        wellFormed(result)
        assertTrue("contour_ext" in result && "osmc_color" in result)
    }
}
