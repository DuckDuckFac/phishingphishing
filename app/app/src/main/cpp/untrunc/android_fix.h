#ifndef UNTRUNC_ANDROID_FIX_H
#define UNTRUNC_ANDROID_FIX_H

#include <sys/types.h>
#include "system_time_compat.h"
#ifdef __cplusplus
#include <ctime>
#endif

// clockid_fix.h 내용 통합
#include <time.h>
#include <stddef.h>   // size_t

#ifdef __cplusplus
extern "C" {
#endif

#ifndef _NANOSLEEP_DECLARED
int nanosleep(const struct timespec*, struct timespec*);
#define _NANOSLEEP_DECLARED
#endif

// clockid_fix.h의 타입 정의
#ifndef __time_t_defined
typedef long time_t;
#endif

#ifndef __clock_t_defined
typedef long clock_t;
#endif

#if !defined(_CLOCKID_T) && !defined(_CLOCKID_T_DECLARED) && !defined(__clockid_t_defined)
typedef int clockid_t;
#endif

// 구조체 전방 선언
struct tm;
struct timespec;

// C 표준 time 함수 프로토타입
extern clock_t clock(void);
extern double  difftime(time_t, time_t);
extern time_t  mktime(struct tm *);
extern time_t  time(time_t *);
extern char   *asctime(const struct tm *);
extern char   *ctime(const time_t *);
extern struct tm *gmtime(const time_t *);
extern struct tm *localtime(const time_t *);
extern size_t  strftime(char *, size_t, const char *, const struct tm *);
extern int     timespec_get(struct timespec *, int);

#ifdef __cplusplus
}
#endif

#endif // UNTRUNC_ANDROID_FIX_H

