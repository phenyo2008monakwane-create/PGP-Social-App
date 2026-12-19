package com.example.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

data class CapturedSafetyLocation(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Int,
    val city: String,
    val locality: String
)

object SafetyLocationHelper {

    fun hasLocationPermission(context: Context): Boolean {
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return coarse || fine
    }

    @SuppressLint("MissingPermission")
    suspend fun getCurrentForegroundLocation(
        context: Context,
        fallbackCity: String = "Gaborone"
    ): CapturedSafetyLocation? {
        if (!hasLocationPermission(context)) return null
        val appContext = context.applicationContext
        val locationManager = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return null

        val enabledProvider = when {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED &&
                locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            locationManager.isProviderEnabled(LocationManager.PASSIVE_PROVIDER) -> LocationManager.PASSIVE_PROVIDER
            else -> null
        }

        val freshLocation: Location? = if (enabledProvider != null) {
            withTimeoutOrNull(6_000L) {
                suspendCancellableCoroutine { cont ->
                    val cancellationSignal = CancellationSignal()
                    cont.invokeOnCancellation { cancellationSignal.cancel() }
                    try {
                        LocationManagerCompat.getCurrentLocation(
                            locationManager,
                            enabledProvider,
                            cancellationSignal,
                            ContextCompat.getMainExecutor(appContext)
                        ) { loc ->
                            if (cont.isActive) {
                                cont.resume(loc)
                            }
                        }
                    } catch (_: SecurityException) {
                        if (cont.isActive) cont.resume(null)
                    } catch (_: Exception) {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
        } else {
            null
        }

        val bestLocation = freshLocation ?: findBestLastKnownLocation(locationManager) ?: return null
        val resolvedAddress = reverseGeocodeLocality(
            context = appContext,
            latitude = bestLocation.latitude,
            longitude = bestLocation.longitude,
            fallbackCity = fallbackCity
        )
        return CapturedSafetyLocation(
            latitude = bestLocation.latitude,
            longitude = bestLocation.longitude,
            accuracyMeters = bestLocation.accuracy.toInt().coerceIn(0, 50_000),
            city = resolvedAddress.first,
            locality = resolvedAddress.second
        )
    }

    @SuppressLint("MissingPermission")
    private fun findBestLastKnownLocation(locationManager: LocationManager): Location? {
        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )
        return providers.mapNotNull { provider ->
            try {
                if (locationManager.isProviderEnabled(provider)) {
                    locationManager.getLastKnownLocation(provider)
                } else {
                    null
                }
            } catch (_: SecurityException) {
                null
            } catch (_: Exception) {
                null
            }
        }.maxByOrNull { it.time }
    }

    private suspend fun reverseGeocodeLocality(
        context: Context,
        latitude: Double,
        longitude: Double,
        fallbackCity: String
    ): Pair<String, String> = withContext(Dispatchers.IO) {
        val cleanFallback = fallbackCity.trim().takeIf { it.length >= 2 } ?: "Gaborone"
        if (!Geocoder.isPresent()) {
            return@withContext cleanFallback to cleanFallback
        }
        val geocoder = Geocoder(context, Locale.US)
        val address: Address? = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                withTimeoutOrNull(3_000L) {
                    suspendCancellableCoroutine { cont ->
                        try {
                            geocoder.getFromLocation(latitude, longitude, 1) { list ->
                                if (cont.isActive) cont.resume(list.firstOrNull())
                            }
                        } catch (_: Exception) {
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
            }
        } catch (_: Exception) {
            null
        }

        if (address == null) {
            return@withContext cleanFallback to cleanFallback
        }
        val city = (address.locality ?: address.subAdminArea ?: address.adminArea ?: cleanFallback)
            .trim()
            .take(40)
            .ifBlank { cleanFallback }
        val neighborhood = (address.subLocality ?: address.thoroughfare ?: address.featureName)
            ?.trim()
            ?.takeIf { it.isNotBlank() && !it.equals(city, ignoreCase = true) }
        val locality = if (neighborhood != null) {
            "$neighborhood, $city".take(120)
        } else {
            city.take(120)
        }
        city to locality
    }
}
