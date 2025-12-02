package com.sajaguys.phishing.platform.call

import android.os.FileObserver
import android.util.Log
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.io.File
import java.io.RandomAccessFile

/**
 * 녹음 파일 모니터링
 * FileObserver를 사용하여 파일이 수정될 때마다 새로운 데이터를 읽어옴
 */
class RecordingFileMonitor(
    private val recordingFile: File
) {
    private var fileObserver: FileObserver? = null
    private var lastReadPosition: Long = 0L
    
    /**
     * 파일 변경 감지 Flow
     * 파일이 수정될 때마다 새로 추가된 바이트 데이터를 방출
     */
    fun observeFileChanges(): Flow<ByteArray> = callbackFlow {
        Log.d(TAG, "파일 모니터링 시작: ${recordingFile.absolutePath}")
        
        // 초기 읽기 위치 설정
        lastReadPosition = 0L
        
        // FileObserver 생성
        fileObserver = object : FileObserver(
            recordingFile.parentFile,
            MODIFY or CLOSE_WRITE
        ) {
            override fun onEvent(event: Int, path: String?) {
                if (path != recordingFile.name) return
                
                when (event and ALL_EVENTS) {
                    MODIFY -> {
                        Log.d(TAG, "파일 수정 감지: $path")
                        readNewData()?.let { data ->
                            trySend(data)
                        }
                    }
                    CLOSE_WRITE -> {
                        Log.d(TAG, "파일 쓰기 완료: $path")
                        // 마지막 데이터 읽기
                        readNewData()?.let { data ->
                            trySend(data)
                        }
                    }
                }
            }
        }
        
        fileObserver?.startWatching()
        Log.d(TAG, "FileObserver 시작됨")
        
        awaitClose {
            Log.d(TAG, "파일 모니터링 종료")
            fileObserver?.stopWatching()
            fileObserver = null
        }
    }
    
    /**
     * 파일에서 새로 추가된 데이터 읽기
     */
    private fun readNewData(): ByteArray? {
        return try {
            if (!recordingFile.exists()) {
                Log.w(TAG, "파일이 존재하지 않음: ${recordingFile.absolutePath}")
                return null
            }
            
            val currentSize = recordingFile.length()
            
            // 새로운 데이터가 없으면 null 반환
            if (currentSize <= lastReadPosition) {
                return null
            }
            
            RandomAccessFile(recordingFile, "r").use { raf ->
                // 마지막 읽은 위치로 이동
                raf.seek(lastReadPosition)
                
                // 새로 추가된 데이터 크기
                val newDataSize = (currentSize - lastReadPosition).toInt()
                
                // 데이터 읽기
                val buffer = ByteArray(newDataSize)
                val bytesRead = raf.read(buffer)
                
                if (bytesRead > 0) {
                    lastReadPosition = currentSize
                    Log.d(TAG, "새 데이터 읽음: $bytesRead bytes (전체: $currentSize bytes)")
                    buffer.copyOf(bytesRead)
                } else {
                    null
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "파일 읽기 실패", e)
            null
        }
    }
    
    /**
     * 현재까지 읽은 총 크기
     */
    fun getReadPosition(): Long = lastReadPosition
    
    /**
     * 읽기 위치 리셋
     */
    fun reset() {
        lastReadPosition = 0L
    }
    
    companion object {
        private const val TAG = "RecordingFileMonitor"
    }
}












