package page.ooooo.geoshare.data.state

import android.content.res.Resources
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import page.ooooo.geoshare.R
import page.ooooo.geoshare.data.CachedConversion
import page.ooooo.geoshare.data.di.FakeConversionCacheRepository
import page.ooooo.geoshare.data.di.FakeGoogleMapsPlaceCacheRepository
import page.ooooo.geoshare.data.di.FakeInputRepository
import page.ooooo.geoshare.data.geo.GCJ02MainlandChinaPoint
import page.ooooo.geoshare.data.geo.Source
import page.ooooo.geoshare.data.geo.WGS84Point
import page.ooooo.geoshare.data.inputs.MatchedInput
import page.ooooo.geoshare.data.log.FakeLog

class SourceReceivedTest {
    private val resources: Resources = mock {
        on { getString(R.string.conversion_failed_missing_url) } doReturn "Missing URL"
        on { getString(R.string.conversion_failed_unsupported_service) } doReturn "Unsupported map service"
    }
    private val conversionCacheRepository = FakeConversionCacheRepository()
    private val googleMapsPlaceCacheRepository = FakeGoogleMapsPlaceCacheRepository()
    private val stateContext: ConversionStateContext = mock {
        on { inputs } doReturn listOf(
            FakeInputRepository.geoUriInput,
            FakeInputRepository.googleMapsShortLinkInput,
            FakeInputRepository.osmAndUriInput,
        )
        on { this@on.resources } doReturn resources
        on { this@on.log } doReturn FakeLog
        on { this@on.conversionCacheRepository } doReturn conversionCacheRepository
        on { this@on.googleMapsPlaceCacheRepository } doReturn googleMapsPlaceCacheRepository
    }

    @Test
    fun transition_whenSourceIsEmpty_returnsConversionFailed() = runTest {
        val source = ""
        val state = SourceReceived("")
        assertEquals(
            ConversionFailed(source, resources.getString(R.string.conversion_failed_missing_url)),
            state.transition(stateContext),
        )
    }

    @Test
    fun transition_whenSourceIsGeoUri_returnsInputFound() = runTest {
        val source = "geo:1,2?q="
        val state = SourceReceived(source)
        assertEquals(
            InputMatched(
                source, MatchedInput(FakeInputRepository.geoUriInput, source), permission = null
            ),
            state.transition(stateContext),
        )
    }

    @Test
    fun transition_whenSourceHasUriInTheMiddle_returnsInputFound() = runTest {
        val source = "FOO\nhttps://www.osmand.net/foo\nBAR"
        val match = "https://www.osmand.net/foo"
        val state = SourceReceived(source)
        assertEquals(
            InputMatched(
                source, MatchedInput(FakeInputRepository.osmAndUriInput, match), permission = null
            ),
            state.transition(stateContext),
        )
    }

    @Test
    fun transition_whenSourceMatchesAnInput_returnsInputFound() = runTest {
        val source = "https://www.osmand.net/foo"
        val state = SourceReceived(source)
        assertEquals(
            InputMatched(
                source, MatchedInput(FakeInputRepository.osmAndUriInput, source), permission = null
            ),
            state.transition(stateContext),
        )
    }

    @Test
    fun transition_whenGoogleMapsPlaceIsCached_returnsConversionSucceeded() = runTest {
        val source = "https://maps.app.goo.gl/foo"
        googleMapsPlaceCacheRepository.save(
            urls = listOf(source),
            point = WGS84Point(1.0, 2.0, source = Source.API),
        )
        val matchedInput = MatchedInput(FakeInputRepository.googleMapsShortLinkInput, source)
        assertEquals(
            ConversionSucceeded(
                source,
                matchedInput,
                persistentListOf(GCJ02MainlandChinaPoint(1.0, 2.0, source = Source.API)),
            ),
            SourceReceived(source).transition(stateContext),
        )
    }

    @Test
    fun transition_whenSourceIsCached_returnsConversionSucceeded() = runTest {
        val source = "https://maps.app.goo.gl/foo"
        val matchedInput = MatchedInput(FakeInputRepository.googleMapsShortLinkInput, source)
        val points = persistentListOf(WGS84Point(1.0, 2.0, source = Source.API))
        conversionCacheRepository.entries[source] = CachedConversion(matchedInput, points)
        val state = SourceReceived(source)
        assertEquals(
            ConversionSucceeded(source, matchedInput, points),
            state.transition(stateContext),
        )
    }

    @Test
    fun transition_whenSourceDoesNotMatchAnyInput_returnsConversionFailed() = runTest {
        val source = "https://maps.example.com/foo"
        val state = SourceReceived(source)
        assertEquals(
            ConversionFailed(
                source,
                resources.getString(R.string.conversion_failed_unsupported_service)
            ),
            state.transition(stateContext),
        )
    }
}
