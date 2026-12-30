package com.askew137.gcwatch.mobile.geo

import java.net.URI
import java.net.URLDecoder

/**
 * A position found in shared text or in a map link.
 * @param approximate only the middle of the shared map view, not necessarily the point itself.
 */
internal data class SharedPosition(val lat: Double, val lon: Double, val approximate: Boolean = false)

/**
 * Reads coordinates from what Google Maps, Mapy.com (mapy.cz) and similar apps put into "Share".
 * Pure text handling, no network (see [ShortLinkResolver] for short links).
 */
internal object SharedLocationParser {

    private const val NUM = """-?\d{1,3}(?:\.\d+)?"""

    private val urlRegex = Regex("""https?://[^\s<>"]+""")

    // "N 50° 05.250 E 014° 25.278" (geocaching), with or without the degree sign
    private val degMinPrefix = Regex("""\b([NS])\s*(\d{1,2})(?:\s*°\s*|\s+)(\d{1,2}\.\d+)\s*['′’]?\s*[,;]?\s*([EW])\s*(\d{1,3})(?:\s*°\s*|\s+)(\d{1,2}\.\d+)""")
    // 50°05'15.0"N 14°25'16.7"E
    private val dmsSuffix = Regex("""(\d{1,2})\s*°\s*(\d{1,2})\s*['′’]\s*(\d{1,2}(?:\.\d+)?)\s*(?:"|″|”|'')\s*([NS])\s*[,;]?\s*(\d{1,3})\s*°\s*(\d{1,2})\s*['′’]\s*(\d{1,2}(?:\.\d+)?)\s*(?:"|″|”|'')\s*([EW])""")
    // 50.0875N, 14.4213E and N 50.0875, E 14.4213
    private val decimalSuffix = Regex("""(\d{1,2}\.\d{3,})\s*°?\s*([NS])\s*[,;]?\s*(\d{1,3}\.\d{3,})\s*°?\s*([EW])\b""")
    private val decimalPrefix = Regex("""\b([NS])\s*(\d{1,2}\.\d{3,})\s*°?\s*[,;]?\s*([EW])\s*(\d{1,3}\.\d{3,})""")
    // 50.08750, 14.42130 (at least three decimals, so house numbers are not coordinates)
    private val decimalPair = Regex("""(?<![\d.])(-?\d{1,2}\.\d{3,})\s*[,;]\s*(-?\d{1,3}\.\d{3,})(?![\d.])""")

    private val googleData = Regex("""!3d($NUM)!4d($NUM)""")
    private val googleAt = Regex("""@(-?\d{1,2}\.\d+),(-?\d{1,3}\.\d+)""")
    private val featureId = Regex("""0x[0-9a-f]{1,16}:0x([0-9a-f]{1,16})""")
    private val pair = Regex("""^\s*(?:loc:)?\s*($NUM)\s*,[\s+]*($NUM)""")

    fun urls(text: String): List<String> = urlRegex.findAll(text).map { it.value.trimEnd('.', ',', ')', ']') }.toList()

    /** Coordinates written out in the text itself (links are ignored here). */
    fun fromText(text: String): SharedPosition? {
        val s = urlRegex.replace(text, " ")
        degMinPrefix.find(s)?.destructured?.let { (ns, d1, m1, ew, d2, m2) ->
            return position(signed(ns, d1.toDouble() + m1.toDouble() / 60), signed(ew, d2.toDouble() + m2.toDouble() / 60))
        }
        dmsSuffix.find(s)?.groupValues?.let { g ->
            return position(
                signed(g[4], g[1].toDouble() + g[2].toDouble() / 60 + g[3].toDouble() / 3600),
                signed(g[8], g[5].toDouble() + g[6].toDouble() / 60 + g[7].toDouble() / 3600),
            )
        }
        decimalSuffix.find(s)?.destructured?.let { (lat, ns, lon, ew) -> return position(signed(ns, lat.toDouble()), signed(ew, lon.toDouble())) }
        decimalPrefix.find(s)?.destructured?.let { (ns, lat, ew, lon) -> return position(signed(ns, lat.toDouble()), signed(ew, lon.toDouble())) }
        decimalPair.find(s)?.destructured?.let { (lat, lon) -> return position(lat.toDouble(), lon.toDouble()) }
        return null
    }

    /** Coordinates carried by a map link; an exact point wins over the middle of the view. */
    fun fromUrl(url: String): SharedPosition? {
        val uri = parseUri(url) ?: return null
        val host = uri.host?.lowercase() ?: return null
        val path = decode(uri.rawPath.orEmpty())
        val query = query(uri)
        return if (isMapy(host)) fromMapy(path, query) else if (isGoogle(host)) fromGoogle(decode(url), path, query) else null
    }

    private fun fromMapy(path: String, query: Map<String, String>): SharedPosition? {
        // A plain point: id is "lon,lat".
        if (query["source"] == "coor") pairIn(query["id"])?.let { (lon, lat) -> return position(lat, lon) }
        query["q"]?.let { q -> fromText(q)?.let { return it } }
        // The documented mapy.com/fnc/v1/showmap?center=lon,lat
        if (path.contains("/fnc/")) pairIn(query["center"])?.let { (lon, lat) -> return position(lat, lon) }
        // Everything else (places, firms): only where the map was centred.
        val x = query["x"]?.toDoubleOrNull()
        val y = query["y"]?.toDoubleOrNull()
        return if (x != null && y != null) position(y, x, approximate = true) else null
    }

