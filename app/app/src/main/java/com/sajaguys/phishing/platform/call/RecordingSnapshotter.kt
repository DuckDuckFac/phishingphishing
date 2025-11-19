package com.sajaguys.phishing.platform.call

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.system.ErrnoException
import android.system.OsConstants
import android.util.Log
import androidx.core.content.ContextCompat
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile

/**
 * 통화 중 "열려있는" 원본 녹음 파일을 안전하게 스냅샷 복사하여,
 * 현재 시점까지의 바이트만으로 재생 가능한 완성본을 생성한다.
 * 
 * 파일 접근 전략:
 * - FileInputStream(source)로 직접 파일을 읽는 방식만 사용
 * - MediaStore URI나 ContentResolver를 사용하지 않음
 * - Android 10+ Scoped Storage에서도 FileInputStream은 권한 문제가 덜 발생
 */
object RecordingSnapshotter {

    private val sourcePathToOffset = mutableMapOf<String, Long>()

    /**
     * 열린 원본 파일로부터 현재 길이까지를 작업용 스냅샷으로 동기화한 뒤,
     * [RecordingFinalizer]를 통해 재생 가능한 완성본을 만든다.
     * @return 생성된 완성본 파일
     */
    fun snapshotAndFinalize(source: File, workDir: File, outDir: File, context: Context?): File {
        try {
            android.util.Log.i("CallAnalyzer", "========== snapshotAndFinalize 시작 ==========")
            android.util.Log.i("CallAnalyzer", "Step 2: 원본 파일 확인 - exists=${source.exists()}, isFile=${source.isFile}, path=${source.absolutePath}")
            
            require(source.isFile) { "Source is not a file: ${source.absolutePath}" }
            require(context != null) { "Context is required" }
            
            if (!workDir.exists()) {
                android.util.Log.i("CallAnalyzer", "Step 2: 작업 디렉토리 생성 중: ${workDir.absolutePath}")
                if (!workDir.mkdirs()) {
                    throw IllegalStateException("작업 디렉토리를 생성할 수 없습니다: ${workDir.absolutePath}")
                }
            }
            if (!outDir.exists()) {
                android.util.Log.i("CallAnalyzer", "Step 2: 출력 디렉토리 생성 중: ${outDir.absolutePath}")
                if (!outDir.mkdirs()) {
                    throw IllegalStateException("출력 디렉토리를 생성할 수 없습니다: ${outDir.absolutePath}")
                }
            }

            val snapshot = File(workDir, source.name + ".work.src")
            
            android.util.Log.i("CallAnalyzer", "Step 2: RecordingSnapshotter 시작")
            android.util.Log.i("CallAnalyzer", "Step 2: 원본 파일 - ${source.absolutePath}")
            
            // 기존 스냅샷이 있고 크기가 변하지 않았다면 재사용
            // 스냅샷 파일은 앱의 cache 디렉토리에 있으므로 읽기 권한 문제가 없음
            // 스냅샷 크기 변화만으로 판단 (원본 파일 크기는 확인하지 않음)
            val key = source.absolutePath
            val lastOffset = sourcePathToOffset[key] ?: 0L
            val currentSnapshotSize = if (snapshot.exists()) snapshot.length() else 0L
            
            if (snapshot.exists() && snapshot.length() > 0) {
                // 기존 스냅샷이 있고, 크기가 변하지 않았다면 재사용
                if (currentSnapshotSize == lastOffset && lastOffset > 0) {
                    android.util.Log.i("CallAnalyzer", "Step 2: 기존 스냅샷 재사용 (크기 변화 없음: ${currentSnapshotSize} bytes)")
                    // offset 업데이트는 하지 않음 (이미 최신)
                } else {
                    // 스냅샷이 있지만 크기가 다르면 (원본 파일이 커졌을 가능성) 델타 복사 시도
                    // 하지만 원본 파일을 읽을 수 없을 수 있으므로, 실패 시 기존 스냅샷 재사용
                    android.util.Log.i("CallAnalyzer", "Step 2: 스냅샷 크기 변화 감지 (${lastOffset} -> ${currentSnapshotSize} bytes), 델타 복사 시도")
                    try {
                        copyAudioDataWithContentResolver(context, source, snapshot)
                        android.util.Log.i("CallAnalyzer", "Step 2: 델타 복사 완료")
                    } catch (e: Exception) {
                        android.util.Log.w("CallAnalyzer", "Step 2: 델타 복사 실패, 기존 스냅샷 재사용 (${currentSnapshotSize} bytes)", e)
                        // 델타 복사 실패 시 기존 스냅샷 재사용
                    }
                }
            } else {
                // 기존 스냅샷이 없는 경우 새로 복사
                android.util.Log.i("CallAnalyzer", "Step 2: 기존 스냅샷 없음, 새로 복사")
                try {
                    copyAudioDataWithContentResolver(context, source, snapshot)
                    android.util.Log.i("CallAnalyzer", "Step 2: 새로 복사 완료")
                } catch (e: Exception) {
                    android.util.Log.e("CallAnalyzer", "Step 2: 새로 복사 실패", e)
                    android.util.Log.e("CallAnalyzer", "Step 2: 예외 타입: ${e.javaClass.simpleName}, 메시지: ${e.message}")
                    e.printStackTrace()
                    throw IllegalStateException("스냅샷 생성 실패: ${e.message}", e)
                }
            }
            
            // 스냅샷 파일이 제대로 생성되었는지 확인
            android.util.Log.i("CallAnalyzer", "Step 2: 스냅샷 확인 - exists=${snapshot.exists()}, isFile=${snapshot.isFile}, 크기=${snapshot.length()} bytes")
            if (!snapshot.exists() || !snapshot.isFile) {
                throw IllegalStateException("스냅샷 파일이 생성되지 않았습니다: ${snapshot.absolutePath}")
            }
            if (snapshot.length() == 0L) {
                throw IllegalStateException("스냅샷 파일이 비어있습니다: ${snapshot.absolutePath}")
            }
            
            android.util.Log.i("CallAnalyzer", "Step 2: RecordingFinalizer.finalizeToM4a 호출 시작")
            // 무조건 M4A 형식으로 변환
            val result = try {
                RecordingFinalizer.finalizeToM4a(snapshot, outDir)
            } catch (e: Exception) {
                android.util.Log.e("CallAnalyzer", "Step 2: finalizeToM4a 실패", e)
                android.util.Log.e("CallAnalyzer", "Step 2: finalizeToM4a 예외 타입: ${e.javaClass.simpleName}, 메시지: ${e.message}")
                e.printStackTrace()
                throw IllegalStateException("M4A 변환 실패: ${e.message}", e)
            }
            
            android.util.Log.i("CallAnalyzer", "Step 2: RecordingFinalizer.finalizeToM4a 완료 - ${result.absolutePath} (${result.length()} bytes)")
            android.util.Log.i("CallAnalyzer", "========== snapshotAndFinalize 완료 ==========")
            return result
        } catch (e: Exception) {
            android.util.Log.e("CallAnalyzer", "========== snapshotAndFinalize 전체 실패 ==========")
            android.util.Log.e("CallAnalyzer", "예외 타입: ${e.javaClass.simpleName}, 메시지: ${e.message}")
            e.printStackTrace()
            throw e
        }
    }

