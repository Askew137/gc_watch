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

/** Sections of the menu with points of interest. */
enum class PoiSection(@StringRes val labelRes: Int) {
    FOOD(R.string.poi_section_food),
    SERVICES(R.string.poi_section_services),
    TRIPS(R.string.poi_section_trips),
    TRANSPORT(R.string.poi_section_transport);

    val types get() = PoiType.entries.filter { it.section == this }
}

private const val BROWN = "#734A08"
private const val PURPLE = "#AC39AC"
private const val PINK = "#DA0092"
private const val BLUE = "#0092DA"
private const val GREEN = "#39AC39"
private const val GREY = "#666666"

/** One icon and the map objects it stands for, written `key=value|value`; `*` = any other value. */
class PoiSign(
    /** File under `symbols/`, ours in `gcw/`; null = only the name is written. */
    val icon: String?,
    val color: String,
    /** The zoom from which it is drawn. */
    val zoom: Int,
    vararg tags: String,
    val religion: String? = null,
    /** Left out when it has no name. */
    val named: Boolean = false,
) {
    val tags: Map<String, List<String>> = tags.associate { it.substringBefore('=') to it.substringAfter('=').split('|') }
    lateinit var type: PoiType
        internal set
    lateinit var id: String
        internal set
}

/**
 * Points of interest, each a checkbox in the menu. On by default is what the map of geocaching.com shows:
 * its style "Geocaching Trails" has an icon for them; the others are extras of ours.
 */
enum class PoiType(val section: PoiSection, @StringRes val labelRes: Int, val onByDefault: Boolean, vararg val signs: PoiSign) {
    RESTAURANT(PoiSection.FOOD, R.string.poi_restaurant, true, PoiSign("food/restaurant", BROWN, 16, "amenity=restaurant")),
    FAST_FOOD(PoiSection.FOOD, R.string.poi_fast_food, true, PoiSign("food/fastfood", BROWN, 16, "amenity=fast_food|food_court")),
    CAFE(
        PoiSection.FOOD, R.string.poi_cafe, true,
        PoiSign("food/cafe", BROWN, 16, "amenity=cafe"),
        PoiSign("gcw/ice-cream", BROWN, 16, "amenity=ice_cream", "shop=ice_cream"),
    ),
    PUB(
        PoiSection.FOOD, R.string.poi_pub, true,
        PoiSign("food/pub", BROWN, 16, "amenity=pub"),
        PoiSign("food/bar", BROWN, 16, "amenity=bar|nightclub"),
        PoiSign("food/biergarten", BROWN, 16, "amenity=biergarten"),
    ),
    GROCERY(
        PoiSection.FOOD, R.string.poi_grocery, true,
        PoiSign("shopping/supermarket", PURPLE, 16, "shop=supermarket|department_store|mall"),
        PoiSign("shopping/convenience", PURPLE, 16, "shop=convenience|general|kiosk"),
        PoiSign("shopping/marketplace", PURPLE, 16, "amenity=marketplace"),
        PoiSign("shopping/greengrocer", PURPLE, 17, "shop=greengrocer|organic|farm|cheese"),
        PoiSign("shopping/butcher", PURPLE, 17, "shop=butcher|seafood|deli"),
        PoiSign("shopping/alcohol", PURPLE, 17, "shop=alcohol|beverages|wine"),
    ),
    BAKERY(PoiSection.FOOD, R.string.poi_bakery, true, PoiSign("shopping/bakery", PURPLE, 16, "shop=bakery|confectionery")),
    CLOTHES(PoiSection.FOOD, R.string.poi_clothes, true, PoiSign("gcw/clothing-store", PURPLE, 17, "shop=clothes|shoes|bag")),
    SHOP(
        PoiSection.FOOD, R.string.poi_shop, true,
        PoiSign("shopping/book", PURPLE, 17, "shop=books|newsagent"),
        PoiSign("shopping/bicycle", PURPLE, 17, "shop=bicycle"),
        PoiSign("shopping/diy", PURPLE, 17, "shop=doityourself|hardware|houseware"),
        PoiSign("shopping/laundrette", PURPLE, 17, "shop=laundry|dry_cleaning"),
        PoiSign("gcw/shop", PURPLE, 17, "shop=*"),
    ),

