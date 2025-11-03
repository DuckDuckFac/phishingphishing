package com.sajaguys.phishing.platform.stt

import android.content.Context
import android.util.Log
import java.io.File

/**
 * Whisper 모델의 JNI 래퍼
 * whisper.cpp의 Android 바인딩을 사용합니다
 */
class WhisperContext private constructor(private var ptr: Long) {
    
    /**
     * 음성 파일을 텍스트로 변환
     * @param audioFile WAV 파일 경로
     * @return 변환된 텍스트
     */
    fun transcribeAudio(audioFile: File): String {
        require(ptr != 0L) { "Whisper context is not initialized" }
        require(audioFile.exists()) { "Audio file does not exist: ${audioFile.absolutePath}" }
        
        return transcribeData(ptr, audioFile.absolutePath)
    }
    
    /**
     * 리소스 해제
     */
    fun release() {
        if (ptr != 0L) {
            freeContext(ptr)
            ptr = 0L
        }
    }
    
    companion object {
        private const val TAG = "WhisperContext"
        
        init {
            try {
                System.loadLibrary("whisper")
                Log.d(TAG, "Whisper native library loaded successfully")
            } catch (e: UnsatisfiedLinkError) {
                Log.e(TAG, "Failed to load whisper native library", e)
            }
        }
        
        /**
         * 모델 파일에서 Whisper context 생성
         * @param modelPath 모델 파일 경로 (assets에서 복사한 파일)
         * @return WhisperContext 인스턴스
         */
        fun createContext(modelPath: String): WhisperContext? {
            val ptr = initContext(modelPath)
            return if (ptr != 0L) {
                WhisperContext(ptr)
            } else {
                Log.e(TAG, "Failed to initialize Whisper context")
                null
            }
        }
        
        /**
         * Assets에서 모델 파일을 앱의 내부 저장소로 복사
         */
        fun copyModelFromAssets(context: Context, assetFileName: String): File {
            val outputFile = File(context.filesDir, assetFileName)
            
            if (outputFile.exists()) {
                Log.d(TAG, "Model file already exists: ${outputFile.absolutePath}")
                return outputFile
            }
            
            // 모델 파일이 stt/whisper.cpp/ 안에 있음
            context.assets.open("stt/whisper.cpp/$assetFileName").use { input ->
                outputFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            
            Log.d(TAG, "Model file copied to: ${outputFile.absolutePath}")
            return outputFile
        }
        
        // JNI 네이티브 메서드
        @JvmStatic
        private external fun initContext(modelPath: String): Long
        
        @JvmStatic
        private external fun freeContext(contextPtr: Long)
        
        @JvmStatic
        private external fun transcribeData(contextPtr: Long, audioPath: String): String
    }
}

