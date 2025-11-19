package com.sajaguys.phishing.platform.call

import android.media.MediaMetadataRetriever
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import android.util.Log

@Composable
fun RecordingRecoveryTestScreen() {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "녹음 파일 복구 테스트",
            fontSize = 24.sp,
            style = MaterialTheme.typography.headlineMedium
        )
        
        Spacer(modifier = Modifier.height(8.dp))
        
        Text(
            text = "대상 파일: /sdcard/REC_broken_trunc.m4a",
            fontSize = 14.sp,
            style = MaterialTheme.typography.bodyMedium
        )
        
        Button(
            onClick = {
                coroutineScope.launch {
                    testRecordingRecovery(context)
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("복구 테스트 실행")
        }
    }
}

private suspend fun testRecordingRecovery(context: android.content.Context) {
    withContext(Dispatchers.IO) {
        val broken = File("/sdcard/REC_broken_trunc.m4a")
        val dir = context.filesDir.resolve("recordings")
        
        Log.i("REC-TEST", "=== 녹음 파일 복구 테스트 시작 ===")
        Log.i("REC-TEST", "원본 파일: ${broken.absolutePath}")
        Log.i("REC-TEST", "원본 존재: ${broken.exists()}")
        Log.i("REC-TEST", "원본 크기: ${broken.length()} bytes")
        
        if (!broken.exists()) {
            withContext(Dispatchers.Main) {
                Toast.makeText(context, "원본 파일이 없습니다: ${broken.absolutePath}", Toast.LENGTH_LONG).show()
            }
            Log.e("REC-TEST", "원본 파일 없음")
            return@withContext
        }
        
        runCatching {
            // 복구 실행
            val out = RecordingSnapshotter.snapshotAndFinalize(broken, dir, dir, context)
            
            Log.i("REC-TEST", "=== 복구 완료 ===")
            Log.i("REC-TEST", "출력 파일: ${out.absolutePath}")
            Log.i("REC-TEST", "출력 크기: ${out.length()} bytes")
            
            // 검증 1: 파일 크기 비교
            val sizeDiff = out.length() - broken.length()
            Log.i("REC-TEST", "크기 차이: $sizeDiff bytes")
            
            // 검증 2: MediaMetadataRetriever로 duration 확인
            val mmr = MediaMetadataRetriever()
            try {
                mmr.setDataSource(out.absolutePath)
                val durationStr = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                val durationMs = durationStr?.toLongOrNull() ?: 0L
                val durationSec = durationMs / 1000.0
                
                Log.i("REC-TEST", "=== 재생 가능성 검증 ===")
                Log.i("REC-TEST", "Duration: ${durationMs}ms (${durationSec}초)")
                
                // 검증 3: 포맷 정보
                val mimeType = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                val bitrate = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                Log.i("REC-TEST", "MIME Type: $mimeType")
                Log.i("REC-TEST", "Bitrate: $bitrate")
                
                if (durationMs > 0) {
                    Log.i("REC-TEST", "✅ 재생 가능한 완성본입니다!")
                    withContext(Dispatchers.Main) {
                        Toast.makeText(
                            context,
                            "✅ 복구 성공!\n경로: ${out.absolutePath}\n길이: ${durationSec}초",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                } else {
                    Log.w("REC-TEST", "⚠️ Duration이 0입니다. 재생 불가능할 수 있습니다.")
                    withContext(Dispatchers.Main) {
                        Toast.makeText(
                            context,
                            "⚠️ 복구 완료했지만 duration이 0입니다.\n경로: ${out.absolutePath}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            } catch (e: Exception) {
                Log.e("REC-TEST", "메타데이터 추출 실패", e)
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        context,
                        "복구 완료했지만 메타데이터 확인 실패: ${e.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            } finally {
                mmr.release()
            }
            
            Log.i("REC-TEST", "=== 테스트 종료 ===")
            
        }.onFailure { e ->
            Log.e("REC-TEST", "복구 실패", e)
            withContext(Dispatchers.Main) {
                Toast.makeText(context, "복구 실패: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }
}
