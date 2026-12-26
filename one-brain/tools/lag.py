#!/usr/bin/env python3
"""Pretends to be the internet: passes a connection along late and unevenly. lag.py FROM_PORT TO_PORT DELAY_MS JITTER_MS"""
import asyncio, random, sys

listen, target, delay, jitter = (int(a) for a in sys.argv[1:5])


async def pipe(reader, writer):
    loop, queue = asyncio.get_running_loop(), asyncio.Queue()

    async def send():
        while (item := await queue.get()) is not None:
            due, data = item
            await asyncio.sleep(max(0, due - loop.time()))
            writer.write(data)
            await writer.drain()
        writer.close()

    sender = asyncio.create_task(send())
    try:
        while data := await reader.read(65536):
            queue.put_nowait((loop.time() + (delay + random.uniform(0, jitter)) / 1000, data))
    except ConnectionError:
        pass
    queue.put_nowait(None)
    await sender


async def join(reader, writer):
    other_reader, other_writer = await asyncio.open_connection("127.0.0.1", target)
    await asyncio.gather(pipe(reader, other_writer), pipe(other_reader, writer), return_exceptions=True)


async def main():
    async with await asyncio.start_server(join, "127.0.0.1", listen) as server:
        await server.serve_forever()

asyncio.run(main())
