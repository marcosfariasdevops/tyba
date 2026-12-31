// Copies streams from one container to another with the FFmpeg that libmpv comes with (docs/downloads.md). Everything it calls is public API.
#include "Remux.h"

#include <libavformat/avformat.h>
#include <libavutil/avstring.h>
#include <libavutil/mathematics.h>
#include <stdio.h>

// why: what a source served is read as media alone; a playlist among these would have FFmpeg open other files that it names
#define LOCAL_FORMATS "aac,ac3,eac3,flac,matroska,mov,mp3,mpegts,ogg"

// why: the desktop's rule (Ffmpeg.kt): only HLS, DASH and what their segments and subtitles are in, over http alone, which goes to the proxy
#define MANIFEST_FORMATS "aac,ac3,dash,eac3,flac,hls,matroska,mov,mp3,mpegts,webvtt"
#define MANIFEST_PROTOCOLS "http,tcp,crypto"

// why: longer than the proxy takes to try an address again
#define STALL_MICROS "90000000"

/// A step in the timestamps this long is a new start of the clock, as in the ffmpeg program.
#define JUMP (10 * AV_TIME_BASE)

typedef struct {
    tyba_proceed proceed;
    void *context;
    AVFormatContext *output;
    /// How often FFmpeg was told to stop.
    unsigned stops;
    /// How FFmpeg opens an address by itself.
    int (*open)(AVFormatContext *format, AVIOContext **io, const char *url, int flags, AVDictionary **options);
    /// How FFmpeg closes it.
    int (*close)(AVFormatContext *format, AVIOContext *io);
    /// How many addresses of the manifest were answered with an error since the copy began.
    int missing;
    /// Why the proxy could not be asked for one, or what broke off its answer, which nothing on its side can tell.
    int cut;
} Work;

/// One file or manifest, and its next packet.
typedef struct {
    AVFormatContext *format;
    AVPacket *packet;
    bool waiting;
    /// What its times move by, in microseconds.
    int64_t shift;
    /// The time of its last packet, whatever the stream, in microseconds.
    int64_t last;
    /// Whether reading it is what failed.
    bool broken;
} Input;

/// One stream on its way from an input to the output.
typedef struct {
    Input *input;
    AVStream *from;
    AVStream *to;
    /// When its last packet was, and when the next one is due, in microseconds.
    int64_t last;
    int64_t due;
    /// The last time written, in the time of `to`.
    int64_t written;
} Track;

static bool may_go_on(Work *work) {
    return work->proceed(work->context, work->output && work->output->pb ? avio_tell(work->output->pb) : 0);
}

static int stops(void *context) {
    Work *work = context;
    if (!work->cut && may_go_on(work)) return 0;
    // why: FFmpeg 9 reads an empty packet of a DASH manifest over and over for as long as this says stop; let through once in a while, it
    // comes back to the copy, which ends there. The number is a prime, or it could be the same question of every round that gets through
    return ++work->stops % 61 != 0;
}

/// Whether `result` is an answer of a server, passed on by the proxy.
static bool is_answer(int result) {
#ifdef AVERROR_HTTP_TOO_MANY_REQUESTS
    // why: the FFmpeg of a Linux distribution, to try this with, may be older than this one
    if (result == AVERROR_HTTP_TOO_MANY_REQUESTS) return true;
#endif
    return result == AVERROR_HTTP_BAD_REQUEST || result == AVERROR_HTTP_UNAUTHORIZED || result == AVERROR_HTTP_FORBIDDEN || result == AVERROR_HTTP_NOT_FOUND ||
        result == AVERROR_HTTP_OTHER_4XX || result == AVERROR_HTTP_SERVER_ERROR;
}

/// Opens an address that a manifest names. FFmpeg skips one that fails, so what became of it is kept here.
static int open_part(AVFormatContext *format, AVIOContext **io, const char *url, int flags, AVDictionary **options) {
    Work *work = format->opaque;
    int result = work->open(format, io, url, flags, options);
    if (result >= 0 || result == AVERROR_EXIT) return result;
    if (!is_answer(result)) {
        if (!work->cut) work->cut = result == AVERROR_EOF ? AVERROR(EIO) : result;
    } else if (work->output && work->output->pb) {
        work->missing++;
    }
    return result;
}

/// Closes such an address. FFmpeg takes a connection that breaks off for the end of the part, so the reason is kept here.
static int close_part(AVFormatContext *format, AVIOContext *io) {
    Work *work = format->opaque;
    if (io && io->error < 0 && io->error != AVERROR_EXIT && !work->cut) work->cut = io->error;
    return work->close(format, io);
}

typedef struct {
    const char *name;
    const char *value;
} Option;

