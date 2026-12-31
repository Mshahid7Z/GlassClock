package com.glass.clock

import org.junit.Assert.assertEquals
import org.junit.Test

class WeatherConditionTest {
    @Test
    fun fromCodeMapsWeatherCodesToConditions() {
        val conditionsByCode = mapOf(
            0 to WeatherCondition.CLEAR,
            1 to WeatherCondition.PARTLY_CLOUDY,
            2 to WeatherCondition.PARTLY_CLOUDY,
            3 to WeatherCondition.CLOUDY,
            45 to WeatherCondition.FOG,
            48 to WeatherCondition.FOG,
            51 to WeatherCondition.RAIN,
            67 to WeatherCondition.RAIN,
            71 to WeatherCondition.SNOW,
            77 to WeatherCondition.SNOW,
            80 to WeatherCondition.RAIN,
            82 to WeatherCondition.RAIN,
            85 to WeatherCondition.SNOW,
            86 to WeatherCondition.SNOW,
            95 to WeatherCondition.STORM,
            99 to WeatherCondition.STORM
        )

        conditionsByCode.forEach { (code, expected) ->
            assertEquals("Weather code $code", expected, WeatherCondition.fromCode(code))
        }
    }

    @Test
    fun unknownCodesMapToUnknown() {
        listOf(-1, 4, 49, 68, 100).forEach { code ->
            assertEquals("Weather code $code", WeatherCondition.UNKNOWN, WeatherCondition.fromCode(code))
        }
    }

    @Test
    fun iconUsesDayAndNightVariantsForClearAndPartlyCloudy() {
        assertEquals(R.drawable.ic_sun, WeatherCondition.CLEAR.icon(isDay = true))
        assertEquals(R.drawable.ic_moon, WeatherCondition.CLEAR.icon(isDay = false))
        assertEquals(R.drawable.ic_partly_day, WeatherCondition.PARTLY_CLOUDY.icon(isDay = true))
        assertEquals(R.drawable.ic_partly_night, WeatherCondition.PARTLY_CLOUDY.icon(isDay = false))
    }
}
