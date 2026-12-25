package com.glass.clock

import org.junit.Assert.assertEquals
import org.junit.Test

class WeatherLocationResolverTest {
    @Test
    fun unavailableDeviceLocationUsesKayamkulam() {
        val fallback = WeatherLocationResolver.resolve(null, null)

        assertEquals(
            WeatherCoordinates(9.1817, 76.5009),
            fallback.coordinates
        )
        assertEquals("Kayamkulam", fallback.cityName)
    }

    @Test
    fun cachedLocationIsUsedWhenFreshLocationIsUnavailable() {
        val cached = WeatherLocation(
            WeatherCoordinates(12.9716, 77.5946),
            "Bengaluru"
        )

        assertEquals(cached, WeatherLocationResolver.resolve(null, cached))
    }

    @Test
    fun freshLocationTakesPrecedenceOverCachedLocation() {
        val fresh = WeatherLocation(
            WeatherCoordinates(1.3521, 103.8198),
            "Singapore"
        )
        val cached = WeatherLocation(
            WeatherCoordinates(9.1817, 76.5009),
            "Kayamkulam"
        )

        assertEquals(fresh, WeatherLocationResolver.resolve(fresh, cached))
    }
}
