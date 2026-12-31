package com.askew137.gcwatch.wear.map

import org.mapsforge.map.rendertheme.XmlRenderTheme
import org.mapsforge.map.rendertheme.XmlThemeResourceProvider

/**
 * Adds contour lines and marked trails to a render theme. The data comes from maps that carry it
 * (OpenAndroMaps: `contour_ext`, `osmc_color`); with other maps the extra rules match nothing.
 * Each is off unless the wearer switches it on, so the plain look and its drawing cost stay as they were.
 */
object TrailOverlay {

    /**
     * Comments that stand just before the road layers, and just after the road cores, in the built-in
     * OSMARENDER and DEFAULT styles. Each occurs once, between top level rules.
     */
    private val BELOW_ROADS = listOf("<!-- turning circles -->", "<!-- turning circle casing -->")
    private val ABOVE_ROADS = listOf("<!-- man_made features -->", "<!-- highway captions etc. -->")

    private const val END = "</rendertheme>"

    fun contours(theme: String, night: Boolean, dark: Boolean = false, color: Int? = null): String = when {
        night -> theme.insertBefore(listOf(END), NIGHT_CONTOURS)
        color != null -> theme.insertBefore(BELOW_ROADS, MapTint.recolor(DAY_CONTOURS) { color })
        else -> theme.insertBefore(BELOW_ROADS, DAY_CONTOURS.colored(dark))
    }

    fun trails(theme: String, night: Boolean, dark: Boolean = false): String =
        if (night) theme.insertBefore(listOf(END), NIGHT_TRAILS) else theme.insertBefore(ABOVE_ROADS, DAY_TRAILS.colored(dark))

    private fun String.colored(dark: Boolean) = if (dark) MapTint.recolor(this, MapTint::inverted) else this

    /** A theme of another library version may lack the anchors; then the end of the theme has to do. */
    private fun String.insertBefore(anchors: List<String>, rules: String): String {
        val at = anchors.map { indexOf(it) }.firstOrNull { it >= 0 } ?: lastIndexOf(END)
        return substring(0, at) + rules + substring(at)
    }

    private val DAY_CONTOURS = """
    <rule e="way" k="contour_ext" v="elevation_minor" zoom-min="15">
        <line stroke="#66a0703c" stroke-width="0.25" />
    </rule>
    <rule e="way" k="contour_ext" v="elevation_medium" zoom-min="14">
        <line stroke="#99a0703c" stroke-width="0.35" />
    </rule>
    <rule e="way" k="contour_ext" v="elevation_major" zoom-min="12">
        <line stroke="#cc8a5a28" stroke-width="0.6" />
    </rule>
    """

    /** Each colour has its own side offset, so trails sharing a path stay visible. */
    private val DAY_TRAILS = """
    <rule e="way" k="osmc_color" v="*" zoom-min="12">
        <rule e="way" k="osmc_color" v="wmco_red">
            <line stroke="#c0e00000" stroke-width="0.6" dy="0.9" />
        </rule>
        <rule e="way" k="osmc_color" v="wmco_blue">
            <line stroke="#c00048e0" stroke-width="0.6" dy="-0.9" />
        </rule>
        <rule e="way" k="osmc_color" v="wmco_green">
            <line stroke="#c0008a20" stroke-width="0.6" dy="1.6" />
        </rule>
        <rule e="way" k="osmc_color" v="wmco_yellow">
            <line stroke="#e0e8b000" stroke-width="0.6" dy="-1.6" />
        </rule>
    </rule>
    """

    private val NIGHT_CONTOURS = """
    <rule e="way" k="contour_ext" v="elevation_medium" zoom-min="14">
        <line stroke="#2a0000" stroke-width="0.35" />
    </rule>
    <rule e="way" k="contour_ext" v="elevation_major" zoom-min="12">
        <line stroke="#450000" stroke-width="0.6" />
    </rule>
    """

    /** Night mode keeps to red (dark adaptation), so the colours of the marks are not told apart. */
    private val NIGHT_TRAILS = """
    <rule e="way" k="osmc_color" v="wmco_red|wmco_blue|wmco_green|wmco_yellow" zoom-min="12">
        <line stroke="#990000" stroke-width="0.7" stroke-dasharray="5,4" dy="1.4" />
    </rule>
    """
}

/** [base] with its XML passed through [transform]; symbols stay those of [base] unless [icons] has them. */
class OverlayRenderTheme(
    private val base: XmlRenderTheme,
    private val icons: XmlThemeResourceProvider? = null,
    private val transform: (String) -> String,
) : XmlRenderTheme by base {
    override fun getResourceProvider(): XmlThemeResourceProvider? = icons ?: base.resourceProvider

    override fun getRenderThemeAsStream() =
        transform(base.renderThemeAsStream.bufferedReader().use { it.readText() }).byteInputStream()
}