/// Sets every option or fails, since each of them keeps FFmpeg from an address.
static int set_options(AVDictionary **options, const Option *wanted, size_t count) {
    int result = 0;
    for (size_t i = 0; result >= 0 && i < count; i++) result = av_dict_set(options, wanted[i].name, wanted[i].value, 0);
    return result;
}

/// Opens `url` with the options `wanted` and reads what streams it has.
static int open_input(Input *input, const char *url, const Option *wanted, size_t count, Work *work) {
    AVDictionary *options = NULL;
    input->last = AV_NOPTS_VALUE;
    input->packet = av_packet_alloc();
    input->format = avformat_alloc_context();
    int result = input->packet && input->format && url ? set_options(&options, wanted, count) : AVERROR(ENOMEM);
    if (result >= 0) {
        input->format->interrupt_callback = (AVIOInterruptCB){stops, work};
        work->open = input->format->io_open;
        input->format->opaque = work;
        input->format->io_open = open_part;
        work->close = input->format->io_close2;
        input->format->io_close2 = close_part;
        // why: a failure frees the context and leaves null
        result = avformat_open_input(&input->format, url, NULL, &options);
    }
    av_dict_free(&options);
    if (result >= 0) result = avformat_find_stream_info(input->format, NULL);
    // why: told to stop because of it, FFmpeg gives another reason, or none
    return work->cut ? work->cut : result;
}

static int open_file(Input *input, const char *path, Work *work) {
    const Option options[] = {{"protocol_whitelist", "file"}, {"format_whitelist", LOCAL_FORMATS}};
    // why: a path with a colon would read as a protocol
    char *url = av_asprintf("file:%s", path);
    int result = open_input(input, url, options, 2, work);
    av_free(url);
    return result;
}

static int open_manifest(Input *input, const char *url, const char *proxy, Work *work) {
    // why: FFmpeg would open any other address past the proxy, and does so with a file when it has no scheme
    if (!av_strstart(url, "http://", NULL) || !*proxy) return AVERROR(EINVAL);
    // why: extension_picky refuses an HLS segment that is not named as media (.ts, .m4s), and sites name theirs as images, which the player takes
    // (mpv sets this for HLS); the whitelists still hold, and a DASH manifest leaves the option alone
    // why: http_persistent, since the proxy closes a connection after its answer, and FFmpeg 9 aborts the app when the last segments fail on a kept one
    const Option options[] = {{"protocol_whitelist", MANIFEST_PROTOCOLS}, {"format_whitelist", MANIFEST_FORMATS}, {"http_proxy", proxy}, {"rw_timeout", STALL_MICROS}, {"http_persistent", "0"}, {"extension_picky", "0"}};
    return open_input(input, url, options, 6, work);
}

static void close_input(Input *input) {
    av_packet_free(&input->packet);
    avformat_close_input(&input->format);
}

/// Adds the stream `index` of `input` to the output.
static int add_track(Track *track, Input *input, int index, AVFormatContext *output) {
    if (index < 0 || (unsigned)index >= input->format->nb_streams) return AVERROR_STREAM_NOT_FOUND;
    *track = (Track){.input = input, .from = input->format->streams[index], .last = AV_NOPTS_VALUE, .due = AV_NOPTS_VALUE, .written = AV_NOPTS_VALUE};
    track->to = avformat_new_stream(output, NULL);
    if (!track->to) return AVERROR(ENOMEM);
    int result = avcodec_parameters_copy(track->to->codecpar, track->from->codecpar);
    if (result < 0) return result;
    // why: the tag names the codec in the container it came from
    track->to->codecpar->codec_tag = 0;
    track->to->time_base = track->from->time_base;
    track->to->sample_aspect_ratio = track->from->sample_aspect_ratio;
    track->to->avg_frame_rate = track->from->avg_frame_rate;
    return av_dict_copy(&track->to->metadata, track->from->metadata, 0);
}

/// Leaves out the streams of `input` that no track takes, so nothing of them is fetched.
static void discard_others(Input *input, const Track *tracks, int count) {
    for (unsigned i = 0; i < input->format->nb_streams; i++) {
        AVStream *stream = input->format->streams[i];
        stream->discard = AVDISCARD_ALL;
        for (int t = 0; t < count; t++) {
            if (tracks[t].from == stream) stream->discard = AVDISCARD_DEFAULT;
        }
    }
}

/// Starts the clock of the input again where a playlist does (an ad, a new recording), so that the packet comes when it is due.
static void follow_jump(Track *track, int64_t dts) {
    Input *input = track->input;
    int64_t now = dts + input->shift;
    if (track->due != AV_NOPTS_VALUE) {
        if (FFABS(now - track->due) > JUMP || now + AV_TIME_BASE / 10 < track->last) input->shift += track->due - now;
    } else if (input->last != AV_NOPTS_VALUE && FFABS(now - input->last) > JUMP) {
        input->shift += input->last - now;
    }
}

