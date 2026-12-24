package com.ricedoctor.ai.ui

import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.ricedoctor.ai.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class SampleFragment: PageFragment() {
    private var selecting = false
    override fun render() {
        heading("Ảnh mẫu lá lúa","Chọn ảnh mẫu thuộc 6 nhóm tình trạng lá lúa từ bộ dữ liệu để phân tích bằng mô hình thật.")
        val assets=requireContext().assets
        val groups=listOf(
            "bacterial_leaf_blight" to 0,
            "brown_spot" to 1,
            "healthy_rice_leaf" to 2,
            "leaf_blast" to 3,
            "leaf_scald" to 4,
            "sheath_blight" to 5
        )
        val entries=groups.flatMap { (folder,id) ->
            val dir="sample_images/$folder"
            assets.list(dir).orEmpty().sorted().map { file ->
                val path="$dir/$file"
                Entry(vm.knowledge.disease(id).vietnameseName,"Nhãn bộ dữ liệu: "+vm.knowledge.disease(id).englishName,file,"file:///android_asset/$path") { choose(path) }
            }
        }
        val recycler=RecyclerView(requireContext()).apply {
            layoutManager=LinearLayoutManager(requireContext())
            isNestedScrollingEnabled=false
            setHasFixedSize(false)
            adapter=EntryAdapter(entries)
        }
        body.addView(recycler, android.widget.LinearLayout.LayoutParams(
            android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
            android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        text(body,"Nguồn ảnh mẫu: Rice Disease Dataset (Kaggle / Project-AgML) và UCI Rice Leaf Diseases (CC BY 4.0).",13f,tint=color(R.color.muted))
        text(body,"Nhãn gốc phục vụ minh họa; kết quả dự đoán được tính trực tiếp từ mô hình AI offline.",13f)
    }
    private fun choose(path:String) {
        if(selecting)return
        selecting=true
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val context=requireContext()
                val uri=withContext(Dispatchers.IO) {
                    val folder=File(context.cacheDir,"share").apply { mkdirs() }
                    val file=File.createTempFile("sample_",".jpg",folder)
                    context.assets.open(path).use { input -> file.outputStream().use { input.copyTo(it) } }
                    FileProvider.getUriForFile(context,context.packageName+".files",file)
                }
                vm.select(uri)
                home()
            } catch(e:Exception) { notice("Không mở được ảnh mẫu."); selecting=false }
        }
    }
}
