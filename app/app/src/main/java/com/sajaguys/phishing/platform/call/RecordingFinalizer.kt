package com.sajaguys.phishing.platform.call

import java.io.File
import java.io.FileInputStream
// FFmpeg 패키지 이름 시도 - 실패하면 다른 패키지 이름으로 교체 필요
// import com.arthenica.ffmpegkit.FFmpegKit
// import com.moizhassan.ffmpeg.FFmpeg
// 현재 시도: android.graphics (실제 사용하지 않음, 임시)
// TODO: Android Studio에서 Sync 후 FFmpeg 자동완성으로 올바른 패키지 확인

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

        val cmd = when (fmt) {
            AudioFmt.AAC_ADTS -> listOf("-y", "-i", source.absolutePath, "-c", "copy", "-movflags", "+faststart", out.absolutePath)
            AudioFmt.AMR_NB, AudioFmt.AMR_WB -> listOf("-y", "-i", source.absolutePath, "-c", "copy", out.absolutePath)
            AudioFmt.WAV -> listOf("-y", "-i", source.absolutePath, "-c", "copy", out.absolutePath)
            AudioFmt.MP3 -> listOf("-y", "-i", source.absolutePath, "-c", "copy", out.absolutePath)
            AudioFmt.UNKNOWN -> listOf("-y", "-i", source.absolutePath, "-c", "copy", out.absolutePath)
        }

        // TODO: 올바른 FFmpeg 패키지로 교체 필요
        // val rc = FFmpeg.execute(cmd.joinToString(" "))
        // 임시: 파일 복사만 수행 (FFmpeg 없이)
        source.copyTo(out, overwrite = true)
        val rc = if (out.exists()) 0 else -1
        if (!out.exists()) {
            throw IllegalStateException("Finalized file was not created. rc=$rc")
        }
        return out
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
        // TODO: 올바른 FFmpeg 패키지로 교체 필요
        // val rc = FFmpeg.execute(args.joinToString(" "))
        // 임시: 메타데이터 주입 없이 파일만 복사
        target.copyTo(tempOut, overwrite = true)
        val rc = if (tempOut.exists()) 0 else -1
        if (!tempOut.exists()) {
            throw IllegalStateException("Metadata injection failed. rc=$rc")
        }
        // 원자 교체
        if (!target.delete()) {
            // 덮어쓰기 실패 대비: 다른 이름으로라도 보존
        }
        if (!tempOut.renameTo(target)) {
            // 실패 시 temp 파일 반환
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
}


