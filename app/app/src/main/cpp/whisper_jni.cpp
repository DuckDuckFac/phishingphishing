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
 * WAV 정보 구조체
 */
struct WavInfo {
    uint32_t sample_rate = 0;
    uint16_t channels = 0;
    std::vector<float> pcmf32; // mono
};

/**
 * WAV 파일 엄격 파싱 (data 청크만, 스테레오→모노 다운믹스)
 * 16-bit PCM, 1/2채널 지원
 */
static bool read_wav_strict(const char* path, WavInfo& out) {
    std::ifstream f(path, std::ios::binary);
    if (!f) {
        LOGE("Failed to open WAV file: %s", path);
        return false;
    }
    
    auto rd32 = [&](uint32_t& v) { f.read((char*)&v, 4); return (bool)f; };
    auto rd16 = [&](uint16_t& v) { f.read((char*)&v, 2); return (bool)f; };
    
    // RIFF 헤더
    char riff[4];
    f.read(riff, 4);
    if (strncmp(riff, "RIFF", 4) != 0) {
        LOGE("Not a RIFF file");
        return false;
    }
    uint32_t riff_size;
    rd32(riff_size);
    
    char wave[4];
    f.read(wave, 4);
    if (strncmp(wave, "WAVE", 4) != 0) {
        LOGE("Not a WAVE file");
        return false;
    }
    
    uint16_t audio_format = 0, bps = 0;
    
    // 청크 순회
    while (f) {
        char id[4];
        if (!f.read(id, 4)) return false;
        uint32_t sz = 0;
        if (!rd32(sz)) return false;
        
        if (strncmp(id, "fmt ", 4) == 0) {
            // fmt 청크
            rd16(audio_format);        // 1 = PCM
            rd16(out.channels);
            rd32(out.sample_rate);
            uint32_t byte_rate;
            rd32(byte_rate);
            uint16_t block_align;
            rd16(block_align);
            rd16(bps);
            if (sz > 16) f.seekg(sz - 16, std::ios::cur); // 추가 데이터 스킵
            
            LOGI("WAV fmt - format=%d, channels=%d, rate=%u, bps=%d", 
                 audio_format, out.channels, out.sample_rate, bps);
            
        } else if (strncmp(id, "data", 4) == 0) {
            // data 청크 (실제 오디오 데이터)
            if (audio_format != 1 || bps != 16) {
                LOGE("Unsupported WAV format (fmt=%d, bps=%d)", audio_format, bps);
                return false;
            }
            
            std::vector<int16_t> pcm16(sz / 2);
            f.read((char*)pcm16.data(), sz);
            
            LOGI("Read %zu samples from data chunk", pcm16.size());
            
            if (out.channels == 1) {
                // Mono
                out.pcmf32.resize(pcm16.size());
                for (size_t i = 0; i < pcm16.size(); ++i) {
                    out.pcmf32[i] = pcm16[i] / 32768.f;
                }
                LOGI("Mono: %zu frames", out.pcmf32.size());
                
            } else if (out.channels == 2) {
                // Stereo → Mono 다운믹스
                size_t frames = pcm16.size() / 2;
                out.pcmf32.resize(frames);
                for (size_t i = 0; i < frames; ++i) {
                    int16_t L = pcm16[2 * i];
                    int16_t R = pcm16[2 * i + 1];
                    out.pcmf32[i] = (L + R) / (2.f * 32768.f);
                }
                LOGI("Stereo → Mono downmix: %zu frames", frames);
                
            } else {
                LOGE("Unsupported channel count: %d", out.channels);
                return false;
            }
            
            return true; // data 청크 읽었으면 종료
            
        } else {
            // 다른 청크(LIST, fact 등) 스킵
            LOGI("Skipping chunk: %.4s (%u bytes)", id, sz);
            f.seekg(sz, std::ios::cur);
        }
    }
    
    LOGE("No data chunk found");
    return false;
}

/**
 * 선형 보간 리샘플 (1채널)
 */
