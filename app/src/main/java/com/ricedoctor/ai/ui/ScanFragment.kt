package com.ricedoctor.ai.ui

import android.Manifest
import android.animation.ObjectAnimator
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.Lifecycle
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.progressindicator.CircularProgressIndicator
import com.ricedoctor.ai.R
import com.ricedoctor.ai.ui.camera.CameraActivity
import kotlinx.coroutines.launch

class ScanFragment : PageFragment() {
    private var scanner: ObjectAnimator? = null
    private val picker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(vm::select) }
    private val camera = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) result.data?.data?.let(vm::select)
        else if (result.resultCode == CameraActivity.GALLERY_RESULT) pick()
    }
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) camera.launch(Intent(requireContext(),CameraActivity::class.java))
        else confirm("Quyền camera", "Ứng dụng cần quyền để chụp lá lúa. Bạn có thể chọn ảnh từ thư viện.") { pick() }
    }
    private fun pick() = picker.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    private fun openCamera() {
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
            camera.launch(Intent(requireContext(),CameraActivity::class.java))
        else permission.launch(Manifest.permission.CAMERA)
    }
    override fun onViewCreated(view: View, state: Bundle?) {
        super.onViewCreated(view,state)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.state.collect { scan ->
                    if (scan is ScanState.Success || scan is ScanState.LowConfidence) { vm.consumeResult(); navigate(R.id.result) }
                    else render()
                }
            }
        }
    }
    override fun render() {
        scanner?.cancel()
        scanner = null
        body.removeAllViews()
        val state = vm.state.value
        val busy = state == ScanState.Processing || state == ScanState.CheckingImageQuality || state == ScanState.ModelLoading
        text(body, if(vm.modelReady) "●  AI OFFLINE · SẴN SÀNG" else if(state is ScanState.Error) "●  AI CHƯA SẴN SÀNG" else "●  ĐANG KHỞI TẠO AI",12f,true,color(R.color.primary))
        heading("Nhận diện bệnh lá lúa","Công nghệ AI đồng hành cùng nhà nông.")
        val hero = android.widget.LinearLayout(requireContext()).apply { orientation = android.widget.LinearLayout.VERTICAL; background = ContextCompat.getDrawable(requireContext(),R.drawable.bg_hero); setPadding(dp(20),dp(22),dp(20),dp(22)) }
        body.addView(hero,android.widget.LinearLayout.LayoutParams(-1,-2).apply { bottomMargin = dp(16) })
        val brand = ImageView(requireContext()).apply {
            setImageResource(R.drawable.rice_hero)
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = "Cánh đồng lúa minh họa"
            background = ContextCompat.getDrawable(requireContext(),R.drawable.bg_hero)
            clipToOutline = true
        }
        hero.addView(brand,android.widget.LinearLayout.LayoutParams(-1,dp(126)).apply { bottomMargin=dp(12) })
        text(hero,"Phát hiện bệnh lá lúa bằng AI",25f,true,Color.WHITE)
        text(hero,"Phân tích 6 nhóm tình trạng trên thiết bị.",15f,tint=0xFFE0F2E5.toInt())
        button(hero,"Bắt đầu quét") { openCamera() }.isEnabled = !busy
        val upload = card()
        text(upload,"Ảnh phân tích",20f,true)
        if(vm.bitmap != null) {
            val preview = ImageView(requireContext()).apply { setImageBitmap(vm.bitmap); scaleType = ImageView.ScaleType.FIT_CENTER; contentDescription = "Ảnh đã chọn" }
            val frame = FrameLayout(requireContext())
            frame.addView(preview,FrameLayout.LayoutParams(-1,-1))
            upload.addView(frame,android.widget.LinearLayout.LayoutParams(-1,dp(230)))
            if(state == ScanState.Processing) {
                preview.alpha = .65f
                if(vm.settings.animation) {
                    val line = View(requireContext()).apply { setBackgroundColor(0xFF85F7B0.toInt()) }
                    frame.addView(line,FrameLayout.LayoutParams(-1,dp(3)))
                    scanner=ObjectAnimator.ofFloat(line,View.TRANSLATION_Y,0f,dp(220).toFloat()).apply {
                        duration=900
                        repeatCount=ObjectAnimator.INFINITE
                        repeatMode=ObjectAnimator.REVERSE
                        start()
                    }
                }
            }
            preview.setOnClickListener {
                val large = ImageView(requireContext()).apply {
                    setImageBitmap(vm.bitmap); adjustViewBounds = true; scaleType = ImageView.ScaleType.FIT_CENTER
                    val detector = android.view.ScaleGestureDetector(requireContext(),object:android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
                        override fun onScale(detector:android.view.ScaleGestureDetector):Boolean {
                            scaleX=(scaleX*detector.scaleFactor).coerceIn(1f,4f)
                            scaleY=scaleX
                            return true
                        }
                    })
                    setOnTouchListener { _, event -> detector.onTouchEvent(event); true }
                }
                com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext()).setView(large).setPositiveButton("Đóng",null).show()
            }
            vm.quality?.let { q ->
                text(upload,"${q.width} × ${q.height} px  ·  " + if(q.warnings.isEmpty()) "Chất lượng phù hợp" else "Cần lưu ý",13f,tint=color(R.color.muted))
                if(q.warnings.isNotEmpty()) text(upload,q.warnings.joinToString("\n") + "\nNên chụp lại hoặc tiếp tục nếu ảnh đủ rõ.",14f,tint=color(R.color.warning))
            }
            button(upload,"Xóa ảnh",true) { vm.clear() }.isEnabled = !busy
        } else {
            text(upload,"Chọn hoặc chụp ảnh lá lúa để phân tích.",16f,tint=color(R.color.muted))
            val icon = ImageView(requireContext()).apply { setImageResource(R.drawable.ic_scan); setColorFilter(color(R.color.primary)); contentDescription = "Chọn ảnh" }
            upload.addView(icon,LinearLayout.LayoutParams(dp(62),dp(62)).apply { gravity=android.view.Gravity.CENTER_HORIZONTAL })
        }
        val actions = row(upload)
        button(column(actions),"Chụp ảnh") { openCamera() }.isEnabled = !busy
        button(column(actions),"Thư viện",true) { pick() }.isEnabled = !busy
        button(upload,"Chọn ảnh mẫu",true) { navigate(R.id.samples) }.isEnabled=!busy
        val stages = card()
        text(stages,"Giai đoạn sinh trưởng",18f,true)
        text(stages,"Bổ sung lưu ý chăm sóc phù hợp.",13f,tint=color(R.color.muted))
        val chips = ChipGroup(requireContext()).apply { isSingleSelection=true; isSelectionRequired=true }
        vm.knowledge.stages.forEach { stage ->
            val chip = Chip(requireContext()).apply { id=View.generateViewId(); text=stage.name; isCheckable=true; isChecked=stage.name==vm.growthStage; isEnabled=!busy; setOnClickListener { vm.growthStage=stage.name } }
            chips.addView(chip)
        }
        stages.addView(chips)
        if(busy) {
            val progress = CircularProgressIndicator(requireContext()).apply { isIndeterminate=true }
            body.addView(progress, LinearLayout.LayoutParams(dp(48),dp(48)).apply { gravity=android.view.Gravity.CENTER_HORIZONTAL })
            text(body,when(state) { ScanState.ModelLoading -> "Đang tải mô hình…"; ScanState.CheckingImageQuality -> "Đang kiểm tra ảnh…"; else -> "Đang phân tích lá lúa…" },16f,true)
        }
        if(state is ScanState.Error) text(body,state.message,15f,tint=color(R.color.danger))
        if(!vm.modelReady && !busy) button(body,"Tải lại mô hình",true) { vm.initialize() }
        button(body,"Phân tích bằng AI") {
            if(vm.quality?.warnings?.isNotEmpty() == true) confirm("Kiểm tra chất lượng ảnh","Bạn vẫn muốn phân tích ảnh này?") { vm.analyze() } else vm.analyze()
        }.isEnabled = vm.bitmap != null && vm.modelReady && !busy
        button(body,"Hướng dẫn chụp ảnh", true) { navigate(R.id.guide) }
    }
    override fun onDestroyView() { scanner?.cancel(); scanner=null; super.onDestroyView() }
}
