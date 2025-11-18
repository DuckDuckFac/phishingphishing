#!/bin/bash
set -euo pipefail
export ANDROID_NDK_HOME=/mnt/host/c/Users/SSAFY/Desktop/fe/S13P31B104/tooling/linux-ndk-r25c
export TOOLCHAIN="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64"
export CXX="$TOOLCHAIN/bin/aarch64-linux-android26-clang++"
export STRIP="$TOOLCHAIN/bin/llvm-strip"
cd /mnt/host/c/Users/SSAFY/Desktop/fe/S13P31B104/app/app/src/main/cpp/untrunc
./build_improved.sh
