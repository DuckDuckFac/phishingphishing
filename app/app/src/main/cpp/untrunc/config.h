#ifndef UNTRUNC_CONFIG_H
#define UNTRUNC_CONFIG_H

// Dummy config.h for standalone untrunc build on Android.

// FFmpeg 헤더에서 사용하는 매크로들 최소 정의
// aarch64 기준으로 64비트 연산 빠르다고 가정하고 1로 둔다.
#define HAVE_FAST_64BIT 1

#endif // UNTRUNC_CONFIG_H
