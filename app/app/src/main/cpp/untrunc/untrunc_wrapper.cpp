// C-style wrapper for untrunc library
// This file will be compiled into libuntrunc.so and exports C functions
// that can be called from JNI without including untrunc headers

// Android NDK compatibility: include this FIRST
#include "android_compat.h"
#include "mp4.h"
#include "log.h"

#include <cstring>

extern "C" {

/**
 * C-style wrapper for untrunc repair function
 * This allows JNI to call untrunc without including C++ headers
 */
int untrunc_repair(
    const char* reference_file,
    const char* broken_file,
    const char* output_file) {
    
    try {
        Mp4 mp4;
        mp4.open(std::string(reference_file));
        
        // Try multiple strategies
        Mp4::MdatStrategy strategies[] = {
            Mp4::FIRST,
            Mp4::SAME,
            Mp4::SEARCH,
            Mp4::LAST
        };
        
        bool success = false;
        for (int i = 0; i < 4; i++) {
            success = mp4.repair(std::string(broken_file), strategies[i], -1, true, false);
            if (success) break;
        }
        
        if (!success) {
            return -1;
        }
        
        bool save_success = mp4.saveVideo(std::string(output_file));
        if (!save_success) {
            return -1;
        }
        
        return 0;
    } catch (...) {
        return -1;
    }
}

} // extern "C"

