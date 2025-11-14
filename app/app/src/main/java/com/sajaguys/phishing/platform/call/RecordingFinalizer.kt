package com.sajaguys.phishing.platform.call

import android.util.Log
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegSession
import com.arthenica.ffmpegkit.ReturnCode
import java.io.File
import java.io.FileInputStream

// FFmpeg 패키지 시도 - 순서대로 시도
// Option 1: mobile-ffmpeg (가장 일반적)
// Option 2: ffmpeg-kit
// Option 3: moizhassan 패키지
// 실제 사용 가능한 패키지는 빌드 시 확인됨

object RecordingFinalizer {

    enum class AudioFmt { AAC_ADTS, AMR_NB, AMR_WB, WAV, MP3, UNKNOWN }

    /**
     * untrunc을 사용하여 깨진 녹음 파일 복구
     * @param brokenFile 깨진/truncated 파일
     * @param referenceFile 정상적인 레퍼런스 파일 (같은 앱에서 녹화한 정상 파일)
     * @param outDir 출력 디렉토리
     * @return 복구된 파일, 실패 시 null
     */
    fun repairWithUntrunc(
        brokenFile: File,
        referenceFile: File,
        outDir: File
    ): File? {
        Log.i("RecordingFinalizer", "=== untrunc 복구 시작 ===")
        Log.i("RecordingFinalizer", "깨진 파일: ${brokenFile.absolutePath}")
        Log.i("RecordingFinalizer", "  - 존재: ${brokenFile.exists()}")
        Log.i("RecordingFinalizer", "  - 파일: ${brokenFile.isFile}")
        Log.i("RecordingFinalizer", "  - 크기: ${brokenFile.length()} bytes")
        Log.i("RecordingFinalizer", "  - 읽기 가능: ${brokenFile.canRead()}")
        
        Log.i("RecordingFinalizer", "레퍼런스 파일: ${referenceFile.absolutePath}")
        Log.i("RecordingFinalizer", "  - 존재: ${referenceFile.exists()}")
        Log.i("RecordingFinalizer", "  - 파일: ${referenceFile.isFile}")
        Log.i("RecordingFinalizer", "  - 크기: ${referenceFile.length()} bytes")
        Log.i("RecordingFinalizer", "  - 읽기 가능: ${referenceFile.canRead()}")
        
        return try {
            // 입력 파일 검증
            if (!brokenFile.exists()) {
                Log.e("RecordingFinalizer", "❌ 깨진 파일이 존재하지 않음: ${brokenFile.absolutePath}")
                return null
            }
            if (!brokenFile.isFile) {
                Log.e("RecordingFinalizer", "❌ 깨진 파일이 파일이 아님: ${brokenFile.absolutePath}")
                return null
            }
            if (brokenFile.length() == 0L) {
                Log.e("RecordingFinalizer", "❌ 깨진 파일 크기가 0: ${brokenFile.absolutePath}")
                return null
            }
            if (!brokenFile.canRead()) {
                Log.e("RecordingFinalizer", "❌ 깨진 파일을 읽을 수 없음: ${brokenFile.absolutePath}")
                return null
            }
            
            if (!referenceFile.exists()) {
                Log.e("RecordingFinalizer", "❌ 레퍼런스 파일이 존재하지 않음: ${referenceFile.absolutePath}")
                return null
            }
            if (!referenceFile.isFile) {
                Log.e("RecordingFinalizer", "❌ 레퍼런스 파일이 파일이 아님: ${referenceFile.absolutePath}")
                return null
            }
            if (referenceFile.length() == 0L) {
                Log.e("RecordingFinalizer", "❌ 레퍼런스 파일 크기가 0: ${referenceFile.absolutePath}")
                return null
            }
            if (!referenceFile.canRead()) {
                Log.e("RecordingFinalizer", "❌ 레퍼런스 파일을 읽을 수 없음: ${referenceFile.absolutePath}")
                return null
            }
            
            // 출력 디렉토리 생성
            if (!outDir.exists()) {
                Log.i("RecordingFinalizer", "출력 디렉토리 생성: ${outDir.absolutePath}")
                if (!outDir.mkdirs()) {
                    Log.e("RecordingFinalizer", "❌ 출력 디렉토리 생성 실패: ${outDir.absolutePath}")
                    return null
                }
            }

            val outputFile = File(outDir, brokenFile.nameWithoutExtension + "_repaired.m4a")
            Log.i("RecordingFinalizer", "출력 파일: ${outputFile.absolutePath}")
            
            // 기존 출력 파일 삭제 (있으면)
            if (outputFile.exists()) {
                Log.i("RecordingFinalizer", "기존 출력 파일 삭제: ${outputFile.absolutePath}")
                if (!outputFile.delete()) {
                    Log.w("RecordingFinalizer", "⚠️ 기존 출력 파일 삭제 실패 (계속 진행)")
                }
            }
            
            Log.i("RecordingFinalizer", "untrunc 복구 호출 시작...")
            Log.i("RecordingFinalizer", "  - 레퍼런스: ${referenceFile.absolutePath}")
            Log.i("RecordingFinalizer", "  - 깨진 파일: ${brokenFile.absolutePath}")
            Log.i("RecordingFinalizer", "  - 출력: ${outputFile.absolutePath}")
            
            val success = UntruncContext.repairRecording(
                referenceFile = referenceFile.absolutePath,
                brokenFile = brokenFile.absolutePath,
                outputFile = outputFile.absolutePath
            )
            
            Log.i("RecordingFinalizer", "untrunc 복구 호출 완료, 결과: $success")
            
            // 결과 확인
            if (!outputFile.exists()) {
                Log.e("RecordingFinalizer", "❌ 출력 파일이 생성되지 않음: ${outputFile.absolutePath}")
                return null
            }
            
            val outputSize = outputFile.length()
            Log.i("RecordingFinalizer", "출력 파일 크기: $outputSize bytes")
            
            if (outputSize == 0L) {
                Log.e("RecordingFinalizer", "❌ 출력 파일 크기가 0: ${outputFile.absolutePath}")
                return null
            }
            
            if (success) {
                Log.i("RecordingFinalizer", "✅ Untrunc repair succeeded: ${outputFile.absolutePath}, size=$outputSize bytes")
                return outputFile
            } else {
                Log.w("RecordingFinalizer", "⚠️ Untrunc repair returned false, but file exists: ${outputFile.absolutePath}, size=$outputSize bytes")
                // 파일이 존재하고 크기가 0이 아니면 일단 반환 (검증은 나중에)
                return outputFile
            }
        } catch (e: UnsatisfiedLinkError) {
            Log.e("RecordingFinalizer", "❌ Untrunc native library not loaded", e)
            Log.e("RecordingFinalizer", "라이브러리 로드 실패 - libuntrunc.so가 jniLibs에 있는지 확인하세요")
            e.printStackTrace()
            null
        } catch (e: Exception) {
            Log.e("RecordingFinalizer", "❌ Untrunc repair exception", e)
            Log.e("RecordingFinalizer", "예외 타입: ${e.javaClass.name}")
            Log.e("RecordingFinalizer", "예외 메시지: ${e.message}")
            e.printStackTrace()
            null
        } catch (e: Throwable) {
            Log.e("RecordingFinalizer", "❌ Untrunc repair fatal error", e)
            Log.e("RecordingFinalizer", "치명적 오류 타입: ${e.javaClass.name}")
            Log.e("RecordingFinalizer", "치명적 오류 메시지: ${e.message}")
            e.printStackTrace()
            null
        } finally {
            Log.i("RecordingFinalizer", "=== untrunc 복구 종료 ===")
        }
    }

