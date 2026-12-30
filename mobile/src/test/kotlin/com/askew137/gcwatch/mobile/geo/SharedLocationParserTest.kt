package com.askew137.gcwatch.mobile.geo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedLocationParserTest {

    private fun assertPosition(lat: Double, lon: Double, actual: SharedPosition?, approximate: Boolean = false) {
        assertNotNull(actual)
        assertEquals(lat, actual!!.lat, 1e-5)
        assertEquals(lon, actual.lon, 1e-5)
        assertEquals(approximate, actual.approximate)
    }

    @Test fun geocachingFormat() {
        assertPosition(50.66, 14.04, SharedLocationParser.fromText("N 50° 39.600 E 014° 02.400"))
        assertPosition(50.66, 14.04, SharedLocationParser.fromText("Final: N50 39.600, E014 02.400 (bring a pen)"))
        assertPosition(-33.5, -70.25, SharedLocationParser.fromText("S 33° 30.000 W 070° 15.000"))
    }

    @Test fun otherWrittenFormats() {
        assertPosition(50.087500, 14.421389, SharedLocationParser.fromText("50°05'15.0\"N 14°25'17.0\"E"))
        assertPosition(50.0875, 14.4213, SharedLocationParser.fromText("50.0875000N, 14.4213000E"))
        assertPosition(50.0875, 14.4213, SharedLocationParser.fromText("N 50.0875, E 14.4213"))
        assertPosition(50.0875, 14.4213, SharedLocationParser.fromText("Dropped pin\n50.08750, 14.42130"))
    }

    @Test fun addressesAndLinksAreNotCoordinates() {
        assertNull(SharedLocationParser.fromText("Dlouhá 12, 14, 400 01 Ústí nad Labem"))
        assertNull(SharedLocationParser.fromText("https://example.com/?a=50.12345,14.12345"))
        assertNull(SharedLocationParser.fromText("95.00000, 14.00000"))
    }

    @Test fun googleLinks() {
        // !3d!4d is the place, @ only the middle of the screen
        assertPosition(
            50.6611, 14.0531,
            SharedLocationParser.fromUrl("https://www.google.com/maps/place/Vetruse/@50.65,14.0,15z/data=!3m1!8m2!3d50.6611!4d14.0531!16s"),
        )
        assertPosition(50.1, 14.4, SharedLocationParser.fromUrl("https://maps.google.com/?q=50.1,14.4"))
        assertPosition(50.1, 14.4, SharedLocationParser.fromUrl("https://www.google.com/maps/search/50.1,+14.4?entry=tts"))
        assertPosition(50.1, 14.4, SharedLocationParser.fromUrl("https://www.google.com/maps/search/?api=1&query=50.1%2C14.4"))
        assertPosition(50.65, 14.0, SharedLocationParser.fromUrl("https://www.google.cz/maps/@50.65,14.0,15z"), approximate = true)
        assertNull(SharedLocationParser.fromUrl("https://maps.app.goo.gl/AbCdEf123"))
        assertNull(SharedLocationParser.fromUrl("https://www.google.com/maps?q=Vetruse,+Usti&ftid=0x1:0x2"))
    }

    @Test fun mapyLinks() {
        // id and center are lon,lat; x is the longitude
        assertPosition(50.08, 14.4, SharedLocationParser.fromUrl("https://mapy.com/en/zakladni?source=coor&id=14.4%2C50.08&x=14.0&y=50.0&z=15"))
        assertPosition(50.08, 14.42, SharedLocationParser.fromUrl("https://mapy.com/fnc/v1/showmap?mapset=outdoor&center=14.42,50.08&zoom=17&marker=true"))
        assertPosition(50.09, 14.399, SharedLocationParser.fromUrl("https://mapy.cz/turisticka?source=base&id=1833127&x=14.3990&y=50.0900&z=14"), approximate = true)
        assertNull(SharedLocationParser.fromUrl("https://mapy.com/s/demozonevo"))
    }

    @Test fun onlyMapHostsAreTrusted() {
        assertTrue(SharedLocationParser.isGoogle("www.google.co.uk"))
        assertTrue(SharedLocationParser.isMapy("en.mapy.com"))
        assertFalse(SharedLocationParser.isGoogle("google.evil.example"))
        assertFalse(SharedLocationParser.isGoogle("www.google.com.evil.example"))
        assertFalse(SharedLocationParser.isMapy("notmapy.com"))
        assertNull(SharedLocationParser.fromUrl("https://evil.example/?q=50.1,14.4"))
    }

    /** What Google Maps 26.14 really shares for a dropped pin: the subject is the only readable part. */
    @Test fun googleDroppedPin() {
        val subject = "50°39'23.4\"N 14°03'11.2\"E"
        assertPosition(50.6565, 14.053111, SharedLocationParser.fromText(subject))
        assertEquals("", SharedLocationParser.label(subject, "https://goo.gl/maps/ZCpX7pV5Snm7bycCA", null))
    }

    /** A named place as Google Maps 26.14 shares it (maps.app.goo.gl), and the embed page it is looked up in. */
    @Test fun googleNamedPlace() {
        val address = "https://www.google.com/maps/place/V%C4%9Btru%C5%A1e,+400+01/data=!4m2!3m1!1s0x470984a621c8bced:0x77900effb863ea28!18m1!1e1?entry=gps"
        assertNull(SharedLocationParser.fromUrl(address))
        val place = SharedLocationParser.placeIn(address)!!
        assertEquals("https://www.google.com/maps?cid=8615402578632763944&output=embed", place.lookupUrl)
        val page = """[[[10117.9,14.0,50.6],null],[["0x470984a621c8bced:0x77900effb863ea28","Větruše, 400 01",[50.655,14.039722]],"Větruše"]]"""
        assertPosition(50.655, 14.039722, SharedLocationParser.fromPlacePage(page, place))
        assertNull(SharedLocationParser.fromPlacePage(page.replace("0x77900effb863ea28", "0x1"), place))
        assertNull(SharedLocationParser.placeIn("https://evil.example/?ftid=0x1:0x2"))
    }

    @Test fun labels() {
        assertEquals("Větruše", SharedLocationParser.label(null, "Větruše\nhttps://maps.app.goo.gl/x", null))
        assertEquals("Lookout", SharedLocationParser.label("Lookout", "https://mapy.com/s/x", null))
        assertEquals("Vetruse Tower", SharedLocationParser.label(null, "50.08750, 14.42130", "https://www.google.com/maps/place/Vetruse+Tower/@1,2"))
        assertEquals("", SharedLocationParser.label(null, "https://mapy.com/s/x", null))
    }
}
