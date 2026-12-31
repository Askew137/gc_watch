package com.askew137.gcwatch.wear.map

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.askew137.gcwatch.core.model.ThemeMode
import org.mapsforge.core.graphics.TileBitmap
import org.mapsforge.core.model.Tile
import org.mapsforge.core.util.MercatorProjection
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.android.util.AndroidUtil
import org.mapsforge.map.datastore.MultiMapDataStore
import org.mapsforge.map.layer.renderer.CanvasRasterer
import org.mapsforge.map.layer.renderer.DatabaseRenderer
import org.mapsforge.map.layer.renderer.PolylineContainer
import org.mapsforge.map.layer.renderer.RendererJob
import org.mapsforge.map.model.DisplayModel
import org.mapsforge.map.reader.MapFile
import org.mapsforge.map.rendertheme.StreamRenderTheme
import org.mapsforge.map.rendertheme.rule.RenderThemeFuture
import org.mapsforge.map.rendertheme.InternalRenderTheme
import org.mapsforge.map.rendertheme.RenderContext
import org.mapsforge.map.rendertheme.XmlRenderTheme
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.hypot

private const val TILE_SIZE = 256

/** Smaller labels suit a ~1.4" watch face. */
private const val MAP_TEXT_SCALE = 0.7f
private const val MAX_CACHE_BYTES = 48L * 1024 * 1024

/** Finished tiles kept in memory: the ~16 visible ones plus some room for panning. */
private const val TILE_CACHE_ENTRIES = 48

/**
 * Wraps Mapsforge rendering pipeline. Supports multi-map via [MultiMapDataStore].
 * Tile cache is sized dynamically to min(maxMemory/10, 48 MB).
 */
class MapEngineService(private val context: Context) {

    private val graphicFactory = AndroidGraphicFactory.INSTANCE
    private val displayModel = DisplayModel()

    private var multiStore: QuietMapStore? = null
    @Volatile private var renderer: DatabaseRenderer? = null
    private var currentThemeMode: ThemeMode = ThemeMode.NORMAL
    private var contours = false
    private var trails = false
    private var look = MapLook.CLASSIC
    private var houseNumbers = false
    private var pois = PoiType.DEFAULT

    // Dynamic tile cache
    private val tileCacheSizeBytes: Long =
        (Runtime.getRuntime().maxMemory() / 10).coerceAtMost(MAX_CACHE_BYTES)

    private val tileCache = AndroidUtil.createTileCache(
        context,
        "mapcache",
        TILE_SIZE,
        1f,
        /*overdrawFactor=*/ 1.2
    )

    init {
        AndroidGraphicFactory.createInstance(context.applicationContext as android.app.Application)
        Timber.d("MapEngineService: tile cache size = %d KB", tileCacheSizeBytes / 1024)
    }

    /** Replace the active set of .map files. */
    fun setMapFiles(files: List<File>) {
        multiStore?.close()
        invalidateTiles()

        if (files.isEmpty()) {
            multiStore = null
            renderer = null
            Timber.w("MapEngineService: no map files provided")
            return
        }

        val store = MultiMapDataStore(MultiMapDataStore.DataPolicy.RETURN_ALL)
        files.forEach { file ->
            try {
                store.addMapDataStore(MapFile(file), false, false)
            } catch (e: Exception) {
                Timber.e(e, "MapEngineService: failed to open map file %s", file.name)
            }
        }
        val quietStore = QuietMapStore(store).also { it.shown = pois }
        multiStore = quietStore

        renderer = newRenderer(quietStore)
        Timber.d("MapEngineService: loaded %d map file(s)", files.size)
    }

    private fun newRenderer(store: QuietMapStore) =
        DatabaseRenderer(store, graphicFactory, tileCache, null, true, true, null)

    /**
     * Draws everything again after a change of style. With a new renderer: the old one remembers the labels
     * and icons that reach over tile edges, and would leave cut-off pieces of the previous style there.
     */
    private fun restyle() {
        tileCache.purge()
        renderer = multiStore?.let { newRenderer(it) }
        invalidateTiles()
    }

    /** Update render theme when theme mode changes. */
    fun applyThemeMode(themeMode: ThemeMode) {
        currentThemeMode = themeMode
        restyle()
    }

    /** Contour lines and marked trails, each on or off (see [TrailOverlay]). */
    fun setTerrain(contours: Boolean, trails: Boolean) {
        if (contours == this.contours && trails == this.trails) return
        this.contours = contours
        this.trails = trails
        restyle()
    }

