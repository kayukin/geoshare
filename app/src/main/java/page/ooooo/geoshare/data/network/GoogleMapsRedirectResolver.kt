package page.ooooo.geoshare.data.network

import io.ktor.http.HttpHeaders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import page.ooooo.geoshare.data.log.Log
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.MalformedURLException
import java.net.ProtocolException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes

interface GoogleMapsRedirectResolver {
    suspend fun resolve(url: String): String
}

@Singleton
class OkHttpGoogleMapsRedirectResolver @Inject constructor(
    private val log: Log,
) : GoogleMapsRedirectResolver {
    private val client = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .cookieJar(GoogleMapsCookieJar)
        .connectTimeout(CONNECT_TIMEOUT, TimeUnit.MILLISECONDS)
        .readTimeout(SOCKET_TIMEOUT, TimeUnit.MILLISECONDS)
        .callTimeout(REQUEST_TIMEOUT, TimeUnit.MILLISECONDS)
        .build()

    private val mutex = Mutex()
    private val resolvedUrls = mutableMapOf<String, ResolvedUrl>()

    override suspend fun resolve(url: String): String = mutex.withLock {
        val now = System.currentTimeMillis()
        resolvedUrls.entries.removeAll { (_, resolved) ->
            now - resolved.createdAt > IN_MEMORY_TTL.inWholeMilliseconds
        }
        resolvedUrls[url]?.let { return it.url }

        val resolvedUrl = try {
            withContext(Dispatchers.IO) {
                val request = Request.Builder()
                    .url(url.withHttpsScheme())
                    .get()
                    .header(HttpHeaders.UserAgent, MOBILE_USER_AGENT)
                    .header(HttpHeaders.Accept, "text/html,application/xhtml+xml")
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw GoogleMapsRedirectNetworkException(response.code, null)
                    }
                    response.request.url.toString()
                }
            }
        } catch (tr: UnknownHostException) {
            log.w(TAG, "Unresolved address while resolving a Google Maps short link", tr)
            throw UnresolvedAddressNetworkException(tr)
        } catch (tr: SocketTimeoutException) {
            log.w(TAG, "Socket timeout while resolving a Google Maps short link", tr)
            throw SocketTimeoutNetworkException(tr)
        } catch (tr: InterruptedIOException) {
            log.w(TAG, "Request timeout while resolving a Google Maps short link", tr)
            throw RequestTimeoutNetworkException(tr)
        } catch (tr: ConnectException) {
            log.w(TAG, "Connection refused while resolving a Google Maps short link", tr)
            throw ConnectionRefusedNetworkException(tr)
        } catch (tr: ProtocolException) {
            log.w(TAG, "Redirect loop while resolving a Google Maps short link", tr)
            throw TooManyRedirectsNetworkException(tr)
        } catch (tr: MalformedURLException) {
            throw tr
        } catch (tr: IllegalArgumentException) {
            throw MalformedURLException(tr.message)
        } catch (tr: IOException) {
            log.w(TAG, "Network error while resolving a Google Maps short link", tr)
            throw UnknownNetworkException(tr)
        }

        log.d(TAG, "Resolved Google Maps short link")
        resolvedUrls[url] = ResolvedUrl(resolvedUrl, now)
        resolvedUrl
    }

    private fun String.withHttpsScheme(): String =
        if (startsWith("http://") || startsWith("https://")) {
            this
        } else {
            "https://$this"
        }

    private data class ResolvedUrl(val url: String, val createdAt: Long)

    private object GoogleMapsCookieJar : CookieJar {
        // Bypass consent page https://stackoverflow.com/a/78115353
        private val cookies = listOf(
            Cookie.Builder()
                .name("CONSENT")
                .value("PENDING+987")
                .domain("google.com")
                .path("/")
                .build(),
            Cookie.Builder()
                .name("SOCS")
                .value("CAESHAgBEhJnd3NfMjAyMzA4MTAtMF9SQzIaAmRlIAEaBgiAo_CmBg")
                .domain("google.com")
                .path("/")
                .build(),
        )

        override fun loadForRequest(url: HttpUrl): List<Cookie> =
            if (
                url.host == "google.com" ||
                url.host.endsWith(".google.com") ||
                url.host.contains(".google.")
            ) {
                cookies
            } else {
                emptyList()
            }

        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {}
    }

    private companion object {
        private const val TAG = "GoogleMapsRedirect"
        private val IN_MEMORY_TTL = 10.minutes
    }
}

@Singleton
class GoogleMapsRequestLock @Inject constructor() {
    private val mutex = Mutex()

    suspend fun <T> withLock(block: suspend () -> T): T = mutex.withLock { block() }
}
