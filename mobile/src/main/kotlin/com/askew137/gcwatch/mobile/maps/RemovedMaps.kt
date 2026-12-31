package com.askew137.gcwatch.mobile.maps

import android.content.Context

/**
 * Maps whose file was removed from the phone, with the routing tiles they need. The map usually lives on
 * in the watch, and its routes are still computed here on the phone, so their data must stay in sight.
 */
object RemovedMaps {
    private const val PREFS = "removed_maps"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** File name to tile names, by name. */
    fun all(context: Context): Map<String, List<String>> =
        prefs(context).all.mapNotNull { (name, tiles) ->
            (tiles as? String)?.split(',')?.filter { it.isNotEmpty() }?.takeIf { it.isNotEmpty() }?.let { name to it }
        }.sortedBy { it.first }.toMap()

    fun remember(context: Context, name: String, tiles: List<String>) {
        if (tiles.isNotEmpty()) prefs(context).edit().putString(name, tiles.joinToString(",")).apply()
    }

    /** The watch, where the map lives, calls it [newName] now. */
    fun rename(context: Context, oldName: String, newName: String) {
        val tiles = all(context)[oldName] ?: return
        forget(context, oldName)
        remember(context, newName, tiles)
    }

    fun forget(context: Context, name: String) = prefs(context).edit().remove(name).apply()
}
