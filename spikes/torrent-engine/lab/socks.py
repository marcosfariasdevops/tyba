"""SOCKS5 proxy for the leak tests. Every *.test name is the address given.

Usage: python3 -I socks.py <bind ip:port> <address of *.test> <user:password or -> <udp|noudp> [<delay ms each way> [<bytes per second, all connections together>]]
"""
import asyncio, socket, struct, sys, time

(bind, port), names, login, udp = sys.argv[1].split(":"), sys.argv[2], sys.argv[3], sys.argv[4] == "udp"
rate = int(sys.argv[6]) if len(sys.argv) > 6 else 0
free = 0.0
wait = float(sys.argv[5]) / 1000 if len(sys.argv) > 5 else 0


def log(*words):
    print(*words, flush=True)


async def pump(reader, writer, limited=False):
    """Delays by time of arrival, so a delay costs latency and not speed."""
    queue = asyncio.Queue(64)

    async def drain():
        while True:
            due, data = await queue.get()
            if (left := due - time.monotonic()) > 0:
                await asyncio.sleep(left)
            if not data:
                break
            if limited and rate:
                global free
                free = max(free, time.monotonic()) + len(data) / rate
                await asyncio.sleep(max(0, free - time.monotonic()))
            writer.write(data)
            await writer.drain()
        if writer.can_write_eof():
            writer.write_eof()

    task = asyncio.create_task(drain())
    try:
        while data := await reader.read(16384):
            await queue.put((time.monotonic() + wait, data))
        await queue.put((0, b""))
        await task
    except OSError:
        task.cancel()


class Relay(asyncio.DatagramProtocol):
    def __init__(self):
        self.client = None

    def connection_made(self, transport):
        self.transport = transport

    def datagram_received(self, data, addr):
        if self.client is None or addr == self.client:
            self.client = addr
            if data[3] == 1:
                host, at = socket.inet_ntoa(data[4:8]), 8
            elif data[3] == 3:
                host, at = names, 5 + data[4]
            else:
                return
            self.transport.sendto(data[at + 2 :], (host, struct.unpack(">H", data[at : at + 2])[0]))
        else:
            self.transport.sendto(b"\0\0\0\1" + socket.inet_aton(addr[0]) + struct.pack(">H", addr[1]) + data, self.client)


async def serve(reader, writer):
    try:
        count = (await reader.readexactly(2))[1]
        await reader.readexactly(count)
        if login == "-":
            writer.write(b"\5\0")
        else:
            writer.write(b"\5\2")
            size = (await reader.readexactly(2))[1]
            user = await reader.readexactly(size)
            password = await reader.readexactly((await reader.readexactly(1))[0])
            if f"{user.decode()}:{password.decode()}" != login:
                log("bad login")
                writer.write(b"\1\1")
                return writer.close()
            writer.write(b"\1\0")
        _, command, _, kind = await reader.readexactly(4)
        if kind == 1:
            host = named = socket.inet_ntoa(await reader.readexactly(4))
        elif kind == 3:
            named = (await reader.readexactly((await reader.readexactly(1))[0])).decode()
            host = names if named.endswith(".test") else named
        else:
            named, host = "ipv6", None
            await reader.readexactly(16)
        to = struct.unpack(">H", await reader.readexactly(2))[0]
        log({1: "connect", 2: "bind", 3: "udp"}[command], named, to)
        if command == 3 and udp:
            transport, _ = await asyncio.get_running_loop().create_datagram_endpoint(Relay, (bind, 0))
            writer.write(b"\5\0\0\1" + socket.inet_aton(bind) + struct.pack(">H", transport.get_extra_info("sockname")[1]))
            await reader.read()
            return transport.close()
        if command != 1 or not host:
            writer.write(b"\5\7\0\1\0\0\0\0\0\0")
            return writer.close()
        try:
            far, away = await asyncio.wait_for(asyncio.open_connection(host, to), 5)
        except (OSError, asyncio.TimeoutError):
            writer.write(b"\5\5\0\1\0\0\0\0\0\0")
            return writer.close()
        writer.write(b"\5\0\0\1\0\0\0\0\0\0")
        await asyncio.gather(pump(reader, away), pump(far, writer, True))
        away.close()
        writer.close()
    except (OSError, asyncio.IncompleteReadError):
        writer.close()


async def main():
    await asyncio.start_server(serve, bind, int(port))
    log("ready")
    await asyncio.Event().wait()


asyncio.run(main())
