package com.clutterfree.weather.data

import com.clutterfree.weather.weather.AppConfig
import com.clutterfree.weather.weather.milesBetween
import java.io.InputStream
import java.text.Normalizer

data class UsPlace(
    val name: String,
    val state: String,
    val latitude: Double,
    val longitude: Double,
) {
    val label: String = "$name, $state"
    val key: String = foldPlaceName(name)
}

class UsPlaceIndex(private val places: List<UsPlace>) {
    /** Places inside the box, largest land area first. */
    fun within(minLatitude: Double, maxLatitude: Double, minLongitude: Double, maxLongitude: Double): Sequence<UsPlace> =
        places.asSequence().filter {
            it.latitude in minLatitude..maxLatitude && it.longitude in minLongitude..maxLongitude
        }

    fun nearest(latitude: Double, longitude: Double): UsPlace? {
        var closest: UsPlace? = null
        var closestMiles = Double.POSITIVE_INFINITY
        for (place in places) {
            val miles = milesBetween(latitude, longitude, place.latitude, place.longitude)
            if (miles < closestMiles) {
                closest = place
                closestMiles = miles
            }
        }
        return closest
    }

    /** Nearest city when the fix is close enough to be in the country. */
    fun nearestInCountry(latitude: Double, longitude: Double): UsPlace? {
        val place = nearest(latitude, longitude) ?: return null
        val miles = milesBetween(latitude, longitude, place.latitude, place.longitude)
        return place.takeIf { miles <= AppConfig.US_NEAREST_MILES }
    }

    /**
     * The bundled place nearer to the device than the current city.
     * Returns null when the current city is already the closest.
     */
    fun closer(
        latitude: Double,
        longitude: Double,
        currentLabel: String,
        currentLatitude: Double,
        currentLongitude: Double,
    ): UsPlace? {
        val nearest = nearestInCountry(latitude, longitude) ?: return null
        if (nearest.label == currentLabel) return null
        val currentMiles = milesBetween(latitude, longitude, currentLatitude, currentLongitude)
        val nearestMiles = milesBetween(latitude, longitude, nearest.latitude, nearest.longitude)
        return nearest.takeIf { currentMiles > nearestMiles }
    }

    fun suggest(query: String, limit: Int = AppConfig.PLACE_SUGGESTIONS): List<UsPlace> {
        val parsed = parseQuery(query) ?: return emptyList()
        val matches = ArrayList<UsPlace>(limit)
        for (place in places) {
            if (parsed.state != null && !place.state.equals(parsed.state, ignoreCase = true)) continue
            if (!place.key.startsWith(parsed.name)) continue
            matches.add(place)
            if (matches.size == limit) break
        }
        return matches
    }

    companion object {
        fun load(stream: InputStream): UsPlaceIndex {
            val places = stream.bufferedReader().lineSequence().mapNotNull(::parseLine).toList()
            return UsPlaceIndex(places)
        }

        private fun parseLine(line: String): UsPlace? {
            val parts = line.split('\t')
            if (parts.size != 4) return null
            val latitude = parts[2].toDoubleOrNull() ?: return null
            val longitude = parts[3].toDoubleOrNull() ?: return null
            if (parts[0].isBlank() || parts[1].isBlank()) return null
            return UsPlace(parts[0], parts[1], latitude, longitude)
        }
    }
}

private data class PlaceQuery(val name: String, val state: String?)

private fun parseQuery(raw: String): PlaceQuery? {
    val folded = foldPlaceName(raw)
    if (folded.isEmpty()) return null
    val space = folded.lastIndexOf(' ')
    if (space > 0) {
        val state = folded.substring(space + 1)
        val name = folded.substring(0, space).trim()
        if (state.length == 2 && state in STATE_CODES && name.length >= 2) {
            return PlaceQuery(name, state)
        }
    }
    if (folded.length < 2) return null
    return PlaceQuery(folded, null)
}

private fun foldPlaceName(value: String): String {
    val normalized = Normalizer.normalize(value, Normalizer.Form.NFD)
    val builder = StringBuilder(normalized.length)
    for (char in normalized) {
        if (Character.getType(char) == Character.NON_SPACING_MARK.toInt()) continue
        if (char == '.' || char == ',') continue
        builder.append(char.lowercaseChar())
    }
    return WHITESPACE.replace(builder.toString(), " ").trim()
}

private val WHITESPACE = Regex("\\s+")

private val STATE_CODES = setOf(
    "al", "ak", "az", "ar", "ca", "co", "ct", "dc", "de", "fl", "ga", "gu", "hi", "ia", "id",
    "il", "in", "ks", "ky", "la", "ma", "md", "me", "mi", "mn", "mo", "mp", "ms", "mt", "nc",
    "nd", "ne", "nh", "nj", "nm", "nv", "ny", "oh", "ok", "or", "pa", "pr", "ri", "sc", "sd",
    "tn", "tx", "ut", "va", "vi", "vt", "wa", "wi", "wv", "wy", "as",
)
