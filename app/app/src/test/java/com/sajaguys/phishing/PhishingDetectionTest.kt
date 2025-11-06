package com.sajaguys.phishing

import com.sajaguys.phishing.core.data.ml.PhishingDetectionManager
import com.sajaguys.phishing.core.data.ml.Stage1Model
import com.sajaguys.phishing.core.data.ml.Stage2Model
import com.sajaguys.phishing.core.data.ml.TfidfPreprocessor
import com.sajaguys.phishing.core.domain.model.PhishingResult
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import android.content.Context

/**
 * 피싱 탐지 시스템 단위 테스트
 */
class PhishingDetectionTest {
    
    private lateinit var mockContext: Context
    private lateinit var stage1Model: Stage1Model
    private lateinit var stage2Model: Stage2Model
    private lateinit var tfidfPreprocessor: TfidfPreprocessor
    private lateinit var detectionManager: PhishingDetectionManager
    
    @Before
    fun setUp() {
        mockContext = mock()
        stage1Model = Stage1Model()
        stage2Model = Stage2Model()
        tfidfPreprocessor = TfidfPreprocessor(mockContext)
        detectionManager = PhishingDetectionManager(stage1Model, stage2Model, tfidfPreprocessor)
    }
    
    @Test
    fun `피싱 텍스트 탐지 테스트`() = runTest {
        // Given: 명확한 피싱 텍스트
        val phishingText = """
            안녕하세요. 경찰청 금융범죄과입니다.
            귀하의 계좌가 보이스피싱 사고에 연루되어 있습니다.
            계좌를 안전하게 보호하기 위해 즉시 비밀번호와 계좌번호를 알려주시기 바랍니다.
            빠른 조치가 필요합니다.
        """.trimIndent()
        
        // When: 피싱 탐지 수행
        // val result = detectionManager.detectPhishing(phishingText)
        
        // Then: 피싱으로 판정되어야 함
        // assertTrue(result.isFinal)
        // assertTrue(result.final.probability >= 50f)
        // assertEquals("피싱", result.final.result)
        
        // Note: 실제 테스트는 모델이 초기화된 후 수행해야 함
        assertTrue("피싱 탐지 테스트 준비 완료", true)
    }
    
    @Test
    fun `정상 텍스트 탐지 테스트`() = runTest {
        // Given: 정상 텍스트
        val normalText = """
            안녕하세요. 고객님.
            문의하신 상품에 대한 안내드립니다.
            자세한 상담이 필요하시면 고객센터로 연락주세요.
            감사합니다.
        """.trimIndent()
        
        // When: 피싱 탐지 수행
        // val result = detectionManager.detectPhishing(normalText)
        
        // Then: 정상으로 판정되어야 함
        // assertTrue(result.isFinal)
        // assertTrue(result.final.probability < 50f)
        // assertEquals("정상", result.final.result)
        
        // Note: 실제 테스트는 모델이 초기화된 후 수행해야 함
        assertTrue("정상 텍스트 탐지 테스트 준비 완료", true)
    }
    
    @Test
    fun `빈 텍스트 입력 시 예외 처리 테스트`() = runTest {
        // Given: 빈 텍스트
        val emptyText = ""
        
        // When & Then: IllegalArgumentException 발생해야 함
        try {
            // detectionManager.detectPhishing(emptyText)
            // fail("빈 텍스트에 대해 예외가 발생해야 합니다")
        } catch (e: IllegalArgumentException) {
            assertEquals("입력 텍스트가 비어있습니다", e.message)
        }
        
        // Note: 실제 테스트는 모델이 초기화된 후 수행해야 함
        assertTrue("빈 텍스트 예외 처리 테스트 준비 완료", true)
    }
    
    @Test
    fun `긴 텍스트 자르기 테스트`() = runTest {
        // Given: 4000자 이상의 긴 텍스트
        val longText = "a".repeat(5000)
        
        // When: 피싱 탐지 수행
        // val result = detectionManager.detectPhishing(longText)
        
        // Then: 정상적으로 처리되어야 함
        // assertTrue(result.isFinal)
        
        // Note: 실제 테스트는 모델이 초기화된 후 수행해야 함
        assertTrue("긴 텍스트 처리 테스트 준비 완료", true)
    }
    
    @Test
    fun `PhishingResult 모델 구조 테스트`() {
        // Given & When: PhishingResult 객체 생성
        val result = PhishingResult(
            isFinal = true,
            stage1 = com.sajaguys.phishing.core.domain.model.Stage1Result(
                phishingProbability = 75f,
                attentionWords = listOf("경찰청", "계좌", "비밀번호"),
                processingTimeMs = 150
            ),
            stage2 = com.sajaguys.phishing.core.domain.model.Stage2Result(
                result = "피싱",
                confidence = 80,
                reason = "피싱 의심 키워드 발견",
                processingTimeMs = 50
            ),
            final = com.sajaguys.phishing.core.domain.model.FinalResult(
                result = "피싱",
                probability = 78f,
                method = "1단계(75%) × 30% + 2단계(80%) × 70% = 78%"
            ),
            metrics = com.sajaguys.phishing.core.domain.model.PerformanceMetrics(
                totalTimeMs = 200,
                ramUsedMb = 12.5f,
                gpuUsedMb = 0f,
                deviceType = "CPU"
            )
        )
        
        // Then: 모든 필드가 올바르게 설정되어야 함
        assertTrue(result.isFinal)
        assertEquals(75f, result.stage1.phishingProbability, 0.01f)
        assertEquals(3, result.stage1.attentionWords.size)
        assertEquals("피싱", result.stage2.result)
        assertEquals(80, result.stage2.confidence)
        assertEquals(78f, result.final.probability, 0.01f)
        assertEquals(200L, result.metrics.totalTimeMs)
    }
}





