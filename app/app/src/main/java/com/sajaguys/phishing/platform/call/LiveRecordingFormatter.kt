package com.sajaguys.phishing.platform.call

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Log
import java.io.File
import java.nio.ByteBuffer

/**
 * 통화 중 스냅샷 파일을 MediaExtractor/MediaMuxer로 재래핑하여
 * 플레이 가능한 임시 파일을 생성한다.
 */
object LiveRecordingFormatter {

    private const val TAG = "LiveRecordingFormatter"

    fun rewriteWithMuxer(snapshot: File, outDir: File): File? {
        if (!snapshot.exists() || snapshot.length() == 0L) {
            Log.w(TAG, "snapshot이 존재하지 않음: ${snapshot.absolutePath}")
            return null
        }

        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        return try {
            extractor.setDataSource(snapshot.absolutePath)

            val trackIndex = (0 until extractor.trackCount).firstOrNull { index ->
                val format = extractor.getTrackFormat(index)
                val mime = format.getString(MediaFormat.KEY_MIME)
                mime?.startsWith("audio/") == true
            } ?: run {
                Log.w(TAG, "오디오 트랙을 찾을 수 없음: ${snapshot.absolutePath}")
                null
            }

            if (trackIndex == null) {
                null
            } else {
                extractor.selectTrack(trackIndex)
                val format = extractor.getTrackFormat(trackIndex)

                val outputFile = File(outDir, snapshot.nameWithoutExtension + "_muxed.m4a")
                if (!outDir.exists()) outDir.mkdirs()
                if (outputFile.exists()) outputFile.delete()

                muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                val muxerTrack = muxer.addTrack(format)
                muxer.start()

                val maxInputSize = when {
                    format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE) -> format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
                    else -> 262_144 // 256 KB 기본값
                }
                val buffer = ByteBuffer.allocateDirect(maxInputSize)
                val bufferInfo = MediaCodec.BufferInfo()

                while (true) {
                    bufferInfo.offset = 0
                    val sampleSize = extractor.readSampleData(buffer, 0)
                    if (sampleSize < 0) break

                    bufferInfo.size = sampleSize
                    bufferInfo.presentationTimeUs = extractor.sampleTime
                    bufferInfo.flags = extractor.sampleFlags

                    muxer.writeSampleData(muxerTrack, buffer, bufferInfo)
                    extractor.advance()
                }

                muxer.stop()
                if (outputFile.exists() && outputFile.length() > 0) {
                    Log.i(TAG, "MediaMuxer 재래핑 성공: ${outputFile.absolutePath}")
                    outputFile
                } else {
                    Log.w(TAG, "MediaMuxer 출력이 비어있음: ${outputFile.absolutePath}")
                    outputFile.delete()
                    null
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "MediaMuxer 재래핑 실패", e)
            null
        } finally {
            try {
                muxer?.release()
            } catch (e: Exception) {
                Log.w(TAG, "MediaMuxer release 실패", e)
            }
            extractor.release()
        }
    }
}
