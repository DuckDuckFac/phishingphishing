package com.sajaguys.phishing.stt

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sajaguys.phishing.core.data.repository.SttRepositoryImpl
import com.sajaguys.phishing.core.domain.repository.SttRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * STT Repository 통합 테스트
 * test-voice.wav 파일을 사용하여 실제 음성 변환을 테스트합니다
 */
@RunWith(AndroidJUnit4::class)
class SttRepositoryTest {
    
    private lateinit var context: Context
    private lateinit var sttRepository: SttRepository
    private lateinit var testAudioFile: File
    
    @Before
    fun setup() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        sttRepository = SttRepositoryImpl(context)
        
        // test-voice.wav 파일을 임시 디렉토리에 복사
        testAudioFile = copyTestAudioFile()
    }
    
    @After
    fun teardown() {
        // 테스트 파일 정리
        if (testAudioFile.exists()) {
            testAudioFile.delete()
        }
        
        // Repository 리소스 해제
        (sttRepository as? SttRepositoryImpl)?.release()
    }
    
    @Test
    fun testModelLoading() = runBlocking {
        // Given: 모델이 아직 로드되지 않음
        assertFalse("Model should not be loaded initially", sttRepository.isModelLoaded())
        
        // When: 음성 변환 시도 (내부적으로 모델 로드)
        val result = sttRepository.transcribeAudio(testAudioFile)
        
        // Then: 모델이 로드되어야 함
        assertTrue("Model should be loaded after transcription", sttRepository.isModelLoaded())
        assertTrue("Transcription should succeed", result.isSuccess)
    }
    
    @Test
    fun testTranscribeAudio() = runBlocking {
        // When: 음성 파일 변환
        val result = sttRepository.transcribeAudio(testAudioFile)
        
        // Then: 성공적으로 변환되어야 함
        assertTrue("Transcription should succeed", result.isSuccess)
        
        val sttResult = result.getOrNull()
        assertNotNull("STT result should not be null", sttResult)
        
        sttResult?.let {
            assertFalse("Transcribed text should not be empty", it.text.isEmpty())
            assertTrue("Duration should be positive", it.durationMs > 0)
            
            println("Transcribed text: ${it.text}")
            println("Language: ${it.language}")
            println("Duration: ${it.durationMs}ms")
        }
    }
    
    @Test
    fun testTranscribeNonExistentFile() = runBlocking {
        // Given: 존재하지 않는 파일
        val nonExistentFile = File(context.cacheDir, "non_existent.wav")
        
        // When: 변환 시도
        val result = sttRepository.transcribeAudio(nonExistentFile)
        
        // Then: 실패해야 함
        assertTrue("Transcription should fail for non-existent file", result.isFailure)
    }
    
    @Test
    fun testMultipleTranscriptions() = runBlocking {
        // When: 여러 번 변환 수행
        val result1 = sttRepository.transcribeAudio(testAudioFile)
        val result2 = sttRepository.transcribeAudio(testAudioFile)
        
        // Then: 모두 성공해야 함
        assertTrue("First transcription should succeed", result1.isSuccess)
        assertTrue("Second transcription should succeed", result2.isSuccess)
        
        // 결과가 일관성 있어야 함
        val text1 = result1.getOrNull()?.text
        val text2 = result2.getOrNull()?.text
        
        assertNotNull("First result should not be null", text1)
        assertNotNull("Second result should not be null", text2)
        assertEquals("Results should be consistent", text1, text2)
    }
    
    /**
     * test-voice.wav를 assets에서 임시 파일로 복사
     */
    private fun copyTestAudioFile(): File {
        val outputFile = File(context.cacheDir, "test-voice.wav")
        
        // androidTest/assets/test-voice.wav 파일 복사
        try {
            val testContext = InstrumentationRegistry.getInstrumentation().context
            testContext.assets.open("test-voice.wav").use { input ->
                outputFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
        } catch (e: Exception) {
            // assets에 파일이 없으면 더미 WAV 파일 생성
            createDummyWavFile(outputFile)
        }
        
        return outputFile
    }
    
    /**
     * 테스트용 더미 WAV 파일 생성 (무음)
     */
    private fun createDummyWavFile(file: File) {
        // 간단한 WAV 헤더 + 무음 데이터
        val sampleRate = 16000
        val duration = 1 // 1초
        val numSamples = sampleRate * duration
        val numChannels = 1
        val bitsPerSample = 16
        
        val dataSize = numSamples * numChannels * (bitsPerSample / 8)
        val fileSize = 36 + dataSize
        
        file.outputStream().use { out ->
            // RIFF header
            out.write("RIFF".toByteArray())
            out.writeInt32LE(fileSize)
            out.write("WAVE".toByteArray())
            
            // fmt chunk
            out.write("fmt ".toByteArray())
            out.writeInt32LE(16) // chunk size
            out.writeInt16LE(1) // audio format (PCM)
            out.writeInt16LE(numChannels.toShort())
            out.writeInt32LE(sampleRate)
            out.writeInt32LE(sampleRate * numChannels * (bitsPerSample / 8)) // byte rate
            out.writeInt16LE((numChannels * (bitsPerSample / 8)).toShort()) // block align
            out.writeInt16LE(bitsPerSample.toShort())
            
            // data chunk
            out.write("data".toByteArray())
            out.writeInt32LE(dataSize)
            
            // 무음 데이터 (0으로 채움)
            repeat(dataSize) {
                out.write(0)
            }
        }
    }
    
    // Little-endian 헬퍼 함수들
    private fun java.io.OutputStream.writeInt32LE(value: Int) {
        write(value and 0xFF)
        write((value shr 8) and 0xFF)
        write((value shr 16) and 0xFF)
        write((value shr 24) and 0xFF)
    }
    
    private fun java.io.OutputStream.writeInt16LE(value: Short) {
        write(value.toInt() and 0xFF)
        write((value.toInt() shr 8) and 0xFF)
    }
}



