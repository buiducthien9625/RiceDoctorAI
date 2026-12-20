package com.ricedoctor.ai

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.navigation.fragment.NavHostFragment
import com.ricedoctor.ai.ai.*
import com.ricedoctor.ai.data.*
import com.ricedoctor.ai.model.ScanHistoryItem
import com.ricedoctor.ai.ui.MainActivity
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import java.io.File

@RunWith(AndroidJUnit4::class)
class ModelInstrumentedTest {
    private val context=InstrumentationRegistry.getInstrumentation().targetContext
    @Test fun rawRgbAndRealModel() {
        val bitmap=Bitmap.createBitmap(224,224,Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(200,100,50)) }
        val buffer=ImagePreprocessor.preprocessImage(bitmap)
        assertEquals(200f,buffer.float,0f); assertEquals(100f,buffer.float,0f); assertEquals(50f,buffer.float,0f)
        val knowledge=DiseaseKnowledgeRepository(context)
        RiceDiseaseClassifier(context,knowledge.diseases).use { classifier ->
            classifier.initializeModel()
            val result=classifier.classify(bitmap,ImageQualityAnalyzer.analyze(bitmap),.65f)
            assertEquals(6,result.allPredictions.size)
            assertTrue(result.allPredictions.all { it.confidence in 0f..1f })
            assertEquals(1f,result.allPredictions.sumOf { it.confidence.toDouble() }.toFloat(),.01f)
            assertEquals(result.classIndex,result.allPredictions.first().classIndex)
            assertTrue(result.allPredictions.zipWithNext().all { (a,b)->a.confidence>=b.confidence })
            assertEquals(result.confidence<.65f,result.isLowConfidence)
            assertEquals(knowledge.disease(result.classIndex).englishName,result.englishLabel)
            val history=HistoryRepository(context)
            val id=UUID.randomUUID().toString()
            try {
                val item=ScanHistoryItem(id,"","",result,"Mạ","Tham khảo")
                val saved=history.save(item,bitmap)
                assertEquals(saved,history.list().first { it.id==id })
                history.save(item,bitmap)
                assertEquals(1,history.list().count { it.id==id })
            } finally { history.delete(id) }
        }
        bitmap.recycle()
    }
    @Test fun navigationDestinations() {
        val settings=SettingsRepository(context)
        val original=settings.onboarding
        settings.onboarding=true
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    val nav=(activity.supportFragmentManager.findFragmentById(R.id.content) as NavHostFragment).navController
                    assertEquals(R.id.scan,nav.currentDestination?.id)
                    listOf(R.id.ranking,R.id.tools,R.id.library,R.id.history,R.id.statistics,R.id.settings).forEach { destination ->
                        nav.navigate(destination)
                        assertEquals(destination,nav.currentDestination?.id)
                    }
                }
            }
        } finally { settings.onboarding=original }
    }
    @Test fun inferLicensedSampleImages() {
        val knowledge=DiseaseKnowledgeRepository(context)
        RiceDiseaseClassifier(context,knowledge.diseases).use { classifier ->
            classifier.initializeModel()
            knowledge.diseases.filter { it.imageAsset!=null }.forEach { disease ->
                val bitmap=context.assets.open(requireNotNull(disease.imageAsset)).use { BitmapFactory.decodeStream(it) }
                val result=classifier.classify(bitmap,ImageQualityAnalyzer.analyze(bitmap),.65f)
                assertEquals(6,result.allPredictions.size)
                assertEquals(1f,result.allPredictions.sumOf { it.confidence.toDouble() }.toFloat(),.01f)
                Log.i("RiceDoctorTest","Ảnh UCI: ${disease.englishName}; dự đoán: ${result.englishLabel}; confidence: ${result.confidence}; ${result.inferenceTimeMs} ms")
                bitmap.recycle()
            }
        }
    }
    @Test fun correctsExifAndWarnsAboutPoorQuality() {
        val file=File.createTempFile("exif_test_",".jpg",context.cacheDir)
        val source=Bitmap.createBitmap(320,180,Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLACK) }
        try {
            file.outputStream().use { assertTrue(source.compress(Bitmap.CompressFormat.JPEG,95,it)) }
            ExifInterface(file).apply {
                setAttribute(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_ROTATE_90.toString())
                saveAttributes()
            }
            val rotated=ImagePreprocessor.decode(context,Uri.fromFile(file))
            try {
                assertEquals(180,rotated.width)
                assertEquals(320,rotated.height)
                val quality=ImageQualityAnalyzer.analyze(rotated)
                assertTrue(quality.warnings.size>=3)
            } finally { rotated.recycle() }
        } finally { source.recycle(); file.delete() }
    }
}
