package com.glass.clock

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.widget.TextView
import kotlin.concurrent.thread

class LocationPermissionActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private var completed = false
    private var cancellationSignal: CancellationSignal? = null
    private var locationListener: LocationListener? = null
    private var locationManager: LocationManager? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(
            TextView(this).apply {
                text = "Glass Clock\n\nAllow location access to show local weather. " +
                    "When location is unavailable, weather uses Kayamkulam."
                textSize = 18f
                setPadding(32, 32, 32, 32)
            }
        )
        if (DeviceLocation.hasPermission(this)) {
            detectLocation()
        } else {
            requestPermissions(
                arrayOf(
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ),
                LOCATION_PERMISSION_REQUEST
            )
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != LOCATION_PERMISSION_REQUEST) return
        if (grantResults.any { it == PackageManager.PERMISSION_GRANTED }) {
            detectLocation()
        } else {
            finishAndRefresh()
        }
    }

    private fun detectLocation() {
        val manager = getSystemService(LOCATION_SERVICE) as LocationManager
        locationManager = manager
        val providers = try {
            manager.getProviders(true)
                .filter {
                    it == LocationManager.NETWORK_PROVIDER || it == LocationManager.GPS_PROVIDER
                }
                .sortedBy { if (it == LocationManager.NETWORK_PROVIDER) 0 else 1 }
        } catch (exception: SecurityException) {
            finishAndRefresh()
            return
        }
        val provider = providers.firstOrNull()
        if (provider == null) {
            finishAndRefresh()
            return
        }

        handler.postDelayed({ finishAndRefresh() }, LOCATION_TIMEOUT_MILLIS)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val signal = CancellationSignal()
                cancellationSignal = signal
                manager.getCurrentLocation(provider, signal, mainExecutor) { location ->
                    finishWithLocation(location)
                }
            } else {
                val listener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        finishWithLocation(location)
                    }
                }
                locationListener = listener
                manager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
            }
        } catch (exception: SecurityException) {
            finishAndRefresh()
        } catch (exception: IllegalArgumentException) {
            finishAndRefresh()
        }
    }

    private fun finishWithLocation(location: Location?) {
        if (location == null) {
            finishAndRefresh()
            return
        }
        thread(name = "GlassClock-city") {
            DeviceLocation.rememberDetectedLocation(
                applicationContext,
                location
            )
            runOnUiThread {
                if (completed) refreshWidgets() else finishAndRefresh()
            }
        }
    }

    private fun finishAndRefresh() {
        if (completed) return
        completed = true
        handler.removeCallbacksAndMessages(null)
        cancellationSignal?.cancel()
        cancellationSignal = null
        locationListener?.let { listener ->
            try {
                locationManager?.removeUpdates(listener)
            } catch (exception: SecurityException) {
                // Permission can be revoked while the request is active.
            }
        }
        refreshWidgets()
        finish()
    }

    private fun refreshWidgets() {
        val manager = AppWidgetManager.getInstance(this)
        val ids = manager.getAppWidgetIds(ComponentName(this, ClockWidget::class.java))
        if (ids.isNotEmpty()) {
            sendBroadcast(
                Intent(this, ClockWidget::class.java)
                    .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            )
        }
    }

    companion object {
        private const val LOCATION_PERMISSION_REQUEST = 1
        private const val LOCATION_TIMEOUT_MILLIS = 15_000L
    }
}
