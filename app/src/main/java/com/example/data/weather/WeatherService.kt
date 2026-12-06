package com.example.data.weather

import android.annotation.SuppressLint
import android.content.Context
import android.location.Geocoder
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.squareup.moshi.Json
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

enum class WeatherMood {
    CLEAR,
    PARTLY_CLOUDY,
    CLOUDY,
    FOG,
    RAIN,
    SNOW,
    STORM,
}

data class HourlyForecastPoint(
    val hourLabel: String,
    val tempC: Double,
    val precipChance: Int,
    val weatherCode: Int,
    val mood: WeatherMood,
)

data class WeatherSnapshot(
    val cityName: String,
    val latitude: Double,
    val longitude: Double,
    val currentTempC: Double,
    val feelsLikeC: Double,
    val highTempC: Double,
    val lowTempC: Double,
    val precipChance: Int,
    val windKmh: Double,
    val weatherCode: Int,
    val conditionLabel: String,
    val mood: WeatherMood,
    val hourly: List<HourlyForecastPoint>,
    val fetchedAtMillis: Long = System.currentTimeMillis(),
) {
    fun displayTemp(tempC: Double, useFahrenheit: Boolean): String {
        val value = if (useFahrenheit) (tempC * 9.0 / 5.0 + 32.0) else tempC
        return "${value.roundToInt()}°"
    }
}

data class GeocodedCity(
    val name: String,
    val country: String?,
    val admin1: String?,
    val latitude: Double,
    val longitude: Double,
) {
    val displayLabel: String
        get() = listOfNotNull(name, admin1?.takeIf { it != name }, country).joinToString(", ")
}

// --- Open-Meteo DTOs ---
data class OpenMeteoResponse(
    val current: CurrentBlock? = null,
    val hourly: HourlyBlock? = null,
    val daily: DailyBlock? = null,
)

data class CurrentBlock(
    @Json(name = "temperature_2m") val temperature2m: Double? = null,
    @Json(name = "apparent_temperature") val apparentTemperature: Double? = null,
    @Json(name = "weather_code") val weatherCode: Int? = null,
    @Json(name = "wind_speed_10m") val windSpeed10m: Double? = null,
)

data class HourlyBlock(
    val time: List<String>? = null,
    @Json(name = "temperature_2m") val temperature2m: List<Double>? = null,
    @Json(name = "precipitation_probability") val precipitationProbability: List<Int>? = null,
    @Json(name = "weather_code") val weatherCode: List<Int>? = null,
)

data class DailyBlock(
    @Json(name = "temperature_2m_max") val temperature2mMax: List<Double>? = null,
    @Json(name = "temperature_2m_min") val temperature2mMin: List<Double>? = null,
    @Json(name = "precipitation_probability_max") val precipitationProbabilityMax: List<Int>? = null,
)

data class GeocodingResponse(
    val results: List<GeocodingResultDto>? = null,
)

data class GeocodingResultDto(
    val name: String = "",
    val country: String? = null,
    val admin1: String? = null,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
)

interface OpenMeteoForecastApi {
    @GET("v1/forecast")
    suspend fun getForecast(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("current") current: String = "temperature_2m,apparent_temperature,weather_code,wind_speed_10m",
        @Query("hourly") hourly: String = "temperature_2m,precipitation_probability,weather_code",
        @Query("daily") daily: String = "temperature_2m_max,temperature_2m_min,precipitation_probability_max",
        @Query("forecast_days") forecastDays: Int = 2,
        @Query("timezone") timezone: String = "auto",
    ): OpenMeteoResponse
}

interface OpenMeteoGeocodingApi {
    @GET("v1/search")
    suspend fun searchCity(
        @Query("name") name: String,
        @Query("count") count: Int = 6,
        @Query("language") language: String = "en",
        @Query("format") format: String = "json",
    ): GeocodingResponse
}

