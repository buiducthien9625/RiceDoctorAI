package com.ricedoctor.ai.ui

import android.content.Context
import android.graphics.*
import android.view.View
import android.widget.*
import androidx.lifecycle.lifecycleScope
import com.ricedoctor.ai.R
import com.ricedoctor.ai.model.ScanHistoryItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

class StatisticsFragment:PageFragment() {
    override fun render() {
        heading("Thống kê nhận diện","Số liệu đồng bộ theo tài khoản của bạn.")
        val syncStatus = text(body, if (vm.isSignedIn) "Đang đồng bộ dữ liệu Cloud..." else "", 13f, tint = color(R.color.muted))
        val period=spinner(body,listOf("Tất cả","Hôm nay","7 ngày gần nhất","30 ngày gần nhất"))
        val metrics=LinearLayout(requireContext()).apply { orientation=LinearLayout.VERTICAL }
        body.addView(metrics)
        var all=emptyList<ScanHistoryItem>()
        fun refresh() {
            metrics.removeAllViews()
            val items=all.filter { withinPeriod(it.prediction.timestamp,period.selectedItemPosition) }
            if(items.isEmpty()) { text(metrics,"Chưa có dữ liệu trong khoảng thời gian này.",17f,true); return }
            val healthy=items.count { it.prediction.classIndex==2 }
            val kpi=card(metrics)
            text(kpi,"Tổng số lần quét",15f); text(kpi,items.size.toString(),35f,true,color(R.color.primary))
            text(kpi,"Nhóm bệnh: ${items.size-healthy}  ·  Lá khỏe: $healthy",16f,true)
            text(kpi,"Confidence trung bình: "+percent(items.map { it.prediction.confidence }.average().toFloat()))
            text(kpi,"Suy luận trung bình: "+String.format(Locale.forLanguageTag("vi-VN"),"%.1f ms",items.map { it.prediction.inferenceTimeMs }.average()))
            val distribution=vm.knowledge.diseases.map { d->d.vietnameseName to items.count { it.prediction.classIndex==d.id } }
            val donut=card(metrics); text(donut,"Phân bố kết quả",19f,true)
            donut.addView(HistoryChart(requireContext(),distribution.map { it.second },true),LinearLayout.LayoutParams(-1,dp(210)))
            val bars=card(metrics); text(bars,"Số lượt theo nhóm",19f,true)
            distribution.forEachIndexed { i,(name,n)->
                text(bars,"$name  •  $n",14f)
                val progress=com.google.android.material.progressindicator.LinearProgressIndicator(requireContext()).apply { max=items.size; progress=n; setIndicatorColor(HistoryChart.COLORS[i]); trackThickness=dp(9) }
                bars.addView(progress,LinearLayout.LayoutParams(-1,dp(12)).apply { bottomMargin=dp(10) })
            }
            val fmt=SimpleDateFormat("dd/MM/yyyy",Locale.forLanguageTag("vi-VN"))
            val daily=items.sortedBy { it.prediction.timestamp }.groupingBy { fmt.format(Date(it.prediction.timestamp)) }.eachCount().toList()
            val line=card(metrics); text(line,"Lượt quét theo ngày",19f,true)
            line.addView(HistoryChart(requireContext(),daily.map { it.second },false),LinearLayout.LayoutParams(-1,dp(180)))
            daily.forEach { (day,n)->text(line,"$day  ·  $n lượt",13f) }
            val fields=card(metrics); text(fields,"Theo ô ruộng",19f,true)
            items.groupBy { it.field.ifBlank { "Chưa đặt tên" } }.forEach { (field,scans)->
                text(fields,"$field · ${scans.size} lượt",16f,true)
                text(fields,scans.groupingBy { it.prediction.vietnameseLabel }.eachCount().entries.joinToString(" · ") { "${it.key}: ${it.value}" },13f)
                text(fields,"Gần nhất: "+date(scans.maxOf { it.prediction.timestamp }),13f,tint=color(R.color.muted))
            }
            text(metrics,"Số liệu phản ánh kết quả phân loại của ứng dụng, không phải khảo sát dịch bệnh trên toàn bộ ruộng.",13f,tint=color(R.color.muted))
        }
        period.onItemSelectedListener=object:AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent:AdapterView<*>?,view:View?,position:Int,id:Long)=refresh()
            override fun onNothingSelected(parent:AdapterView<*>?) {}
        }
        fun loadStats(syncFirst: Boolean) {
            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    if (syncFirst && vm.isSignedIn) {
                        val s = runCatching { vm.syncCloudNow() }.getOrNull()
                        if (isAdded) {
                            syncStatus.text = if (s != null) {
                                "Đã đồng bộ Cloud lúc ${date(s.syncedAtMs)} (tải lên ${s.uploaded}, tải về ${s.downloaded})."
                            } else {
                                "Đang hiển thị dữ liệu cục bộ (chưa kết nối được Cloud)."
                            }
                        }
                    }
                    all = withContext(Dispatchers.IO) { vm.history.list() }
                    if (isAdded) refresh()
                } catch (e: Exception) {
                    if (isAdded) notice("Không đọc được dữ liệu thống kê.")
                }
            }
        }
        if (vm.isSignedIn) {
            button(body, "Tải lại & đồng bộ từ Cloud", true) {
                syncStatus.text = "Đang tải lại dữ liệu từ Cloud..."
                loadStats(true)
            }
        }
        loadStats(true)
    }
}
class HistoryChart(context:Context,private val values:List<Int>,private val donut:Boolean):View(context) {
    companion object { val COLORS=intArrayOf(0xFF168B70.toInt(),0xFF9B6A31.toInt(),0xFF68B64B.toInt(),0xFFDC6357.toInt(),0xFFF4A640.toInt(),0xFF5786BE.toInt()) }
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(canvas:Canvas) {
        super.onDraw(canvas)
        if(values.isEmpty()||values.sum()==0)return
        if(donut) {
            val radius=minOf(width,height)*.37f
            val centerX=width/2f; val centerY=height/2f
            val rect=RectF(centerX-radius,centerY-radius,centerX+radius,centerY+radius)
            paint.style=Paint.Style.STROKE; paint.strokeWidth=radius*.4f
            var angle=-90f
            values.forEachIndexed { i,v-> val sweep=360f*v/values.sum(); paint.color=COLORS[i%COLORS.size]; canvas.drawArc(rect,angle,sweep,false,paint); angle+=sweep }
        } else {
            val margin=20f
            val max=values.maxOrNull()?.coerceAtLeast(1) ?: 1
            val points=values.mapIndexed { i,v->PointF(if(values.size==1) width/2f else margin+(width-2*margin)*i/(values.size-1),height-margin-(height-2*margin)*v/max.toFloat()) }
            paint.color=COLORS[0]; paint.strokeWidth=5f; paint.style=Paint.Style.STROKE
            points.zipWithNext().forEach { (a,b)->canvas.drawLine(a.x,a.y,b.x,b.y,paint) }
            paint.style=Paint.Style.FILL
            points.forEach { canvas.drawCircle(it.x,it.y,7f,paint) }
        }
    }
}