    HEALTH(
        PoiSection.SERVICES, R.string.poi_health, true,
        PoiSign("health/hospital", PINK, 15, "amenity=hospital|clinic", "building=hospital|clinic"),
        PoiSign("health/doctors2", PINK, 16, "amenity=doctors|nursing_home"),
        PoiSign("gcw/dentist", PINK, 17, "amenity=dentist"),
        PoiSign("gcw/veterinary", PINK, 17, "amenity=veterinary"),
    ),
    PHARMACY(PoiSection.SERVICES, R.string.poi_pharmacy, true, PoiSign("health/pharmacy", PINK, 16, "amenity=pharmacy")),
    BANK(PoiSection.SERVICES, R.string.poi_bank, true, PoiSign("money/bank2", GREY, 16, "amenity=bank")),
    ATM(PoiSection.SERVICES, R.string.poi_atm, false, PoiSign("money/atm2", GREY, 17, "amenity=atm")),
    POST(
        PoiSection.SERVICES, R.string.poi_post, true,
        PoiSign("amenity/post_office", GREY, 16, "amenity=post_office"),
        PoiSign("amenity/post_box", GREY, 17, "amenity=post_box|parcel_locker"),
    ),
    POLICE(
        PoiSection.SERVICES, R.string.poi_police, true,
        PoiSign("amenity/police2", GREY, 16, "amenity=police"),
        PoiSign("amenity/firestation3", GREY, 16, "amenity=fire_station", "building=fire_station"),
        PoiSign("gcw/prison", GREY, 16, "amenity=prison"),
    ),
    OFFICE(
        PoiSection.SERVICES, R.string.poi_office, true,
        PoiSign("gcw/town-hall", GREY, 16, "amenity=townhall|courthouse|community_centre"),
        PoiSign("poi/embassy2", GREY, 17, "amenity=embassy", "building=embassy"),
    ),
    SCHOOL(
        PoiSection.SERVICES, R.string.poi_school, true,
        PoiSign("education/school", GREEN, 16, "amenity=school", "building=school"),
        PoiSign("education/nursery3", GREEN, 17, "amenity=kindergarten"),
        PoiSign("education/university", GREEN, 16, "amenity=university|college", "building=university|college"),
    ),
    LIBRARY(PoiSection.SERVICES, R.string.poi_library, true, PoiSign("amenity/library", GREEN, 16, "amenity=library", "building=library")),
    LODGING(
        PoiSection.SERVICES, R.string.poi_lodging, true,
        PoiSign("accommodation/alpinehut", BLUE, 14, "tourism=alpine_hut|wilderness_hut"),
        PoiSign("accommodation/hotel2", BLUE, 16, "tourism=hotel|guest_house|motel", "building=hotel"),
        PoiSign("accommodation/hostel", BLUE, 16, "tourism=hostel"),
        PoiSign("accommodation/chalet", BLUE, 16, "tourism=chalet"),
    ),
    CAMP(
        PoiSection.SERVICES, R.string.poi_camp, true,
        PoiSign("accommodation/camping", BLUE, 15, "tourism=camp_site"),
        PoiSign("accommodation/caravan_park", BLUE, 15, "tourism=caravan_site"),
    ),
    TOILETS(PoiSection.SERVICES, R.string.poi_toilets, true, PoiSign("amenity/toilets", GREY, 16, "amenity=toilets")),
    PHONE(PoiSection.SERVICES, R.string.poi_phone, false, PoiSign("amenity/telephone", GREY, 17, "amenity=telephone", "emergency=phone")),
    RECYCLING(PoiSection.SERVICES, R.string.poi_recycling, false, PoiSign("amenity/recycling", GREY, 17, "amenity=recycling")),
    OTHER(
        PoiSection.SERVICES, R.string.poi_other, false,
        PoiSign(null, GREY, 17, "amenity=*", "tourism=*", "office=*", "building=*", named = true),
    ),

