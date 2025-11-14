// ffmpeg_compat.cpp
//
// 신 FFmpeg에서 제거된 avcodec_decode_audio4 / avcodec_decode_video2 를
// send/receive 기반 API로 흉내 내는 래퍼 구현.

extern "C" {
    #include "libavcodec/avcodec.h"
}

// ------------------------
// audio: avcodec_decode_audio4 래퍼
// ------------------------
int avcodec_decode_audio4(AVCodecContext *avctx,
                          AVFrame *frame,
                          int *got_frame_ptr,
                          AVPacket *avpkt)
{
    int ret;

    if (got_frame_ptr)
        *got_frame_ptr = 0;

    // 패킷을 디코더로 보냄
    if (avpkt && avpkt->size > 0) {
        ret = avcodec_send_packet(avctx, avpkt);
        if (ret < 0 && ret != AVERROR(EAGAIN) && ret != AVERROR_EOF) {
            return ret;
        }
    } else {
        // flush용 호출 (원래 avcodec_decode_audio4도 pkt=NULL 허용)
        ret = avcodec_send_packet(avctx, nullptr);
        if (ret < 0 && ret != AVERROR_EOF) {
            return ret;
        }
    }

    // 한 프레임을 받아본다
    ret = avcodec_receive_frame(avctx, frame);
    if (ret >= 0) {
        if (got_frame_ptr)
            *got_frame_ptr = 1;

        // consumed 값: 옛 API는 소비한 바이트 수를 리턴했는데,
        // 여기서는 단순히 "패킷 전체를 소비했다"고 보고 size를 그대로 돌려준다.
        return avpkt ? avpkt->size : 0;
    } else if (ret == AVERROR(EAGAIN) || ret == AVERROR_EOF) {
        // 아직 프레임이 안 나와도, 패킷은 큐에 들어갔다고 보고 size를 리턴
        if (got_frame_ptr)
            *got_frame_ptr = 0;
        return avpkt ? avpkt->size : 0;
    } else {
        // 진짜 에러인 경우 그대로 에러 코드 리턴
        if (got_frame_ptr)
            *got_frame_ptr = 0;
        return ret;
    }
}

// ------------------------
// video: avcodec_decode_video2 래퍼
// ------------------------
int avcodec_decode_video2(AVCodecContext *avctx,
                          AVFrame *picture,
                          int *got_picture_ptr,
                          AVPacket *avpkt)
{
    int ret;

    if (got_picture_ptr)
        *got_picture_ptr = 0;

    // 패킷을 디코더로 보냄
    if (avpkt && avpkt->size > 0) {
        ret = avcodec_send_packet(avctx, avpkt);
        if (ret < 0 && ret != AVERROR(EAGAIN) && ret != AVERROR_EOF) {
            return ret;
        }
    } else {
        // flush용 호출 (pkt = NULL 허용)
        ret = avcodec_send_packet(avctx, nullptr);
        if (ret < 0 && ret != AVERROR_EOF) {
            return ret;
        }
    }

    // 한 프레임을 받아본다
    ret = avcodec_receive_frame(avctx, picture);
    if (ret >= 0) {
        if (got_picture_ptr)
            *got_picture_ptr = 1;

        // 예전 avcodec_decode_video2도 "소비한 바이트 수"를 리턴했으므로
        // 여기서도 패킷 전체를 소비했다고 보고 size를 그대로 리턴
        return avpkt ? avpkt->size : 0;
    } else if (ret == AVERROR(EAGAIN) || ret == AVERROR_EOF) {
        // 아직 프레임이 안 나와도 패킷은 큐에 들어갔다고 보고 size 리턴
        if (got_picture_ptr)
            *got_picture_ptr = 0;
        return avpkt ? avpkt->size : 0;
    } else {
        // 진짜 에러
        if (got_picture_ptr)
            *got_picture_ptr = 0;
        return ret;
    }
}