    /** Look of the day map. */
    fun setLook(value: MapLook) {
        if (value == look) return
        look = value
        restyle()
    }

    /** House numbers (see [MapDetail]) and which points of interest are shown (see [QuietMapStore]). */
    fun setDetail(houseNumbers: Boolean, pois: Set<PoiType>) {
        if (houseNumbers == this.houseNumbers && pois == this.pois) return
        this.houseNumbers = houseNumbers
        this.pois = pois
        multiStore?.shown = pois
        restyle()
    }

    /**
     * Render a single tile synchronously.
     * Returns null if no map data is loaded or tile is out of range.
     */
    fun renderTile(tileX: Long, tileY: Long, zoom: Byte): Bitmap? {
        val store = multiStore ?: return null
        val rend = renderer ?: return null

        return try {
            val tileBitmap: TileBitmap? = rend.executeJob(jobFor(Tile(tileX.toInt(), tileY.toInt(), zoom, TILE_SIZE), store))
            tileBitmap?.let { AndroidGraphicFactory.getBitmap(it) }
        } catch (e: Exception) {
            Timber.e(e, "MapEngineService: renderTile failed (%d,%d,z%d)", tileX, tileY, zoom)
            null
        }
    }

    private fun jobFor(tile: Tile, store: QuietMapStore): RendererJob {
        val style = Style(currentThemeMode == ThemeMode.NIGHT_RED, look, contours, trails, houseNumbers, pois.isNotEmpty())
        return RendererJob(tile, store, resolveTheme(style), displayModel, MAP_TEXT_SCALE, false, false)
    }

    /**
     * The icon or named place nearest to the given point, at most [radiusPx] map pixels away; null when
     * nothing is drawn there. Runs on the tile thread: the map files and the theme are used from there.
     */
    suspend fun poiAt(lat: Double, lon: Double, zoom: Int, radiusPx: Float): MapPoi? = withContext(renderDispatcher) {
        val store = multiStore ?: return@withContext null
        try {
            val mapSize = MercatorProjection.getMapSize(zoom.toByte(), TILE_SIZE)
            val x = MercatorProjection.longitudeToPixelX(lon, mapSize)
            val y = MercatorProjection.latitudeToPixelY(lat, mapSize)
            fun tileAt(px: Double, py: Double) = Tile(
                MercatorProjection.pixelXToTileX(px, zoom.toByte(), TILE_SIZE),
                MercatorProjection.pixelYToTileY(py, zoom.toByte(), TILE_SIZE),
                zoom.toByte(),
                TILE_SIZE,
            )
            val upperLeft = tileAt(x - radiusPx, y - radiusPx)
            val lowerRight = tileAt(x + radiusPx, y + radiusPx)
            val data = store.readMapData(upperLeft, lowerRight) ?: return@withContext null

            val context = RenderContext(jobFor(upperLeft, store), CanvasRasterer(graphicFactory))
            val collector = PoiCollector { MercatorProjection.getPixelAbsolute(it.position, mapSize) }
            data.pointOfInterests.forEach { context.renderTheme.matchNode(collector, context, it) }
            data.ways.forEach { way ->
                val shape = PolylineContainer(way, upperLeft, lowerRight)
                if (shape.isClosedWay) context.renderTheme.matchClosedWay(collector, context, shape)
            }
            // The icon before the name of the same thing.
            collector.found.sortedWith(compareBy({ hypot(it.at.x - x, it.at.y - y) }, { it.symbol == null }))
                .takeWhile { hypot(it.at.x - x, it.at.y - y) <= radiusPx }
                .firstNotNullOfOrNull { hit ->
                    fun tag(key: String) = hit.tags.firstOrNull { it.key == key }?.value?.takeIf { it.isNotBlank() }
                    kindsOf(hit.tags)?.let { kinds ->
                        MapPoi(
                            lat = MercatorProjection.pixelYToLatitude(hit.at.y, mapSize),
                            lon = MercatorProjection.pixelXToLongitude(hit.at.x, mapSize),
                            kinds = kinds,
                            name = tag(PoiType.NAME) ?: tag("name"),
                            elevation = tag("ele"),
                            // A copy: the theme may free its own.
                            icon = hit.symbol?.let { AndroidGraphicFactory.getBitmap(it)?.copy(Bitmap.Config.ARGB_8888, false)?.asImageBitmap() },
                        )
                    }
                }
        } catch (e: Exception) {
            Timber.e(e, "MapEngineService: poiAt failed")
            null
        }
    }

