cmake_minimum_required(VERSION 3.22.1)

project("whisper.cpp")

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# ---- (1) gold 완전 제거 + lld 강제 (최상단, 어떤 서브디렉토리 추가 전에!) ----
foreach(flags_var
        CMAKE_EXE_LINKER_FLAGS_INIT CMAKE_SHARED_LINKER_FLAGS_INIT CMAKE_MODULE_LINKER_FLAGS_INIT
        CMAKE_EXE_LINKER_FLAGS      CMAKE_SHARED_LINKER_FLAGS      CMAKE_MODULE_LINKER_FLAGS)
    if(DEFINED ${flags_var})
        string(REPLACE "-fuse-ld=gold" "" ${flags_var} "${${flags_var}}")
        set(${flags_var} "${${flags_var}}" CACHE STRING "sanitized" FORCE)
    endif()
endforeach()

# CMake 3.13+ : 전체 타겟에 lld 지정 (Clang에만)
add_link_options($<$<C_COMPILER_ID:Clang>:-fuse-ld=lld>)
# 링커 공통 옵션
add_link_options(-Wl,--gc-sections -Wl,--build-id=sha1)

# whisper.cpp 경로 (app/src/main/assets/stt/whisper.cpp 사용)
set(WHISPER_LIB_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../assets/stt/whisper.cpp")

# whisper.cpp가 존재하는지 확인
if(EXISTS "${WHISPER_LIB_DIR}/include/whisper.h")
    message(STATUS "✅ Found whisper.cpp at: ${WHISPER_LIB_DIR}")
    
    # 버전 추출
    file(READ "${WHISPER_LIB_DIR}/CMakeLists.txt" MAIN_CMAKE_CONTENT)
    string(REGEX MATCH "project\\(\"whisper\\.cpp\" VERSION ([0-9]+\\.[0-9]+\\.[0-9]+)\\)" VERSION_MATCH "${MAIN_CMAKE_CONTENT}")
    if(CMAKE_MATCH_1)
        set(WHISPER_VERSION ${CMAKE_MATCH_1})
    else()
        set(WHISPER_VERSION "unknown")
    endif()
    message(STATUS "Whisper version: ${WHISPER_VERSION}")
    
    # Source files
    set(SOURCE_FILES
        ${WHISPER_LIB_DIR}/src/whisper.cpp
        ${CMAKE_CURRENT_SOURCE_DIR}/whisper_jni.cpp
    )
    
    # Android 라이브러리 찾기
    find_library(LOG_LIB log)
    find_library(ANDROID_LIB android)
    
    # ---- (2) 빌드 타입/컴파일 플래그 ----
    set(CMAKE_BUILD_TYPE Release CACHE STRING "Build type" FORCE)
    
    # 아키텍처별 최적화 플래그
    if(ANDROID_ABI STREQUAL "arm64-v8a")
        set(CMAKE_C_FLAGS_RELEASE   "-O3 -fno-finite-math-only -DNDEBUG -march=armv8.2-a+fp16+dotprod")
        set(CMAKE_CXX_FLAGS_RELEASE "-O3 -fno-finite-math-only -DNDEBUG -march=armv8.2-a+fp16+dotprod")
    elseif(ANDROID_ABI STREQUAL "x86_64")
        set(CMAKE_C_FLAGS_RELEASE   "-O3 -fno-finite-math-only -DNDEBUG -march=x86-64-v3")
        set(CMAKE_CXX_FLAGS_RELEASE "-O3 -fno-finite-math-only -DNDEBUG -march=x86-64-v3")
    else()
        set(CMAKE_C_FLAGS_RELEASE   "-O3 -fno-finite-math-only -DNDEBUG")
        set(CMAKE_CXX_FLAGS_RELEASE "-O3 -fno-finite-math-only -DNDEBUG")
    endif()
    
    # ---- (3) ggml를 add_subdirectory로 추가 (gold 캐시 제어) ----
    set(GGML_SOURCE_DIR ${WHISPER_LIB_DIR}/ggml)
    if(NOT EXISTS "${GGML_SOURCE_DIR}/CMakeLists.txt")
        message(FATAL_ERROR "ggml not found at: ${GGML_SOURCE_DIR}")
    endif()
    
    # ggml 하위 프로젝트가 gold를 넣더라도 상위에서 한 번 더 제거 (이중 안전장치)
    foreach(flags_var
            CMAKE_EXE_LINKER_FLAGS_INIT CMAKE_SHARED_LINKER_FLAGS_INIT CMAKE_MODULE_LINKER_FLAGS_INIT
            CMAKE_EXE_LINKER_FLAGS      CMAKE_SHARED_LINKER_FLAGS      CMAKE_MODULE_LINKER_FLAGS)
        if(DEFINED ${flags_var})
            string(REPLACE "-fuse-ld=gold" "" ${flags_var} "${${flags_var}}")
            set(${flags_var} "${${flags_var}}" CACHE STRING "sanitized" FORCE)
        endif()
    endforeach()
    
    # ggml 추가
    add_subdirectory(${GGML_SOURCE_DIR} ${CMAKE_BINARY_DIR}/_deps/ggml-build EXCLUDE_FROM_ALL)
    
    # ---- ggml 타겟들에서 -fuse-ld=gold 제거 + lld를 "마지막에" 강제로 추가 ----
    foreach(t IN ITEMS ggml ggml-base ggml-cpu)
        if(TARGET ${t})
            # 1) LINK_OPTIONS에서 gold 제거
            get_target_property(_link_opts ${t} LINK_OPTIONS)
            if(_link_opts)
                list(FILTER _link_opts EXCLUDE REGEX "fuse-ld=gold")
                foreach(_i RANGE 0 20)
                    string(REPLACE "-fuse-ld=gold" "" _link_opts "${_link_opts}")
                endforeach()
                set_property(TARGET ${t} PROPERTY LINK_OPTIONS "${_link_opts}")
            endif()
            
            # 2) LINK_FLAGS에서도 gold 제거 (레거시 속성)
            get_target_property(_link_flags ${t} LINK_FLAGS)
            if(_link_flags)
                foreach(_i RANGE 0 20)
                    string(REPLACE "-fuse-ld=gold" "" _link_flags "${_link_flags}")
                endforeach()
                set_property(TARGET ${t} PROPERTY LINK_FLAGS "${_link_flags}")
            endif()
            
            # 3) INTERFACE_LINK_OPTIONS에서도 gold 제거
            get_target_property(_ilink_opts ${t} INTERFACE_LINK_OPTIONS)
            if(_ilink_opts)
                list(FILTER _ilink_opts EXCLUDE REGEX "fuse-ld=gold")
                foreach(_i RANGE 0 20)
                    string(REPLACE "-fuse-ld=gold" "" _ilink_opts "${_ilink_opts}")
                endforeach()
                set_property(TARGET ${t} PROPERTY INTERFACE_LINK_OPTIONS "${_ilink_opts}")
            endif()
            
            # 4) lld를 마지막에 추가
            target_link_options(${t} PRIVATE -fuse-ld=lld)
            
            # 5) 컴파일 옵션: ffast-math 제거
            get_target_property(_opts ${t} COMPILE_OPTIONS)
            if(_opts)
                list(REMOVE_ITEM _opts "-ffast-math")
                set_property(TARGET ${t} PROPERTY COMPILE_OPTIONS "${_opts}")
            endif()
            target_compile_options(${t} PRIVATE -fno-finite-math-only)
        endif()
    endforeach()
    
    # Whisper 라이브러리 빌드
    add_library(whisper SHARED ${SOURCE_FILES})
    
    target_compile_definitions(whisper PUBLIC GGML_USE_CPU)
    target_compile_definitions(whisper PRIVATE WHISPER_VERSION="${WHISPER_VERSION}")
    
    # 헤더 경로
    target_include_directories(whisper PRIVATE
        ${WHISPER_LIB_DIR}
        ${WHISPER_LIB_DIR}/src
        ${WHISPER_LIB_DIR}/include
        ${WHISPER_LIB_DIR}/ggml/include
        ${WHISPER_LIB_DIR}/ggml/src
        ${WHISPER_LIB_DIR}/ggml/src/ggml-cpu
    )
    
    # 라이브러리 링크
    target_link_libraries(whisper ${LOG_LIB} ${ANDROID_LIB} ggml)
    
    # whisper JNI도 동일 정책 적용
    foreach(prop IN ITEMS LINK_OPTIONS LINK_FLAGS INTERFACE_LINK_OPTIONS)
        get_target_property(_val whisper ${prop})
        if(_val)
            list(FILTER _val EXCLUDE REGEX "fuse-ld=gold")
            foreach(_i RANGE 0 20)
                string(REPLACE "-fuse-ld=gold" "" _val "${_val}")
            endforeach()
            set_property(TARGET whisper PROPERTY ${prop} "${_val}")
        endif()
    endforeach()
    target_link_options(whisper PRIVATE -fuse-ld=lld)
    
    # 전역 링커 플래그 최종 정리 (마지막 안전장치)
    foreach(flags_var CMAKE_SHARED_LINKER_FLAGS CMAKE_EXE_LINKER_FLAGS CMAKE_MODULE_LINKER_FLAGS)
        if(DEFINED ${flags_var})
            foreach(_i RANGE 0 20)
                string(REPLACE "-fuse-ld=gold" "" ${flags_var} "${${flags_var}}")
            endforeach()
        endif()
    endforeach()
    
    message(STATUS "✅ Whisper JNI build configured successfully")
else()
    message(WARNING "⚠️  whisper.cpp not found at: ${WHISPER_LIB_DIR}")
    message(WARNING "    Please run: cd app/src/main/assets/stt && git clone https://github.com/ggerganov/whisper.cpp.git")
    
    # 더미 라이브러리 생성
    add_library(whisper SHARED whisper_jni.cpp)
    find_library(LOG_LIB log)
    target_link_libraries(whisper ${LOG_LIB})
    
    message(STATUS "⚠️  Building with dummy implementation")
endif()


# ============================================================
# 🔹 untrunc: Android용 공유 라이브러리 빌드 설정
#   - 소스 위치: ${CMAKE_CURRENT_SOURCE_DIR}/untrunc
#   - 현재는 리눅스용과 동일한 소스셋을 사용
#   - libav/*.a 는 Android NDK용으로 빌드되어 있어야 정상 링크 가능
# ============================================================

set(UNTRUNC_DIR "${CMAKE_CURRENT_LIST_DIR}/untrunc")

# untrunc JNI 래퍼 추가 (prebuilt libuntrunc.so 사용)
if(EXISTS "${CMAKE_CURRENT_SOURCE_DIR}/untrunc_jni.cpp")
    message(STATUS "✅ Found untrunc_jni.cpp")
    
    # untrunc JNI 라이브러리 빌드
    add_library(untrunc_jni SHARED
        ${CMAKE_CURRENT_SOURCE_DIR}/untrunc_jni.cpp
    )
    
    # untrunc prebuilt library 링크
    # jniLibs에 있는 prebuilt .so를 링크
    set(UNTRUNC_LIB_PATH "${CMAKE_CURRENT_SOURCE_DIR}/../jniLibs/${ANDROID_ABI}/libuntrunc.so")
    if(EXISTS "${UNTRUNC_LIB_PATH}")
        set(UNTRUNC_LIB "${UNTRUNC_LIB_PATH}")
    else()
        unset(UNTRUNC_LIB)
    endif()
    
    if(UNTRUNC_LIB)
        message(STATUS "✅ Found prebuilt libuntrunc.so at: ${UNTRUNC_LIB}")
        target_link_libraries(untrunc_jni ${UNTRUNC_LIB})
    else()
        message(WARNING "⚠️  Prebuilt libuntrunc.so not found, JNI functions may not work")
    endif()
    
    # Android 라이브러리 링크
    find_library(LOG_LIB log)
    find_library(ANDROID_LIB android)
    if(LOG_LIB AND NOT LOG_LIB STREQUAL "LOG_LIB-NOTFOUND")
        target_link_libraries(untrunc_jni ${LOG_LIB})
    endif()
    if(ANDROID_LIB AND NOT ANDROID_LIB STREQUAL "ANDROID_LIB-NOTFOUND")
        target_link_libraries(untrunc_jni ${ANDROID_LIB})
    endif()
    
    # 헤더 경로
    # Note: untrunc_jni는 untrunc 헤더를 포함하지 않으므로 untrunc 디렉토리를 include할 필요 없음
    # untrunc 디렉토리에 jni.h가 있을 경우 충돌할 수 있으므로 제거
    target_include_directories(untrunc_jni PRIVATE
        ${CMAKE_CURRENT_SOURCE_DIR}
    )
    
    # 컴파일 옵션
    # Note: untrunc_jni는 untrunc 헤더를 포함하지 않으므로 POSIX 매크로 정의 불필요
    # jni.h를 포함하기 전에 이러한 매크로를 정의하면 jni.h의 포함에 문제가 발생할 수 있음
    # target_compile_definitions(untrunc_jni PRIVATE
    #     _FILE_OFFSET_BITS=64
    #     _POSIX_C_SOURCE=200809L
    #     _GNU_SOURCE
    #     _DEFAULT_SOURCE
    # )
    
    # Android NDK 호환성을 위한 컴파일 플래그
    target_compile_options(untrunc_jni PRIVATE
        -Wno-error
        -Wno-unused-variable
        -Wno-unused-function
        -Wno-deprecated-declarations
    )
    
    message(STATUS "✅ untrunc_jni library configured")
endif()

# 기존 untrunc 빌드 블록 (선택적 - prebuilt 사용 시 비활성화 가능)
# FALSE로 비활성화 (prebuilt 사용)
if(FALSE AND EXISTS "${UNTRUNC_DIR}/main.cpp")
    message(STATUS "✅ Found untrunc at: ${UNTRUNC_DIR}")

    # 중복 실행 방지를 위한 글로벌 플래그
    get_property(_untrunc_already_configured GLOBAL PROPERTY UNTRUNC_ANDROID_CONFIGURED SET)
    if(_untrunc_already_configured)
        message(STATUS "ℹ️ untrunc_android already configured, skipping duplicate add_library")
    else()
        # untrunc 소스 목록 (리눅스 빌드 로그 기준)
        set(UNTRUNC_SOURCE_FILES
            ${UNTRUNC_DIR}/main.cpp
            ${UNTRUNC_DIR}/atom.cpp
            ${UNTRUNC_DIR}/mp4.cpp
            ${UNTRUNC_DIR}/file.cpp
            ${UNTRUNC_DIR}/track.cpp
            ${UNTRUNC_DIR}/log.cpp
            ${UNTRUNC_DIR}/codec.cpp
            ${UNTRUNC_DIR}/codec_rtp.cpp
            ${UNTRUNC_DIR}/codec_avc1.cpp
            ${UNTRUNC_DIR}/codec_mp4a.cpp
            ${UNTRUNC_DIR}/codec_pcm.cpp
            ${UNTRUNC_DIR}/codec_mbex.cpp
            ${UNTRUNC_DIR}/codec_alac.cpp
            ${UNTRUNC_DIR}/codecstats.cpp
            ${UNTRUNC_DIR}/codec_unknown.cpp
            ${UNTRUNC_DIR}/codec_text.cpp
            ${UNTRUNC_DIR}/codec_tmcd.cpp
            ${UNTRUNC_DIR}/codec_fdsc.cpp
            ${UNTRUNC_DIR}/codec_apch.cpp
            ${UNTRUNC_DIR}/codec_mijd.cpp
            ${UNTRUNC_DIR}/codec_hev1.cpp
            ${UNTRUNC_DIR}/codec_mp4v.cpp
            ${UNTRUNC_DIR}/codec_gpmd.cpp
            ${UNTRUNC_DIR}/codec_camm.cpp
        )

        # libav 위치 (untrunc/libav)
        set(UNTRUNC_LIBAV_DIR "${UNTRUNC_DIR}/libav")

        # 정적 라이브러리 존재 확인 (Android용 .a 필요)
        if(NOT EXISTS "${UNTRUNC_LIBAV_DIR}/libavformat/libavformat.a")
            message(FATAL_ERROR "untrunc: libavformat.a not found at: ${UNTRUNC_LIBAV_DIR}/libavformat")
        endif()
        if(NOT EXISTS "${UNTRUNC_LIBAV_DIR}/libavcodec/libavcodec.a")
            message(FATAL_ERROR "untrunc: libavcodec.a not found at: ${UNTRUNC_LIBAV_DIR}/libavcodec")
        endif()
        if(NOT EXISTS "${UNTRUNC_LIBAV_DIR}/libavutil/libavutil.a")
            message(FATAL_ERROR "untrunc: libavutil.a not found at: ${UNTRUNC_LIBAV_DIR}/libavutil")
        endif()
        if(NOT EXISTS "${UNTRUNC_LIBAV_DIR}/libavresample/libavresample.a")
            message(FATAL_ERROR "untrunc: libavresample.a not found at: ${UNTRUNC_LIBAV_DIR}/libavresample")
        endif()

        # whisper 블록에서 LOG_LIB / ANDROID_LIB 이 잡혀있지 않을 수도 있으니 보강
        if(NOT LOG_LIB)
            find_library(LOG_LIB log)
        endif()
        if(NOT ANDROID_LIB)
            find_library(ANDROID_LIB android)
        endif()
        # ffmpeg가 보통 필요로 하는 zlib
        find_library(ZLIB_LIB z)

        # ---- untrunc용 shared library 생성 ----
        #  - 나중에 JNI에서 이 라이브러리를 로드해서 내부 함수를 호출하는 형태로 확장 가능
        add_library(untrunc_android SHARED ${UNTRUNC_SOURCE_FILES})

        # 컴파일 정의 (리눅스 빌드 옵션 맞추기)
        target_compile_definitions(untrunc_android
            PRIVATE
                _FILE_OFFSET_BITS=64
                VERBOSE
                VERBOSE1
                _POSIX_C_SOURCE=200809L
                _GNU_SOURCE
                _DEFAULT_SOURCE
        )
        
        # Android NDK 호환성을 위한 컴파일 플래그
        target_compile_options(untrunc_android PRIVATE
            -Wno-error
            -Wno-unused-variable
            -Wno-unused-function
            -Wno-deprecated-declarations
            -fno-strict-aliasing
            # C++ 표준 라이브러리 호환성 문제 우회
            -D_LIBCPP_DISABLE_AVAILABILITY=1
        )

        # 인클루드 경로
        target_include_directories(untrunc_android PRIVATE
            ${UNTRUNC_DIR}
            ${UNTRUNC_LIBAV_DIR}
            ${UNTRUNC_LIBAV_DIR}/libavcodec
            ${UNTRUNC_LIBAV_DIR}/libavformat
            ${UNTRUNC_LIBAV_DIR}/libavutil
            ${UNTRUNC_LIBAV_DIR}/libavresample
        )

        # 라이브러리 링크
        target_link_libraries(untrunc_android
            ${LOG_LIB}
            ${ANDROID_LIB}
            ${ZLIB_LIB}

            ${UNTRUNC_LIBAV_DIR}/libavformat/libavformat.a
            ${UNTRUNC_LIBAV_DIR}/libavcodec/libavcodec.a
            ${UNTRUNC_LIBAV_DIR}/libavutil/libavutil.a
            ${UNTRUNC_LIBAV_DIR}/libavresample/libavresample.a
        )

        # gold -> lld 강제 (whisper와 동일 정책, 추가만 함)
        foreach(prop IN ITEMS LINK_OPTIONS LINK_FLAGS INTERFACE_LINK_OPTIONS)
            get_target_property(_val untrunc_android ${prop})
            if(_val)
                list(FILTER _val EXCLUDE REGEX "fuse-ld=gold")
                foreach(_i RANGE 0 20)
                    string(REPLACE "-fuse-ld=gold" "" _val "${_val}")
                endforeach()
                set_property(TARGET untrunc_android PROPERTY ${prop} "${_val}")
            endif()
        endforeach()
        target_link_options(untrunc_android PRIVATE -fuse-ld=lld)

        message(STATUS "✅ untrunc_android build configured successfully")
        set_property(GLOBAL PROPERTY UNTRUNC_ANDROID_CONFIGURED TRUE)
    endif()
else()
    message(WARNING "⚠️  untrunc not found at: ${UNTRUNC_DIR}")
    message(WARNING "    Please put untrunc sources under that directory.")
endif()

