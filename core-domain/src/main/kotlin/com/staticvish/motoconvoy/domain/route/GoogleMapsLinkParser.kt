package com.staticvish.motoconvoy.domain.route

import java.net.URLDecoder
import java.util.regex.Pattern

data class ParsedRouteResult(
    val routeName: String,
    val startName: String,
    val startLat: Double?,
    val startLng: Double?,
    val finishName: String,
    val finishLat: Double?,
    val finishLng: Double?,
    val waypoints: List<RouteWaypoint>
)

object GoogleMapsLinkParser {

    private val URL_REGEX = Pattern.compile("https?://[^\\s]+")
    private val COORD_REGEX = Pattern.compile("(-?\\d{1,2}\\.\\d+)[,\\s%2C]+(-?\\d{1,3}\\.\\d+)")
    private val DATA_COORD_REGEX = Pattern.compile("!1d(-?\\d{1,3}\\.\\d+)!2d(-?\\d{1,2}\\.\\d+)")
    private val AT_COORD_REGEX = Pattern.compile("@(-?\\d{1,2}\\.\\d+),(-?\\d{1,3}\\.\\d+)")

    fun parseUrlWithRedirect(rawInput: String): ParsedRouteResult? {
        val direct = parseUrl(rawInput)
        if (direct != null) return direct

        val matcher = URL_REGEX.matcher(rawInput.trim())
        val initialUrl = if (matcher.find()) matcher.group(0) else rawInput.trim()
        val resolved = resolveRedirects(initialUrl)
        return parseUrl(resolved)
    }

