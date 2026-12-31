package com.askew137.gcwatch.wear.map

import java.io.FileNotFoundException
import java.util.regex.Pattern
import org.mapsforge.map.rendertheme.XmlThemeResourceProvider

/**
 * The looks in our own colours: areas and roads of our file ([WAYS] or [CACHING_WAYS]) in the colours of
 * a palette, plus names of places from the library's DEFAULT style.
 */
object OutdoorTheme {
    const val WAYS = "themes/outdoor_ways.xml"
    const val CACHING_WAYS = "themes/caching_ways.xml"

    /** In the DEFAULT style all that follows are places and points of interest. */
    private const val POIS = "<!-- POI -->"

    /** Only [CACHING_WAYS] has it; that map writes names of suburbs in capitals. */
    private const val CHAINS = "\"@link\""

    private val NAME = Pattern.compile("\"@([a-z]+)\"")

    fun build(ways: String, defaultTheme: String, palette: Map<String, String>, icons: IconStyle? = null): String {
        val suburb = "fill=\"@suburb\" font-size=\"12\" font-style=\"bold\"" +
            if (ways.contains(CHAINS)) " text-transform=\"uppercase\"" else ""
        var places = defaultTheme.substring(defaultTheme.indexOf(POIS))
            .replace(SUBURB, suburb)
            .replace("fill=\"#333380\"", "fill=\"@town\"")
        if (icons != null) places = icons.use(places)
        val colors = ON_LIGHT_LAND + palette
        return (ways + places).replaceEach(NAME) { "\"${colors.getValue(it.group(1)!!)}\"" }
    }

    /** Colours the light palettes have in common. */
    private val ON_LIGHT_LAND = mapOf(
        "road" to "#ffffff", "dash" to "#ffffff", "lift" to "#404040",
        "street" to "#303030", "roadnumber" to "#404040", "halo" to "#ffffff",
    )

    private val SUBURB = Regex("fill=\"#5555AA\"\\s+font-family=\"serif\"\\s+font-size=\"14\"\\s+font-style=\"bold_italic\"")

    /** Like the hiking map of Mapy.com: pale green forests on cream land, grey-brown paths. */
    val HIKING = mapOf(
        "land" to "#f0efe4", "built" to "#e9e4d8", "industry" to "#e4e0dc", "grass" to "#e2ecc9",
        "forest" to "#cde3b1", "park" to "#d3e8b8", "rock" to "#e3e1da", "reserve" to "#7bb661",
        "water" to "#a5cdee", "shore" to "#6fa8dc", "building" to "#d2c6b8", "wall" to "#a4958a",
        "casing" to "#a39c92", "majorcasing" to "#b98a3c", "tertiary" to "#fff3a8",
        "secondary" to "#ffe680", "primary" to "#ffcf5c", "motorway" to "#f9a13a",
        "path" to "#7d6a58", "underpass" to "#7d6a58", "rail" to "#4a4a4a", "border" to "#b07ab0",
        "town" to "#1a1a1a", "suburb" to "#404040", "watertext" to "#2f6fb5", "areatext" to "#3f7a2c",
    )

    /** Colours of the "Trails" map of geocaching.com. */
    val CACHING = mapOf(
        "land" to "#e4e4e4", "built" to "#e6e5e3", "industry" to "#e7dede", "graves" to "#dae2d4",
        "hospital" to "#e5d7d7", "school" to "#eeede7", "forest" to "#b3de9c", "park" to "#b3de9c",
        "grass" to "#b3de9c", "wetland" to "#d2dfe2", "sand" to "#ebe8ce", "ice" to "#f0f0f0",
        "reserve" to "#d6eacd", "reserveedge" to "#b1df9b", "water" to "#91cbf2", "stream" to "#a0c8f0",
        "wall" to "#c9c5c5", "building" to "#dbdbdb", "casing" to "#cfcdca", "square" to "#e4e3e3",
        "platform" to "#dfdfdf", "minor" to "#ffffff", "road" to "#ffffff", "majorcasing" to "#d1d1d1",
        "motorwaycasing" to "#ffffff", "motorway" to "#edba78", "tunnel" to "#fff4c6", "motorwaytunnel" to "#f2d8b5",
        "path" to "#ccaa00", "link" to "#ffffff", "underpass" to "#ccbbaa", "bridge" to "#f8f4f0",
        "rail" to "#bbbbbb", "ferry" to "#6fa8d8", "lift" to "#808080", "border" to "#a0808080",
        "street" to "#776655", "halo" to "#ffffff", "watertext" to "#3d76c5", "areatext" to "#666666",
        "town" to "#333333", "suburb" to "#663333",
    )

