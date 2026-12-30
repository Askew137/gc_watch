package com.askew137.gcwatch.wear.map

import androidx.annotation.StringRes
import com.askew137.gcwatch.wear.R
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.model.Tag
import org.mapsforge.core.model.Tile
import org.mapsforge.map.datastore.MapDataStore
import org.mapsforge.map.datastore.MapReadResult
import org.mapsforge.map.datastore.PointOfInterest
import org.mapsforge.map.datastore.Way

/** Points of interest are shown and hidden by these groups. */
enum class PoiGroup(@StringRes val labelRes: Int, @StringRes val noteRes: Int) {
    TRANSIT(R.string.poi_group_transit, R.string.poi_group_transit_note),
    CAR(R.string.poi_group_car, R.string.poi_group_car_note),
    SERVICES(R.string.poi_group_services, R.string.poi_group_services_note),
    SIGHTS(R.string.poi_group_sights, R.string.poi_group_sights_note);

    companion object {
        /** Keys of points of interest, the most telling first. */
        val KEYS = listOf(
            "amenity", "shop", "tourism", "historic", "leisure", "sport", "highway", "railway", "station",
            "aeroway", "man_made", "barrier", "building",
        )

        private val BY_VALUE: Map<String, PoiGroup> = buildMap {
            fun put(group: PoiGroup, values: String) = values.split(' ').forEach { put(it, group) }
            put(TRANSIT, "bus_stop bus_station tram_stop halt station train_station subway light_rail ferry_terminal taxi bicycle_rental")
            put(TRANSIT, "helipad aerodrome airport")
            put(CAR, "parking fuel charging_station car_wash car_rental car car_repair car_parts motorcycle")
            put(CAR, "crossing level_crossing")
            put(SERVICES, "hotel hostel guest_house motel chalet caravan_site")
            put(SIGHTS, "place_of_worship church cathedral chapel grave_yard theatre cinema castle ruins museum")
            put(SIGHTS, "shelter drinking_water fountain bench toilets")
        }

        private val BY_KEY = mapOf(
            "amenity" to SERVICES, "shop" to SERVICES, "building" to SERVICES, "barrier" to CAR,
            "tourism" to SIGHTS, "historic" to SIGHTS, "leisure" to SIGHTS, "sport" to SIGHTS, "man_made" to SIGHTS,
        )

        /** Areas whose names help to find one's way; not points of interest. */
        private val NAMED_AREAS = setOf("park", "garden", "nature_reserve", "golf_course", "common", "green")

        fun of(key: String, value: String): PoiGroup? = when {
            key !in KEYS || (key == "leisure" && value in NAMED_AREAS) -> null
            else -> BY_VALUE[value] ?: BY_KEY[key]
        }

        /** Null = a village, a forest, a peak, a street…: always shown. */
        fun of(tags: List<Tag>): PoiGroup? {
            if (tags.any { it.key in LANDSCAPE && it.key != "natural" || it.key == "natural" && it.value in NATURAL_POINTS }) return null
            return KEYS.firstNotNullOfOrNull { key -> tags.firstOrNull { it.key == key }?.let { of(key, it.value) } }
        }
    }
}

/** Keys of things that are orientation (peaks, villages, forests, water), not points of interest. */
internal val LANDSCAPE = setOf("place", "natural", "mountain_pass", "landuse", "boundary", "waterway", "piste:type")

internal val NATURAL_POINTS = setOf("peak", "volcano", "cave_entrance", "saddle")

/**
 * The map without the names of hidden points of interest. Their icons are left out of the theme
 * ([MapDetail]), but one rule of a theme writes the names of all of them, so the names go here.
 */
internal class QuietMapStore(private val base: MapDataStore) : MapDataStore() {
    @Volatile var hidden: Set<PoiGroup> = emptySet()

    private fun quiet(result: MapReadResult?): MapReadResult? {
        val hide = hidden
        if (result == null || hide.isEmpty()) return result
        fun loud(tags: List<Tag>) = tags.any { it.key == "name" } && PoiGroup.of(tags) in hide
        fun unnamed(tags: List<Tag>) = tags.filter { it.key != "name" }
        result.pointOfInterests = result.pointOfInterests.map {
            if (loud(it.tags)) PointOfInterest(it.layer, unnamed(it.tags), it.position) else it
        }
        result.ways = result.ways.map {
            if (loud(it.tags)) Way(it.layer, unnamed(it.tags), it.latLongs, it.labelPosition) else it
        }
        return result
    }

    override fun readMapData(tile: Tile) = quiet(base.readMapData(tile))
    override fun readMapData(upperLeft: Tile, lowerRight: Tile) = quiet(base.readMapData(upperLeft, lowerRight))
    override fun readLabels(tile: Tile) = quiet(base.readLabels(tile))
    override fun readLabels(upperLeft: Tile, lowerRight: Tile) = quiet(base.readLabels(upperLeft, lowerRight))
    override fun readPoiData(tile: Tile) = quiet(base.readPoiData(tile))
    override fun readPoiData(upperLeft: Tile, lowerRight: Tile) = quiet(base.readPoiData(upperLeft, lowerRight))
    override fun boundingBox(): BoundingBox = base.boundingBox()
    override fun close() = base.close()
    override fun getDataTimestamp(tile: Tile): Long = base.getDataTimestamp(tile)
    override fun startPosition(): LatLong? = base.startPosition()
    override fun startZoomLevel(): Byte? = base.startZoomLevel()
    override fun supportsTile(tile: Tile): Boolean = base.supportsTile(tile)
}
