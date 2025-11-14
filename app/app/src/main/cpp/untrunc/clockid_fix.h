#ifndef UNTRUNC_CLOCKID_FIX_H
#define UNTRUNC_CLOCKID_FIX_H

// 시스템 time.h 먼저 포함
#include <time.h>
#include <stddef.h>   // size_t

#ifdef __cplusplus
extern "C" {
#endif

// 이 환경에서 time_t / clock_t / clockid_t 가 안 열리는 경우가 있어서
// 없는 경우에만 기본 타입으로 한 번 정의해 준다.

// glibc 계열에서 쓰는 전형적인 매크로들을 가정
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

// C 표준 time 함수 프로토타입을 전역 네임스페이스에 한 번 더 선언해 둔다.
// 이미 time.h에서 선언했다면 동일 시그니처 재선언이라 문제 없음.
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

#endif // UNTRUNC_CLOCKID_FIX_H