    /** The same map on dark land; links of the chains are dark, white ones would glare. */
    val CACHING_DARK = mapOf(
        "land" to "#1d1f21", "built" to "#212325", "industry" to "#262325", "graves" to "#212a23",
        "hospital" to "#2c2326", "school" to "#282721", "forest" to "#1f3a20", "park" to "#25442a",
        "grass" to "#22361f", "wetland" to "#1c2c30", "sand" to "#34311f", "ice" to "#3a3f44",
        "reserve" to "#1f2e1e", "reserveedge" to "#3f6b33", "water" to "#17415f", "stream" to "#2f6d94",
        "wall" to "#44484c", "building" to "#303336", "casing" to "#0f1112", "square" to "#2a2c2f",
        "platform" to "#33363a", "minor" to "#5c6167", "road" to "#7b8087", "majorcasing" to "#0f1112",
        "motorwaycasing" to "#0f1112", "motorway" to "#c08a3e", "tunnel" to "#4d4a3c", "motorwaytunnel" to "#5e4a30",
        "path" to "#d9b70f", "link" to "#1d1f21", "underpass" to "#b5a48e", "bridge" to "#0f1112",
        "rail" to "#6f7378", "ferry" to "#4f86b3", "lift" to "#9a9a9a", "border" to "#a0909090",
        "street" to "#e0d6c8", "halo" to "#0f1112", "watertext" to "#8fc3f0", "areatext" to "#b5b8bb",
        "town" to "#ffffff", "suburb" to "#e0b8b8",
    )

    /** Dark land with lighter roads. */
    val DARK = mapOf(
        "land" to "#191c20", "built" to "#202429", "industry" to "#262a30", "grass" to "#1d2a20",
        "forest" to "#1a3222", "park" to "#1f3826", "rock" to "#2b2a27", "reserve" to "#3f7a4a",
        "water" to "#143654", "shore" to "#2f6a9c", "building" to "#343a42", "wall" to "#4b535d",
        "casing" to "#0c0e10", "majorcasing" to "#0c0e10", "tertiary" to "#8a8058",
        "secondary" to "#a28d4a", "primary" to "#ba9640", "motorway" to "#c8772f",
        "path" to "#b89e7e", "underpass" to "#b89e7e", "rail" to "#8b939c", "border" to "#8f6f9e",
        "town" to "#ffffff", "suburb" to "#d4d8dc", "watertext" to "#8fc3f0", "areatext" to "#9fd08c",
        "road" to "#646d78", "dash" to "#191c20", "lift" to "#b8bec5",
        "street" to "#f0f2f4", "roadnumber" to "#ffffff", "halo" to "#0c0e10",
    )
}

/**
 * The library's icons and the names next to them in other colours, changed in the SVG files as they are
 * loaded. The icons get names of their own, as the library keeps drawn icons by name.
 */
enum class IconStyle(private val prefix: String, val dark: Boolean, val icon: (Int) -> Int, val text: (Int) -> Int) {
    /** Light and dark swapped, for a dark map: brown turns sand, the white outline black. */
    DARK("dark:", true, MapTint::inverted, MapTint::inverted),
    /** Dark grey with the white outline, like in the Geocaching app. */
    GREY("grey:", false, { MapTint.twoTone(it, 0x444444) }, { MapTint.twoTone(it, 0x666666) }),
    /** The opposite of [GREY], for a dark map. */
    PALE("pale:", true, { MapTint.twoTone(it, 0xD6D9DC, light = 0x17191B) }, { MapTint.twoTone(it, 0xC8CBCE, light = 0x0F1112) });

    fun use(places: String): String = MapTint.recolor(places, text).replace("src=\"jar:", "src=\"$prefix")

    internal fun recolor(svg: String): String {
        val colored = svg.replaceEach(COLOR) { match ->
            val hex = match.group(1)!!.let { if (it.length == 3) it.map { c -> "$c$c" }.joinToString("") else it }
            "\"${hex(icon(hex.toInt(16)))}\""
        }
        // Shapes without a colour are black; they take the one of the root element.
        val root = colored.indexOf("<svg")
        val hasFill = " fill=" in colored.substring(root, colored.indexOf('>', root))
        return if (hasFill) colored else colored.replaceRange(root, root + 4, "<svg fill=\"${hex(icon(0))}\"")
    }

    companion object {
        private val COLOR = Pattern.compile("\"#([0-9a-fA-F]{6}|[0-9a-fA-F]{3})\"")

        private fun hex(rgb: Int) = "#" + rgb.toString(16).padStart(6, '0')

        /** Null for other resources: the library then looks for them by itself. */
        val provider = XmlThemeResourceProvider { folder, source ->
            val style = entries.firstOrNull { source.startsWith(it.prefix) } ?: return@XmlThemeResourceProvider null
            val path = source.removePrefix(style.prefix)
            val loader = XmlThemeResourceProvider::class.java
            val svg = loader.getResourceAsStream("$folder$path") ?: loader.getResourceAsStream("/assets/$path")
                ?: throw FileNotFoundException(source)
            style.recolor(svg.bufferedReader().use { it.readText() }).byteInputStream()
        }
    }
}
