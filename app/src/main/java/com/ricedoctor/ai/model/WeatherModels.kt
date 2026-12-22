package com.ricedoctor.ai.model

import com.google.gson.annotations.SerializedName

data class RiceRegion(
    val name: String,
    val latitude: Double,
    val longitude: Double
)

data class OpenMeteoResponse(
    @SerializedName("current") val current: CurrentWeatherDto?,
    @SerializedName("daily") val daily: DailyWeatherDto?
)

data class CurrentWeatherDto(
    @SerializedName("time") val time: String?,
    @SerializedName("temperature_2m") val temperature: Double?,
    @SerializedName("relative_humidity_2m") val humidity: Int?,
    @SerializedName("dew_point_2m") val dewPoint: Double?,
    @SerializedName("precipitation") val precipitation: Double?,
    @SerializedName("wind_speed_10m") val windSpeed: Double?,
    @SerializedName("weather_code") val weatherCode: Int?
)

data class DailyWeatherDto(
    @SerializedName("time") val time: List<String>?,
    @SerializedName("temperature_2m_max") val tempMax: List<Double>?,
    @SerializedName("temperature_2m_min") val tempMin: List<Double>?,
    @SerializedName("precipitation_sum") val precipitationSum: List<Double>?,
    @SerializedName("wind_speed_10m_max") val windSpeedMax: List<Double>?
)

data class GeocodingResponse(
    @SerializedName("results") val results: List<GeocodingResultDto>?
)

data class GeocodingResultDto(
    @SerializedName("name") val name: String?,
    @SerializedName("admin1") val admin1: String?,
    @SerializedName("country") val country: String?,
    @SerializedName("latitude") val latitude: Double?,
    @SerializedName("longitude") val longitude: Double?
)

data class DailyForecast(
    val date: String,
    val tempMin: Double,
    val tempMax: Double,
    val precipitationSum: Double,
    val windSpeedMax: Double
)

data class WeatherSnapshot(
    val regionName: String,
    val latitude: Double,
    val longitude: Double,
    val temperature: Double,
    val humidity: Int,
    val dewPoint: Double,
    val precipitation: Double,
    val windSpeed: Double,
    val weatherCode: Int,
    val dailyPrecipitation: Double,
    val dailyWindMax: Double,
    val forecast: List<DailyForecast>,
    val fetchedAtMs: Long
)

enum class RiskLevel(val label: String, val weight: Int) {
    LOW("Thấp", 1),
    MEDIUM("Trung bình", 2),
    HIGH("Cao", 3)
}

data class DiseaseRiskAlert(
    val diseaseId: Int,
    val vietnameseName: String,
    val englishName: String,
    val level: RiskLevel,
    val reason: String,
    val advice: String
)

data class WeatherFetchResult(
    val snapshot: WeatherSnapshot,
    val fromCache: Boolean,
    val notice: String? = null
)
