package com.askew137.gcwatch.wear.ui

import androidx.annotation.StringRes
import com.askew137.gcwatch.wear.R
import com.askew137.gcwatch.wear.map.MapLook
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

    /** The ambient GPS interval slider: 5 s ... 60 s in steps of 5. */
    const val AMBIENT_GPS_MIN_S = 5
    const val AMBIENT_GPS_MAX_S = 60
    const val AMBIENT_GPS_STEP_S = 5

    private const val KEY_SERVICE_TIMEOUT_H = "service_timeout_hours"
    private const val KEY_SHOW_CARDINALS = "show_cardinals"
    private const val KEY_FORCE_COMPASS = "force_compass_accuracy"
    private const val KEY_SHOW_TRAILS = "show_trails"
    private const val KEY_MAP_LOOK = "map_look"

    /** Choices of "stop the navigation service after ... hours without opening the app"; 0 = never. */
    val SERVICE_TIMEOUT_CHOICES_H = listOf(1, 2, 3, 4, 6, 8, 12, 0)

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

    /** Hours the app may stay in the background (service running) before the service stops itself; 0 = never. */
    fun serviceTimeoutHours(context: Context): Int =
        prefs(context).getInt(KEY_SERVICE_TIMEOUT_H, 3).takeIf { it in SERVICE_TIMEOUT_CHOICES_H } ?: 3

    fun setServiceTimeoutHours(context: Context, hours: Int) {
        prefs(context).edit().putInt(KEY_SERVICE_TIMEOUT_H, hours).apply()
    }

    /** N/E/S/W on the compass screen; off until the wearer switches them on, then remembered. */
    fun showCardinals(context: Context): Boolean = prefs(context).getBoolean(KEY_SHOW_CARDINALS, false)

    fun setShowCardinals(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_SHOW_CARDINALS, on).apply()
    }

    /** Contour lines and marked trails on the map; off by default. */
    fun showTrails(context: Context): Boolean = prefs(context).getBoolean(KEY_SHOW_TRAILS, false)

    fun setShowTrails(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_SHOW_TRAILS, on).apply()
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