    CASTLE(
        PoiSection.TRIPS, R.string.poi_castle, true,
        PoiSign("tourist/castle2", BROWN, 15, "historic=castle", "building=castle"),
        PoiSign("tourist/ruin", BROWN, 15, "historic=ruins", "building=ruins"),
    ),
    MONUMENT(PoiSection.TRIPS, R.string.poi_monument, true, PoiSign("tourist/monument", BROWN, 16, "historic=monument")),
    MEMORIAL(
        PoiSection.TRIPS, R.string.poi_memorial, false,
        PoiSign("tourist/archaeological2", BROWN, 16, "historic=archaeological_site"),
        PoiSign("tourist/memorial", BROWN, 17, "historic=*"),
    ),
    ATTRACTION(
        PoiSection.TRIPS, R.string.poi_attraction, true,
        PoiSign("tourist/attraction", BROWN, 15, "tourism=attraction"),
        PoiSign("gcw/amusement-park", BROWN, 15, "tourism=theme_park"),
    ),
    VIEWPOINT(PoiSection.TRIPS, R.string.poi_viewpoint, true, PoiSign("tourist/view_point", BROWN, 15, "tourism=viewpoint")),
    TOWER(
        PoiSection.TRIPS, R.string.poi_tower, false,
        PoiSign("gcw/observation-tower", BROWN, 16, "man_made=tower"),
        PoiSign("tourist/windmill", BROWN, 15, "man_made=windmill"),
        PoiSign("transport/lighthouse", BLUE, 15, "man_made=lighthouse"),
    ),
    MUSEUM(PoiSection.TRIPS, R.string.poi_museum, true, PoiSign("tourist/museum", BROWN, 15, "tourism=museum", "building=museum")),
    ART(PoiSection.TRIPS, R.string.poi_art, true, PoiSign("gcw/art-gallery", BROWN, 17, "tourism=gallery|artwork", "amenity=arts_centre", "shop=art")),
    THEATRE(
        PoiSection.TRIPS, R.string.poi_theatre, true,
        PoiSign("tourist/theatre", BROWN, 16, "amenity=theatre"),
        PoiSign("tourist/cinema2", BROWN, 16, "amenity=cinema"),
    ),
    ZOO(
        PoiSection.TRIPS, R.string.poi_zoo, true,
        PoiSign("tourist/zoo", BROWN, 15, "tourism=zoo"),
        PoiSign("gcw/aquarium", BROWN, 15, "tourism=aquarium"),
    ),
    CHURCH(
        PoiSection.TRIPS, R.string.poi_church, true,
        PoiSign("place_of_worship/christian", GREY, 16, "amenity=place_of_worship", religion = "christian"),
        PoiSign("place_of_worship/jewish", GREY, 16, "amenity=place_of_worship", religion = "jewish"),
        PoiSign("place_of_worship/islamic", GREY, 16, "amenity=place_of_worship", religion = "muslim"),
        PoiSign("place_of_worship/buddhist", GREY, 16, "amenity=place_of_worship", religion = "buddhist"),
        PoiSign("place_of_worship/hindu", GREY, 16, "amenity=place_of_worship", religion = "hindu"),
        PoiSign("place_of_worship/shinto", GREY, 16, "amenity=place_of_worship", religion = "shinto"),
        PoiSign("place_of_worship/unknown", GREY, 16, "amenity=place_of_worship"),
        PoiSign("place_of_worship/christian", GREY, 16, "building=church|cathedral|chapel"),
    ),
    CEMETERY(PoiSection.TRIPS, R.string.poi_cemetery, true, PoiSign("gcw/cemetery", GREY, 16, "amenity=grave_yard", "landuse=cemetery")),
    PARK(
        PoiSection.TRIPS, R.string.poi_park, true,
        PoiSign("gcw/park", GREEN, 16, "leisure=park", named = true),
        PoiSign("gcw/garden", GREEN, 17, "leisure=garden", named = true),
        PoiSign("gcw/dog-park", GREEN, 17, "leisure=dog_park"),
    ),
    PLAYGROUND(PoiSection.TRIPS, R.string.poi_playground, true, PoiSign("amenity/playground", GREEN, 16, "leisure=playground")),
    SPORT(
        PoiSection.TRIPS, R.string.poi_sport, true,
        PoiSign("sport/stadium", GREEN, 15, "leisure=stadium"),
        PoiSign("sport/soccer", GREEN, 17, "sport=soccer"),
        PoiSign("sport/swimming_outdoor", GREEN, 16, "leisure=water_park|swimming_area", "sport=swimming"),
        PoiSign("sport/golf", GREEN, 16, "leisure=golf_course", "sport=golf"),
    ),
    PITCH(
        PoiSection.TRIPS, R.string.poi_pitch, false,
        PoiSign("sport/tennis", GREEN, 17, "sport=tennis"),
        PoiSign("sport/shooting", GREEN, 17, "sport=shooting"),
        PoiSign(null, GREEN, 17, "leisure=*", "sport=*", named = true),
    ),
    PICNIC(PoiSection.TRIPS, R.string.poi_picnic, true, PoiSign("tourist/picnic", BROWN, 16, "tourism=picnic_site")),
    WATER(PoiSection.TRIPS, R.string.poi_water, true, PoiSign("food/drinkingtap", BLUE, 16, "amenity=drinking_water")),
    FOUNTAIN(PoiSection.TRIPS, R.string.poi_fountain, false, PoiSign("amenity/fountain2", BLUE, 17, "amenity=fountain")),
    INFO(PoiSection.TRIPS, R.string.poi_info, true, PoiSign("tourist/information", BROWN, 17, "tourism=information")),
    BENCH(PoiSection.TRIPS, R.string.poi_bench, false, PoiSign("bench", BROWN, 17, "amenity=bench")),
    SHELTER(PoiSection.TRIPS, R.string.poi_shelter, false, PoiSign("accommodation/shelter2", BLUE, 15, "amenity=shelter")),

