package com.askew137.gcwatch.wear.map

import android.content.Context
import androidx.compose.ui.graphics.ImageBitmap
import com.askew137.gcwatch.wear.R
import org.mapsforge.core.graphics.Bitmap
import org.mapsforge.core.graphics.Curve
import org.mapsforge.core.graphics.Display
import org.mapsforge.core.graphics.Paint
import org.mapsforge.core.graphics.Position
import org.mapsforge.core.graphics.SymbolOrientation
import org.mapsforge.core.graphics.TextOrientation
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rectangle
import org.mapsforge.core.model.Tag
import org.mapsforge.map.datastore.PointOfInterest
import org.mapsforge.map.layer.renderer.PolylineContainer
import org.mapsforge.map.rendertheme.RenderCallback
import org.mapsforge.map.rendertheme.RenderContext

/** A place picked on the map. [kinds] are OSM words, the most exact first, see [PoiNames]; empty = a bare point. */
data class MapPoi(
    val lat: Double,
    val lon: Double,
    val kinds: List<String> = emptyList(),
    val name: String? = null,
    val elevation: String? = null,
    /** Its icon on the map; also there when the map left it out because icons would overlap. */
    val icon: ImageBitmap? = null,
)

/** What OSM values are called in the language of the watch (`poi_types.xml`). */
class PoiNames(context: Context) {
    private val names = parse(context.resources.getStringArray(R.array.poi_types).asList())

    fun of(kinds: List<String>): String? = kinds.firstNotNullOfOrNull { names[it] }

    companion object {
        fun parse(items: List<String>): Map<String, String> =
            items.associate { it.substringBefore('|') to it.substringAfter('|') }
    }
}

/**
 * What a map object is from its tags: the value and, for kinds without a name of their own, the key
 * (`electronics`, `shop`). Null = not something to ask about (a village, a forest…).
 */
internal fun kindsOf(tags: List<Tag>): List<String>? {
    fun value(key: String) = tags.firstOrNull { it.key == key }?.value
    value(PoiType.KEY)?.let { key -> return listOfNotNull(value(key), key) }
    return when {
        value("place") != null || value("landuse") != null -> null
        value("mountain_pass") != null -> listOf("saddle")
        value("natural") in NATURAL_POINTS -> listOfNotNull(value("natural"))
        value("leisure") in PoiType.NAMED_AREAS -> listOfNotNull(value("leisure"))
        else -> null
    }
}

/**
 * Collects the icons and names a theme draws instead of drawing them, so that a tap finds exactly
 * what is on the map at this zoom and with these settings. Positions are absolute map pixels.
 */
internal class PoiCollector(private val pixelOf: (PointOfInterest) -> Point) : RenderCallback {
    class Found(val at: Point, val tags: List<Tag>, val symbol: Bitmap? = null)

    val found = mutableListOf<Found>()

    override fun renderPointOfInterestSymbol(context: RenderContext?, display: Display?, priority: Int, boundary: Rectangle?, symbol: Bitmap?, poi: PointOfInterest) {
        found += Found(pixelOf(poi), poi.tags, symbol)
    }

    override fun renderPointOfInterestCaption(context: RenderContext?, display: Display?, priority: Int, caption: String?, horizontalOffset: Float, verticalOffset: Float, fill: Paint?, stroke: Paint?, position: Position?, maxTextWidth: Int, poi: PointOfInterest) {
        found += Found(pixelOf(poi), poi.tags)
    }

    override fun renderAreaSymbol(context: RenderContext?, display: Display?, priority: Int, symbol: Bitmap?, way: PolylineContainer) {
        found += Found(way.centerAbsolute, way.tags, symbol)
    }

    override fun renderAreaCaption(context: RenderContext?, display: Display?, priority: Int, caption: String?, horizontalOffset: Float, verticalOffset: Float, fill: Paint?, stroke: Paint?, position: Position?, maxTextWidth: Int, way: PolylineContainer) {
        found += Found(way.centerAbsolute, way.tags)
    }

    override fun renderArea(context: RenderContext?, fill: Paint?, stroke: Paint?, level: Int, way: PolylineContainer?) = Unit
    override fun renderPointOfInterestCircle(context: RenderContext?, radius: Float, fill: Paint?, stroke: Paint?, level: Int, poi: PointOfInterest?) = Unit
    override fun renderWay(context: RenderContext?, stroke: Paint?, dy: Float, curve: Curve?, level: Int, way: PolylineContainer?) = Unit
    override fun renderWaySymbol(context: RenderContext?, display: Display?, priority: Int, symbol: Bitmap?, dy: Float, boundary: Rectangle?, repeat: Boolean, repeatGap: Float, repeatStart: Float, orientation: SymbolOrientation?, way: PolylineContainer?) = Unit
    override fun renderWayText(context: RenderContext?, display: Display?, priority: Int, text: String?, dy: Float, fill: Paint?, stroke: Paint?, repeat: Boolean, repeatGap: Float, repeatStart: Float, orientation: TextOrientation?, way: PolylineContainer?) = Unit
}
