package page.ooooo.geoshare.data

import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import page.ooooo.geoshare.BuildConfig
import page.ooooo.geoshare.data.database.ConversionCacheDao
import page.ooooo.geoshare.data.database.ConversionCacheEntry
import page.ooooo.geoshare.data.geo.BD09MCPoint
import page.ooooo.geoshare.data.geo.GCJ02GreaterChinaAndTaiwanPoint
import page.ooooo.geoshare.data.geo.GCJ02MainlandChinaPoint
import page.ooooo.geoshare.data.geo.GCJ02Point
import page.ooooo.geoshare.data.geo.Point
import page.ooooo.geoshare.data.geo.Points
import page.ooooo.geoshare.data.geo.Source
import page.ooooo.geoshare.data.geo.WGS84Point
import page.ooooo.geoshare.data.inputs.Input
import page.ooooo.geoshare.data.inputs.MatchedInput
import page.ooooo.geoshare.data.log.DefaultLog
import page.ooooo.geoshare.data.log.Log
import page.ooooo.geoshare.data.preferences.CachingPreference
import page.ooooo.geoshare.data.preferences.CachingTtlPreference
import java.security.MessageDigest
import javax.inject.Inject
import kotlin.time.Clock

data class CachedConversion(
    val matchedInput: MatchedInput<*>,
    val points: Points,
)

interface ConversionCacheRepository {
    suspend fun get(source: String, inputs: List<Input>): CachedConversion?

    suspend fun put(source: String, matchedInput: MatchedInput<*>, points: Points)

    suspend fun clear()
}

object NoopConversionCacheRepository : ConversionCacheRepository {
    override suspend fun get(source: String, inputs: List<Input>): CachedConversion? = null

    override suspend fun put(source: String, matchedInput: MatchedInput<*>, points: Points) {}

    override suspend fun clear() {}
}

class DefaultConversionCacheRepository @Inject constructor(
    private val conversionCacheDao: ConversionCacheDao,
    private val userPreferenceRepository: UserPreferenceRepository,
    private val clock: Clock,
    private val log: Log = DefaultLog,
) : ConversionCacheRepository {
    private val json = Json {
        encodeDefaults = false
        ignoreUnknownKeys = true
    }

    override suspend fun get(source: String, inputs: List<Input>): CachedConversion? {
        if (!userPreferenceRepository.getValue(CachingPreference)) {
            return null
        }
        return try {
            val key = getKey(source)
            val entry = conversionCacheDao.getByKey(key) ?: return null
            val ttl = userPreferenceRepository.getValue(CachingTtlPreference)
            val age = clock.now().toEpochMilliseconds() - entry.createdAt
            if (age > ttl.inWholeMilliseconds) {
                log.i(TAG, "Cached conversion expired")
                conversionCacheDao.deleteByKey(key)
                return null
            }
            val input = inputs.firstOrNull { it.toString() == entry.inputId } ?: run {
                log.w(TAG, "Cached conversion refers to an unknown input")
                conversionCacheDao.deleteByKey(key)
                return null
            }
            val points = try {
                json.decodeFromString<List<CachedPoint>>(entry.points).map { it.toPoint() }.toImmutableList()
            } catch (tr: IllegalArgumentException) {
                log.e(TAG, "Deserialization error", tr)
                conversionCacheDao.deleteByKey(key)
                return null
            }
            log.i(TAG, "Using cached conversion")
            CachedConversion(MatchedInput(input, entry.match), points)
        } catch (tr: CancellationException) {
            throw tr
        } catch (tr: Exception) {
            log.e(TAG, "Cache read error", tr)
            null
        }
    }

    override suspend fun put(source: String, matchedInput: MatchedInput<*>, points: Points) {
        if (!userPreferenceRepository.getValue(CachingPreference)) {
            return
        }
        try {
            val serializedPoints = try {
                json.encodeToString(points.map { CachedPoint.from(it) })
            } catch (tr: kotlinx.serialization.SerializationException) {
                log.e(TAG, "Serialization error", tr)
                return
            }
            val now = clock.now().toEpochMilliseconds()
            val ttl = userPreferenceRepository.getValue(CachingTtlPreference)
            conversionCacheDao.insert(
                ConversionCacheEntry(
                    key = getKey(source),
                    inputId = matchedInput.input.toString(),
                    match = matchedInput.match,
                    points = serializedPoints,
                    createdAt = now,
                )
            )
            conversionCacheDao.deleteOlderThan(now - ttl.inWholeMilliseconds)
            log.i(TAG, "Stored conversion in cache")
        } catch (tr: CancellationException) {
            throw tr
        } catch (tr: Exception) {
            log.e(TAG, "Cache write error", tr)
        }
    }

    override suspend fun clear() {
        conversionCacheDao.deleteAll()
        log.i(TAG, "Cleared conversion cache")
    }

    private fun getKey(source: String): String =
        sha256("$CACHE_FORMAT_VERSION:${BuildConfig.VERSION_CODE}:$source")

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray())
            .joinToString("") { byte -> "%02x".format(byte) }

    private companion object {
        private const val TAG = "ConversionCache"
        private const val CACHE_FORMAT_VERSION = "1"
    }
}

@Serializable
private data class CachedPoint(
    val type: String,
    val lat: Double? = null,
    val lon: Double? = null,
    val z: Double? = null,
    val name: String? = null,
    val placeId: String? = null,
    val source: String,
) {
    fun toPoint(): Point = when (type) {
        TYPE_WGS84 -> WGS84Point(lat, lon, z, name, placeId, Source.valueOf(source))
        TYPE_GCJ02 -> GCJ02Point(lat, lon, z, name, placeId, Source.valueOf(source))
        TYPE_GCJ02_MAINLAND_CHINA -> GCJ02MainlandChinaPoint(lat, lon, z, name, placeId, Source.valueOf(source))
        TYPE_GCJ02_GREATER_CHINA_AND_TAIWAN ->
            GCJ02GreaterChinaAndTaiwanPoint(lat, lon, z, name, placeId, Source.valueOf(source))

        TYPE_BD09MC -> BD09MCPoint(lat, lon, z, name, placeId, Source.valueOf(source))

        else -> throw IllegalArgumentException("Unknown point type: $type")
    }

    companion object {
        private const val TYPE_WGS84 = "WGS84"
        private const val TYPE_GCJ02 = "GCJ02"
        private const val TYPE_GCJ02_MAINLAND_CHINA = "GCJ02_MAINLAND_CHINA"
        private const val TYPE_GCJ02_GREATER_CHINA_AND_TAIWAN = "GCJ02_GREATER_CHINA_AND_TAIWAN"
        private const val TYPE_BD09MC = "BD09MC"

        fun from(point: Point): CachedPoint = CachedPoint(
            type = when (point) {
                is WGS84Point -> TYPE_WGS84
                is GCJ02Point -> TYPE_GCJ02
                is GCJ02MainlandChinaPoint -> TYPE_GCJ02_MAINLAND_CHINA
                is GCJ02GreaterChinaAndTaiwanPoint -> TYPE_GCJ02_GREATER_CHINA_AND_TAIWAN
                is BD09MCPoint -> TYPE_BD09MC
            },
            lat = point.lat,
            lon = point.lon,
            z = point.z,
            name = point.name,
            placeId = point.placeId,
            source = point.source.name,
        )
    }
}
