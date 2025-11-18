// Android NDK의 JNI 헤더를 직접 포함 (untrunc/libav/libavcodec/jni.h와 충돌 방지)
// untrunc/libav/libavcodec/jni.h가 Android NDK의 jni.h를 가리고 있어서
// 명시적으로 시스템 헤더 경로를 우선하도록 설정
// CMake에서 -isystem${JNI_INCLUDE_DIR} 플래그가 추가되어 있음

// 시스템 헤더를 먼저 포함하도록 순서 조정
#include <android/log.h>
#include <utility>

// JNI 헤더는 시스템 경로에서 찾도록 함
// untrunc/libav/libavcodec/jni.h와 충돌 방지를 위해
// 컴파일러 플래그로 -isystem${JNI_INCLUDE_DIR}가 설정되어 있음
#ifdef __ANDROID__
    // Android NDK의 jni.h를 명시적으로 포함
    #include <jni.h>
#else
    #include <jni.h>
#endif

extern "C" {
int untrunc_repair(
    const char* reference_file,
    const char* broken_file,
    const char* output_file);
}

namespace {

constexpr const char* kTag = "UntruncJNI";

#define LOGI(...) __android_log_print(ANDROID_LOG_INFO,  kTag, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN,  kTag, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, kTag, __VA_ARGS__)

class ScopedUtfChars {
public:
    ScopedUtfChars(JNIEnv* env, jstring value)
        : env_(env), jstr_(value), chars_(nullptr) {
        if (env_ && jstr_) {
            chars_ = env_->GetStringUTFChars(jstr_, nullptr);
        }
    }

    ScopedUtfChars(const ScopedUtfChars&) = delete;
    ScopedUtfChars& operator=(const ScopedUtfChars&) = delete;

    ScopedUtfChars(ScopedUtfChars&& other) noexcept
        : env_(other.env_), jstr_(other.jstr_), chars_(other.chars_) {
        other.env_ = nullptr;
        other.jstr_ = nullptr;
        other.chars_ = nullptr;
    }

    ScopedUtfChars& operator=(ScopedUtfChars&& other) noexcept {
        if (this != &other) {
            release();
            env_ = other.env_;
            jstr_ = other.jstr_;
            chars_ = other.chars_;
            other.env_ = nullptr;
            other.jstr_ = nullptr;
            other.chars_ = nullptr;
        }
        return *this;
    }

    ~ScopedUtfChars() {
        release();
    }

    const char* get() const { return chars_; }
    bool valid() const { return chars_ != nullptr; }

private:
    void release() {
        if (env_ && jstr_ && chars_) {
            env_->ReleaseStringUTFChars(jstr_, chars_);
        }
        env_ = nullptr;
        jstr_ = nullptr;
        chars_ = nullptr;
    }

    JNIEnv* env_;
    jstring jstr_;
    const char* chars_;
};

}  // namespace

extern "C"
JNIEXPORT jint JNICALL
Java_com_sajaguys_phishing_platform_call_UntruncContext_repairRecordingNative(
    JNIEnv* env,
    jobject /* thiz */,
    jstring referenceFile,
    jstring brokenFile,
    jstring outputFile) {

    if (!referenceFile || !brokenFile || !outputFile) {
        LOGE("repairRecordingNative: 입력 파라미터 중 null 발견 (ref=%p, broken=%p, out=%p)",
             referenceFile, brokenFile, outputFile);
        return -1;
    }

    ScopedUtfChars ref(env, referenceFile);
    ScopedUtfChars broken(env, brokenFile);
    ScopedUtfChars out(env, outputFile);

    if (!ref.valid() || !broken.valid() || !out.valid()) {
        LOGE("repairRecordingNative: UTF-8 변환 실패 (ref=%d, broken=%d, out=%d)",
             ref.valid(), broken.valid(), out.valid());
        return -1;
    }

    LOGI("repairRecordingNative 시작");
    LOGI("  - reference: %s", ref.get());
    LOGI("  - broken   : %s", broken.get());
    LOGI("  - output   : %s", out.get());

    jint result = -1;
    try {
        result = static_cast<jint>(
            untrunc_repair(ref.get(), broken.get(), out.get()));
    } catch (...) {
        LOGE("repairRecordingNative: untrunc_repair 호출 중 예외 발생");
        result = -1;
    }

    if (result == 0) {
        LOGI("repairRecordingNative: ✅ 성공");
    } else {
        LOGW("repairRecordingNative: ❌ 실패 (code=%d)", result);
    }

    return result;
}

