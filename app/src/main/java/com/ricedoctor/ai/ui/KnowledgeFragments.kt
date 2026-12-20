package com.ricedoctor.ai.ui

import android.widget.*
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.ricedoctor.ai.R

class RankingFragment: PageFragment() {
    override fun render() {
        body.removeAllViews()
        heading("Xếp hạng bệnh","Mức độ lây lan theo quy ước đồ án.")
        val criteria=spinner(body,listOf("Mức độ lây lan","Mức độ nguy hại","Tên bệnh"))
        val list=RecyclerView(requireContext()).apply { layoutManager=LinearLayoutManager(requireContext()); isNestedScrollingEnabled=false }
        body.addView(list)
        fun update() {
            val diseases=vm.knowledge.diseases.filter { it.spreadRank!=null }
            val sorted=when(criteria.selectedItemPosition) {
                1 -> diseases.sortedWith(compareByDescending<com.ricedoctor.ai.model.DiseaseInfo> { it.severityScore ?: -1.0 }.thenBy { it.spreadRank })
                2 -> diseases.sortedBy { it.vietnameseName }
                else -> diseases.sortedBy { it.spreadRank }
            }
            list.adapter=EntryAdapter((sorted+vm.knowledge.disease(2)).map { d ->
                Entry((d.spreadRank?.let { "#$it  " } ?: "")+d.vietnameseName,d.englishName+" · "+d.causeType,d.spreadLevelLabel+" · Nguy hại: "+(d.severityScore?.toString() ?: "chưa có điểm"),d.imageAsset?.let { "file:///android_asset/"+it }) { showDisease(d) }
            })
        }
        criteria.onItemSelectedListener=object: AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent:AdapterView<*>?,view:android.view.View?,position:Int,id:Long)=update()
            override fun onNothingSelected(parent:AdapterView<*>?) {}
        }
        update()
        text(body,"Xếp hạng mang tính quy ước học tập. Rủi ro thực tế phụ thuộc điều kiện đồng ruộng.",13f,tint=color(R.color.muted))
    }
}
class LibraryFragment: PageFragment() {
    override fun render() {
        heading("Thư viện bệnh","Tra cứu 6 nhóm tình trạng lá lúa.")
        val query=input(body,"Tên tiếng Việt hoặc tiếng Anh")
        val type=spinner(body,listOf("Tất cả tác nhân","Nấm","Vi khuẩn","Bình thường"))
        val list=RecyclerView(requireContext()).apply { layoutManager=LinearLayoutManager(requireContext()); isNestedScrollingEnabled=false }
        body.addView(list)
        fun update() {
            val q=query.text.toString().trim()
            list.adapter=EntryAdapter(vm.knowledge.diseases.filter { (it.englishName.contains(q,true)||it.vietnameseName.contains(q,true)) && (type.selectedItemPosition==0||type.selectedItem==it.causeType) }.map { d -> Entry(d.vietnameseName,d.englishName,d.shortDescription,d.imageAsset?.let { "file:///android_asset/"+it }) { showDisease(d) } })
        }
        query.doAfterTextChanged { update() }
        type.onItemSelectedListener=object: AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent:AdapterView<*>?,view:android.view.View?,position:Int,id:Long)=update()
            override fun onNothingSelected(parent:AdapterView<*>?) {}
        }
        update()
        button(body,"Quét bệnh") { home() }
    }
}