class WeatherRepository(private val appContext: Context) {

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val forecastApi: OpenMeteoForecastApi = Retrofit.Builder()
        .baseUrl("https://api.open-meteo.com/")
        .client(httpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(OpenMeteoForecastApi::class.java)

    private val geocodingApi: OpenMeteoGeocodingApi = Retrofit.Builder()
        .baseUrl("https://geocoding-api.open-meteo.com/")
        .client(httpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(OpenMeteoGeocodingApi::class.java)

    suspend fun fetchWeather(cityName: String, lat: Double, lon: Double): Result<WeatherSnapshot> {
        return try {
            val response = withContext(Dispatchers.IO) {
                forecastApi.getForecast(latitude = lat, longitude = lon)
            }
            val current = response.current
            val code = current?.weatherCode ?: 0
            val (label, mood) = mapWmoCode(code)
            val tempC = current?.temperature2m ?: 0.0
            val feelsC = current?.apparentTemperature ?: tempC
            val wind = current?.windSpeed10m ?: 0.0
            val highC = response.daily?.temperature2mMax?.firstOrNull() ?: tempC
            val lowC = response.daily?.temperature2mMin?.firstOrNull() ?: tempC
            val dailyPrecip = response.daily?.precipitationProbabilityMax?.firstOrNull() ?: 0

            val times = response.hourly?.time.orEmpty()
            val temps = response.hourly?.temperature2m.orEmpty()
            val precips = response.hourly?.precipitationProbability.orEmpty()
            val codes = response.hourly?.weatherCode.orEmpty()

            val nowHour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
            val startIdx = nowHour.coerceIn(0, (times.size - 1).coerceAtLeast(0))
            val hourlyPoints = (startIdx until minOf(startIdx + 12, times.size)).map { i ->
                val rawTime = times[i]
                val hourStr = if (i == startIdx) "Now" else rawTime.substringAfter("T", "00:00").take(5)
                val hCode = codes.getOrNull(i) ?: code
                HourlyForecastPoint(
                    hourLabel = hourStr,
                    tempC = temps.getOrNull(i) ?: tempC,
                    precipChance = precips.getOrNull(i) ?: 0,
                    weatherCode = hCode,
                    mood = mapWmoCode(hCode).second,
                )
            }

            Result.success(
                WeatherSnapshot(
                    cityName = cityName,
                    latitude = lat,
                    longitude = lon,
                    currentTempC = tempC,
                    feelsLikeC = feelsC,
                    highTempC = highC,
                    lowTempC = lowC,
                    precipChance = dailyPrecip,
                    windKmh = wind,
                    weatherCode = code,
                    conditionLabel = label,
                    mood = mood,
                    hourly = hourlyPoints,
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun searchCities(query: String): Result<List<GeocodedCity>> {
        val trimmed = query.trim()
        if (trimmed.length < 2) return Result.success(emptyList())
        return try {
            val res = withContext(Dispatchers.IO) { geocodingApi.searchCity(trimmed) }
            val mapped = res.results.orEmpty().map {
                GeocodedCity(
                    name = it.name,
                    country = it.country,
                    admin1 = it.admin1,
                    latitude = it.latitude,
                    longitude = it.longitude,
                )
            }
            Result.success(mapped)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Caller must confirm ACCESS_COARSE_LOCATION has been granted first. */
    @SuppressLint("MissingPermission")
    suspend fun getApproximateLocation(): Result<GeocodedCity> {
        return try {
            val client = LocationServices.getFusedLocationProviderClient(appContext)
            val cts = CancellationTokenSource()
            val loc = try {
                client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token).await()
            } catch (_: Exception) {
                null
            } ?: client.lastLocation.await()
                ?: return Result.failure(IllegalStateException("Location unavailable. Try searching for your city."))

            val resolvedName = withContext(Dispatchers.IO) {
                try {
                    @Suppress("DEPRECATION")
                    val list = Geocoder(appContext, Locale.getDefault())
                        .getFromLocation(loc.latitude, loc.longitude, 1)
                    val addr = list?.firstOrNull()
                    addr?.locality ?: addr?.subAdminArea ?: addr?.adminArea ?: "Current area"
                } catch (_: Exception) {
                    "Current area"
                }
            }
            Result.success(
                GeocodedCity(
                    name = resolvedName,
                    country = null,
                    admin1 = null,
                    latitude = loc.latitude,
                    longitude = loc.longitude,
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        fun mapWmoCode(code: Int): Pair<String, WeatherMood> = when (code) {
            0 -> "Clear sky" to WeatherMood.CLEAR
            1 -> "Mostly clear" to WeatherMood.CLEAR
            2 -> "Partly cloudy" to WeatherMood.PARTLY_CLOUDY
            3 -> "Overcast" to WeatherMood.CLOUDY
            45, 48 -> "Foggy" to WeatherMood.FOG
            51, 53, 55, 56, 57 -> "Light drizzle" to WeatherMood.RAIN
            61, 63, 65, 66, 67 -> "Rain" to WeatherMood.RAIN
            71, 73, 75, 77 -> "Snow" to WeatherMood.SNOW
            80, 81, 82 -> "Rain showers" to WeatherMood.RAIN
            85, 86 -> "Snow showers" to WeatherMood.SNOW
            95, 96, 99 -> "Thunderstorm" to WeatherMood.STORM
            else -> "Clear" to WeatherMood.CLEAR
        }
    }
}
