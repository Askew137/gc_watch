package com.askew137.gcwatch.wear.ui

import androidx.annotation.StringRes
import com.askew137.gcwatch.wear.R
import com.askew137.gcwatch.wear.map.MapLook
import com.askew137.gcwatch.wear.map.PoiType
import android.content.Context
import android.hardware.SensorManager

/** How quickly the view-direction cone follows the wrist (sensor rate and smoothing). */
enum class HeadingReaction(@StringRes val labelRes: Int, val sensorDelay: Int, val smoothing: Float) {
    /** Raw sensor, highest rate: snappy, can jitter, uses the most battery. */
    FAST(R.string.reaction_fast, SensorManager.SENSOR_DELAY_GAME, 1.0f),
    NORMAL(R.string.reaction_normal, SensorManager.SENSOR_DELAY_UI, 0.35f),
    /** Lower rate and strong smoothing: calm and frugal. */
    ECO(R.string.reaction_eco, SensorManager.SENSOR_DELAY_NORMAL, 0.15f),
}

/** Watch-local display/battery settings (not synced to the phone). */
object UiPrefs {
    private const val PREFS = "ui_prefs"
    private const val KEY_REACTION = "heading_reaction"
    private const val KEY_AMBIENT_GPS_S = "ambient_gps_seconds"

    /** The ambient GPS interval slider: 0 s (no saving, a fix every second as with the screen on) ... 60 s in steps of 5. */
    const val AMBIENT_GPS_MIN_S = 0
    const val AMBIENT_GPS_MAX_S = 60
    const val AMBIENT_GPS_STEP_S = 5

    private const val KEY_SERVICE_TIMEOUT_MIN = "service_timeout_minutes"
    /** Up to 1.1.0 the choice was stored in hours. */
    private const val KEY_SERVICE_TIMEOUT_H = "service_timeout_hours"
    private const val KEY_SHOW_CARDINALS = "show_cardinals"
    private const val KEY_FORCE_COMPASS = "force_compass_accuracy"
    private const val KEY_SHOW_CONTOURS = "show_contours"
    /** Up to 1.2.0 it stood for the contour lines too. */
    private const val KEY_SHOW_TRAILS = "show_trails"
    private const val KEY_HOUSE_NUMBERS = "house_numbers"
    private const val KEY_POI_CHANGES = "poi_changes"
    private const val KEY_MAP_LOOK = "map_look"

    /** Choices of "stop the navigation service after ... minutes without opening the app"; 0 = never. */
    val SERVICE_TIMEOUT_CHOICES_MIN = listOf(30, 60, 120, 180, 0)
    private const val SERVICE_TIMEOUT_DEFAULT_MIN = 180

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun reaction(context: Context): HeadingReaction =
        HeadingReaction.entries.firstOrNull { it.name == prefs(context).getString(KEY_REACTION, null) }
            ?: HeadingReaction.NORMAL

    fun setReaction(context: Context, value: HeadingReaction) {
        prefs(context).edit().putString(KEY_REACTION, value.name).apply()
    }

    /** How often the watch GPS asks for a fix while the screen is in ambient mode. */
    fun ambientGpsSeconds(context: Context): Int =
        prefs(context).getInt(KEY_AMBIENT_GPS_S, 10).coerceIn(AMBIENT_GPS_MIN_S, AMBIENT_GPS_MAX_S)

    fun setAmbientGpsSeconds(context: Context, seconds: Int) {
        prefs(context).edit().putInt(KEY_AMBIENT_GPS_S, seconds).apply()
    }

    /** Minutes the app may stay in the background (service running) before the service stops itself; 0 = never. */
    fun serviceTimeoutMinutes(context: Context): Int {
        val p = prefs(context)
        val minutes = if (p.contains(KEY_SERVICE_TIMEOUT_MIN)) p.getInt(KEY_SERVICE_TIMEOUT_MIN, SERVICE_TIMEOUT_DEFAULT_MIN)
        else p.getInt(KEY_SERVICE_TIMEOUT_H, SERVICE_TIMEOUT_DEFAULT_MIN / 60) * 60
        // The former 4 to 12 h are gone: the longest limit that is left, not "never".
        return minutes.takeIf { it in SERVICE_TIMEOUT_CHOICES_MIN } ?: SERVICE_TIMEOUT_DEFAULT_MIN
    }

    fun setServiceTimeoutMinutes(context: Context, minutes: Int) {
        prefs(context).edit().putInt(KEY_SERVICE_TIMEOUT_MIN, minutes).apply()
    }

    /** N/E/S/W on the compass screen; off until the wearer switches them on, then remembered. */
    fun showCardinals(context: Context): Boolean = prefs(context).getBoolean(KEY_SHOW_CARDINALS, false)

    fun setShowCardinals(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_SHOW_CARDINALS, on).apply()
    }

    /** Contour lines on the map; off by default. */
    fun showContours(context: Context): Boolean = prefs(context).getBoolean(KEY_SHOW_CONTOURS, showTrails(context))

    /** Marked trails on the map; off by default. */
    fun showTrails(context: Context): Boolean = prefs(context).getBoolean(KEY_SHOW_TRAILS, false)

    fun setTerrain(context: Context, contours: Boolean, trails: Boolean) {
        prefs(context).edit().putBoolean(KEY_SHOW_CONTOURS, contours).putBoolean(KEY_SHOW_TRAILS, trails).apply()
    }

    /** House numbers on the day map; off by default, they crowd the small screen. */
    fun showHouseNumbers(context: Context): Boolean = prefs(context).getBoolean(KEY_HOUSE_NUMBERS, false)

    fun setShowHouseNumbers(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_HOUSE_NUMBERS, on).apply()
    }

    /**
     * Points of interest on the day map. Only the differences from [PoiType.DEFAULT] are kept, so types
     * that a later version adds come as they are meant to.
     */
    fun shownPois(context: Context): Set<PoiType> {
        val changed = prefs(context).getStringSet(KEY_POI_CHANGES, null).orEmpty()
        return PoiType.entries.filter { (it.name in changed) != it.onByDefault }.toSet()
    }

    fun setShownPois(context: Context, shown: Set<PoiType>) {
        val changed = PoiType.entries.filter { (it in shown) != it.onByDefault }.map { it.name }.toSet()
        prefs(context).edit().putStringSet(KEY_POI_CHANGES, changed).apply()
    }

    fun mapLook(context: Context): MapLook =
        MapLook.entries.firstOrNull { it.name == prefs(context).getString(KEY_MAP_LOOK, null) } ?: MapLook.CLASSIC

    fun setMapLook(context: Context, value: MapLook) {
        prefs(context).edit().putString(KEY_MAP_LOOK, value.name).apply()
    }

    /** Compass mode at full rate also with the display off (see CompassFullRate); off by default. */
    fun forceCompassAccuracy(context: Context): Boolean = prefs(context).getBoolean(KEY_FORCE_COMPASS, false)

    fun setForceCompassAccuracy(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_FORCE_COMPASS, on).apply()
    }
}
