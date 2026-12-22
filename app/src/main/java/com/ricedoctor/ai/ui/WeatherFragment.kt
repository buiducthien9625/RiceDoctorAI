package com.ricedoctor.ai.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import android.view.View
import android.widget.AdapterView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.ricedoctor.ai.R
import com.ricedoctor.ai.domain.WeatherRiskEvaluator
import com.ricedoctor.ai.model.RiceRegion
import com.ricedoctor.ai.model.RiskLevel
import com.ricedoctor.ai.model.WeatherFetchResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class WeatherFragment : PageFragment() {
    private var selectedRegion: RiceRegion? = null
    private var pendingLocationAction: (() -> Unit)? = null

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        val ok = granted[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            granted[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (ok) {
            pendingLocationAction?.invoke()
        } else {
            notice("Chưa cấp quyền vị trí. Bạn vẫn có thể chọn tỉnh hoặc tìm kiếm thủ công.")
        }
        pendingLocationAction = null
    }

    override fun render() {
        heading(
            "Thời tiết & Cảnh báo",
            "Đọc dữ liệu Open-Meteo API để ước lượng nguy cơ bệnh lá lúa theo thời tiết."
        )

        val regions = vm.weather.presetRegions
        val cached = vm.weather.loadCached()
        if (selectedRegion == null) {
            selectedRegion = cached?.let { RiceRegion(it.regionName, it.latitude, it.longitude) }
                ?: regions.first()
        }

        val controlCard = card()
        text(controlCard, "Chọn khu vực trồng lúa", 17f, true)
        val regionSpinner = spinner(
            controlCard,
            regions.map { it.name },
            regions.firstOrNull { it.name == selectedRegion?.name }?.name ?: regions.first().name
        )
        val searchBox = input(controlCard, "Hoặc nhập tên tỉnh/huyện (VD: Sóc Trăng, Hậu Giang)")

        val actionRow = row(controlCard)
        val searchCol = column(actionRow)
        val refreshCol = column(actionRow)

        val statusView = text(body, "", 14f, tint = color(R.color.muted))
        val contentContainer = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
        }
        body.addView(contentContainer, LinearLayout.LayoutParams(-1, -2))

        fun showSnapshot(result: WeatherFetchResult) {
            if (!isAdded) return
            contentContainer.removeAllViews()
            val s = result.snapshot
            val alerts = WeatherRiskEvaluator.evaluate(s, vm.knowledge.diseases)
            val highCount = alerts.count { it.level == RiskLevel.HIGH }
            val medCount = alerts.count { it.level == RiskLevel.MEDIUM }

            statusView.text = result.notice ?: (
                "Đã cập nhật lúc ${date(s.fetchedAtMs)} · Nguồn: Open-Meteo API"
            )
            statusView.setTextColor(
                color(if (result.fromCache) R.color.warning else R.color.muted)
            )

            // Card thời tiết hiện tại
            val weatherCard = card(contentContainer)
            text(weatherCard, s.regionName, 20f, true)
            text(
                weatherCard,
                WeatherRiskEvaluator.describeWeatherCode(s.weatherCode),
                14f,
                tint = color(R.color.muted)
            )
            text(
                weatherCard,
                String.format(Locale.forLanguageTag("vi-VN"), "%.1f°C", s.temperature),
                34f,
                true,
                color(R.color.primary)
            )
            val r1 = row(weatherCard)
            val c1 = column(r1)
            text(c1, "Độ ẩm", 12f, tint = color(R.color.muted))
            text(c1, "${s.humidity}%", 16f, true)
            val c2 = column(r1)
            text(c2, "Điểm sương", 12f, tint = color(R.color.muted))
            text(c2, String.format(Locale.forLanguageTag("vi-VN"), "%.1f°C", s.dewPoint), 16f, true)

            val r2 = row(weatherCard)
            val c3 = column(r2)
            text(c3, "Lượng mưa (hiện tại / ngày)", 12f, tint = color(R.color.muted))
            text(
                c3,
                String.format(
                    Locale.forLanguageTag("vi-VN"),
                    "%.1f / %.1f mm",
                    s.precipitation,
                    s.dailyPrecipitation
                ),
                16f,
                true
            )
            val c4 = column(r2)
            text(c4, "Tốc độ gió", 12f, tint = color(R.color.muted))
            text(
                c4,
                String.format(Locale.forLanguageTag("vi-VN"), "%.1f km/h", s.windSpeed),
                16f,
                true
            )

            val summaryText = when {
                highCount > 0 -> "Cảnh báo: $highCount bệnh nguy cơ cao, $medCount bệnh nguy cơ trung bình."
                medCount > 0 -> "Lưu ý: $medCount bệnh ở mức nguy cơ trung bình."
                else -> "Điều kiện thời tiết hiện tại tương đối thuận lợi, nguy cơ bệnh thấp."
            }
            text(
                weatherCard,
                summaryText,
                14f,
                true,
                color(if (highCount > 0) R.color.danger else if (medCount > 0) R.color.warning else R.color.primary)
            )

            // Danh sách cảnh báo bệnh
            text(contentContainer, "Cảnh báo nguy cơ bệnh (nhấn để xem chi tiết)", 18f, true)
            alerts.forEach { alert ->
                val alertCard = card(contentContainer)
                val badgeColor = when (alert.level) {
                    RiskLevel.HIGH -> color(R.color.danger)
                    RiskLevel.MEDIUM -> color(R.color.warning)
                    RiskLevel.LOW -> color(R.color.primary)
                }
                text(alertCard, "Nguy cơ ${alert.level.label.uppercase(Locale.forLanguageTag("vi-VN"))}", 12f, true, badgeColor)
                text(alertCard, alert.vietnameseName, 18f, true)
                text(alertCard, alert.englishName, 13f, tint = color(R.color.muted))
                text(alertCard, alert.reason, 14f)
                text(alertCard, "Khuyến nghị: ${alert.advice}", 14f, tint = color(R.color.muted))
                alertCard.setOnClickListener {
                    showDisease(vm.knowledge.disease(alert.diseaseId))
                }
            }

            // Dự báo 3 ngày tới
            if (s.forecast.isNotEmpty()) {
                val forecastCard = card(contentContainer)
                text(forecastCard, "Dự báo 3 ngày tới", 18f, true)
                s.forecast.forEach { day ->
                    text(
                        forecastCard,
                        String.format(
                            Locale.forLanguageTag("vi-VN"),
                            "• %s: %.1f°C – %.1f°C · Mưa %.1f mm · Gió tối đa %.1f km/h",
                            day.date,
                            day.tempMin,
                            day.tempMax,
                            day.precipitationSum,
                            day.windSpeedMax
                        ),
                        14f
                    )
                }
            }

            text(
                contentContainer,
                "Cảnh báo được suy luận theo quy tắc thời tiết tham khảo, không thay thế kiểm tra thực địa hoặc tư vấn cán bộ BVTV.",
                13f,
                tint = color(R.color.muted)
            )
        }

        fun loadWeather(region: RiceRegion) {
            selectedRegion = region
            statusView.text = "Đang tải dữ liệu thời tiết cho ${region.name}..."
            statusView.setTextColor(color(R.color.muted))
            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    val result = withContext(Dispatchers.IO) { vm.weather.fetchWeather(region) }
                    showSnapshot(result)
                } catch (e: Exception) {
                    if (!isAdded) return@launch
                    statusView.text = "Không tải được thời tiết. Hãy kiểm tra kết nối Internet và thử lại."
                    statusView.setTextColor(color(R.color.danger))
                }
            }
        }

        button(searchCol, "Tìm địa phương", true) {
            val query = searchBox.text.toString().trim()
            if (query.length < 2) {
                notice("Nhập ít nhất 2 ký tự tên tỉnh/huyện.")
                return@button
            }
            statusView.text = "Đang tìm địa phương \"$query\"..."
            statusView.setTextColor(color(R.color.muted))
            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    val found = withContext(Dispatchers.IO) { vm.weather.searchRegion(query) }
                    if (!isAdded) return@launch
                    when {
                        found.isEmpty() -> {
                            statusView.text = "Không tìm thấy địa phương phù hợp với \"$query\"."
                            statusView.setTextColor(color(R.color.warning))
                        }
                        found.size == 1 -> loadWeather(found.first())
                        else -> {
                            MaterialAlertDialogBuilder(requireContext())
                                .setTitle("Chọn địa phương")
                                .setItems(found.map { it.name }.toTypedArray()) { _, idx ->
                                    loadWeather(found[idx])
                                }
                                .setNegativeButton("Hủy", null)
                                .show()
                        }
                    }
                } catch (e: Exception) {
                    if (!isAdded) return@launch
                    statusView.text = "Lỗi tìm kiếm địa phương. Kiểm tra kết nối mạng."
                    statusView.setTextColor(color(R.color.danger))
                }
            }
        }

        button(refreshCol, "Cập nhật") {
            loadWeather(selectedRegion ?: regions.first())
        }

        button(controlCard, "Dùng vị trí hiện tại (GPS)", true) {
            requestCurrentLocationWeather(statusView) { region -> loadWeather(region) }
        }

        var firstSpinnerCall = true
        regionSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (firstSpinnerCall) {
                    firstSpinnerCall = false
                    return
                }
                loadWeather(regions[position])
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        if (cached != null) {
            showSnapshot(
                WeatherFetchResult(
                    snapshot = cached,
                    fromCache = true,
                    notice = "Đang hiển thị dữ liệu lưu lúc ${date(cached.fetchedAtMs)}. Đang cập nhật mới..."
                )
            )
        }
        loadWeather(selectedRegion ?: regions.first())
    }

    private fun hasLocationPermission(): Boolean {
        val ctx = requireContext()
        return ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    private fun requestCurrentLocationWeather(statusView: TextView, onRegionReady: (RiceRegion) -> Unit) {
        if (!hasLocationPermission()) {
            pendingLocationAction = { requestCurrentLocationWeather(statusView, onRegionReady) }
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
            return
        }

        val lm = requireContext().getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        ).filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }

        if (providers.isEmpty()) {
            statusView.text = "GPS/Dịch vụ vị trí đang tắt. Hãy bật Vị trí trên thiết bị hoặc chọn tỉnh thủ công."
            statusView.setTextColor(color(R.color.warning))
            return
        }

        statusView.text = "Đang định vị GPS vị trí hiện tại..."
        statusView.setTextColor(color(R.color.muted))

        fun applyLocation(loc: Location) {
            viewLifecycleOwner.lifecycleScope.launch {
                val name = withContext(Dispatchers.IO) {
                    vm.weather.resolveRegionName(loc.latitude, loc.longitude)
                }
                if (isAdded) {
                    onRegionReady(RiceRegion(name, loc.latitude, loc.longitude))
                }
            }
        }

        val bestLastKnown = providers.mapNotNull { provider ->
            runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
        }.maxByOrNull { it.time }

        if (bestLastKnown != null && System.currentTimeMillis() - bestLastKnown.time < 15 * 60 * 1000L) {
            applyLocation(bestLastKnown)
            return
        }

        val targetProvider = providers.first()
        LocationManagerCompat.getCurrentLocation(
            lm,
            targetProvider,
            CancellationSignal(),
            ContextCompat.getMainExecutor(requireContext())
        ) { location ->
            if (!isAdded) return@getCurrentLocation
            val chosen = location ?: bestLastKnown
            if (chosen != null) {
                applyLocation(chosen)
            } else {
                statusView.text = "Không lấy được tọa độ GPS. Hãy kiểm tra vị trí trên thiết bị hoặc chọn tỉnh thủ công."
                statusView.setTextColor(color(R.color.danger))
            }
        }
    }
}
