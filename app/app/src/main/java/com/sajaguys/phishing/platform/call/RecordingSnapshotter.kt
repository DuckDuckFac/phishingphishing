package com.sajaguys.phishing.platform.call

import android.content.Context
import android.media.MediaMetadataRetriever
import android.util.Log
import com.sajaguys.phishing.platform.stt.WhisperEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import java.io.File
import java.io.FileInputStream
import java.io.FileWriter
import java.io.RandomAccessFile
import java.nio.channels.FileChannel

/**
 * 통화 중 "열려있는" 원본 녹음 파일을 안전하게 스냅샷 복사하여,
 * 현재 시점까지의 바이트만으로 재생 가능한 완성본을 생성한다.
 * - 원자적 쓰기(tmp -> rename)
 * - 델타 복사(같은 소스에 대한 연속 호출 시 이어붙임)
 */
object RecordingSnapshotter {

    private val sourcePathToOffset = mutableMapOf<String, Long>()
    private val sourcePathToSnapshot = mutableMapOf<String, File>()
    
    private const val REFERENCE_FILE_ASSET_PATH = "untrunc/ok.m4a"
    private const val REFERENCE_FILE_NAME = "ok.m4a"
    
    /**
     * Assets에서 레퍼런스 파일을 내부 저장소로 복사
     * 예외 발생 시에도 앱이 크래시하지 않도록 안전하게 처리
     */
    private fun copyReferenceFileFromAssets(context: Context): File {
        val outputFile = File(context.filesDir, REFERENCE_FILE_NAME)
        
        if (outputFile.exists() && outputFile.length() > 1000) {
            Log.d("REC-TEST", "[copyReferenceFileFromAssets] 레퍼런스 파일 이미 존재: ${outputFile.absolutePath}, 크기: ${outputFile.length()} bytes")
            return outputFile
        }
        
        try {
            // 기존 파일이 손상되었을 수 있으므로 삭제 후 재생성
            if (outputFile.exists()) {
                outputFile.delete()
            }
            
            context.assets.open(REFERENCE_FILE_ASSET_PATH).use { input ->
                outputFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            
            // 복사 후 검증
            if (!outputFile.exists() || outputFile.length() < 1000) {
                throw IllegalStateException("레퍼런스 파일 복사 후 검증 실패: exists=${outputFile.exists()}, size=${outputFile.length()}")
            }
            
            Log.i("REC-TEST", "[copyReferenceFileFromAssets] 레퍼런스 파일 복사 완료: ${outputFile.absolutePath}, 크기: ${outputFile.length()} bytes")
            return outputFile
        } catch (e: java.io.FileNotFoundException) {
            Log.e("REC-TEST", "[copyReferenceFileFromAssets] assets 파일을 찾을 수 없음: $REFERENCE_FILE_ASSET_PATH", e)
            throw IllegalStateException("레퍼런스 파일을 assets에서 찾을 수 없음: $REFERENCE_FILE_ASSET_PATH", e)
        } catch (e: Exception) {
            Log.e("REC-TEST", "[copyReferenceFileFromAssets] 레퍼런스 파일 복사 실패", e)
            throw IllegalStateException("레퍼런스 파일 복사 실패: ${e.message}", e)
        }
    }

    /**
     * 열린 원본 파일로부터 현재 길이까지를 작업용 스냅샷으로 동기화한 뒤,
     * [RecordingFinalizer]를 통해 재생 가능한 완성본을 만든다.
     * @return 생성된 완성본 파일
     */
    fun snapshotAndFinalize(
        source: File,
        workDir: File,
        outDir: File,
        context: Context? = null,
        metadata: Map<String, String> = emptyMap()
    ): File {
        require(source.isFile) { "Source is not a file: ${source.absolutePath}" }
        if (!workDir.exists()) {
            if (!workDir.mkdirs()) {
                throw IllegalStateException("작업 디렉토리를 생성할 수 없습니다: ${workDir.absolutePath}")
            }
        }
        if (!outDir.exists()) {
            if (!outDir.mkdirs()) {
                throw IllegalStateException("출력 디렉토리를 생성할 수 없습니다: ${outDir.absolutePath}")
            }
        }

        val snapshot = getOrCreateSnapshotFile(source, workDir)

        Log.i("REC-TEST", "[snapshotAndFinalize] 시작")
        Log.i("REC-TEST", "[snapshotAndFinalize] 원본: ${source.absolutePath}")
        Log.i("REC-TEST", "[snapshotAndFinalize] 스냅샷: ${snapshot.absolutePath}")
        Log.i("REC-TEST", "[snapshotAndFinalize] 작업 디렉토리: ${workDir.absolutePath}")

        // 스냅샷 파일이 이미 존재하고 유효한지 확인
        val snapshotExists = snapshot.exists() && snapshot.isFile && snapshot.length() > 0L
        Log.i("REC-TEST", "[snapshotAndFinalize] 기존 스냅샷 확인: exists=${snapshot.exists()}, isFile=${snapshot.isFile}, length=${snapshot.length()}, 유효=${snapshotExists}")

        // 스냅샷 파일이 없거나 깨진 경우에만 원본에서 복사 시도
        if (!snapshotExists) {
            Log.i("REC-TEST", "[snapshotAndFinalize] 스냅샷 파일이 없거나 유효하지 않음, 원본에서 복사 시도...")
            try {
                safeDeltaCopy(source, snapshot)
                Log.i("REC-TEST", "[snapshotAndFinalize] safeDeltaCopy 완료")
            } catch (e: Exception) {
                Log.w("REC-TEST", "[snapshotAndFinalize] safeDeltaCopy 실패 (원본 파일 읽기 권한 문제일 수 있음)", e)
                // 원본 파일 읽기 실패해도 기존 스냅샷 파일이 있으면 사용 시도
                if (!snapshot.exists() || snapshot.length() == 0L) {
                    throw IllegalStateException("스냅샷 파일이 없고 원본에서 복사도 실패했습니다: ${e.message}", e)
                } else {
                    Log.w("REC-TEST", "[snapshotAndFinalize] 기존 스냅샷 파일 사용 (원본 복사 실패했지만 스냅샷 존재)")
                }
            }
        } else {
            Log.i("REC-TEST", "[snapshotAndFinalize] 기존 스냅샷 파일 사용 (원본 파일 읽지 않음)")
        }

        // 스냅샷 파일이 제대로 존재하는지 최종 확인
        Log.i("REC-TEST", "[snapshotAndFinalize] 스냅샷 최종 확인: exists=${snapshot.exists()}, isFile=${snapshot.isFile}, length=${snapshot.length()}")
        if (!snapshot.exists() || !snapshot.isFile) {
            throw IllegalStateException("스냅샷 파일이 생성되지 않았습니다: ${snapshot.absolutePath}")
        }
        if (snapshot.length() == 0L) {
            throw IllegalStateException("스냅샷 파일이 비어있습니다: ${snapshot.absolutePath}")
        }

        Log.i("REC-TEST", "[snapshotAndFinalize] finalize 호출 전")
        Log.i("REC-TEST", "[snapshotAndFinalize] 스냅샷 파일 정보: size=${snapshot.length()} bytes, exists=${snapshot.exists()}")
        
        // 먼저 일반 finalize 시도
        val finalized = try {
            Log.i("REC-TEST", "[snapshotAndFinalize] finalizeToPlayable 시도 중...")
            val result = if (metadata.isEmpty()) {
                RecordingFinalizer.finalizeToPlayable(snapshot, outDir)
            } else {
                RecordingFinalizer.finalizeWithMetadata(snapshot, outDir, metadata)
            }
            Log.i("REC-TEST", "[snapshotAndFinalize] finalizeToPlayable 성공: ${result.absolutePath}, size=${result.length()} bytes")
            result
        } catch (e: Exception) {
            Log.e("REC-TEST", "[snapshotAndFinalize] finalizeToPlayable 예외 발생", e)
            e.printStackTrace() // 스택 트레이스 출력
            Log.w("REC-TEST", "[snapshotAndFinalize] finalizeToPlayable 실패, untrunc 복구 시도", e)
            
            // finalize 실패 시 untrunc 복구 시도
            try {
                Log.i("REC-TEST", "[snapshotAndFinalize] ===== untrunc 복구 시도 시작 =====")
                
                // untrunc 라이브러리 로드 상태 확인
                if (!UntruncContext.isLibraryAvailable()) {
                    Log.e("REC-TEST", "[snapshotAndFinalize] ❌ untrunc 라이브러리가 로드되지 않음 - 복구 불가능")
                    Log.e("REC-TEST", "[snapshotAndFinalize] libuntrunc.so가 jniLibs/arm64-v8a/에 있는지 확인하세요")
                } else {
                    Log.i("REC-TEST", "[snapshotAndFinalize] ✅ untrunc 라이브러리 로드됨")
                }
                
                Log.i("REC-TEST", "[snapshotAndFinalize] 레퍼런스 파일 검색 시작...")
                val referenceFile = findReferenceFile(context, source.parentFile, snapshot)
                
                if (referenceFile != null) {
                    Log.i("REC-TEST", "[snapshotAndFinalize] ✅ 레퍼런스 파일 발견:")
                    Log.i("REC-TEST", "[snapshotAndFinalize]   - 경로: ${referenceFile.absolutePath}")
                    Log.i("REC-TEST", "[snapshotAndFinalize]   - 크기: ${referenceFile.length()} bytes")
                    Log.i("REC-TEST", "[snapshotAndFinalize]   - 존재: ${referenceFile.exists()}")
                    Log.i("REC-TEST", "[snapshotAndFinalize]   - 읽기 가능: ${referenceFile.canRead()}")
                    
                    Log.i("REC-TEST", "[snapshotAndFinalize] 스냅샷 파일 정보:")
                    Log.i("REC-TEST", "[snapshotAndFinalize]   - 경로: ${snapshot.absolutePath}")
                    Log.i("REC-TEST", "[snapshotAndFinalize]   - 크기: ${snapshot.length()} bytes")
                    Log.i("REC-TEST", "[snapshotAndFinalize]   - 존재: ${snapshot.exists()}")
                    Log.i("REC-TEST", "[snapshotAndFinalize]   - 읽기 가능: ${snapshot.canRead()}")
                    
                    // 전략 1: FFmpeg remux 시도 (간단하고 빠름, 레퍼런스 파일 불필요)
                    Log.i("REC-TEST", "[snapshotAndFinalize] repairWithFFmpegRemux 호출...")
                    var repaired = RecordingFinalizer.repairWithFFmpegRemux(
                        brokenFile = snapshot,
                        outDir = outDir
                    )
                    
                    // 전략 2: FFmpeg remux 실패 시 untrunc 시도 (레퍼런스 파일 필요)
                    if (repaired == null && referenceFile.exists()) {
                        Log.i("REC-TEST", "[snapshotAndFinalize] FFmpeg remux 실패, untrunc 시도...")
                        repaired = RecordingFinalizer.repairWithUntrunc(
                            brokenFile = snapshot,
                            referenceFile = referenceFile,
                            outDir = outDir
                        )
                    }
                    
                    if (repaired != null) {
                        Log.i("REC-TEST", "[snapshotAndFinalize] 복구 반환값 확인:")
                        Log.i("REC-TEST", "[snapshotAndFinalize]   - 파일: ${repaired.absolutePath}")
                        Log.i("REC-TEST", "[snapshotAndFinalize]   - 존재: ${repaired.exists()}")
                        Log.i("REC-TEST", "[snapshotAndFinalize]   - 크기: ${repaired.length()} bytes")
                        
                        if (repaired.exists() && repaired.length() > 0) {
                            Log.i("REC-TEST", "[snapshotAndFinalize] ✅ 복구 성공: ${repaired.absolutePath}, size=${repaired.length()} bytes")
                            
                            // 복구된 파일 검증
                            Log.i("REC-TEST", "[snapshotAndFinalize] 복구된 파일 검증 시작...")
                            try {
                                val mmr = android.media.MediaMetadataRetriever()
                                mmr.setDataSource(repaired.absolutePath)
                                val duration = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                                val mimeType = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                                mmr.release()
                                
                                Log.i("REC-TEST", "[snapshotAndFinalize] 복구된 파일 검증 결과:")
                                Log.i("REC-TEST", "[snapshotAndFinalize]   - duration: ${duration}ms (${duration / 1000.0}초)")
                                Log.i("REC-TEST", "[snapshotAndFinalize]   - mimeType: $mimeType")
                                
                                if (duration > 0) {
                                    Log.i("REC-TEST", "[snapshotAndFinalize] ✅ 검증 성공 - duration > 0")
                                    return repaired
                                } else {
                                    Log.w("REC-TEST", "[snapshotAndFinalize] ⚠️ 복구된 파일의 duration이 0 - 재생 불가능할 수 있음")
                                }
                            } catch (validationException: Exception) {
                                Log.e("REC-TEST", "[snapshotAndFinalize] ❌ 복구된 파일 검증 실패", validationException)
                                Log.e("REC-TEST", "[snapshotAndFinalize] 예외 타입: ${validationException.javaClass.name}")
                                Log.e("REC-TEST", "[snapshotAndFinalize] 예외 메시지: ${validationException.message}")
                                validationException.printStackTrace()
                            }
                        } else {
                            Log.w("REC-TEST", "[snapshotAndFinalize] ⚠️ 복구 결과 파일이 유효하지 않음:")
                            Log.w("REC-TEST", "[snapshotAndFinalize]   - exists: ${repaired.exists()}")
                            Log.w("REC-TEST", "[snapshotAndFinalize]   - size: ${repaired.length()} bytes")
                        }
                    } else {
                        Log.w("REC-TEST", "[snapshotAndFinalize] ⚠️ 모든 복구 방법 실패 (FFmpeg remux + untrunc)")
                    }
                } else {
                    Log.w("REC-TEST", "[snapshotAndFinalize] ⚠️ 레퍼런스 파일을 찾을 수 없음")
                    Log.w("REC-TEST", "[snapshotAndFinalize] 레퍼런스 파일 검색 경로:")
                    if (context != null) {
                        val internalRef = File(context.filesDir, "ok.m4a")
                        Log.w("REC-TEST", "[snapshotAndFinalize]   1. 내부 저장소: ${internalRef.absolutePath} (존재: ${internalRef.exists()})")
                    }
                    val sourceDir = source.parentFile
                    Log.w("REC-TEST", "[snapshotAndFinalize]   2. 원본 디렉토리: ${sourceDir?.absolutePath} (존재: ${sourceDir?.exists()})")
                }
            } catch (repairException: Exception) {
                // untrunc 복구 과정에서 예외 발생 시 로그만 남기고 원래 예외 재발생
                Log.e("REC-TEST", "[snapshotAndFinalize] ❌ untrunc 복구 중 예외 발생", repairException)
                Log.e("REC-TEST", "[snapshotAndFinalize] 예외 타입: ${repairException.javaClass.name}")
                Log.e("REC-TEST", "[snapshotAndFinalize] 예외 메시지: ${repairException.message}")
                repairException.printStackTrace() // 스택 트레이스 출력
            } finally {
                Log.i("REC-TEST", "[snapshotAndFinalize] ===== untrunc 복구 시도 종료 =====")
            }
            
            // 모든 복구 시도 실패 시 원래 예외 재발생
            Log.e("REC-TEST", "[snapshotAndFinalize] ❌ 모든 복구 시도 실패, 원래 예외 재발생")
            throw e
        }
        
        Log.i("REC-TEST", "[snapshotAndFinalize] 완료 파일: ${finalized.absolutePath}, length=${finalized.length()}")
        return finalized
    }

    /**
     * 스냅샷 파일만 생성하고 복구 시도 (untrunc 사용)
     * @param source 원본 파일
     * @param workDir 작업 디렉토리 (스냅샷 저장 위치)
     * @param outDir 출력 디렉토리 (복사할 위치, null이면 workDir에 저장)
     * @param context Context (레퍼런스 파일 찾기용, null이면 복구 시도 안 함)
     * @return 생성된 스냅샷 파일 (복구 시도 후 결과)
     */
    fun snapshotOnly(
        source: File,
        workDir: File,
        outDir: File? = null,
        context: Context? = null,
        attemptRepair: Boolean = true
    ): File {
        require(source.isFile) { "Source is not a file: ${source.absolutePath}" }
        if (!workDir.exists()) {
            if (!workDir.mkdirs()) {
                throw IllegalStateException("작업 디렉토리를 생성할 수 없습니다: ${workDir.absolutePath}")
            }
        }

        val snapshot = getOrCreateSnapshotFile(source, workDir)

        Log.i("REC-TEST", "[snapshotOnly] 시작")
        Log.i("REC-TEST", "[snapshotOnly] 원본: ${source.absolutePath}")
        Log.i("REC-TEST", "[snapshotOnly] 스냅샷: ${snapshot.absolutePath}")

        // 스냅샷 파일이 이미 존재하고 유효한지 확인
        val snapshotExists = snapshot.exists() && snapshot.isFile && snapshot.length() > 0L
        Log.i("REC-TEST", "[snapshotOnly] 기존 스냅샷 확인: exists=${snapshot.exists()}, isFile=${snapshot.isFile}, length=${snapshot.length()}, 유효=${snapshotExists}")

        // 스냅샷 파일이 없거나 깨진 경우에만 원본에서 복사 시도
        if (!snapshotExists) {
            Log.i("REC-TEST", "[snapshotOnly] 스냅샷 파일이 없거나 유효하지 않음, 원본에서 복사 시도...")
            try {
                safeDeltaCopy(source, snapshot)
                Log.i("REC-TEST", "[snapshotOnly] safeDeltaCopy 완료")
            } catch (e: Exception) {
                Log.w("REC-TEST", "[snapshotOnly] safeDeltaCopy 실패", e)
                if (!snapshot.exists() || snapshot.length() == 0L) {
                    throw IllegalStateException("스냅샷 파일이 없고 원본에서 복사도 실패했습니다: ${e.message}", e)
                }
            }
        } else {
            Log.i("REC-TEST", "[snapshotOnly] 기존 스냅샷 파일 사용")
        }

        // 스냅샷 파일이 제대로 존재하는지 최종 확인
        if (!snapshot.exists() || !snapshot.isFile) {
            throw IllegalStateException("스냅샷 파일이 생성되지 않았습니다: ${snapshot.absolutePath}")
        }
        if (snapshot.length() == 0L) {
            throw IllegalStateException("스냅샷 파일이 비어있습니다: ${snapshot.absolutePath}")
        }

        // outDir이 지정된 경우 스냅샷을 복사 (원본 파일 확장자 유지)
        val resultFile = if (outDir != null) {
            if (!outDir.exists()) {
                if (!outDir.mkdirs()) {
                    throw IllegalStateException("출력 디렉토리를 생성할 수 없습니다: ${outDir.absolutePath}")
                }
            }
            
            // 원본 파일의 확장자를 유지 (예: .m4a)
            val originalExtension = source.extension.ifBlank { "m4a" }
            val baseName = source.nameWithoutExtension
            val copiedFile = File(outDir, "${baseName}_snapshot.${originalExtension}")
            
            Log.i("REC-TEST", "[snapshotOnly] 스냅샷 복사: ${snapshot.absolutePath} -> ${copiedFile.absolutePath}")
            
            snapshot.inputStream().use { input ->
                copiedFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            
            Log.i("REC-TEST", "[snapshotOnly] 스냅샷 복사 완료: ${copiedFile.absolutePath}, 크기: ${copiedFile.length()} bytes")
            copiedFile
        } else {
            // outDir이 없으면 원본 확장자로 이름 변경하여 반환
            val originalExtension = source.extension.ifBlank { "m4a" }
            val baseName = source.nameWithoutExtension
            val renamedFile = File(snapshot.parent, "${baseName}_snapshot.${originalExtension}")
            
            if (snapshot.renameTo(renamedFile)) {
                Log.i("REC-TEST", "[snapshotOnly] 스냅샷 파일명 변경: ${snapshot.name} -> ${renamedFile.name}")
                renamedFile
            } else {
                // 이름 변경 실패 시 원본 파일 확장자로 복사
                snapshot.inputStream().use { input ->
                    renamedFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                Log.i("REC-TEST", "[snapshotOnly] 스냅샷 복사 (이름 변경 실패): ${renamedFile.absolutePath}")
                renamedFile
            }
        }

        Log.i("REC-TEST", "[snapshotOnly] 스냅샷 저장 완료: ${resultFile.absolutePath}, length=${resultFile.length()} bytes")
        
        // 복구 시도 (context가 제공되고 attemptRepair가 true인 경우)
        Log.i("REC-TEST", "[snapshotOnly] 복구 조건 확인:")
        Log.i("REC-TEST", "[snapshotOnly]   - attemptRepair: $attemptRepair")
        Log.i("REC-TEST", "[snapshotOnly]   - context: ${if (context != null) "제공됨" else "null"}")
        Log.i("REC-TEST", "[snapshotOnly]   - resultFile.exists(): ${resultFile.exists()}")
        Log.i("REC-TEST", "[snapshotOnly]   - resultFile.length(): ${resultFile.length()} bytes")
        
        if (attemptRepair && context != null && resultFile.exists() && resultFile.length() > 0) {
            Log.i("REC-TEST", "[snapshotOnly] === 복구 시도 시작 ===")
            
            try {
                val repairedDir = outDir ?: workDir
                var repaired: File? = null
                
                // 전략 1: untrunc 복구 시도 (메인 전략, 레퍼런스 파일 필요)
                Log.i("REC-TEST", "[snapshotOnly] ===== 전략 1: untrunc 복구 시도 (메인) =====")
                
                // untrunc 라이브러리 로드 상태 확인
                val isUntruncAvailable = UntruncContext.isLibraryAvailable()
                Log.i("REC-TEST", "[snapshotOnly] untrunc 라이브러리 로드 상태: $isUntruncAvailable")
                
                if (!isUntruncAvailable) {
                    Log.w("REC-TEST", "[snapshotOnly] ⚠️ untrunc 라이브러리가 로드되지 않음 - untrunc 복구 불가능")
                    Log.w("REC-TEST", "[snapshotOnly] FFmpeg remux로 fallback 시도")
                } else {
                    Log.i("REC-TEST", "[snapshotOnly] ✅ untrunc 라이브러리 로드됨")
                    
                    // 레퍼런스 파일 찾기
                    Log.i("REC-TEST", "[snapshotOnly] 레퍼런스 파일 검색 시작...")
                    Log.i("REC-TEST", "[snapshotOnly]   - context.filesDir: ${context.filesDir.absolutePath}")
                    Log.i("REC-TEST", "[snapshotOnly]   - source.parentFile: ${source.parentFile?.absolutePath}")
                    Log.i("REC-TEST", "[snapshotOnly]   - resultFile: ${resultFile.absolutePath}")
                    
                    val referenceFile = findReferenceFile(context, source.parentFile, resultFile)
                    
                    if (referenceFile != null && referenceFile.exists()) {
                        Log.i("REC-TEST", "[snapshotOnly] ✅ 레퍼런스 파일 발견:")
                        Log.i("REC-TEST", "[snapshotOnly]   - 경로: ${referenceFile.absolutePath}")
                        Log.i("REC-TEST", "[snapshotOnly]   - 크기: ${referenceFile.length()} bytes")
                        Log.i("REC-TEST", "[snapshotOnly]   - 읽기 가능: ${referenceFile.canRead()}")
                        
                        Log.i("REC-TEST", "[snapshotOnly] untrunc 복구 시작...")
                        Log.i("REC-TEST", "[snapshotOnly]   - 레퍼런스: ${referenceFile.absolutePath}")
                        Log.i("REC-TEST", "[snapshotOnly]   - 깨진 파일: ${resultFile.absolutePath}")
                        Log.i("REC-TEST", "[snapshotOnly]   - 출력 디렉토리: ${repairedDir.absolutePath}")
                        
                        try {
                            repaired = RecordingFinalizer.repairWithUntrunc(
                                brokenFile = resultFile,
                                referenceFile = referenceFile,
                                outDir = repairedDir
                            )
                            
                            Log.i("REC-TEST", "[snapshotOnly] untrunc 복구 호출 완료, 반환값: ${if (repaired != null) repaired.absolutePath else "null"}")
                            
                            if (repaired != null && repaired.exists() && repaired.length() > 0) {
                                Log.i("REC-TEST", "[snapshotOnly] ✅ untrunc 복구 성공: ${repaired.absolutePath}, size=${repaired.length()} bytes")
                                
                                // 복구된 파일 검증
                                try {
                                    val mmr = android.media.MediaMetadataRetriever()
                                    mmr.setDataSource(repaired.absolutePath)
                                    val duration = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                                    val mimeType = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                                    mmr.release()
                                    
                                    Log.i("REC-TEST", "[snapshotOnly] untrunc 복구된 파일 검증:")
                                    Log.i("REC-TEST", "[snapshotOnly]   - duration: ${duration}ms (${duration / 1000.0}초)")
                                    Log.i("REC-TEST", "[snapshotOnly]   - mimeType: $mimeType")
                                    
                                    if (duration > 0) {
                                        Log.i("REC-TEST", "[snapshotOnly] ✅ untrunc 검증 성공 - duration > 0, 복구된 파일 반환")
                                        Log.i("REC-TEST", "[snapshotOnly] 복구된 파일명: ${repaired.name}")
                                        return repaired
                                    } else {
                                        Log.w("REC-TEST", "[snapshotOnly] ⚠️ untrunc 복구된 파일의 duration이 0 - FFmpeg remux로 fallback")
                                        repaired = null // duration이 0이면 실패로 간주
                                    }
                                } catch (e: Exception) {
                                    Log.e("REC-TEST", "[snapshotOnly] ❌ untrunc 복구된 파일 검증 실패 - FFmpeg remux로 fallback", e)
                                    repaired = null // 검증 실패 시 null로 설정하여 fallback 시도
                                }
                            } else {
                                Log.w("REC-TEST", "[snapshotOnly] ⚠️ untrunc 복구 실패 또는 결과 파일이 유효하지 않음")
                                Log.w("REC-TEST", "[snapshotOnly]   - repaired == null: ${repaired == null}")
                                if (repaired != null) {
                                    Log.w("REC-TEST", "[snapshotOnly]   - repaired.exists(): ${repaired.exists()}")
                                    Log.w("REC-TEST", "[snapshotOnly]   - repaired.length(): ${repaired.length()} bytes")
                                }
                                Log.w("REC-TEST", "[snapshotOnly] FFmpeg remux로 fallback")
                            }
                        } catch (e: Exception) {
                            Log.e("REC-TEST", "[snapshotOnly] ❌ untrunc 복구 중 예외 발생 - FFmpeg remux로 fallback", e)
                            e.printStackTrace()
                            repaired = null
                        }
                    } else {
                        Log.w("REC-TEST", "[snapshotOnly] ⚠️ 레퍼런스 파일을 찾을 수 없음")
                        Log.w("REC-TEST", "[snapshotOnly]   - referenceFile == null: ${referenceFile == null}")
                        if (referenceFile != null) {
                            Log.w("REC-TEST", "[snapshotOnly]   - referenceFile.exists(): ${referenceFile.exists()}")
                        }
                        Log.w("REC-TEST", "[snapshotOnly] FFmpeg remux로 fallback")
                    }
                }
                
                Log.i("REC-TEST", "[snapshotOnly] ===== 전략 1 (untrunc) 종료, repaired: ${if (repaired != null) repaired.absolutePath else "null"} =====")
                
                // 전략 2: untrunc 실패 시 FFmpeg remux 시도 (fallback)
                if (repaired == null) {
                    Log.i("REC-TEST", "[snapshotOnly] 전략 2: FFmpeg remux 시도 (fallback)...")
                    repaired = RecordingFinalizer.repairWithFFmpegRemux(
                        brokenFile = resultFile,
                        outDir = repairedDir
                    )
                    
                    if (repaired != null && repaired.exists() && repaired.length() > 0) {
                        Log.i("REC-TEST", "[snapshotOnly] ✅ FFmpeg remux 성공: ${repaired.absolutePath}, size=${repaired.length()} bytes")
                        
                        // 복구된 파일 검증 (재생 가능 여부 확인)
                        try {
                            val mmr = android.media.MediaMetadataRetriever()
                            mmr.setDataSource(repaired.absolutePath)
                            val duration = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                            val mimeType = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                            mmr.release()
                            
                            Log.i("REC-TEST", "[snapshotOnly] FFmpeg remux 결과 검증:")
                            Log.i("REC-TEST", "[snapshotOnly]   - duration: ${duration}ms (${duration / 1000.0}초)")
                            Log.i("REC-TEST", "[snapshotOnly]   - mimeType: $mimeType")
                            
                            if (duration > 0) {
                                Log.i("REC-TEST", "[snapshotOnly] ✅ FFmpeg remux 검증 성공 - duration > 0, 복구된 파일 반환")
                                Log.i("REC-TEST", "[snapshotOnly] 복구된 파일명: ${repaired.name}")
                                return repaired
                            } else {
                                Log.w("REC-TEST", "[snapshotOnly] ⚠️ FFmpeg remux 결과 파일의 duration이 0 - 재생 불가능할 수 있음")
                                Log.w("REC-TEST", "[snapshotOnly] 파일이 생성되었지만 moov atom이 없거나 불완전할 수 있습니다")
                                repaired = null // duration이 0이면 실패로 간주
                            }
                        } catch (e: Exception) {
                            Log.e("REC-TEST", "[snapshotOnly] ❌ FFmpeg remux 결과 파일 검증 실패", e)
                            Log.e("REC-TEST", "[snapshotOnly] 파일이 생성되었지만 재생 불가능할 수 있습니다")
                            repaired = null
                        }
                    } else {
                        Log.w("REC-TEST", "[snapshotOnly] ⚠️ FFmpeg remux가 null을 반환했거나 파일이 유효하지 않음")
                    }
                }
                
                // 모든 복구 시도 실패
                if (repaired == null) {
                    Log.e("REC-TEST", "[snapshotOnly] ❌ 모든 복구 방법 실패 (untrunc + FFmpeg remux)")
                    Log.e("REC-TEST", "[snapshotOnly] 복구되지 않은 스냅샷 파일 반환: ${resultFile.absolutePath}")
                }
            } catch (e: Exception) {
                Log.e("REC-TEST", "[snapshotOnly] ❌ 복구 시도 중 예외 발생", e)
                e.printStackTrace()
            } finally {
                Log.i("REC-TEST", "[snapshotOnly] === 복구 시도 종료 ===")
            }
        } else {
            if (!attemptRepair) {
                Log.i("REC-TEST", "[snapshotOnly] 복구 시도 비활성화됨 (attemptRepair=false) - 스냅샷만 생성")
            } else if (context == null) {
                Log.i("REC-TEST", "[snapshotOnly] Context가 제공되지 않아 복구 시도 안 함 (깨진 형태로 저장)")
            }
        }
        
        // 최종 반환 메시지 (복구 성공 시에는 이미 return되었으므로, 여기까지 왔다면 복구 실패)
        if (!attemptRepair) {
            Log.i("REC-TEST", "[snapshotOnly] 최종 반환: ${resultFile.absolutePath} (복구 시도 안 함 - 스냅샷만 생성)")
        } else if (context == null) {
            Log.i("REC-TEST", "[snapshotOnly] 최종 반환: ${resultFile.absolutePath} (복구 시도 안 함 - Context 없음)")
        } else {
            Log.w("REC-TEST", "[snapshotOnly] 최종 반환: ${resultFile.absolutePath} (복구 실패 - 깨진 형태로 반환)")
            Log.w("REC-TEST", "[snapshotOnly] ⚠️ 모든 복구 방법 실패 (FFmpeg remux + untrunc 모두 실패)")
        }
        return resultFile
    }

    /**
     * 지정된 기간 동안 주기적으로 스냅샷을 갱신하며 최신 완성본을 계속 갱신한다.
     * @param pollIntervalMs 폴링 주기(예: 2000ms)
     * @param durationMs 전체 대기 시간(예: 15000ms)
     * @return 마지막으로 생성된 완성본 파일(없으면 null)
     */
    fun pollSnapshotAndFinalize(
        source: File,
        workDir: File,
        outDir: File,
        context: Context? = null,
        pollIntervalMs: Long = 2000,
        durationMs: Long = 15000,
        metadata: Map<String, String> = emptyMap()
    ): File? {
        var lastOut: File? = null
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < durationMs) {
            try {
                lastOut = snapshotAndFinalize(source, workDir, outDir, context, metadata)
            } catch (_: Throwable) {
                // 무시 후 다음 라운드 재시도
            }
            try {
                Thread.sleep(pollIntervalMs)
            } catch (_: InterruptedException) {
                break
            }
        }
        return lastOut
    }

    /**
     * 같은 소스에 대해 누적 델타만 복사하여 스냅샷을 갱신한다.
     * 실패 시 예외를 throw하여 호출측에서 처리하도록 한다.
     */
    private fun safeDeltaCopy(source: File, snapshot: File) {
        val key = source.absolutePath
        var last = sourcePathToOffset[key] ?: 0L

        Log.i("REC-TEST", "[safeDeltaCopy] 시작")
        Log.i("REC-TEST", "[safeDeltaCopy] 원본 경로: ${source.absolutePath}")
        Log.i("REC-TEST", "[safeDeltaCopy] 스냅샷 경로: ${snapshot.absolutePath}")
        Log.i("REC-TEST", "[safeDeltaCopy] 이전 오프셋: $last")

        // 원본 파일 접근 가능 여부 확인
        Log.i("REC-TEST", "[safeDeltaCopy] 원본 존재 확인: ${source.exists()}")
        if (!source.exists()) {
            throw IllegalStateException("원본 파일이 존재하지 않습니다: ${source.absolutePath}")
        }

        // Android 10+ Scoped Storage: canRead()가 false를 반환하지만 실제로는 읽을 수 있는 경우가 많음
        // canRead() 체크를 제거하고 직접 읽기 시도 (예외 발생 시 처리)
        Log.i("REC-TEST", "[safeDeltaCopy] 원본 읽기 가능 확인: ${source.canRead()} (Android 10+에서는 false일 수 있지만 실제로는 읽을 수 있음)")

        Log.i("REC-TEST", "[safeDeltaCopy] 원본이 파일인지 확인: ${source.isFile}")
        if (!source.isFile) {
            throw IllegalArgumentException("원본이 파일이 아닙니다: ${source.absolutePath}")
        }

        val srcLen = source.length()
        Log.i("REC-TEST", "[safeDeltaCopy] 원본 크기: $srcLen bytes")

        if (srcLen <= last) {
            Log.i("REC-TEST", "[safeDeltaCopy] 이미 복사 완료된 것으로 보임 (srcLen=$srcLen <= last=$last)")
            // 이미 복사 완료된 경우 기존 스냅샷 확인 후 반환
            if (snapshot.exists() && snapshot.isFile) {
                Log.i("REC-TEST", "[safeDeltaCopy] 기존 스냅샷이 존재하므로 스킵")
                return
            }
            Log.i("REC-TEST", "[safeDeltaCopy] 스냅샷이 없으므로 처음부터 복사 진행")
        }

        if (last > 0L && !snapshot.exists()) {
            Log.w("REC-TEST", "[safeDeltaCopy] 기존 스냅샷이 사라져 오프셋을 0으로 초기화합니다 (was=$last)")
            last = 0L
            sourcePathToOffset[key] = 0L
        }

        val parentDir = snapshot.parentFile
        if (parentDir == null) {
            throw IllegalStateException("스냅샷 파일의 부모 디렉토리가 null입니다: ${snapshot.absolutePath}")
        }

        Log.i("REC-TEST", "[safeDeltaCopy] 부모 디렉토리: ${parentDir.absolutePath}")

        if (!parentDir.exists()) {
            Log.i("REC-TEST", "[safeDeltaCopy] 부모 디렉토리 생성 시도")
            if (!parentDir.mkdirs()) {
                throw IllegalStateException("작업 디렉토리를 생성할 수 없습니다: ${parentDir.absolutePath}")
            }
            Log.i("REC-TEST", "[safeDeltaCopy] 부모 디렉토리 생성 완료")
        }

        val tmp = File(parentDir, snapshot.name + ".tmp")
        Log.i("REC-TEST", "[safeDeltaCopy] 임시 파일: ${tmp.absolutePath}")

        try {
            // 기존 스냅샷이 있다면 먼저 복사
            if (snapshot.exists()) {
                Log.i("REC-TEST", "[safeDeltaCopy] 기존 스냅샷 복사 중...")
                FileInputStream(snapshot).channel.use { existing ->
                    RandomAccessFile(tmp, "rw").channel.use { out ->
                        transferAll(existing, out)
                    }
                }
                Log.i("REC-TEST", "[safeDeltaCopy] 기존 스냅샷 복사 완료")
            } else {
                Log.i("REC-TEST", "[safeDeltaCopy] 빈 임시 파일 생성")
                // 빈 파일 생성
                RandomAccessFile(tmp, "rw").use { /* touch file */ }
            }

            // 소스에서 델타만 이어붙임
            Log.i("REC-TEST", "[safeDeltaCopy] 원본 파일에서 데이터 읽기 시작 (offset: $last, length: ${srcLen - last})")
            try {
                // Android 10+ Scoped Storage: FileInputStream 사용 (RandomAccessFile보다 권한 문제가 덜 발생)
                FileInputStream(source).use { input ->
                    RandomAccessFile(tmp, "rw").channel.use { out ->
                        // 오프셋만큼 건너뛰기
                        if (last > 0) {
                            val skipped = input.skip(last)
                            if (skipped < last) {
                                throw IllegalStateException("파일 오프셋 건너뛰기 실패: $skipped / $last bytes")
                            }
                            Log.i("REC-TEST", "[safeDeltaCopy] 오프셋 건너뛰기 완료: $skipped bytes")
                        }
                        
                        // 출력 위치를 파일 끝으로 설정
                        out.position(out.size())
                        
                        // 나머지 데이터 복사
                        val buffer = ByteArray(8192)
                        var totalRead = 0L
                        var bytesRead = 0
                        while (totalRead < srcLen - last) {
                            bytesRead = input.read(buffer)
                            if (bytesRead == -1) break
                            out.write(java.nio.ByteBuffer.wrap(buffer, 0, bytesRead))
                            totalRead += bytesRead
                        }
                        
                        Log.i("REC-TEST", "[safeDeltaCopy] 전송 완료: $totalRead bytes / 필요: ${srcLen - last} bytes")
                        if (totalRead < srcLen - last) {
                            throw IllegalStateException("파일 복사가 완료되지 않았습니다. 전송됨: $totalRead / 필요: ${srcLen - last}")
                        }
                    }
                }
                Log.i("REC-TEST", "[safeDeltaCopy] 데이터 읽기 완료")
            } catch (e: java.io.FileNotFoundException) {
                throw IllegalStateException("원본 파일을 열 수 없습니다 (권한 문제 또는 파일이 사용 중): ${source.absolutePath}", e)
            } catch (e: java.nio.file.AccessDeniedException) {
                throw IllegalStateException("원본 파일에 접근할 수 없습니다 (권한 문제): ${source.absolutePath}", e)
            } catch (e: SecurityException) {
                throw IllegalStateException("원본 파일에 접근할 수 없습니다 (보안 예외): ${source.absolutePath}", e)
            }

            // 원자적 교체
            Log.i("REC-TEST", "[safeDeltaCopy] 스냅샷 파일 교체 시작")
            if (snapshot.exists() && !snapshot.delete()) {
                throw IllegalStateException("기존 스냅샷 파일을 삭제할 수 없습니다: ${snapshot.absolutePath}")
            }
            Log.i("REC-TEST", "[safeDeltaCopy] 임시 파일 이름 변경 시도: ${tmp.absolutePath} -> ${snapshot.absolutePath}")
            if (!tmp.renameTo(snapshot)) {
                throw IllegalStateException("임시 파일을 스냅샷으로 이름 변경할 수 없습니다: ${tmp.absolutePath} -> ${snapshot.absolutePath}")
            }
            Log.i("REC-TEST", "[safeDeltaCopy] 스냅샷 파일 교체 완료")

            // 스냅샷 파일이 제대로 생성되었는지 확인
            Log.i("REC-TEST", "[safeDeltaCopy] 스냅샷 최종 확인: exists=${snapshot.exists()}, isFile=${snapshot.isFile}, length=${snapshot.length()}")
            if (!snapshot.exists() || !snapshot.isFile) {
                throw IllegalStateException("스냅샷 파일이 생성되지 않았습니다: ${snapshot.absolutePath}")
            }

            sourcePathToOffset[key] = srcLen
            Log.i("REC-TEST", "[safeDeltaCopy] 완료 (새 오프셋: $srcLen)")
        } catch (e: Exception) {
            Log.e("REC-TEST", "[safeDeltaCopy] 예외 발생", e)
            // 임시 파일 정리
            if (tmp.exists()) {
                tmp.delete()
            }
            // 예외를 다시 throw하여 호출측에서 처리
            throw IllegalStateException("파일 복사 실패: ${e.message}", e)
        }
    }

    private fun getOrCreateSnapshotFile(source: File, workDir: File): File {
        val key = source.absolutePath
        val existing = sourcePathToSnapshot[key]
        if (existing != null && existing.parentFile == workDir) {
            return existing
        }

        val safeBaseName = sanitizeFileName(
            source.nameWithoutExtension.ifBlank { "call_recording" }
        )
        val hashSuffix = run {
            val hash = source.absolutePath.hashCode()
            val positive = if (hash == Int.MIN_VALUE) 0 else abs(hash)
            positive.toString(16)
        }
        val snapshot = File(workDir, "${safeBaseName}_${hashSuffix}_snapshot.src")
        sourcePathToSnapshot[key] = snapshot
        return snapshot
    }

    private fun sanitizeFileName(input: String): String {
        // Replace characters that can cause issues with filesystem operations.
        val cleaned = input.replace(Regex("[\\\\/:*?\"<>|]"), "_")
        return if (cleaned.isBlank()) "call_recording" else cleaned
    }

    private fun transferAll(from: FileChannel, to: FileChannel) {
        var pos = 0L
        val size = from.size()
        while (pos < size) {
            pos += from.transferTo(pos, size - pos, to)
        }
    }

    /**
     * 레퍼런스 파일 찾기
     * 1. 내부 저장소의 레퍼런스 파일 (assets에서 복사한 파일) 우선 사용
     * 2. 원본 파일의 디렉토리에서 검색
     * 3. 지정된 디렉토리에서 검색
     * @param context Context (내부 저장소 레퍼런스 파일 사용용)
     * @param directory 검색할 디렉토리
     * @param brokenFile 깨진 파일 (이 파일은 제외)
     * @return 레퍼런스 파일, 없으면 null
     */
    private fun findReferenceFile(context: Context?, directory: File?, brokenFile: File): File? {
        // 1. 먼저 내부 저장소의 레퍼런스 파일 확인 (assets에서 복사한 파일)
        if (context != null) {
            try {
                val referenceFile = copyReferenceFileFromAssets(context)
                if (referenceFile.exists() && referenceFile.length() > 1000) {
                    Log.i("REC-TEST", "[findReferenceFile] 내부 저장소 레퍼런스 파일 사용: ${referenceFile.absolutePath}, 크기: ${referenceFile.length()} bytes")
                    return referenceFile
                } else {
                    Log.w("REC-TEST", "[findReferenceFile] 레퍼런스 파일이 존재하지 않거나 크기가 너무 작음: exists=${referenceFile.exists()}, size=${referenceFile.length()}")
                }
            } catch (e: Exception) {
                // 예외 발생 시 로그만 남기고 계속 진행 (앱 크래시 방지)
                Log.w("REC-TEST", "[findReferenceFile] 내부 저장소 레퍼런스 파일 사용 실패, 다른 위치에서 검색 계속", e)
            }
        }
        
        // 2. 원본 파일의 디렉토리에서 검색
        val sourceDir = brokenFile.parentFile
        if (sourceDir != null && sourceDir.exists() && sourceDir.isDirectory) {
            val candidates = sourceDir.listFiles { file ->
                file.isFile && 
                file.extension.lowercase() in listOf("m4a", "mp4", "3gp") &&
                file != brokenFile &&
                file.length() > 1000 // 최소 크기 체크 (1KB 이상)
            } ?: emptyArray()
            
            if (candidates.isNotEmpty()) {
                val reference = candidates.maxByOrNull { it.lastModified() }
                Log.i("REC-TEST", "[findReferenceFile] 원본 디렉토리에서 찾음: ${reference?.absolutePath}, 크기: ${reference?.length()} bytes")
                return reference
            }
        }
        
        // 3. 지정된 디렉토리에서 검색
        if (directory != null && directory.exists() && directory.isDirectory) {
            val candidates = directory.listFiles { file ->
                file.isFile && 
                file.extension.lowercase() in listOf("m4a", "mp4", "3gp") &&
                file != brokenFile &&
                file.length() > 1000 // 최소 크기 체크 (1KB 이상)
            } ?: emptyArray()
            
            if (candidates.isNotEmpty()) {
                val reference = candidates.maxByOrNull { it.lastModified() }
                Log.i("REC-TEST", "[findReferenceFile] 지정 디렉토리에서 찾음: ${reference?.absolutePath}, 크기: ${reference?.length()} bytes")
                return reference
            }
        }
        
        Log.w("REC-TEST", "[findReferenceFile] 레퍼런스 파일을 찾을 수 없음")
        return null
    }

    /**
     * 스냅샷 생성, 복구, 그리고 STT 변환을 한 번에 수행
     * @param source 원본 녹음 파일
     * @param workDir 작업 디렉토리
     * @param outDir 출력 디렉토리
     * @param context Context (Whisper 초기화용)
     * @param metadata 메타데이터 (선택)
     * @return STT 결과 텍스트와 파일 경로를 포함한 결과
     */
    suspend fun snapshotAndFinalizeWithSTT(
        source: File,
        workDir: File,
        outDir: File,
        context: Context,
        metadata: Map<String, String> = emptyMap()
    ): STTResult = withContext(Dispatchers.IO) {
        Log.i("REC-TEST", "[snapshotAndFinalizeWithSTT] 시작")
        
        // 1. 스냅샷 생성 및 복구
        val finalized = try {
            snapshotAndFinalize(source, workDir, outDir, context, metadata)
        } catch (e: Exception) {
            Log.e("REC-TEST", "[snapshotAndFinalizeWithSTT] 스냅샷 생성/복구 실패", e)
            return@withContext STTResult(
                success = false,
                finalizedFile = null,
                sttText = null,
                sttTextFile = null,
                errorMessage = e.message ?: "Unknown error"
            )
        }
        
        Log.i("REC-TEST", "[snapshotAndFinalizeWithSTT] 스냅샷 복구 완료: ${finalized.absolutePath}")
        
        // 2. 파일 검증
        val mmr = MediaMetadataRetriever()
        try {
            mmr.setDataSource(finalized.absolutePath)
            val duration = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            Log.i("REC-TEST", "[snapshotAndFinalizeWithSTT] 파일 검증 완료: duration=${duration}ms")
            
            if (duration == 0L) {
                Log.w("REC-TEST", "[snapshotAndFinalizeWithSTT] 파일 duration이 0이므로 STT 스킵")
                return@withContext STTResult(
                    success = true,
                    finalizedFile = finalized,
                    sttText = null,
                    sttTextFile = null,
                    errorMessage = "File duration is 0"
                )
            }
        } catch (e: Exception) {
            Log.e("REC-TEST", "[snapshotAndFinalizeWithSTT] 파일 검증 실패", e)
            return@withContext STTResult(
                success = true,
                finalizedFile = finalized,
                sttText = null,
                sttTextFile = null,
                errorMessage = "File validation failed: ${e.message}"
            )
        } finally {
            try {
                mmr.release()
            } catch (e: Exception) {
                // ignore
            }
        }
        
        // 3. WAV로 변환 (Whisper는 WAV 필요)
        val wavFile = File(outDir, "${finalized.nameWithoutExtension}_stt.wav")
        val wavResult = RecordingFinalizer.transcodeToPcmWave(finalized, outDir)
        if (wavResult == null) {
            Log.e("REC-TEST", "[snapshotAndFinalizeWithSTT] WAV 변환 실패")
            return@withContext STTResult(
                success = true,
                finalizedFile = finalized,
                sttText = null,
                sttTextFile = null,
                errorMessage = "WAV conversion failed"
            )
        }
        
        Log.i("REC-TEST", "[snapshotAndFinalizeWithSTT] WAV 변환 완료: ${wavResult.absolutePath}")
        
        // 4. STT 실행
        val whisperEngine = WhisperEngine(context)
        val initResult = whisperEngine.initialize()
        if (initResult.isFailure) {
            Log.e("REC-TEST", "[snapshotAndFinalizeWithSTT] Whisper 초기화 실패", initResult.exceptionOrNull())
            whisperEngine.release()
            return@withContext STTResult(
                success = true,
                finalizedFile = finalized,
                sttText = null,
                sttTextFile = null,
                errorMessage = "Whisper initialization failed: ${initResult.exceptionOrNull()?.message}"
            )
        }
        
        Log.i("REC-TEST", "[snapshotAndFinalizeWithSTT] Whisper 초기화 완료")
        
        val sttResult = whisperEngine.transcribe(wavResult)
        whisperEngine.release()
        
        // WAV 임시 파일 삭제 (선택적)
        try {
            wavResult.delete()
        } catch (e: Exception) {
            // ignore
        }
        
        if (sttResult.isSuccess) {
            val text = sttResult.getOrNull() ?: ""
            Log.i("REC-TEST", "[snapshotAndFinalizeWithSTT] STT 완료: ${text.take(100)}...")
            
            // 5. STT 결과를 파일로 저장
            val sttTextFile = File(outDir, "${finalized.nameWithoutExtension}_stt.txt")
            try {
                FileWriter(sttTextFile).use { writer ->
                    writer.write(text)
                }
                Log.i("REC-TEST", "[snapshotAndFinalizeWithSTT] STT 결과 저장 완료: ${sttTextFile.absolutePath}")
            } catch (e: Exception) {
                Log.e("REC-TEST", "[snapshotAndFinalizeWithSTT] STT 결과 저장 실패", e)
            }
            
            STTResult(
                success = true,
                finalizedFile = finalized,
                sttText = text,
                sttTextFile = sttTextFile,
                errorMessage = null
            )
        } else {
            Log.e("REC-TEST", "[snapshotAndFinalizeWithSTT] STT 실패", sttResult.exceptionOrNull())
            STTResult(
                success = true,
                finalizedFile = finalized,
                sttText = null,
                sttTextFile = null,
                errorMessage = "STT failed: ${sttResult.exceptionOrNull()?.message}"
            )
        }
    }

    /**
     * STT 결과 데이터 클래스
     */
    data class STTResult(
        val success: Boolean,
        val finalizedFile: File?,
        val sttText: String?,
        val sttTextFile: File?,
        val errorMessage: String?
    )
}



