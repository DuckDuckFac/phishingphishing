package com.sajaguys.phishing.platform.audio

import android.content.Context
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * 오디오 세그먼트 처리
 * 녹음 파일의 일부분을 WAV 형식으로 변환
 */
class AudioSegmentProcessor(
    private val context: Context
) {
    private val tempDir: File by lazy {
        File(context.cacheDir, "audio_segments").apply {
            if (!exists()) mkdirs()
        }
    }
    
    /**
     * 오디오 데이터를 WAV 파일로 변환
     * @param audioData PCM 오디오 데이터
     * @param sampleRate 샘플레이트 (기본 16000Hz)
     * @param channels 채널 수 (기본 1: 모노)
     * @return WAV 파일
     */
    fun createWavFile(
        audioData: ByteArray,
        sampleRate: Int = 16000,
        channels: Int = 1
    ): File? {
        return try {
            val timestamp = System.currentTimeMillis()
            val wavFile = File(tempDir, "segment_$timestamp.wav")
            
            FileOutputStream(wavFile).use { fos ->
                // WAV 헤더 작성
                writeWavHeader(fos, audioData.size, sampleRate, channels)
                // PCM 데이터 작성
                fos.write(audioData)
            }
            
            Log.d(TAG, "WAV 파일 생성: ${wavFile.name}, 크기: ${audioData.size} bytes")
            wavFile
        } catch (e: Exception) {
            Log.e(TAG, "WAV 파일 생성 실패", e)
            null
        }
    }
    
    /**
     * WAV 헤더 작성
     */
    private fun writeWavHeader(
        fos: FileOutputStream,
        pcmDataSize: Int,
        sampleRate: Int,
        channels: Int
    ) {
        val bitsPerSample = 16
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val totalDataLen = pcmDataSize + 36
        
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        
        // RIFF 청크
        header.put("RIFF".toByteArray())
        header.putInt(totalDataLen)
        header.put("WAVE".toByteArray())
        
        // fmt 청크
        header.put("fmt ".toByteArray())
        header.putInt(16) // fmt 청크 크기
        header.putShort(1) // PCM 포맷
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort(blockAlign.toShort())
        header.putShort(bitsPerSample.toShort())
        
        // data 청크
        header.put("data".toByteArray())
        header.putInt(pcmDataSize)
        
        fos.write(header.array())
    }
    
    /**
     * 임시 파일 삭제
     */
    fun cleanupTempFiles() {
        try {
            tempDir.listFiles()?.forEach { file ->
                file.delete()
            }
            Log.d(TAG, "임시 파일 정리 완료")
        } catch (e: Exception) {
            Log.e(TAG, "임시 파일 정리 실패", e)
        }
    }
    
    companion object {
        private const val TAG = "AudioSegmentProcessor"
    }
}