    fun finalizeToPlayable(source: File, outDir: File): File {
        require(source.isFile) { "Source is not a file: ${source.absolutePath}" }
        if (!outDir.exists()) outDir.mkdirs()

        val fmt = probeFormat(source)
        val out = when (fmt) {
            AudioFmt.AAC_ADTS -> File(outDir, source.nameWithoutExtension + ".m4a")
            AudioFmt.AMR_NB, AudioFmt.AMR_WB -> File(outDir, source.nameWithoutExtension + ".3gp")
            AudioFmt.WAV -> File(outDir, source.nameWithoutExtension + ".wav")
            AudioFmt.MP3 -> File(outDir, source.nameWithoutExtension + ".mp3")
            AudioFmt.UNKNOWN -> File(outDir, source.nameWithoutExtension + ".m4a")
        }

        val copyCmd = listOf(
            "-y",
            "-i", source.absolutePath,
            "-movflags", "+faststart+frag_keyframe+empty_moov+default_base_moof+omit_tfhd_offset",
            "-c", "copy",
            out.absolutePath
        )

        val copySuccess = executeAndValidate(copyCmd, out)
        if (copySuccess) {
            Log.i("RecordingFinalizer", "파일 생성 완료: ${out.absolutePath}, 크기: ${out.length()} bytes")
            return out
        }

        // MediaMuxer를 활용한 재래핑 시도
        LiveRecordingFormatter.rewriteWithMuxer(source, outDir)?.let { muxed ->
            Log.i("RecordingFinalizer", "MediaMuxer 재래핑 결과 사용: ${muxed.absolutePath}")
            return muxed
        }

        Log.w("RecordingFinalizer", "FFmpeg copy/MediaMuxer 실패, PCM 변환을 시도합니다")
        val transcoded = transcodeToPcmWave(source, outDir)
        if (transcoded != null) {
            Log.i("RecordingFinalizer", "PCM WAV로 대체 생성 완료: ${transcoded.absolutePath}, 크기: ${transcoded.length()} bytes")
            return transcoded
        }

        throw IllegalStateException("Finalized file was not created for ${source.absolutePath}")
    }