    TRAIN(
        PoiSection.TRANSPORT, R.string.poi_train, true,
        PoiSign("transport/train_station2", BLUE, 14, "railway=station", "building=train_station", "station=subway|light_rail"),
        PoiSign("transport/train_station2", BLUE, 15, "railway=halt"),
    ),
    TRAM(PoiSection.TRANSPORT, R.string.poi_tram, true, PoiSign("transport/tram_stop", BLUE, 16, "railway=tram_stop")),
    BUS(
        PoiSection.TRANSPORT, R.string.poi_bus, true,
        PoiSign("transport/bus_station", BLUE, 15, "amenity=bus_station"),
        PoiSign("transport/bus_stop", BLUE, 16, "highway=bus_stop"),
    ),
    AIRPORT(
        PoiSection.TRANSPORT, R.string.poi_airport, true,
        PoiSign("transport/airport2", BLUE, 13, "aeroway=aerodrome|airport"),
        PoiSign("transport/helicopter", BLUE, 16, "aeroway=helipad"),
    ),
    FERRY(
        PoiSection.TRANSPORT, R.string.poi_ferry, true,
        PoiSign("gcw/ferry", BLUE, 15, "amenity=ferry_terminal"),
        PoiSign("gcw/harbor", BLUE, 15, "leisure=marina"),
        PoiSign("transport/slipway", BLUE, 17, "leisure=slipway"),
    ),
    BIKE(PoiSection.TRANSPORT, R.string.poi_bike, true, PoiSign("transport/rental_bicycle", BLUE, 16, "amenity=bicycle_rental")),
    CAR(
        PoiSection.TRANSPORT, R.string.poi_car, true,
        PoiSign("shopping/car_repair", PURPLE, 17, "shop=car_repair|car_parts|motorcycle"),
        PoiSign("gcw/car", BLUE, 17, "shop=car", "amenity=taxi|car_rental|car_wash"),
    ),
    FUEL(
        PoiSection.TRANSPORT, R.string.poi_fuel, true,
        PoiSign("transport/fuel", BLUE, 15, "amenity=fuel"),
        PoiSign("custom/transport/charging_station", BLUE, 16, "amenity=charging_station"),
    ),
    PARKING(PoiSection.TRANSPORT, R.string.poi_parking, false, PoiSign("transport/parking", BLUE, 16, "amenity=parking")),
    GATE(
        PoiSection.TRANSPORT, R.string.poi_gate, false,
        PoiSign("barrier/gate", GREY, 17, "barrier=gate"),
        PoiSign("barrier/lift_gate", GREY, 17, "barrier=lift_gate|chain"),
        PoiSign("barrier/bollard", GREY, 17, "barrier=bollard"),
        PoiSign("barrier/stile", GREY, 17, "barrier=stile"),
        PoiSign("barrier/cycle_barrier", GREY, 17, "barrier=cycle_barrier"),
        PoiSign("barrier/blocks", GREY, 17, "barrier=block"),
    ),
    CROSSING(
        PoiSection.TRANSPORT, R.string.poi_crossing, false,
        PoiSign("railway-crossing", GREY, 16, "railway=level_crossing"),
        PoiSign("railway-crossing-small", GREY, 17, "railway=crossing"),
    );

    init {
        signs.forEachIndexed { i, sign ->
            sign.type = this
            sign.id = "${name.lowercase()}$i"
        }
    }

