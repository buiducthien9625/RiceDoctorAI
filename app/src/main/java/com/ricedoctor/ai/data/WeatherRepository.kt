package com.ricedoctor.ai.data

import android.content.Context
import android.location.Geocoder
import android.util.AtomicFile
import com.google.gson.Gson
import com.ricedoctor.ai.model.*
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit

class WeatherRepository(private val context: Context) {
    private val gson = Gson()
    private val cacheFile = AtomicFile(File(context.filesDir, "weather_cache.json"))
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val forecastApi: OpenMeteoForecastApi = Retrofit.Builder()
        .baseUrl("https://api.open-meteo.com/")
        .client(client)
        .addConverterFactory(GsonConverterFactory.create(gson))
        .build()
        .create(OpenMeteoForecastApi::class.java)

    private val geocodingApi: OpenMeteoGeocodingApi = Retrofit.Builder()
        .baseUrl("https://geocoding-api.open-meteo.com/")
        .client(client)
        .addConverterFactory(GsonConverterFactory.create(gson))
        .build()
        .create(OpenMeteoGeocodingApi::class.java)

    val presetRegions: List<RiceRegion> = listOf(
        RiceRegion("Cần Thơ", 10.0452, 105.7469),
        RiceRegion("An Giang (Long Xuyên)", 10.3864, 105.4352),
        RiceRegion("Đồng Tháp (Cao Lãnh)", 10.4592, 105.6325),
        RiceRegion("Kiên Giang (Rạch Giá)", 10.0125, 105.0809),
        RiceRegion("Long An (Tân An)", 10.5359, 106.4137),
        RiceRegion("Thái Bình", 20.4463, 106.3366),
        RiceRegion("Nam Định", 20.4388, 106.1621),
        RiceRegion("TP. Hồ Chí Minh", 10.8231, 106.6297)
    )

    suspend fun fetchWeather(region: RiceRegion): WeatherFetchResult {
        return try {
            val response = forecastApi.getForecast(region.latitude, region.longitude)
            val current = requireNotNull(response.current) { "Thiếu dữ liệu thời tiết hiện tại." }
            val daily = response.daily
            val forecasts = buildList {
                val dates = daily?.time.orEmpty()
                for (i in dates.indices) {
                    add(
                        DailyForecast(
                            date = dates[i],
                            tempMin = daily?.tempMin?.getOrNull(i) ?: 0.0,
                            tempMax = daily?.tempMax?.getOrNull(i) ?: 0.0,
                            precipitationSum = daily?.precipitationSum?.getOrNull(i) ?: 0.0,
                            windSpeedMax = daily?.windSpeedMax?.getOrNull(i) ?: 0.0
                        )
                    )
                }
            }
            val snapshot = WeatherSnapshot(
                regionName = region.name,
                latitude = region.latitude,
                longitude = region.longitude,
                temperature = current.temperature ?: 0.0,
                humidity = current.humidity ?: 0,
                dewPoint = current.dewPoint ?: 0.0,
                precipitation = current.precipitation ?: 0.0,
                windSpeed = current.windSpeed ?: 0.0,
                weatherCode = current.weatherCode ?: 0,
                dailyPrecipitation = forecasts.firstOrNull()?.precipitationSum ?: 0.0,
                dailyWindMax = forecasts.firstOrNull()?.windSpeedMax ?: 0.0,
                forecast = forecasts,
                fetchedAtMs = System.currentTimeMillis()
            )
            saveCache(snapshot)
            WeatherFetchResult(snapshot = snapshot, fromCache = false)
        } catch (e: Exception) {
            val cached = loadCached()
            if (cached != null) {
                WeatherFetchResult(
                    snapshot = cached,
                    fromCache = true,
                    notice = "Không thể kết nối máy chủ thời tiết. Đang hiển thị dữ liệu lưu gần nhất."
                )
            } else {
                throw e
            }
        }
    }

    suspend fun searchRegion(query: String): List<RiceRegion> {
        val clean = query.trim()
        if (clean.length < 2) return emptyList()
        val response = geocodingApi.search(name = clean)
        return response.results.orEmpty().mapNotNull { item ->
            val name = item.name ?: return@mapNotNull null
            val lat = item.latitude ?: return@mapNotNull null
            val lon = item.longitude ?: return@mapNotNull null
            val label = listOfNotNull(name, item.admin1, item.country)
                .distinct()
                .joinToString(", ")
            RiceRegion(label, lat, lon)
        }
    }

    @Suppress("DEPRECATION")
    fun resolveRegionName(latitude: Double, longitude: Double): String {
        val fallback = String.format(
            Locale.forLanguageTag("vi-VN"),
            "Vị trí hiện tại (%.2f, %.2f)",
            latitude,
            longitude
        )
        return runCatching {
            if (!Geocoder.isPresent()) return fallback
            val geocoder = Geocoder(context, Locale.forLanguageTag("vi-VN"))
            val addr = geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull() ?: return fallback
            val parts = listOfNotNull(
                addr.subAdminArea ?: addr.locality,
                addr.adminArea
            ).distinct().filter { it.isNotBlank() }
            if (parts.isNotEmpty()) "${parts.joinToString(", ")} (GPS)" else fallback
        }.getOrDefault(fallback)
    }

    @Synchronized
    fun loadCached(): WeatherSnapshot? {
        if (!cacheFile.baseFile.exists() && !File(cacheFile.baseFile.path + ".bak").exists()) return null
        return runCatching {
            cacheFile.openRead().bufferedReader().use { gson.fromJson(it, WeatherSnapshot::class.java) }
        }.getOrNull()
    }

    @Synchronized
    private fun saveCache(snapshot: WeatherSnapshot) {
        val output = cacheFile.startWrite()
        try {
            output.write(gson.toJson(snapshot).toByteArray(Charsets.UTF_8))
            cacheFile.finishWrite(output)
        } catch (e: Exception) {
            cacheFile.failWrite(output)
        }
    }
}
