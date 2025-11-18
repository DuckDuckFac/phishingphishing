package com.sajaguys.phishing.feature.callrecording.domain

import android.content.Context
import android.util.Log
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import com.sajaguys.phishing.feature.callrecording.monitor.CallRecordingDirectoryWatcher
import com.sajaguys.phishing.platform.call.RecordingSnapshotter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CallRecordingManager @Inject constructor(
    @ApplicationContext private val context: Context
) {

    suspend fun getRecordingDirectory(): File? = ensureRecordingDirectory()

    suspend fun watchNewRecordings(callStartTime: Long): Flow<File> {
        val directory = ensureRecordingDirectory()
        if (directory == null || !directory.exists()) {
            Log.w(TAG, "녹음 디렉터리를 찾을 수 없습니다: $DEFAULT_RECORDING_PATH")
            return emptyFlow()
        }
        return CallRecordingDirectoryWatcher(directory).watch(callStartTime)
    }

    suspend fun copyRecordingToPrivateStorage(source: File): File? = withContext(Dispatchers.IO) {
        if (!source.exists()) {
            Log.w(TAG, "원본 파일이 존재하지 않습니다: ${source.absolutePath}")
            return@withContext null
        }

        val destDir = File(context.getExternalFilesDir(null), "call_recordings")
        if (!destDir.exists() && !destDir.mkdirs()) {
            Log.e(TAG, "대상 디렉터리 생성 실패: ${destDir.absolutePath}")
            return@withContext null
        }

        val extension = source.extension.ifBlank { "m4a" }
        val baseName = source.nameWithoutExtension.ifBlank { "recording" }
        val destFile = File(destDir, "${baseName}_${System.currentTimeMillis()}.$extension")

        runCatching {
            source.inputStream().use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
        }.onFailure { error ->
            Log.e(TAG, "원본 파일 복사 실패: ${source.absolutePath}", error)
            destFile.delete()
            return@withContext null
        }

        destFile
    }

    suspend fun createLiveSnapshot(source: File, attemptRepair: Boolean = true): SnapshotResult? = withContext(Dispatchers.IO) {
        if (!source.exists()) {
            Log.w(TAG, "스냅샷 대상 파일이 존재하지 않습니다: ${source.absolutePath}")
            return@withContext null
        }

        return@withContext try {
            val workDir = File(context.cacheDir, "call_snapshot_work")
            val liveDir = File(context.getExternalFilesDir(null), "call_recordings/live")
            if (!workDir.exists()) workDir.mkdirs()
            if (!liveDir.exists()) liveDir.mkdirs()

            Log.d(TAG, "스냅샷 생성 시작: source=${source.absolutePath}, size=${source.length()} bytes, attemptRepair=$attemptRepair")
            
            // 스냅샷 생성 (복구 시도는 attemptRepair 파라미터로 제어)
            val snapshot = RecordingSnapshotter.snapshotOnly(source, workDir, liveDir, context, attemptRepair)
            
            Log.i(TAG, "✅ 스냅샷 저장 완료: ${snapshot.absolutePath}, size=${snapshot.length()} bytes")
            
            // 복구된 파일 검증
            val validationResult = validateSnapshot(snapshot)
            if (validationResult.isValid) {
                Log.i(TAG, "✅ 스냅샷 생성 및 검증 성공: ${snapshot.absolutePath}, duration=${validationResult.durationMs}ms")
            } else {
                Log.w(TAG, "⚠️ 스냅샷 생성되었지만 검증 실패: ${snapshot.absolutePath}, reason=${validationResult.errorMessage}")
            }
            
            SnapshotResult(
                file = snapshot,
                isValid = validationResult.isValid,
                durationMs = validationResult.durationMs,
                errorMessage = validationResult.errorMessage
            )
        } catch (e: Exception) {
            Log.e(TAG, "❌ 실시간 스냅샷 실패", e)
            e.printStackTrace() // 스택 트레이스 출력
            SnapshotResult(
                file = null,
                isValid = false,
                durationMs = 0L,
                errorMessage = e.message ?: "Unknown error"
            )
        }
    }
    
    /**
     * 스냅샷 생성 결과
     */
    data class SnapshotResult(
        val file: File?,
        val isValid: Boolean,
        val durationMs: Long,
        val errorMessage: String?
    )
    
    /**
     * 스냅샷 파일 검증
     * @return 검증 결과 (유효성, duration, 오류 메시지)
     */
    private fun validateSnapshot(snapshot: File): SnapshotValidationResult {
        if (!snapshot.exists()) {
            return SnapshotValidationResult(
                isValid = false,
                durationMs = 0L,
                errorMessage = "파일이 존재하지 않음"
            )
        }
        
        if (snapshot.length() == 0L) {
            return SnapshotValidationResult(
                isValid = false,
                durationMs = 0L,
                errorMessage = "파일 크기가 0"
            )
        }
        
        val mmr = android.media.MediaMetadataRetriever()
        return try {
            mmr.setDataSource(snapshot.absolutePath)
            val durationStr = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)
            val durationMs = durationStr?.toLongOrNull() ?: 0L
            
            if (durationMs > 0) {
                val mimeType = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                SnapshotValidationResult(
                    isValid = true,
                    durationMs = durationMs,
                    errorMessage = null,
                    mimeType = mimeType
                )
            } else {
                SnapshotValidationResult(
                    isValid = false,
                    durationMs = 0L,
                    errorMessage = "Duration이 0 (재생 불가능할 수 있음)"
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "스냅샷 검증 중 예외 발생", e)
            SnapshotValidationResult(
                isValid = false,
                durationMs = 0L,
                errorMessage = "검증 실패: ${e.message}"
            )
        } finally {
            try {
                mmr.release()
            } catch (e: Exception) {
                // ignore
            }
        }
    }
    
    /**
     * 스냅샷 검증 결과
     */
    private data class SnapshotValidationResult(
        val isValid: Boolean,
        val durationMs: Long,
        val errorMessage: String?,
        val mimeType: String? = null
    )

    suspend fun rewriteMetadataIfNeeded(file: File): File = withContext(Dispatchers.IO) {
        if (!file.exists()) {
            return@withContext file
        }

        val outputFile = File(file.parentFile, "${file.nameWithoutExtension}_normalized.${file.extension.ifBlank { "m4a" }}")
        val command = "-y -i \"${file.absolutePath}\" -c copy \"${outputFile.absolutePath}\""

        val session = FFmpegKit.execute(command)
        val returnCode = session.returnCode
        if (ReturnCode.isSuccess(returnCode)) {
            Log.d(TAG, "FFmpeg 재래핑 성공: ${outputFile.absolutePath}")
            if (outputFile.exists()) {
                file.delete()
                outputFile
            } else {
                file
            }
        } else {
            Log.w(TAG, "FFmpeg 재래핑 실패: ${returnCode}\n${session.failStackTrace}")
            file
        }
    }

    suspend fun finalizeRecording(source: File?): File? {
        if (source == null) return null

        val copied = copyRecordingToPrivateStorage(source) ?: return null
        return rewriteMetadataIfNeeded(copied)
    }

    companion object {
        private const val TAG = "CallRecordingManager"
        private const val DEFAULT_RECORDING_PATH = "/storage/emulated/0/Recordings/Call"
    }

    private fun ensureRecordingDirectory(): File? {
        val directory = File(DEFAULT_RECORDING_PATH)
        if (!directory.exists()) {
            runCatching {
                if (!directory.mkdirs()) {
                    Log.w(TAG, "녹음 디렉터리 생성 실패: ${directory.absolutePath}")
                }
            }.onFailure { error ->
                Log.e(TAG, "녹음 디렉터리 생성 중 오류", error)
            }
        }
        return directory
    }

    suspend fun clearSnapshots() = withContext(Dispatchers.IO) {
        val liveDir = File(context.getExternalFilesDir(null), "call_recordings/live")
        if (liveDir.exists()) {
            liveDir.listFiles()?.forEach { it.delete() }
        }
        val workDir = File(context.cacheDir, "call_snapshot_work")
        if (workDir.exists()) {
            workDir.listFiles()?.forEach { it.delete() }
        }
    }
}
