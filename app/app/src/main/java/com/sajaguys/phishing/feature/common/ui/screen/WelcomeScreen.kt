package com.sajaguys.phishing.feature.common.ui.screen

import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.Environment
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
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
    onTestStt: () -> Unit = {},
    onTestRealtime: () -> Unit = {},
    onTestWear: () -> Unit = {},
    onLogin: () -> Unit,
    onNavigateToHome: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    
    // 권한 요청 런처
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            // 권한이 허용되었으므로 테스트 재시도
            testRecordingRecovery(context, coroutineScope)
        } else {
            android.widget.Toast.makeText(
                context,
                "권한이 필요합니다. 설정에서 권한을 허용해주세요.",
                android.widget.Toast.LENGTH_LONG
            ).show()
        }
    }
    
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
                text = "피싱 감지 테스트 (LLM)",
                style = MaterialTheme.typography.titleMedium
            )
        }
        
        OutlinedButton(
            onClick = onTestStt,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(bottom = 16.dp)
        ) {
            Text(
                text = "🎤 STT 테스트",
                style = MaterialTheme.typography.titleMedium
            )
        }
        
        OutlinedButton(
            onClick = onTestRealtime,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(bottom = 16.dp)
        ) {
            Text(
                text = "🔴 실시간 모니터링 테스트",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
        
        OutlinedButton(
            onClick = onTestWear,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(bottom = 16.dp)
        ) {
            Text(
                text = "⌚ 워치 테스트",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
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
                // 권한 확인 후 요청 또는 테스트 실행
                val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    android.Manifest.permission.READ_MEDIA_AUDIO
                } else {
                    android.Manifest.permission.READ_EXTERNAL_STORAGE
                }
                
                if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) {
                    // 권한이 이미 있으면 테스트 실행
                    testRecordingRecovery(context, coroutineScope)
                } else {
                    // 권한 요청
                    permissionLauncher.launch(permission)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(bottom = 16.dp)
        ) {
            Text(
                text = "녹음 파일 복구 테스트",
                style = MaterialTheme.typography.titleMedium
            )
        }
        
        OutlinedButton(
            onClick = onNavigateToHome,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
        ) {
            Text(
                text = "메인 화면 바로 가기",
                style = MaterialTheme.typography.titleMedium
            )
        }
    }
}

private fun testRecordingRecovery(context: android.content.Context, coroutineScope: CoroutineScope) {
    coroutineScope.launch {
        withContext(Dispatchers.IO) {
            val dir = context.filesDir.resolve("recordings")
            
            Log.i("REC-TEST", "=== 녹음 파일 복구 테스트 시작 ===")
            
            // 가능한 여러 경로 시도
            val possiblePaths = listOf(
                "/sdcard/REC_broken_trunc.m4a",
                "/storage/emulated/0/REC_broken_trunc.m4a",
                Environment.getExternalStorageDirectory().resolve("REC_broken_trunc.m4a").absolutePath,
                context.getExternalFilesDir(Environment.DIRECTORY_MUSIC)?.resolve("REC_broken_trunc.m4a")?.absolutePath ?: "",
                // 실제 녹음 파일이 저장될 수 있는 경로들
                "/storage/emulated/0/CallRecordings",
                "/storage/emulated/0/Sounds",
                "/storage/emulated/0/Music/Recordings",
            )
            
            // 먼저 명시된 파일 경로 확인
            var broken: File? = null
            for (path in possiblePaths.take(4)) {
                if (path.isBlank()) continue
                val file = File(path)
                Log.i("REC-TEST", "경로 확인: ${file.absolutePath} -> 존재: ${file.exists()}, 파일: ${file.isFile}")
                if (file.exists() && file.isFile) {
                    broken = file
                    break
                }
            }
            
            // 명시된 파일이 없으면 녹음 디렉토리에서 최신 파일 찾기
            if (broken == null) {
                Log.i("REC-TEST", "명시된 파일 없음. 녹음 디렉토리 검색 중...")
                for (dirPath in possiblePaths.drop(4)) {
                    val dir = File(dirPath)
                    if (dir.exists() && dir.isDirectory) {
                        val audioFiles = dir.listFiles { f ->
                            f.isFile && (f.name.endsWith(".m4a", ignoreCase = true) ||
                                    f.name.endsWith(".3gp", ignoreCase = true) ||
                                    f.name.endsWith(".amr", ignoreCase = true) ||
                                    f.name.endsWith(".wav", ignoreCase = true))
                        }
                        if (audioFiles != null && audioFiles.isNotEmpty()) {
                            // 최신 파일 선택
                            broken = audioFiles.maxByOrNull { it.lastModified() }
                            Log.i("REC-TEST", "디렉토리에서 파일 찾음: ${broken?.absolutePath}")
                            break
                        }
                    }
                }
            }
            
            if (broken == null || !broken.exists() || !broken.isFile) {
                val message = "테스트용 녹음 파일을 찾을 수 없습니다.\n\n가능한 위치:\n${possiblePaths.joinToString("\n")}\n\n또는 /sdcard/에 REC_broken_trunc.m4a 파일을 만들어주세요."
                Log.e("REC-TEST", message)
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                }
                return@withContext
            }
            
            // 권한 확인
            val hasPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED
            } else {
                ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
            }
            
            if (!hasPermission) {
                val permName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) "READ_MEDIA_AUDIO" else "READ_EXTERNAL_STORAGE"
                val message = "권한이 없습니다: $permName\n설정에서 권한을 허용해주세요."
                Log.e("REC-TEST", message)
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                }
                return@withContext
            }
            
            Log.i("REC-TEST", "원본 파일: ${broken.absolutePath}")
            Log.i("REC-TEST", "원본 존재: ${broken.exists()}")
            Log.i("REC-TEST", "원본 크기: ${broken.length()} bytes")
            try {
                Log.i("REC-TEST", "원본 파일: ${broken.isFile}")
                Log.i("REC-TEST", "원본 읽기 가능: ${broken.canRead()}")
            } catch (e: Exception) {
                Log.e("REC-TEST", "파일 속성 확인 중 예외", e)
            }
            Log.i("REC-TEST", "권한 상태: READ_MEDIA_AUDIO=${hasPermission}")
            Log.i("REC-TEST", "작업 디렉토리: ${dir.absolutePath}")
            
            runCatching {
                Log.i("REC-TEST", "[WelcomeScreen] snapshotAndFinalize 호출 전")
                // 복구 실행
                val out = RecordingSnapshotter.snapshotAndFinalize(broken, dir, dir, context)
                Log.i("REC-TEST", "[WelcomeScreen] snapshotAndFinalize 호출 후 성공")
                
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
                val errorMessage = buildString {
                    append("복구 실패: ")
                    append(e.message ?: "알 수 없는 오류")
                    e.cause?.let { cause ->
                        append("\n원인: ")
                        append(cause.message ?: cause.javaClass.simpleName)
                    }
                    if (e.message?.contains("권한", ignoreCase = true) == true || 
                        e.message?.contains("permission", ignoreCase = true) == true ||
                        e.message?.contains("canRead", ignoreCase = true) == true) {
                        append("\n\n권한 문제일 수 있습니다. 설정 > 앱 권한에서 '오디오' 또는 '저장 공간' 권한을 확인해주세요.")
                    }
                }
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, errorMessage, Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}