    private fun fromGoogle(decodedUrl: String, path: String, query: Map<String, String>): SharedPosition? {
        // !3d!4d is the place itself; in a route link it would be one of several points.
        if (!path.contains("/dir/")) {
            googleData.findAll(decodedUrl).lastOrNull()?.destructured?.let { (lat, lon) -> return position(lat.toDouble(), lon.toDouble()) }
        }
        for (key in listOf("q", "query", "destination", "daddr", "ll")) {
            pairIn(query[key])?.let { (lat, lon) -> return position(lat, lon) }
        }
        // /maps/search/50.1,+14.4 or /maps/place/50°05'15.0"N+14°25'16.7"E
        for (segment in path.split('/')) {
            val words = segment.replace('+', ' ')
            pairIn(words)?.takeIf { words.contains('.') }?.let { (lat, lon) -> return position(lat, lon) }
            fromText(words)?.let { return it }
        }
        googleAt.find(path)?.destructured?.let { (lat, lon) -> return position(lat.toDouble(), lon.toDouble(), approximate = true) }
        return pairIn(query["center"])?.let { (lat, lon) -> position(lat, lon, approximate = true) }
    }

    /** A named place as Google Maps shares it: its address carries only this id. */
    class Place(val id: String, val lookupUrl: String)

    fun placeIn(url: String): Place? {
        val host = parseUri(url)?.host?.lowercase() ?: return null
        if (!isGoogle(host)) return null
        val match = featureId.find(decode(url)) ?: return null
        // The second half of the id is the "cid", as an unsigned 64-bit number.
        val cid = match.groupValues[1].toBigInteger(16)
        return Place(match.value, "https://www.google.com/maps?cid=$cid&output=embed")
    }

    /**
     * The embeddable map of a place lists it as ["<id>","<name and address>",[lat,lon]]. Only the entry with the
     * same id counts: the page also holds the middle of the view, which can be far from the place.
     */
    fun fromPlacePage(html: String, place: Place): SharedPosition? {
        val entry = Regex("\"" + Regex.escape(place.id) + "\",\"(?:[^\"\\\\]|\\\\.)*\",\\[($NUM),($NUM)]")
        val (lat, lon) = entry.find(html)?.destructured ?: return null
        return position(lat.toDouble(), lon.toDouble())
    }

    /** Name of the place: the subject of the share, else its first line that is neither a link nor coordinates. */
    fun label(subject: String?, text: String, url: String?): String {
        // Google Maps titles a dropped pin with its coordinates: that is not a name.
        val fromSubject = subject?.trim()?.takeIf { fromText(it) == null }.orEmpty()
        val fromText = text.lineSequence().map { urlRegex.replace(it, "").trim() }
            .firstOrNull { it.isNotEmpty() && fromText(it) == null }.orEmpty()
        val fromPath = url?.let { parseUri(it) }?.rawPath?.substringAfter("/place/", "")?.substringBefore('/')
            ?.let { decode(it.replace('+', ' ')) }?.takeIf { fromText(it) == null }.orEmpty()
        return listOf(fromText, fromSubject, fromPath).firstOrNull { it.isNotEmpty() }.orEmpty().take(60)
    }

    fun isGoogle(host: String): Boolean =
        host == "maps.app.goo.gl" || host == "goo.gl" || host == "g.co" ||
            Regex("""^(?:www\.|maps\.|consent\.)?google\.(?:[a-z]{2,3}|co\.[a-z]{2}|com\.[a-z]{2})$""").matches(host)

    fun isMapy(host: String): Boolean =
        host == "mapy.com" || host == "mapy.cz" || host.endsWith(".mapy.com") || host.endsWith(".mapy.cz")

    fun parseUri(url: String): URI? = try {
        URI(url.replace(" ", "%20").replace("|", "%7C").replace("{", "%7B").replace("}", "%7D"))
    } catch (e: Exception) {
        null
    }

    fun query(uri: URI): Map<String, String> = uri.rawQuery.orEmpty().split('&')
        .filter { it.contains('=') }
        .associate { it.substringBefore('=') to decode(it.substringAfter('=').replace('+', ' ')) }

    private fun decode(s: String): String = try {
        URLDecoder.decode(s.replace("+", "%2B"), "UTF-8")
    } catch (e: IllegalArgumentException) {
        s
    }

    private fun pairIn(value: String?): Pair<Double, Double>? =
        value?.let { pair.find(it) }?.destructured?.let { (a, b) -> a.toDouble() to b.toDouble() }

    private fun signed(hemisphere: String, value: Double) = if (hemisphere == "S" || hemisphere == "W") -value else value

    private fun position(lat: Double, lon: Double, approximate: Boolean = false): SharedPosition? =
        if (lat in -90.0..90.0 && lon in -180.0..180.0 && !(lat == 0.0 && lon == 0.0)) SharedPosition(lat, lon, approximate) else null
}
