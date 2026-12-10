package space.altavox.domain.settings

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Validates and compares branch, warehouse, and business coordinates. */
object LocationAccuracyEngine {
    data class Coordinates(val latitude: Double, val longitude: Double, val accuracyMeters: Double = 0.0)

    fun parseCoordinatePair(latitudeText: String, longitudeText: String): Result<Coordinates?> {
        val latitudeInput = latitudeText.trim()
        val longitudeInput = longitudeText.trim()
        if (latitudeInput.isBlank() && longitudeInput.isBlank()) return Result.success(null)
        val latitude = latitudeInput.toDoubleOrNull()
            ?: return Result.failure(IllegalArgumentException("Latitude must be a decimal number."))
        val longitude = longitudeInput.toDoubleOrNull()
            ?: return Result.failure(IllegalArgumentException("Longitude must be a decimal number."))
        if (!latitude.isFinite() || latitude !in -90.0..90.0) {
            return Result.failure(IllegalArgumentException("Latitude must be between -90 and 90."))
        }
        if (!longitude.isFinite() || longitude !in -180.0..180.0) {
            return Result.failure(IllegalArgumentException("Longitude must be between -180 and 180."))
        }
        return Result.success(Coordinates(latitude, longitude))
    }

    fun distanceMeters(a: Coordinates, b: Coordinates): Double {
        val earthRadiusMeters = 6_371_000.0
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val deltaLat = lat2 - lat1
        val deltaLon = Math.toRadians(b.longitude - a.longitude)
        val haversine = sin(deltaLat / 2).pow(2) +
            cos(lat1) * cos(lat2) * sin(deltaLon / 2).pow(2)
        val centralAngle = 2 * atan2(sqrt(haversine), sqrt((1.0 - haversine).coerceIn(0.0, 1.0)))
        return earthRadiusMeters * centralAngle
    }
}
