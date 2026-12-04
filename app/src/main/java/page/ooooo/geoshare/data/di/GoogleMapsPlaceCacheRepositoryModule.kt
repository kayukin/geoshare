package page.ooooo.geoshare.data.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import page.ooooo.geoshare.data.DefaultGoogleMapsPlaceCacheRepository
import page.ooooo.geoshare.data.GoogleMapsPlaceCacheRepository
import page.ooooo.geoshare.data.GoogleMapsPlaceInfo
import page.ooooo.geoshare.data.database.GoogleMapsPlaceCacheEntry
import page.ooooo.geoshare.data.geo.Point
import page.ooooo.geoshare.data.geo.Source
import page.ooooo.geoshare.data.network.GoogleMapsRedirectResolver
import page.ooooo.geoshare.data.network.OkHttpGoogleMapsRedirectResolver
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class GoogleMapsPlaceCacheRepositoryModule {
    @Singleton
    @Binds
    abstract fun bindGoogleMapsPlaceCacheRepository(
        googleMapsPlaceCacheRepository: DefaultGoogleMapsPlaceCacheRepository,
    ): GoogleMapsPlaceCacheRepository

    @Singleton
    @Binds
    abstract fun bindGoogleMapsRedirectResolver(
        googleMapsRedirectResolver: OkHttpGoogleMapsRedirectResolver,
    ): GoogleMapsRedirectResolver
}

class FakeGoogleMapsRedirectResolver(
    private val resolver: (String) -> String = { it },
) : GoogleMapsRedirectResolver {
    val resolvedUrls: MutableList<String> = mutableListOf()

    override suspend fun resolve(url: String): String {
        resolvedUrls += url
        return resolver(url)
    }
}

class FakeGoogleMapsPlaceCacheRepository : GoogleMapsPlaceCacheRepository {
    val entries: MutableMap<Long, GoogleMapsPlaceCacheEntry> = mutableMapOf()
    val aliases: MutableMap<String, Long> = mutableMapOf()
    private var nextUid = 1L

    override suspend fun find(urls: List<String>): GoogleMapsPlaceCacheEntry? =
        urls.firstNotNullOfOrNull { url -> aliases[url]?.let { entries[it] } }

    override suspend fun find(urls: List<String>, info: GoogleMapsPlaceInfo): GoogleMapsPlaceCacheEntry? =
        find(urls)
            ?: entries.values.firstOrNull { info.cid != null && it.cid == info.cid }
            ?: entries.values.firstOrNull { info.featureId != null && it.featureId == info.featureId }
            ?: entries.values.firstOrNull { info.placeId != null && it.placeId == info.placeId }

    override suspend fun save(urls: List<String>, point: Point) {
        val info = GoogleMapsPlaceInfo(
            isGoogleMapsUrl = true,
            placeName = point.name,
            placeId = point.placeId,
        )
        save(
            urls = urls,
            info = info,
            latitude = point.lat,
            longitude = point.lon,
            placeName = point.name,
            placeId = point.placeId,
            source = point.source,
            zoom = point.z,
        )
    }

    override suspend fun save(
        urls: List<String>,
        info: GoogleMapsPlaceInfo,
        latitude: Double?,
        longitude: Double?,
        placeName: String?,
        placeId: String?,
        source: Source,
        zoom: Double?,
    ) {
        val existing = urls.firstNotNullOfOrNull { url -> aliases[url]?.let { entries[it] } }
            ?: entries.values.firstOrNull { info.cid != null && it.cid == info.cid }
            ?: entries.values.firstOrNull { info.featureId != null && it.featureId == info.featureId }
            ?: entries.values.firstOrNull { info.placeId != null && it.placeId == info.placeId }
            ?: placeId?.let { id -> entries.values.firstOrNull { it.placeId == id } }
        val entry = existing?.copy(
            cid = info.cid ?: existing.cid,
            featureId = info.featureId ?: existing.featureId,
            placeId = placeId ?: info.placeId ?: existing.placeId,
            latitude = latitude ?: existing.latitude,
            longitude = longitude ?: existing.longitude,
            zoom = zoom ?: existing.zoom,
            placeName = placeName ?: info.placeName ?: existing.placeName,
            coordinatesCreatedAt = if (latitude != null && longitude != null) 0 else existing.coordinatesCreatedAt,
            source = source.name,
        ) ?: GoogleMapsPlaceCacheEntry(
            cid = info.cid,
            featureId = info.featureId,
            placeId = placeId ?: info.placeId,
            latitude = latitude,
            longitude = longitude,
            zoom = zoom,
            placeName = placeName ?: info.placeName,
            createdAt = 0,
            coordinatesCreatedAt = if (latitude != null && longitude != null) 0 else null,
            source = source.name,
            uid = nextUid++,
        )
        entries[entry.uid] = entry
        urls.filter { it.isNotBlank() }.forEach { url -> aliases[url] = entry.uid }
    }

    override suspend fun clear() {
        entries.clear()
        aliases.clear()
    }
}
