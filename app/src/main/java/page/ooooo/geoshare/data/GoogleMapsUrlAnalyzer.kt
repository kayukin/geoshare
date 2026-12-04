package page.ooooo.geoshare.data

import page.ooooo.geoshare.data.inputs.COORD_SEP
import page.ooooo.geoshare.data.inputs.LAT
import page.ooooo.geoshare.data.inputs.LAT_NUM
import page.ooooo.geoshare.data.inputs.LON
import page.ooooo.geoshare.data.inputs.LON_NUM
import page.ooooo.geoshare.data.inputs.Z
import page.ooooo.geoshare.data.uri.DefaultUriQuote
import page.ooooo.geoshare.data.uri.Uri
import page.ooooo.geoshare.data.uri.UriQuote

data class GoogleMapsPlaceInfo(
    val isGoogleMapsUrl: Boolean = false,
    val isPlaceUrl: Boolean = false,
    val isShortLink: Boolean = false,
    val cid: String? = null,
    val featureId: String? = null,
    val placeId: String? = null,
    val placeName: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val zoom: Double? = null,
) {
    val hasCoordinates: Boolean
        get() = latitude != null && longitude != null
}

/**
 * Reads the object coordinates and identifiers from a Google Maps URL.
 *
 * It intentionally ignores the `@latitude,longitude` path segment, because those coordinates describe the map center,
 * not the place.
 */
object GoogleMapsUrlAnalyzer {
    private val objectCoordinatesPattern = Regex("""!3d($LAT_NUM)!4d($LON_NUM)""")
    private val cidPattern = Regex("""!1s(0x[0-9a-fA-F]+(?::|%3A)0x[0-9a-fA-F]+)""", RegexOption.IGNORE_CASE)
    private val featureIdPattern = Regex("""!16s([^!&?\s]+)""")
    private val coordinateNamePattern = Regex("""^$LAT$COORD_SEP$LON.*$""")

    fun analyze(url: String, uriQuote: UriQuote = DefaultUriQuote): GoogleMapsPlaceInfo {
        val uri = try {
            Uri.parse(url, uriQuote)
        } catch (_: RuntimeException) {
            return GoogleMapsPlaceInfo()
        }
        val host = uri.host.lowercase()
        val isShortLink = host == "g.co" || host == "goo.gl" || host.endsWith(".goo.gl")
        val isGoogleMapsUrl = isGoogleMapsUrl(uri)
        if (!isGoogleMapsUrl) {
            return GoogleMapsPlaceInfo()
        }

        val pathParts = uri.pathParts.dropWhile { it.isEmpty() || it == "maps" }
        val firstPathPart = pathParts.firstOrNull()
        val isDirections = pathParts.any { it == "dir" } ||
            listOf("origin", "saddr", "destination", "daddr", "waypoints")
                .any { uri.queryParams.containsKey(it) }
        val isPlaceList = pathParts.any { it == "placelists" || it == "d" } ||
            firstPathPart?.startsWith("@") == true
        val hasPlaceQuery = listOf("q", "query", "query_place_id", "cid", "ftid")
            .any { uri.queryParams.containsKey(it) }
        val isPlaceUrl = !isShortLink &&
            !isDirections &&
            !isPlaceList &&
            (pathParts.any { it == "place" || it == "search" } || hasPlaceQuery)

        val text = "$url\n${uri.pathParts.joinToString("/")}"
        val coordinates = objectCoordinatesPattern.find(text)?.let { match ->
            val latitude = match.groupValues[1].toDoubleOrNull()
            val longitude = match.groupValues[2].toDoubleOrNull()
            if (isValidCoordinates(latitude, longitude)) {
                latitude to longitude
            } else {
                null
            }
        }
        val cid = (
            cidPattern.find(text)?.groupValues?.get(1)
                ?: uri.queryParams["cid"]?.firstOrNull()?.takeIf { it.isNotBlank() }
                ?: uri.queryParams["ftid"]?.firstOrNull()?.takeIf { it.isNotBlank() }
            )?.replace("%3A", ":", ignoreCase = true)
        val featureId = featureIdPattern.find(text)?.groupValues?.get(1)?.let {
            decodeFeatureId(it, uriQuote)
        }
        val placeId = uri.queryParams["query_place_id"]?.firstOrNull()?.takeIf { it.isNotBlank() }
            ?: uri.queryParams["place_id"]?.firstOrNull()?.takeIf { it.isNotBlank() }
        val placeName = getPlaceName(uri)
        val zoom = uri.queryParams["zoom"]?.firstOrNull()?.toDoubleOrNull()
            ?: pathParts.firstNotNullOfOrNull { part ->
                if (part.startsWith("@")) {
                    Regex("""@.*,${Z}z""").find(part)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                } else {
                    null
                }
            }

        return GoogleMapsPlaceInfo(
            isGoogleMapsUrl = true,
            isPlaceUrl = isPlaceUrl,
            isShortLink = isShortLink,
            cid = cid,
            featureId = featureId,
            placeId = placeId,
            placeName = placeName,
            latitude = coordinates?.first,
            longitude = coordinates?.second,
            zoom = zoom,
        )
    }

    fun isValidCoordinates(latitude: Double?, longitude: Double?): Boolean =
        latitude != null && longitude != null &&
            latitude in -90.0..90.0 &&
            longitude in -180.0..180.0

    private fun isGoogleMapsUrl(uri: Uri): Boolean {
        val host = uri.host.lowercase()
        if (host == "g.co" || host == "goo.gl" || host.endsWith(".goo.gl")) {
            return true
        }
        val isGoogleHost = host.contains("google.") || host.startsWith("maps.")
        return isGoogleHost && (
            host.startsWith("maps.") ||
                uri.pathParts.any { it == "maps" } ||
                uri.queryParams.containsKey("query_place_id")
            )
    }

    private fun getPlaceName(uri: Uri): String? {
        val parts = uri.pathParts.filter { it.isNotEmpty() && it != "maps" }
        val placeIndex = parts.indexOfFirst { it == "place" || it == "search" }
        if (placeIndex == -1) {
            return null
        }
        return parts.getOrNull(placeIndex + 1)
            ?.takeIf {
                it.isNotEmpty() &&
                    !it.startsWith("@") &&
                    !it.startsWith("data=") &&
                    !coordinateNamePattern.matches(it)
            }
            ?.replace('+', ' ')
    }

    private fun decodeFeatureId(value: String, uriQuote: UriQuote): String? {
        val decoded = try {
            uriQuote.decode(value)
        } catch (_: IllegalArgumentException) {
            value
        }
        val featureId = decoded.trim().trim('/')
        return featureId.takeIf {
            it.startsWith("g/") || it.startsWith("m/") || it.startsWith("t/")
        }
    }
}
