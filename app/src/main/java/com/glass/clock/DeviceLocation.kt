package com.glass.clock

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Looper
import java.io.IOException
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicReference

internal data class WeatherCoordinates(val latitude: Double, val longitude: Double)

internal data class WeatherLocation(
    val coordinates: WeatherCoordinates,
    val cityName: String,
    val detectedAtMillis: Long = 0L
)

internal object WeatherLocationResolver {
    val kayamkulam = WeatherLocation(
        WeatherCoordinates(9.1817, 76.5009),
        "Kayamkulam"
    )

    fun resolve(
        detectedLocation: WeatherLocation?,
        cachedLocation: WeatherLocation?
    ): WeatherLocation = detectedLocation ?: cachedLocation ?: kayamkulam
}

internal object DeviceLocation {
    private const val PREFERENCES = "device_location"
    private const val LATITUDE = "latitude"
    private const val LONGITUDE = "longitude"
    private const val CITY = "city"
    private const val DETECTED_AT = "detected_at"
    private const val LOCATION_TIMEOUT_MILLIS = 1_500L
    private const val GEOCODING_TIMEOUT_MILLIS = 1_000L

    fun hasPermission(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    fun refreshWeatherLocation(context: Context): WeatherLocation {
        if (!hasPermission(context)) {
            return WeatherLocationResolver.resolve(null, null)
        }

        val cachedLocation = readCachedLocation(context)
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val detected = requestCurrentLocation(context, manager)
            ?: lastKnownLocation(context)
        val detectedLocation = detected
            ?.takeIf { cachedLocation == null || it.time > cachedLocation.detectedAtMillis }
            ?.let { fix ->
                val coordinates = fix.toCoordinates()
                val cityName = reverseGeocode(context, coordinates)
                    ?: cachedLocation?.takeIf { it.coordinates == coordinates }?.cityName
                    ?: "Unknown city"
                WeatherLocation(
                    coordinates,
                    cityName,
                    fix.detectedAtMillis()
                ).also { save(context, it) }
            }

        return WeatherLocationResolver.resolve(detectedLocation, cachedLocation)
    }

    private fun lastKnownLocation(context: Context): Location? {
        if (!hasPermission(context)) return null

        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = try {
            manager.getProviders(true)
        } catch (exception: SecurityException) {
            return null
        }

        return providers.mapNotNull { provider ->
            try {
                manager.getLastKnownLocation(provider)
            } catch (exception: SecurityException) {
                null
            }
        }.maxByOrNull(Location::getTime)
    }

    fun rememberDetectedLocation(context: Context, location: Location) {
        val coordinates = location.toCoordinates()
        val cachedLocation = readCachedLocation(context)
        val cityName = reverseGeocode(context, coordinates)
            ?: cachedLocation?.takeIf { it.coordinates == coordinates }?.cityName
            ?: "Unknown city"
        save(context, WeatherLocation(coordinates, cityName, location.detectedAtMillis()))
    }

    private fun save(context: Context, location: WeatherLocation) {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .edit()
            .putLong(LATITUDE, location.coordinates.latitude.toBits())
            .putLong(LONGITUDE, location.coordinates.longitude.toBits())
            .putString(CITY, location.cityName)
            .putLong(DETECTED_AT, location.detectedAtMillis)
            .apply()
    }

    private fun readCachedLocation(context: Context): WeatherLocation? {
        val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        if (!preferences.contains(LATITUDE) || !preferences.contains(LONGITUDE)) return null
        return WeatherLocation(
            WeatherCoordinates(
                Double.fromBits(preferences.getLong(LATITUDE, 0L)),
                Double.fromBits(preferences.getLong(LONGITUDE, 0L))
            ),
            preferences.getString(CITY, null) ?: "Unknown city",
            preferences.getLong(DETECTED_AT, 0L)
        )
    }

    private fun requestCurrentLocation(
        context: Context,
        manager: LocationManager
    ): Location? {
        if (!hasPermission(context)) return null
        val provider = try {
            manager.getProviders(true)
                .filter {
                    it == LocationManager.NETWORK_PROVIDER || it == LocationManager.GPS_PROVIDER
                }
                .sortedBy { if (it == LocationManager.NETWORK_PROVIDER) 0 else 1 }
                .firstOrNull()
        } catch (exception: SecurityException) {
            return null
        } ?: return null

        val result = AtomicReference<Location?>()
        val completed = CountDownLatch(1)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val cancellation = CancellationSignal()
            try {
                manager.getCurrentLocation(provider, cancellation, context.mainExecutor) {
                    result.set(it)
                    completed.countDown()
                }
            } catch (exception: SecurityException) {
                return null
            } catch (exception: IllegalArgumentException) {
                return null
            }
            val received = awaitLocation(completed)
            if (!received) cancellation.cancel()
        } else {
            val listener = object : android.location.LocationListener {
                override fun onLocationChanged(location: Location) {
                    result.set(location)
                    completed.countDown()
                }
            }
            try {
                manager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
            } catch (exception: SecurityException) {
                return null
            } catch (exception: IllegalArgumentException) {
                return null
            }
            try {
                awaitLocation(completed)
            } finally {
                try {
                    manager.removeUpdates(listener)
                } catch (exception: SecurityException) {
                    return null
                }
            }
        }
        return result.get()
    }

    private fun awaitLocation(completed: CountDownLatch): Boolean =
        try {
            completed.await(LOCATION_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)
        } catch (exception: InterruptedException) {
            Thread.currentThread().interrupt()
            false
        }

    @Suppress("DEPRECATION")
    private fun reverseGeocode(context: Context, coordinates: WeatherCoordinates): String? {
        if (!Geocoder.isPresent()) return null
        val lookup = FutureTask {
            lookupCity(context, coordinates)
        }
        Thread(lookup, "GlassClock-geocoder").apply {
            isDaemon = true
            start()
        }
        return try {
            lookup.get(GEOCODING_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)
        } catch (exception: TimeoutException) {
            lookup.cancel(true)
            null
        } catch (exception: ExecutionException) {
            null
        } catch (exception: InterruptedException) {
            Thread.currentThread().interrupt()
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun lookupCity(context: Context, coordinates: WeatherCoordinates): String? {
        val geocoder = Geocoder(context, Locale.getDefault())
        val addresses = try {
            geocoder.getFromLocation(
                coordinates.latitude,
                coordinates.longitude,
                1
            )
        } catch (exception: IOException) {
            null
        } catch (exception: IllegalArgumentException) {
            null
        } ?: return null
        val address = addresses.firstOrNull() ?: return null
        return sequenceOf(
            address.locality,
            address.subLocality,
            address.subAdminArea,
            address.adminArea
        )
            .firstOrNull { !it.isNullOrBlank() }
    }

    private fun Location.toCoordinates() = WeatherCoordinates(latitude, longitude)

    private fun Location.detectedAtMillis() =
        time.takeIf { it > 0L } ?: System.currentTimeMillis()
}
