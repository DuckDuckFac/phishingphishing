package com.sajaguys.phishing.platform.call

import android.util.Log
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

        val cmd = when (fmt) {
            AudioFmt.AAC_ADTS -> listOf("-y", "-i", source.absolutePath, "-c", "copy", "-movflags", "+faststart", out.absolutePath)
            AudioFmt.AMR_NB, AudioFmt.AMR_WB -> listOf("-y", "-i", source.absolutePath, "-c", "copy", out.absolutePath)
            AudioFmt.WAV -> listOf("-y", "-i", source.absolutePath, "-c", "copy", out.absolutePath)
            AudioFmt.MP3 -> listOf("-y", "-i", source.absolutePath, "-c", "copy", out.absolutePath)
            AudioFmt.UNKNOWN -> listOf("-y", "-i", source.absolutePath, "-c", "copy", out.absolutePath)
        }

        // FFmpeg 실행 시도
        val rc = try {
            val resultCode = executeFFmpegCommand(cmd)
            Log.i("RecordingFinalizer", "FFmpeg 반환 코드: $resultCode")
            
            // FFmpeg 성공 확인 (0이면 성공)
            if (resultCode == 0) {
                // 출력 파일이 생성되었는지 확인
                if (out.exists() && out.length() > 0) {
                    resultCode
                } else {
                    Log.w("RecordingFinalizer", "FFmpeg는 성공했지만 출력 파일이 생성되지 않음")
                    throw IllegalStateException("FFmpeg succeeded but output file not created")
                }
            } else {
                // FFmpeg 실패 (음수는 에러 코드)
                throw IllegalStateException("FFmpeg failed with return code: $resultCode")
            }
        } catch (e: Exception) {
            Log.e("RecordingFinalizer", "FFmpeg 실행 실패, 파일 복사로 대체", e)
            // FFmpeg 실패 시 파일 복사로 대체 (원본이 불완전한 경우 대비)
            if (!out.exists()) {
                source.copyTo(out, overwrite = true)
            }
            if (out.exists()) 0 else -1
        }
        
        if (!out.exists()) {
            throw IllegalStateException("Finalized file was not created. rc=$rc")
        }
        
        Log.i("RecordingFinalizer", "파일 생성 완료: ${out.absolutePath}, 크기: ${out.length()} bytes")
        return out
    }

    fun finalizeToPlayable(sourcePath: String, outDir: File): File =
        finalizeToPlayable(File(sourcePath), outDir)

    /**
     * 원본 파일 형식과 무관하게 무조건 M4A 형식으로 변환
     * 스냅샷 파일을 서버에 업로드하기 위해 사용
     */
    fun finalizeToM4a(source: File, outDir: File): File {
        try {
            android.util.Log.i("CallAnalyzer", "========== finalizeToM4a 시작 ==========")
            android.util.Log.i("CallAnalyzer", "Step 2: 입력 파일 확인 - exists=${source.exists()}, isFile=${source.isFile}, path=${source.absolutePath}, size=${source.length()}")
            
            require(source.isFile) { "Source is not a file: ${source.absolutePath}" }
            require(source.exists()) { "Source file does not exist: ${source.absolutePath}" }
            require(source.length() > 0) { "Source file is empty: ${source.absolutePath}" }
            
            if (!outDir.exists()) {
                android.util.Log.i("CallAnalyzer", "Step 2: 출력 디렉토리 생성 중: ${outDir.absolutePath}")
                if (!outDir.mkdirs()) {
                    throw IllegalStateException("출력 디렉토리를 생성할 수 없습니다: ${outDir.absolutePath}")
                }
            }

            // 출력 파일명도 영문으로 (공백, 한글 제거)
            val timestamp = System.currentTimeMillis()
            val out = File(outDir, "snapshot_${timestamp}.m4a")
            
            android.util.Log.i("CallAnalyzer", "Step 2: FFmpeg M4A 변환 시작")
            android.util.Log.i("CallAnalyzer", "Step 2: 입력: ${source.absolutePath} (${source.length()} bytes)")
            android.util.Log.i("CallAnalyzer", "Step 2: 출력: ${out.absolutePath}")
            
            // FFmpeg로 m4a로 변환 (원본 형식과 무관하게)
            val cmd = listOf(
                "-y",
                "-i", source.absolutePath,
                "-c:a", "aac",  // AAC 코덱 사용
                "-b:a", "128k",  // 비트레이트 설정
                "-movflags", "+faststart",  // 스트리밍 최적화
                out.absolutePath
            )

            // FFmpeg 실행 시도
            val rc = try {
                android.util.Log.i("CallAnalyzer", "Step 2: FFmpeg 명령어 실행 중...")
                android.util.Log.i("CallAnalyzer", "Step 2: FFmpeg 명령어: ${cmd.joinToString(" ")}")
                val resultCode = executeFFmpegCommand(cmd)
                android.util.Log.i("CallAnalyzer", "Step 2: FFmpeg 반환 코드: $resultCode")
                
                // FFmpeg 성공 확인 (0이면 성공)
                if (resultCode == 0) {
                    // 출력 파일이 생성되었는지 확인
                    if (out.exists() && out.length() > 0) {
                        android.util.Log.i("CallAnalyzer", "Step 2: FFmpeg 성공 - M4A 파일 생성됨 (${out.length()} bytes)")
                        resultCode
                    } else {
                        android.util.Log.w("CallAnalyzer", "Step 2: FFmpeg 성공했지만 M4A 파일이 생성되지 않음")
                        throw IllegalStateException("FFmpeg succeeded but M4A file not created")
                    }
                } else {
                    // FFmpeg 실패 (음수는 에러 코드)
                    android.util.Log.e("CallAnalyzer", "Step 2: FFmpeg 실패 - 반환 코드: $resultCode")
                    throw IllegalStateException("FFmpeg M4A conversion failed with return code: $resultCode")
                }
            } catch (e: Exception) {
                android.util.Log.e("CallAnalyzer", "Step 2: FFmpeg M4A 변환 예외 발생", e)
                android.util.Log.e("CallAnalyzer", "Step 2: FFmpeg 예외 타입: ${e.javaClass.simpleName}, 메시지: ${e.message}")
                e.printStackTrace()
                throw IllegalStateException("M4A 변환 실패: ${e.message}", e)
            }
            
            if (!out.exists()) {
                android.util.Log.e("CallAnalyzer", "Step 2: M4A 파일이 생성되지 않음 - rc=$rc")
                throw IllegalStateException("M4A file was not created. rc=$rc")
            }
            
            android.util.Log.i("CallAnalyzer", "Step 2: M4A 변환 완료 - ${out.absolutePath} (${out.length()} bytes)")
            android.util.Log.i("CallAnalyzer", "========== finalizeToM4a 완료 ==========")
            return out
        } catch (e: Exception) {
            android.util.Log.e("CallAnalyzer", "========== finalizeToM4a 전체 실패 ==========")
            android.util.Log.e("CallAnalyzer", "예외 타입: ${e.javaClass.simpleName}, 메시지: ${e.message}")
            e.printStackTrace()
            throw e
        }
    }

    fun finalizeToM4a(sourcePath: String, outDir: File): File =
        finalizeToM4a(File(sourcePath), outDir)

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
        // FFmpeg 실행 시도
        val rc = try {
            executeFFmpegCommand(args)
        } catch (e: Exception) {
            Log.e("RecordingFinalizer", "FFmpeg 메타데이터 주입 실패, 파일 복사로 대체", e)
            // FFmpeg 실패 시 파일 복사로 대체
            target.copyTo(tempOut, overwrite = true)
            if (tempOut.exists()) 0 else -1
        }
        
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
    
    /**
     * FFmpeg 명령어 실행 - 여러 패키지를 시도
     */
    private fun executeFFmpegCommand(args: List<String>): Int {
        val command = args.joinToString(" ")
        android.util.Log.i("CallAnalyzer", "Step 2: FFmpeg 명령어: $command")
        
        // 여러 패키지를 순서대로 시도
        val results = mutableListOf<Exception>()
        
        // 시도 1: com.arthenica.mobileffmpeg.FFmpeg (가장 일반적)
        try {
            android.util.Log.i("CallAnalyzer", "Step 2: mobileffmpeg 패키지 시도 중...")
            val ffmpegClass = Class.forName("com.arthenica.mobileffmpeg.FFmpeg")
            val executeMethod = ffmpegClass.getMethod("execute", String::class.java)
            android.util.Log.i("CallAnalyzer", "Step 2: mobileffmpeg.execute 호출 중... (이 작업은 시간이 걸릴 수 있습니다)")
            val result = executeMethod.invoke(null, command) as? Int
            android.util.Log.i("CallAnalyzer", "Step 2: mobileffmpeg 실행 완료 - 반환 코드: $result")
            return result ?: -1
        } catch (e: ClassNotFoundException) {
            results.add(e)
            android.util.Log.d("CallAnalyzer", "Step 2: mobileffmpeg 패키지 없음, 다음 패키지 시도")
        } catch (e: Exception) {
            results.add(e)
            android.util.Log.w("CallAnalyzer", "Step 2: mobileffmpeg 실행 실패", e)
        }
        
        // 시도 2: com.arthenica.ffmpegkit.FFmpegKit (여러 메서드 시도)
        try {
            android.util.Log.i("CallAnalyzer", "Step 2: ffmpegkit 패키지 시도 중...")
            val ffmpegKitClass = Class.forName("com.arthenica.ffmpegkit.FFmpegKit")
            
            // 메서드 1: execute(String[]) - 배열 형태
            try {
                android.util.Log.i("CallAnalyzer", "Step 2: FFmpegKit.execute(String[]) 시도 중...")
                val argsArray = args.toTypedArray()
                val executeMethod = ffmpegKitClass.getMethod("execute", Array<String>::class.java)
                android.util.Log.i("CallAnalyzer", "Step 2: FFmpegKit.execute 호출 중... (이 작업은 시간이 걸릴 수 있습니다)")
                val session = executeMethod.invoke(null, argsArray as Any)
                android.util.Log.i("CallAnalyzer", "Step 2: FFmpegKit.execute 완료, 세션 결과 확인 중...")
                
                if (session == null) {
                    Log.w("RecordingFinalizer", "FFmpegKit.execute() returned null session")
                    throw IllegalStateException("FFmpegKit session is null")
                }
                
                // Session에서 returnCode 얻기
                val sessionClass = session.javaClass
                val getReturnCodeMethod = sessionClass.getMethod("getReturnCode")
                var returnCode = getReturnCodeMethod.invoke(session)
                
                // returnCode가 null이거나 Integer가 아닐 수 있음
                val rc = when (returnCode) {
                    is Int -> returnCode
                    is Long -> returnCode.toInt()
                    is Integer -> returnCode.toInt()
                    null -> {
                        Log.w("RecordingFinalizer", "returnCode is null, trying getState or waiting")
                        // 다른 방법 시도: getState() 또는 getFailStackTrace()
                        try {
                            val getStateMethod = sessionClass.getMethod("getState")
                            val state = getStateMethod.invoke(session)
                            Log.d("RecordingFinalizer", "Session state: $state")
                            // state가 FAILED면 -1 반환
                            if (state.toString().contains("FAILED", ignoreCase = true)) {
                                -1
                            } else {
                                // 완료 대기 후 다시 시도
                                Thread.sleep(100) // 잠시 대기
                                val rc2 = getReturnCodeMethod.invoke(session)
                                when (rc2) {
                                    is Int -> rc2
                                    is Long -> rc2.toInt()
                                    is Integer -> rc2.toInt()
                                    else -> -1
                                }
                            }
                        } catch (e2: Exception) {
                            Log.w("RecordingFinalizer", "getState 실패", e2)
                            -1
                        }
                    }
                    else -> {
                        Log.w("RecordingFinalizer", "Unknown returnCode type: ${returnCode.javaClass}")
                        -1
                    }
                }
                
                Log.i("RecordingFinalizer", "FFmpeg 실행 완료 (ffmpegkit): rc=$rc")
                return rc
            } catch (e: Exception) {
                Log.d("RecordingFinalizer", "FFmpegKit.execute(String[]) 실패, 다른 메서드 시도", e)
            }
            
            // 메서드 2: execute(String) - 문자열 형태
            try {
                val executeMethod = ffmpegKitClass.getMethod("execute", String::class.java)
                val session = executeMethod.invoke(null, command)
                
                if (session == null) {
                    throw IllegalStateException("FFmpegKit session is null")
                }
                
                val sessionClass = session.javaClass
                val getReturnCodeMethod = sessionClass.getMethod("getReturnCode")
                var returnCode = getReturnCodeMethod.invoke(session)
                
                val rc = when (returnCode) {
                    is Int -> returnCode
                    is Long -> returnCode.toInt()
                    is Integer -> returnCode.toInt()
                    null -> {
                        // 완료 대기
                        Thread.sleep(100)
                        val rc2 = getReturnCodeMethod.invoke(session)
                        when (rc2) {
                            is Int -> rc2
                            is Long -> rc2.toInt()
                            is Integer -> rc2.toInt()
                            else -> -1
                        }
                    }
                    else -> -1
                }
                
                Log.i("RecordingFinalizer", "FFmpeg 실행 완료 (ffmpegkit String): rc=$rc")
                return rc
            } catch (e: Exception) {
                Log.d("RecordingFinalizer", "FFmpegKit.execute(String) 실패", e)
                results.add(e)
            }
        } catch (e: ClassNotFoundException) {
            results.add(e)
            Log.d("RecordingFinalizer", "com.arthenica.ffmpegkit.FFmpegKit를 찾을 수 없음")
        } catch (e: Exception) {
            results.add(e)
            Log.w("RecordingFinalizer", "ffmpegkit 실행 실패", e)
        }
        
        // 시도 3: com.moizhassan.ffmpeg (사용 중인 라이브러리)
        try {
            val moizhassanClass = Class.forName("com.moizhassan.ffmpeg.FFmpeg")
            val executeMethod = moizhassanClass.getMethod("execute", String::class.java)
            val result = executeMethod.invoke(null, command) as? Int
            Log.i("RecordingFinalizer", "FFmpeg 실행 성공 (moizhassan): rc=$result")
            return result ?: -1
        } catch (e: ClassNotFoundException) {
            results.add(e)
            Log.d("RecordingFinalizer", "com.moizhassan.ffmpeg.FFmpeg를 찾을 수 없음")
        } catch (e: Exception) {
            results.add(e)
            Log.w("RecordingFinalizer", "moizhassan FFmpeg 실행 실패", e)
        }
        
        // 모든 시도 실패
        val errorMsg = "FFmpeg 패키지를 찾을 수 없습니다. 시도한 패키지:\n" +
                "1. com.arthenica.mobileffmpeg.FFmpeg\n" +
                "2. com.arthenica.ffmpegkit.FFmpegKit\n" +
                "3. com.moizhassan.ffmpeg.FFmpeg\n\n" +
                "사용 중인 라이브러리: com.moizhassan.ffmpeg:ffmpeg-kit-16kb:6.0.0\n" +
                "Android Studio에서 Sync 후 FFmpeg 클래스 자동완성으로 올바른 패키지를 확인해주세요."
        
        Log.e("RecordingFinalizer", errorMsg)
        throw IllegalStateException(errorMsg)
    }
}