static int64_t length_of(const Track *track, const AVPacket *packet) {
    if (packet->duration > 0) return av_rescale_q(packet->duration, track->from->time_base, AV_TIME_BASE_Q);
    AVRational rate = track->from->avg_frame_rate;
    return rate.num > 0 && rate.den > 0 ? av_rescale_q(1, av_inv_q(rate), AV_TIME_BASE_Q) : 0;
}

static void set_times(Track *track, AVPacket *packet) {
    Input *input = track->input;
    if (packet->dts != AV_NOPTS_VALUE) {
        int64_t dts = av_rescale_q(packet->dts, track->from->time_base, AV_TIME_BASE_Q);
        if (input->format->iformat->flags & AVFMT_TS_DISCONT) follow_jump(track, dts);
        track->last = input->last = dts + input->shift;
        track->due = track->last + length_of(track, packet);
    }
    int64_t shift = av_rescale_q(input->shift, AV_TIME_BASE_Q, track->from->time_base);
    if (packet->pts != AV_NOPTS_VALUE) packet->pts += shift;
    if (packet->dts != AV_NOPTS_VALUE) packet->dts += shift;
    av_packet_rescale_ts(packet, track->from->time_base, track->to->time_base);
    if (packet->dts == AV_NOPTS_VALUE) packet->dts = track->written != AV_NOPTS_VALUE ? track->written : packet->pts;
    // why: the muxer refuses a packet that goes back in time, and a file with one such packet is still worth keeping
    if (track->written != AV_NOPTS_VALUE && packet->dts < track->written) packet->dts = track->written;
    if (packet->pts == AV_NOPTS_VALUE || packet->pts < packet->dts) packet->pts = packet->dts;
    track->written = packet->dts;
}

/// Reads the next packet, whatever its stream.
static int read_packet(Input *input, Work *work) {
    int result = av_read_frame(input->format, input->packet);
    // why: FFmpeg 9 reports a DASH segment past the end, which it always asks for when a template gives a duration, and reads on when asked again
    while (result == AVERROR_INVALIDDATA && work->missing > 0) {
        work->missing--;
        result = av_read_frame(input->format, input->packet);
    }
    if (work->cut) return work->cut;
    // why: told to stop, FFmpeg may answer that the manifest is at its end
    return result == AVERROR_EOF && !may_go_on(work) ? AVERROR_EXIT : result;
}

/// Reads the next packet that a track takes.
static int read_next(Input *input, Track *tracks, int count, Work *work) {
    AVPacket *packet = input->packet;
    input->waiting = false;
    int result;
    while ((result = read_packet(input, work)) >= 0) {
        for (int i = 0; i < count; i++) {
            Track *track = &tracks[i];
            if (track->input != input || track->from->index != packet->stream_index) continue;
            set_times(track, packet);
            packet->time_base = track->to->time_base;
            packet->stream_index = track->to->index;
            packet->pos = -1;
            input->waiting = true;
            return 0;
        }
        av_packet_unref(packet);
    }
    input->broken = result != AVERROR_EOF;
    return input->broken ? result : 0;
}

/// Moves every input by the same time, the earliest start among them, so that what belongs together stays in step.
static void start_together(Input *inputs, int count) {
    int64_t start = AV_NOPTS_VALUE;
    for (int i = 0; i < count; i++) {
        int64_t own = inputs[i].format->start_time;
        if (own != AV_NOPTS_VALUE && (start == AV_NOPTS_VALUE || own < start)) start = own;
    }
    for (int i = 0; i < count; i++) inputs[i].shift = start == AV_NOPTS_VALUE ? 0 : -start;
}

static int copy_packets(Input *inputs, int input_count, Track *tracks, int track_count, Work *work) {
    int result = avformat_write_header(work->output, NULL);
    if (result < 0) return result;
    start_together(inputs, input_count);
    for (int i = 0; i < input_count; i++) {
        if ((result = read_next(&inputs[i], tracks, track_count, work)) < 0) return result;
    }
    while (true) {
        Input *next = NULL;
        for (int i = 0; i < input_count; i++) {
            if (!inputs[i].waiting) continue;
            if (!next || av_compare_ts(inputs[i].packet->dts, inputs[i].packet->time_base, next->packet->dts, next->packet->time_base) < 0) next = &inputs[i];
        }
        if (!next) return av_write_trailer(work->output);
        if (!may_go_on(work)) return AVERROR_EXIT;
        if ((result = av_interleaved_write_frame(work->output, next->packet)) < 0) return result;
        if ((result = read_next(next, tracks, track_count, work)) < 0) return result;
    }
}

