package com.askew137.gcwatch.wear.gnss

import android.Manifest
import android.content.Context
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.annotation.RequiresPermission
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import timber.log.Timber

/**
 * Streams GPS fixes directly from [LocationManager.GPS_PROVIDER], bypassing Fused Location.
 * Uses 1-second interval when active.
 */
class HardwareGnssManager(private val context: Context) {

    @RequiresPermission(Manifest.permission.ACCESS_FINE_LOCATION)
    fun locationFlow(intervalMs: Long = 1_000L): Flow<WatchLocation> = callbackFlow {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

        // Listened to only when the watch does not tell the accuracy itself, and only at the full rate: with the
        // screen off nobody reads the number, and the status would wake the watch every second.
        var satellites = emptyList<SatelliteAccuracy.Satellite>()
        var statusCallback: GnssStatus.Callback? = null
        fun watchSatellites() {
            if (statusCallback != null || intervalMs > 1_000L) return
            val callback = object : GnssStatus.Callback() {
                override fun onSatelliteStatusChanged(status: GnssStatus) {
                    satellites = SatelliteAccuracy.satellitesOf(status)
                }
            }
            try {
                lm.registerGnssStatusCallback(callback, Handler(Looper.getMainLooper()))
                statusCallback = callback
                Timber.i("HardwareGnssManager: the watch does not tell the accuracy, estimating it from satellites")
            } catch (e: SecurityException) {
                Timber.e(e, "HardwareGnssManager: no permission for the satellite status")
            }
        }

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                if (!WatchLocation.hasRealAccuracy(location)) watchSatellites()
                trySend(WatchLocation.fromAndroidLocation(location, SatelliteAccuracy.horizontalMeters(satellites))).isSuccess
            }

            @Deprecated("Kept for API < 29 compat")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) {
                Timber.w("GPS provider disabled: %s", provider)
            }
        }

        if (!lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            Timber.w("GPS_PROVIDER is disabled on this device")
        }

        try {
            lm.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                intervalMs,
                /*minDistanceM=*/ 0f,
                listener
            )
            Timber.d("HardwareGnssManager: registered listener, interval=%dms", intervalMs)
        } catch (e: SecurityException) {
            Timber.e(e, "ACCESS_FINE_LOCATION not granted")
            close(e)
        }

        awaitClose {
            lm.removeUpdates(listener)
            statusCallback?.let { lm.unregisterGnssStatusCallback(it) }
            Timber.d("HardwareGnssManager: unregistered listener")
        }
    }
}
