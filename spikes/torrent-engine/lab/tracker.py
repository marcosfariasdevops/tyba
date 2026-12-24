"""HTTP and UDP tracker that always answers with one participant, a DNS server with one answer and a STUN listener.

Usage: python3 -I tracker.py <bind ip> <participant ip:port> [<ip that DNS answers>]
"""
import asyncio, socket, struct, sys, time

bind, peer = sys.argv[1], sys.argv[2]
host, port = peer.split(":")
compact = socket.inet_aton(host) + struct.pack(">H", int(port))
start = time.time()


def log(*words):
    print(f"{time.time() - start:.2f}", *words, flush=True)


async def http(reader, writer):
    head = await reader.readuntil(b"\r\n\r\n")
    who = writer.get_extra_info("peername")[0]
    log("http", who, head.split(b"\r\n")[0][:60].decode())
    body = b"d8:completei1e10:incompletei0e8:intervali1800e5:peers6:" + compact + b"e"
    writer.write(b"HTTP/1.1 200 OK\r\nContent-Length: %d\r\nConnection: close\r\n\r\n" % len(body) + body)
    await writer.drain()
    writer.close()


class Udp(asyncio.DatagramProtocol):
    def connection_made(self, transport):
        self.transport = transport

    def datagram_received(self, data, addr):
        if len(data) < 16:
            return
        _, action, tid = struct.unpack(">QII", data[:16])
        log("udp", addr[0], "connect" if action == 0 else "announce")
        if action == 0:
            self.transport.sendto(struct.pack(">IIQ", 0, tid, 1), addr)
        elif action == 1:
            self.transport.sendto(struct.pack(">IIIII", 1, tid, 1800, 0, 1) + compact, addr)


class Dns(asyncio.DatagramProtocol):
    def connection_made(self, transport):
        self.transport = transport

    def datagram_received(self, data, addr):
        end = data.index(b"\0", 12) + 5
        name, at = [], 12
        while data[at]:
            name.append(data[at + 1 : at + 1 + data[at]].decode())
            at += 1 + data[at]
        kind = struct.unpack(">H", data[end - 4 : end - 2])[0]
        log("dns", addr[0], ".".join(name), kind)
        answer = b"\xc0\x0c\0\1\0\1\0\0\0\1\0\4" + socket.inet_aton(sys.argv[3]) if kind == 1 else b""
        self.transport.sendto(data[:2] + b"\x81\x80\0\1" + struct.pack(">H", bool(answer)) + b"\0\0\0\0" + data[12:end] + answer, addr)


async def main():
    loop = asyncio.get_running_loop()
    await asyncio.start_server(http, bind, 6969)
    await loop.create_datagram_endpoint(Udp, (bind, 6969))
    if len(sys.argv) > 3:
        await loop.create_datagram_endpoint(Dns, (bind, 53))
    log("ready")
    await asyncio.Event().wait()


asyncio.run(main())