    // ── Asynchronous tile access ────────────────────────────────────────────────
    //
    // Rendering a Mapsforge tile takes tens of milliseconds on a watch. Doing it inside the draw
    // phase (as before) meant ~16 tiles were re-rendered on the main thread for *every* frame,
    // e.g. at the sensor rate of the view cone, which froze the UI as soon as a real map was loaded.
    // Now the draw phase only reads finished tiles from [tiles]; missing ones are rendered one by one
    // on a background thread, and [tilesVersion] (a Compose state read while drawing) makes the
    // canvas redraw when one is ready.

    private data class TileKey(val x: Int, val y: Int, val zoom: Int)

    private val tiles = LruCache<TileKey, ImageBitmap>(TILE_CACHE_ENTRIES)
    private val pending = ConcurrentHashMap.newKeySet<TileKey>()
    @Volatile private var wanted: Set<TileKey> = emptySet()
    /** Bumped whenever maps or theme change: stale in-flight results are dropped. */
    @Volatile private var generation = 0
    private val renderExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "tile-renderer").apply { priority = Thread.NORM_PRIORITY - 1 }
    }
    private val renderDispatcher = renderExecutor.asCoroutineDispatcher()

    /** Read in the draw phase so the canvas redraws when a new tile arrives. */
    var tilesVersion by mutableIntStateOf(0)
        private set

    /**
     * Tells the engine which tiles are on screen (nearest to the centre first) and returns the ones
     * that are already rendered. The others are rendered in the background; no blocking.
     */
    fun tilesFor(visible: List<Triple<Int, Int, Int>>): List<ImageBitmap?> {
        @Suppress("UNUSED_VARIABLE") val redrawWhenReady = tilesVersion
        val keys = visible.map { (x, y, z) -> TileKey(x, y, z) }
        wanted = keys.toSet()
        if (multiStore == null || renderer == null) return keys.map { null }
        val gen = generation
        return keys.map { key ->
            tiles.get(key) ?: run {
                if (pending.add(key)) {
                    renderExecutor.execute { renderInBackground(key, gen) }
                }
                null
            }
        }
    }

    private fun renderInBackground(key: TileKey, gen: Int) {
        try {
            // The view moved on: do not waste time (and battery) on a tile nobody sees.
            if (gen != generation || key !in wanted) return
            val bitmap = renderTile(key.x.toLong(), key.y.toLong(), key.zoom.toByte()) ?: return
            if (gen != generation) return
            tiles.put(key, bitmap.asImageBitmap())
            tilesVersion++ // Compose snapshot state: safe to write from any thread
        } finally {
            pending.remove(key)
        }
    }

    private fun invalidateTiles() {
        generation++
        tiles.evictAll()
        tilesVersion++
    }

    private data class Style(
        val night: Boolean,
        val look: MapLook,
        val contours: Boolean,
        val trails: Boolean,
        val houseNumbers: Boolean,
        val pois: Boolean,
    )

    private val themeCache = mutableMapOf<Style, RenderThemeFuture>()

    private fun resolveTheme(wanted: Style): RenderThemeFuture {
        // Night mode looks the same whatever the day look is, and has no house numbers or icons.
        val style = if (wanted.night) wanted.copy(look = MapLook.CLASSIC, houseNumbers = true, pois = false) else wanted
        return themeCache.getOrPut(style) {
            val plain: XmlRenderTheme = when {
                style.night -> StreamRenderTheme("", context.assets.open("themes/night_theme.xml"))
                style.look == MapLook.LIGHT || style.look.palette != null -> InternalRenderTheme.DEFAULT
                else -> InternalRenderTheme.OSMARENDER
            }
            val xml = OverlayRenderTheme(plain, IconStyle.provider.takeIf { style.look.icons != null }) { source ->
                val palette = style.look.palette
                val styled = if (palette == null) source else OutdoorTheme.build(
                    context.assets.open(style.look.ways).bufferedReader().use { it.readText() }, source, palette, style.look.icons,
                )
                val detail = if (style.night) styled else MapDetail.apply(
                    styled, style.houseNumbers, if (style.pois) PoiType.rules().let { style.look.icons?.use(it) ?: it } else null,
                )
                val lined = if (style.contours) TrailOverlay.contours(detail, style.night, style.look.dark, style.look.contours) else detail
                if (style.trails) TrailOverlay.trails(lined, style.night, style.look.dark) else lined
            }
            RenderThemeFuture(graphicFactory, xml, displayModel).also { Thread(it).start() }
        }
    }

    fun destroy() {
        multiStore?.close()
        tileCache.destroy()
    }
}
