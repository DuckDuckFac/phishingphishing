#include <jni.h>
#include <string>
#include <android/log.h>
#include <fstream>
#include <vector>
#include <numeric>   // std::accumulate
#include <algorithm> // std::min_element, std::max_element
#include <cmath>     // std::abs
#include <unistd.h>  // sysconf

#define LOG_TAG "WhisperJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

// whisper.cpp 헤더 포함
#include "whisper.h"

extern "C" {

/**
 * Whisper context 초기화
 * @JvmStatic을 사용하면 $Companion이 함수명에서 제거됨
 */
JNIEXPORT jlong JNICALL
Java_com_sajaguys_phishing_platform_stt_WhisperContext_initContext(
        JNIEnv *env,
        jclass clazz,
        jstring model_path) {
    
    const char *model_path_str = env->GetStringUTFChars(model_path, nullptr);
    LOGI("Initializing Whisper context with model: %s", model_path_str);
    
    // Whisper context 파라미터 설정
    struct whisper_context_params cparams = whisper_context_default_params();
    cparams.use_gpu = false; // Android에서는 CPU 사용
    
    // 모델 로드
    struct whisper_context *ctx = whisper_init_from_file_with_params(model_path_str, cparams);
    
    env->ReleaseStringUTFChars(model_path, model_path_str);
    
    if (ctx == nullptr) {
        LOGE("Failed to initialize Whisper context");
        return 0L;
    }
    
    LOGI("Whisper context initialized successfully");
    return reinterpret_cast<jlong>(ctx);
}

/**
 * Whisper context 해제
 * @JvmStatic을 사용하면 $Companion이 함수명에서 제거됨
 */
JNIEXPORT void JNICALL
Java_com_sajaguys_phishing_platform_stt_WhisperContext_freeContext(
        JNIEnv *env,
        jclass clazz,
        jlong context_ptr) {
    
    if (context_ptr == 0) {
        LOGE("Context pointer is null");
        return;
    }
    
    LOGI("Freeing Whisper context");
    
    struct whisper_context *ctx = reinterpret_cast<struct whisper_context *>(context_ptr);
    whisper_free(ctx);
}

/**
 * WAV 파일에서 PCM 데이터를 추출하는 헬퍼 함수
 * 16kHz mono 16bit PCM 형식을 float 배열로 변환
 */
bool read_wav(const char* fname, std::vector<float>& pcmf32, unsigned int& sample_rate) {
    std::ifstream file(fname, std::ios::binary);
    if (!file.is_open()) {
        LOGE("Failed to open WAV file: %s", fname);
        return false;
    }
    
    // WAV 헤더 읽기 (44 bytes)
    char header[44];
    file.read(header, 44);
    
    if (strncmp(header, "RIFF", 4) != 0 || strncmp(header + 8, "WAVE", 4) != 0) {
        LOGE("Invalid WAV file format");
        return false;
    }
    
    // 샘플레이트 추출 (byte 24-27)
    sample_rate = *reinterpret_cast<unsigned int*>(header + 24);
    LOGI("Sample rate: %u Hz", sample_rate);
    
    // 채널 수 (byte 22-23)
    unsigned short channels = *reinterpret_cast<unsigned short*>(header + 22);
    
    // Bits per sample (byte 34-35)
    unsigned short bits_per_sample = *reinterpret_cast<unsigned short*>(header + 34);
    
    LOGI("Channels: %d, Bits per sample: %d", channels, bits_per_sample);
    
    // PCM 데이터 읽기
    std::vector<short> pcm16;
    short sample;
    while (file.read(reinterpret_cast<char*>(&sample), sizeof(short))) {
        pcm16.push_back(sample);
    }
    
    // 16bit PCM을 float로 변환 (-1.0 ~ 1.0)
    pcmf32.resize(pcm16.size());
    for (size_t i = 0; i < pcm16.size(); ++i) {
        pcmf32[i] = static_cast<float>(pcm16[i]) / 32768.0f;
    }
    
    LOGI("Loaded %zu samples from WAV file", pcmf32.size());
    return true;
}

/**
 * 오디오 파일 변환
 * @JvmStatic을 사용하면 $Companion이 함수명에서 제거됨
 */
JNIEXPORT jstring JNICALL
Java_com_sajaguys_phishing_platform_stt_WhisperContext_transcribeData(
        JNIEnv *env,
        jclass clazz,
        jlong context_ptr,
        jstring audio_path) {
    
    if (context_ptr == 0) {
        LOGE("Context pointer is null");
        return env->NewStringUTF("");
    }
    
    const char *audio_path_str = env->GetStringUTFChars(audio_path, nullptr);
    LOGI("Transcribing audio file: %s", audio_path_str);
    
    struct whisper_context *ctx = reinterpret_cast<struct whisper_context *>(context_ptr);
    
    // WAV 파일 로드
    std::vector<float> pcm_data;
    unsigned int sample_rate = 0;
    
    if (!read_wav(audio_path_str, pcm_data, sample_rate)) {
        LOGE("Failed to read WAV file");
        env->ReleaseStringUTFChars(audio_path, audio_path_str);
        return env->NewStringUTF("");
    }
    
    // 오디오 데이터 통계 (디버깅용)
    if (!pcm_data.empty()) {
        float min_val = *std::min_element(pcm_data.begin(), pcm_data.end());
        float max_val = *std::max_element(pcm_data.begin(), pcm_data.end());
        float sum = std::accumulate(pcm_data.begin(), pcm_data.end(), 0.0f);
        float avg = sum / pcm_data.size();
        LOGI("Audio stats - samples: %zu, min: %.3f, max: %.3f, avg: %.3f", 
             pcm_data.size(), min_val, max_val, avg);
        
        // 데이터가 거의 0이면 경고
        if (std::abs(max_val) < 0.001f && std::abs(min_val) < 0.001f) {
            LOGW("⚠️ Audio seems to be silent or very quiet!");
        }
    } else {
        LOGE("PCM data is empty!");
        env->ReleaseStringUTFChars(audio_path, audio_path_str);
        return env->NewStringUTF("");
    }
    
    // 16kHz가 아니면 리샘플링 (다운샘플링)
    if (sample_rate != 16000) {
        LOGI("Resampling from %u Hz to 16000 Hz", sample_rate);
        
        std::vector<float> resampled;
        const float ratio = (float)sample_rate / 16000.0f;
        const size_t new_size = (size_t)(pcm_data.size() / ratio);
        resampled.reserve(new_size);
        
        // 간단한 선형 보간 다운샘플링
        for (size_t i = 0; i < new_size; ++i) {
            const float src_idx = i * ratio;
            const size_t idx0 = (size_t)src_idx;
            const size_t idx1 = std::min(idx0 + 1, pcm_data.size() - 1);
            const float t = src_idx - idx0;
            resampled.push_back(pcm_data[idx0] * (1.0f - t) + pcm_data[idx1] * t);
        }
        
        pcm_data = std::move(resampled);
        sample_rate = 16000;
        
        LOGI("Resampled to %zu samples at 16kHz", pcm_data.size());
        
        // 리샘플링 후 통계
        float min_val = *std::min_element(pcm_data.begin(), pcm_data.end());
        float max_val = *std::max_element(pcm_data.begin(), pcm_data.end());
        LOGI("After resample - min: %.3f, max: %.3f", min_val, max_val);
    }
    
    // 오디오 길이 계산
    const float duration_sec = (float)pcm_data.size() / 16000.0f;
    LOGI("Audio duration: %.1f seconds (%zu samples)", duration_sec, pcm_data.size());
    
    // Whisper 파라미터 설정 (성능 최적화)
    struct whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    
    // 언어 설정
    params.language = "ko";              // 한국어
    params.translate = false;            // 번역 안함
    
    // Hallucination 방지 (매우 중요!)
    params.suppress_blank = true;        // 빈 출력 억제
    params.entropy_thold = 2.4f;         // 엔트로피 임계값 (반복 패턴 필터링)
    params.logprob_thold = -1.0f;        // 로그 확률 임계값 (낮은 확률 토큰 필터)
    
    // 한국어 컨텍스트 힌트 제공
    params.initial_prompt = "안녕하세요. 한국어로 말하고 있습니다.";  // 한국어 힌트
    
    LOGI("Hallucination prevention - suppress_blank=%d, entropy_thold=%.1f, logprob_thold=%.1f", 
         params.suppress_blank, params.entropy_thold, params.logprob_thold);
    
    // 성능 최적화 (핵심!)
    // 동적 스레드 수 (CPU 코어 수에 맞춤, 최대 8)
    const int n_processors = (int)sysconf(_SC_NPROCESSORS_ONLN);
    params.n_threads = n_processors > 8 ? 8 : n_processors;
    LOGI("Using %d threads (available: %d)", params.n_threads, n_processors);
    
    params.strategy = WHISPER_SAMPLING_GREEDY;  // Greedy (beam_size=1)
    params.greedy.best_of = 1;           // Greedy best_of = 1
    params.beam_search.beam_size = 1;    // Beam search 사용 안함
    params.audio_ctx = 0;                // 0 = 전체 오디오 길이 사용 (긴 오디오 완전 처리!)
    
    // 타임스탬프 계산 (세그먼트 분할을 위해 필요!)
    params.no_timestamps = false;        // 타임스탬프 사용 (세그먼트 분할 필수)
    params.token_timestamps = false;     // 토큰별 타임스탬프는 끄기
    params.print_timestamps = false;
    
    // 컨텍스트 사용 (긴 오디오에서 중요!)
    params.no_context = false;           // 이전 컨텍스트 사용 (연속성 보장)
    params.single_segment = false;       // 세그먼트 분할 허용 (긴 오디오 필수!)
    
    // 온도/샘플링 최적화
    params.temperature = 0.0f;           // Greedy decoding (가장 빠름)
    params.temperature_inc = 0.0f;
    params.max_len = 0;                  // 길이 제한 없음 (0 = 무제한)
    
    // 불필요한 출력 끄기
    params.print_progress = false;
    params.print_realtime = false;
    params.print_special = false;
    
    // 오프셋 설정 (단일 파일이므로 0)
    params.offset_ms = 0;
    params.duration_ms = 0;              // 전체 오디오
    
    // 변환 실행
    LOGI("Starting transcription...");
    if (whisper_full(ctx, params, pcm_data.data(), pcm_data.size()) != 0) {
        LOGE("Failed to transcribe audio");
        env->ReleaseStringUTFChars(audio_path, audio_path_str);
        return env->NewStringUTF("");
    }
    
    // 결과 텍스트 추출
    std::string result;
    const int n_segments = whisper_full_n_segments(ctx);
    LOGI("Number of segments: %d", n_segments);
    
    for (int i = 0; i < n_segments; ++i) {
        const char *text = whisper_full_get_segment_text(ctx, i);
        const int64_t t0 = whisper_full_get_segment_t0(ctx, i);
        const int64_t t1 = whisper_full_get_segment_t1(ctx, i);
        
        LOGI("Segment %d [%lld -> %lld]: %s", i, (long long)t0, (long long)t1, text ? text : "(null)");
        
        if (text != nullptr && strlen(text) > 0) {
            result += text;
            if (i < n_segments - 1) {
                result += " "; // 세그먼트 사이에 공백 추가
            }
        }
    }
    
    LOGI("Total result length: %zu characters", result.size());
    
    env->ReleaseStringUTFChars(audio_path, audio_path_str);
    
    LOGI("Transcription completed (length=%zu)", result.size());
    
    // 안전한 UTF-8 반환 (NewStringUTF 크래시 방지)
    // 바이트 배열로 전달 후 Java에서 UTF-8 디코드
    jbyteArray bytes = env->NewByteArray((jsize)result.size());
    if (bytes == nullptr) {
        LOGE("Failed to allocate byte array for result");
        return env->NewStringUTF(""); // 빈 문자열 반환
    }
    
    env->SetByteArrayRegion(bytes, 0, (jsize)result.size(),
                            reinterpret_cast<const jbyte*>(result.data()));
    
    // String(byte[], charset) 생성자 호출
    jclass stringCls = env->FindClass("java/lang/String");
    jmethodID ctor = env->GetMethodID(stringCls, "<init>", "([BLjava/lang/String;)V");
    jstring utf8 = env->NewStringUTF("UTF-8");
    jstring jres = (jstring) env->NewObject(stringCls, ctor, bytes, utf8);
    
    // Local refs 정리 (메모리 누수 방지)
    env->DeleteLocalRef(bytes);
    env->DeleteLocalRef(utf8);
    env->DeleteLocalRef(stringCls);
    
    return jres;
}

} // extern "C"

