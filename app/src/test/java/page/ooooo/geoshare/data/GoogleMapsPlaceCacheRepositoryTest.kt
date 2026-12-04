package page.ooooo.geoshare.data

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import page.ooooo.geoshare.data.database.GoogleMapsPlaceAlias
import page.ooooo.geoshare.data.database.GoogleMapsPlaceCacheDao
import page.ooooo.geoshare.data.database.GoogleMapsPlaceCacheEntry
import page.ooooo.geoshare.data.geo.Source
import page.ooooo.geoshare.data.log.FakeLog
import page.ooooo.geoshare.data.uri.FakeUriQuote
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

class GoogleMapsPlaceCacheRepositoryTest {
    private val dao = FakeGoogleMapsPlaceCacheDao()
    private val repository = DefaultGoogleMapsPlaceCacheRepository(
        googleMapsPlaceCacheDao = dao,
        clock = Clock.System,
        uriQuote = FakeUriQuote,
        log = FakeLog,
    )
    private val url = "https://www.google.com/maps/place/Foo/data=!3d45.0!4d19.0"
    private val info = GoogleMapsPlaceInfo(
        isGoogleMapsUrl = true,
        cid = "0x475b10419f0f5633:0xd5e2b908a4228632",
        featureId = "g/11h1v5psg",
        placeId = "place-id",
    )

    @Test
    fun saveAndFind_returnsPlaceByUrl() = runTest {
        repository.save(urls = listOf(url), info = info, latitude = 45.0, longitude = 19.0, placeName = "Foo", placeId = null, source = Source.URI)
        val found = repository.find(listOf(url), info)
        assertNotNull(found)
        assertEquals(45.0, found!!.latitude!!, 0.0)
        assertEquals(19.0, found.longitude!!, 0.0)
        assertEquals("Foo", found.placeName)
    }

    @Test
    fun find_returnsPlaceByCidForAnotherUrl() = runTest {
        repository.save(urls = listOf(url), info = info, latitude = 45.0, longitude = 19.0, placeName = "Foo", placeId = null, source = Source.URI)
        val anotherUrl = "https://maps.app.goo.gl/another"
        val found = repository.find(listOf(anotherUrl), info)
        assertNotNull(found)
        assertEquals(info.cid, found!!.cid)
    }

    @Test
    fun find_returnsPlaceByFeatureIdForAnotherUrl() = runTest {
        repository.save(urls = listOf(url), info = info, latitude = 45.0, longitude = 19.0, placeName = "Foo", placeId = null, source = Source.URI)
        val found = repository.find(
            listOf("https://maps.app.goo.gl/another"),
            GoogleMapsPlaceInfo(isGoogleMapsUrl = true, featureId = info.featureId),
        )
        assertNotNull(found)
        assertEquals(info.featureId, found!!.featureId)
    }

    @Test
    fun find_whenCoordinatesAreExpired_clearsCoordinatesButKeepsIdentifiers() = runTest {
        repository.save(urls = listOf(url), info = info, latitude = 45.0, longitude = 19.0, placeName = "Foo", placeId = null, source = Source.URI)
        val entry = dao.places.values.single()
        dao.places[entry.uid] = entry.copy(
            coordinatesCreatedAt = Clock.System.now().toEpochMilliseconds() - 31.days.inWholeMilliseconds,
        )
        val found = repository.find(listOf(url), info)
        assertNotNull(found)
        assertNull(found!!.latitude)
        assertNull(found.longitude)
        assertEquals(info.cid, found.cid)
    }

    @Test
    fun find_whenAnonymousPlaceCoordinatesAreExpired_deletesPlace() = runTest {
        val anonymousInfo = GoogleMapsPlaceInfo(isGoogleMapsUrl = true)
        repository.save(urls = listOf(url), info = anonymousInfo, latitude = 45.0, longitude = 19.0, placeName = "Foo", placeId = null, source = Source.URI)
        val entry = dao.places.values.single()
        dao.places[entry.uid] = entry.copy(
            coordinatesCreatedAt = Clock.System.now().toEpochMilliseconds() - 31.days.inWholeMilliseconds,
        )
        assertNull(repository.find(listOf(url), anonymousInfo))
        assertEquals(0, dao.places.size)
    }

