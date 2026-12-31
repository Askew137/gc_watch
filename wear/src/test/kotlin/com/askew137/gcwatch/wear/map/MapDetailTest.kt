package com.askew137.gcwatch.wear.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mapsforge.core.model.Tag
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class MapDetailTest {

    private val themes = listOf("osmarender", "default")

    private fun builtIn(name: String) =
        javaClass.getResourceAsStream("/assets/mapsforge/$name.xml")!!.bufferedReader().readText()

    private fun elements(xml: String, tag: String): List<Element> {
        val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml.byteInputStream()).getElementsByTagName(tag)
        return (0 until nodes.length).map { nodes.item(it) as Element }
    }

    private fun Element.rules(): List<Element> =
        generateSequence(parentNode) { it.parentNode }.filterIsInstance<Element>().filter { it.tagName == "rule" }.toList()

    private fun Element.isUnder(key: String, value: String) =
        rules().any { key in it.getAttribute("k").split('|') && value in it.getAttribute("v").split('|') }

    @Test
    fun houseNumbersGoAndNothingElse() {
        for (name in themes) {
            val theme = builtIn(name)
            val numbers = elements(theme, "caption").count { it.getAttribute("k") == "addr:housenumber" }
            assertTrue(numbers > 0)
            val result = MapDetail.apply(theme, houseNumbers = false, hidden = emptySet())
            assertEquals(elements(theme, "caption").size - numbers, elements(result, "caption").size)
            assertFalse(elements(result, "caption").any { it.getAttribute("k") == "addr:housenumber" })
            assertEquals(elements(theme, "symbol").count { !it.isUnder("highway", "traffic_signals") }, elements(result, "symbol").size)
        }
    }

    @Test
    fun hiddenGroupsLoseTheirIconsAndOthersStay() {
        val icons = mapOf(
            PoiGroup.TRANSIT to ("highway" to "bus_stop"), PoiGroup.CAR to ("amenity" to "parking"),
            PoiGroup.SERVICES to ("amenity" to "restaurant"), PoiGroup.SIGHTS to ("tourism" to "museum"),
        )
        for (name in themes) {
            val theme = builtIn(name)
            for (hidden in PoiGroup.entries.map { setOf(it) } + setOf(PoiGroup.entries.toSet())) {
                val result = MapDetail.apply(theme, houseNumbers = true, hidden = hidden)
                val left = elements(result, "symbol")
                for ((group, tag) in icons) {
                    assertEquals("$name $group hidden=$hidden", group !in hidden, left.any { it.isUnder(tag.first, tag.second) })
                }
                assertTrue(left.any { it.isUnder("natural", "peak") })
                for (tag in listOf("caption", "pathText", "area")) assertEquals(elements(theme, tag).size, elements(result, tag).size)
            }
        }
    }

    /** Only landscape icons may stay when everything is hidden; the rest must belong to a group. */
    @Test
    fun everyIconBelongsToAGroupOrTheLandscape() {
        for (name in themes) {
            val left = elements(MapDetail.apply(builtIn(name), true, PoiGroup.entries.toSet()), "symbol")
            left.forEach { symbol ->
                assertTrue(symbol.getAttribute("src"), symbol.rules().any { rule -> rule.getAttribute("k").split('|').any { it in LANDSCAPE } })
            }
        }
    }

    @Test
    fun trafficLightsAreNeverDrawn() {
        for (name in themes) {
            assertTrue(elements(builtIn(name), "symbol").any { it.isUnder("highway", "traffic_signals") })
            val result = MapDetail.apply(builtIn(name), houseNumbers = true, hidden = emptySet())
            assertTrue(elements(result, "symbol").none { it.isUnder("highway", "traffic_signals") })
        }
    }

    /** `v="~"` means "without this tag": the night map used to name streams instead of streets. */
    @Test
    fun nightMapNamesStreets() {
        val names = elements(File("src/main/assets/themes/night_theme.xml").readText(), "pathText")
        assertTrue(names.any { it.isUnder("highway", "*") })
    }

    @Test
    fun groupsComeFromTheTags() {
        fun group(vararg tags: Pair<String, String>) = PoiGroup.of(tags.map { Tag(it.first, it.second) })
        assertEquals(PoiGroup.CAR, group("amenity" to "parking", "name" to "P1"))
        assertEquals(PoiGroup.SERVICES, group("shop" to "electronics"))
        assertEquals(PoiGroup.SIGHTS, group("building" to "yes", "tourism" to "museum"))
        assertEquals(PoiGroup.TRANSIT, group("highway" to "bus_stop"))
        assertNull(group("highway" to "residential", "name" to "Panská"))
        assertNull(group("place" to "suburb"))
        assertNull(group("natural" to "peak", "tourism" to "viewpoint"))
        assertNull(group("leisure" to "park", "name" to "Městské sady"))
    }

    /** Icons used to vanish next to slanting street names. */
    @Test
    fun streetNamesLeaveRoomForIconsAndPlaceNamesGoFirst() {
        for (name in themes) {
            val result = MapDetail.apply(builtIn(name), houseNumbers = true, hidden = emptySet())
            fun priority(e: Element) = e.getAttribute("priority").ifEmpty { "0" }.toInt()
            val stop = elements(result, "symbol").first { it.isUnder("highway", "bus_stop") }
            val village = elements(result, "caption").first { it.isUnder("place", "village") }
            assertTrue(priority(village) > priority(stop))
            val streets = elements(result, "pathText").filter { it.isUnder("highway", "residential") && it.getAttribute("k") == "name" }
            assertTrue(streets.isNotEmpty() && streets.all { it.getAttribute("display") == "always" })
            // Without icons the names keep apart from each other as the style has it.
            val plain = MapDetail.apply(builtIn(name), houseNumbers = true, hidden = PoiGroup.entries.toSet())
            fun always(xml: String) = elements(xml, "pathText").count { it.getAttribute("display") == "always" }
            assertEquals(always(builtIn(name)), always(plain))
            assertEquals(elements(builtIn(name), "symbol").count { !it.isUnder("highway", "traffic_signals") }, elements(result, "symbol").size)
        }
    }

    /** Each icon of the themes must have a name in every language, or a tap would show nothing useful. */
    @Test
    fun everyIconHasANameInAllLanguages() {
        val item = Regex("<item>(.*)</item>")
        val languages = listOf("values", "values-cs", "values-de").map { dir ->
            PoiNames.parse(item.findAll(File("src/main/res/$dir/poi_types.xml").readText()).map { it.groupValues[1] }.toList())
        }
        assertEquals(languages[0].keys, languages[1].keys)
        assertEquals(languages[0].keys, languages[2].keys)
        val notPlaces = setOf("religion", "denomination", "access", "drinking_water")
        for (name in themes) for (symbol in elements(builtIn(name), "symbol")) {
            val rule = symbol.rules().firstOrNull { rule ->
                val values = rule.getAttribute("v").split('|')
                rule.getAttribute("k").split('|').none { it in notPlaces } && values.none { it == "*" || it == "~" || it == "yes" }
            } ?: continue
            for (value in rule.getAttribute("v").split('|')) {
                if (value == "weir" || value == "traffic_signals") continue // a water feature; never drawn
                assertTrue("$name: $value", languages.all { value in it })
            }
        }
    }

    @Test
    fun kindComesFromTheMostTellingTag() {
        assertEquals("bus_stop", kindsOf(listOf(Tag("name", "Klíše"), Tag("highway", "bus_stop")))?.first())
        assertEquals("museum", kindsOf(listOf(Tag("building", "yes"), Tag("tourism", "museum")))?.first())
        assertEquals(listOf("yes", "building"), kindsOf(listOf(Tag("building", "yes"), Tag("name", "Dům kultury"))))
        assertEquals("peak", kindsOf(listOf(Tag("natural", "peak"), Tag("ele", "654")))?.first())
        assertNull(kindsOf(listOf(Tag("place", "suburb"), Tag("name", "Střekov"))))
        assertNull(kindsOf(listOf(Tag("natural", "wood"))))
    }

    /** The looks with our own roads: complete colours, and the anchors that trails and contours need. */
    @Test
    fun outdoorLooksAreCompleteThemes() {
        for (look in MapLook.entries) {
            val palette = look.palette ?: continue
            val theme = OutdoorTheme.build(File("src/main/assets/${look.ways}").readText(), builtIn("default"), palette, look.icons)
            assertFalse("\"@" in theme)
            val underpass = palette["underpass"] ?: "#ccbbaa"
            assertTrue(elements(theme, "line").any { it.isUnder("tunnel", "yes") && it.isUnder("highway", "footway") && it.getAttribute("stroke") == underpass })
            assertTrue(palette.getValue("suburb") in theme && palette.getValue("town") in theme)
            assertTrue(elements(theme, "symbol").any { it.isUnder("highway", "bus_stop") })
            val trails = TrailOverlay.apply(theme, night = false, dark = look.dark, contours = look.contours)
            assertEquals(look == MapLook.CACHING, "#cc00663a" in trails)
            assertTrue(trails.indexOf("contour_ext") in trails.indexOf("k=\"building\"")..trails.indexOf("<!-- highway casings -->"))
            assertTrue(trails.indexOf("osmc_color") > trails.indexOf("<!-- highway cores -->"))
            assertTrue(elements(MapDetail.apply(trails, houseNumbers = false, hidden = PoiGroup.entries.toSet()), "symbol").none { it.isUnder("highway", "bus_stop") })
        }
    }

    /** On dark land: no dark letters, light outlines or original icons left over. */
    @Test
    fun darkLookIsLightOnDark() {
        val ways = File("src/main/assets/${OutdoorTheme.WAYS}").readText()
        val theme = OutdoorTheme.build(ways, builtIn("default"), OutdoorTheme.DARK, IconStyle.DARK)
        fun light(color: String) = color.takeLast(6).chunked(2).map { it.toInt(16) }.let { it.max() + it.min() > 255 }
        for (text in elements(theme, "caption") + elements(theme, "pathText")) {
            assertTrue(text.getAttribute("fill"), light(text.getAttribute("fill")))
            assertFalse(text.getAttribute("stroke"), light(text.getAttribute("stroke")))
        }
        val icons = elements(theme, "symbol").map { it.getAttribute("src") }.toSet()
        assertTrue(icons.size > 50)
        for (icon in icons) {
            val svg = IconStyle.provider.createInputStream("/assets/", icon)!!.bufferedReader().use { it.readText() }
            assertTrue(icon, elements(svg, "svg").single().hasAttribute("fill"))
            assertFalse(icon, "#734a08" in svg.lowercase())
        }
        assertNull(IconStyle.provider.createInputStream("/assets/", "jar:symbols/bench.svg"))
    }

    /** Icons and their names in greys only, as in the Geocaching app; the light insides stay. */
    @Test
    fun cachingLookHasGreyIcons() {
        val ways = File("src/main/assets/${OutdoorTheme.CACHING_WAYS}").readText()
        val theme = OutdoorTheme.build(ways, builtIn("default"), OutdoorTheme.CACHING, IconStyle.GREY)
        assertTrue(elements(theme, "caption").none { it.getAttribute("fill").lowercase() in setOf("#734a08", "#0092da", "#ac39ac") })
        for (icon in elements(theme, "symbol").map { it.getAttribute("src") }.toSet()) {
            val svg = IconStyle.provider.createInputStream("/assets/", icon)!!.bufferedReader().use { it.readText() }
            elements(svg, "svg")
            assertFalse(icon, Regex("#(734a08|0092da|ac39ac|39ac39)", RegexOption.IGNORE_CASE) in svg)
        }
    }

    @Test
    fun invertingKeepsTheHue() {
        assertEquals(0x000000, MapTint.inverted(0xFFFFFF))
        assertEquals(0xF7CE8C, MapTint.inverted(0x734A08))
        assertEquals(0x734A08, MapTint.inverted(MapTint.inverted(0x734A08)))
    }
}
