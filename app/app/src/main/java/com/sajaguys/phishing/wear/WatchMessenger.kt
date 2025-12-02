package com.sajaguys.phishing.wear

import android.content.Context
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.tasks.await
import org.json.JSONObject

/**
 * 워치로 메시지를 전송하는 헬퍼 클래스
 * 
 * Wearable Data Layer API를 사용하여 연결된 워치 노드에 메시지를 전송합니다.
 */
class WatchMessenger(private val ctx: Context) {
    
    private val nodeClient by lazy { Wearable.getNodeClient(ctx) }
    private val msgClient by lazy { Wearable.getMessageClient(ctx) }

    /**
     * 연결된 모든 워치 노드에 바이트 배열 메시지 전송
     * 
     * @param path 메시지 경로
     * @param data 전송할 바이트 배열
     */
    suspend fun send(path: String, data: ByteArray) {
        val nodes = nodeClient.connectedNodes.await()
        nodes.forEach { node ->
            msgClient.sendMessage(node.id, path, data).await()
        }
    }

    /**
     * 연결된 모든 워치 노드에 JSON 메시지 전송
     * 
     * @param path 메시지 경로
     * @param map JSON으로 변환할 데이터 맵
     */
    suspend fun sendJson(path: String, map: Map<String, Any?>) {
        send(path, JSONObject(map).toString().encodeToByteArray())
    }
}