    @Test
    fun save_whenCoordinatesAreOutOfRange_doesNotStorePlace() = runTest {
        repository.save(urls = listOf(url), info = info, latitude = 91.0, longitude = 19.0, placeName = "Foo", placeId = null, source = Source.URI)
        assertEquals(0, dao.places.size)
    }

    @Test
    fun save_directionsUrl_doesNotCreateAlias() = runTest {
        val routeUrl = "https://www.google.com/maps/dir/A/B/@1.0,2.0,3z/data=!3d1.0!4d2.0"
        val routeInfo = GoogleMapsUrlAnalyzer.analyze(routeUrl, FakeUriQuote).copy(cid = info.cid)
        repository.save(urls = listOf(routeUrl), info = routeInfo, latitude = 1.0, longitude = 2.0, placeName = "B", placeId = null, source = Source.URI)
        assertNull(repository.find(listOf(routeUrl)))
        assertEquals(0, dao.aliases.size)
    }

    @Test
    fun clear_removesAllPlaces() = runTest {
        repository.save(urls = listOf(url), info = info, latitude = 45.0, longitude = 19.0, placeName = "Foo", placeId = null, source = Source.URI)
        repository.clear()
        assertEquals(0, dao.places.size)
        assertEquals(0, dao.aliases.size)
    }
}

private class FakeGoogleMapsPlaceCacheDao : GoogleMapsPlaceCacheDao {
    val places: MutableMap<Long, GoogleMapsPlaceCacheEntry> = mutableMapOf()
    val aliases: MutableMap<String, GoogleMapsPlaceAlias> = mutableMapOf()
    private val nextUid = AtomicLong(1)

    override suspend fun getByCid(cid: String): GoogleMapsPlaceCacheEntry? =
        places.values.firstOrNull { it.cid == cid }

    override suspend fun getByFeatureId(featureId: String): GoogleMapsPlaceCacheEntry? =
        places.values.firstOrNull { it.featureId == featureId }

    override suspend fun getByPlaceId(placeId: String): GoogleMapsPlaceCacheEntry? =
        places.values.firstOrNull { it.placeId == placeId }

    override suspend fun getByUrl(url: String): GoogleMapsPlaceCacheEntry? =
        aliases[url]?.let { places[it.placeCacheUid] }

    override suspend fun insertPlace(place: GoogleMapsPlaceCacheEntry): Long {
        val uid = if (place.uid == 0L) nextUid.getAndIncrement() else place.uid
        places[uid] = place.copy(uid = uid)
        return uid
    }

    override suspend fun updatePlace(place: GoogleMapsPlaceCacheEntry) {
        places[place.uid] = place
    }

    override suspend fun insertAlias(alias: GoogleMapsPlaceAlias) {
        aliases[alias.url] = alias
    }

    override suspend fun deleteExpiredAnonymousPlaces(threshold: Long) {
        val deletedUids = places.values
            .filter {
                it.coordinatesCreatedAt != null &&
                    it.coordinatesCreatedAt < threshold &&
                    it.cid == null &&
                    it.featureId == null &&
                    it.placeId == null
            }
            .map { it.uid }
            .toSet()
        deletedUids.forEach { places.remove(it) }
        aliases.entries.removeAll { (_, alias) -> alias.placeCacheUid in deletedUids }
    }

    override suspend fun clearExpiredCoordinates(threshold: Long) {
        places.values
            .filter { it.coordinatesCreatedAt != null && it.coordinatesCreatedAt < threshold }
            .forEach { place ->
                places[place.uid] = place.copy(
                    latitude = null,
                    longitude = null,
                    placeName = null,
                    coordinatesCreatedAt = null,
                )
            }
    }

    override suspend fun deleteAll() {
        places.clear()
        aliases.clear()
    }
}
