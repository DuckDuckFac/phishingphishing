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
        Log.i(TAG, "=== UntruncContext init 블록 시작 (Build: 2024-11-15 03:05) ===")
        try {
            // Android C++ 표준 라이브러리를 먼저 로드 (필수!)
            Log.i(TAG, "🔧 C++ 표준 라이브러리 로드 시도... (NEW VERSION)")
            try {
                System.loadLibrary("c++_shared")
                Log.i(TAG, "✅ libc++_shared.so 로드 성공")
            } catch (e: UnsatisfiedLinkError) {
                Log.w(TAG, "⚠️ libc++_shared.so 로드 실패 (시스템 기본값 사용): ${e.message}")
            }
            
            // FFmpeg 라이브러리를 먼저 로드 시도 (libuntrunc.so가 FFmpeg 심볼에 의존)
            // FFmpeg-kit에서 제공하는 라이브러리들을 순서대로 로드
            val ffmpegLibraries = listOf(
                "avutil",      // libavutil.so - FFmpeg 유틸리티 라이브러리 (가장 기본)
                "avcodec",     // libavcodec.so - FFmpeg 코덱 라이브러리 (avpriv_mpegaudio_decode_header 포함)
                "avformat",    // libavformat.so - FFmpeg 포맷 라이브러리
                "avresample",  // libavresample.so - FFmpeg 리샘플링 라이브러리 (선택적)
                "swresample",  // libswresample.so - FFmpeg 소프트웨어 리샘플링 (선택적)
                "swscale"      // libswscale.so - FFmpeg 스케일링 라이브러리 (선택적)
            )
            
            var ffmpegLoaded = false
            for (libName in ffmpegLibraries) {
                try {
                    System.loadLibrary(libName)
                    Log.i(TAG, "✅ FFmpeg 라이브러리 로드 성공: $libName")
                    ffmpegLoaded = true
                } catch (e: UnsatisfiedLinkError) {
                    // FFmpeg 라이브러리가 없을 수 있음 (정적 링크된 경우)
                    Log.d(TAG, "ℹ️ FFmpeg 라이브러리 로드 시도 (없을 수 있음): $libName - ${e.message}")
                }
            }
            
            if (ffmpegLoaded) {
                Log.i(TAG, "✅ FFmpeg 공유 라이브러리 일부 로드 성공")
            } else {
                Log.i(TAG, "ℹ️ FFmpeg 공유 라이브러리 없음 (정적 링크 가정)")
            }
            
            Log.i(TAG, "untrunc 라이브러리 로드 시도...")
            Log.i(TAG, "라이브러리 이름: untrunc (libuntrunc.so)")
            Log.i(TAG, "예상 경로: jniLibs/arm64-v8a/libuntrunc.so")
            
            System.loadLibrary("untrunc")
            
            isLibraryLoaded = true
            Log.i(TAG, "✅ Untrunc native library loaded successfully")
            Log.i(TAG, "라이브러리 로드 상태: $isLibraryLoaded")
        } catch (e: UnsatisfiedLinkError) {
            isLibraryLoaded = false
            Log.e(TAG, "❌ Untrunc native library not loaded", e)
            
            // 더 자세한 오류 정보 출력
            val errorMsg = e.message ?: "Unknown error"
            Log.e(TAG, "오류 메시지: $errorMsg")
            
            // avpriv_mpegaudio_decode_header 심볼 오류인지 확인
            if (errorMsg.contains("avpriv_mpegaudio_decode_header")) {
                Log.e(TAG, "⚠️ FFmpeg 심볼 오류 감지: avpriv_mpegaudio_decode_header")
                Log.e(TAG, "해결 방법:")
                Log.e(TAG, "  1. libuntrunc.so가 FFmpeg와 정적으로 링크되어야 함")
                Log.e(TAG, "  2. 또는 FFmpeg 공유 라이브러리를 먼저 로드해야 함")
                Log.e(TAG, "  3. libuntrunc.so 재빌드 필요할 수 있음")
            }
            
            e.printStackTrace()
        } catch (e: Exception) {
            isLibraryLoaded = false
            Log.e(TAG, "❌ Unexpected error loading untrunc library", e)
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