    fun resolveRedirects(initialUrl: String): String {
        return try {
            var currentUrl = initialUrl
            var hops = 0
            while (hops < 4) {
                val conn = (java.net.URI(currentUrl).toURL().openConnection() as java.net.HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 4000
                    readTimeout = 4000
                    setRequestProperty("User-Agent", "Mozilla/5.0")
                }
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location") ?: break
                    currentUrl = if (location.startsWith("http")) location else java.net.URI(currentUrl).resolve(location).toString()
                    hops++
                } else {
                    break
                }
            }
            currentUrl
        } catch (e: Exception) {
            initialUrl
        }
    }

    fun parseUrl(rawInput: String): ParsedRouteResult? {
        val trimmed = rawInput.trim()
        val matcher = URL_REGEX.matcher(trimmed)
        val url = if (matcher.find()) matcher.group(0) else trimmed
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            return null
        }

        val decodedUrl = try {
            URLDecoder.decode(url, "UTF-8")
        } catch (e: Exception) {
            url
        }

        // 1. Check data parameter coordinates (!1d<lng>!2d<lat>)
        val pathNames = if (decodedUrl.contains("/dir/")) {
            val pathAfterDir = decodedUrl.substringAfter("/dir/").substringBefore("/@").substringBefore("?")
            pathAfterDir.split("/").map { seg ->
                seg.replace("+", " ").substringBefore(",").trim()
            }.filter { it.isNotBlank() }
        } else emptyList()

        val dataMatcher = DATA_COORD_REGEX.matcher(decodedUrl)
        val dataPoints = mutableListOf<Pair<Double, Double>>()
        while (dataMatcher.find()) {
            val lng = dataMatcher.group(1)?.toDoubleOrNull()
            val lat = dataMatcher.group(2)?.toDoubleOrNull()
            if (lat != null && lng != null) {
                dataPoints.add(Pair(lat, lng))
            }
        }
        if (dataPoints.size >= 2) {
            val startName = pathNames.firstOrNull() ?: "Google Maps Origin"
            val finishName = pathNames.lastOrNull() ?: "Google Maps Destination"
            val routeName = if (pathNames.isNotEmpty()) {
                if (pathNames.first().equals(pathNames.last(), ignoreCase = true)) {
                    "${pathNames.first()} Loop"
                } else {
                    "${pathNames.first()} to ${pathNames.last()}"
                }
            } else {
                "Google Maps Route"
            }
            return buildRouteResultWithNames(
                name = routeName,
                points = dataPoints,
                names = pathNames
            )
        }

        // 2. Directions URL with /dir/ path segments
        if (decodedUrl.contains("/dir/")) {
            val pathAfterDir = decodedUrl.substringAfter("/dir/").substringBefore("?").substringBefore("@")
            val segments = pathAfterDir.split("/").filter { it.isNotBlank() }
            val points = mutableListOf<Pair<Double, Double>>()
            val names = mutableListOf<String>()

            for (seg in segments) {
                val coordMatch = COORD_REGEX.matcher(seg)
                if (coordMatch.find()) {
                    val lat = coordMatch.group(1)?.toDoubleOrNull()
                    val lng = coordMatch.group(2)?.toDoubleOrNull()
                    if (lat != null && lng != null) {
                        points.add(Pair(lat, lng))
                    }
                } else {
                    names.add(seg.replace("+", " ").trim())
                }
            }

            if (points.size >= 2) {
                return buildRouteResult(
                    name = if (names.size >= 2) "${names.first()} to ${names.last()}" else "Google Maps Route",
                    points = points,
                    startLabel = names.firstOrNull() ?: "Start",
                    finishLabel = names.lastOrNull() ?: "Finish"
                )
            }

            // Check query parameters in /dir/ (e.g. ?api=1&origin=...&destination=...&waypoints=...)
            val originStr = getQueryParam(decodedUrl, "origin")
            val destStr = getQueryParam(decodedUrl, "destination")
            val waypointsStr = getQueryParam(decodedUrl, "waypoints")

            if (destStr != null) {
                val queryPoints = mutableListOf<Pair<Double, Double>>()
                parseCoord(originStr)?.let { queryPoints.add(it) }

                if (waypointsStr != null) {
                    val wps = waypointsStr.split("|", "%7C")
                    for (wp in wps) {
                        parseCoord(wp)?.let { queryPoints.add(it) }
                    }
                }

                parseCoord(destStr)?.let { queryPoints.add(it) }

                if (queryPoints.size >= 2) {
                    return buildRouteResult(
                        name = "Google Maps Directions",
                        points = queryPoints,
                        startLabel = originStr ?: "Start",
                        finishLabel = destStr ?: "Finish"
                    )
                }
            }
        }

        // 3. Single Place or Location URL (@lat,lng or /place/ or ?q=lat,lng)
        val placeName = if (decodedUrl.contains("/place/")) {
            decodedUrl.substringAfter("/place/").substringBefore("/").replace("+", " ").trim()
        } else null

        val atMatcher = AT_COORD_REGEX.matcher(decodedUrl)
        if (atMatcher.find()) {
            val lat = atMatcher.group(1)?.toDoubleOrNull()
            val lng = atMatcher.group(2)?.toDoubleOrNull()
            if (lat != null && lng != null) {
                return ParsedRouteResult(
                    routeName = placeName ?: "Google Maps Destination",
                    startName = "My GPS Location",
                    startLat = null,
                    startLng = null,
                    finishName = placeName ?: "Destination",
                    finishLat = lat,
                    finishLng = lng,
                    waypoints = listOf(
                        RouteWaypoint(
                            name = placeName ?: "Destination",
                            latitude = lat,
                            longitude = lng,
                            isRegroup = true
                        )
                    )
                )
            }
        }

        val qParam = getQueryParam(decodedUrl, "q")
        if (qParam != null) {
            parseCoord(qParam)?.let { (lat, lng) ->
                return ParsedRouteResult(
                    routeName = placeName ?: "Google Maps Destination",
                    startName = "My GPS Location",
                    startLat = null,
                    startLng = null,
                    finishName = placeName ?: "Destination",
                    finishLat = lat,
                    finishLng = lng,
                    waypoints = listOf(
                        RouteWaypoint(
                            name = placeName ?: "Destination",
                            latitude = lat,
                            longitude = lng,
                            isRegroup = true
                        )
                    )
                )
            }
        }

        return null
    }

    private fun parseCoord(str: String?): Pair<Double, Double>? {
        if (str == null) return null
        val m = COORD_REGEX.matcher(str)
        if (m.find()) {
            val lat = m.group(1)?.toDoubleOrNull()
            val lng = m.group(2)?.toDoubleOrNull()
            if (lat != null && lng != null) {
                return Pair(lat, lng)
            }
        }
        return null
    }

    private fun getQueryParam(url: String, paramName: String): String? {
        val query = url.substringAfter("?", "")
        if (query.isBlank()) return null
        val pairs = query.split("&")
        for (pair in pairs) {
            val parts = pair.split("=")
            if (parts.size == 2 && parts[0].equals(paramName, ignoreCase = true)) {
                return parts[1]
            }
        }
        return null
    }

    private fun buildRouteResultWithNames(
        name: String,
        points: List<Pair<Double, Double>>,
        names: List<String>
    ): ParsedRouteResult {
        val waypoints = points.mapIndexed { idx, (lat, lng) ->
            val pointName = names.getOrNull(idx)?.ifBlank { null } ?: when (idx) {
                0 -> "Start"
                points.size - 1 -> "Finish"
                else -> "Waypoint $idx"
            }
            when (idx) {
                0 -> RouteWaypoint(pointName, lat, lng, isMeetup = true)
                points.size - 1 -> RouteWaypoint(pointName, lat, lng, isRegroup = true)
                else -> RouteWaypoint(pointName, lat, lng)
            }
        }
        val startLabel = waypoints.first().name
        val finishLabel = waypoints.last().name
        return ParsedRouteResult(
            routeName = name,
            startName = startLabel,
            startLat = points.first().first,
            startLng = points.first().second,
            finishName = finishLabel,
            finishLat = points.last().first,
            finishLng = points.last().second,
            waypoints = waypoints
        )
    }

    private fun buildRouteResult(
        name: String,
        points: List<Pair<Double, Double>>,
        startLabel: String,
        finishLabel: String
    ): ParsedRouteResult {
        val waypoints = points.mapIndexed { idx, (lat, lng) ->
            when (idx) {
                0 -> RouteWaypoint(startLabel, lat, lng, isMeetup = true)
                points.size - 1 -> RouteWaypoint(finishLabel, lat, lng, isRegroup = true)
                else -> RouteWaypoint("Waypoint $idx", lat, lng)
            }
        }
        return ParsedRouteResult(
            routeName = name,
            startName = startLabel,
            startLat = points.first().first,
            startLng = points.first().second,
            finishName = finishLabel,
            finishLat = points.last().first,
            finishLng = points.last().second,
            waypoints = waypoints
        )
    }
}
