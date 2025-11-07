package com.sajaguys.phishing.feature.callrecording.monitor

import android.os.FileObserver
import android.util.Log
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.io.File
import java.util.concurrent.TimeUnit

class CallRecordingDirectoryWatcher(
    private val directory: File,
    private val toleranceMs: Long = TimeUnit.MINUTES.toMillis(5)
) {

    fun watch(callStartTime: Long): Flow<File> = callbackFlow {
        if (!directory.exists()) {
            Log.w(TAG, "디렉터리가 존재하지 않습니다: ${directory.absolutePath}")
            close()
            return@callbackFlow
        }

        if (!directory.isDirectory) {
            Log.w(TAG, "디렉터리가 아닙니다: ${directory.absolutePath}")
            close()
            return@callbackFlow
        }

        // 이미 존재하는 최신 파일 체크 (통화 시작 직후 녹음 시작된 경우 대비)
        directory.listFiles()
            ?.filter { it.isFile && it.extension.lowercase() in SUPPORTED_EXTENSIONS }
            ?.sortedByDescending { it.lastModified() }
            ?.firstOrNull { it.lastModified() >= callStartTime - toleranceMs }
            ?.let { trySend(it).isSuccess }

        val observer = object : FileObserver(directory.absolutePath, CREATE or MOVED_TO or CLOSE_WRITE) {
            override fun onEvent(event: Int, path: String?) {
                if (path.isNullOrBlank()) return

                val target = File(directory, path)
                if (!target.isFile) return

                if (target.extension.lowercase() !in SUPPORTED_EXTENSIONS) return

                val modified = target.lastModified()
                if (modified == 0L) {
                    target.setLastModified(System.currentTimeMillis())
                }

                if (modified >= callStartTime - toleranceMs) {
                    Log.d(TAG, "녹음 파일 감지: $path")
                    trySend(target).isSuccess
                } else {
                    Log.d(TAG, "시간 조건에 맞지 않아 무시: $path")
                }
            }
        }

        observer.startWatching()
        Log.d(TAG, "CallRecordingDirectoryWatcher 시작: ${directory.absolutePath}")

        awaitClose {
            observer.stopWatching()
            Log.d(TAG, "CallRecordingDirectoryWatcher 종료")
        }
    }

    companion object {
        private const val TAG = "CallRecordingWatcher"
        private val SUPPORTED_EXTENSIONS = setOf("m4a", "aac", "amr", "wav", "mp3")
    }
}
