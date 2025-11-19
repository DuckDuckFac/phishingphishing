package com.sajaguys.phishing.platform.call

import android.content.ContentResolver
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.channels.FileChannel

/**
 * 통화 중 "열려있는" 원본 녹음 파일을 안전하게 스냅샷 복사하여,
 * 현재 시점까지의 바이트만으로 재생 가능한 완성본을 생성한다.
 * 
 * 파일 접근 전략 (우리 프로젝트 방식):
 * 1. 직접 파일 접근 우선 시도 (FileInputStream)
 *    - 녹음 앱이 파일을 생성한 직후에는 MediaStore에 등록되지 않을 수 있음
 *    - 직접 접근이 가능한 경우가 많으므로 우선 시도
 * 2. 직접 접근 실패 시 MediaStore URI 사용 (ContentResolver)
 *    - 권한 거부(EACCES) 등으로 직접 접근이 불가능한 경우 폴백
 * 3. 모든 방법 실패 시 기존 스냅샷 재사용
 *    - 예외를 잡아 처리하고, 스냅샷이 있으면 재사용하여 안정성 향상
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
            require(context != null) { "Context is required for ContentResolver access" }
            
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
     * 우리 프로젝트 방식: 직접 파일 접근을 우선 시도하고, 실패 시 MediaStore 사용
     * - 녹음 앱이 파일을 생성한 직후에는 MediaStore에 등록되지 않을 수 있음
     * - 직접 접근이 가능한 경우가 많으므로 우선 시도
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
        
        // 1. 직접 파일 접근을 우선 시도 (우리 프로젝트 방식)
        // 녹음 앱이 파일을 생성한 직후에는 MediaStore에 등록되지 않을 수 있으므로
        // 직접 접근이 더 안정적으로 동작할 수 있음
        try {
            android.util.Log.i("CallAnalyzer", "Step 2: 직접 파일 접근 시도 (우선)...")
            copyFileDirectly(source, snapshot, lastOffset)
            android.util.Log.i("CallAnalyzer", "========== copyAudioDataWithContentResolver 완료 (직접 접근 성공) ==========")
            return
        } catch (e: java.io.FileNotFoundException) {
            android.util.Log.w("CallAnalyzer", "Step 2: 직접 파일 접근 실패 - FileNotFoundException, MediaStore 시도", e)
            // 직접 접근 실패 시 MediaStore로 폴백
        } catch (e: java.lang.SecurityException) {
            android.util.Log.w("CallAnalyzer", "Step 2: 직접 파일 접근 실패 - SecurityException (권한 거부), MediaStore 시도", e)
            // 권한 거부 시 MediaStore로 폴백
        } catch (e: Exception) {
            // copyFileDirectly에서 래핑된 예외도 처리
            // 원본 예외(cause)를 확인하여 권한 오류인지 판단
            val isPermissionError = when {
                // 원본 예외가 FileNotFoundException이거나 SecurityException인 경우
                e.cause is java.io.FileNotFoundException -> true
                e.cause is java.lang.SecurityException -> true
                // 메시지에 권한 관련 키워드가 포함된 경우
                e.message?.contains("Permission denied", ignoreCase = true) == true -> true
                e.message?.contains("EACCES", ignoreCase = true) == true -> true
                e.message?.contains("권한", ignoreCase = true) == true -> true
                // 원본 예외의 메시지 확인
                e.cause?.message?.contains("Permission denied", ignoreCase = true) == true -> true
                e.cause?.message?.contains("EACCES", ignoreCase = true) == true -> true
                else -> false
            }
            
            if (isPermissionError) {
                android.util.Log.w("CallAnalyzer", "Step 2: 직접 파일 접근 실패 - 권한 오류 (원본: ${e.cause?.javaClass?.simpleName}), MediaStore 시도", e)
                // 권한 오류 시 MediaStore로 폴백
            } else {
                // 기타 예외는 기존 스냅샷이 있으면 재사용, 없으면 예외 전파
                android.util.Log.e("CallAnalyzer", "Step 2: 직접 파일 접근 실패 - 기타 예외", e)
                if (snapshot.exists() && snapshot.length() > 0) {
                    android.util.Log.w("CallAnalyzer", "Step 2: 기존 스냅샷 재사용 (${snapshot.length()} bytes)")
                    return
                }
                throw IllegalStateException("파일 복사 실패: ${e.message} (파일: ${source.absolutePath})", e)
            }
        }
        
        // 2. 직접 접근 실패 시 MediaStore를 통한 접근 시도
        android.util.Log.i("CallAnalyzer", "Step 2: MediaStore를 통한 접근 시도...")
        val contentResolver = context.contentResolver
        
        // MediaStore에 파일이 등록되지 않았을 수 있으므로 강제로 등록 시도
        android.util.Log.i("CallAnalyzer", "Step 2: MediaStore에 파일 등록 시도...")
        val mediaId = scanFileToMediaStore(context, source)
        
        // MediaStore 등록 후 직접 파일 접근 재시도 (가장 간단하고 효과적)
        // MediaStore 등록 후에는 직접 접근이 가능할 수 있음
        android.util.Log.i("CallAnalyzer", "Step 2: MediaStore 등록 후 직접 파일 접근 재시도...")
        try {
            copyFileDirectly(source, snapshot, lastOffset)
            android.util.Log.i("CallAnalyzer", "========== copyAudioDataWithContentResolver 완료 (MediaStore 등록 후 직접 접근 성공) ==========")
            return
        } catch (e: Exception) {
            android.util.Log.w("CallAnalyzer", "Step 2: MediaStore 등록 후 직접 파일 접근도 실패, MediaStore URI 시도", e)
        }
        
        // 직접 접근 실패 시 MediaStore URI 사용 (최후의 수단)
        var fileUri: Uri? = null
        
        // 방법 1: MediaScannerConnection에서 받은 ID로 URI 구성
        if (mediaId != null) {
            try {
                // external_primary를 사용 (로그에서 확인한 URI 형식)
                // content://media/external_primary/audio/media/{id}
                fileUri = Uri.parse("content://media/external_primary/audio/media/${mediaId}")
                android.util.Log.i("CallAnalyzer", "Step 2: ID로 URI 구성 (external_primary): $fileUri")
                
                // URI가 유효한지 확인 (openInputStream 시도)
                try {
                    contentResolver.openInputStream(fileUri)?.use {
                        android.util.Log.i("CallAnalyzer", "Step 2: ID로 구성한 URI 유효함")
                    } ?: run {
                        android.util.Log.w("CallAnalyzer", "Step 2: ID로 구성한 URI에서 InputStream을 열 수 없음, 파일명으로 재시도")
                        fileUri = null
                    }
                } catch (e: Exception) {
                    android.util.Log.w("CallAnalyzer", "Step 2: ID로 구성한 URI 접근 실패, 파일명으로 재시도", e)
                    fileUri = null
                }
            } catch (e: Exception) {
                android.util.Log.w("CallAnalyzer", "Step 2: ID로 URI 구성 실패", e)
                fileUri = null
            }
        }
        
        // 방법 2: 파일 경로/이름으로 쿼리 (재시도 포함)
        if (fileUri == null) {
            fileUri = findFileUri(contentResolver, source)
            var retryCount = 0
            val maxRetries = 3
            val retryDelayMs = 500L
            
            while (fileUri == null && retryCount < maxRetries) {
                android.util.Log.w("CallAnalyzer", "Step 2: MediaStore에서 URI를 찾을 수 없음 (재시도 ${retryCount + 1}/$maxRetries)")
                Thread.sleep(retryDelayMs)
                fileUri = findFileUri(contentResolver, source)
                retryCount++
            }
        }
        
        if (fileUri == null) {
            android.util.Log.w("CallAnalyzer", "Step 2: MediaStore에서 URI를 찾을 수 없음 (모든 재시도 실패)")
            // MediaStore에서도 찾지 못한 경우, 기존 스냅샷이 있으면 재사용
            if (snapshot.exists() && snapshot.length() > 0) {
                android.util.Log.w("CallAnalyzer", "Step 2: 기존 스냅샷 재사용 (${snapshot.length()} bytes)")
                return
            }
            throw IllegalStateException("파일을 찾을 수 없습니다 (MediaStore 등록되지 않음): ${source.absolutePath}")
        }
        
        android.util.Log.i("CallAnalyzer", "Step 2: 파일 URI 찾음: $fileUri")
        
        // 3. ContentResolver로 오디오 데이터 읽기
        // SecurityException 발생 시 다시 직접 파일 접근 시도 (MediaStore 등록 후 권한이 생길 수 있음)
        try {
            android.util.Log.i("CallAnalyzer", "Step 2: ContentResolver.openInputStream 호출 중...")
            val inputStream = contentResolver.openInputStream(fileUri)
            
            if (inputStream == null) {
                android.util.Log.w("CallAnalyzer", "Step 2: InputStream이 null, 직접 파일 접근 재시도...")
                // MediaStore 등록 후에는 직접 접근이 가능할 수 있으므로 재시도
                try {
                    copyFileDirectly(source, snapshot, lastOffset)
                    android.util.Log.i("CallAnalyzer", "========== copyAudioDataWithContentResolver 완료 (직접 접근 재시도 성공) ==========")
                    return
                } catch (e2: Exception) {
                    android.util.Log.e("CallAnalyzer", "Step 2: 직접 파일 접근 재시도도 실패", e2)
                    // 기존 스냅샷이 있으면 재사용
                    if (snapshot.exists() && snapshot.length() > 0) {
                        android.util.Log.w("CallAnalyzer", "Step 2: 모든 방법 실패했지만 기존 스냅샷 재사용 (${snapshot.length()} bytes)")
                        return
                    }
                    throw IllegalStateException("InputStream을 열 수 없습니다: $fileUri")
                }
            }
            
            inputStream.use { stream ->
                android.util.Log.i("CallAnalyzer", "Step 2: InputStream 획득 성공")
                
                // 스냅샷 파일에 데이터 쓰기
                val parentDir = snapshot.parentFile
                if (parentDir != null && !parentDir.exists()) {
                    parentDir.mkdirs()
                }
                
                // 기존 스냅샷이 있으면 이어서 쓰기, 없으면 새로 생성
                val outputStream = if (snapshot.exists() && lastOffset > 0) {
                    android.util.Log.i("CallAnalyzer", "Step 2: 기존 스냅샷에 이어서 쓰기 (offset: $lastOffset)")
                    FileOutputStream(snapshot, true) // append mode
                } else {
                    android.util.Log.i("CallAnalyzer", "Step 2: 새 스냅샷 파일 생성")
                    FileOutputStream(snapshot, false) // overwrite mode
                }
                
                outputStream.use { out ->
                    // offset만큼 스킵 (델타 복사)
                    if (lastOffset > 0) {
                        android.util.Log.i("CallAnalyzer", "Step 2: offset($lastOffset)만큼 스킵 중...")
                        var skipped = 0L
                        val skipBuffer = ByteArray(8192)
                        while (skipped < lastOffset) {
                            val toSkip = minOf(skipBuffer.size.toLong(), lastOffset - skipped).toInt()
                            val actuallySkipped = stream.read(skipBuffer, 0, toSkip)
                            if (actuallySkipped <= 0) {
                                throw IllegalStateException("offset 스킵 실패: $skipped / $lastOffset")
                            }
                            skipped += actuallySkipped
                        }
                        android.util.Log.i("CallAnalyzer", "Step 2: offset 스킵 완료: $skipped bytes")
                    }
                    
                    // 나머지 데이터 읽어서 쓰기
                    android.util.Log.i("CallAnalyzer", "Step 2: 오디오 데이터 복사 시작...")
                    val buffer = ByteArray(8192) // 8KB 버퍼
                    var totalRead = 0L
                    var bytesRead: Int
                    
                    while (stream.read(buffer).also { bytesRead = it } != -1) {
                        out.write(buffer, 0, bytesRead)
                        totalRead += bytesRead
                    }
                    
                    android.util.Log.i("CallAnalyzer", "Step 2: 오디오 데이터 복사 완료 - $totalRead bytes")
                    
                    // 오프셋 업데이트
                    val newOffset = lastOffset + totalRead
                    sourcePathToOffset[key] = newOffset
                    android.util.Log.i("CallAnalyzer", "Step 2: 새 오프셋: $newOffset bytes")
                }
            }
            
            android.util.Log.i("CallAnalyzer", "========== copyAudioDataWithContentResolver 완료 (MediaStore 사용) ==========")
        } catch (e: java.lang.SecurityException) {
            android.util.Log.w("CallAnalyzer", "Step 2: MediaStore URI 접근 권한 없음 - SecurityException, 다시 직접 파일 접근 시도", e)
            // MediaStore 등록 후에는 직접 접근이 가능할 수 있으므로 재시도
            try {
                android.util.Log.i("CallAnalyzer", "Step 2: MediaStore 등록 후 직접 파일 접근 재시도...")
                copyFileDirectly(source, snapshot, lastOffset)
                android.util.Log.i("CallAnalyzer", "========== copyAudioDataWithContentResolver 완료 (직접 접근 재시도 성공) ==========")
                return
            } catch (e2: Exception) {
                android.util.Log.e("CallAnalyzer", "Step 2: 직접 파일 접근 재시도도 실패", e2)
                // 기존 스냅샷이 있으면 재사용
                if (snapshot.exists() && snapshot.length() > 0) {
                    android.util.Log.w("CallAnalyzer", "Step 2: 모든 방법 실패했지만 기존 스냅샷 재사용 (${snapshot.length()} bytes)")
                    return
                }
                throw IllegalStateException("파일을 읽을 수 없습니다 (MediaStore URI 권한 없음): $fileUri", e)
            }
        } catch (e: Exception) {
            android.util.Log.e("CallAnalyzer", "Step 2: ContentResolver.openInputStream 실패", e)
            // 기존 스냅샷이 있으면 재사용
            if (snapshot.exists() && snapshot.length() > 0) {
                android.util.Log.w("CallAnalyzer", "Step 2: InputStream을 열 수 없지만 기존 스냅샷 재사용 (${snapshot.length()} bytes)")
                return
            }
            throw IllegalStateException("InputStream을 열 수 없습니다: $fileUri", e)
        }
    }
    
    /**
     * MediaStore에 파일을 강제로 등록
     * 녹음 앱이 파일을 생성한 직후에는 MediaStore에 등록되지 않을 수 있으므로
     * MediaScannerConnection을 사용하여 강제로 등록 시도
     * @return MediaStore URI의 ID (등록 성공 시), null (등록 실패 시)
     * 주의: MediaScannerConnection에서 받은 URI는 권한이 없을 수 있으므로
     * ID만 추출해서 ContentResolver로 직접 쿼리하여 권한이 있는 URI를 얻어야 함
     */
    private fun scanFileToMediaStore(context: Context, source: File): Long? {
        try {
            android.util.Log.i("CallAnalyzer", "Step 2: MediaScannerConnection.scanFile 호출 - ${source.absolutePath}")
            
            // MediaScannerConnection을 사용하여 파일을 MediaStore에 등록
            var scanCompleted = false
            var mediaId: Long? = null
            val callback = MediaScannerConnection.OnScanCompletedListener { path, uri ->
                scanCompleted = true
                if (uri != null) {
                    // URI에서 ID 추출: content://media/external_primary/audio/media/1000000278
                    try {
                        val segments = uri.pathSegments
                        if (segments.size >= 2 && segments[segments.size - 2] == "media") {
                            mediaId = segments.lastOrNull()?.toLongOrNull()
                            android.util.Log.i("CallAnalyzer", "Step 2: MediaStore 등록 완료 - URI: $uri, ID: $mediaId")
                        } else {
                            android.util.Log.w("CallAnalyzer", "Step 2: MediaStore 등록 완료했지만 URI 형식이 예상과 다름: $uri")
                        }
                    } catch (e: Exception) {
                        android.util.Log.w("CallAnalyzer", "Step 2: URI에서 ID 추출 실패", e)
                    }
                } else {
                    android.util.Log.w("CallAnalyzer", "Step 2: MediaStore 등록 완료했지만 URI를 받지 못함")
                }
            }
            
            // 정적 메서드 사용 (더 간단하고 안전함)
            MediaScannerConnection.scanFile(context, arrayOf(source.absolutePath), arrayOf("audio/m4a"), callback)
            android.util.Log.i("CallAnalyzer", "Step 2: MediaScannerConnection.scanFile 호출 완료")
            
            // 스캔 완료 대기 (최대 2초)
            var waitCount = 0
            while (!scanCompleted && waitCount < 20) {
                Thread.sleep(100)
                waitCount++
            }
            
            return mediaId
        } catch (e: Exception) {
            android.util.Log.w("CallAnalyzer", "Step 2: MediaStore 등록 시도 중 예외 발생", e)
            // 예외가 발생해도 계속 진행 (MediaStore 쿼리는 시도)
            return null
        }
    }
    
    /**
     * MediaStore에서 파일 URI 찾기
     */
    private fun findFileUri(contentResolver: ContentResolver, source: File): Uri? {
        android.util.Log.i("CallAnalyzer", "Step 2: MediaStore 쿼리 시작 - 파일명: ${source.name}, 경로: ${source.absolutePath}")
        
        // 방법 1: 파일 경로로 찾기 (Android 10+에서는 DATA 컬럼 접근이 제한될 수 있음)
        // Android 10 (API 29) 이상에서는 DATA 컬럼 접근이 제한되므로 선택적으로 시도
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            try {
                val projection = arrayOf(
                    MediaStore.Audio.Media._ID,
                    MediaStore.Audio.Media.DATA,
                    MediaStore.Audio.Media.DISPLAY_NAME,
                    MediaStore.Audio.Media.DATE_MODIFIED
                )
                
                // 경로로 찾기 시도
                var selection = "${MediaStore.Audio.Media.DATA} = ?"
                var selectionArgs = arrayOf(source.absolutePath)
                
                var cursor = contentResolver.query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    selection,
                    selectionArgs,
                    null
                )
                
                cursor?.use {
                    if (it.moveToFirst()) {
                        val id = it.getLong(it.getColumnIndexOrThrow(MediaStore.Audio.Media._ID))
                        val uri = Uri.withAppendedPath(
                            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                            id.toString()
                        )
                        android.util.Log.i("CallAnalyzer", "Step 2: MediaStore에서 URI 찾음 (경로로): $uri")
                        return uri
                    }
                }
            } catch (e: Exception) {
                android.util.Log.w("CallAnalyzer", "Step 2: 경로로 URI 찾기 실패", e)
            }
        } else {
            android.util.Log.d("CallAnalyzer", "Step 2: Android 10+에서는 DATA 컬럼 접근 제한, 파일명으로만 찾기")
        }
        
        // 방법 2: 파일명으로 찾기 (최신 파일 우선)
        try {
            val projection = arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.DISPLAY_NAME,
                MediaStore.Audio.Media.DATE_MODIFIED
            )
            val selection = "${MediaStore.Audio.Media.DISPLAY_NAME} = ?"
            val selectionArgs = arrayOf(source.name)
            
            val cursor = contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.Audio.Media.DATE_MODIFIED} DESC" // 최신 파일 우선
            )
            
            cursor?.use {
                if (it.moveToFirst()) {
                    val id = it.getLong(it.getColumnIndexOrThrow(MediaStore.Audio.Media._ID))
                    val uri = Uri.withAppendedPath(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        id.toString()
                    )
                    android.util.Log.i("CallAnalyzer", "Step 2: MediaStore에서 URI 찾음 (파일명으로): $uri")
                    return uri
                }
            }
        } catch (e: Exception) {
            android.util.Log.w("CallAnalyzer", "Step 2: 파일명으로 URI 찾기 실패", e)
        }
        
        android.util.Log.w("CallAnalyzer", "Step 2: MediaStore에서 URI를 찾을 수 없음")
        return null
    }
    
    /**
     * 직접 파일 접근으로 복사 (우리 프로젝트 방식)
     * FileInputStream을 사용하여 직접 접근 시도
     * Android 10+에서도 일부 경우에는 직접 접근이 가능할 수 있음
     * 권한 오류 발생 시 상위 함수에서 MediaStore로 폴백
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
        
        try {
            // 스냅샷 파일에 데이터 쓰기
            val parentDir = snapshot.parentFile
            if (parentDir != null && !parentDir.exists()) {
                parentDir.mkdirs()
            }
            
            // 기존 스냅샷이 있으면 이어서 쓰기, 없으면 새로 생성
            val outputStream = if (snapshot.exists() && lastOffset > 0) {
                android.util.Log.i("CallAnalyzer", "Step 2: 기존 스냅샷에 이어서 쓰기 (offset: $lastOffset)")
                FileOutputStream(snapshot, true) // append mode
            } else {
                android.util.Log.i("CallAnalyzer", "Step 2: 새 스냅샷 파일 생성")
                FileOutputStream(snapshot, false) // overwrite mode
            }
            
            outputStream.use { out ->
                // 직접 파일 읽기 시도
                android.util.Log.i("CallAnalyzer", "Step 2: 직접 파일 읽기 시도...")
                FileInputStream(source).use { inputStream ->
                    // offset만큼 스킵 (델타 복사)
                    if (lastOffset > 0) {
                        android.util.Log.i("CallAnalyzer", "Step 2: offset($lastOffset)만큼 스킵 중...")
                        var skipped = inputStream.skip(lastOffset)
                        if (skipped < lastOffset) {
                            // skip이 요청한 만큼 스킵하지 못한 경우 추가 스킵
                            val remaining = lastOffset - skipped
                            val skipBuffer = ByteArray(8192)
                            var remainingSkipped = 0L
                            while (remainingSkipped < remaining) {
                                val toSkip = minOf(skipBuffer.size.toLong(), remaining - remainingSkipped).toInt()
                                val actuallySkipped = inputStream.read(skipBuffer, 0, toSkip)
                                if (actuallySkipped <= 0) {
                                    throw IllegalStateException("offset 스킵 실패: ${skipped + remainingSkipped} / $lastOffset")
                                }
                                remainingSkipped += actuallySkipped
                            }
                            skipped += remainingSkipped
                        }
                        android.util.Log.i("CallAnalyzer", "Step 2: offset 스킵 완료: $skipped bytes")
                    }
                    
                    // 나머지 데이터 읽어서 쓰기
                    android.util.Log.i("CallAnalyzer", "Step 2: 오디오 데이터 복사 시작...")
                    val buffer = ByteArray(8192) // 8KB 버퍼
                    var totalRead = 0L
                    var bytesRead: Int
                    
                    while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                        out.write(buffer, 0, bytesRead)
                        totalRead += bytesRead
                    }
                    
                    android.util.Log.i("CallAnalyzer", "Step 2: 오디오 데이터 복사 완료 - $totalRead bytes")
                    
                    // 오프셋 업데이트
                    val newOffset = lastOffset + totalRead
                    sourcePathToOffset[key] = newOffset
                    android.util.Log.i("CallAnalyzer", "Step 2: 새 오프셋: $newOffset bytes")
                }
            }
        } catch (e: java.io.FileNotFoundException) {
            android.util.Log.e("CallAnalyzer", "Step 2: 직접 파일 접근 실패 - FileNotFoundException", e)
            throw IllegalStateException("파일을 열 수 없습니다 (권한 문제일 수 있음): ${source.absolutePath}", e)
        } catch (e: java.lang.SecurityException) {
            android.util.Log.e("CallAnalyzer", "Step 2: 직접 파일 접근 실패 - SecurityException", e)
            throw IllegalStateException("파일 접근 권한이 없습니다: ${source.absolutePath}", e)
        } catch (e: Exception) {
            android.util.Log.e("CallAnalyzer", "Step 2: 직접 파일 접근 실패", e)
            throw IllegalStateException("파일 복사 실패: ${e.message} (파일: ${source.absolutePath})", e)
        }
        
        android.util.Log.i("CallAnalyzer", "========== copyFileDirectly 완료 ==========")
    }
}
