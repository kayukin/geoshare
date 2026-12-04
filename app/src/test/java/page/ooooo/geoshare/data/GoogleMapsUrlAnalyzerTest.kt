package page.ooooo.geoshare.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import page.ooooo.geoshare.data.uri.FakeUriQuote

class GoogleMapsUrlAnalyzerTest {
    @Test
    fun analyze_extractsObjectCoordinatesAndIdentifiers() {
        val info = GoogleMapsUrlAnalyzer.analyze(
            url = "https://www.google.com/maps/place/Futo%C5%A1ka+pijaca/@45.2426776,19.8187811,15z/data=!4m6!3m5!1s0x475b10419f0f5633:0xd5e2b908a4228632!8m2!3d45.2530518!4d19.8371623!16s%2Fg%2F11h1v5psg",
            uriQuote = FakeUriQuote,
        )
        assertTrue(info.isGoogleMapsUrl)
        assertTrue(info.isPlaceUrl)
        assertEquals(45.2530518, info.latitude!!, 0.0000001)
        assertEquals(19.8371623, info.longitude!!, 0.0000001)
        assertEquals(15.0, info.zoom!!, 0.0)
        assertEquals("0x475b10419f0f5633:0xd5e2b908a4228632", info.cid)
        assertEquals("g/11h1v5psg", info.featureId)
        assertEquals("Futoška pijaca", info.placeName)
    }

    @Test
    fun analyze_ignoresMapCenterCoordinates() {
        val info = GoogleMapsUrlAnalyzer.analyze(
            url = "https://www.google.com/maps/place/Berlin,+Germany/@52.5067296,13.2599309,11z/",
            uriQuote = FakeUriQuote,
        )
        assertTrue(info.isGoogleMapsUrl)
        assertNull(info.latitude)
        assertNull(info.longitude)
        assertEquals("Berlin, Germany", info.placeName)
    }

    @Test
    fun analyze_whenCoordinatesAreOutOfRange_returnsNoCoordinates() {
        val info = GoogleMapsUrlAnalyzer.analyze(
            url = "https://www.google.com/maps/place/Foo/data=!3d91!4d181",
            uriQuote = FakeUriQuote,
        )
        assertNull(info.latitude)
        assertNull(info.longitude)
    }

    @Test
    fun analyze_extractsPlaceIdFromQuery() {
        val info = GoogleMapsUrlAnalyzer.analyze(
            url = "https://www.google.com/maps/search/?api=1&query=foo&query_place_id=ChIJKxjxuaNqkFQR3CK6O1HNNqY",
            uriQuote = FakeUriQuote,
        )
        assertEquals("ChIJKxjxuaNqkFQR3CK6O1HNNqY", info.placeId)
    }

    @Test
    fun analyze_whenPlaceNameIsCoordinates_returnsNoPlaceName() {
        val info = GoogleMapsUrlAnalyzer.analyze(
            url = "https://www.google.com/maps/search/39.920439,+116.331538?entry=tts",
            uriQuote = FakeUriQuote,
        )
        assertTrue(info.isPlaceUrl)
        assertNull(info.placeName)
    }

    @Test
    fun analyze_directionsUrl_isNotPlaceUrl() {
        val info = GoogleMapsUrlAnalyzer.analyze(
            url = "https://www.google.com/maps/dir/A/B/@1.0,2.0,3z/data=!3d1.0!4d2.0",
            uriQuote = FakeUriQuote,
        )
        assertTrue(info.isGoogleMapsUrl)
        assertFalse(info.isPlaceUrl)
    }

    @Test
    fun analyze_whenUrlIsNotGoogleMaps_returnsEmptyInfo() {
        val info = GoogleMapsUrlAnalyzer.analyze(
            url = "https://www.example.com/maps/place/Foo/@1,2,3z",
            uriQuote = FakeUriQuote,
        )
        assertFalse(info.isGoogleMapsUrl)
    }
}
