#!/usr/bin/env python3
"""Generate Map++'s mod menu icon: the minimap as the HUD draws it, with a compass.

Pure stdlib PNG reader and writer (zlib + struct) so it runs without Pillow,
the same script generated art approach as the rest of the suite. Deterministic:
re-running produces identical bytes. Source pixels are read straight out of the
vanilla Minecraft jar and scaled nearest neighbour, never smoothed.

Usage: python3 generate_icon.py [path/to/minecraft.jar]
"""

import glob
import os
import struct
import sys
import zipfile
import zlib

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "src/main/resources/assets/map-plus-plus/icon.png")

CLEAR = (0, 0, 0, 0)
_JAR = None


def minecraft_version():
    """The version this mod targets, so the icon is cut from the same jar the
    mod is built against rather than whatever happens to be cached."""
    path = os.path.join(HERE, "gradle.properties")
    if not os.path.exists(path):
        return None
    for line in open(path):
        key, sep, value = line.partition("=")
        if sep and key.strip() == "minecraft_version":
            return value.strip()
    return None


def find_jar():
    """Loom caches the remapped Minecraft jars after a build; that is where the
    vanilla art comes from. Override with an argument or $MINECRAFT_JAR."""
    global _JAR
    if _JAR:
        return _JAR
    if len(sys.argv) > 1:
        _JAR = sys.argv[1]
        return _JAR
    if os.environ.get("MINECRAFT_JAR"):
        _JAR = os.environ["MINECRAFT_JAR"]
        return _JAR
    cache = os.path.expanduser("~/.gradle/caches/fabric-loom")
    names = ("minecraft-merged.jar", "minecraft-client.jar")
    found = []
    version = minecraft_version()
    if version:
        for name in names:
            found += glob.glob(os.path.join(cache, version, name))
    if not found:
        for name in names:
            found += glob.glob(os.path.join(cache, "*", name))
    if not found:
        sys.exit("no cached Minecraft jar found: build the mod once, "
                 "or pass a jar path as the first argument")
    _JAR = max(found, key=os.path.getmtime)
    return _JAR


def vanilla(name):
    """Read assets/minecraft/textures/<name> out of the vanilla jar."""
    with zipfile.ZipFile(find_jar()) as jar:
        return decode_png(jar.read("assets/minecraft/textures/" + name))


