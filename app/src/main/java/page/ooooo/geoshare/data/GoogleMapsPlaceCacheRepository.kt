package page.ooooo.geoshare.data

import kotlinx.coroutines.CancellationException
import page.ooooo.geoshare.data.database.GoogleMapsPlaceAlias
import page.ooooo.geoshare.data.database.GoogleMapsPlaceCacheDao
import page.ooooo.geoshare.data.database.GoogleMapsPlaceCacheEntry
import page.ooooo.geoshare.data.geo.GCJ02MainlandChinaPoint
import page.ooooo.geoshare.data.geo.Point
import page.ooooo.geoshare.data.geo.Source
import page.ooooo.geoshare.data.log.DefaultLog
import page.ooooo.geoshare.data.log.Log
import page.ooooo.geoshare.data.uri.UriQuote
import javax.inject.Inject
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

interface GoogleMapsPlaceCacheRepository {
    suspend fun find(urls: List<String>): GoogleMapsPlaceCacheEntry?

    suspend fun find(urls: List<String>, info: GoogleMapsPlaceInfo): GoogleMapsPlaceCacheEntry?

    suspend fun save(urls: List<String>, point: Point)

    suspend fun save(
        urls: List<String>,
        info: GoogleMapsPlaceInfo,
        latitude: Double?,
        longitude: Double?,
        placeName: String?,
        placeId: String?,
        source: Source,
        zoom: Double? = null,
    )

    suspend fun clear()
}

object NoopGoogleMapsPlaceCacheRepository : GoogleMapsPlaceCacheRepository {
    override suspend fun find(urls: List<String>): GoogleMapsPlaceCacheEntry? = null

    override suspend fun find(urls: List<String>, info: GoogleMapsPlaceInfo): GoogleMapsPlaceCacheEntry? = null

    override suspend fun save(urls: List<String>, point: Point) {}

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
    }

    override suspend fun clear() {}
}

