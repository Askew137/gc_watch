package com.askew137.gcwatch.wear.gnss

/**
 * Location-compatible data class emitted by both [HardwareGnssManager] and [PhoneGnssReceiver].
 *
 * @param lat        WGS-84 latitude in degrees.
 * @param lon        WGS-84 longitude in degrees.
 * @param bearingDeg Bearing in degrees (0-360), NaN if unavailable.
 * @param accuracyM  Horizontal accuracy in metres, NaN if unknown.
 * @param accuracyEstimated [accuracyM] is our own estimate ([SatelliteAccuracy]), the watch did not tell it.
 * @param speedMps   Speed in m/s, NaN if unavailable.
 */
data class WatchLocation(
    val lat: Double,
    val lon: Double,
    val bearingDeg: Float,
    val accuracyM: Float,
    val speedMps: Float,
    val accuracyEstimated: Boolean = false,
    /** When the fix was taken (wall clock, ms). */
    val timeMs: Long = System.currentTimeMillis(),
) {
    companion object {
        /** Does the watch really know how accurate [loc] is? */
        fun hasRealAccuracy(loc: android.location.Location) =
            loc.hasAccuracy() && loc.accuracy != SatelliteAccuracy.PLACEHOLDER_M

        /** [estimate] stands in for the accuracy when the watch does not tell it. */
        fun fromAndroidLocation(loc: android.location.Location, estimate: Float?) = WatchLocation(
            lat = loc.latitude,
            lon = loc.longitude,
            bearingDeg = if (loc.hasBearing()) loc.bearing else Float.NaN,
            accuracyM = if (hasRealAccuracy(loc)) loc.accuracy else estimate ?: Float.NaN,
            speedMps = if (loc.hasSpeed()) loc.speed else Float.NaN,
            accuracyEstimated = !hasRealAccuracy(loc),
            timeMs = System.currentTimeMillis(),
        )
    }
}