    fun finalizeToPlayable(sourcePath: String, outDir: File): File =
        finalizeToPlayable(File(sourcePath), outDir)

    // 메타데이터 주입: title/artist/album/date/comment 등 key=value 형태 지원
    fun injectMetadata(target: File, metadata: Map<String, String>): File {
        require(target.isFile) { "Target is not a file: ${target.absolutePath}" }
        if (metadata.isEmpty()) return target

        val tempOut = File(target.parentFile, target.name + ".tmp")
        val args = buildList {
            add("-y"); add("-i"); add(target.absolutePath)
            metadata.forEach { (k, v) -> addAll(listOf("-metadata", "$k=$v")) }
            add("-codec"); add("copy")
            add(tempOut.absolutePath)
        }
        val metadataSuccess = executeAndValidate(args, tempOut)
        if (!metadataSuccess) {
            throw IllegalStateException("Metadata injection failed")
        }

        if (!target.delete()) {
            Log.w("RecordingFinalizer", "원본 파일 삭제 실패, 덮어쓰기 진행")
        }
        if (!tempOut.renameTo(target)) {
            Log.w("RecordingFinalizer", "메타데이터 삽입 결과 rename 실패, 임시 파일 반환")
            return tempOut
        }
        return target
    }

    // 한 번에: 완성본 생성 후 메타데이터 주입
    fun finalizeWithMetadata(source: File, outDir: File, metadata: Map<String, String>): File {
        val out = finalizeToPlayable(source, outDir)
        return injectMetadata(out, metadata)
    }

    fun finalizeWithMetadata(sourcePath: String, outDir: File, metadata: Map<String, String>): File =
        finalizeWithMetadata(File(sourcePath), outDir, metadata)

    fun probeFormat(file: File): AudioFmt {
        FileInputStream(file).use { fis ->
            val head = ByteArray(12)
            val n = fis.read(head)
            if (n >= 4) {
                val s = String(head, 0, minOf(n, 9))
                if (s.startsWith("#!AMR\n")) return AudioFmt.AMR_NB
                if (s.startsWith("#!AMR-WB\n")) return AudioFmt.AMR_WB
                if (s.startsWith("RIFF")) return AudioFmt.WAV
            }
            if (n >= 2) {
                val b0 = head[0].toInt() and 0xFF
                val b1 = head[1].toInt() and 0xFF
                if (b0 == 0xFF && (b1 and 0xF0) == 0xF0) return AudioFmt.AAC_ADTS
                if (b0 == 0xFF && (b1 and 0xE0) == 0xE0) return AudioFmt.MP3
            }
            if (n >= 3 && String(head, 0, 3) == "ID3") return AudioFmt.MP3
        }
        return AudioFmt.UNKNOWN
    }

    private fun executeAndValidate(args: List<String>, expectedOut: File): Boolean {
        val command = joinArgs(args)
        val session = FFmpegKit.execute(command)
        return handleSessionResult(session, expectedOut, command)
    }

    fun transcodeToPcmWave(source: File, outDir: File): File? {
        val wav = File(outDir, source.nameWithoutExtension + "_recovered.wav")
        val cmd = listOf(
            "-y",
            "-i", source.absolutePath,
            "-acodec", "pcm_s16le",
            "-ar", "16000",
            "-ac", "1",
            wav.absolutePath
        )
        return if (executeAndValidate(cmd, wav)) wav else null
    }

    private fun handleSessionResult(session: FFmpegSession, expectedOut: File, command: String): Boolean {
        val returnCode = session.returnCode
        val logs = session.allLogsAsString
        if (ReturnCode.isSuccess(returnCode)) {
            if (expectedOut.exists() && expectedOut.length() > 0) {
                return true
            }
            Log.w("RecordingFinalizer", "FFmpeg 성공했지만 출력 파일이 비어있음: ${expectedOut.absolutePath}\n$logs")
            return false
        }

        val failReason = session.failStackTrace ?: "Unknown"
        Log.w(
            "RecordingFinalizer",
            "FFmpeg 실패 (rc=${returnCode?.value}): $command\n$logs\n$failReason"
        )
        return false
    }

    private fun joinArgs(args: List<String>): String =
        args.joinToString(" ") { arg ->
            if (arg.contains(' ') || arg.contains('"')) {
                "\"" + arg.replace("\"", "\\\"") + "\""
            } else {
                arg
            }
        }
}