class DefaultGoogleMapsPlaceCacheRepository @Inject constructor(
    private val googleMapsPlaceCacheDao: GoogleMapsPlaceCacheDao,
    private val clock: Clock,
    private val uriQuote: UriQuote,
    private val log: Log = DefaultLog,
) : GoogleMapsPlaceCacheRepository {
    override suspend fun find(urls: List<String>): GoogleMapsPlaceCacheEntry? =
        analyze(urls)
            ?.takeIf { it.isPlaceUrl || it.isShortLink }
            ?.let { info -> find(urls, info) }

    override suspend fun find(urls: List<String>, info: GoogleMapsPlaceInfo): GoogleMapsPlaceCacheEntry? {
        val effectiveInfo = mergeInfo(urls, info)
        if (!effectiveInfo.isGoogleMapsUrl) {
            return null
        }
        return try {
            val now = clock.now().toEpochMilliseconds()
            purgeExpired(now)
            val candidates = buildList {
                urls.forEach { url ->
                    googleMapsPlaceCacheDao.getByUrl(url)?.let { add(it) }
                }
                effectiveInfo.cid?.let { cid ->
                    googleMapsPlaceCacheDao.getByCid(cid)?.let { add(it) }
                }
                effectiveInfo.featureId?.let { featureId ->
                    googleMapsPlaceCacheDao.getByFeatureId(featureId)?.let { add(it) }
                }
                effectiveInfo.placeId?.let { placeId ->
                    googleMapsPlaceCacheDao.getByPlaceId(placeId)?.let { add(it) }
                }
            }
            candidates.firstOrNull { it.latitude != null && it.longitude != null }
                ?: candidates.firstOrNull()
        } catch (tr: CancellationException) {
            throw tr
        } catch (tr: Exception) {
            log.e(TAG, "Cache read error", tr)
            null
        }
    }

    override suspend fun save(urls: List<String>, point: Point) {
        val info = analyze(urls) ?: return
        save(
            urls = urls,
            info = info,
            latitude = point.lat,
            longitude = point.lon,
            placeName = point.name ?: info.placeName,
            placeId = point.placeId ?: info.placeId,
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
        val effectiveInfo = mergeInfo(urls, info)
        if (!effectiveInfo.isGoogleMapsUrl) {
            return
        }
        try {
            val now = clock.now().toEpochMilliseconds()
            purgeExpired(now)
            val validCoordinates = GoogleMapsUrlAnalyzer.isValidCoordinates(latitude, longitude)
            val existing = urls.firstNotNullOfOrNull { url -> googleMapsPlaceCacheDao.getByUrl(url) }
                ?: effectiveInfo.cid?.let { googleMapsPlaceCacheDao.getByCid(it) }
                ?: effectiveInfo.featureId?.let { googleMapsPlaceCacheDao.getByFeatureId(it) }
                ?: effectiveInfo.placeId?.let { googleMapsPlaceCacheDao.getByPlaceId(it) }
                ?: placeId?.let { googleMapsPlaceCacheDao.getByPlaceId(it) }
            if (existing == null && !validCoordinates) {
                return
            }
            if (!effectiveInfo.isPlaceUrl) {
                return
            }
            val coordinatesChanged = existing == null ||
                existing.latitude != latitude ||
                existing.longitude != longitude ||
                existing.coordinatesCreatedAt == null
            val entry = existing?.copy(
                cid = effectiveInfo.cid ?: existing.cid,
                featureId = effectiveInfo.featureId ?: existing.featureId,
                placeId = placeId ?: effectiveInfo.placeId ?: existing.placeId,
                latitude = if (validCoordinates) latitude else existing.latitude,
                longitude = if (validCoordinates) longitude else existing.longitude,
                zoom = if (validCoordinates) zoom ?: existing.zoom else existing.zoom,
                placeName = placeName ?: effectiveInfo.placeName ?: existing.placeName,
                coordinatesCreatedAt = when {
                    !validCoordinates -> existing.coordinatesCreatedAt
                    coordinatesChanged -> now
                    else -> existing.coordinatesCreatedAt
                },
                source = if (validCoordinates && coordinatesChanged) source.name else existing.source,
            ) ?: GoogleMapsPlaceCacheEntry(
                cid = effectiveInfo.cid,
                featureId = effectiveInfo.featureId,
                placeId = placeId ?: effectiveInfo.placeId,
                latitude = latitude.takeIf { validCoordinates },
                longitude = longitude.takeIf { validCoordinates },
                zoom = zoom.takeIf { validCoordinates },
                placeName = placeName ?: effectiveInfo.placeName,
                createdAt = now,
                coordinatesCreatedAt = now.takeIf { validCoordinates },
                source = source.name,
            )
            val placeCacheUid = if (existing == null) {
                googleMapsPlaceCacheDao.insertPlace(entry)
            } else {
                googleMapsPlaceCacheDao.updatePlace(entry)
                entry.uid
            }
            if (effectiveInfo.isPlaceUrl) {
                urls
                    .filter { it.isNotBlank() }
                    .forEach { url ->
                        googleMapsPlaceCacheDao.insertAlias(
                            GoogleMapsPlaceAlias(url = url, placeCacheUid = placeCacheUid),
                        )
                    }
            }
        } catch (tr: CancellationException) {
            throw tr
        } catch (tr: Exception) {
            log.e(TAG, "Cache write error", tr)
        }
    }

    override suspend fun clear() {
        try {
            googleMapsPlaceCacheDao.deleteAll()
        } catch (tr: CancellationException) {
            throw tr
        } catch (tr: Exception) {
            log.e(TAG, "Cache clear error", tr)
        }
    }

    private fun analyze(urls: List<String>): GoogleMapsPlaceInfo? =
        urls
            .mapNotNull { url ->
                try {
                    GoogleMapsUrlAnalyzer.analyze(url, uriQuote)
                } catch (_: RuntimeException) {
                    null
                }
            }
            .filter { it.isGoogleMapsUrl }
            .takeIf { it.isNotEmpty() }
            ?.reduce { left, right ->
                GoogleMapsPlaceInfo(
                    isGoogleMapsUrl = true,
                    isPlaceUrl = left.isPlaceUrl || right.isPlaceUrl,
                    isShortLink = left.isShortLink || right.isShortLink,
                    cid = left.cid ?: right.cid,
                    featureId = left.featureId ?: right.featureId,
                    placeId = left.placeId ?: right.placeId,
                    placeName = left.placeName ?: right.placeName,
                    latitude = left.latitude ?: right.latitude,
                    longitude = left.longitude ?: right.longitude,
                    zoom = left.zoom ?: right.zoom,
                )
            }

    private fun mergeInfo(urls: List<String>, info: GoogleMapsPlaceInfo): GoogleMapsPlaceInfo {
        val analyzedInfo = analyze(urls) ?: return info
        return info.copy(
            isGoogleMapsUrl = info.isGoogleMapsUrl || analyzedInfo.isGoogleMapsUrl,
            isPlaceUrl = info.isPlaceUrl || analyzedInfo.isPlaceUrl,
            isShortLink = info.isShortLink || analyzedInfo.isShortLink,
            cid = info.cid ?: analyzedInfo.cid,
            featureId = info.featureId ?: analyzedInfo.featureId,
            placeId = info.placeId ?: analyzedInfo.placeId,
            placeName = info.placeName ?: analyzedInfo.placeName,
            latitude = info.latitude ?: analyzedInfo.latitude,
            longitude = info.longitude ?: analyzedInfo.longitude,
            zoom = info.zoom ?: analyzedInfo.zoom,
        )
    }

    private suspend fun purgeExpired(now: Long) {
        val threshold = now - COORDINATES_TTL.inWholeMilliseconds
        googleMapsPlaceCacheDao.deleteExpiredAnonymousPlaces(threshold)
        googleMapsPlaceCacheDao.clearExpiredCoordinates(threshold)
    }

    private companion object {
        private const val TAG = "GoogleMapsPlaceCache"
        private val COORDINATES_TTL = 30.days
    }
}

fun GoogleMapsPlaceCacheEntry.toGoogleMapsPoint(
    z: Double? = null,
    fallbackName: String? = null,
    fallbackPlaceId: String? = null,
): GCJ02MainlandChinaPoint? {
    val lat = latitude ?: return null
    val lon = longitude ?: return null
    val pointSource = try {
        Source.valueOf(source)
    } catch (_: IllegalArgumentException) {
        Source.URI
    }
    return GCJ02MainlandChinaPoint(
        lat = lat,
        lon = lon,
        z = z ?: zoom,
        name = placeName ?: fallbackName,
        placeId = placeId ?: fallbackPlaceId,
        source = pointSource,
    )
}
