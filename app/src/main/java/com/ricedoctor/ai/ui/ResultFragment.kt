package com.ricedoctor.ai.ui

import android.content.Intent
import android.graphics.Bitmap
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import coil.load
import com.google.android.material.progressindicator.CircularProgressIndicator
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.ricedoctor.ai.R
import com.ricedoctor.ai.model.ScanHistoryItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

class ResultFragment : PageFragment() {
    private var expanded = false
    override fun render() {
        body.removeAllViews()
        val item = vm.current
        if(item == null) { heading("Chưa có kết quả"); button(body,"Quét ảnh") { home() }; return }
        val result = item.prediction
        val disease = vm.knowledge.disease(result.classIndex)
        heading("Kết quả phân tích",date(result.timestamp))
        val hero = card()
        val image = ImageView(requireContext()).apply {
            scaleType=ImageView.ScaleType.FIT_CENTER; contentDescription="Ảnh lá lúa đã phân tích"
            adjustViewBounds=true; maxHeight=dp(210)
            if(item.imagePath.isNotEmpty()) load(File(item.imagePath)) else setImageBitmap(vm.bitmap)
        }
        hero.addView(image,LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(12) })
        text(hero,if(result.isLowConfidence) "Kết quả chưa đủ tin cậy" else if(result.classIndex==2) "Chưa phát hiện bệnh trong các nhóm nhận diện" else "Dấu hiệu cần chú ý",14f,true,
            color(if(result.isLowConfidence) R.color.muted else if(result.classIndex==2) R.color.primary else R.color.warning))
        text(hero,if(result.isLowConfidence) "Gợi ý: " + disease.vietnameseName else disease.vietnameseName,24f,true)
        text(hero,disease.englishName + "  ·  " + disease.causeType,14f,tint=color(R.color.muted))
        val gauge = CircularProgressIndicator(requireContext()).apply {
            indicatorSize=dp(140); trackThickness=dp(9); max=10000
            trackColor=color(R.color.mint)
            setIndicatorColor(color(if(result.isLowConfidence) R.color.muted else R.color.primary))
            setProgressCompat((result.confidence*10000).toInt(),vm.settings.animation)
        }
        val gaugeFrame=FrameLayout(requireContext()).apply {
            addView(gauge,FrameLayout.LayoutParams(dp(152),dp(152),android.view.Gravity.CENTER))
            addView(TextView(requireContext()).apply {
                text=percent(result.confidence); textSize=24f; gravity=android.view.Gravity.CENTER
                setTypeface(typeface,android.graphics.Typeface.BOLD)
                setTextColor(color(if(result.isLowConfidence) R.color.muted else R.color.primary))
            },FrameLayout.LayoutParams(-1,-1))
        }
        hero.addView(gaugeFrame,LinearLayout.LayoutParams(dp(164),dp(164)).apply { gravity=android.view.Gravity.CENTER_HORIZONTAL; bottomMargin=dp(8) })
        text(hero,"Độ tin cậy dự đoán  ·  ${result.inferenceTimeMs} ms",14f,tint=color(R.color.muted)).gravity=android.view.Gravity.CENTER
        if(result.isLowConfidence) text(hero,"Hãy chụp lại ảnh rõ hơn hoặc hỏi chuyên gia. Kết quả này chỉ là gợi ý.",15f,tint=color(R.color.warning))
        result.imageQuality.warnings.forEach { text(hero,it,13f,tint=color(R.color.warning)) }
        val spread=card()
        if(result.isLowConfidence) text(spread,"Thông tin tham khảo theo nhãn gợi ý, cần xác minh.",13f,tint=color(R.color.muted))
        val risk=row(spread)
        val one=column(risk); val two=column(risk)
        text(one,"Lây lan tham khảo",13f,true); text(one,disease.spreadLevelLabel,19f,true,color(R.color.primary))
        text(one,disease.spreadRank?.let { "Hạng $it/5 · ${disease.spreadScore}/5" } ?: "Trạng thái lá",13f)
        text(two,"Nguy hại tham khảo",13f,true); text(two,disease.severityScore?.let { "$it/5" } ?: "Chưa có điểm",19f,true)
        text(two,"Theo quy ước đồ án",13f)
        button(spread,"Giải thích mức đánh giá",true) { confirm("Các chỉ số","Độ tin cậy là xác suất phân loại của mô hình. Lây lan và nguy hại là kiến thức tổng quát; chưa có điểm nguy hại thống nhất. Xếp hạng lây lan theo quy ước đồ án, không đo tổn thương trên ảnh.") {} }
        val breakdown=card()
        text(breakdown,"Phân bố xác suất",20f,true)
        text(breakdown,"${if(expanded) 6 else 3} lớp có xác suất cao nhất",13f,tint=color(R.color.muted))
        result.allPredictions.take(if(expanded) 6 else 3).forEach { p ->
            text(breakdown,p.vietnameseLabel + "  •  " + percent(p.confidence),14f,p.classIndex==result.classIndex)
            val bar=LinearProgressIndicator(requireContext()).apply {
                max=10000; trackThickness=dp(8); trackColor=color(R.color.mint)
                setIndicatorColor(color(if(p.classIndex==result.classIndex) R.color.primary else R.color.accent))
                setProgressCompat((p.confidence*10000).toInt(),vm.settings.animation)
            }
            breakdown.addView(bar,LinearLayout.LayoutParams(-1,dp(12)).apply { bottomMargin=dp(12) })
        }
        button(breakdown,if(expanded) "Thu gọn" else "Xem tất cả 6 lớp",true) { expanded=!expanded; render() }
        val info=card()
        text(info,if(result.isLowConfidence) "Kiến thức theo nhãn gợi ý" else "Hiểu về kết quả",20f,true)
        text(info,disease.description)
        section(info,"Triệu chứng",disease.symptoms)
        text(info,"Giai đoạn: " + item.growthStage,16f,true)
        text(info,vm.knowledge.stage(item.growthStage)); text(info,disease.growthStageTips)
        treatments(info,disease)
        text(info,disease.disclaimer,13f,tint=color(R.color.muted))
        vm.historyError?.let { text(body,it,14f,tint=color(R.color.warning)) }
        button(body,if(item.imagePath.isNotEmpty()) "Đã lưu kết quả" else "Lưu kết quả") {
            viewLifecycleOwner.lifecycleScope.launch {
                try { vm.saveCurrent(); notice("Đã lưu lịch sử"); render() } catch(e:Exception) { notice("Không lưu được kết quả. Hãy thử lại.") }
            }
        }.isEnabled=item.imagePath.isEmpty()
        button(body,"Chia sẻ kết quả",true) { share(item) }
        button(body,"Xem chi tiết bệnh",true) { showDisease(disease) }
        button(body,"Quét ảnh khác") { vm.clear(); home() }
        button(body,"Về trang chủ",true) { home() }
    }
    private fun share(item: ScanHistoryItem) {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val context=requireContext()
                val imageFile=withContext(Dispatchers.IO) {
                    if(item.imagePath.isNotEmpty()) File(item.imagePath) else {
                        val folder=File(context.cacheDir,"share").apply { mkdirs() }
                        File(folder,item.id+".jpg").apply {
                            outputStream().use { check(requireNotNull(vm.bitmap).compress(Bitmap.CompressFormat.JPEG,90,it)) }
                        }
                    }
                }
                val uri=FileProvider.getUriForFile(context,context.packageName+".files",imageFile)
                val p=item.prediction
                val caution=if(p.isLowConfidence) "Kết quả chưa đủ tin cậy; nên chụp lại ảnh hoặc hỏi chuyên gia.\n" else ""
                val message="Rice Doctor AI\nDự đoán: ${p.vietnameseLabel} (${p.englishLabel})\nĐộ tin cậy: ${percent(p.confidence)}\n${date(p.timestamp)}\n$caution${vm.knowledge.disease(p.classIndex).disclaimer}"
                val intent=Intent(Intent.ACTION_SEND).apply {
                    type="image/jpeg"; putExtra(Intent.EXTRA_STREAM,uri); putExtra(Intent.EXTRA_TEXT,message)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    clipData=android.content.ClipData.newRawUri("Ảnh lá lúa",uri)
                }
                startActivity(Intent.createChooser(intent,"Chia sẻ kết quả"))
            } catch(e:Exception) { notice("Không thể chia sẻ ảnh.") }
        }
    }
}
