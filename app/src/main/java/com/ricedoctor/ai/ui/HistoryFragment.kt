package com.ricedoctor.ai.ui

import android.view.View
import android.widget.*
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.ricedoctor.ai.R
import com.ricedoctor.ai.model.ScanHistoryItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class HistoryFragment: PageFragment() {
    private var items=emptyList<ScanHistoryItem>()
    override fun render() {
        body.removeAllViews()
        heading(
            "Lịch sử nhận diện",
            if (vm.isSignedIn) "Lưu cục bộ và đồng bộ theo tài khoản trên Cloud."
            else "Chế độ Khách: lưu cục bộ trên máy này (sẽ mất khi xóa ứng dụng)."
        )
        if (!vm.isSignedIn) {
            text(body, "Đăng nhập để đồng bộ lịch sử lên Cloud và khôi phục khi đổi thiết bị.", 13f, tint = color(R.color.warning))
        }
        val query=input(body,"Tìm bệnh, ô ruộng, ghi chú")
        val filters=card()
        text(filters,"Bộ lọc",17f,true)
        val disease=spinner(filters,listOf("Tất cả bệnh")+vm.knowledge.diseases.map { it.vietnameseName })
        val stage=spinner(filters,listOf("Tất cả giai đoạn")+vm.knowledge.stages.map { it.name })
        val field=spinner(filters,listOf("Tất cả ô ruộng"))
        val period=spinner(filters,listOf("Tất cả thời gian","Hôm nay","7 ngày gần nhất","30 ngày gần nhất"))
        val order=spinner(filters,listOf("Mới nhất","Cũ nhất","Tin cậy cao nhất"))
        val summary=text(body,"Đang đọc lịch sử…",14f,tint=color(R.color.muted))
        val list=RecyclerView(requireContext()).apply {
            layoutManager=LinearLayoutManager(requireContext())
            isNestedScrollingEnabled=false
            setHasFixedSize(false)
        }
        body.addView(list, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        val empty=button(body,"Bắt đầu quét") { home() }
        button(body,"Đồng bộ dữ liệu Cloud",true) {
            requireLogin("Đồng bộ dữ liệu Cloud") {
                viewLifecycleOwner.lifecycleScope.launch {
                    try {
                        val s = vm.syncCloudNow()
                        notice("Đồng bộ xong: tải lên ${s.uploaded}, tải về ${s.downloaded} bản ghi.")
                        render()
                    } catch (e: Exception) {
                        notice("Đồng bộ thất bại: ${e.localizedMessage ?: "Kiểm tra kết nối mạng."}")
                    }
                }
            }
        }
        button(body,"Thống kê nhận diện",true) {
            requireLogin("Dashboard Thống kê lịch sử") { navigate(R.id.statistics) }
        }
        button(body,"Xóa toàn bộ",true) { confirm("Xóa lịch sử","Xóa tất cả bản ghi và ảnh đã lưu?") { remove(null) } }
        fun update() {
            val q=query.text.toString().trim()
            val filtered=items.filter { item ->
                val p=item.prediction
                (q.isEmpty() || listOf(p.vietnameseLabel,p.englishLabel,item.field,item.note).any { it.contains(q,true) }) &&
                    (disease.selectedItemPosition==0 || disease.selectedItem==p.vietnameseLabel) &&
                    (stage.selectedItemPosition==0 || stage.selectedItem==item.growthStage) &&
                    (field.selectedItemPosition<=0 || field.selectedItem==item.field.ifBlank { "Chưa đặt tên" }) &&
                    withinPeriod(p.timestamp,period.selectedItemPosition)
            }
            val sorted=when(order.selectedItemPosition) { 1 -> filtered.sortedBy { it.prediction.timestamp }; 2 -> filtered.sortedByDescending { it.prediction.confidence }; else -> filtered.sortedByDescending { it.prediction.timestamp } }
            list.adapter=EntryAdapter(sorted.map { item ->
                Entry(item.prediction.vietnameseLabel,percent(item.prediction.confidence)+" · "+date(item.prediction.timestamp),
                    item.growthStage+" · "+item.spreadLevel+" · "+item.field.ifBlank { "Chưa đặt ô ruộng" }+if(item.prediction.isLowConfidence) " · Cần chú ý" else "",item.thumbnailPath) { options(item) }
            })
            list.requestLayout()
            summary.text=if(items.isEmpty()) "Chưa có lần nhận diện nào." else if(sorted.isEmpty()) "Không tìm thấy bản ghi phù hợp." else "${sorted.size} lần nhận diện"
            empty.visibility=if(items.isEmpty()) View.VISIBLE else View.GONE
        }
        query.doAfterTextChanged { update() }
        listOf(disease,stage,field,period,order).forEach { it.onItemSelectedListener=object: AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent:AdapterView<*>?,view:View?,position:Int,id:Long)=update()
            override fun onNothingSelected(parent:AdapterView<*>?) {}
        } }
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                items=withContext(Dispatchers.IO) { vm.history.list() }
                field.adapter=ArrayAdapter(requireContext(),android.R.layout.simple_spinner_dropdown_item,
                    listOf("Tất cả ô ruộng")+items.map { it.field.ifBlank { "Chưa đặt tên" } }.distinct().sorted())
                update()
            }
            catch(e:Exception) { summary.text="Không thể đọc lịch sử. Hãy thử lại." }
        }
    }
    private fun options(item: ScanHistoryItem) {
        MaterialAlertDialogBuilder(requireContext()).setTitle(item.prediction.vietnameseLabel)
            .setItems(arrayOf("Xem chi tiết","Sửa ô ruộng và ghi chú","Xóa bản ghi")) { _, option ->
                when(option) {
                    0 -> { vm.openHistory(item); navigate(R.id.result) }
                    1 -> edit(item)
                    2 -> confirm("Xóa bản ghi","Bạn có muốn xóa lần nhận diện này?") { remove(item.id) }
                }
            }.show()
    }
    private fun edit(item: ScanHistoryItem) {
        val content=LinearLayout(requireContext()).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(20),0,dp(20),0) }
        val field=input(content,"Tên ô ruộng",item.field)
        val note=input(content,"Ghi chú",item.note)
        MaterialAlertDialogBuilder(requireContext()).setTitle("Thông tin ô ruộng").setView(content).setNegativeButton("Hủy",null)
            .setPositiveButton("Lưu") { _,_->
                viewLifecycleOwner.lifecycleScope.launch {
                    try {
                        val updated = item.copy(field=field.text.toString(),note=note.text.toString())
                        withContext(Dispatchers.IO) { vm.history.update(updated) }
                        vm.syncUpdatedItem(updated)
                        render()
                    }
                    catch(e:Exception) { notice("Không lưu được ghi chú.") }
                }
            }.show()
    }
    private fun remove(id:String?) {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) { vm.history.delete(id) }
                vm.syncDeletedItem(id)
                vm.forgetDeletedHistory(id)
                render()
            }
            catch(e:Exception) { notice("Không thể xóa lịch sử.") }
        }
    }
}
fun withinPeriod(timestamp:Long,position:Int):Boolean {
    if(position==0) return true
    val start=java.util.Calendar.getInstance().apply {
        set(java.util.Calendar.HOUR_OF_DAY,0);set(java.util.Calendar.MINUTE,0);set(java.util.Calendar.SECOND,0);set(java.util.Calendar.MILLISECOND,0)
        add(java.util.Calendar.DAY_OF_YEAR,when(position){2->-6;3->-29;else->0})
    }.timeInMillis
    return timestamp >= start
}
