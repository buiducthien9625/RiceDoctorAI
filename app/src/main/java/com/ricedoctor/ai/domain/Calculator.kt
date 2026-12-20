package com.ricedoctor.ai.domain

object Calculator {
    fun parse(text: String): Double = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 } ?: error("Vui lòng nhập số dương hợp lệ.")
    fun factor(unit: String, cong: Double): Double = when(unit) {
        "m²" -> 1.0
        "ha" -> 10000.0
        "công" -> cong.also { require(it.isFinite() && it > 0) }
        else -> error("Đơn vị không hợp lệ.")
    }
    fun estimate(area: Double, areaUnit: String, rate: Double, rateUnit: String, cong: Double): Double {
        require(area.isFinite() && area > 0 && rate.isFinite() && rate > 0)
        return (area * factor(areaUnit, cong) / factor(rateUnit, cong) * rate).also { require(it.isFinite()) }
    }
}
