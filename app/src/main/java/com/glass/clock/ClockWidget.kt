package com.glass.clock

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.URL
import kotlin.concurrent.thread
import kotlin.math.roundToInt

class ClockWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        thread(name = "GlassClock-weather") {
            try {
                val views = RemoteViews(context.packageName, R.layout.widget)
                val refresh = Intent(context, ClockWidget::class.java)
                    .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                val refreshPendingIntent = PendingIntent.getBroadcast(
                    context,
                    0,
                    refresh,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.root, refreshPendingIntent)

                val location = DeviceLocation.refreshWeatherLocation(context)
                views.setTextViewText(R.id.city, location.cityName)
                views.setTextViewText(R.id.weather, try {
                    weather(location.coordinates)
                } catch (exception: IOException) {
                    "Tap to retry"
                } catch (exception: JSONException) {
                    "Tap to retry"
                })
                manager.updateAppWidget(ids, views)
            } finally {
                pending.finish()
            }
        }
    }

    private fun weather(coordinates: WeatherCoordinates): String {
        val connection = URL(
            "https://api.open-meteo.com/v1/forecast?latitude=${coordinates.latitude}" +
                "&longitude=${coordinates.longitude}&current=temperature_2m,weather_code"
        ).openConnection().apply {
            connectTimeout = 3000
            readTimeout = 3000
        }
        val now = JSONObject(connection.getInputStream().bufferedReader().use { it.readText() })
            .getJSONObject("current")
        val sky = when (now.getInt("weather_code")) {
            0 -> "Clear"
            1, 2 -> "Partly cloudy"
            3 -> "Cloudy"
            45, 48 -> "Fog"
            in 51..67, in 80..82 -> "Rain"
            in 71..77, 85, 86 -> "Snow"
            else -> "Thunderstorm"
        }
        return "${now.getDouble("temperature_2m").roundToInt()}°C · $sky"
    }
}
