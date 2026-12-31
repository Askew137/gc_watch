package com.askew137.gcwatch.core.communication

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class MapNamesTest {
    @get:Rule val folder = TemporaryFolder()

    private fun map(name: String) = File(folder.root, name).apply { writeText(name) }

    @Test
    fun acceptsWhatCanBeSentToTheWatchToo() {
        assertEquals("Česko 2026.map", MapNames.fileNameFor("  Česko 2026 "))
        assertEquals("Sasko.map", MapNames.fileNameFor("Sasko.map"))
        for (bad in listOf("", "  ", ".map", ".skryta", "a/b", "a\\b", "a|b", "a..b", "a\nb", "x".repeat(61))) {
            assertNull(bad, MapNames.fileNameFor(bad))
        }
    }

    @Test
    fun renamesAndNeverOverwritesAnotherMap() {
        val czech = map("Czech-Republic_oam.osm.map")
        assertEquals("Czech-Republic_oam.osm", MapNames.editable(czech))
        val renamed = MapNames.rename(czech, "Česko")!!
        assertEquals("Česko.map", renamed.name)
        assertEquals("Czech-Republic_oam.osm.map", renamed.readText())
        assertFalse(czech.exists())

        val german = map("Sachsen.map")
        assertNull(MapNames.rename(german, "Česko"))
        assertEquals("Czech-Republic_oam.osm.map", renamed.readText())
        assertTrue(german.exists())
        assertEquals(german, MapNames.rename(german, "Sachsen"))
    }
}