    /**
     * 지정된 기간 동안 주기적으로 스냅샷을 갱신하며 최신 완성본을 계속 갱신한다.
     */
    fun pollSnapshotAndFinalize(
        source: File,
        workDir: File,
        outDir: File,
        context: Context?,
        pollIntervalMs: Long = 2000,
        durationMs: Long = 15000
    ): File? {
        var lastOut: File? = null
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < durationMs) {
            try {
                lastOut = snapshotAndFinalize(source, workDir, outDir, context)
            } catch (_: Throwable) {
                // 무시 후 다음 라운드 재시도
            }
            try { Thread.sleep(pollIntervalMs) } catch (_: InterruptedException) { break }
        }
        return lastOut
    }

    /**
     * 오디오 데이터를 직접 읽어서 스냅샷 파일에 저장
     * FileInputStream(source)로 직접 파일을 읽는 방식만 사용
     * MediaStore URI나 ContentResolver를 사용하지 않음
     */
    private fun copyAudioDataWithContentResolver(
        context: Context,
        source: File,
        snapshot: File
    ) {
        android.util.Log.i("CallAnalyzer", "========== copyAudioDataWithContentResolver 시작 ==========")
        android.util.Log.i("CallAnalyzer", "Step 2: 원본 파일: ${source.absolutePath}")
        android.util.Log.i("CallAnalyzer", "Step 2: 스냅샷 파일: ${snapshot.absolutePath}")
        
        val key = source.absolutePath
        val lastOffset = sourcePathToOffset[key] ?: 0L
        
        // 권한 확인
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            android.Manifest.permission.READ_MEDIA_AUDIO
        } else {
            android.Manifest.permission.READ_EXTERNAL_STORAGE
        }
        val hasPermission = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        
        android.util.Log.i("CallAnalyzer", "Step 2: 권한 확인 - $permission = $hasPermission")
        
        if (!hasPermission) {
            val permName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) "READ_MEDIA_AUDIO" else "READ_EXTERNAL_STORAGE"
            val errorMsg = "파일 접근 권한이 없습니다: $permName\n" +
                    "Android 10+에서는 다른 앱이 생성한 파일에 직접 접근하려면 이 권한이 필요합니다.\n" +
                    "앱 설정에서 권한을 허용해주세요.\n" +
                    "파일: ${source.absolutePath}"
            android.util.Log.e("CallAnalyzer", "Step 2: $errorMsg")
            
            // 기존 스냅샷이 있으면 재사용
            if (snapshot.exists() && snapshot.length() > 0) {
                android.util.Log.w("CallAnalyzer", "Step 2: 권한 없지만 기존 스냅샷 재사용 (${snapshot.length()} bytes)")
                return
            }
            throw IllegalStateException(errorMsg)
        }
        
        // FileInputStream(source)로 직접 파일 읽기만 사용
        try {
            android.util.Log.i("CallAnalyzer", "Step 2: FileInputStream으로 직접 파일 접근 시도...")
            copyFileDirectly(source, snapshot, lastOffset)
            android.util.Log.i("CallAnalyzer", "========== copyAudioDataWithContentResolver 완료 ==========")
        } catch (e: Exception) {
            android.util.Log.e("CallAnalyzer", "Step 2: 직접 파일 접근 실패", e)
            // 기존 스냅샷이 있으면 재사용
            if (snapshot.exists() && snapshot.length() > 0) {
                android.util.Log.w("CallAnalyzer", "Step 2: 파일 접근 실패했지만 기존 스냅샷 재사용 (${snapshot.length()} bytes)")
                return
            }
            throw IllegalStateException("파일 복사 실패: ${e.message} (파일: ${source.absolutePath})", e)
        }
    }
    /**
     * 직접 파일 접근으로 복사
     * Android 10+ Scoped Storage: FileInputStream 사용 (RandomAccessFile보다 권한 문제가 덜 발생)
     * MediaStore URI나 ContentResolver를 사용하지 않고 FileInputStream(source)로 직접 파일 읽기
     */
    private fun copyFileDirectly(
        source: File,
        snapshot: File,
        lastOffset: Long
    ) {
        android.util.Log.i("CallAnalyzer", "========== copyFileDirectly 시작 ==========")
        android.util.Log.i("CallAnalyzer", "Step 2: 원본 파일: ${source.absolutePath}")
        android.util.Log.i("CallAnalyzer", "Step 2: 스냅샷 파일: ${snapshot.absolutePath}")
        android.util.Log.i("CallAnalyzer", "Step 2: 이전 오프셋: $lastOffset")
        
        val key = source.absolutePath
        
        // 스냅샷 파일 디렉토리 생성
            val parentDir = snapshot.parentFile
            if (parentDir != null && !parentDir.exists()) {
                parentDir.mkdirs()
            }
            
        // 원본 파일 크기 확인
        val srcLen = try {
            source.length()
        } catch (e: Exception) {
            android.util.Log.w("CallAnalyzer", "Step 2: 원본 파일 크기 확인 실패", e)
            throw IllegalStateException("원본 파일 크기를 확인할 수 없습니다: ${source.absolutePath}", e)
        }
        android.util.Log.i("CallAnalyzer", "Step 2: 원본 파일 크기: $srcLen bytes")
        
        // Android 10+ Scoped Storage: FileInputStream 사용 (RandomAccessFile보다 권한 문제가 덜 발생)
        try {
            FileInputStream(source).use { input ->
                RandomAccessFile(snapshot, "rw").channel.use { out ->
                    // 오프셋만큼 건너뛰기
                    if (lastOffset > 0) {
                        android.util.Log.i("CallAnalyzer", "Step 2: 오프셋($lastOffset)만큼 건너뛰기 중...")
                        val skipped = input.skip(lastOffset)
                        if (skipped < lastOffset) {
                            throw IllegalStateException("파일 오프셋 건너뛰기 실패: $skipped / $lastOffset bytes")
                        }
                        android.util.Log.i("CallAnalyzer", "Step 2: 오프셋 건너뛰기 완료: $skipped bytes")
                    }
                    
                    // 출력 위치를 파일 끝으로 설정
                    out.position(out.size())
                    
                    // 나머지 데이터 복사
                    val buffer = ByteArray(8192)
                    var totalRead = 0L
                    var bytesRead = 0
                    while (totalRead < srcLen - lastOffset) {
                        bytesRead = input.read(buffer)
                        if (bytesRead == -1) break
                        out.write(java.nio.ByteBuffer.wrap(buffer, 0, bytesRead))
                        totalRead += bytesRead
                    }
                    
                    android.util.Log.i("CallAnalyzer", "Step 2: 전송 완료: $totalRead bytes / 필요: ${srcLen - lastOffset} bytes")
                    if (totalRead < srcLen - lastOffset) {
                        throw IllegalStateException("파일 복사가 완료되지 않았습니다. 전송됨: $totalRead / 필요: ${srcLen - lastOffset}")
                    }
                    
                    // 오프셋 업데이트
                    val newOffset = lastOffset + totalRead
                    sourcePathToOffset[key] = newOffset
                    android.util.Log.i("CallAnalyzer", "Step 2: 새 오프셋: $newOffset bytes")
                }
            }
        } catch (e: java.io.FileNotFoundException) {
            android.util.Log.e("CallAnalyzer", "Step 2: FileInputStream 생성 실패 - FileNotFoundException", e)
            val errorMsg = if (e.message?.contains("EACCES") == true || e.message?.contains("Permission denied") == true) {
                "파일 접근 권한이 없습니다. Android 10+에서는 다른 앱이 생성한 파일에 직접 접근할 수 없을 수 있습니다. " +
                "파일: ${source.absolutePath}\n" +
                "해결 방법: READ_MEDIA_AUDIO 권한이 부여되어 있는지 확인하세요."
            } else {
                "파일을 찾을 수 없습니다: ${source.absolutePath}"
            }
            throw IllegalStateException(errorMsg, e)
        } catch (e: java.lang.SecurityException) {
            android.util.Log.e("CallAnalyzer", "Step 2: FileInputStream 생성 실패 - SecurityException", e)
            throw IllegalStateException(
                "파일 접근 권한이 없습니다. Android 10+에서는 다른 앱이 생성한 파일에 직접 접근할 수 없을 수 있습니다. " +
                "파일: ${source.absolutePath}\n" +
                "해결 방법: READ_MEDIA_AUDIO 권한이 부여되어 있는지 확인하세요.",
                e
            )
        } catch (e: Exception) {
            android.util.Log.e("CallAnalyzer", "Step 2: FileInputStream 생성 실패", e)
            // EACCES 오류인지 확인
            val cause = e.cause
            if (cause is android.system.ErrnoException && cause.errno == android.system.OsConstants.EACCES) {
                throw IllegalStateException(
                    "파일 접근 권한이 없습니다 (EACCES). Android 10+에서는 다른 앱이 생성한 파일에 직접 접근할 수 없을 수 있습니다. " +
                    "파일: ${source.absolutePath}\n" +
                    "해결 방법: READ_MEDIA_AUDIO 권한이 부여되어 있는지 확인하세요.",
                    e
                )
            }
            throw IllegalStateException("파일을 읽을 수 없습니다: ${source.absolutePath}", e)
        }
        
        android.util.Log.i("CallAnalyzer", "========== copyFileDirectly 완료 ==========")
    }
}
