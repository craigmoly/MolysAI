package com.example.connectors

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import java.net.URLEncoder

data class DirectionsRequest(
    val destination: String,
    val origin: String? = null,
    val travelMode: String = "driving"
) {
    val label: String
        get() = if (!origin.isNullOrBlank()) {
            "$origin to $destination"
        } else {
            destination
        }
}

object MapsDirectionsHelper {
    private const val TAG = "MapsDirectionsHelper"
    private const val MAPS_PACKAGE = "com.google.android.apps.maps"
    private const val MAPS_DIR_BASE = "https://www.google.com/maps/dir/?api=1"

    private val EXCLUDED_PREFIX_RE = Regex(
        """^(write|draft|compose|create|generate|explain|define|what are|what is|refactor|debug|fix)\b""",
        RegexOption.IGNORE_CASE
    )

    private val FROM_TO_RE = Regex(
        """(?:directions|route|navigate|navigation|how do i get|how to get|drive|driving|walk|walking|cycle|cycling|bike|biking|bus|train|transit|take me|go)\s+(?:me\s+)?from\s+(.+?)\s+to\s+(.+)""",
        RegexOption.IGNORE_CASE
    )

    private val TO_ONLY_RE = Regex(
        """(?:directions|route|navigate|navigation|how do i get|how to get|take me|drive|driving|walk|walking|cycle|cycling|bike|biking)\s+(?:me\s+)?to\s+(.+)""",
        RegexOption.IGNORE_CASE
    )

    private val TRAILING_NOISE_RE = Regex(
        """\s*(?:(?:on|in|using|via|with)\s+google\s+maps|in\s+maps|on\s+maps|for\s+me|please|thanks|thank\s+you|right\s+now|now|asap|by\s+(?:car|driving|foot|walking|bike|cycling|bicycle|bus|train|tube|metro|transit|public\s+transport)|walking|driving|cycling)\s*$""",
        RegexOption.IGNORE_CASE
    )

    fun detectTravelMode(message: String): String = when {
        Regex("""\b(walk|walking|on foot|pedestrian)\b""", RegexOption.IGNORE_CASE).containsMatchIn(message) -> "walking"
        Regex("""\b(bike|biking|bicycle|cycle|cycling)\b""", RegexOption.IGNORE_CASE).containsMatchIn(message) -> "bicycling"
        Regex("""\b(transit|bus|train|tube|subway|metro|tram|rail|public transport)\b""", RegexOption.IGNORE_CASE).containsMatchIn(message) -> "transit"
        else -> "driving"
    }

    private fun cleanPlace(raw: String): String {
        var value = raw.trim().trim('"', '\'', '.', ',', '!', '?', ';', ':')
        repeat(3) {
            val next = TRAILING_NOISE_RE.replace(value, "").trim().trim('"', '\'', '.', ',', '!', '?', ';', ':')
            if (next == value) return value
            value = next
        }
        return value
    }

    fun parseDirectionsRequest(message: String): DirectionsRequest? {
        val text = message.trim()
        if (text.length < 8 || text.length > 260) return null
        if ("```" in text || "\n" in text.trim()) return null
        if (EXCLUDED_PREFIX_RE.containsMatchIn(text)) return null

        val mode = detectTravelMode(text)

        FROM_TO_RE.find(text)?.let { match ->
            val origin = cleanPlace(match.groupValues[1])
            val destination = cleanPlace(match.groupValues[2])
            if (origin.length >= 2 && destination.length >= 2) {
                return DirectionsRequest(
                    destination = destination.take(120),
                    origin = origin.take(120),
                    travelMode = mode
                )
            }
        }

        TO_ONLY_RE.find(text)?.let { match ->
            val destination = cleanPlace(match.groupValues[1])
            if (destination.length >= 2 && destination.length <= 120) {
                return DirectionsRequest(
                    destination = destination,
                    origin = null,
                    travelMode = mode
                )
            }
        }

        return null
    }

    fun buildGoogleMapsDirectionsUrl(request: DirectionsRequest): String {
        val encodedDest = URLEncoder.encode(request.destination, "UTF-8")
        val sb = StringBuilder(MAPS_DIR_BASE)
        if (!request.origin.isNullOrBlank()) {
            sb.append("&origin=").append(URLEncoder.encode(request.origin, "UTF-8"))
        }
        sb.append("&destination=").append(encodedDest)
        sb.append("&travelmode=").append(URLEncoder.encode(request.travelMode, "UTF-8"))
        return sb.toString()
    }

    fun isGoogleMapsDirectionsUrl(url: String): Boolean =
        url.startsWith("https://www.google.com/maps/dir/", ignoreCase = true) ||
            url.startsWith("https://maps.google.com/maps/dir/", ignoreCase = true)

    fun openGoogleMapsDirections(context: Context, request: DirectionsRequest): Boolean =
        openGoogleMapsUrl(context, buildGoogleMapsDirectionsUrl(request))

    fun openGoogleMapsUrl(context: Context, url: String): Boolean {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val mapsIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage(MAPS_PACKAGE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val openedMaps = runCatching {
            context.startActivity(mapsIntent)
        }.onFailure {
            Log.d(TAG, "Google Maps app not available directly; falling back to browser.", it)
        }.isSuccess
        if (openedMaps) return true

        val browserIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(browserIntent)
        }.onFailure {
            Log.w(TAG, "Could not open Google Maps URL.", it)
        }.isSuccess
    }
}
