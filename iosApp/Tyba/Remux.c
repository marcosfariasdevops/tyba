// Copies streams from one container to another with the FFmpeg that libmpv comes with (docs/downloads.md). Everything it calls is public API.
#include "Remux.h"

#include <libavformat/avformat.h>
#include <libavutil/avstring.h>
#include <libavutil/mathematics.h>
#include <stdio.h>

// why: what a source served is read as media alone; a playlist among these would have FFmpeg open other files that it names
#define LOCAL_FORMATS "aac,ac3,eac3,flac,matroska,mov,mp3,mpegts,ogg"

/// One stream on its way from an input to the output.
typedef struct {
    AVFormatContext *input;
    AVStream *from;
    AVStream *to;
    /// The next packet, in the time of `to`, and whether there is one.
    AVPacket *packet;
    bool waiting;
    int64_t last_dts;
} Track;

static int open_input(Track *track, const char *path, enum AVMediaType type) {
    AVDictionary *options = NULL;
    int result = av_dict_set(&options, "protocol_whitelist", "file", 0);
    if (result >= 0) result = av_dict_set(&options, "format_whitelist", LOCAL_FORMATS, 0);
    // why: a path with a colon would read as a protocol
    char *url = result < 0 ? NULL : av_asprintf("file:%s", path);
    result = url ? avformat_open_input(&track->input, url, NULL, &options) : AVERROR(ENOMEM);
    av_free(url);
    av_dict_free(&options);
    if (result < 0) return result;
    if ((result = avformat_find_stream_info(track->input, NULL)) < 0) return result;
    if ((result = av_find_best_stream(track->input, type, -1, -1, NULL, 0)) < 0) return result;
    for (unsigned i = 0; i < track->input->nb_streams; i++) {
        if ((int)i != result) track->input->streams[i]->discard = AVDISCARD_ALL;
    }
    track->from = track->input->streams[result];
    track->last_dts = AV_NOPTS_VALUE;
    track->packet = av_packet_alloc();
    return track->packet ? 0 : AVERROR(ENOMEM);
}

static int add_output(Track *track, AVFormatContext *output) {
    track->to = avformat_new_stream(output, NULL);
    if (!track->to) return AVERROR(ENOMEM);
    int result = avcodec_parameters_copy(track->to->codecpar, track->from->codecpar);
    // why: the tag names the codec in the container it came from
    track->to->codecpar->codec_tag = 0;
    track->to->time_base = track->from->time_base;
    track->to->sample_aspect_ratio = track->from->sample_aspect_ratio;
    track->to->avg_frame_rate = track->from->avg_frame_rate;
    if (result >= 0) result = av_dict_copy(&track->to->metadata, track->from->metadata, 0);
    return result;
}

/// Reads the next packet of the track, `start` microseconds earlier than its file says.
static int read_next(Track *track, int64_t start) {
    int result;
    while ((result = av_read_frame(track->input, track->packet)) >= 0 && track->packet->stream_index != track->from->index) {
        av_packet_unref(track->packet);
    }
    track->waiting = result >= 0;
    if (result < 0) return result == AVERROR_EOF ? 0 : result;
    AVPacket *packet = track->packet;
    int64_t offset = av_rescale_q(start, AV_TIME_BASE_Q, track->from->time_base);
    if (packet->pts != AV_NOPTS_VALUE) packet->pts -= offset;
    if (packet->dts != AV_NOPTS_VALUE) packet->dts -= offset;
    av_packet_rescale_ts(packet, track->from->time_base, track->to->time_base);
    if (packet->dts == AV_NOPTS_VALUE) packet->dts = track->last_dts != AV_NOPTS_VALUE ? track->last_dts : packet->pts;
    // why: the muxer refuses a packet that goes back in time, and a file with one such packet is still worth keeping
    if (track->last_dts != AV_NOPTS_VALUE && packet->dts < track->last_dts) packet->dts = track->last_dts;
    if (packet->pts == AV_NOPTS_VALUE || packet->pts < packet->dts) packet->pts = packet->dts;
    track->last_dts = packet->dts;
    packet->stream_index = track->to->index;
    packet->pos = -1;
    return 0;
}

/// The earliest start of the files, so that both move by the same time and stay in step.
static int64_t common_start(const Track *tracks, int count) {
    int64_t start = AV_NOPTS_VALUE;
    for (int i = 0; i < count; i++) {
        int64_t own = tracks[i].input->start_time;
        if (own != AV_NOPTS_VALUE && (start == AV_NOPTS_VALUE || own < start)) start = own;
    }
    return start == AV_NOPTS_VALUE ? 0 : start;
}

static int copy(Track *tracks, int count, AVFormatContext *output, tyba_proceed proceed, void *context) {
    int result = avformat_write_header(output, NULL);
    if (result < 0) return result;
    int64_t start = common_start(tracks, count);
    for (int i = 0; i < count; i++) {
        if ((result = read_next(&tracks[i], start)) < 0) return result;
    }
    while (true) {
        Track *next = NULL;
        for (int i = 0; i < count; i++) {
            Track *track = &tracks[i];
            if (!track->waiting) continue;
            if (!next || av_compare_ts(track->packet->dts, track->to->time_base, next->packet->dts, next->to->time_base) < 0) next = track;
        }
        if (!next) return av_write_trailer(output);
        if (!proceed(context)) return AVERROR_EXIT;
        if ((result = av_interleaved_write_frame(output, next->packet)) < 0) return result;
        if ((result = read_next(next, start)) < 0) return result;
    }
}

int tyba_join(const char *video, const char *audio, const char *out, tyba_proceed proceed, void *context, char *error, size_t error_size) {
    Track tracks[2] = {0};
    AVFormatContext *output = NULL;
    const char *step = "the video";
    char *url = NULL;
    int result = open_input(&tracks[0], video, AVMEDIA_TYPE_VIDEO);
    if (result < 0) goto end;
    step = "the audio";
    if ((result = open_input(&tracks[1], audio, AVMEDIA_TYPE_AUDIO)) < 0) goto end;
    step = "the joined file";
    if ((result = avformat_alloc_output_context2(&output, NULL, "matroska", NULL)) < 0) goto end;
    for (int i = 0; i < 2; i++) {
        if ((result = add_output(&tracks[i], output)) < 0) goto end;
    }
    if (!(url = av_asprintf("file:%s", out))) {
        result = AVERROR(ENOMEM);
        goto end;
    }
    if ((result = avio_open(&output->pb, url, AVIO_FLAG_WRITE)) < 0) goto end;
    result = copy(tracks, 2, output, proceed, context);

end:
    if (output && output->pb) {
        // why: the last bytes are written here, so a full disk can show only now
        int closed = avio_closep(&output->pb);
        if (result >= 0) result = closed;
    }
    avformat_free_context(output);
    av_free(url);
    for (int i = 0; i < 2; i++) {
        av_packet_free(&tracks[i].packet);
        avformat_close_input(&tracks[i].input);
    }
    if (result >= 0) return 0;
    char reason[AV_ERROR_MAX_STRING_SIZE] = "";
    av_strerror(result, reason, sizeof(reason));
    snprintf(error, error_size, "%s: %s", step, reason);
    return result;
}
