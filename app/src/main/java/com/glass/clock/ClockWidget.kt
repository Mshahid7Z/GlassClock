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

                SearchActions.bind(context, views)

                val location = DeviceLocation.refreshWeatherLocation(context)
                views.setTextViewText(R.id.city, location.cityName)
                views.setTextViewText(R.id.place, "•  ${location.cityName}")
                try {
                    showWeather(views, location)
                } catch (exception: IOException) {
                    views.setTextViewText(R.id.range, "Tap to retry")
                } catch (exception: JSONException) {
                    views.setTextViewText(R.id.range, "Tap to retry")
                }
                manager.updateAppWidget(ids, views)
            } finally {
                pending.finish()
            }
        }
    }

    private fun showWeather(views: RemoteViews, location: WeatherLocation) {
        val coordinates = location.coordinates
        val connection = URL(
            "https://api.open-meteo.com/v1/forecast?latitude=${coordinates.latitude}" +
                "&longitude=${coordinates.longitude}&current=temperature_2m,weather_code,is_day" +
                "&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1"
        ).openConnection().apply {
            connectTimeout = 3000
            readTimeout = 3000
        }
        val json = JSONObject(connection.getInputStream().bufferedReader().use { it.readText() })
        val now = json.getJSONObject("current")
        val daily = json.getJSONObject("daily")
        val high = daily.getJSONArray("temperature_2m_max").getDouble(0).roundToInt()
        val low = daily.getJSONArray("temperature_2m_min").getDouble(0).roundToInt()
        val condition = WeatherCondition.fromCode(now.getInt("weather_code"))

        views.setTextViewText(R.id.weather, "${now.getDouble("temperature_2m").roundToInt()}°")
        views.setImageViewResource(R.id.icon, condition.icon(now.getInt("is_day") == 1))
        views.setTextViewText(R.id.city, "${location.cityName} • ${condition.label}")
        views.setTextViewText(R.id.range, "H $high°  L $low°")
    }
}
