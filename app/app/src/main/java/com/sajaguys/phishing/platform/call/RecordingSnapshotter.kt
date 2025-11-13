package com.sajaguys.phishing.platform.call

import android.util.Log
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
    fun snapshotAndFinalize(
        source: File,
        workDir: File,
        outDir: File,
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

        val baseName = "${source.nameWithoutExtension}_${System.currentTimeMillis()}_${System.nanoTime()}_snapshot"
        val snapshot = File(workDir, "$baseName.src")

        Log.i("REC-TEST", "[snapshotAndFinalize] 시작")
        Log.i("REC-TEST", "[snapshotAndFinalize] 원본: ${source.absolutePath}")
        Log.i("REC-TEST", "[snapshotAndFinalize] 스냅샷: ${snapshot.absolutePath}")
        Log.i("REC-TEST", "[snapshotAndFinalize] 작업 디렉토리: ${workDir.absolutePath}")

        // 파일 복사 실행
        try {
            safeDeltaCopy(source, snapshot)
            Log.i("REC-TEST", "[snapshotAndFinalize] safeDeltaCopy 완료")
        } catch (e: Exception) {
            Log.e("REC-TEST", "[snapshotAndFinalize] safeDeltaCopy 실패", e)
            throw IllegalStateException("스냅샷 생성 실패: ${e.message}", e)
        }

        // 스냅샷 파일이 제대로 생성되었는지 확인
        Log.i("REC-TEST", "[snapshotAndFinalize] 스냅샷 확인: exists=${snapshot.exists()}, isFile=${snapshot.isFile}, length=${snapshot.length()}")
        if (!snapshot.exists() || !snapshot.isFile) {
            throw IllegalStateException("스냅샷 파일이 생성되지 않았습니다: ${snapshot.absolutePath}")
        }
        if (snapshot.length() == 0L) {
            throw IllegalStateException("스냅샷 파일이 비어있습니다: ${snapshot.absolutePath}")
        }

        Log.i("REC-TEST", "[snapshotAndFinalize] finalize 호출 전")
        val finalized = if (metadata.isEmpty()) {
            RecordingFinalizer.finalizeToPlayable(snapshot, outDir)
        } else {
            RecordingFinalizer.finalizeWithMetadata(snapshot, outDir, metadata)
        }
        Log.i("REC-TEST", "[snapshotAndFinalize] 완료 파일: ${finalized.absolutePath}, length=${finalized.length()}")
        return finalized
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
        durationMs: Long = 15000,
        metadata: Map<String, String> = emptyMap()
    ): File? {
        var lastOut: File? = null
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < durationMs) {
            try {
                lastOut = snapshotAndFinalize(source, workDir, outDir, metadata)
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
        val last = sourcePathToOffset[key] ?: 0L

        Log.i("REC-TEST", "[safeDeltaCopy] 시작")
        Log.i("REC-TEST", "[safeDeltaCopy] 원본 경로: ${source.absolutePath}")
        Log.i("REC-TEST", "[safeDeltaCopy] 스냅샷 경로: ${snapshot.absolutePath}")
        Log.i("REC-TEST", "[safeDeltaCopy] 이전 오프셋: $last")

        // 원본 파일 접근 가능 여부 확인
        Log.i("REC-TEST", "[safeDeltaCopy] 원본 존재 확인: ${source.exists()}")
        if (!source.exists()) {
            throw IllegalStateException("원본 파일이 존재하지 않습니다: ${source.absolutePath}")
        }

        Log.i("REC-TEST", "[safeDeltaCopy] 원본 읽기 가능 확인: ${source.canRead()}")
        if (!source.canRead()) {
            throw IllegalStateException("원본 파일을 읽을 수 없습니다 (권한 문제): ${source.absolutePath}")
        }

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
                RandomAccessFile(source, "r").channel.use { inCh ->
                    RandomAccessFile(tmp, "rw").channel.use { out ->
                        out.position(out.size())
                        val transferred = inCh.transferTo(last, srcLen - last, out)
                        Log.i("REC-TEST", "[safeDeltaCopy] 전송 완료: $transferred bytes / 필요: ${srcLen - last} bytes")
                        if (transferred < srcLen - last) {
                            throw IllegalStateException("파일 복사가 완료되지 않았습니다. 전송됨: $transferred / 필요: ${srcLen - last}")
                        }
                    }
                }
                Log.i("REC-TEST", "[safeDeltaCopy] 데이터 읽기 완료")
            } catch (e: java.io.FileNotFoundException) {
                throw IllegalStateException("원본 파일을 열 수 없습니다 (권한 문제일 수 있음): ${source.absolutePath}", e)
            } catch (e: java.nio.file.AccessDeniedException) {
                throw IllegalStateException("원본 파일 접근이 거부되었습니다 (권한 문제): ${source.absolutePath}", e)
            } catch (e: java.lang.SecurityException) {
                throw IllegalStateException("원본 파일 접근 보안 예외: ${source.absolutePath}", e)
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

    private fun transferAll(from: FileChannel, to: FileChannel) {
        var pos = 0L
        val size = from.size()
        while (pos < size) {
            pos += from.transferTo(pos, size - pos, to)
        }
    }

}


