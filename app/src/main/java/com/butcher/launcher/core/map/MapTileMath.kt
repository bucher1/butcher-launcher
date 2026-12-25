package com.butcher.launcher.core.map

import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.tan

internal data class GeoBounds(
    val minLat: Double,
    val maxLat: Double,
    val minLon: Double,
    val maxLon: Double,
)

internal data class TileCoord(
    val z: Int,
    val x: Int,
    val y: Int,
)

internal enum class GccRegion(
    val id: String,
    val displayName: String,
    val bounds: GeoBounds,
    val maxZoom: Int,
    val estimatedMb: Int,
) {
    BAHRAIN(
        id = "bahrain",
        displayName = "Bahrain",
        bounds = GeoBounds(minLat = 25.55, maxLat = 26.35, minLon = 50.30, maxLon = 50.85),
        maxZoom = 14,
        estimatedMb = 25,
    ),
    SAUDI_ARABIA(
        id = "saudi_arabia",
        displayName = "Saudi Arabia",
        bounds = GeoBounds(minLat = 16.35, maxLat = 32.15, minLon = 34.50, maxLon = 55.70),
        maxZoom = 10,
        estimatedMb = 120,
    ),
    UAE(
        id = "uae",
        displayName = "UAE",
        bounds = GeoBounds(minLat = 22.60, maxLat = 26.10, minLon = 51.50, maxLon = 56.40),
        maxZoom = 12,
        estimatedMb = 95,
    ),
    QATAR(
        id = "qatar",
        displayName = "Qatar",
        bounds = GeoBounds(minLat = 24.45, maxLat = 26.20, minLon = 50.70, maxLon = 51.70),
        maxZoom = 13,
        estimatedMb = 35,
    ),
    KUWAIT(
        id = "kuwait",
        displayName = "Kuwait",
        bounds = GeoBounds(minLat = 28.50, maxLat = 30.15, minLon = 46.55, maxLon = 48.50),
        maxZoom = 13,
        estimatedMb = 40,
    ),
    OMAN(
        id = "oman",
        displayName = "Oman",
        bounds = GeoBounds(minLat = 16.60, maxLat = 26.40, minLon = 52.00, maxLon = 59.90),
        maxZoom = 11,
        estimatedMb = 85,
    ),
}

internal val BahrainBounds = GccRegion.BAHRAIN.bounds

internal const val DEFAULT_CACHE_MIN_ZOOM = 0
internal const val DEFAULT_CACHE_MAX_ZOOM = 14
internal const val DEFAULT_NE2SR_MAX_ZOOM = 6
private const val EARTH_KM_PER_DEGREE_LAT = 111.32
internal const val DEFAULT_AREA_RADIUS_KM = 50.0

internal fun boundsAround(
    lat: Double,
    lon: Double,
    radiusKm: Double = DEFAULT_AREA_RADIUS_KM,
): GeoBounds {
    val dLat = radiusKm / EARTH_KM_PER_DEGREE_LAT
    val cosLat = cos(Math.toRadians(lat)).coerceAtLeast(0.1)
    val dLon = radiusKm / (EARTH_KM_PER_DEGREE_LAT * cosLat)
    return GeoBounds(
        minLat = (lat - dLat).coerceIn(-85.0511, 85.0511),
        maxLat = (lat + dLat).coerceIn(-85.0511, 85.0511),
        minLon = (lon - dLon).coerceIn(-180.0, 180.0),
        maxLon = (lon + dLon).coerceIn(-180.0, 180.0),
    )
}

internal fun tilesInBounds(
    bounds: GeoBounds,
    minZoom: Int = DEFAULT_CACHE_MIN_ZOOM,
    maxZoom: Int = DEFAULT_CACHE_MAX_ZOOM,
): List<TileCoord> =
    (minZoom..maxZoom).flatMap { z ->
        val n = 1 shl z
        val maxIndex = n - 1
        val x1 = lonToTileX(bounds.minLon, n).coerceIn(0, maxIndex)
        val x2 = lonToTileX(bounds.maxLon, n).coerceIn(0, maxIndex)
        val y1 = latToTileY(bounds.maxLat, n).coerceIn(0, maxIndex)
        val y2 = latToTileY(bounds.minLat, n).coerceIn(0, maxIndex)
        (x1..x2).flatMap { x -> (y1..y2).map { y -> TileCoord(z, x, y) } }
    }

internal fun expandTileUrl(
    template: String,
    coord: TileCoord,
): String =
    template
        .replace("{z}", coord.z.toString())
        .replace("{x}", coord.x.toString())
        .replace("{y}", coord.y.toString())

private fun lonToTileX(
    lon: Double,
    n: Int,
): Int = floor((lon + 180.0) / 360.0 * n).toInt()

private fun latToTileY(
    lat: Double,
    n: Int,
): Int {
    val rad = Math.toRadians(lat.coerceIn(-85.0511, 85.0511))
    return floor((1.0 - asinh(tan(rad)) / PI) / 2.0 * n).toInt()
}
