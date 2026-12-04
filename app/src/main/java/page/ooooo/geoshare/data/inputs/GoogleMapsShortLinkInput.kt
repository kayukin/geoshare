package page.ooooo.geoshare.data.inputs

import android.content.res.Resources
import io.ktor.client.plugins.cookies.ConstantCookiesStorage
import io.ktor.http.Cookie
import kotlinx.collections.immutable.persistentListOf
import page.ooooo.geoshare.R
import page.ooooo.geoshare.data.GoogleMapsPlaceCacheRepository
import page.ooooo.geoshare.data.GoogleMapsUrlAnalyzer
import page.ooooo.geoshare.data.NoopGoogleMapsPlaceCacheRepository
import page.ooooo.geoshare.data.geo.GCJ02MainlandChinaPoint
import page.ooooo.geoshare.data.geo.Point
import page.ooooo.geoshare.data.geo.Source
import page.ooooo.geoshare.data.log.Log
import page.ooooo.geoshare.data.network.FetchTools
import page.ooooo.geoshare.data.network.GoogleMapsRedirectResolver
import page.ooooo.geoshare.data.toGoogleMapsPoint
import page.ooooo.geoshare.data.uri.Uri
import page.ooooo.geoshare.data.uri.UriQuote
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GoogleMapsShortLinkInput @Inject constructor(
    private val googleMapsUriInput: dagger.Lazy<GoogleMapsUriInput>,
    private val redirectResolver: GoogleMapsRedirectResolver,
    private val log: Log,
    private val uriQuote: UriQuote,
    private val googleMapsPlaceCacheRepository: GoogleMapsPlaceCacheRepository = NoopGoogleMapsPlaceCacheRepository,
) : BasicOnlineInput, Input.HasPattern, Input.HasRandomSource {
    override fun getName(resources: Resources) = resources.getString(R.string.input_google_maps_short_link_name)
    override val group = GoogleMapsInputGroup
    override val changelog = persistentListOf(
        InputChangelogItem.Url(10, "https://g.co/kgs"),
        InputChangelogItem.Url(5, "https://app.goo.gl/maps"),
        InputChangelogItem.Url(5, "https://goo.gl/maps"),
        InputChangelogItem.Url(5, "https://maps.app.goo.gl"),
    )

    override val pattern = Regex("""((?:https?://)?(?:(?:maps\.)?(?:app\.)?goo\.gl|g\.co)/[/A-Za-z0-9_-]+)""")

    override suspend fun parse(match: String, resources: Resources, fetchTools: FetchTools): ParseResult {
        googleMapsPlaceCacheRepository
            .find(listOf(match))
            ?.toGoogleMapsPoint()
            ?.let { cachedPoint ->
                return parseResult {
                    points = persistentListOf(cachedPoint)
                }
            }

        val resolvedUrl = redirectResolver.resolve(match)
        val linkParam = try {
            Uri.parse(resolvedUrl, uriQuote).queryParams["link"]?.firstOrNull()
        } catch (_: RuntimeException) {
            null
        }
        val finalUrl = linkParam?.takeIf { it.isNotEmpty() } ?: resolvedUrl
        log.d(TAG, "Resolved Google Maps short link")

        val placeInfo = GoogleMapsUrlAnalyzer.analyze(finalUrl, uriQuote)
        if (placeInfo.isPlaceUrl) {
            val urls = listOf(match, finalUrl)
            val cachedPoint = googleMapsPlaceCacheRepository
                .find(urls, placeInfo)
                ?.toGoogleMapsPoint()
            if (cachedPoint != null) {
                googleMapsPlaceCacheRepository.save(urls, cachedPoint)
                return parseResult {
                    points = persistentListOf(cachedPoint)
                }
            }
            if (placeInfo.hasCoordinates) {
                val point = GCJ02MainlandChinaPoint(
                    lat = placeInfo.latitude,
                    lon = placeInfo.longitude,
                    z = placeInfo.zoom,
                    name = placeInfo.placeName,
                    placeId = placeInfo.placeId,
                    source = Source.URI,
                )
                googleMapsPlaceCacheRepository.save(urls, point)
                return parseResult {
                    points = persistentListOf(point)
                }
            }
        }

        return parseResult {
            next = MatchedInput(googleMapsUriInput.get(), finalUrl)
        }
    }

    override fun genRandomSource(point: Point) = "https://maps.app.goo.gl/Q6ZugPBVWvuiVb8e8"

    override fun toString() = "GoogleMapsShortLinkInput"

    companion object {
        private const val TAG = "GoogleMapsShortLinkInput"

        // Bypass consent page https://stackoverflow.com/a/78115353
        val COOKIES = ConstantCookiesStorage(
            Cookie(
                name = "CONSENT",
                value = "PENDING+987",
                domain = "www.google.com",
            ),
            Cookie(
                name = "SOCS",
                value = "CAESHAgBEhJnd3NfMjAyMzA4MTAtMF9SQzIaAmRlIAEaBgiAo_CmBg",
                domain = "www.google.com",
            ),
        )
    }
}
