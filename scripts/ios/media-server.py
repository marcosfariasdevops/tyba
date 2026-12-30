"""The server of downloads-proof.sh and tunnel-proof.sh: serves over TLS a video and an audio file, both fragmented MP4, and manifests of their fragments.

/master.m3u8 (HLS) and /manifest.mpd (DASH) name them by byte range, as many sites do; /hole.m3u8 names a segment that is not there.
/images.m3u8 is /master.m3u8 with segments named as images, as some sites name theirs.
/counted.mpd gives its segments a length and no list, so a player counts them, and asks for one more than there are.
/whole is 512 MiB, and comes whole whatever range is asked for; every byte of its first mebibyte is 0, of its second 1, and so on. Prints a line for each request.
/slow is made the same way, but 30 MiB, a mebibyte a second and from the byte asked for; a line says when it was sent to its end.
Usage: python3 -I media-server.py <port> <certificate> <key> <video> <audio>
"""

import http.server
import re
import socketserver
import ssl
import struct
import sys
import time

MIB = 1024 * 1024
WHOLE_MIB = 512
SLOW_MIB = 30
# how long the two files last
SECONDS = 2.06
MASTER = """#EXTM3U
#EXT-X-VERSION:7
#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="a",NAME="a",DEFAULT=YES,URI="audio.m3u8"
#EXT-X-STREAM-INF:BANDWIDTH=200000,RESOLUTION=320x240,AUDIO="a"
video.m3u8
"""


class Server(http.server.ThreadingHTTPServer):
    def server_bind(self):
        # why: http.server looks this machine's own name up here, which took over 10 s on a runner, and serves nobody meanwhile
        socketserver.TCPServer.server_bind(self)


def fragments(data):
    """The length of the header, and the start and end of each fragment: a moof and the mdat after it."""
    at, header, found, start = 0, None, [], None
    while at < len(data):
        size, kind = struct.unpack(">I4s", data[at : at + 8])
        if kind == b"moov":
            header = at + size
        if kind == b"moof":
            start = at
        if kind == b"mdat":
            found.append((start, at + size))
        at += size
    return header, found


def playlist(name, data, hole=False):
    header, found = fragments(data)
    # why: a player takes the times from the fragments, but the whole length from the sum of these
    lines = ["#EXTM3U", "#EXT-X-VERSION:7", "#EXT-X-TARGETDURATION:1", "#EXT-X-PLAYLIST-TYPE:VOD", f'#EXT-X-MAP:URI="{name}",BYTERANGE="{header}@0"']
    for number, (start, end) in enumerate(found):
        lines += [f"#EXTINF:{SECONDS / len(found):.4f},"]
        lines += ["gone.mp4"] if hole and number == 2 else [f"#EXT-X-BYTERANGE:{end - start}@{start}", name]
    return "\n".join([*lines, "#EXT-X-ENDLIST", ""]).encode()


def halves(data):
    """The length of the header, and the start and end of the first half of the fragments and of the second."""
    header, found = fragments(data)
    half = len(found) // 2
    # why: half the file each, since FFmpeg 6 ends early at segments of a few kilobytes, and this is tried with it on Linux
    return header, ((found[0][0], found[half - 1][1]), (found[half][0], found[-1][1]))


def track(kind, name, data):
    header, segments = halves(data)
    lines = [f'<AdaptationSet contentType="{kind}" mimeType="{kind}/mp4"><Representation id="{kind}" bandwidth="100000"><SegmentList timescale="1000" duration="1000">']
    lines += [f'<Initialization sourceURL="{name}" range="0-{header - 1}"/>']
    lines += [f'<SegmentURL media="{name}" mediaRange="{start}-{end - 1}"/>' for start, end in segments]
    return "\n".join([*lines, "</SegmentList></Representation></AdaptationSet>"])


def counted(kind):
    template = f'<SegmentTemplate timescale="1000" duration="1000" startNumber="1" initialization="{kind}-0.mp4" media="{kind}-$Number$.mp4"/>'
    return f'<AdaptationSet contentType="{kind}" mimeType="{kind}/mp4"><Representation id="{kind}" bandwidth="100000">{template}</Representation></AdaptationSet>'


