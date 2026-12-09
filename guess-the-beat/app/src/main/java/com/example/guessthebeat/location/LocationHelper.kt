package com.example.guessthebeat.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.tasks.await
import java.util.Locale

data class UserLocationData(
    val latitude: Double,
    val longitude: Double,
    val placeName: String?,
)

class LocationHelper(private val context: Context) {

    fun hasLocationPermission(): Boolean {
        val finePerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarsePerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        return finePerm || coarsePerm
    }

    @SuppressLint("MissingPermission")
    suspend fun getCurrentLocation(): UserLocationData? {
        if (!hasLocationPermission()) return null

        return try {
            val fusedClient = LocationServices.getFusedLocationProviderClient(context)
            val location: Location? = try {
                fusedClient.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null).await()
            } catch (_: Exception) {
                fusedClient.lastLocation.await()
            }

            if (location != null) {
                val placeName = getPlaceName(location.latitude, location.longitude)
                UserLocationData(
                    latitude = location.latitude,
                    longitude = location.longitude,
                    placeName = placeName,
                )
            } else null
        } catch (_: Exception) {
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun getPlaceName(lat: Double, lng: Double): String {
        return try {
            val geocoder = Geocoder(context, Locale.getDefault())
            val addresses = geocoder.getFromLocation(lat, lng, 1)
            if (!addresses.isNullOrEmpty()) {
                val address = addresses[0]
                val locality = address.locality ?: address.subAdminArea ?: address.adminArea ?: address.countryName
                if (!locality.isNullOrBlank()) {
                    locality
                } else {
                    String.format(Locale.US, "%.4f, %.4f", lat, lng)
                }
            } else {
                String.format(Locale.US, "%.4f, %.4f", lat, lng)
            }
        } catch (_: Exception) {
            String.format(Locale.US, "%.4f, %.4f", lat, lng)
        }
    }
}
