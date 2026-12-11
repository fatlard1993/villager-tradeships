#!/usr/bin/env python3
"""Generate Villager Tradeships' mod menu icon: a villager trading ship under
way on a clear morning, side on. An oak hull stepped out at the rail, a
forecastle and a raised stern castle with its cabin window lit; one mast
carrying a white sail with a green band; the house flag, a lime lozenge in a
border on green, flying from the stern. The captain stands on the forecastle
in a peaked cap and navy reefer jacket. Against a pale green sky, so it is told
apart from Pillager Pirates' dusk and Big Boats' blue at a glance.

Everything is at one texture pixel to an icon pixel: the hull, mast and sail
are vanilla oak, log and wool tiled flat; the flag is laid from vanilla's own
banner pattern masks, dyed as the game dyes them; the captain is cut front-on
from vanilla's villager sheets with this mod's captain overlay drawn over them,
box by box as the villager model has them. A dark rim round each piece keeps
the silhouette at 32px.

Pure stdlib PNG reader and writer (zlib + struct) so it runs without Pillow.
Deterministic: re-running produces identical bytes.

Usage: python3 generate_icon.py [path/to/minecraft.jar]
"""

import glob
import os
import struct
import sys
import zipfile
import zlib

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, "src/main/resources/assets/villager-tradeships-justfatlard")
OUT = os.path.join(ASSETS, "icon.png")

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


def own(name):
    """Read one of this mod's own textures."""
    with open(os.path.join(ASSETS, "textures", name), "rb") as f:
        return decode_png(f.read())


SIZE = 128
SKY = (0xB4, 0xDC, 0xC0, 0xFF)
RIM = (0x14, 0x12, 0x18, 0xFF)
WATER = (0x3F, 0x76, 0xE4)          # vanilla's ocean water tint
LAMP = ((0xF0, 0xC0, 0x50, 0xFF), (0xC8, 0x90, 0x30, 0xFF))
SEA_Y = 104                         # waterline
DECK = 80                           # main deck
# vanilla's dye colours, and the house flag's layers in the order the game
# lays them (TradeshipPiece.houseFlag)
DYE = {"green": (0x5E, 0x7C, 0x16), "lime": (0x80, 0xC7, 0x1F)}
HOUSE_FLAG = (("base", "green"), ("rhombus", "lime"), ("border", "lime"))


def crop(tex, x, y, w, h):
    return [row[x:x + w] for row in tex[y:y + h]]


def mirror(tex):
    return [row[::-1] for row in tex]


def turn(tex):
    """A texture turned a quarter, for a log lying on its side."""
    return [list(row) for row in zip(*tex[::-1])]


