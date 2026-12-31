package com.askew137.gcwatch.wear.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.model.Tag
import org.mapsforge.core.model.Tile
import org.mapsforge.map.datastore.MapDataStore
import org.mapsforge.map.datastore.MapReadResult
import org.mapsforge.map.datastore.PointOfInterest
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

    private val pois = PoiType.rules()

    @Test
    fun houseNumbersGoAndNothingElse() {
        for (name in themes) {
            val with = elements(MapDetail.apply(builtIn(name), houseNumbers = true, pois = pois), "caption")
            val without = elements(MapDetail.apply(builtIn(name), houseNumbers = false, pois = pois), "caption")
            fun numbers(captions: List<Element>) = captions.count { it.getAttribute("k") == "addr:housenumber" }
            assertTrue(numbers(with) > 0)
            assertEquals(0, numbers(without))
            assertEquals(with.size - numbers(with), without.size)
        }
    }

    /** The styles keep icons of peaks and caves; all the others are ours, each type in every style. */
    @Test
    fun pointsOfInterestAreOurs() {
        val signs = PoiType.entries.flatMap { it.signs.asList() }
        assertEquals(signs.size, signs.map { it.id }.toSet().size)
        for (name in themes) {
            val plain = elements(MapDetail.apply(builtIn(name), true, null), "symbol")
            assertTrue(plain.any { it.isUnder("natural", "peak") })
            for (symbol in plain) {
                assertTrue(symbol.getAttribute("src"), symbol.rules().any { rule -> rule.getAttribute("k").split('|').any { it in LANDSCAPE } })
            }
            val result = MapDetail.apply(builtIn(name), true, pois)
            for (sign in signs) {
                assertEquals(sign.id, if (sign.icon == null) 0 else 1, elements(result, "symbol").count { it.isUnder(PoiType.SIGN, sign.id) })
                assertEquals(sign.id, 1, elements(result, "caption").count { it.isUnder(PoiType.SIGN, sign.id) && it.getAttribute("k") == PoiType.NAME })
            }
            for (tag in listOf("pathText", "area")) assertEquals(elements(builtIn(name), tag).size, elements(result, tag).size)
        }
    }

    @Test
    fun everySignHasItsIcon() {
        for (sign in PoiType.entries.flatMap { it.signs.asList() }) {
            val icon = sign.icon ?: continue
            assertTrue(icon, javaClass.getResource("/assets/symbols/$icon.svg") != null)
        }
    }

    private fun tags(vararg tags: Pair<String, String>) = tags.map { Tag(it.first, it.second) }

    private fun type(vararg tags: Pair<String, String>) = PoiType.signsOf(tags(*tags)).firstOrNull()?.second?.type

    @Test
    fun typesComeFromTheTags() {
        assertEquals(PoiType.PARKING, type("amenity" to "parking", "name" to "P1"))
        assertEquals(PoiType.SHOP, type("shop" to "electronics"))
        assertEquals(PoiType.MUSEUM, type("building" to "yes", "tourism" to "museum"))
        assertEquals(PoiType.BUS, type("highway" to "bus_stop"))
        assertEquals(PoiType.PARK, type("leisure" to "park", "name" to "Městské sady"))
        assertEquals(PoiType.SPORT, type("leisure" to "pitch", "sport" to "soccer"))
        assertEquals(PoiType.CASTLE, type("historic" to "castle", "tourism" to "attraction"))
        assertEquals(PoiType.CEMETERY, type("landuse" to "cemetery"))
        assertNull(type("highway" to "residential", "name" to "Panská"))
        assertNull(type("highway" to "traffic_signals"))
        assertNull(type("place" to "suburb"))
        assertNull(type("landuse" to "forest"))
        assertNull(type("natural" to "peak", "tourism" to "viewpoint"))
        assertNull(type("leisure" to "nature_reserve", "name" to "Kozí vrch"))
        val church = PoiType.signsOf(tags("amenity" to "place_of_worship", "religion" to "jewish")).first().second
        assertEquals("place_of_worship/jewish", church.icon)
        assertEquals("place_of_worship/unknown", PoiType.signsOf(tags("amenity" to "place_of_worship")).first().second.icon)
    }

    /** What geocaching.com has an icon for is on, the extras are off. */
    @Test
    fun defaultFollowsTheGeocachingMap() {
        val extras = PoiType.entries.toSet() - PoiType.DEFAULT
        assertEquals(
            setOf(
                PoiType.ATM, PoiType.PHONE, PoiType.RECYCLING, PoiType.OTHER, PoiType.MEMORIAL, PoiType.TOWER, PoiType.PITCH,
                PoiType.FOUNTAIN, PoiType.BENCH, PoiType.SHELTER, PoiType.PARKING, PoiType.GATE, PoiType.CROSSING,
            ),
            extras,
        )
        assertTrue(PoiSection.entries.all { it.types.isNotEmpty() })
    }

    /** One object with several tags: the most telling type of those that are switched on. */
    @Test
    fun mapIsMarkedByWhatIsShown() {
        val castle = PointOfInterest(0, tags("tourism" to "museum", "historic" to "memorial", "name" to "Zámek"), LatLong(50.0, 14.0))
        val bench = PointOfInterest(0, tags("amenity" to "bench", "name" to "U dubu"), LatLong(50.0, 14.0))
        val street = PointOfInterest(0, tags("place" to "suburb", "name" to "Klíše"), LatLong(50.0, 14.0))
        val store = QuietMapStore(object : MapDataStore() {
            override fun readMapData(tile: Tile) = MapReadResult().apply { pointOfInterests = listOf(castle, bench, street); ways = emptyList() }
            override fun readPoiData(tile: Tile) = null
            override fun boundingBox() = null
            override fun close() = Unit
            override fun getDataTimestamp(tile: Tile) = 0L
            override fun startPosition() = null
            override fun startZoomLevel() = null
            override fun supportsTile(tile: Tile) = true
        })
        fun read() = store.readMapData(Tile(0, 0, 1, 256))!!.pointOfInterests.map { poi -> poi.tags.associate { it.key to it.value } }
        var (first, second, third) = read()
        assertEquals("museum0", first[PoiType.SIGN])
        assertEquals("Zámek", first[PoiType.NAME])
        assertNull(first["name"])
        assertNull(second[PoiType.SIGN]) // benches are off, and their names with them
        assertNull(second["name"])
        assertEquals("Klíše", third["name"])
        assertEquals("museum", kindsOf(tags(*first.toList().toTypedArray()))?.first())
        store.shown = setOf(PoiType.BENCH, PoiType.MEMORIAL)
        read().let { first = it[0]; second = it[1] }
        assertEquals("memorial1", first[PoiType.SIGN])
        assertEquals("U dubu", second[PoiType.NAME])
    }

    /** `v="~"` means "without this tag": the night map used to name streams instead of streets. */
    @Test
    fun nightMapNamesStreets() {
        val names = elements(File("src/main/assets/themes/night_theme.xml").readText(), "pathText")
        assertTrue(names.any { it.isUnder("highway", "*") })
    }

    /** Icons used to vanish next to slanting street names. */
    @Test
    fun streetNamesLeaveRoomForIconsAndPlaceNamesGoFirst() {
        for (name in themes) {
            val result = MapDetail.apply(builtIn(name), houseNumbers = true, pois = pois)
            fun priority(e: Element) = e.getAttribute("priority").ifEmpty { "0" }.toInt()
            val stop = elements(result, "symbol").first { it.isUnder(PoiType.SIGN, "bus1") }
            val village = elements(result, "caption").first { it.isUnder("place", "village") }
            assertTrue(priority(village) > priority(stop))
            val streets = elements(result, "pathText").filter { it.isUnder("highway", "residential") && it.getAttribute("k") == "name" }
            assertTrue(streets.isNotEmpty() && streets.all { it.getAttribute("display") == "always" })
            // Without icons the names keep apart from each other as the style has it.
            val plain = MapDetail.apply(builtIn(name), houseNumbers = true, pois = null)
            fun always(xml: String) = elements(xml, "pathText").count { it.getAttribute("display") == "always" }
            assertEquals(always(builtIn(name)), always(plain))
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
        for (sign in PoiType.entries.flatMap { it.signs.asList() }) for ((key, values) in sign.tags) for (value in values) {
            val name = if (value == "*") key else value // `shop=electronics` is a shop
            assertTrue(name, languages.all { name in it })
        }
    }

    @Test
    fun kindComesFromTheMostTellingTag() {
        fun marked(key: String, vararg tags: Pair<String, String>) = tags(*tags, PoiType.KEY to key)
        assertEquals("bus_stop", kindsOf(marked("highway", "name" to "Klíše", "highway" to "bus_stop"))?.first())
        assertEquals(listOf("yes", "building"), kindsOf(marked("building", "building" to "yes")))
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
            val underpass = palette.getValue("underpass")
            assertTrue(elements(theme, "line").any { it.isUnder("tunnel", "yes") && it.isUnder("highway", "footway") && it.getAttribute("stroke") == underpass })
            assertTrue(palette.getValue("suburb") in theme && palette.getValue("town") in theme)
            val trails = TrailOverlay.trails(TrailOverlay.contours(theme, night = false, look.dark, look.contours), night = false, look.dark)
            assertEquals(look == MapLook.CACHING, "#cc00663a" in trails)
            assertEquals(look == MapLook.CACHING_DARK, "#cc4fa878" in trails)
            assertTrue(trails.indexOf("contour_ext") in trails.indexOf("k=\"building\"")..trails.indexOf("<!-- highway casings -->"))
            assertTrue(trails.indexOf("osmc_color") > trails.indexOf("<!-- highway cores -->"))
            assertTrue(elements(MapDetail.apply(trails, houseNumbers = false, pois = pois), "symbol").any { it.isUnder(PoiType.SIGN, "bus1") })
        }
    }

    /** On dark land: no dark letters, light outlines or original icons left over. */
    @Test
    fun darkLooksAreLightOnDark() {
        val looks = MapLook.entries.filter { it.dark }
        assertEquals(listOf(MapLook.DARK, MapLook.CACHING_DARK), looks)
        for (look in looks) {
            val icons = look.icons!!
            val ways = File("src/main/assets/${look.ways}").readText()
            val theme = MapDetail.apply(OutdoorTheme.build(ways, builtIn("default"), look.palette!!, icons), true, icons.use(pois))
            fun light(color: String) = color.takeLast(6).chunked(2).map { it.toInt(16) }.let { it.max() + it.min() > 255 }
            for (text in elements(theme, "caption") + elements(theme, "pathText")) {
                assertTrue("$look ${text.getAttribute("fill")}", light(text.getAttribute("fill")))
                assertFalse("$look ${text.getAttribute("stroke")}", light(text.getAttribute("stroke")))
            }
            val sources = elements(theme, "symbol").map { it.getAttribute("src") }.toSet()
            assertTrue(sources.size > 80)
            for (icon in sources) {
                val svg = IconStyle.provider.createInputStream("/assets/", icon)!!.bufferedReader().use { it.readText() }
                assertTrue(icon, elements(svg, "svg").single().hasAttribute("fill"))
                assertFalse(icon, "#734a08" in svg.lowercase())
            }
        }
        assertNull(IconStyle.provider.createInputStream("/assets/", "jar:symbols/bench.svg"))
    }

    /** Icons and their names in greys only, as in the Geocaching app; the light insides stay. */
    @Test
    fun cachingLookHasGreyIcons() {
        val ways = File("src/main/assets/${OutdoorTheme.CACHING_WAYS}").readText()
        val theme = MapDetail.apply(OutdoorTheme.build(ways, builtIn("default"), OutdoorTheme.CACHING, IconStyle.GREY), true, IconStyle.GREY.use(pois))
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
