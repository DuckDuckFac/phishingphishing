#ifndef UNTRUNC_CONFIG_H
#define UNTRUNC_CONFIG_H

// Dummy config.h for standalone untrunc build on Android.

// FFmpeg 헤더에서 사용하는 매크로들 최소 정의
// aarch64 기준으로 64비트 연산 빠르다고 가정하고 1로 둔다.
#define HAVE_FAST_64BIT 1
#define HAVE_CBRT 1
#define HAVE_CBRTF 1
#define HAVE_COPYSIGN 1
#define HAVE_ERF 1
#define HAVE_HYPOT 1
#define HAVE_RINT 1
#define HAVE_LRINT 1
#define HAVE_LRINTF 1
#define HAVE_ROUND 1
#define HAVE_ROUNDF 1
#define HAVE_TRUNC 1
#define HAVE_TRUNCF 1
#define HAVE_ISNAN 1
#define HAVE_ISFINITE 1

#endif // UNTRUNC_CONFIG_H