def dash(*tracks):
    head = '<MPD xmlns="urn:mpeg:dash:schema:mpd:2011" type="static" mediaPresentationDuration="PT2S" minBufferTime="PT1S" profiles="urn:mpeg:dash:profile:isoff-main:2011">'
    return "\n".join(['<?xml version="1.0"?>', head, "<Period>", *tracks, "</Period></MPD>", ""]).encode()


def main():
    port, certificate, key, video, audio = sys.argv[1:]
    files = {}
    for name, path in (("video.mp4", video), ("audio.mp4", audio)):
        with open(path, "rb") as f:
            files[name] = f.read()
    files["master.m3u8"] = MASTER.encode()
    files["video.m3u8"] = playlist("video.mp4", files["video.mp4"])
    files["audio.m3u8"] = playlist("audio.mp4", files["audio.mp4"])
    files["images.m3u8"] = MASTER.replace("audio.m3u8", "audio-images.m3u8").replace("video.m3u8", "video-images.m3u8").encode()
    for kind, name in (("video", "video.jpg"), ("audio", "audio.png")):
        files[name] = files[f"{kind}.mp4"]
        files[f"{kind}-images.m3u8"] = playlist(name, files[name])
    files["hole.m3u8"] = playlist("video.mp4", files["video.mp4"], hole=True)
    files["manifest.mpd"] = dash(*(track(kind, f"{kind}.mp4", files[f"{kind}.mp4"]) for kind in ("video", "audio")))
    files["counted.mpd"] = dash(counted("video"), counted("audio"))
    for kind in ("video", "audio"):
        data = files[f"{kind}.mp4"]
        header, segments = halves(data)
        for number, (start, end) in enumerate(((0, header), *segments)):
            files[f"{kind}-{number}.mp4"] = data[start:end]

    class Media(http.server.BaseHTTPRequestHandler):
        def do_GET(self):
            if self.path == "/whole":
                self.send_whole()
                return
            if self.path == "/slow":
                self.send_slow()
                return
            data = files.get(self.path.partition("?")[0].lstrip("/"))
            if data is None:
                self.send_error(404)
                return
            size = len(data)
            wanted = re.match(r"bytes=(\d+)-(\d*)$", self.headers.get("Range") or "")
            self.send_response(206 if wanted else 200)
            if wanted:
                start = int(wanted[1])
                end = min(int(wanted[2] or size - 1), size - 1)
                data = data[start : end + 1]
                self.send_header("Content-Range", f"bytes {start}-{end}/{size}")
            self.send_header("Content-Length", str(len(data)))
            self.end_headers()
            self.wfile.write(data)

        def send_whole(self):
            self.send_response(200)
            self.send_header("Content-Length", str(WHOLE_MIB * MIB))
            self.end_headers()
            for number in range(WHOLE_MIB):
                self.wfile.write(bytes([number % 256]) * MIB)
                # why: as fast as a very good phone network; this machine alone would send over 200 MiB before iOS heard that it should wait
                time.sleep(0.01)

        def send_slow(self):
            wanted = re.match(r"bytes=(\d+)-$", self.headers.get("Range") or "")
            start, size = int(wanted[1]) if wanted else 0, SLOW_MIB * MIB
            self.send_response(206 if wanted else 200)
            if wanted:
                self.send_header("Content-Range", f"bytes {start}-{size - 1}/{size}")
            self.send_header("Content-Length", str(size - start))
            self.end_headers()
            while start < size:
                end = (start // MIB + 1) * MIB
                self.wfile.write(bytes([start // MIB]) * (end - start))
                start = end
                if start == size:
                    print("sent /slow", flush=True)
                time.sleep(1)

        def log_message(self, form, *args):
            print(form % args, self.headers.get("Range") if self.headers else "", flush=True)

    server = Server(("127.0.0.1", int(port)), Media)
    tls = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    tls.minimum_version = ssl.TLSVersion.TLSv1_2
    tls.load_cert_chain(certificate, key)
    server.socket = tls.wrap_socket(server.socket, server_side=True)
    print("listening", flush=True)
    server.serve_forever()


main()
