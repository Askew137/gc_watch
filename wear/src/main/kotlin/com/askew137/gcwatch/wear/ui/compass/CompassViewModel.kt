package com.askew137.gcwatch.wear.ui.compass

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.askew137.gcwatch.wear.ui.HeadingReaction
import com.askew137.gcwatch.wear.ui.UiPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import timber.log.Timber

/**
 * ViewModel for the compass screen.
 * Fuses [Sensor.TYPE_ROTATION_VECTOR] via [SensorManager.getRotationMatrix] +
 * [SensorManager.getOrientation] to produce [azimuthDeg].
 */
class CompassViewModel : ViewModel() {

    private val _azimuthDeg = MutableStateFlow(0f)
    val azimuthDeg: StateFlow<Float> = _azimuthDeg.asStateFlow()

    /** True once the sensor has delivered a heading (so the map does not draw a bogus north cone). */
    private val _hasHeading = MutableStateFlow(false)
    val hasHeading: StateFlow<Boolean> = _hasHeading.asStateFlow()

    private var sensorManager: SensorManager? = null
    private var sensorListener: SensorEventListener? = null
    private var appContext: Context? = null

    // Several screens (map cone, compass) share one registration; the sensor runs while any needs it.
    private var users = 0
    /** How many of them are the compass screen: while there is one, the sensor runs at full rate. */
    private var preciseUsers = 0
    private var reaction = HeadingReaction.NORMAL
    private var smoothed: Float? = null

    /** Magnetic declination (east positive): the rotation vector points to MAGNETIC north, the map and bearings use true north. */
    @Volatile private var declinationDeg = 0f
    private var declinationAt: Pair<Double, Double>? = null

    /** Updates the declination for the wearer's position (cheap; recomputed only after moving some kilometres). */
    fun updateDeclination(lat: Double, lon: Double) {
        val last = declinationAt
        if (last != null && Math.abs(last.first - lat) < 0.05 && Math.abs(last.second - lon) < 0.05) return
        declinationAt = lat to lon
        declinationDeg = android.hardware.GeomagneticField(lat.toFloat(), lon.toFloat(), 0f, System.currentTimeMillis()).declination
    }

    private val rotationMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)

    /**
     * Call when a screen needs the heading; pair with [stopSensor] with the same [precise].
     * [precise] (compass screen): full rate and hardly any smoothing, whatever the cone setting says.
     */
    fun startSensor(context: Context, precise: Boolean = false) {
        appContext = context.applicationContext
        val becamePrecise = precise && preciseUsers++ == 0
        if (users++ == 0) {
            reaction = UiPrefs.reaction(context)
            register()
        } else if (becamePrecise) {
            reregister()
        }
    }

    fun stopSensor(precise: Boolean = false) {
        if (users == 0) return
        val leftPrecise = precise && preciseUsers > 0 && --preciseUsers == 0
        if (--users == 0) unregister() else if (leftPrecise) reregister()
    }

    /** Same sensor, other rate: keeps the last heading, so nothing blinks. */
    private fun reregister() {
        sensorListener?.let { sensorManager?.unregisterListener(it) }
        sensorListener = null
        register()
    }

    /** Changes how fast the heading follows the wrist; applies immediately if the sensor runs. */
    fun setReaction(value: HeadingReaction) {
        reaction = value
        appContext?.let { UiPrefs.setReaction(it, value) }
        if (users > 0) reregister()
    }

    private fun register() {
        val context = appContext ?: return
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        sensorManager = sm
        val rotationSensor = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (rotationSensor == null) {
            Timber.w("CompassViewModel: TYPE_ROTATION_VECTOR not available")
            return
        }
        val precise = preciseUsers > 0
        val rate = if (precise) PRECISE_PERIOD_US else reaction.sensorDelay
        val smoothing = if (precise) PRECISE_SMOOTHING else reaction.smoothing
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.sensor.type != Sensor.TYPE_ROTATION_VECTOR) return
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                SensorManager.getOrientation(rotationMatrix, orientationAngles)
                val raw = (Math.toDegrees(orientationAngles[0].toDouble()).toFloat() + declinationDeg + 720f) % 360f
                val previous = smoothed
                val next = if (previous == null || smoothing >= 1f) {
                    raw
                } else {
                    // Low-pass over the shortest way round the circle (359 -> 1 must not swing through 180).
                    var diff = raw - previous
                    if (diff > 180f) diff -= 360f
                    if (diff < -180f) diff += 360f
                    (previous + smoothing * diff + 360f) % 360f
                }
                smoothed = next
                _azimuthDeg.value = next
                _hasHeading.value = true
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sm.registerListener(listener, rotationSensor, rate)
        sensorListener = listener
        Timber.d("CompassViewModel: sensor registered (%s)", if (precise) "compass, full rate" else reaction.name)
    }

    private fun unregister() {
        sensorListener?.let { sensorManager?.unregisterListener(it) }
        sensorListener = null
        smoothed = null
        _hasHeading.value = false
        Timber.d("CompassViewModel: sensor unregistered")
    }

    /**
     * Reads the current heading once (first rotation-vector sample) and unregisters again,
     * so the map screen does not need to keep the sensor running. Returns null if the
     * sensor is unavailable or no sample arrives within [timeoutMs].
     */
    suspend fun readAzimuthOnce(context: Context, timeoutMs: Long = 1_500L): Float? {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) ?: return null
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                val matrix = FloatArray(9)
                val angles = FloatArray(3)
                val listener = object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent) {
                        SensorManager.getRotationMatrixFromVector(matrix, event.values)
                        SensorManager.getOrientation(matrix, angles)
                        val az = (Math.toDegrees(angles[0].toDouble()).toFloat() + declinationDeg + 720f) % 360f
                        sm.unregisterListener(this)
                        if (cont.isActive) cont.resume(az)
                    }

                    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
                }
                sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
                cont.invokeOnCancellation { sm.unregisterListener(listener) }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        unregister()
    }

    companion object {
        /** 100 samples a second: above what the display can draw, below Android's 200 Hz permission limit. */
        internal const val PRECISE_PERIOD_US = 10_000
        /** Only takes the jitter off (time constant about 40 ms at that rate). */
        private const val PRECISE_SMOOTHING = 0.25f
    }
}