/// Writes the tracks, whose streams are in `work->output` already, into the file `out`.
static int write_file(const char *out, Input *inputs, int input_count, Track *tracks, int track_count, Work *work) {
    for (int i = 0; i < input_count; i++) discard_others(&inputs[i], tracks, track_count);
    char *url = av_asprintf("file:%s", out);
    if (!url) return AVERROR(ENOMEM);
    int result = avio_open(&work->output->pb, url, AVIO_FLAG_WRITE);
    av_free(url);
    if (result < 0) return result;
    result = copy_packets(inputs, input_count, tracks, track_count, work);
    // why: the last bytes are written here, so a full disk can show only now
    int closed = avio_closep(&work->output->pb);
    return result < 0 ? result : closed;
}

/// Turns `result` into what the functions of the header return; `step` is what failed.
static int answer(int result, const char *step, char *error, size_t error_size) {
    if (result >= 0) return 0;
    char reason[AV_ERROR_MAX_STRING_SIZE] = "";
    av_strerror(result, reason, sizeof(reason));
    snprintf(error, error_size, "%s: %s", step, reason);
    return result;
}

int tyba_join(const char *video, const char *audio, const char *out, tyba_proceed proceed, void *context, char *error, size_t error_size) {
    static const enum AVMediaType types[] = {AVMEDIA_TYPE_VIDEO, AVMEDIA_TYPE_AUDIO};
    static const char *const names[] = {"the video", "the audio"};
    const char *const paths[] = {video, audio};
    Work work = {.proceed = proceed, .context = context};
    Input inputs[2] = {0};
    Track tracks[2] = {0};
    const char *step = "the joined file";
    int result = avformat_alloc_output_context2(&work.output, NULL, "matroska", NULL);
    for (int i = 0; result >= 0 && i < 2; i++) {
        step = names[i];
        if ((result = open_file(&inputs[i], paths[i], &work)) < 0) break;
        if ((result = av_find_best_stream(inputs[i].format, types[i], -1, -1, NULL, 0)) < 0) break;
        result = add_track(&tracks[i], &inputs[i], result, work.output);
    }
    if (result >= 0) {
        step = "the joined file";
        result = write_file(out, inputs, 2, tracks, 2, &work);
        for (int i = 0; i < 2; i++) {
            if (inputs[i].broken) step = names[i];
        }
    }
    avformat_free_context(work.output);
    for (int i = 0; i < 2; i++) close_input(&inputs[i]);
    return answer(result, step, error, error_size);
}

int tyba_streams(const char *url, const char *proxy, tyba_found found, tyba_member member, tyba_proceed proceed, void *context, char *error, size_t error_size) {
    Work work = {.proceed = proceed, .context = context};
    Input input = {0};
    int result = open_manifest(&input, url, proxy, &work);
    if (result >= 0) {
        for (unsigned i = 0; i < input.format->nb_streams; i++) {
            const AVCodecParameters *stream = input.format->streams[i]->codecpar;
            const char *type = av_get_media_type_string(stream->codec_type);
            found(context, (int)i, type ? type : "", stream->height, stream->bit_rate);
        }
        for (unsigned p = 0; p < input.format->nb_programs; p++) {
            const AVProgram *program = input.format->programs[p];
            for (unsigned i = 0; i < program->nb_stream_indexes; i++) member(context, program->id, (int)program->stream_index[i]);
        }
    }
    close_input(&input);
    return answer(result, "the manifest", error, error_size);
}

int tyba_save(const char *url, const char *proxy, const int32_t *indexes, int count, const char *out, tyba_proceed proceed, void *context, char *error, size_t error_size) {
    Work work = {.proceed = proceed, .context = context};
    Input input = {0};
    const char *step = "the manifest";
    Track *tracks = count > 0 ? av_calloc((size_t)count, sizeof(*tracks)) : NULL;
    int result = tracks ? open_manifest(&input, url, proxy, &work) : AVERROR(count > 0 ? ENOMEM : EINVAL);
    if (result >= 0) result = avformat_alloc_output_context2(&work.output, NULL, "matroska", NULL);
    for (int i = 0; result >= 0 && i < count; i++) result = add_track(&tracks[i], &input, indexes[i], work.output);
    if (result >= 0) {
        step = "the saved file";
        result = write_file(out, &input, 1, tracks, count, &work);
        if (input.broken) step = "the manifest";
    }
    avformat_free_context(work.output);
    close_input(&input);
    av_free(tracks);
    return answer(result, step, error, error_size);
}
