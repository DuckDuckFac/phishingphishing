package com.sajaguys.phishing.platform.call

import android.util.Log

/**
 * Untrunc 네이티브 라이브러리 래퍼
 * 깨진 녹음 파일을 레퍼런스 파일을 참고하여 복구
 */
object UntruncContext {
    private const val TAG = "UntruncContext"
    private var isLibraryLoaded = false
    
    init {
        Log.i(TAG, "=== UntruncContext init 블록 시작 ===")
        try {
            Log.i(TAG, "untrunc 라이브러리 로드 시도...")
            Log.i(TAG, "라이브러리 이름: untrunc (libuntrunc.so)")
            Log.i(TAG, "예상 경로: jniLibs/arm64-v8a/libuntrunc.so")
            
            System.loadLibrary("untrunc")
            
            isLibraryLoaded = true
            Log.i(TAG, "✅ Untrunc native library loaded successfully")
            Log.i(TAG, "라이브러리 로드 상태: $isLibraryLoaded")
        } catch (e: UnsatisfiedLinkError) {
            isLibraryLoaded = false
            Log.e(TAG, "❌ Failed to load untrunc native library", e)
            Log.e(TAG, "예외 타입: UnsatisfiedLinkError")
            Log.e(TAG, "오류 메시지: ${e.message}")
            Log.e(TAG, "가능한 원인:")
            Log.e(TAG, "  1. libuntrunc.so가 jniLibs/arm64-v8a/에 없음")
            Log.e(TAG, "  2. 라이브러리 의존성 문제 (필요한 다른 .so 파일 누락)")
            Log.e(TAG, "  3. 아키텍처 불일치 (arm64-v8a가 아닌 다른 ABI)")
            Log.e(TAG, "  4. 라이브러리 심볼 누락 (untrunc_repair 함수 없음)")
            e.printStackTrace()
        } catch (e: Exception) {
            isLibraryLoaded = false
            Log.e(TAG, "❌ Unexpected error loading untrunc library", e)
            Log.e(TAG, "예외 타입: ${e.javaClass.name}")
            Log.e(TAG, "예외 메시지: ${e.message}")
            e.printStackTrace()
        } finally {
            Log.i(TAG, "=== UntruncContext init 블록 종료 ===")
            Log.i(TAG, "최종 라이브러리 로드 상태: $isLibraryLoaded")
        }
    }
    
    /**
     * 라이브러리 로드 상태 확인
     */
    fun isLibraryAvailable(): Boolean {
        return isLibraryLoaded
    }
    
    /**
     * 깨진 녹음 파일을 레퍼런스 파일을 참고하여 복구
     * 
     * @param referenceFile 정상적인 레퍼런스 파일 경로 (같은 앱에서 녹화한 정상 파일)
     * @param brokenFile 깨진/truncated 파일 경로
     * @param outputFile 복구된 파일을 저장할 경로
     * @return true: 성공, false: 실패
     */
    fun repairRecording(
        referenceFile: String,
        brokenFile: String,
        outputFile: String
    ): Boolean {
        Log.i(TAG, "=== repairRecording 호출 ===")
        Log.i(TAG, "라이브러리 로드 상태: $isLibraryLoaded")
        
        if (!isLibraryLoaded) {
            Log.e(TAG, "❌ 라이브러리가 로드되지 않음 - 복구 불가능")
            return false
        }
        
        Log.i(TAG, "입력 파라미터:")
        Log.i(TAG, "  - 레퍼런스: $referenceFile")
        Log.i(TAG, "  - 깨진 파일: $brokenFile")
        Log.i(TAG, "  - 출력: $outputFile")
        
        return try {
            Log.i(TAG, "네이티브 메서드 호출 시작...")
            val result = repairRecordingNative(referenceFile, brokenFile, outputFile)
            Log.i(TAG, "네이티브 메서드 호출 완료, 반환값: $result")
            
            if (result == 0) {
                Log.i(TAG, "✅ Recording repair succeeded: $outputFile")
                true
            } else {
                Log.e(TAG, "❌ Recording repair failed with code: $result")
                Log.e(TAG, "반환 코드 의미: 0=성공, -1=실패")
                false
            }
        } catch (e: UnsatisfiedLinkError) {
            Log.e(TAG, "❌ UnsatisfiedLinkError during repair", e)
            Log.e(TAG, "네이티브 메서드를 찾을 수 없음 - 라이브러리 로드 확인 필요")
            e.printStackTrace()
            false
        } catch (e: Exception) {
            Log.e(TAG, "❌ Exception during repair", e)
            Log.e(TAG, "예외 타입: ${e.javaClass.name}")
            Log.e(TAG, "예외 메시지: ${e.message}")
            e.printStackTrace()
            false
        } catch (e: Throwable) {
            Log.e(TAG, "❌ Fatal error during repair", e)
            Log.e(TAG, "치명적 오류 타입: ${e.javaClass.name}")
            Log.e(TAG, "치명적 오류 메시지: ${e.message}")
            e.printStackTrace()
            false
        } finally {
            Log.i(TAG, "=== repairRecording 종료 ===")
        }
    }
    
    /**
     * 네이티브 메서드: 녹음 파일 복구
     * @return 0: 성공, -1: 실패
     */
    private external fun repairRecordingNative(
        referenceFile: String,
        brokenFile: String,
        outputFile: String
    ): Int
}

