#include <jni.h>
#include <android/log.h>

#define LOG_TAG "UntruncJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

// Forward declaration of C-style wrapper function from libuntrunc.so
extern "C" {
    int untrunc_repair(
        const char* reference_file,
        const char* broken_file,
        const char* output_file);
}

extern "C" {

/**
 * 녹음 파일 복구
 * Calls the C-style wrapper function from libuntrunc.so
 */
JNIEXPORT jint JNICALL
Java_com_sajaguys_phishing_platform_call_UntruncContext_repairRecordingNative(
        JNIEnv *env,
        jclass clazz,
        jstring referenceFile,
        jstring brokenFile,
        jstring outputFile) {
    
    const char *ref_path = env->GetStringUTFChars(referenceFile, nullptr);
    const char *broken_path = env->GetStringUTFChars(brokenFile, nullptr);
    const char *output_path = env->GetStringUTFChars(outputFile, nullptr);
    
    LOGI("Starting repair: reference=%s, broken=%s, output=%s", 
         ref_path, broken_path, output_path);
    
    // Call the C-style wrapper function from libuntrunc.so
    int result = untrunc_repair(ref_path, broken_path, output_path);
    
    if (result == 0) {
        LOGI("Repair completed successfully: %s", output_path);
    } else {
        LOGE("Repair failed");
    }
    
    env->ReleaseStringUTFChars(referenceFile, ref_path);
    env->ReleaseStringUTFChars(brokenFile, broken_path);
    env->ReleaseStringUTFChars(outputFile, output_path);
    
    return result;
}

} // extern "C"
