package com.askew137.gcwatch.wear.map

import java.util.regex.Pattern

/**
 * The looks drawn after well-known maps: our own areas and roads (`themes/outdoor_ways.xml`) in the
 * colours of a palette, plus places and points of interest of the library's DEFAULT style.
 */
object OutdoorTheme {
    const val WAYS_ASSET = "themes/outdoor_ways.xml"

    /** In the DEFAULT style all that follows are places and points of interest. */
    private const val POIS = "<!-- POI -->"

    private val NAME = Pattern.compile("\"@([a-z]+)\"")

    fun build(ways: String, defaultTheme: String, palette: Map<String, String>): String {
        val places = defaultTheme.substring(defaultTheme.indexOf(POIS))
            .replace(SUBURB, "fill=\"@suburb\" font-size=\"12\" font-style=\"bold\"")
            .replace("fill=\"#333380\"", "fill=\"@town\"")
        return (ways + places).replaceEach(NAME) { "\"${palette.getValue(it.group(1)!!)}\"" }
    }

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
}
