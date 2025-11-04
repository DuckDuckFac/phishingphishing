package com.sajaguys.phishing.feature.stt.audio
import android.media.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AudioRecorder(private val sampleRate: Int = 16000) {
    suspend fun recordSeconds(seconds: Int = 3): FloatArray = withContext(Dispatchers.Default) {
        val bufSize = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val record = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufSize
        )
        val shortBuf = ShortArray(bufSize)
        val floats = ArrayList<Float>(sampleRate * seconds)
        record.startRecording()
        val loops = (sampleRate * seconds) / shortBuf.size + 1
        repeat(loops) {
            val read = record.read(shortBuf, 0, shortBuf.size)
            for (i in 0 until read) floats.add(shortBuf[i] / 32768.0f)
        }
        record.stop()
        record.release()
        return@withContext floats.toFloatArray()
    }
}
