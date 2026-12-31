package com.askew137.gcwatch.wear.map

import java.io.FileNotFoundException
import java.util.regex.Pattern
import org.mapsforge.map.rendertheme.XmlThemeResourceProvider

/**
 * The looks in our own colours: areas and roads of `themes/outdoor_ways.xml` in the colours of a palette,
 * plus places and points of interest of the library's DEFAULT style.
 */
object OutdoorTheme {
    const val WAYS_ASSET = "themes/outdoor_ways.xml"

    /** In the DEFAULT style all that follows are places and points of interest. */
    private const val POIS = "<!-- POI -->"

    private val NAME = Pattern.compile("\"@([a-z]+)\"")

    fun build(ways: String, defaultTheme: String, palette: Map<String, String>, dark: Boolean = false): String {
        var places = defaultTheme.substring(defaultTheme.indexOf(POIS))
            .replace(SUBURB, "fill=\"@suburb\" font-size=\"12\" font-style=\"bold\"")
            .replace("fill=\"#333380\"", "fill=\"@town\"")
        if (dark) places = DarkIcons.use(MapTint.recolor(places, MapTint::inverted))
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
        "path" to "#7d6a58", "rail" to "#4a4a4a", "border" to "#b07ab0",
        "town" to "#1a1a1a", "suburb" to "#404040", "watertext" to "#2f6fb5", "areatext" to "#3f7a2c",
    )

    /** Like the map of the Geocaching app: beige land, muted green, all bigger roads yellow. */
    val CACHING = mapOf(
        "land" to "#efe9e1", "built" to "#ebe3d9", "industry" to "#e6ddd6", "grass" to "#e0e4cd",
        "forest" to "#c6d7b2", "park" to "#cfddbc", "rock" to "#e6e0d4", "reserve" to "#afd298",
        "water" to "#b4d3f3", "shore" to "#8fbdea", "building" to "#dccfc2", "wall" to "#c2b1a2",
        "casing" to "#cdbfae", "majorcasing" to "#eeb25e", "tertiary" to "#fff4c6",
        "secondary" to "#ffeeaa", "primary" to "#ffe08a", "motorway" to "#ffcc88",
        "path" to "#9a7f68", "rail" to "#8c8c8c", "border" to "#8f86a0",
        "town" to "#1f1f1f", "suburb" to "#5d0000", "watertext" to "#4a7fc0", "areatext" to "#5b7d45",
    )

    /** Dark land with lighter roads. */
    val DARK = mapOf(
        "land" to "#191c20", "built" to "#202429", "industry" to "#262a30", "grass" to "#1d2a20",
        "forest" to "#1a3222", "park" to "#1f3826", "rock" to "#2b2a27", "reserve" to "#3f7a4a",
        "water" to "#143654", "shore" to "#2f6a9c", "building" to "#343a42", "wall" to "#4b535d",
        "casing" to "#0c0e10", "majorcasing" to "#0c0e10", "tertiary" to "#8a8058",
        "secondary" to "#a28d4a", "primary" to "#ba9640", "motorway" to "#c8772f",
        "path" to "#b89e7e", "rail" to "#8b939c", "border" to "#8f6f9e",
        "town" to "#ffffff", "suburb" to "#d4d8dc", "watertext" to "#8fc3f0", "areatext" to "#9fd08c",
        "road" to "#646d78", "dash" to "#191c20", "lift" to "#b8bec5",
        "street" to "#f0f2f4", "roadnumber" to "#ffffff", "halo" to "#0c0e10",
    )
}

/**
 * The library's icons with light and dark swapped, for a dark map: brown turns sand, the white outline
 * black. They get names of their own, as the library keeps drawn icons by name.
 */
object DarkIcons {
    private const val ORIGINAL = "src=\"jar:"
    private const val PREFIX = "dark:"

    private val COLOR = Pattern.compile("\"#([0-9a-fA-F]{6}|[0-9a-fA-F]{3})\"")

    fun use(theme: String): String = theme.replace(ORIGINAL, "src=\"$PREFIX")

    /** Null for other resources: the library then looks for them by itself. */
    val provider = XmlThemeResourceProvider { folder, source ->
        if (!source.startsWith(PREFIX)) return@XmlThemeResourceProvider null
        val path = source.removePrefix(PREFIX)
        val loader = XmlThemeResourceProvider::class.java
        val svg = loader.getResourceAsStream("$folder$path") ?: loader.getResourceAsStream("/assets/$path")
            ?: throw FileNotFoundException(source)
        recolor(svg.bufferedReader().use { it.readText() }).byteInputStream()
    }

    internal fun recolor(svg: String): String {
        val swapped = svg.replaceEach(COLOR) { match ->
            val hex = match.group(1)!!.let { if (it.length == 3) it.map { c -> "$c$c" }.joinToString("") else it }
            "\"#${MapTint.inverted(hex.toInt(16)).toString(16).padStart(6, '0')}\""
        }
        // Shapes without a colour are black; they take the one of the root element.
        val root = swapped.indexOf("<svg")
        val hasFill = " fill=" in swapped.substring(root, swapped.indexOf('>', root))
        return if (hasFill) swapped else swapped.replaceRange(root, root + 4, "<svg fill=\"#ffffff\"")
    }
}
