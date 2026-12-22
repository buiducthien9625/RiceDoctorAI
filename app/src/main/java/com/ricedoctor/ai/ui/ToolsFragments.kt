package com.ricedoctor.ai.ui

import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatDelegate
import androidx.lifecycle.lifecycleScope
import com.google.android.material.materialswitch.MaterialSwitch
import com.ricedoctor.ai.R
import com.ricedoctor.ai.domain.Calculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class ToolsFragment: PageFragment() {
    override fun render() {
        heading("Công cụ nhà nông","Thông tin và tiện ích dành cho đồng ruộng.")
        val signedIn = vm.isSignedIn
        val tools=listOf(
            Triple("Thời tiết & Cảnh báo",if(signedIn) "Nguy cơ bệnh theo API" else "Cần đăng nhập · API thời tiết",R.id.weather),
            Triple("Máy tính diện tích","Tính lượng theo định mức",R.id.calculator),
            Triple("Thư viện bệnh","Tra cứu 6 nhóm tình trạng",R.id.library),
            Triple("Mẹo chụp ảnh","Chuẩn bị ảnh rõ nét",R.id.guide),
            Triple("Giai đoạn lúa","Theo dõi sinh trưởng",R.id.growth),
            Triple("Thống kê",if(signedIn) "Theo dõi lịch sử quét" else "Cần đăng nhập · Đồng bộ Cloud",R.id.statistics),
            Triple("Mô hình AI","Thông số MobileNetV2",R.id.model_info)
        )
        val loginRequired = setOf(R.id.weather, R.id.statistics)
        tools.chunked(2).forEach { pair ->
            val line=LinearLayout(requireContext()).apply {
                orientation=LinearLayout.HORIZONTAL
                isBaselineAligned=false
            }
            body.addView(line,LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(12) })
            pair.forEachIndexed { colIndex,(title,description,dest) ->
                val cardView=com.google.android.material.card.MaterialCardView(requireContext()).apply {
                    radius=dp(20).toFloat(); cardElevation=0f; strokeWidth=dp(1); strokeColor=color(R.color.border)
                    setCardBackgroundColor(color(R.color.surface))
                    minimumHeight=dp(210)
                }
                val tile=LinearLayout(requireContext()).apply {
                    orientation=LinearLayout.VERTICAL
                    setPadding(dp(14),dp(14),dp(14),dp(14))
                }
                cardView.addView(tile,FrameLayout.LayoutParams(-1,-1))
                line.addView(cardView,LinearLayout.LayoutParams(0,-1,1f).apply {
                    if(colIndex==0) marginEnd=dp(6) else marginStart=dp(6)
                })
                val icon=ImageView(requireContext()).apply {
                    val res = when(dest) {
                        R.id.statistics -> R.drawable.ic_ranking
                        R.id.library -> R.drawable.ic_leaf
                        else -> R.drawable.ic_tools
                    }
                    setImageResource(res)
                    if(res != R.drawable.ic_leaf) setColorFilter(color(R.color.primary))
                    contentDescription=title
                }
                tile.addView(icon,LinearLayout.LayoutParams(dp(40),dp(40)).apply { bottomMargin=dp(12) })
                text(tile,title,16f,true).apply { maxLines=2 }
                text(tile,description,13f,tint=color(if(!signedIn && dest in loginRequired) R.color.warning else R.color.muted)).apply { maxLines=2 }
                tile.addView(android.view.View(requireContext()),LinearLayout.LayoutParams(1,0,1f))
                val openAction = {
                    if (dest in loginRequired) requireLogin(title) { navigate(dest) }
                    else navigate(dest)
                }
                button(tile,"Mở",true) { openAction() }
                cardView.setOnClickListener { openAction() }
            }
            if (pair.size == 1) {
                line.addView(android.view.View(requireContext()), LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = dp(6) })
            }
        }
    }
}
class CalculatorFragment: PageFragment() {
    override fun render() {
        heading("Máy tính diện tích","Tính từ định mức do bạn nhập.")
        val form=card()
        text(form,"Diện tích ruộng",17f,true)
        val area=input(form,"Diện tích","",true)
        val areaUnit=spinner(form,listOf("m²","ha","công"),"ha")
        text(form,"Định mức trên đơn vị diện tích",17f,true)
        val rate=input(form,"Định mức","",true)
        val amountUnit=spinner(form,listOf("kg","g","lít","ml"))
        val rateUnit=spinner(form,listOf("m²","ha","công"),"ha")
        val cong=input(form,"Số m² trong 1 công","1000",true)
        text(form,"1 ha = 10.000 m². Hệ số công có thể thay đổi theo địa phương.",13f,tint=color(R.color.muted))
        val output=card()
        text(output,"Kết quả ước tính",18f,true)
        val value=text(output,"—",28f,true,color(R.color.primary))
        val formula=text(output,"Nhập diện tích và định mức.",14f)
        button(form,"Tính lượng ước tính") {
            try {
                val a=Calculator.parse(area.text.toString()); val r=Calculator.parse(rate.text.toString())
                val au=areaUnit.selectedItem.toString(); val ru=rateUnit.selectedItem.toString()
                val c=if(au=="công"||ru=="công") Calculator.parse(cong.text.toString()) else 1000.0
                val total=Calculator.estimate(a,au,r,ru,c)
                value.text=String.format(Locale.forLanguageTag("vi-VN"),"%.3f %s",total,amountUnit.selectedItem)
                formula.text="$a $au × ${Calculator.factor(au,c)} / ${Calculator.factor(ru,c)} × $r ${amountUnit.selectedItem}/$ru"
            } catch(e:Exception) { value.text="—"; formula.text="Vui lòng nhập các giá trị dương, hợp lệ." }
        }
        text(body,"Công cụ chỉ tính toán từ định mức người dùng cung cấp. Tham khảo cán bộ BVTV trước khi áp dụng thuốc hoặc phân bón.",13f,tint=color(R.color.muted))
    }
}
class GuideFragment: PageFragment() {
    override fun render() {
        heading("Chụp ảnh chuẩn","Một ảnh rõ nét giúp mô hình có đầu vào tốt hơn.")
        listOf(
            "Ánh sáng tự nhiên" to "Chọn nơi đủ sáng, tránh bóng đổ mạnh và chói sáng.",
            "Lấy nét vào lá" to "Chạm để lấy nét, giữ điện thoại chắc tay.",
            "Chụp cận cảnh" to "Đưa phần lá có dấu hiệu bất thường vào giữa khung.",
            "Nền đơn giản" to "Hạn chế nhiều vật thể, tránh ảnh chụp cả ruộng từ xa.",
            "Kiểm tra lại ảnh" to "Chụp lại nếu mờ, rung hoặc quá tối.",
            "Theo dõi thực tế" to "Kết hợp quan sát nhiều lá và hỏi cán bộ BVTV khi cần."
        ).forEachIndexed { i,(title,desc) ->
            val box=card(); text(box,"${i+1}. $title",18f,true); text(box,desc)
        }
        button(body,"Bắt đầu quét") { home() }
    }
}
class GrowthFragment: PageFragment() {
    override fun render() {
        heading("Giai đoạn sinh trưởng","Lưu ý chăm sóc tổng quát theo thời kỳ.")
        vm.knowledge.stages.filter { it.name!="Không xác định" }.forEachIndexed { index,stage ->
            val box=card(); text(box,"0${index+1}  ${stage.name}",19f,true,color(R.color.primary)); text(box,stage.tip)
        }
    }
}
class ModelFragment: PageFragment() {
    override fun render() {
        heading("MobileNetV2","Mô hình phân loại ảnh lá lúa offline.")
        val info=card()
        text(info,if(vm.modelReady) "● Mô hình đã tải" else "● Chưa tải mô hình",18f,true,color(R.color.primary))
        val bytes=requireContext().assets.openFd("rice_disease_model.tflite").use { it.declaredLength }
        listOf("Định dạng" to "TensorFlow Lite","Runtime" to "LiteRT 1.4.2 · CPU Interpreter","Đầu vào" to "1 × 224 × 224 × 3, Float32 RGB","Khoảng pixel" to "0–255, chuẩn hóa bên trong mô hình","Đầu ra" to "1 × 6, Float32 Softmax","Kích thước mô hình" to "${bytes} bytes","Suy luận gần nhất" to (vm.lastInference?.let { "$it ms" } ?: "Chưa có lần quét")).forEach { (k,v) ->
            text(info,k,13f,tint=color(R.color.muted)); text(info,v,17f,true)
        }
        val labels=card(); text(labels,"Thứ tự lớp",18f,true); vm.knowledge.diseases.sortedBy { it.id }.forEach { text(labels,"${it.id}  ${it.englishName}") }
        text(body,"Mô hình phân loại 6 lớp. Độ tin cậy từng ảnh không phải độ chính xác của toàn bộ mô hình. Chưa có bộ đánh giá độc lập trong dự án.",14f,tint=color(R.color.muted))
    }
}
class SettingsFragment: PageFragment() {
    override fun render() {
        heading("Cài đặt","Cá nhân hóa Rice Doctor AI.")
        val scan=card()
        text(scan,"Nhận diện",20f,true)
        toggle(scan,"Tự phân tích ảnh chất lượng tốt",vm.settings.autoAnalyze) { vm.settings.autoAnalyze=it }
        toggle(scan,"Tự động lưu kết quả",vm.settings.autoSave) { vm.settings.autoSave=it }
        text(scan,"Ngưỡng cảnh báo confidence (%)",15f,true)
        val threshold=input(scan,"65",((vm.settings.threshold*100).toInt()).toString(),true)
        button(scan,"Lưu ngưỡng",true) {
            val v=threshold.text.toString().replace(',','.').toFloatOrNull()
            if(v==null||v !in 1f..100f) notice("Nhập ngưỡng từ 1 đến 100.") else { vm.settings.threshold=v/100; notice("Đã lưu ngưỡng.") }
        }
        text(scan,"Ngưỡng cảnh báo tham khảo cho trải nghiệm người dùng.",13f,tint=color(R.color.muted))
        val ui=card()
        text(ui,"Giao diện",20f,true)
        val theme=spinner(ui,listOf("Theo hệ thống","Sáng","Tối"),when(vm.settings.theme){1->"Sáng";2->"Tối";else->"Theo hệ thống"})
        button(ui,"Áp dụng giao diện",true) {
            val mode=when(theme.selectedItemPosition){1->AppCompatDelegate.MODE_NIGHT_NO;2->AppCompatDelegate.MODE_NIGHT_YES;else->AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM}
            vm.settings.theme=mode; AppCompatDelegate.setDefaultNightMode(mode)
        }
        toggle(ui,"Hiệu ứng animation",vm.settings.animation) { vm.settings.animation=it }
        val data=card()
        text(data,"Dữ liệu cục bộ",20f,true)
        val size=text(data,"Đang tính dung lượng…",14f)
        viewLifecycleOwner.lifecycleScope.launch { size.text="Ảnh lưu: "+String.format(Locale.forLanguageTag("vi-VN"),"%.2f MB",withContext(Dispatchers.IO) { vm.history.bytes() }/1048576.0) }
        button(data,"Quản lý lịch sử và ảnh",true) { navigate(R.id.history) }
        button(data,"Xóa lịch sử",true) { confirm("Xóa lịch sử","Xóa toàn bộ bản ghi và ảnh đã lưu?") {
            viewLifecycleOwner.lifecycleScope.launch { try { withContext(Dispatchers.IO) { vm.history.delete(null) }; vm.forgetDeletedHistory(null); render() } catch(e:Exception){notice("Xóa thất bại.")} }
        } }
        val help=card()
        text(help,"Trợ giúp",20f,true)
        button(help,"Hướng dẫn sử dụng",true) { navigate(R.id.guide) }
        button(help,"Xem lại giới thiệu",true) { navigate(R.id.onboarding) }
        button(help,"Thông tin mô hình",true) { navigate(R.id.model_info) }
        button(help,"Nguồn kiến thức",true) { navigate(R.id.library) }
        button(help,"Giới thiệu ứng dụng",true) { confirm("Rice Doctor AI","Phiên bản 1.0 · Đồ án CNTT. Công nghệ AI đồng hành cùng nhà nông. Nhận diện offline với MobileNetV2.") {} }
        button(help,"Chính sách quyền riêng tư",true) { confirm("Quyền riêng tư","Ảnh được xử lý trên thiết bị. Lịch sử lưu ở bộ nhớ riêng của ứng dụng. Bạn có thể xóa lịch sử hoặc chủ động chia sẻ kết quả qua Android Sharesheet.") {} }
    }
    private fun toggle(parent:LinearLayout,title:String,checked:Boolean,onChange:(Boolean)->Unit) {
        val switch=MaterialSwitch(requireContext()).apply { text=title; isChecked=checked; minHeight=dp(48); setOnCheckedChangeListener { _,v->onChange(v) } }
        parent.addView(switch)
    }
}
class OnboardingFragment: PageFragment() {
    private var index=0
    private val slides=listOf(
        "Nhận diện bệnh lá lúa bằng AI" to "Chụp hoặc chọn ảnh để phân tích 6 nhóm tình trạng trên thiết bị.",
        "Hiểu rõ các dấu hiệu" to "Tra cứu mức lây lan tham khảo, triệu chứng và cách chăm sóc.",
        "Theo dõi lịch sử nhận diện" to "Lưu các lần quét, tra cứu sổ tay và công cụ chăm sóc lúa."
    )
    override fun onCreate(savedInstanceState:Bundle?) { super.onCreate(savedInstanceState); index=savedInstanceState?.getInt("slide") ?: 0 }
    override fun onSaveInstanceState(outState:Bundle) { super.onSaveInstanceState(outState); outState.putInt("slide",index) }
    override fun render() {
        body.removeAllViews()
        val icon=ImageView(requireContext()).apply {
            setImageResource(R.drawable.rice_hero); contentDescription="Cánh đồng lúa minh họa"
            scaleType=ImageView.ScaleType.CENTER_CROP
            background=androidx.core.content.ContextCompat.getDrawable(requireContext(),R.drawable.bg_hero)
            clipToOutline=true
        }
        body.addView(icon,LinearLayout.LayoutParams(-1,dp(250)).apply { topMargin=dp(30); bottomMargin=dp(32) })
        text(body,"Rice Doctor AI",18f,true,color(R.color.primary))
        heading(slides[index].first,slides[index].second)
        text(body,(0..2).joinToString("  ") { if(it==index) "●" else "○" },20f,true,color(R.color.primary)).gravity=android.view.Gravity.CENTER
        button(body,if(index==2) "Bắt đầu" else "Tiếp tục") { if(index==2) done() else { index++; render() } }
        button(body,"Bỏ qua",true) { done() }
    }
    private fun done() {
        if (!vm.settings.onboarding) navigate(R.id.login) else home()
    }
}
