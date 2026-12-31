package com.askew137.gcwatch.wear.map

import android.content.Context
import com.askew137.gcwatch.core.communication.MapNames
import com.askew137.gcwatch.wear.WearApplication
import com.askew137.gcwatch.wear.ui.map.MapSelectionPrefs
import kotlinx.coroutines.flow.update
import timber.log.Timber
import java.io.File

object WatchMaps {
    /**
     * Renames a map together with its tick in the menu; an open map screen rereads both. Returns the new file
     * name, or null when there is no such map, the name cannot be used or another map has it.
     */
    fun rename(context: Context, name: String, typed: String): String? {
        val file = File(context.filesDir, "maps/$name").takeIf { it.isFile } ?: return null
        val renamed = MapNames.rename(file, typed)?.name ?: return null
        val selected = MapSelectionPrefs.selectedNames(context)
        if (name in selected) {
            MapSelectionPrefs.save(context, MapSelectionPrefs.automatic(context), selected - name + renamed)
        }
        (context.applicationContext as WearApplication).mapsRevision.update { it + 1 }
        Timber.i("WatchMaps: renamed %s to %s", name, renamed)
        return renamed
    }
}
