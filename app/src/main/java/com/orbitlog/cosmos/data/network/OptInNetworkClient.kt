package com.orbitlog.cosmos.data.network

import com.orbitlog.cosmos.domain.AuroraEngine
import com.orbitlog.cosmos.domain.NoaaKpReading
import com.orbitlog.cosmos.domain.ParsedTle
import com.orbitlog.cosmos.domain.SatellitePassEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

class NetworkOptInDisabledException : IllegalStateException(
    "Opt-in network access is disabled. OrbitLog remains 100% offline unless explicitly enabled."
)

/**
 * Strictly opt-in HTTPS astronomy fetcher allowlisted ONLY to two public science endpoints:
 *   1. celestrak.org (NORAD GP TLE feeds)
 *   2. services.swpc.noaa.gov (NOAA SWPC planetary Kp JSON)
 * Zero telemetry, zero tracking, zero ads, never called automatically in background.
 */
object OptInNetworkClient {

    private const val CELESTRAK_STATIONS_URL =
        "https://celestrak.org/NORAD/elements/gp.php?GROUP=stations&FORMAT=tle"
    private const val CELESTRAK_VISUAL_URL =
        "https://celestrak.org/NORAD/elements/gp.php?GROUP=visual&FORMAT=tle"
    private const val NOAA_KP_URL =
        "https://services.swpc.noaa.gov/products/noaa-planetary-k-index.json"

    private val ALLOWED_HOSTS = setOf(
        "celestrak.org",
        "www.celestrak.org",
        "services.swpc.noaa.gov"
    )

    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 10_000
    private const val MAX_RESPONSE_BYTES = 512 * 1024
    private const val MAX_REDIRECTS = 3

    // Curated bright satellites to retain from visual/stations groups
    private val PRIORITY_NORAD_IDS = setOf(
        25544, // ISS (ZARYA)
        48274, // CSS (TIANHE)
        20580, // HST
        43013, // NOAA 20
        40697, // SENTINEL-2A
        44714, // STARLINK-1008
        27386, // ENVISAT
        33591, // NOAA 19
        39084, // LANDSAT 8
        25994  // TERRA
    )

    suspend fun fetchCelesTrakTles(networkOptInEnabled: Boolean): Result<List<ParsedTle>> {
        if (!networkOptInEnabled) return Result.failure(NetworkOptInDisabledException())
        return withContext(Dispatchers.IO) {
            runCatching {
                val stationsRaw = httpGetAllowed(CELESTRAK_STATIONS_URL)
                val visualRaw = runCatching { httpGetAllowed(CELESTRAK_VISUAL_URL) }.getOrDefault("")
                val combined = SatellitePassEngine.parseTleCatalog(stationsRaw + "\n" + visualRaw)
                val byNorad = LinkedHashMap<Int, ParsedTle>()
                for (tle in combined) {
                    if (tle.noradId in PRIORITY_NORAD_IDS || byNorad.size < 16) {
                        byNorad[tle.noradId] = tle
                    }
                }
                val result = byNorad.values.toList()
                require(result.isNotEmpty()) { "No valid TLEs returned from CelesTrak" }
                result
            }
        }
    }

    suspend fun fetchNoaaSwpcKp(networkOptInEnabled: Boolean): Result<NoaaKpReading> {
        if (!networkOptInEnabled) return Result.failure(NetworkOptInDisabledException())
        return withContext(Dispatchers.IO) {
            runCatching {
                val raw = httpGetAllowed(NOAA_KP_URL)
                AuroraEngine.parseNoaaSwpcKpJson(raw)
                    ?: error("Could not parse NOAA SWPC Kp JSON payload")
            }
        }
    }

    fun isHostAllowed(urlString: String): Boolean {
        return runCatching {
            val url = URL(urlString)
            url.protocol.equals("https", ignoreCase = true) &&
                url.host.lowercase() in ALLOWED_HOSTS
        }.getOrDefault(false)
    }

    fun resolveAllowedRedirect(baseUrl: String, locationHeader: String?): String? {
        val loc = locationHeader?.trim().orEmpty()
        if (loc.isEmpty()) return null
        return runCatching {
            val resolved = URL(URL(baseUrl), loc).toString()
            if (isHostAllowed(resolved)) resolved else null
        }.getOrNull()
    }

    private fun httpGetAllowed(urlString: String): String {
        var currentUrl = urlString
        for (hop in 0..MAX_REDIRECTS) {
            require(isHostAllowed(currentUrl)) { "Blocked non-allowlisted endpoint: $currentUrl" }
            val url = URL(currentUrl)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "OrbitLog/1.0.0 (Offline-First Astronomy)")
                setRequestProperty("Accept", "text/plain, application/json")
            }
            try {
                val code = conn.responseCode
                if (code in setOf(301, 302, 303, 307, 308)) {
                    val nextUrl = resolveAllowedRedirect(currentUrl, conn.getHeaderField("Location"))
                        ?: error("Blocked redirect from ${url.host}")
                    if (hop == MAX_REDIRECTS) error("Too many redirects from ${url.host}")
                    currentUrl = nextUrl
                    continue
                }
                if (code !in 200..299) {
                    error("HTTP $code from ${url.host}")
                }
                BufferedInputStream(conn.inputStream).use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(4096)
                    var total = 0
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_RESPONSE_BYTES) error("Response exceeded safety cap")
                        out.write(buf, 0, read)
                    }
                    return out.toString(Charsets.UTF_8.name())
                }
            } finally {
                conn.disconnect()
            }
        }
        error("Redirect limit exceeded")
    }
}
