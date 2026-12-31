package com.askew137.gcwatch.core.communication

import com.askew137.gcwatch.core.communication.MapRenameSync.Rename
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MapRenameSyncTest {
    @Test
    fun carriesBothNames() {
        val rename = Rename("Czech-Republic_oam.osm.map", "Česko 2026.map")
        assertEquals(rename, MapRenameSync.decode(MapRenameSync.encode(rename)))
    }

    @Test
    fun refusesAnythingThatIsNotAPlainMapName() {
        for (bad in listOf("", "a.map", "a.map|b.txt", "../a.map|b.map", "a.map|x/b.map", "a.map|b.map|c.map")) {
            assertNull(bad, MapRenameSync.decode(bad.toByteArray()))
        }
    }
}
