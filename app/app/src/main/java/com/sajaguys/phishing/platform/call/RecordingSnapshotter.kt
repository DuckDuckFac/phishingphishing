package com.sajaguys.phishing.platform.call

import java.io.File
import java.io.FileInputStream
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

    /**
     * 열린 원본 파일로부터 현재 길이까지를 작업용 스냅샷으로 동기화한 뒤,
     * [RecordingFinalizer]를 통해 재생 가능한 완성본을 만든다.
     * @return 생성된 완성본 파일
     */
    fun snapshotAndFinalize(source: File, workDir: File, outDir: File): File {
        require(source.isFile) { "Source is not a file: ${source.absolutePath}" }
        if (!workDir.exists()) workDir.mkdirs()
        if (!outDir.exists()) outDir.mkdirs()

        val snapshot = File(workDir, source.name + ".work.src")
        safeDeltaCopy(source, snapshot)
        return RecordingFinalizer.finalizeToPlayable(snapshot, outDir)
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
        pollIntervalMs: Long = 2000,
        durationMs: Long = 15000
    ): File? {
        var lastOut: File? = null
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < durationMs) {
            try {
                lastOut = snapshotAndFinalize(source, workDir, outDir)
            } catch (_: Throwable) {
                // 무시 후 다음 라운드 재시도
            }
            try { Thread.sleep(pollIntervalMs) } catch (_: InterruptedException) { break }
        }
        return lastOut
    }

    /**
     * 같은 소스에 대해 누적 델타만 복사하여 스냅샷을 갱신한다.
     * 실패 시(잠금 등) 조용히 무시하여 호출측 재시도에 맡긴다.
     */
    private fun safeDeltaCopy(source: File, snapshot: File) {
        val key = source.absolutePath
        val last = sourcePathToOffset[key] ?: 0L
        val srcLen = source.length()
        if (srcLen <= last) return

        val tmp = File(snapshot.parentFile, snapshot.name + ".tmp")
        snapshot.parentFile?.mkdirs()

        try {
            // 기존 스냅샷이 있다면 먼저 복사
            if (snapshot.exists()) {
                FileInputStream(snapshot).channel.use { existing ->
                    RandomAccessFile(tmp, "rw").channel.use { out ->
                        transferAll(existing, out)
                    }
                }
            } else {
                RandomAccessFile(tmp, "rw").use { /* touch file */ }
            }

            // 소스에서 델타만 이어붙임
            RandomAccessFile(source, "r").channel.use { inCh ->
                RandomAccessFile(tmp, "rw").channel.use { out ->
                    out.position(out.size())
                    inCh.transferTo(last, srcLen - last, out)
                }
            }

            if (snapshot.exists()) snapshot.delete()
            tmp.renameTo(snapshot)
            sourcePathToOffset[key] = srcLen
        } catch (_: Throwable) {
            // 읽기 중(잠금) 예외는 상위에서 재시도하도록 무시
            if (tmp.exists()) tmp.delete()
        }
    }

    private fun transferAll(from: FileChannel, to: FileChannel) {
        var pos = 0L
        val size = from.size()
        while (pos < size) {
            pos += from.transferTo(pos, size - pos, to)
        }
    }
}


