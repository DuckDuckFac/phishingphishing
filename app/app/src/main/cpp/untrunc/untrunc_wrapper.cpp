// C-style wrapper for untrunc library
// This file will be compiled into libuntrunc.so and exports C functions
// that can be called from JNI without including untrunc headers

// Android NDK compatibility: include this FIRST
// #include "android_compat.h" // Not needed for Linux
#include "mp4.h"
#include "log.h"

#include <cstring>
#if defined(__ANDROID__)
#include <android/log.h>
#define UNTRUNC_LOG_TAG "UntruncNativeRaw"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, UNTRUNC_LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, UNTRUNC_LOG_TAG, __VA_ARGS__)
#else
#define LOGI(...)
#define LOGE(...)
#endif

extern "C" {

/**
 * C-style wrapper for untrunc repair function
 * This allows JNI to call untrunc without including C++ headers
 */
int untrunc_repair(
    const char* reference_file,
    const char* broken_file,
    const char* output_file) {
    
    // 입력 검증
    if (!reference_file || !broken_file || !output_file) {
        LOGE("untrunc_repair: null parameter detected (ref=%p, broken=%p, out=%p)",
             reference_file, broken_file, output_file);
        return -1;
    }
    
    try {
        LOGI("=== untrunc_repair START ===");
        LOGI("  reference: %s", reference_file);
        LOGI("  broken: %s", broken_file);
        LOGI("  output: %s", output_file);

        Mp4 mp4;
        
        // 레퍼런스 파일 열기
        LOGI("Opening reference file...");
        try {
            mp4.open(std::string(reference_file));
            LOGI("Reference file opened successfully");
        } catch (const std::string& e) {
            LOGE("Failed to open reference file: %s", e.c_str());
            return -1;
        } catch (const char* e) {
            LOGE("Failed to open reference file: %s", e);
            return -1;
        } catch (const std::exception& ex) {
            LOGE("Exception opening reference: %s", ex.what());
            return -1;
        }
        
        // Try multiple strategies
        Mp4::MdatStrategy strategies[] = {
            Mp4::FIRST,
            Mp4::SAME,
            Mp4::SEARCH,
            Mp4::LAST
        };
        
        bool success = false;
        for (int i = 0; i < 4; i++) {
            LOGI("Trying repair strategy %d...", i);
            try {
                success = mp4.repair(std::string(broken_file), strategies[i], -1, true, false);
                LOGI("Strategy %d result: %s", i, success ? "SUCCESS" : "FAILED");
                if (success) {
                    LOGI("Repair succeeded with strategy %d", i);
                    break;
                }
            } catch (const std::string& e) {
                LOGE("Strategy %d threw string exception: %s", i, e.c_str());
            } catch (const char* e) {
                LOGE("Strategy %d threw char* exception: %s", i, e);
            } catch (const std::exception& ex) {
                LOGE("Strategy %d threw exception: %s", i, ex.what());
            } catch (...) {
                LOGE("Strategy %d threw unknown exception", i);
            }
        }
        
        if (!success) {
            LOGE("All repair strategies failed");
            return -1;
        }
        
        // 결과 저장
        LOGI("Saving repaired video...");
        bool save_success = false;
        try {
            save_success = mp4.saveVideo(std::string(output_file));
            LOGI("saveVideo result: %s", save_success ? "SUCCESS" : "FAILED");
        } catch (const std::string& e) {
            LOGE("saveVideo threw string exception: %s", e.c_str());
            return -1;
        } catch (const char* e) {
            LOGE("saveVideo threw char* exception: %s", e);
            return -1;
        } catch (const std::exception& ex) {
            LOGE("saveVideo threw exception: %s", ex.what());
            return -1;
        }
        
        if (!save_success) {
            LOGE("saveVideo returned false");
            return -1;
        }
        
        LOGI("=== untrunc_repair SUCCESS ===");
        return 0;
        
    } catch (const std::string& e) {
        LOGE("untrunc_repair threw string exception: %s", e.c_str());
        return -1;
    } catch (const char* e) {
        LOGE("untrunc_repair threw char* exception: %s", e);
        return -1;
    } catch (const std::exception& ex) {
        LOGE("untrunc_repair threw exception: %s", ex.what());
        return -1;
    } catch (...) {
        LOGE("untrunc_repair threw unknown exception");
        return -1;
    }
}

} // extern "C"