    companion object {
        /** What [QuietMapStore] adds to a point of interest that is to be shown: the sign, */
        const val SIGN = "gcw_sign"
        /** its name (instead of `name`, which the styles would write by rules of their own), */
        const val NAME = "gcw_name"
        /** and the key of the tag that decided. */
        const val KEY = "gcw_key"

        val DEFAULT: Set<PoiType> = entries.filter { it.onByDefault }.toSet()

        /** Keys of points of interest, the most telling first. */
        val KEYS = listOf(
            "amenity", "shop", "historic", "tourism", "leisure", "sport", "highway", "railway", "station",
            "aeroway", "man_made", "barrier", "emergency", "office", "building", "landuse",
        )

        /** Areas whose names help to find one's way; not points of interest. */
        internal val NAMED_AREAS = setOf("nature_reserve", "common", "green")

        private val SIGNS: Map<String, Map<String, List<PoiSign>>> = KEYS.associateWith { key ->
            entries.flatMap { it.signs.asList() }
                .flatMap { sign -> sign.tags[key].orEmpty().map { it to sign } }
                .groupBy({ it.first }, { it.second })
        }

        /**
         * The signs of a map object by its tags, the most telling first; none = a village, a forest, a peak,
         * a street…: always shown. Runs for every object of every tile, so the common ones have to end early.
         */
        fun signsOf(tags: List<Tag>): List<Pair<String, PoiSign>> {
            var found: MutableList<Pair<Tag, PoiSign>>? = null
            for (tag in tags) {
                val byValue = SIGNS[tag.key] ?: continue
                val sign = (byValue[tag.value] ?: byValue["*"])
                    ?.firstOrNull { sign -> sign.religion == null || tags.any { it.key == "religion" && it.value == sign.religion } }
                    ?: continue
                if (sign.named && tags.none { it.key == "name" }) continue
                if (tag.key == "leisure" && tag.value in NAMED_AREAS) continue
                found = (found ?: ArrayList(2)).apply { add(tag to sign) }
            }
            if (found == null || tags.any(::isLandscape)) return emptyList()
            // `sport=soccer` says more than some `leisure=…`.
            if (found.size > 1) found.sortWith(compareBy({ (tag, sign) -> tag.value !in sign.tags.getValue(tag.key) }, { KEYS.indexOf(it.first.key) }))
            return found.map { (tag, sign) -> tag.key to sign }
        }

        private fun isLandscape(tag: Tag) =
            if (tag.key == "natural") tag.value in NATURAL_POINTS else tag.key in LANDSCAPE && tag.key != "landuse"

        /** Theme rules that draw the signs, all in one, so that other objects pass by after one comparison. What is on by default goes before the extras when icons collide. */
        fun rules(): String = entries.flatMap { it.signs.asList() }.joinToString(
            "", "\n    <!-- points of interest -->\n    <rule e=\"any\" k=\"$SIGN\" v=\"*\">", "\n    </rule>\n",
        ) { sign ->
            val symbol = sign.icon?.let {
                "\n        <symbol id=\"${sign.id}\" src=\"jar:symbols/$it.svg\" priority=\"${if (sign.type.onByDefault) 10 else 9}\" />"
            }
            val names = maxOf(sign.zoom, 16)
            """
    <rule e="any" k="$SIGN" v="${sign.id}" zoom-min="${sign.zoom}">${symbol.orEmpty()}
        <rule e="any" k="*" v="*" zoom-min="$names">
            <caption fill="${sign.color}" font-size="11" font-style="bold" k="$NAME" stroke="#FFFFFF" stroke-width="2.0"${if (symbol != null) " symbol-id=\"${sign.id}\"" else ""} />
        </rule>
    </rule>"""
        }
    }
}

/** Keys of things that are orientation (peaks, villages, forests, water), not points of interest. */
internal val LANDSCAPE = setOf("place", "natural", "mountain_pass", "landuse", "boundary", "waterway", "piste:type")

internal val NATURAL_POINTS = setOf("peak", "volcano", "cave_entrance", "saddle")

/**
 * The map with points of interest marked for our own rules ([PoiType.rules]): the styles of the library know
 * different places, and one rule of theirs writes the names of all kinds, so those would not be told apart.
 */
internal class QuietMapStore(private val base: MapDataStore) : MapDataStore() {
    @Volatile var shown: Set<PoiType> = PoiType.DEFAULT

    private fun mark(tags: List<Tag>): List<Tag>? {
        val signs = PoiType.signsOf(tags)
        if (signs.isEmpty()) return null
        val name = tags.firstOrNull { it.key == "name" }?.value
        val sign = signs.firstOrNull { (_, sign) -> sign.type in shown }
        if (sign == null && name == null) return null
        val marked = tags.filterTo(ArrayList(tags.size + 2)) { it.key != "name" }
        if (sign != null) {
            marked += Tag(PoiType.SIGN, sign.second.id)
            marked += Tag(PoiType.KEY, sign.first)
            if (name != null) marked += Tag(PoiType.NAME, name)
        }
        return marked
    }

    private fun quiet(result: MapReadResult?): MapReadResult? {
        if (result == null) return null
        result.pointOfInterests = result.pointOfInterests.map { poi ->
            mark(poi.tags)?.let { PointOfInterest(poi.layer, it, poi.position) } ?: poi
        }
        result.ways = result.ways.map { way ->
            mark(way.tags)?.let { Way(way.layer, it, way.latLongs, way.labelPosition) } ?: way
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
