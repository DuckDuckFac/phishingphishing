cmake_minimum_required(VERSION 3.22.1)

project(untrunc)

# C++17 설정
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Android 특정 플래그
add_definitions(
    -DVERBOSE
    -DVERBOSE1
    -D_FILE_OFFSET_BITS=64
    -D_GNU_SOURCE
)

# Include directories
include_directories(
    ${CMAKE_CURRENT_SOURCE_DIR}
    ${CMAKE_CURRENT_SOURCE_DIR}/libav
    ${CMAKE_CURRENT_SOURCE_DIR}/libav/libavcodec
    ${CMAKE_CURRENT_SOURCE_DIR}/libav/libavformat
    ${CMAKE_CURRENT_SOURCE_DIR}/libav/libavutil
    ${CMAKE_CURRENT_SOURCE_DIR}/libav/libavresample
)

# Source files
set(UNTRUNC_SOURCES
    atom.cpp
    mp4.cpp
    file.cpp
    track.cpp
    log.cpp
    codec.cpp
    codec_rtp.cpp
    codec_avc1.cpp
    codec_mp4a.cpp
    codec_pcm.cpp
    codec_mbex.cpp
    codec_alac.cpp
    codecstats.cpp
    codec_unknown.cpp
    codec_text.cpp
    codec_tmcd.cpp
    codec_fdsc.cpp
    codec_apch.cpp
    codec_mijd.cpp
    codec_hev1.cpp
    codec_mp4v.cpp
    codec_gpmd.cpp
    codec_camm.cpp
    ffmpeg_compat.cpp
    untrunc_wrapper.cpp
    neon_stubs.c
)

# FFmpeg static libraries (pre-built)
set(FFMPEG_LIB_DIR ${CMAKE_CURRENT_SOURCE_DIR}/libav)

# Create untrunc shared library
add_library(untrunc SHARED ${UNTRUNC_SOURCES})

# Link libraries
target_link_libraries(untrunc
    # FFmpeg static libraries
    ${FFMPEG_LIB_DIR}/libavformat/libavformat.a
    ${FFMPEG_LIB_DIR}/libavcodec/libavcodec.a
    ${FFMPEG_LIB_DIR}/libavutil/libavutil.a
    ${FFMPEG_LIB_DIR}/libavresample/libavresample.a
    # System libraries
    z
    m
    log
    android
)

# Disable specific warnings
target_compile_options(untrunc PRIVATE
    -Wno-deprecated-declarations
    -Wno-register
    -Wno-vexing-parse
)

