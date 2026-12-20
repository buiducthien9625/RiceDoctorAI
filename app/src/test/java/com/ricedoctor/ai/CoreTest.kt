package com.ricedoctor.ai

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.ricedoctor.ai.domain.Calculator
import com.ricedoctor.ai.domain.PredictionProcessor
import com.ricedoctor.ai.model.DiseaseInfo
import com.ricedoctor.ai.ui.withinPeriod
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class CoreTest {
    @Test fun labelsAndKnowledgeMatch() {
        val labels=File("src/main/assets/labels.txt").readLines().filter { it.isNotBlank() }
        val diseases=Gson().fromJson<List<DiseaseInfo>>(File("src/main/assets/diseases_info.json").readText(),object:TypeToken<List<DiseaseInfo>>(){}.type)
        assertEquals(6,labels.size)
        assertEquals(labels,diseases.sortedBy { it.id }.map { it.englishName })
        assertEquals(listOf(3,0,5,4,1),diseases.filter { it.spreadRank!=null }.sortedBy { it.spreadRank }.map { it.id })
        assertTrue(diseases.all { it.symptoms.isNotEmpty() && it.disclaimer.isNotBlank() })
    }
    @Test fun convertsUnits() {
        assertEquals(10000.0,Calculator.factor("ha",1300.0),0.0)
        assertEquals(1300.0,Calculator.factor("công",1300.0),0.0)
        assertEquals(30.0,Calculator.estimate(2.0,"ha",15.0,"ha",1000.0),0.0)
        assertEquals(2.6,Calculator.estimate(2.0,"công",10.0,"ha",1300.0),0.00001)
        assertEquals(1.5,Calculator.parse("1,5"),0.0)
    }
    @Test fun invalidInput() {
        listOf("0","-12","NaN","Infinity","abc","").forEach {
            assertTrue(runCatching { Calculator.parse(it) }.isFailure)
        }
    }
    @Test fun filtersPeriod() {
        val now=System.currentTimeMillis()
        assertTrue(withinPeriod(now,1))
        assertFalse(withinPeriod(now-20L*86400000,2))
        assertTrue(withinPeriod(now-20L*86400000,3))
        assertTrue(withinPeriod(0,0))
    }
    @Test fun ranksProbabilitiesAndKeepsClassIndex() {
        val labels=File("src/main/assets/labels.txt").readLines().filter { it.isNotBlank() }
        val diseases=Gson().fromJson<List<DiseaseInfo>>(File("src/main/assets/diseases_info.json").readText(),object:TypeToken<List<DiseaseInfo>>(){}.type)
        val scores=floatArrayOf(.1f,.04f,.7f,.03f,.08f,.05f)
        val ranks=PredictionProcessor.rank(scores,labels,diseases)
        assertEquals(listOf(2,0,4,5,1,3),ranks.map { it.classIndex })
        assertEquals(labels[2],ranks.first().englishLabel)
        assertFalse(PredictionProcessor.isLowConfidence(.65f,.65f))
        assertTrue(PredictionProcessor.isLowConfidence(.649f,.65f))
        assertTrue(runCatching { PredictionProcessor.rank(floatArrayOf(1f),labels,diseases) }.isFailure)
    }
}
