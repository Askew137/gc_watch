package com.askew137.gcwatch.mobile.routing

import android.content.Context
import android.net.ConnectivityManager

/** True on mobile data or a metered hotspot; false on ordinary Wi-Fi and with no network at all. */
fun isMeteredConnection(context: Context): Boolean {
    val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
    return manager.activeNetwork != null && manager.isActiveNetworkMetered
}
