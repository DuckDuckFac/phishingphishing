// Android NDK compatibility header
// This must be included FIRST in all untrunc source files to avoid
// C++ standard library header conflicts with time.h

#ifndef ANDROID_COMPAT_H
#define ANDROID_COMPAT_H

// Android NDK compatibility definitions - must be defined BEFORE including headers
#ifdef __ANDROID__
    // Ensure POSIX features are available
    #ifndef _POSIX_C_SOURCE
        #define _POSIX_C_SOURCE 200809L
    #endif
    #ifndef _GNU_SOURCE
        #define _GNU_SOURCE
    #endif
    #ifndef _DEFAULT_SOURCE
        #define _DEFAULT_SOURCE
    #endif
    #ifndef _POSIX_TIMERS
        #define _POSIX_TIMERS 1
    #endif
#endif

// Include time.h FIRST before any C++ headers
// This prevents tm struct conflicts with C++ standard library
#include "system_time_compat.h"

#ifdef __ANDROID__
    // Declare nanosleep if not available
    #include <unistd.h>
    #include <errno.h>
    // Ensure timespec is defined
    #ifndef _STRUCT_TIMESPEC
        struct timespec {
            time_t tv_sec;
            long tv_nsec;
        };
    #endif
    // Declare nanosleep explicitly for Android
    extern "C" int nanosleep(const struct timespec *req, struct timespec *rem);
#endif

// Do NOT include <ctime> here - it causes conflicts
// Individual files should include <ctime> if needed, but after this header

#endif // ANDROID_COMPAT_H

