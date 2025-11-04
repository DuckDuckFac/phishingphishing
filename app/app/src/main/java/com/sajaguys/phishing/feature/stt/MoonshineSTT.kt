package com.sajaguys.phishing.feature.stt

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession

class MoonshineSTT(context: Context) {
    private val env = OrtEnvironment.getEnvironment()
    private val session: OrtSession

    init {
        val modelBytes = context.assets.open("moonshine/model.onnx").readBytes()
        session = env.createSession(modelBytes)
    }

    fun infer(audioInput: FloatArray): String {
        val inputTensor = OnnxTensor.createTensor(env, arrayOf(audioInput))
        val output = session.run(mapOf("input" to inputTensor))
        val logits = output[0].value as Array<FloatArray>
        // TODO: decode logits → text using tokenizer
        return decode(logits)
    }

    private fun decode(logits: Array<FloatArray>): String {
        // 간단한 argmax decoding 예시 (추후 tokenizer.json 적용)
        val sb = StringBuilder()
        for (frame in logits) {
            val token = frame.indexOf(frame.max())
            sb.append(tokenToChar(token))
        }
        return sb.toString()
    }
}