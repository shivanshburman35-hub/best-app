package com.example.data.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.os.Build
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume

data class DetectedArea(
    val area: String,
    val city: String,
    val state: String,
    val pincode: String
) {
    fun displayQuery(): String = area.ifBlank { city }.ifBlank { pincode }
}

class AreaLocationHelper(context: Context) {
    private val appContext = context.applicationContext
    private val fusedClient = LocationServices.getFusedLocationProviderClient(appContext)

    @SuppressLint("MissingPermission")
    suspend fun detectCurrentArea(): Result<DetectedArea> = withContext(Dispatchers.IO) {
        try {
            val tokenSource = CancellationTokenSource()
            val location: Location? = fusedClient
                .getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, tokenSource.token)
                .await()
                ?: fusedClient.lastLocation.await()

            if (location == null) {
                return@withContext Result.failure(
                    IllegalStateException("Could not get device location. Make sure location is enabled or type your area manually.")
                )
            }

            if (!Geocoder.isPresent()) {
                return@withContext Result.failure(
                    IllegalStateException("Geocoder is unavailable on this device. Please type your area name.")
                )
            }

            val address = reverseGeocode(location.latitude, location.longitude)
                ?: return@withContext Result.failure(
                    IllegalStateException("Couldn't identify neighborhood name from GPS. Please enter your area manually.")
                )

            val city = address.locality ?: address.subAdminArea ?: ""
            val area = address.subLocality ?: address.thoroughfare ?: city
            val state = address.adminArea ?: ""
            val pincode = address.postalCode ?: ""

            if (area.isBlank() && city.isBlank() && pincode.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("Area name unavailable at this location. Try typing your city or locality.")
                )
            }

            Result.success(
                DetectedArea(
                    area = area.ifBlank { city },
                    city = city.ifBlank { area },
                    state = state,
                    pincode = pincode
                )
            )
        } catch (e: SecurityException) {
            Result.failure(IllegalStateException("Location permission was denied."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun reverseGeocode(latitude: Double, longitude: Double): Address? {
        val geocoder = Geocoder(appContext, Locale.getDefault())
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine { cont ->
                geocoder.getFromLocation(latitude, longitude, 1, object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<Address>) {
                        if (cont.isActive) cont.resume(addresses.firstOrNull())
                    }

                    override fun onError(errorMessage: String?) {
                        if (cont.isActive) cont.resume(null)
                    }
                })
            }
        } else {
            @Suppress("DEPRECATION")
            geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
        }
    }
}
