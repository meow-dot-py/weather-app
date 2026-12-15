package cl.nestorida.weather.data.api

import cl.nestorida.weather.domain.WeatherException
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.util.Locale

class OpenMeteoClientTest {
    private lateinit var server: MockWebServer
    private lateinit var client: OpenMeteoClient
    private lateinit var originalLocale: Locale

    @Before
    fun setUp() {
        originalLocale = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag("es-CL"))
        server = MockWebServer()
        server.start()
        client = OpenMeteoClient(
            forecastBaseUrl = server.url("/v1/forecast"),
            airQualityBaseUrl = server.url("/v1/air-quality"),
            geocodingBaseUrl = server.url("/v1/search"),
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
        Locale.setDefault(originalLocale)
    }

    @Test
    fun fetchForecastUsesDotDecimalsAndMapsValidPayloadWithNullableOptionals() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "timezone": "America/Santiago",
                  "utc_offset_seconds": -10800,
                  "current": {
                    "time": 1797352200,
                    "temperature_2m": 13.4,
                    "apparent_temperature": null,
                    "relative_humidity_2m": 93.0,
                    "precipitation": 0.0,
                    "weather_code": 0,
                    "pressure_msl": 1013.2,
                    "wind_speed_10m": 11.1,
                    "cloud_cover": 12.0,
                    "dew_point_2m": 11.2,
                    "visibility": 16000.0,
                    "is_day": 0
                  },
                  "hourly": {
                    "time": [1797350400, 1797354000],
                    "temperature_2m": [13.0, null],
                    "precipitation_probability": [0.0, null],
                    "precipitation": [0.0, 0.2],
                    "weather_code": [0, 2],
                    "wind_gusts_10m": [16.5, 20.0],
                    "is_day": [0, 1]
                  },
                  "daily": {
                    "time": [1797303600],
                    "weather_code": [1],
                    "temperature_2m_max": [22.0],
                    "temperature_2m_min": [13.0],
                    "uv_index_max": [null],
                    "precipitation_sum": [0.0],
                    "wind_gusts_10m_max": [38.0],
                    "sunrise": [1797326640],
                    "sunset": [1797378660]
                  }
                }
                """.trimIndent(),
            ),
        )

        val dto = client.fetchForecast(-33.45694, -70.64827)
        val req = server.takeRequest()
        assertTrue(req.path!!.contains("latitude=-33.45694"))
        assertTrue(req.path!!.contains("longitude=-70.64827"))
        assertEquals(OpenMeteoClient.USER_AGENT, req.getHeader("User-Agent"))

        val payload = client.mapToCanonicalPayload(dto, airQuality = null)
        assertEquals("America/Santiago", payload.timezone)
        assertEquals(-10800, payload.utcOffsetSeconds)
        assertEquals(13.4, payload.current.temperatureC, 0.001)
        assertNull(payload.current.apparentTemperatureC)
        assertEquals(false, payload.current.isDay)
        assertNull(payload.current.usAqi)
        assertEquals(2, payload.hourly.size)
        assertNull(payload.hourly[1].temperatureC)
        assertEquals(1, payload.daily.size)
    }

    @Test
    fun malformedPayloadMissingRequiredFieldsThrowsMalformedResponse() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "timezone": "UTC",
                  "current": { "time": 1797352200, "temperature_2m": null },
                  "hourly": { "time": [1797350400] },
                  "daily": { "time": [1797303600], "temperature_2m_max": [20.0], "temperature_2m_min": [10.0] }
                }
                """.trimIndent(),
            ),
        )
        val dto = client.fetchForecast(0.0, 0.0)
        try {
            client.mapToCanonicalPayload(dto, null)
            fail("Expected WeatherException.MalformedResponse")
        } catch (e: WeatherException.MalformedResponse) {
            assertTrue(e.message!!.contains("temperature_2m"))
        }
    }

    @Test
    fun http429AndOpenMeteoErrorJsonParsedCleanly() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(429)
                .setBody("""{"error":true,"reason":"Minutely API request limit exceeded"}"""),
        )
        try {
            client.fetchForecast(-33.45, -70.64)
            fail("Expected WeatherException.RateLimited")
        } catch (e: WeatherException.RateLimited) {
            assertEquals("Minutely API request limit exceeded", e.message)
        }

        server.enqueue(MockResponse().setResponseCode(500).setBody("Internal Server Error"))
        try {
            client.fetchForecast(-33.45, -70.64)
            fail("Expected WeatherException.Http")
        } catch (e: WeatherException.Http) {
            assertEquals(500, e.statusCode)
        }
    }

    @Test
    fun geocodingWithoutResultsKeyReturnsEmptyList() = runTest {
        server.enqueue(MockResponse().setBody("""{"generationtime_ms": 0.42}"""))
        val empty = client.searchCities("zzzzzzzzz")
        assertTrue(empty.isEmpty())

        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "results": [
                    {"id": 1880252, "name": "Singapore", "country": "Singapore", "latitude": 1.29, "longitude": 103.85}
                  ]
                }
                """.trimIndent(),
            ),
        )
        val results = client.searchCities("Singapore")
        assertEquals(1, results.size)
        assertNull(results[0].region)
        assertEquals("geo_1880252", results[0].toSavedCity().id)
    }
}
