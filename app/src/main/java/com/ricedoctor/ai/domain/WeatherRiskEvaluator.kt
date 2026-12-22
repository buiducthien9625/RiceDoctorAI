package com.ricedoctor.ai.domain

import com.ricedoctor.ai.model.DiseaseInfo
import com.ricedoctor.ai.model.DiseaseRiskAlert
import com.ricedoctor.ai.model.RiskLevel
import com.ricedoctor.ai.model.WeatherSnapshot
import java.util.Locale

object WeatherRiskEvaluator {

    fun evaluate(snapshot: WeatherSnapshot, diseases: List<DiseaseInfo>): List<DiseaseRiskAlert> {
        val byId = diseases.associateBy { it.id }
        val temp = snapshot.temperature
        val hum = snapshot.humidity
        val dewGap = temp - snapshot.dewPoint
        val rainNow = snapshot.precipitation
        val dailyRain = snapshot.dailyPrecipitation
        val windNow = snapshot.windSpeed
        val dailyWind = snapshot.dailyWindMax

        val alerts = mutableListOf<DiseaseRiskAlert>()

        fun addAlert(id: Int, level: RiskLevel, reason: String, advice: String) {
            val d = byId[id] ?: return
            alerts += DiseaseRiskAlert(id, d.vietnameseName, d.englishName, level, reason, advice)
        }

        // ID 3: Bệnh đạo ôn lá (Leaf Blast) – ưa trời mát, ẩm độ cao, sương đêm kéo dài
        val blast = when {
            temp in 18.0..28.0 && (hum >= 85 || dewGap <= 2.0) -> Triple(
                RiskLevel.HIGH,
                "Trời mát (${fmt(temp)}°C), ẩm độ $hum% và chênh lệch điểm sương ${fmt(dewGap)}°C — thuận lợi cho nấm đạo ôn phát tán.",
                "Hạn chế bón thừa đạm, thăm đồng vào sáng sớm để phát hiện sớm vết hình thoi."
            )
            temp in 18.0..30.0 && (hum >= 75 || dewGap <= 3.5) -> Triple(
                RiskLevel.MEDIUM,
                "Nhiệt độ ${fmt(temp)}°C kèm ẩm độ $hum% có thể tạo sương nhẹ vào đêm và sáng sớm.",
                "Theo dõi ruộng lúa giai đoạn đẻ nhánh và làm đòng, giữ mực nước hợp lý."
            )
            else -> Triple(
                RiskLevel.LOW,
                "Nhiệt độ ${fmt(temp)}°C và ẩm độ $hum% hiện ít thuận lợi cho nấm đạo ôn bùng phát.",
                "Duy trì chăm sóc và thăm đồng định kỳ."
            )
        }
        addAlert(3, blast.first, blast.second, blast.third)

        // ID 0: Bệnh bạc lá (Bacterial Leaf Blight) – ưa mưa lớn kèm gió mạnh gây xây xát lá
        val blb = when {
            (rainNow >= 5.0 || dailyRain >= 20.0) && (windNow >= 18.0 || dailyWind >= 25.0) -> Triple(
                RiskLevel.HIGH,
                "Mưa lớn (${fmt(maxOf(rainNow, dailyRain))} mm) kết hợp gió mạnh (${fmt(maxOf(windNow, dailyWind))} km/h) dễ làm rách lá, vi khuẩn xâm nhập.",
                "Khơi thông thoát nước, tránh để nước tràn giữa các ruộng và không bón thêm đạm."
            )
            rainNow >= 1.5 || dailyRain >= 10.0 || windNow >= 22.0 -> Triple(
                RiskLevel.MEDIUM,
                "Có mưa (${fmt(dailyRain)} mm/ngày) hoặc gió khá mạnh (${fmt(windNow)} km/h), làm tăng nguy cơ lây lan qua mép lá.",
                "Kiểm tra mép lá và chóp lá sau mưa gió để phát hiện sớm vết úng nước."
            )
            else -> Triple(
                RiskLevel.LOW,
                "Lượng mưa thấp (${fmt(dailyRain)} mm/ngày) và gió nhẹ (${fmt(windNow)} km/h), nguy cơ lây lan bạc lá thấp.",
                "Tiếp tục bón phân cân đối và quản lý nước tốt."
            )
        }
        addAlert(0, blb.first, blb.second, blb.third)

        // ID 5: Bệnh khô vằn (Sheath Blight) – ưa thời tiết nóng ẩm
        val sheath = when {
            temp in 28.0..35.0 && hum >= 80 -> Triple(
                RiskLevel.HIGH,
                "Thời tiết nóng ẩm (${fmt(temp)}°C, ẩm độ $hum%) rất thuận lợi cho nấm khô vằn phát triển từ bẹ lá.",
                "Giữ ruộng thông thoáng, kiểm tra phần bẹ sát mặt nước ở những ruộng gieo sạ dày."
            )
            temp in 26.0..36.0 && hum >= 72 -> Triple(
                RiskLevel.MEDIUM,
                "Nền nhiệt ${fmt(temp)}°C và ẩm độ $hum% ở mức ấm ẩm, nấm khô vằn có thể phát sinh cục bộ.",
                "Tránh bón dư đạm và quan sát kỹ các khóm lúa rậm rạp."
            )
            else -> Triple(
                RiskLevel.LOW,
                "Điều kiện nhiệt – ẩm hiện tại (${fmt(temp)}°C, $hum%) ít thuận lợi cho bệnh khô vằn.",
                "Duy trì mật độ và chế độ nước phù hợp."
            )
        }
        addAlert(5, sheath.first, sheath.second, sheath.third)

        // ID 4: Bệnh cháy lá (Leaf scald) – ưa ẩm độ cao và mưa rải rác kéo dài
        val scald = when {
            hum >= 88 && (rainNow > 0.5 || dailyRain >= 10.0) -> Triple(
                RiskLevel.HIGH,
                "Ẩm độ rất cao ($hum%) kèm mưa (${fmt(dailyRain)} mm/ngày) tạo môi trường ẩm ướt kéo dài cho bệnh cháy lá.",
                "Thoát nước tốt, tránh để ruộng ngập úng lâu và theo dõi dải tổn thương gần chóp lá."
            )
            hum >= 80 && (rainNow > 0.0 || dailyRain >= 3.0) -> Triple(
                RiskLevel.MEDIUM,
                "Độ ẩm $hum% kèm mưa nhẹ có thể làm tăng nguy cơ xuất hiện cháy lá do nấm.",
                "Quan sát chóp lá ở các ruộng bón nhiều đạm."
            )
            else -> Triple(
                RiskLevel.LOW,
                "Ẩm độ ($hum%) và lượng mưa hiện tại chưa tạo điều kiện mạnh cho bệnh cháy lá.",
                "Giữ vệ sinh đồng ruộng và theo dõi định kỳ."
            )
        }
        addAlert(4, scald.first, scald.second, scald.third)

        // ID 1: Bệnh đốm nâu (Brown Spot) – hay gặp khi cây suy yếu do nắng nóng/khô hạn hoặc ẩm kéo dài
        val brownSpot = when {
            temp >= 33.0 && hum <= 60 -> Triple(
                RiskLevel.HIGH,
                "Nắng nóng (${fmt(temp)}°C) và độ ẩm thấp ($hum%) dễ làm lúa suy yếu, tăng nguy cơ bệnh đốm nâu.",
                "Đảm bảo đủ nước và bổ sung dinh dưỡng cân đối (nhất là kali, lân) giúp cây khỏe."
            )
            temp in 25.0..31.0 && hum >= 85 && dailyRain >= 10.0 -> Triple(
                RiskLevel.MEDIUM,
                "Thời tiết ấm (${fmt(temp)}°C), ẩm cao ($hum%) và có mưa thuận lợi cho bào tử nấm đốm nâu nảy mầm.",
                "Kiểm tra lá và bẹ trên các chân đất nghèo dinh dưỡng."
            )
            temp >= 31.0 || hum >= 80 -> Triple(
                RiskLevel.MEDIUM,
                "Điều kiện thời tiết (${fmt(temp)}°C, ẩm $hum%) cần lưu ý theo dõi sức khỏe cây và dinh dưỡng đất.",
                "Bón phân cân đối và theo dõi các đốm nâu nhỏ trên lá."
            )
            else -> Triple(
                RiskLevel.LOW,
                "Thời tiết ôn hòa (${fmt(temp)}°C, ẩm $hum%), nguy cơ bùng phát đốm nâu thấp.",
                "Duy trì chế độ dinh dưỡng và giống khỏe."
            )
        }
        addAlert(1, brownSpot.first, brownSpot.second, brownSpot.third)

        return alerts.sortedWith(
            compareByDescending<DiseaseRiskAlert> { it.level.weight }
                .thenBy { byId[it.diseaseId]?.spreadRank ?: Int.MAX_VALUE }
        )
    }

    fun describeWeatherCode(code: Int): String = when (code) {
        0 -> "Trời quang đãng"
        1, 2 -> "Ít mây"
        3 -> "Nhiều mây"
        45, 48 -> "Có sương mù"
        51, 53, 55 -> "Mưa phùn"
        61, 63, 65 -> "Mưa rào"
        71, 73, 75 -> "Mưa lạnh"
        80, 81, 82 -> "Mưa rào rải rác"
        95, 96, 99 -> "Mưa dông"
        else -> "Thời tiết biến đổi"
    }

    private fun fmt(v: Double): String = String.format(Locale.forLanguageTag("vi-VN"), "%.1f", v)
}
