package com.example.media

import android.annotation.SuppressLint
import android.content.Context
import android.os.Looper
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class LocationFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Double,
)

/**
 * Foreground-only opt-in GPS tracker backed by FusedLocationProviderClient.
 * Caller must verify ACCESS_FINE_LOCATION or ACCESS_COARSE_LOCATION before calling start().
 */
class LocationTracker(appContext: Context) {
    private val client: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(appContext)
    private var callback: LocationCallback? = null

    @SuppressLint("MissingPermission")
    fun start(onFix: (LocationFix) -> Unit, onError: (String) -> Unit) {
        stop()
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 8_000L)
            .setMinUpdateIntervalMillis(4_000L)
            .setMinUpdateDistanceMeters(8f)
            .build()

        val cb = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val loc = result.lastLocation ?: return
                onFix(
                    LocationFix(
                        latitude = loc.latitude,
                        longitude = loc.longitude,
                        accuracyMeters = loc.accuracy.toDouble().coerceAtLeast(1.0),
                    ),
                )
            }
        }
        callback = cb

        try {
            client.lastLocation.addOnSuccessListener { loc ->
                if (loc != null && callback === cb) {
                    onFix(
                        LocationFix(
                            latitude = loc.latitude,
                            longitude = loc.longitude,
                            accuracyMeters = loc.accuracy.toDouble().coerceAtLeast(1.0),
                        ),
                    )
                }
            }
            client.requestLocationUpdates(request, cb, Looper.getMainLooper())
                .addOnFailureListener { e ->
                    onError(e.localizedMessage ?: "Konum alınamadı.")
                }
        } catch (se: SecurityException) {
            stop()
            onError("Konum izni verilmedi.")
        }
    }

    fun stop() {
        val cb = callback ?: return
        callback = null
        try {
            client.removeLocationUpdates(cb)
        } catch (_: Exception) {
        }
    }
}

fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val earthRadius = 6_371_000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2).pow(2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
    val c = 2 * atan2(sqrt(a), sqrt(1 - a))
    return earthRadius * c
}

fun formatDistanceTurkish(meters: Double): String {
    val tr = Locale("tr", "TR")
    return when {
        meters < 1000.0 -> "${meters.toInt().coerceAtLeast(1)} m"
        meters < 10_000.0 -> String.format(tr, "%.1f km", meters / 1000.0)
        else -> String.format(tr, "%.0f km", meters / 1000.0)
    }
}
