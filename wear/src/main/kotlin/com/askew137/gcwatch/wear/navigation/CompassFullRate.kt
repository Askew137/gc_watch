package com.askew137.gcwatch.wear.navigation

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.PowerManager
import com.askew137.gcwatch.wear.WearApplication
import com.askew137.gcwatch.wear.ui.UiPrefs
import com.askew137.gcwatch.wear.ui.compass.CompassViewModel
import timber.log.Timber

/**
 * "Force maximum accuracy in compass mode" (menu, off by default): while the compass is the open screen, the
 * GPS stays at one fix a second and the rotation sensor at full rate also with the display off, so the arrow and
 * the distance are right the moment the wrist is raised. Costs battery: the processor is not allowed to sleep.
 *
 * It ends when the compass is left, the app is quit, or (app in the background) the navigation service stops -
 * including its "after N hours" timeout. Lives outside the UI because Compose does not recompose while the
 * activity is stopped. Call everything from the main thread.
 */
class CompassFullRate(private val app: WearApplication) {

    private var compassOpen = false
    private var uiVisible = false
    private var serviceRunning = false
    private var active = false

    private val wakeLock by lazy {
        app.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "gcwatch:compass")
            .apply { setReferenceCounted(false) }
    }

    /** Only keeps the sensor fusion running; the compass screen reads the heading with its own listener. */
    private val keepAlive = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) = Unit
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    fun setCompassOpen(value: Boolean) { compassOpen = value; update() }

    fun setUiVisible(value: Boolean) { uiVisible = value; update() }

    fun setServiceRunning(value: Boolean) { serviceRunning = value; update() }

    private fun update() {
        val wanted = compassOpen && (uiVisible || serviceRunning) && UiPrefs.forceCompassAccuracy(app)
        if (wanted == active) return
        active = wanted
        Timber.i("CompassFullRate: %s", if (wanted) "on" else "off")
        app.gnssRepository.setFullRate(wanted)
        val sensors = app.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        if (wanted) {
            wakeLock.acquire(MAX_HOLD_MS)
            sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)?.let {
                sensors.registerListener(keepAlive, it, CompassViewModel.PRECISE_PERIOD_US)
            }
        } else {
            sensors.unregisterListener(keepAlive)
            if (wakeLock.isHeld) wakeLock.release()
        }
    }

    private companion object {
        /** Safety net only: the longest service timeout in the menu. */
        const val MAX_HOLD_MS = 12 * 3_600_000L
    }
}
