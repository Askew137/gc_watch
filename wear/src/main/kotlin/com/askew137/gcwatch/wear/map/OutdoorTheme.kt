package com.askew137.gcwatch.wear.map

import java.io.FileNotFoundException
import java.util.regex.Pattern
import org.mapsforge.map.rendertheme.XmlThemeResourceProvider

/**
 * The looks in our own colours: areas and roads of our file ([WAYS] in the colours of a palette, or
 * [CACHING_WAYS]), plus places and points of interest of the library's DEFAULT style.
 */
object OutdoorTheme {
    const val WAYS = "themes/outdoor_ways.xml"
    const val CACHING_WAYS = "themes/caching_ways.xml"

    /** In the DEFAULT style all that follows are places and points of interest. */
    private const val POIS = "<!-- POI -->"

    private val NAME = Pattern.compile("\"@([a-z]+)\"")

    fun build(ways: String, defaultTheme: String, palette: Map<String, String>, icons: IconStyle? = null): String {
        val suburb = "fill=\"@suburb\" font-size=\"12\" font-style=\"bold\"" +
            if (icons == IconStyle.GREY) " text-transform=\"uppercase\"" else ""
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

    /** The Geocaching look has colours in its own file, only names of places are filled in. */
    val CACHING = mapOf("town" to "#333333", "suburb" to "#663333")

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
enum class IconStyle(private val prefix: String, val icon: (Int) -> Int, val text: (Int) -> Int) {
    /** Light and dark swapped, for a dark map: brown turns sand, the white outline black. */
    DARK("dark:", MapTint::inverted, MapTint::inverted),
    /** Dark grey with the white outline, like in the Geocaching app. */
    GREY("grey:", { MapTint.unlessLight(it, 0x444444) }, { MapTint.unlessLight(it, 0x666666) });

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
