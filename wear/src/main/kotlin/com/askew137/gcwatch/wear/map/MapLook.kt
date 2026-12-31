package com.askew137.gcwatch.wear.map

import androidx.annotation.StringRes
import com.askew137.gcwatch.wear.R
import java.util.regex.Pattern

/**
 * Looks of the day map in the order of the menu, which adds the night map (`ThemeMode.NIGHT_RED`, shared
 * with the phone) as the last choice; that one has its own theme and ignores them. [tint] recolours the style
 * before it is drawn, so it costs nothing per frame; icons and area patterns are images and keep theirs.
 */
enum class MapLook(
    @StringRes val labelRes: Int,
    val tint: ((Int) -> Int)? = null,
    /** Colours of [OutdoorTheme]; null = one of the library's styles. */
    val palette: Map<String, String>? = null,
    /** The file with areas and roads for [palette]. */
    val ways: String = OutdoorTheme.WAYS,
    val icons: IconStyle? = null,
    /** Colour of contour lines; null = brown. */
    val contours: Int? = null,
) {
    /** The library's OSMARENDER style as it is. */
    CLASSIC(R.string.map_look_classic),
    /** The library's other built-in style (DEFAULT). */
    LIGHT(R.string.map_look_light),
    HIKING(R.string.map_look_hiking, palette = OutdoorTheme.HIKING),
    /** After the "Trails" map of geocaching.com. */
    CACHING(
        R.string.map_look_caching, palette = OutdoorTheme.CACHING, ways = OutdoorTheme.CACHING_WAYS,
        icons = IconStyle.GREY, contours = 0x00663A,
    ),
    /** Nearly grey, so that trail marks, contours and the route stand out. */
    MUTED(R.string.map_look_muted, MapTint::muted),
    /** Warm, like a printed hiking map. */
    PAPER(R.string.map_look_paper, MapTint::warm),
    /** For dusk, and easy on the battery of an OLED screen: unlike the night map it has colours, icons and names. */
    DARK(R.string.map_look_dark, palette = OutdoorTheme.DARK, icons = IconStyle.DARK),
    /** The Geocaching look at dusk: the same chains, underpasses and one-colour icons on dark land. */
    CACHING_DARK(
        R.string.map_look_caching_dark, palette = OutdoorTheme.CACHING_DARK, ways = OutdoorTheme.CACHING_WAYS,
        icons = IconStyle.PALE, contours = 0x4FA878,
    );

    /** Light texts, icons and trail marks on dark land. */
    val dark get() = icons?.dark == true
}

object MapTint {

    /** `#rrggbb` or `#aarrggbb` as an attribute value; the alpha is kept. */
    private val COLOR = Pattern.compile("\"#([0-9a-fA-F]{2})?([0-9a-fA-F]{6})\"")

    fun recolor(theme: String, tint: (Int) -> Int): String = theme.replaceEach(COLOR) { match ->
        val rgb = tint(match.group(2)!!.toInt(16)) and 0xFFFFFF
        "\"#${match.group(1).orEmpty()}${rgb.toString(16).padStart(6, '0')}\""
    }

    fun warm(rgb: Int): Int = map(rgb) { r, g, b -> Triple(r.toDouble(), g * 0.94, b * 0.80) }

    /** Light for dark and the other way round; the hue stays, so water is still blue. */
    fun inverted(rgb: Int): Int = map(rgb) { r, g, b ->
        val shift = 255.0 - maxOf(r, g, b) - minOf(r, g, b)
        Triple(r + shift, g + shift, b + shift)
    }

    /** Every colour turns into [color], but the light ones (outlines, insides) into [light]. */
    fun twoTone(rgb: Int, color: Int, light: Int = rgb): Int {
        val luminance = 0.299 * (rgb shr 16 and 0xFF) + 0.587 * (rgb shr 8 and 0xFF) + 0.114 * (rgb and 0xFF)
        return if (luminance > 200) light else color
    }

    fun muted(rgb: Int): Int = map(rgb) { r, g, b ->
        val grey = 0.299 * r + 0.587 * g + 0.114 * b
        fun soften(c: Int) = (grey + (c - grey) * 0.25).let { it + (255 - it) * 0.12 }
        Triple(soften(r), soften(g), soften(b))
    }

    private fun map(rgb: Int, f: (Int, Int, Int) -> Triple<Double, Double, Double>): Int {
        val (r, g, b) = f(rgb shr 16 and 0xFF, rgb shr 8 and 0xFF, rgb and 0xFF)
        fun clamp(c: Double) = c.toInt().coerceIn(0, 255)
        return (clamp(r) shl 16) or (clamp(g) shl 8) or clamp(b)
    }
}
