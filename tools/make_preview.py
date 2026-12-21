#!/usr/bin/env python3
"""Renders docs/preview.gif (512x512, about 6 s) and docs/icon.png from the demo recordings."""
import os
import struct
import zlib

N, SIZE, FPS = 13, 512, 25
ROWS = [5, 9, 11, 11, 13, 13, 13, 13, 13, 11, 11, 9, 5]
PAD = ["..#######..", ".#########.", "##.#####.##", "#...###.#.#", "##.#####.##", "###########", "###.....###"]
CLIPS = [("catcher", 52), ("maze", 144), ("bricks", 14), ("tunnel", 60), ("snake", 205)]     # game, first frame
CLIP, ICON, WIPE = 28, 10, 5                                    # frames

os.chdir(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))


def led(x, y):
    return abs(x - 6) <= ROWS[y] // 2


def icon():
    f = [0] * (N * N)
    for r, line in enumerate(PAD):
        for c, ch in enumerate(line):
            if ch == "#":
                f[(r + 3) * N + c + 1] = 255
    return f


def clip(game, start):
    d = open("app/src/main/assets/demo/%s.bin" % game, "rb").read()
    return [list(d[i * N * N:(i + 1) * N * N]) for i in range(start, start + CLIP)]


def wipe(old, new):
    """Lets `new` sweep in from the left over its first frames."""
    out = []
    for i, f in enumerate(new):
        edge = (i + 1) * N // WIPE
        out.append([f[k] if k % N < edge else 255 if k % N == edge and led(k % N, k // N) else old[k] for k in range(N * N)])
    return out


LEDS = [(x, y, round(36 + x * 34.17), round(36 + y * 34.17)) for y in range(N) for x in range(N) if led(x, y)]
CLEAR, BLACK, GREY0, SHADES = 0, 1, 2, 61                       # palette: transparent, black, then LED greys
PALETTE = [(0, 0, 0), (0, 0, 0)] + [(28 + i * 227 // SHADES,) * 3 for i in range(SHADES + 1)]


def grey(v):
    return GREY0 + v * SHADES // 255


def picture(f):
    """Whole frame as palette indexes: a black disc with transparent corners."""
    img = bytearray(BLACK if (x - 255.5) ** 2 + (y - 255.5) ** 2 <= 256 ** 2 else CLEAR for y in range(SIZE) for x in range(SIZE))
    for x, y, left, top in LEDS:
        for j in range(top, top + 30):
            img[j * SIZE + left:j * SIZE + left + 30] = bytes([grey(f[y * N + x])]) * 30
    return img


def lzw(data, bits=6):
    clear, end = 1 << bits, (1 << bits) + 1
    out, acc, n = bytearray(), 0, 0
    table, size, code = {}, bits + 1, clear
    acc, n, prefix = clear, size, -1
    for b in data:
        key = prefix << 8 | b
        if prefix < 0:
            prefix = b
        elif key in table:
            prefix = table[key]
        else:
            acc |= prefix << n
            n += size
            new = end + 1 + len(table)
            table[key] = new
            if new == 1 << size:
                size += 1
            if new == 4095:
                acc |= clear << n
                n += size
                table, size = {}, bits + 1
            while n >= 8:
                out.append(acc & 255)
                acc >>= 8
                n -= 8
            prefix = b
    acc |= prefix << n
    n += size
    if end + 1 + len(table) == 1 << size and size < 12:
        size += 1
    acc |= end << n
    n += size
    out += acc.to_bytes((n + 7) // 8, "little")
    return bytes([bits]) + b"".join(bytes([len(out[i:i + 255])]) + out[i:i + 255] for i in range(0, len(out), 255)) + b"\0"


def gif(path, frames):
    """Every frame after the first stores only the LEDs that changed."""
    out = b"GIF89a" + struct.pack("<HHBBB", SIZE, SIZE, 0xF5, 0, 0) + b"".join(map(bytes, PALETTE))
    out += b"\x21\xFF\x0BNETSCAPE2.0\x03\x01\0\0\0"
    shown, i = None, 0
    while i < len(frames):
        f, wait = frames[i], 1
        while i + wait < len(frames) and frames[i + wait] == f:
            wait += 1
        i += wait
        if shown is None:
            x0, y0, w, h, data = 0, 0, SIZE, SIZE, picture(f)
        else:
            diff = [(x, y, left, top) for x, y, left, top in LEDS if grey(f[y * N + x]) != grey(shown[y * N + x])] or LEDS[:1]
            x0, y0 = min(d[2] for d in diff), min(d[3] for d in diff)
            w, h = max(d[2] for d in diff) + 30 - x0, max(d[3] for d in diff) + 30 - y0
            data = bytearray(w * h)                             # transparent = unchanged
            for x, y, left, top in diff:
                for j in range(top - y0, top - y0 + 30):
                    data[j * w + left - x0:j * w + left - x0 + 30] = bytes([grey(f[y * N + x])]) * 30
        out += b"\x21\xF9\x04" + struct.pack("<BHB", 0x05, wait * 100 // FPS, CLEAR) + b"\0"
        out += b"\x2C" + struct.pack("<HHHHB", x0, y0, w, h, 0) + lzw(data)
        shown = f
    with open(path, "wb") as o:
        o.write(out + b"\x3B")


def png(path, f):
    img = picture(f)
    chunk = lambda kind, d: struct.pack(">I", len(d)) + kind + d + struct.pack(">I", zlib.crc32(kind + d))
    rows = b"".join(b"\0" + bytes(img[y * SIZE:(y + 1) * SIZE]) for y in range(SIZE))
    with open(path, "wb") as o:
        o.write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", SIZE, SIZE, 8, 3, 0, 0, 0))
                + chunk(b"PLTE", b"".join(map(bytes, PALETTE))) + chunk(b"tRNS", b"\0") + chunk(b"IDAT", zlib.compress(rows, 9)) + chunk(b"IEND", b""))


frames = [icon()] * ICON
for game, start in CLIPS:
    frames += wipe(frames[-1], clip(game, start))
frames += wipe(frames[-1], [icon()] * WIPE)                     # back to the first frame, so the loop is seamless
gif("docs/preview.gif", frames)
png("docs/icon.png", icon())
print("%d frames, %.1f s, %d kB" % (len(frames), len(frames) / FPS, os.path.getsize("docs/preview.gif") // 1024))
