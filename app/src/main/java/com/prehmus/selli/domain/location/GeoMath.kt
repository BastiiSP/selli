package com.prehmus.selli.domain.location

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class GeoPoint(val latitude: Double, val longitude: Double)

fun distanceMeters(a: GeoPoint, b: GeoPoint): Double {
    val latitudeDelta = Math.toRadians(b.latitude - a.latitude)
    val longitudeDelta = Math.toRadians(b.longitude - a.longitude)
    val haversine = (sin(latitudeDelta / 2) * sin(latitudeDelta / 2) +
        cos(Math.toRadians(a.latitude)) * cos(Math.toRadians(b.latitude)) *
        sin(longitudeDelta / 2) * sin(longitudeDelta / 2)).coerceIn(0.0, 1.0)
    return 6_371_000.0 * 2 * atan2(sqrt(haversine), sqrt(1 - haversine))
}

fun initialBearingDegrees(from: GeoPoint, to: GeoPoint): Double {
    val startLatitude = Math.toRadians(from.latitude)
    val endLatitude = Math.toRadians(to.latitude)
    val longitudeDelta = Math.toRadians(to.longitude - from.longitude)
    val y = sin(longitudeDelta) * cos(endLatitude)
    val x = cos(startLatitude) * sin(endLatitude) -
        sin(startLatitude) * cos(endLatitude) * cos(longitudeDelta)
    return normalizeBearing(Math.toDegrees(atan2(y, x)))
}

fun normalizeBearing(degrees: Double): Double {
    val remainder = degrees % 360.0
    val normalized = if (remainder < 0) remainder + 360.0 else remainder
    return if (normalized == 0.0 || normalized >= 360.0) 0.0 else normalized
}

fun bearingDelta(from: Double, to: Double): Double {
    val delta = normalizeBearing(normalizeBearing(to) - normalizeBearing(from))
    return if (delta > 180.0) delta - 360.0 else delta
}