def decode_png(data):
    """Minimal PNG reader: no interlacing, every colour type and bit depth
    vanilla actually ships. Returns rows of RGBA tuples."""
    pos = 8
    idat = b""
    width = height = depth = ctype = None
    palette = trns = None
    while pos < len(data):
        (length,) = struct.unpack(">I", data[pos:pos + 4])
        tag = data[pos + 4:pos + 8]
        body = data[pos + 8:pos + 8 + length]
        pos += 12 + length
        if tag == b"IHDR":
            width, height, depth, ctype, _, _, interlace = struct.unpack(">IIBBBBB", body)
            assert interlace == 0, "interlaced PNG not supported"
        elif tag == b"PLTE":
            palette = body
        elif tag == b"tRNS":
            trns = body
        elif tag == b"IDAT":
            idat += body
        elif tag == b"IEND":
            break

    channels = {0: 1, 2: 3, 3: 1, 4: 2, 6: 4}[ctype]
    stride = (width * channels * depth + 7) // 8
    step = max(1, (channels * depth) // 8)
    raw = zlib.decompress(idat)
    out = bytearray(stride * height)
    prev = bytearray(stride)
    p = 0
    for y in range(height):
        filt = raw[p]
        p += 1
        line = bytearray(raw[p:p + stride])
        p += stride
        if filt == 1:
            for i in range(step, stride):
                line[i] = (line[i] + line[i - step]) & 0xFF
        elif filt == 2:
            for i in range(stride):
                line[i] = (line[i] + prev[i]) & 0xFF
        elif filt == 3:
            for i in range(stride):
                a = line[i - step] if i >= step else 0
                line[i] = (line[i] + ((a + prev[i]) >> 1)) & 0xFF
        elif filt == 4:
            for i in range(stride):
                a = line[i - step] if i >= step else 0
                b = prev[i]
                c = prev[i - step] if i >= step else 0
                pa, pb, pc = abs(b - c), abs(a - c), abs(a + b - 2 * c)
                pr = a if (pa <= pb and pa <= pc) else (b if pb <= pc else c)
                line[i] = (line[i] + pr) & 0xFF
        out[y * stride:(y + 1) * stride] = line
        prev = line

    pixels = []
    if depth < 8:
        per = 8 // depth
        mask = (1 << depth) - 1
        for y in range(height):
            base = y * stride
            row = []
            for x in range(width):
                i = x * channels
                value = (out[base + i // per] >> (8 - depth * (i % per + 1))) & mask
                if ctype == 3:
                    r, g, b = palette[value * 3:value * 3 + 3]
                    a = trns[value] if trns and value < len(trns) else 255
                    row.append((r, g, b, a))
                else:
                    v = value * 255 // mask
                    row.append((v, v, v, 255))
            pixels.append(row)
        return pixels

    for y in range(height):
        base = y * stride
        row = []
        for x in range(width):
            i = base + x * channels
            if ctype == 6:
                row.append(tuple(out[i:i + 4]))
            elif ctype == 2:
                row.append((out[i], out[i + 1], out[i + 2], 255))
            elif ctype == 4:
                row.append((out[i], out[i], out[i], out[i + 1]))
            elif ctype == 0:
                row.append((out[i], out[i], out[i], 255))
            else:
                r, g, b = palette[out[i] * 3:out[i] * 3 + 3]
                a = trns[out[i]] if trns and out[i] < len(trns) else 255
                row.append((r, g, b, a))
        pixels.append(row)
    return pixels


def write_png(path, pixels):
    """pixels: rows of RGBA tuples."""
    height = len(pixels)
    width = len(pixels[0])
    raw = b"".join(b"\x00" + b"".join(bytes(px) for px in row) for row in pixels)

    def chunk(tag, body):
        c = tag + body
        return struct.pack(">I", len(body)) + c + struct.pack(">I", zlib.crc32(c))

    ihdr = struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)
    png = (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr)
           + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(png)
    print("wrote %s (%dx%d)" % (path, width, height))


def scale(pixels, n):
    """Nearest neighbour only: these are pixel textures, never smooth them."""
    return [[px for px in row for _ in range(n)] for row in pixels for _ in range(n)]


def blank(w, h, colour=CLEAR):
    return [[colour] * w for _ in range(h)]


def paste(dst, src, ox, oy):
    """Alpha-over: vanilla sprites are either opaque or clear, so this is a cut."""
    for y, row in enumerate(src):
        for x, px in enumerate(row):
            if px[3] and 0 <= oy + y < len(dst) and 0 <= ox + x < len(dst[0]):
                dst[oy + y][ox + x] = px


def nine_slice(tex, edge, w, h):
    """Resize a frame texture to w x h without scaling a texel: corners kept,
    edges and middle repeated from the texture's own rows and columns."""
    tw, th = len(tex[0]), len(tex)

    def pick(i, size, tsize):
        if i < edge:
            return i
        if i >= size - edge:
            return tsize - (size - i)
        return edge + (i - edge) % (tsize - 2 * edge)

    return [[tex[pick(y, h, th)][pick(x, w, tw)] for x in range(w)] for y in range(h)]


def outline(pixels, colour):
    """A 1px ring around everything opaque, so the shape holds on any ground."""
    h, w = len(pixels), len(pixels[0])
    out = [row[:] for row in pixels]
    for y in range(h):
        for x in range(w):
            if pixels[y][x][3]:
                continue
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                nx, ny = x + dx, y + dy
                if 0 <= nx < w and 0 <= ny < h and pixels[ny][nx][3]:
                    out[y][x] = colour
                    break
    return out


# Vanilla MapColor bases, and the brightness steps a map shades them by:
# lower than the block to the north, level, higher (MapColor.Brightness).
def shades(r, g, b):
    return tuple(tuple(c * m // 255 for c in (r, g, b)) + (255,) for m in (180, 220, 255))

WATER = shades(64, 64, 255)
GRASS = shades(127, 178, 56)
SAND = shades(247, 233, 163)
PLANT = shades(0, 124, 0)
WOOD = shades(143, 119, 72)
DIRT = shades(151, 109, 77)
STONE = shades(112, 112, 112)

LEGEND = {
    "~": WATER[0], "-": WATER[1], "=": WATER[2],
    "q": GRASS[0], "g": GRASS[1], "G": GRASS[2],
    "z": SAND[0], "s": SAND[1], "S": SAND[2],
    "k": PLANT[0], "t": PLANT[1], "T": PLANT[2],
    "R": WOOD[0], "r": WOOD[1], "w": WOOD[2],
    "P": DIRT[0], "p": DIRT[1],
    "o": STONE[1],
}

# The ground a map in the slot shows, one character per map pixel, north up:
# a village of plank roofs on a dirt path, woods to the east, and a beach
# running down to the sea in the south-west. The wearer stands mid-map.
TERRAIN = """
gGggwwwwwggTTgTTgggTTgTTg
ggggrrrrrgTttTtkgqTtttTtt
gqggRRRRRgkttkkggqtttkttk
ggggpgggggqkkqggggkkkgkkq
GgggpgggpppppppppgggGgggg
gpppppppppggggggpgggggTTg
gpgwwwwwgggwwwwgpgggTTtTT
gpgrrrrrgggrrrrgpggTttttt
gpgRRRRRgggRRRRgpggtkttkk
gpggggggggggggggpgggkkqgg
gpppppppppppppppppgggggGg
gpgtktktgggggggggggGggTTg
Gpgtktktgggggggggggggtttt
gpgtktktgggggggggggggTttk
gpgggggggggggggggggggtkkt
gpggssggggggggggggggggkkq
ggsSSsgggggggggwwwwgggggg
sSS==SsggggggggrrrrgggGgg
S=====SsgggggggRRRRgggggg
==-=-==SsggggggggpgggggqG
-=-~-~-==SsggggggpGgggggg
-~-~~~-~-==SsggggpgggGggg
~-~~~~~~~-~==SSggpggggggg
~~~~~~~~~~-~-==SSsggggggg
~~~~~~~~~~~~-~-==SSssgggg
"""


def terrain():
    rows = [line for line in TERRAIN.strip().splitlines()]
    assert len(rows) == 25 and all(len(r) == 25 for r in rows), [len(r) for r in rows]
    return [[LEGEND[c] for c in row] for row in rows]


def minimap(px=4):
    """The minimap as the HUD draws it: vanilla's map paper round the map's
    own colours, and the wearer's white arrow laid on top in the middle."""
    ground = scale(terrain(), px)
    inner = len(ground)
    border = 6
    size = inner + 2 * border
    frame = nine_slice(scale(vanilla("map/map_background.png"), 2), 8, size, size)
    paste(frame, ground, border, border)
    arrow = scale(vanilla("map/decorations/player.png"), px)
    centre = border + inner // 2
    paste(frame, arrow, centre - len(arrow[0]) // 2 , centre - len(arrow) // 2 - px // 2)
    return frame


def build_icon():
    """The minimap filling the icon from the top-left, and a compass laid
    over its bottom-right corner for the slot beside the map's."""
    icon = blank(128, 128)
    paste(icon, minimap(4), 0, 0)
    compass = scale(vanilla("item/compass_28.png"), 4)
    paste(icon, compass, 128 - 64, 128 - 64 + 8)
    return outline(icon, (40, 30, 20, 255))


if __name__ == "__main__":
    icon = build_icon()
    assert len(icon) == 128 and len(icon[0]) == 128, "mod menu icons are 128x128"
    write_png(OUT, icon)
