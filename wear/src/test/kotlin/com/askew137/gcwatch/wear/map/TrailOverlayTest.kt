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
        val result = TrailOverlay.apply(theme, night = false)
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
    fun tintedStylesStayWellFormedAndKeepTransparency() {
        for (name in listOf("osmarender", "default")) {
            for (look in MapLook.entries) {
                val tint = look.tint ?: continue
                wellFormed(TrailOverlay.apply(MapTint.recolor(builtIn(name), tint), night = false))
            }
        }
        assertEquals("fill=\"#80000000\"", MapTint.recolor("fill=\"#80000000\"", MapTint::warm))
        assertEquals("fill=\"#ffefcc\"", MapTint.recolor("fill=\"#FFFFFF\"", MapTint::warm))
    }

    @Test
    fun nightThemeGetsTheRulesAtItsEnd() {
        val result = TrailOverlay.apply(File("src/main/assets/themes/night_theme.xml").readText(), night = true)
        wellFormed(result)
        assertTrue("contour_ext" in result && "osmc_color" in result)
    }
}
