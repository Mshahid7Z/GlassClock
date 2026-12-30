package com.glass.clock

internal enum class WeatherCondition(val label: String) {
    CLEAR("Clear"), PARTLY_CLOUDY("Partly cloudy"), CLOUDY("Cloudy"), FOG("Fog"),
    RAIN("Rain"), SNOW("Snow"), STORM("Thunderstorm"), UNKNOWN("Weather");

    fun icon(isDay: Boolean): Int = when (this) {
        CLEAR -> if (isDay) R.drawable.ic_sun else R.drawable.ic_moon
        PARTLY_CLOUDY -> if (isDay) R.drawable.ic_partly_day else R.drawable.ic_partly_night
        CLOUDY, UNKNOWN -> R.drawable.ic_cloud
        FOG -> R.drawable.ic_fog
        RAIN -> R.drawable.ic_rain
        SNOW -> R.drawable.ic_snow
        STORM -> R.drawable.ic_storm
    }

    companion object {
        fun fromCode(code: Int): WeatherCondition = when (code) {
            0 -> CLEAR
            1, 2 -> PARTLY_CLOUDY
            3 -> CLOUDY
            45, 48 -> FOG
            in 51..67, in 80..82 -> RAIN
            in 71..77, 85, 86 -> SNOW
            in 95..99 -> STORM
            else -> UNKNOWN
        }
    }
}
