package com.prehmus.selli.domain.location

import java.net.URLEncoder

/** Der vom Karten-SDK angetippte Ort, ohne zusätzliche Places-Abfrage. */
internal data class MapPlace(val name: String, val id: String, val point: GeoPoint) {
    fun detailsUrl(): String = searchUrl(name) + "&query_place_id=" + encode(id)

    fun mapsUrl(mode: TravelMode): String = directionsUrl(point, mode, id)
}

internal enum class NearbyCategory(val label: String) {
    RESTAURANTS("Restaurants"),
    CAFES("Cafés"),
    SIGHTS("Sehenswürdigkeiten"),
    PARKS("Parks"),
    ;

    // Google Maps bestimmt die Umgebung selbst. Weder Kamera noch Personenposition anhängen.
    fun searchUrl(): String = searchUrl("$label in der Nähe")
}

private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

private fun searchUrl(query: String): String =
    "https://www.google.com/maps/search/?api=1&query=" + encode(query)

internal fun directionsUrl(point: GeoPoint, mode: TravelMode, placeId: String? = null): String = buildString {
    append("https://www.google.com/maps/dir/?api=1&destination=")
    append(point.latitude.toBigDecimal().stripTrailingZeros().toPlainString())
    append("%2C")
    append(point.longitude.toBigDecimal().stripTrailingZeros().toPlainString())
    if (placeId != null) append("&destination_place_id=").append(encode(placeId))
    append("&travelmode=").append(mode.parameter)
    if (mode != TravelMode.TRANSIT) append("&dir_action=navigate")
}