static void resample_linear_1ch(const std::vector<float>& in, uint32_t in_hz,
                                std::vector<float>& out, uint32_t out_hz = 16000) {
    if (in_hz == out_hz) {
        out = in;
        return;
    }
    
    double ratio = double(out_hz) / double(in_hz);
    out.resize(size_t(in.size() * ratio));
    
    for (size_t i = 0; i < out.size(); ++i) {
        double src = i / ratio;
        size_t i0 = (size_t)src;
        size_t i1 = std::min(i0 + 1, in.size() - 1);
        double t = src - i0;
        out[i] = float((1.0 - t) * in[i0] + t * in[i1]);
    }
    
    LOGI("Resampled: %zu → %zu samples (%.1f → %.1f kHz)", 
         in.size(), out.size(), in_hz/1000.0, out_hz/1000.0);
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
    
    // WAV 파일 로드 (엄격 파싱 + 스테레오→모노)
    WavInfo wav;
    if (!read_wav_strict(audio_path_str, wav)) {
        LOGE("Failed to read WAV file");
        env->ReleaseStringUTFChars(audio_path, audio_path_str);
        return env->NewStringUTF("");
    }
    
    std::vector<float> pcm_data = std::move(wav.pcmf32);
    uint32_t sample_rate = wav.sample_rate;
    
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
    
    // 16kHz로 리샘플링 (업/다운 모두 지원)
    if (sample_rate != 16000) {
        std::vector<float> pcm16k;
        resample_linear_1ch(pcm_data, sample_rate, pcm16k, 16000);
        pcm_data = std::move(pcm16k);
        sample_rate = 16000;
    }
    
    // Peak 정규화 (저음량 환각 방지)
    {
        float peak = 0.0f;
        for (float v : pcm_data) {
            peak = std::max(peak, std::abs(v));
        }
        
        if (peak > 0.0f && peak < 0.2f) {
            // 너무 작은 경우만 증폭
            float gain = 0.9f / peak;
            for (auto &v : pcm_data) {
                v = std::max(-1.0f, std::min(1.0f, v * gain));
            }
            LOGI("Applied peak normalization, gain=%.2f (peak was %.3f)", gain, peak);
        } else {
            LOGI("Peak normalization skipped, peak=%.3f", peak);
        }
    }
    
    // 오디오 길이 계산
    const float duration_sec = (float)pcm_data.size() / 16000.0f;
    LOGI("Audio duration: %.1f seconds (%zu samples)", duration_sec, pcm_data.size());
    
    // Whisper 파라미터 설정 (성능 최적화)
    struct whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    
    // 언어 설정
    params.language = "ko";              // 한국어
    params.translate = false;            // 번역 안함
    
    // Hallucination 방지 (매우 중요!) - 강화된 설정
    params.suppress_blank = true;        // 빈 출력 억제
    params.entropy_thold = 2.8f;         // 엔트로피 임계값 강화 (2.4→2.8, 반복 패턴 차단)
    params.logprob_thold = -0.8f;        // 로그 확률 임계값 강화 (-1.0→-0.8, 저확률 토큰 컷)
    params.no_speech_thold = 0.8f;       // 무음 판단 강화 (0.6→0.8, 무음 환각 방지)
    
    // 한국어 컨텍스트 힌트 (짧게)
    params.initial_prompt = "한국어";
    
    LOGI("Hallucination prevention - suppress_blank=%d, entropy_thold=%.1f, logprob_thold=%.1f, no_speech_thold=%.1f", 
         params.suppress_blank, params.entropy_thold, params.logprob_thold, params.no_speech_thold);
    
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
    
    // 컨텍스트 리셋 (패턴 고착 방지 - 핵심!)
    params.no_context = true;            // 이전 컨텍스트 사용 안함 (패턴-락 차단)
    params.single_segment = false;       // 세그먼트 분할 허용 (긴 오디오 필수!)
    
    // 온도/샘플링 최적화 (디코딩 유연성 확보)
    params.temperature = 0.2f;           // 약간의 랜덤성 (패턴 고착 방지)
    params.temperature_inc = 0.2f;       // 실패 시 온도 올리며 재시도
    params.max_len = 0;                  // 길이 제한 없음 (0 = 무제한)
    
    // 불필요한 출력 끄기
    params.print_progress = false;
    params.print_realtime = false;
    params.print_special = false;
    
    // 오프셋 설정 (단일 파일이므로 0)
    params.offset_ms = 0;
    params.duration_ms = 0;              // 전체 오디오
    
    // 변환 실행
    LOGI("Starting transcription with optimized parameters...");
    if (whisper_full(ctx, params, pcm_data.data(), pcm_data.size()) != 0) {
        LOGE("Failed to transcribe audio");
        env->ReleaseStringUTFChars(audio_path, audio_path_str);
        return env->NewStringUTF("");
    }
    
    // 결과 텍스트 추출
    std::string result;
    const int n_segments = whisper_full_n_segments(ctx);
    LOGI("Number of segments: %d", n_segments);
    
    std::string last_segment_text = "";
    int repeated_count = 0;
    
    for (int i = 0; i < n_segments; ++i) {
        const char *text = whisper_full_get_segment_text(ctx, i);
        const int64_t t0 = whisper_full_get_segment_t0(ctx, i);
        const int64_t t1 = whisper_full_get_segment_t1(ctx, i);
        
        LOGI("Segment %d [%lld -> %lld]: %s", i, (long long)t0, (long long)t1, text ? text : "(null)");
        
        if (text != nullptr && strlen(text) > 0) {
            std::string segment_text(text);
            
            // 공백 trim (앞뒤)
            size_t start = segment_text.find_first_not_of(" \t\n\r");
            size_t end = segment_text.find_last_not_of(" \t\n\r");
            std::string trimmed;
            if (start != std::string::npos && end != std::string::npos) {
                trimmed = segment_text.substr(start, end - start + 1);
            } else {
                trimmed = segment_text;
            }
            
            // Hallucination 필터링
            bool should_skip = false;
            
            // 1. 의미 없는 패턴 먼저 체크
            // 1-1. "(끝)" 명시적 필터링 (최우선!)
            if (trimmed == "(끝)" || trimmed == "[끝]" || trimmed == "끝") {
                LOGW("⚠️ Skipping end marker: '%s' (trimmed: '%s')", text, trimmed.c_str());
                should_skip = true;
            }
            // 1-2. 괄호로 둘러싸인 짧은 텍스트
            else if (trimmed.length() >= 2 && trimmed.length() <= 15) {
                if ((trimmed[0] == '(' && trimmed[trimmed.length()-1] == ')') ||
                    (trimmed[0] == '[' && trimmed[trimmed.length()-1] == ']')) {
                    LOGW("⚠️ Skipping meaningless pattern: '%s' (trimmed: '%s')", text, trimmed.c_str());
                    should_skip = true;
                }
                // 자주 나오는 hallucination 패턴
                else if (trimmed == "Thank you." || 
                         trimmed == "감사합니다." ||
                         trimmed == "." ||
                         trimmed.empty()) {
                    LOGW("⚠️ Skipping common hallucination: '%s' (trimmed: '%s')", text, trimmed.c_str());
                    should_skip = true;
                }
            }
            
            // 2. 짧은 텍스트 반복 체크 (3회 이상)
            if (!should_skip && segment_text.length() <= 10) {
                if (segment_text == last_segment_text) {
                    repeated_count++;
                    LOGI("   → Repeated: count=%d", repeated_count);
                    if (repeated_count >= 2) {  // 2번째 반복부터 필터링 (즉, 동일 텍스트 3개 중 2개 제거)
                        LOGW("⚠️ Skipping repeated segment: '%s' (count=%d)", text, repeated_count);
                        should_skip = true;
                    }
                } else {
                    repeated_count = 0;
                }
            }
            
            // 3. 필터링되지 않았으면 결과에 추가
            if (!should_skip) {
                result += segment_text;
                result += " ";  // 모든 세그먼트 사이에 공백
            }
            
            // 반복 체크를 위해 마지막 텍스트 항상 업데이트
            last_segment_text = segment_text;
        }
    }
    
    // 마지막 공백 제거
    if (!result.empty() && result.back() == ' ') {
        result.pop_back();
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

