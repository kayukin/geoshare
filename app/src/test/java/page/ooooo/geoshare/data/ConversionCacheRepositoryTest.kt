package page.ooooo.geoshare.data

import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import page.ooooo.geoshare.data.database.ConversionCacheDao
import page.ooooo.geoshare.data.database.ConversionCacheEntry
import page.ooooo.geoshare.data.di.FakeInputRepository
import page.ooooo.geoshare.data.di.FakeUserPreferenceRepository
import page.ooooo.geoshare.data.geo.BD09MCPoint
import page.ooooo.geoshare.data.geo.GCJ02GreaterChinaAndTaiwanPoint
import page.ooooo.geoshare.data.geo.GCJ02MainlandChinaPoint
import page.ooooo.geoshare.data.geo.GCJ02Point
import page.ooooo.geoshare.data.geo.Source
import page.ooooo.geoshare.data.geo.WGS84Point
import page.ooooo.geoshare.data.inputs.MatchedInput
import page.ooooo.geoshare.data.log.FakeLog
import page.ooooo.geoshare.data.preferences.UserPreferenceValues
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes

class ConversionCacheRepositoryTest {
    private val source = "https://maps.app.goo.gl/foo"
    private val points = persistentListOf(
        WGS84Point(1.0, 2.0, z = 3.0, name = "WGS", placeId = "wgs", source = Source.API),
        GCJ02Point(4.0, 5.0, z = 6.0, name = "GCJ", placeId = "gcj", source = Source.HTML_SEMANTIC),
        GCJ02MainlandChinaPoint(7.0, 8.0, source = Source.JAVASCRIPT_STATE),
        GCJ02GreaterChinaAndTaiwanPoint(9.0, 10.0, name = "Greater China", source = Source.URI),
        BD09MCPoint(11.0, 12.0, source = Source.API),
    )
    private val matchedInput = MatchedInput(FakeInputRepository.googleMapsShortLinkInput, source)
    private val dao = FakeConversionCacheDao()
    private val log = FakeLog

    @Test
    fun get_whenCachingIsDisabled_returnsNull() = runTest {
        val repository = createRepository(caching = false)
        assertNull(repository.get(source, listOf(FakeInputRepository.googleMapsShortLinkInput)))
    }

    @Test
    fun put_whenCachingIsDisabled_doesNotStoreConversion() = runTest {
        val repository = createRepository(caching = false)
        repository.put(source, matchedInput, points)
        assertEquals(0, dao.entries.size)
    }

    @Test
    fun putAndGet_whenCachingIsEnabled_returnsConversion() = runTest {
        val repository = createRepository(caching = true)
        repository.put(source, matchedInput, points)
        assertEquals(
            CachedConversion(matchedInput, points),
            repository.get(source, listOf(FakeInputRepository.googleMapsShortLinkInput)),
        )
    }

    @Test
    fun get_whenConversionIsExpired_returnsNullAndDeletesEntry() = runTest {
        val repository = createRepository(caching = true)
        repository.put(source, matchedInput, points)
        val key = dao.entries.keys.single()
        dao.entries[key] = dao.entries.getValue(key).copy(
            createdAt = Clock.System.now().toEpochMilliseconds() - 31.minutes.inWholeMilliseconds,
        )
        assertNull(repository.get(source, listOf(FakeInputRepository.googleMapsShortLinkInput)))
        assertEquals(0, dao.entries.size)
    }

    @Test
    fun get_whenInputIsUnknown_returnsNullAndDeletesEntry() = runTest {
        val repository = createRepository(caching = true)
        repository.put(source, matchedInput, points)
        assertNull(repository.get(source, emptyList()))
        assertEquals(0, dao.entries.size)
    }

    @Test
    fun get_whenPointsAreInvalid_returnsNullAndDeletesEntry() = runTest {
        val repository = createRepository(caching = true)
        repository.put(source, matchedInput, points)
        val key = dao.entries.keys.single()
        dao.entries[key] = dao.entries.getValue(key).copy(points = "invalid")
        assertNull(repository.get(source, listOf(FakeInputRepository.googleMapsShortLinkInput)))
        assertEquals(0, dao.entries.size)
    }

    @Test
    fun clear_whenCachingIsEnabled_removesAllEntries() = runTest {
        val repository = createRepository(caching = true)
        repository.put(source, matchedInput, points)
        repository.clear()
        assertEquals(0, dao.entries.size)
    }

    private fun createRepository(caching: Boolean) = DefaultConversionCacheRepository(
        conversionCacheDao = dao,
        userPreferenceRepository = FakeUserPreferenceRepository(
            UserPreferenceValues(caching = caching, cachingTtl = 30.minutes)
        ),
        clock = Clock.System,
        log = log,
    )
}

private class FakeConversionCacheDao : ConversionCacheDao {
    val entries: MutableMap<String, ConversionCacheEntry> = mutableMapOf()
    private val nextUid = AtomicInteger(1)

    override suspend fun getByKey(key: String): ConversionCacheEntry? = entries[key]

    override suspend fun insert(entry: ConversionCacheEntry): Long {
        val uid = nextUid.getAndIncrement()
        entries[entry.key] = entry.copy(uid = uid)
        return uid.toLong()
    }

    override suspend fun deleteByKey(key: String) {
        entries.remove(key)
    }

    override suspend fun deleteOlderThan(threshold: Long) {
        entries.values.removeAll { it.createdAt < threshold }
    }

    override suspend fun deleteAll() {
        entries.clear()
    }
}
