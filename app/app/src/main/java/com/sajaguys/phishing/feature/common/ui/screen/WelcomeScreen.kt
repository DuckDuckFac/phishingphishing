package com.sajaguys.phishing.feature.common.ui.screen

import android.media.MediaMetadataRetriever
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sajaguys.phishing.platform.call.RecordingSnapshotter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun WelcomeScreen(
    onStartRecording: () -> Unit,
    onTestPhishing: () -> Unit,
    onLogin: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "피싱피싱",
            style = MaterialTheme.typography.displayLarge,
            modifier = Modifier.padding(bottom = 16.dp)
        )
        
        Text(
            text = "실시간 피싱 탐지 앱",
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(bottom = 48.dp)
        )
        
        Button(
            onClick = onStartRecording,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(bottom = 16.dp)
        ) {
            Text(
                text = "자동 통화 녹음 설정 시작",
                style = MaterialTheme.typography.titleMedium
            )
        }
        
        OutlinedButton(
            onClick = onTestPhishing,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(bottom = 16.dp)
        ) {
            Text(
                text = "피싱 감지 테스트",
                style = MaterialTheme.typography.titleMedium
            )
        }
        
        Button(
            onClick = onLogin,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(bottom = 16.dp)
        ) {
            Text(
                text = "카카오 로그인",
                style = MaterialTheme.typography.titleMedium
            )
        }
        
        OutlinedButton(
            onClick = {
                testRecordingRecovery(context, coroutineScope)
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
        ) {
            Text(
                text = "녹음 파일 복구 테스트",
                style = MaterialTheme.typography.titleMedium
            )
        }
    }
}

private fun testRecordingRecovery(context: android.content.Context, coroutineScope: CoroutineScope) {
    coroutineScope.launch {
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
                val out = RecordingSnapshotter.snapshotAndFinalize(broken, dir, dir)
                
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
                                "✅ 복구 성공!\n경로: ${out.name}\n길이: ${durationSec}초",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    } else {
                        Log.w("REC-TEST", "⚠️ Duration이 0입니다. 재생 불가능할 수 있습니다.")
                        withContext(Dispatchers.Main) {
                            Toast.makeText(
                                context,
                                "⚠️ 복구 완료했지만 duration이 0입니다.\n경로: ${out.name}",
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
}

