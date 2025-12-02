package com.sajaguys.phishing.platform.call

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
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
 * Android 10+ Scoped Storage 대응:
 * - ContentResolver를 사용하여 오디오 데이터 직접 읽기
 * - 파일 경로 접근 대신 MediaStore URI 사용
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

            android.util.Log.i("CallAnalyzer", "Step 2: RecordingSnapshotter 시작")
            android.util.Log.i("CallAnalyzer", "Step 2: 원본 파일 - ${source.absolutePath} (${source.length()} bytes)")
            android.util.Log.i("CallAnalyzer", "Step 2: 원본 파일 형식 확인: ${source.extension}")
            
            // 원본이 M4A인 경우 FFmpeg 변환 없이 원본 파일을 직접 사용
            val result = try {
                if (source.extension.equals("m4a", ignoreCase = true)) {
                    android.util.Log.i("CallAnalyzer", "Step 2: ✅ 원본이 M4A 형식 → 스냅샷 생성 건너뛰고 원본 파일 직접 복사")
                    // M4A 원본 파일을 그대로 출력 디렉토리로 복사 (FFmpeg 변환 불필요)
                    val timestamp = System.currentTimeMillis()
                    val outputFile = File(outDir, "snapshot_${timestamp}.m4a")
                    source.copyTo(outputFile, overwrite = true)
                    android.util.Log.i("CallAnalyzer", "Step 2: ✅ 원본 M4A 파일 복사 완료: ${outputFile.absolutePath} (${outputFile.length()} bytes)")
                    outputFile
                } else {
                    // M4A가 아닌 경우에만 스냅샷 생성 및 FFmpeg 변환 수행
                    android.util.Log.i("CallAnalyzer", "Step 2: 원본이 M4A가 아님 → 스냅샷 생성 및 FFmpeg 변환 필요")
                    
                    val timestamp = System.currentTimeMillis()
                    val snapshot = File(workDir, "snapshot_${timestamp}.work.src")
                    android.util.Log.i("CallAnalyzer", "Step 2: 스냅샷 파일 - ${snapshot.absolutePath}")
                    
                    // 파일 복사 실행 - ContentResolver를 사용하여 오디오 데이터 직접 읽기
                    try {
                        android.util.Log.i("CallAnalyzer", "Step 2: copyAudioDataWithContentResolver 시작")
                        copyAudioDataWithContentResolver(context, source, snapshot)
                        android.util.Log.i("CallAnalyzer", "Step 2: copyAudioDataWithContentResolver 완료")
                    } catch (e: Exception) {
                        android.util.Log.e("CallAnalyzer", "Step 2: copyAudioDataWithContentResolver 실패", e)
                        android.util.Log.e("CallAnalyzer", "Step 2: 예외 타입: ${e.javaClass.simpleName}, 메시지: ${e.message}")
                        e.printStackTrace()
                        throw IllegalStateException("스냅샷 생성 실패: ${e.message}", e)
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
                    RecordingFinalizer.finalizeToM4a(snapshot, outDir)
                }
            } catch (e: Exception) {
                android.util.Log.e("CallAnalyzer", "Step 2: 파일 처리 실패", e)
                android.util.Log.e("CallAnalyzer", "Step 2: 예외 타입: ${e.javaClass.simpleName}, 메시지: ${e.message}")
                e.printStackTrace()
                throw IllegalStateException("파일 처리 실패: ${e.message}", e)
            }
            
            android.util.Log.i("CallAnalyzer", "Step 2: 파일 처리 완료 - ${result.absolutePath} (${result.length()} bytes)")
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
     * ContentResolver를 사용하여 오디오 데이터를 직접 읽어서 스냅샷 파일에 저장
     * Android 10+ Scoped Storage 대응
     */
    private fun copyAudioDataWithContentResolver(
        context: Context,
        source: File,
        snapshot: File
    ) {
        android.util.Log.i("CallAnalyzer", "========== copyAudioDataWithContentResolver 시작 ==========")
        android.util.Log.i("CallAnalyzer", "Step 2: 원본 파일: ${source.absolutePath}")
        android.util.Log.i("CallAnalyzer", "Step 2: 스냅샷 파일: ${snapshot.absolutePath}")
        
        val contentResolver = context.contentResolver
        val key = source.absolutePath
        val lastOffset = sourcePathToOffset[key] ?: 0L
        
        // 1. MediaStore에서 파일 URI 찾기
        android.util.Log.i("CallAnalyzer", "Step 2: MediaStore에서 파일 URI 찾기 시작...")
        val fileUri = findFileUri(contentResolver, source)
        
        // MediaStore에서 찾지 못하면 직접 파일 접근 시도
        if (fileUri == null) {
            android.util.Log.w("CallAnalyzer", "Step 2: MediaStore에서 URI를 찾을 수 없음, 직접 파일 접근 시도")
            copyFileDirectly(source, snapshot, lastOffset)
            return
        }
        
        android.util.Log.i("CallAnalyzer", "Step 2: 파일 URI 찾음: $fileUri")
        
        // 2. ContentResolver로 오디오 데이터 읽기
        android.util.Log.i("CallAnalyzer", "Step 2: ContentResolver.openInputStream 호출 중...")
        contentResolver.openInputStream(fileUri)?.use { inputStream ->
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
                        val actuallySkipped = inputStream.read(skipBuffer, 0, toSkip)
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
        } ?: throw IllegalStateException("InputStream을 열 수 없습니다: $fileUri")
        
        android.util.Log.i("CallAnalyzer", "========== copyAudioDataWithContentResolver 완료 ==========")
    }
    
    /**
     * MediaStore에서 파일 URI 찾기
     * 다양한 방법으로 녹음 파일의 URI를 찾습니다.
     */
    private fun findFileUri(contentResolver: ContentResolver, source: File): Uri? {
        android.util.Log.i("CallAnalyzer", "Step 2: MediaStore 쿼리 시작 - 파일명: ${source.name}, 경로: ${source.absolutePath}")
        
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.DATE_MODIFIED,
            MediaStore.Audio.Media.SIZE
        )
        
        // 방법 1: 파일 경로로 찾기 (정확한 경로)
        try {
            val selection = "${MediaStore.Audio.Media.DATA} = ?"
            val selectionArgs = arrayOf(source.absolutePath)
            
            val cursor = contentResolver.query(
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
        
        // 방법 2: 파일명 + 크기로 찾기 (더 정확)
        try {
            val selection = "${MediaStore.Audio.Media.DISPLAY_NAME} = ? AND ${MediaStore.Audio.Media.SIZE} = ?"
            val selectionArgs = arrayOf(source.name, source.length().toString())
            
            val cursor = contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.Audio.Media.DATE_MODIFIED} DESC"
            )
            
            cursor?.use {
                if (it.moveToFirst()) {
                    val id = it.getLong(it.getColumnIndexOrThrow(MediaStore.Audio.Media._ID))
                    val uri = Uri.withAppendedPath(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        id.toString()
                    )
                    android.util.Log.i("CallAnalyzer", "Step 2: MediaStore에서 URI 찾음 (파일명+크기로): $uri")
                    return uri
                }
            }
        } catch (e: Exception) {
            android.util.Log.w("CallAnalyzer", "Step 2: 파일명+크기로 URI 찾기 실패", e)
        }
        
        // 방법 3: 파일명으로 찾기 (최신 파일 우선)
        try {
            val selection = "${MediaStore.Audio.Media.DISPLAY_NAME} = ?"
            val selectionArgs = arrayOf(source.name)
            
            val cursor = contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.Audio.Media.DATE_MODIFIED} DESC"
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
        
        // 방법 4: 최근 수정된 오디오 파일 찾기 (파일명 부분 일치)
        try {
            // 파일명에서 확장자를 제외한 이름 추출
            val nameWithoutExt = source.nameWithoutExtension
            val selection = "${MediaStore.Audio.Media.DISPLAY_NAME} LIKE ? OR ${MediaStore.Audio.Media.DATA} LIKE ?"
            val selectionArgs = arrayOf("%$nameWithoutExt%", "%${source.absolutePath}%")
            
            val cursor = contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.Audio.Media.DATE_MODIFIED} DESC LIMIT 1"
            )
            
            cursor?.use {
                if (it.moveToFirst()) {
                    val id = it.getLong(it.getColumnIndexOrThrow(MediaStore.Audio.Media._ID))
                    val dataPath = it.getString(it.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA))
                    val uri = Uri.withAppendedPath(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        id.toString()
                    )
                    android.util.Log.i("CallAnalyzer", "Step 2: MediaStore에서 URI 찾음 (부분일치로): $uri, path=$dataPath")
                    return uri
                }
            }
        } catch (e: Exception) {
            android.util.Log.w("CallAnalyzer", "Step 2: 부분일치로 URI 찾기 실패", e)
        }
        
        android.util.Log.w("CallAnalyzer", "Step 2: MediaStore에서 URI를 찾을 수 없음")
        return null
    }
    
    /**
     * MediaStore에서 찾지 못할 때 직접 파일 접근으로 복사
     * Android 10+에서도 일부 경우에는 직접 접근이 가능할 수 있음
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
