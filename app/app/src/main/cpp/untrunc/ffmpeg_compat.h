#ifndef FFMPEG_COMPAT_H
#define FFMPEG_COMPAT_H

extern "C" {
#include "libavcodec/avcodec.h"
}

// audio4 래퍼
int avcodec_decode_audio4(AVCodecContext *avctx,
                          AVFrame *frame,
                          int *got_frame_ptr,
                          AVPacket *avpkt);

// 🔹 video2 래퍼 선언 추가
int avcodec_decode_video2(AVCodecContext *avctx,
                          AVFrame *picture,
                          int *got_picture_ptr,
                          AVPacket *avpkt);

#endif // FFMPEG_COMPAT_H