def tinted(tex, colour):
    return [[(p[0] * colour[0] // 255, p[1] * colour[1] // 255,
              p[2] * colour[2] // 255, p[3]) for p in row] for row in tex]


def layer():
    return [[None] * SIZE for _ in range(SIZE)]


def tile(lay, x0, y0, x1, y1, tex):
    """Fill a rectangle with a texture tiled at 1:1 from the icon's origin."""
    th, tw = len(tex), len(tex[0])
    for y in range(max(0, y0), min(SIZE, y1)):
        for x in range(max(0, x0), min(SIZE, x1)):
            p = tex[y % th][x % tw]
            if p[3] >= 128:
                lay[y][x] = p[:3] + (255,)


def blit(lay, img, x0, y0):
    for y, row in enumerate(img):
        for x, p in enumerate(row):
            if p[3] >= 128 and 0 <= x0 + x < SIZE and 0 <= y0 + y < SIZE:
                lay[y0 + y][x0 + x] = p[:3] + (255,)


def stamp(canvas, lay, outline=RIM):
    """Lay a layer over the canvas with a 1px dark line round its shape."""
    for y in range(SIZE):
        for x in range(SIZE):
            if lay[y][x] is not None:
                canvas[y][x] = lay[y][x]
            elif outline and any(
                    0 <= x + dx < SIZE and 0 <= y + dy < SIZE
                    and lay[y + dy][x + dx] is not None
                    for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                canvas[y][x] = outline


def house_flag():
    """The front of the house flag, 20x40: each pattern mask from the banner
    sheet's front face, dyed and blended over the last."""
    face = [[(0, 0, 0, 0)] * 20 for _ in range(40)]
    for pattern, dye in HOUSE_FLAG:
        mask = crop(vanilla("entity/banner/%s.png" % pattern), 1, 1, 20, 40)
        c = DYE[dye]
        for y in range(40):
            for x in range(20):
                p = mask[y][x]
                if not p[3]:
                    continue
                a = p[3] / 255
                q = face[y][x]
                face[y][x] = tuple(int(p[i] * c[i] // 255 * a + q[i] * (1 - a))
                                   for i in range(3)) + (255,)
    return face


def captain():
    """A villager in this mod's captain overlay, front on, 16x34, over the
    layers the game draws under it: the villager, its plains clothes and an
    expert's gold badge. The villager model's boxes, each cut at its front
    face: legs 4x12x4 at 0,22, body 8x12x6 at 16,20, robe 8x20x6 at 0,38, the
    crossed arms (upper 4x8x4 at 44,22, the forearm bar 8x4x4 at 40,38), head
    8x10x8 at 0,0, its hat shell at 32,0 and the nose 2x4x2 at 24,0."""
    sheet = [row[:] for row in vanilla("entity/villager/villager.png")]
    for layer_sheet in (vanilla("entity/villager/type/plains.png"),
                        vanilla("entity/villager/profession_level/gold.png"),
                        own("entity/crew/captain.png")):
        for y, row in enumerate(layer_sheet):
            for x, p in enumerate(row):
                if p[3] >= 128:
                    sheet[y][x] = p
    img = [[(0, 0, 0, 0)] * 16 for _ in range(34)]
    leg, upper = crop(sheet, 4, 26, 4, 12), crop(sheet, 48, 26, 4, 8)
    for part, x, y in ((leg, 4, 22), (mirror(leg), 8, 22),
                       (crop(sheet, 22, 26, 8, 12), 4, 10),
                       (crop(sheet, 6, 44, 8, 20), 4, 10),
                       (upper, 0, 11), (mirror(upper), 12, 11),
                       (crop(sheet, 44, 42, 8, 4), 4, 15),
                       (crop(sheet, 8, 8, 8, 10), 4, 0),
                       (crop(sheet, 40, 8, 8, 10), 4, 0),
                       (crop(sheet, 26, 2, 2, 4), 7, 6)):
        for v, row in enumerate(part):
            for u, p in enumerate(row):
                if p[3] >= 128 and y + v < 34:
                    img[y + v][x + u] = p
    return img


def build_icon():
    planks = vanilla("block/oak_planks.png")
    log = vanilla("block/spruce_log.png")
    beam = turn(log)
    wool = vanilla("block/white_wool.png")
    band = vanilla("block/green_wool.png")
    water = tinted(vanilla("block/water_still.png")[:16], WATER)   # first frame

    canvas = [[SKY] * SIZE for _ in range(SIZE)]

    # the mast and the stern's flagpole, behind everything
    back = layer()
    tile(back, 60, 6, 66, DECK, log)
    tile(back, 101, 2, 104, DECK - 16, log)
    stamp(canvas, back)

    sail = layer()
    tile(sail, 34, 10, 92, 14, beam)          # the yard
    top, bottom = 14, 62
    for y in range(top, bottom):
        for x in range(36, 90):
            t = band if 34 <= y < 42 else wool
            sail[y][x] = t[y % 16][x % 16][:3] + (255,)
    stamp(canvas, sail)

    ship = layer()
    # the hull, stepping in toward the keel
    for y0, x0, x1 in ((DECK, 6, 122), (DECK + 8, 10, 120),
                       (DECK + 16, 16, 116), (DECK + 24, 24, 110)):
        tile(ship, x0, y0, x1, y0 + 8, planks)
    tile(ship, 6, DECK + 6, 122, DECK + 10, beam)        # the wale
    tile(ship, 4, DECK - 10, 28, DECK, planks)           # forecastle
    tile(ship, 4, DECK - 14, 28, DECK - 10, beam)
    tile(ship, 86, DECK - 18, 124, DECK, planks)         # stern castle
    tile(ship, 86, DECK - 22, 124, DECK - 18, beam)
    for x in range(30, 86, 10):                          # rail
        tile(ship, x, DECK - 8, x + 2, DECK, planks)
    tile(ship, 28, DECK - 8, 86, DECK - 6, beam)
    for y in range(DECK - 13, DECK - 6):                 # the cabin window, lit
        for x in range(98, 106):
            ship[y][x] = LAMP[0] if (y + x) % 7 else LAMP[1]
    stamp(canvas, ship)

    flag = layer()
    blit(flag, house_flag(), 104, 4)
    stamp(canvas, flag)

    crew = layer()
    blit(crew, captain(), 12, DECK - 14 - 34)
    stamp(canvas, crew)

    sea = layer()
    tile(sea, 0, SEA_Y, SIZE, SIZE, water)
    stamp(canvas, sea, None)
    return canvas


if __name__ == "__main__":
    write_png(OUT, build_icon())
