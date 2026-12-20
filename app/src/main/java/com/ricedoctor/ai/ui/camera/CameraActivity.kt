package com.ricedoctor.ai.ui.camera

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.ricedoctor.ai.databinding.ActivityCameraBinding
import coil.load
import java.io.File

class CameraActivity : AppCompatActivity() {
    companion object { const val GALLERY_RESULT = 20 }
    private lateinit var binding: ActivityCameraBinding
    private var provider: ProcessCameraProvider? = null
    private var capture: ImageCapture? = null
    private var camera: Camera? = null
    private var facing = CameraSelector.LENS_FACING_BACK
    private var photo: File? = null
    private var torch = false
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCameraBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ViewCompat.setOnApplyWindowInsetsListener(binding.controls) { v, insets ->
            val bottom = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom
            v.setPadding(v.paddingLeft,v.paddingTop,v.paddingRight,bottom + (20*resources.displayMetrics.density).toInt())
            insets
        }
        binding.capture.isEnabled=false
        binding.capture.setOnClickListener { if(photo == null) takePhoto() else usePhoto() }
        binding.flip.setOnClickListener {
            if(photo != null) { photo?.delete(); photo=null; binding.review.visibility=View.GONE; binding.capture.text="Chụp ảnh"; binding.flip.text="Đổi camera"; binding.gallery.visibility=View.VISIBLE; bind() }
            else { facing=if(facing == CameraSelector.LENS_FACING_BACK) CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK; bind() }
        }
        binding.torch.setOnClickListener { torch=!torch; camera?.cameraControl?.enableTorch(torch); binding.torch.text=if(torch) "Tắt đèn" else "Bật đèn" }
        binding.back.setOnClickListener { finish() }
        binding.gallery.setOnClickListener { setResult(GALLERY_RESULT); finish() }
        binding.preview.setOnTouchListener { _, event ->
            if(event.action == MotionEvent.ACTION_UP) {
                val point = binding.preview.meteringPointFactory.createPoint(event.x,event.y)
                camera?.cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(point).build())
                binding.preview.performClick()
            }
            true
        }
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({ try { provider=future.get(); bind() } catch(e:Exception){ fail() } },ContextCompat.getMainExecutor(this))
    }
    private fun bind() {
        try {
            val p = requireNotNull(provider)
            var selector = CameraSelector.Builder().requireLensFacing(facing).build()
            if(!p.hasCamera(selector)) { facing=if(facing==CameraSelector.LENS_FACING_BACK) CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK; selector=CameraSelector.Builder().requireLensFacing(facing).build() }
            p.unbindAll()
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(binding.preview.surfaceProvider) }
            capture=ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
            camera=p.bindToLifecycle(this,selector,preview,capture)
            torch=false
            binding.torch.text="Bật đèn"; binding.torch.isEnabled=camera?.cameraInfo?.hasFlashUnit()==true
            binding.capture.isEnabled=true
        } catch(e:Exception) { fail() }
    }
    private fun takePhoto() {
        val cap=capture ?: return
        binding.capture.isEnabled=false
        val file=File(cacheDir,"share").apply { mkdirs() }.let { File.createTempFile("camera_",".jpg",it) }
        cap.takePicture(ImageCapture.OutputFileOptions.Builder(file).build(),ContextCompat.getMainExecutor(this),object:ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                photo=file; provider?.unbindAll()
                binding.review.visibility=View.VISIBLE
                binding.review.load(file)
                binding.capture.text="Sử dụng ảnh"; binding.capture.isEnabled=true
                binding.flip.text="Chụp lại"; binding.torch.isEnabled=false; binding.gallery.visibility=View.GONE
            }
            override fun onError(exception: ImageCaptureException) { file.delete(); binding.capture.isEnabled=true; binding.hint.text="Chụp ảnh thất bại. Hãy thử lại." }
        })
    }
    private fun usePhoto() {
        val file=photo ?: return
        val uri=FileProvider.getUriForFile(this,packageName+".files",file)
        setResult(Activity.RESULT_OK,Intent().setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        photo=null
        finish()
    }
    private fun fail() { binding.hint.text="Camera không khả dụng. Hãy chọn ảnh từ thư viện."; binding.capture.isEnabled=false }
    override fun onDestroy() { provider?.unbindAll(); photo?.delete(); super.onDestroy() }
}
