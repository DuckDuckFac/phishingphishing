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

    private fun transcodeToPcmWave(source: File, outDir: File): File? {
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


