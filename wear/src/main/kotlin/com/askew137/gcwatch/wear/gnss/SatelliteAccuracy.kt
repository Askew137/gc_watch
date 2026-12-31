package com.askew137.gcwatch.wear.gnss

import android.location.GnssStatus
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Own estimate of the horizontal accuracy, for watches whose GPS does not tell it: the OnePlus Watch 2 gives
 * apps [PLACEHOLDER_M] with every fix. It follows from what the accuracy really depends on: how the satellites
 * are spread over the sky and how strong their signals are.
 */
object SatelliteAccuracy {

    /** The constant that stands for "unknown". */
    const val PLACEHOLDER_M = 125f

    data class Satellite(val azimuthDeg: Float, val elevationDeg: Float, val signalDbHz: Float)

    /** Error of one distance to a satellite with a perfect signal (atmosphere, orbit, reflections), in metres. */
    private const val BASE_ERROR_M = 5.0
    /** How much a weak signal adds: 22 500 m² · 10^(-dBHz / 10), a usual value for small antennas. */
    private const val NOISE_M2 = 22_500.0
    private const val BEST_M = 3.0
    private const val WORST_M = 500.0

    /** Weaker signals hardly take part in a fix; used only when the watch does not say which ones do. */
    private const val USABLE_DBHZ = 20f

    /** The satellites behind the current fix, each once (the watch receives some on two frequencies). */
    fun satellitesOf(status: GnssStatus): List<Satellite> {
        val all = (0 until status.satelliteCount)
        val used = all.filter { status.usedInFix(it) }.ifEmpty { all.filter { status.getCn0DbHz(it) >= USABLE_DBHZ } }
        return used.groupBy { status.getConstellationType(it) to status.getSvid(it) }.values.map { signals ->
            val best = signals.maxBy { status.getCn0DbHz(it) }
            Satellite(status.getAzimuthDegrees(best), status.getElevationDegrees(best), status.getCn0DbHz(best))
        }
    }

    /**
     * Radius in metres that holds the true position in about two cases of three (as Android defines accuracy),
     * null when the satellites do not give a position. Weighted least squares: the inverse of G'WG.
     */
    fun horizontalMeters(satellites: List<Satellite>): Float? {
        if (satellites.size < 4) return null
        val normal = Array(4) { DoubleArray(4) }
        for (s in if (satellites.all { it.azimuthDeg == 0f && it.elevationDeg == 0f }) spreadOut(satellites) else satellites) {
            val az = Math.toRadians(s.azimuthDeg.toDouble())
            val el = Math.toRadians(s.elevationDeg.toDouble())
            val row = doubleArrayOf(sin(az) * cos(el), cos(az) * cos(el), sin(el), 1.0)
            val weight = 1.0 / (BASE_ERROR_M * BASE_ERROR_M + NOISE_M2 * 10.0.pow(-s.signalDbHz / 10.0))
            for (i in 0..3) for (j in 0..3) normal[i][j] += weight * row[i] * row[j]
        }
        val covariance = inverse(normal) ?: return null
        val meters = sqrt(covariance[0][0] + covariance[1][1])
        return if (meters <= WORST_M) meters.coerceAtLeast(BEST_M).toFloat() else null // false for NaN too
    }

    /** The watch does not tell where the satellites are: an ordinary sky, so only their number and signals count. */
    private fun spreadOut(satellites: List<Satellite>) = satellites.mapIndexed { i, s ->
        if (i == 0) s.copy(elevationDeg = 90f) else s.copy(azimuthDeg = i * 360f / (satellites.size - 1), elevationDeg = 40f)
    }

    /** Gauss-Jordan; null for a singular matrix (all satellites in one place or line). */
    private fun inverse(matrix: Array<DoubleArray>): Array<DoubleArray>? {
        val n = matrix.size
        val m = Array(n) { i -> DoubleArray(2 * n) { j -> if (j < n) matrix[i][j] else if (j - n == i) 1.0 else 0.0 } }
        for (col in 0 until n) {
            val pivot = (col until n).maxBy { kotlin.math.abs(m[it][col]) }
            if (kotlin.math.abs(m[pivot][col]) < 1e-9) return null
            m[col] = m[pivot].also { m[pivot] = m[col] }
            val by = m[col][col]
            for (j in 0 until 2 * n) m[col][j] /= by
            for (i in 0 until n) if (i != col) {
                val factor = m[i][col]
                for (j in 0 until 2 * n) m[i][j] -= factor * m[col][j]
            }
        }
        return Array(n) { i -> m[i].copyOfRange(n, 2 * n) }
    }
}
