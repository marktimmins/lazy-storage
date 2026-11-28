"""Generates Lazy Storage's 16x16 textures (vanilla style) as PNGs. Pure Python, no image libraries.

    python scripts/gen_textures.py                 # write textures into common/src/main/resources/assets/lazystorage
    python scripts/gen_textures.py --preview X.png --vanilla DIR
                                                   # also write an 8x preview sheet; DIR holds vanilla's
                                                   # assets/minecraft/textures (for the planks under the chest overlays)

Design notes (SPEC.md decision 51):
- The Lazy Chest body stays vanilla birch planks (dyeable through the block tint, and restyled by resource packs,
  including high-resolution ones). Our textures are untinted overlays on top of it: a dark wood frame with iron
  corner brackets, and an iron latch on the front.
- Controller and connector are full custom textures in a dark metal casing with cyan "network" accents.
- Item icons are drawn here too; the four stack upgrades share one shape in their tier's colours.
Drawing is done in code (rectangles, mirrored corner stamps) rather than hand-typed grids, so changes stay easy.
"""
import os
import random
import struct
import sys
import zlib

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
ASSETS = os.path.join(ROOT, 'common', 'src', 'main', 'resources', 'assets', 'lazystorage', 'textures')


# ---- tiny PNG codec -------------------------------------------------------------------------------------------

def write_png(path, pixels, width, height):
    """pixels: list of (r, g, b, a) rows-first."""
    raw = bytearray()
    for y in range(height):
        raw.append(0)
        for x in range(width):
            raw.extend(pixels[y * width + x])
    def chunk(tag, data):
        return struct.pack('>I', len(data)) + tag + data + struct.pack('>I', zlib.crc32(tag + data) & 0xffffffff)
    png = b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', width, height, 8, 6, 0, 0, 0))
    png += chunk(b'IDAT', zlib.compress(bytes(raw), 9)) + chunk(b'IEND', b'')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'wb') as f:
        f.write(png)


def read_png(path):
    """Reads 8-bit RGB/RGBA/palette/grey PNGs (enough for vanilla textures). Returns (pixels, width, height)."""
    data = open(path, 'rb').read()
    pos, idat, palette, trns = 8, b'', None, None
    while pos < len(data):
        length, tag = struct.unpack('>I4s', data[pos:pos + 8])
        body = data[pos + 8:pos + 8 + length]
        if tag == b'IHDR':
            width, height, depth, ctype = struct.unpack('>IIBB', body[:10])
        elif tag == b'PLTE':
            palette = [tuple(body[i:i + 3]) for i in range(0, len(body), 3)]
        elif tag == b'tRNS':
            trns = body
        elif tag == b'IDAT':
            idat += body
        pos += 12 + length
    assert depth == 8 or ctype in (0, 3), 'only 8-bit colour PNGs (palette/grey may be 1-8 bit)'
    channels = {0: 1, 2: 3, 3: 1, 4: 2, 6: 4}[ctype]
    raw = zlib.decompress(idat)
    stride = (width * channels * depth + 7) // 8
    bpp = max(1, channels * depth // 8)
    rows, prev, i = [], bytearray(stride), 0
    for _ in range(height):
        ftype, line = raw[i], bytearray(raw[i + 1:i + 1 + stride])
        i += 1 + stride
        for x in range(stride):
            a = line[x - bpp] if x >= bpp else 0
            b, c = prev[x], (prev[x - bpp] if x >= bpp else 0)
            if ftype == 1:
                line[x] = (line[x] + a) & 255
            elif ftype == 2:
                line[x] = (line[x] + b) & 255
            elif ftype == 3:
                line[x] = (line[x] + (a + b) // 2) & 255
            elif ftype == 4:
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                line[x] = (line[x] + (a if pa <= pb and pa <= pc else b if pb <= pc else c)) & 255
        prev = line
        if depth < 8:  # unpack sub-byte samples (palette / grey)
            per = 8 // depth
            line = bytearray((line[k // per] >> (8 - depth * (k % per + 1))) & ((1 << depth) - 1) for k in range(width))
            if ctype == 0:
                line = bytearray(v * 255 // ((1 << depth) - 1) for v in line)
        rows.append(line)
    pixels = []
    for line in rows:
        for x in range(width):
            px = line[x * channels:(x + 1) * channels]
            if ctype == 6:
                pixels.append(tuple(px))
            elif ctype == 2:
                pixels.append((px[0], px[1], px[2], 255))
            elif ctype == 0:
                pixels.append((px[0], px[0], px[0], 255))
            elif ctype == 4:
                pixels.append((px[0], px[0], px[0], px[1]))
            else:
                r, g, b = palette[px[0]]
                alpha = trns[px[0]] if trns and px[0] < len(trns) else 255
                pixels.append((r, g, b, alpha))
    return pixels, width, height


# ---- canvas ---------------------------------------------------------------------------------------------------

def hexc(h, a=255):
    h = h.lstrip('#')
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)


CLEAR = (0, 0, 0, 0)


class Canvas:
    def __init__(self, fill=CLEAR):
        self.px = [[fill for _ in range(16)] for _ in range(16)]

    def set(self, x, y, color):
        if 0 <= x < 16 and 0 <= y < 16 and color is not None:
            self.px[y][x] = color

    def rect(self, x0, y0, x1, y1, color):
        """Filled, inclusive."""
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                self.set(x, y, color)

    def outline(self, x0, y0, x1, y1, color):
        for x in range(x0, x1 + 1):
            self.set(x, y0, color)
            self.set(x, y1, color)
        for y in range(y0, y1 + 1):
            self.set(x0, y, color)
            self.set(x1, y, color)

    def stamp(self, x, y, rows, palette, flip_x=False, flip_y=False):
        """Draws an ASCII stamp; '.' is skipped."""
        h, w = len(rows), len(rows[0])
        for j, row in enumerate(rows):
            for i, ch in enumerate(row):
                if ch == '.':
                    continue
                self.set(x + (w - 1 - i if flip_x else i), y + (h - 1 - j if flip_y else j), palette[ch])

    def noise(self, x0, y0, x1, y1, colors, seed):
        rng = random.Random(seed)
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                self.set(x, y, rng.choice(colors))

    def pixels(self):
        return [p for row in self.px for p in row]

    def save(self, name):
        write_png(os.path.join(ASSETS, name + '.png'), self.pixels(), 16, 16)
        return self


# ---- palettes -------------------------------------------------------------------------------------------------

WOOD = {'D': hexc('4a311d'), 'd': hexc('6a4729'), 'e': hexc('86603a')}
IRON = {'W': hexc('f2f2f2'), 'M': hexc('c4c4c4'), 'm': hexc('8e8e8e'), 'r': hexc('5a5a5a'), 'K': hexc('2a2a2a')}
CASING = {'B': hexc('1f2126'), 'b': hexc('2c2f36'), 'c1': hexc('3a3d45'), 'c2': hexc('3f424b'), 'c3': hexc('363941'),
          'hi': hexc('50545f'), 'lo': hexc('2a2c32')}
CYAN = {'g': hexc('b8fff6'), 'c': hexc('46e0d6'), 'C': hexc('1d9f97'), 'k': hexc('0c3a38')}
RED = {'R': hexc('e0321f'), 'q': hexc('8f1a0c')}

BRACKET = [  # top-left iron corner bracket; mirrored for the other corners
    'KmMM',
    'mWMm',
    'MMr.',
    'Mm..',
]


# ---- Lazy Chest overlays --------------------------------------------------------------------------------------

def chest_frame():
    c = Canvas()
    c.outline(0, 0, 15, 15, WOOD['D'])
    c.outline(1, 1, 14, 14, WOOD['d'])
    for x in range(2, 14):  # bevel: lighter inner top edge
        c.set(x, 1, WOOD['e'])
    for y in range(2, 14):
        c.set(1, y, WOOD['e'])
    return c


# Greyscale so the game can tint it by stack tier (LazyStorageClient.cornerTint): wood, iron, gold, diamond, netherite.
CORNER_GREY = {'W': hexc('ffffff'), 'M': hexc('d6d6d6'), 'm': hexc('a2a2a2'), 'r': hexc('6c6c6c'), 'K': hexc('343434')}
CORNER_TINTS = ['9a7650', 'ffffff', 'f5c935', '55e6dc', '5a4f52']  # keep in step with LazyStorageClient


def chest_corners():
    c = Canvas()
    c.stamp(0, 0, BRACKET, CORNER_GREY)
    c.stamp(12, 0, BRACKET, CORNER_GREY, flip_x=True)
    c.stamp(0, 12, BRACKET, CORNER_GREY, flip_y=True)
    c.stamp(12, 12, BRACKET, CORNER_GREY, flip_x=True, flip_y=True)
    return c


def chest_front():
    c = chest_frame()
    # Iron latch in the middle. The front icon's frame (chest_icon_frame) covers it when the chest shows an item;
    # the label sits above.
    c.stamp(6, 6, [
        'KMMK',
        'MWMm',
        'mMmm',
        'KrrK',
    ], IRON)
    return c


# Drawn by LazyChestRenderer behind the front icon: an 8x8 iron frame around a dark backdrop, in the top-left of
# the canvas (the renderer maps UV 0-0.5), so one texel is one block pixel when drawn half a block wide.
FRAME_BACK = {'b': hexc('231a14'), 'B': hexc('33271e')}


def chest_icon_frame():
    c = Canvas()
    c.rect(1, 1, 6, 6, FRAME_BACK['B'])
    for i in range(1, 7):  # inner shadow under the top and left edges
        c.set(i, 1, FRAME_BACK['b'])
        c.set(1, i, FRAME_BACK['b'])
    for i in range(1, 7):
        c.set(i, 0, IRON['M'])
        c.set(0, i, IRON['M'])
        c.set(i, 7, IRON['r'])
        c.set(7, i, IRON['r'])
    for x, y in ((0, 0), (7, 0), (0, 7), (7, 7)):
        c.set(x, y, IRON['K'])
    return c


# ---- metal casing blocks --------------------------------------------------------------------------------------

def casing(seed):
    c = Canvas()
    c.noise(1, 1, 14, 14, [CASING['c1'], CASING['c2'], CASING['c3'], CASING['c1']], seed)
    c.outline(0, 0, 15, 15, CASING['B'])
    for i in range(1, 15):  # bevel
        c.set(i, 1, CASING['hi'])
        c.set(1, i, CASING['hi'])
        c.set(i, 14, CASING['lo'])
        c.set(14, i, CASING['lo'])
    return c


def bolts(c):
    for x, y in ((2, 2), (13, 2), (2, 13), (13, 13)):
        c.set(x, y, IRON['M'])


def controller_side():
    c = casing(11)
    bolts(c)
    # Screen showing a grid of stored items
    c.rect(3, 4, 12, 11, CASING['B'])
    c.rect(4, 5, 11, 10, CYAN['k'])
    for gx, gy, col in ((5, 6, 'c'), (8, 6, 'C'), (5, 9, 'C'), (8, 9, 'c')):
        c.rect(gx, gy, gx + 1, gy, CYAN[col])
        c.set(gx + 2, gy, CYAN['k'])
    c.set(5, 6, CYAN['g'])
    c.set(10, 9, CYAN['c'])
    # Status lights
    c.set(11, 12, RED['R'])
    c.set(9, 12, CYAN['c'])
    return c


def controller_top():
    c = casing(12)
    bolts(c)
    c.stamp(4, 4, [
        '..BBBB..',
        '.BCccCB.',
        'BCcggcCB',
        'BcgggcCB',
        'BcggcCCB',
        'BCcccCCB',
        '.BCCCCB.',
        '..BBBB..',
    ], {**CYAN, 'B': CASING['B']})
    return c


def controller_bottom():
    c = casing(13)
    bolts(c)
    c.rect(6, 6, 9, 9, CASING['b'])
    return c


def connector_front():
    c = casing(21)
    bolts(c)
    c.rect(3, 3, 12, 12, IRON['m'])
    c.outline(3, 3, 12, 12, IRON['r'])
    for i in range(4, 12):
        c.set(i, 4, IRON['M'])
        c.set(4, i, IRON['M'])
    c.rect(5, 5, 10, 10, hexc('0d0e10'))
    c.outline(5, 5, 10, 10, CYAN['C'])
    for x, y in ((5, 5), (10, 5), (5, 10), (10, 10)):
        c.set(x, y, CYAN['c'])
    return c


def connector_side():
    c = casing(22)
    bolts(c)
    # A data line running towards the front face, with a chevron
    c.rect(2, 7, 13, 8, CASING['B'])
    for x in range(3, 13):
        c.set(x, 7, CYAN['C'] if x % 3 else CYAN['c'])
    return c


def connector_top():
    c = casing(23)
    bolts(c)
    c.rect(6, 6, 9, 9, CASING['B'])
    c.rect(7, 7, 8, 8, CYAN['c'])
    return c


# ---- items ----------------------------------------------------------------------------------------------------

def linking_wand():
    c = Canvas()
    shaft_light, shaft_dark, shaft_out = hexc('a0763f'), hexc('6b4a26'), hexc('3b2812')
    for i in range(10):  # diagonal shaft from bottom-left to top-right
        x, y = 2 + i, 13 - i
        c.set(x, y, shaft_light)
        c.set(x + 1, y, shaft_dark)
        c.set(x, y + 1, shaft_out)
    c.set(1, 14, shaft_out)
    c.set(2, 14, shaft_out)
    # Iron collar and glowing pearl tip
    c.set(11, 4, IRON['M'])
    c.set(12, 4, IRON['m'])
    c.set(11, 5, IRON['m'])
    c.stamp(11, 0, [
        '.kk..',
        'kgck.',
        'kccCk',
        '.kCk.',
    ], {**CYAN, 'k': hexc('0d4f4a')})
    return c


def range_upgrade():
    c = Canvas()
    purple = {'L': hexc('e3c4ff'), 'P': hexc('a477e6'), 'p': hexc('6b3fb0'), 'o': hexc('2e1a52')}
    # Circuit card
    c.rect(3, 9, 12, 14, CASING['c1'])
    c.outline(3, 9, 12, 14, CASING['B'])
    for x in range(4, 12):
        c.set(x, 10, CASING['hi'])
    c.set(5, 12, CYAN['c'])
    c.set(7, 12, CYAN['C'])
    c.set(9, 12, CYAN['c'])
    # Antenna and signal arcs
    c.rect(7, 4, 8, 8, IRON['m'])
    c.set(7, 4, IRON['W'])
    c.rect(7, 2, 8, 3, purple['P'])
    c.set(7, 2, purple['L'])
    for x, y in ((5, 2), (4, 3), (5, 4), (10, 2), (11, 3), (10, 4)):  # inner arcs
        c.set(x, y, purple['P'])
    for x, y in ((3, 1), (2, 2), (2, 3), (2, 4), (3, 5), (12, 1), (13, 2), (13, 3), (13, 4), (12, 5)):  # outer arcs
        c.set(x, y, purple['p'])
    return c


def chest_upgrade_kit():
    c = Canvas()
    paper = {'P': hexc('efe4c4'), 'p': hexc('d6c79c'), 'o': hexc('7a6a48')}
    c.rect(2, 2, 13, 13, paper['P'])
    c.outline(2, 2, 13, 13, paper['o'])
    for i in range(3, 13):
        c.set(i, 12, paper['p'])
        c.set(12, i, paper['p'])
    # Blueprint of a chest in redstone ink
    c.outline(5, 6, 10, 10, RED['q'])
    c.rect(5, 6, 10, 7, RED['R'])
    c.set(7, 8, IRON['m'])
    c.set(8, 8, IRON['m'])
    # Iron nugget corners
    for x, y in ((3, 3), (12, 3)):
        c.set(x, y, IRON['M'])
    return c


TIERS = {
    'iron': ('f4f4f4', 'c6c6c6', '7d7d7d', '3a3a3a'),
    'gold': ('fff7a8', 'f0c22e', 'b07a10', '553805'),
    'diamond': ('d4fff9', '4be0d6', '1d9f96', '0c4a46'),
    'netherite': ('8f8487', '544a4d', '342c2e', '120e0f'),
}


def stack_upgrade(tier):
    light, mid, dark, line = (hexc(h) for h in TIERS[tier])
    c = Canvas()
    # Rounded plate
    c.rect(3, 2, 12, 13, mid)
    c.rect(2, 3, 13, 12, mid)
    for x in range(3, 13):
        c.set(x, 1, line)
        c.set(x, 14, line)
        c.set(x, 2, light)
        c.set(x, 13, dark)
    for y in range(3, 13):
        c.set(1, y, line)
        c.set(14, y, line)
        c.set(2, y, light)
        c.set(13, y, dark)
    for x, y in ((2, 2), (13, 2), (2, 13), (13, 13)):
        c.set(x, y, line)
    # Three stacked bars with an "up" arrow: more per slot
    for y in (6, 8, 10):
        c.rect(4, y, 6, y, light)
        c.set(7, y, dark)
    arrow = {'R': RED['R'], 'q': RED['q']}
    c.stamp(8, 3, [
        '..R..',
        '.RRR.',
        'RRRRR',
        '.RRq.',
        '.RRq.',
        '.RRq.',
        '.qqq.',
    ], arrow)
    return c


# ---- preview --------------------------------------------------------------------------------------------------

def preview(path, vanilla_dir):
    planks = None
    if vanilla_dir:
        planks, _, _ = read_png(os.path.join(vanilla_dir, 'block', 'birch_planks.png'))
    tiles = []
    for name in ['block/lazy_chest_frame', 'block/lazy_chest_front', 'block/storage_controller_side',
                 'block/storage_controller_top', 'block/storage_controller_bottom', 'block/storage_connector_front',
                 'block/storage_connector_side', 'block/storage_connector_top', 'item/linking_wand',
                 'item/range_upgrade', 'item/chest_upgrade_kit', 'item/iron_stack_upgrade',
                 'item/gold_stack_upgrade', 'item/diamond_stack_upgrade', 'item/netherite_stack_upgrade']:
        px, _, _ = read_png(os.path.join(ASSETS, name + '.png'))
        if name.startswith('block/lazy_chest') and planks:
            px = [over(p, b) for p, b in zip(px, planks[:256])]
        tiles.append(px)
    # Red-dyed chest to check the tint
    if planks:
        tinted = [(int(r * 0.85), int(g * 0.3), int(b * 0.3), a) for r, g, b, a in planks[:256]]
        frame, _, _ = read_png(os.path.join(ASSETS, 'block/lazy_chest_frame.png'))
        tiles.append([over(p, b) for p, b in zip(frame, tinted)])
    # One chest front per stack tier, corners tinted as in game
    if planks:
        front, _, _ = read_png(os.path.join(ASSETS, 'block/lazy_chest_front.png'))
        corners, _, _ = read_png(os.path.join(ASSETS, 'block/lazy_chest_corners.png'))
        for tint in CORNER_TINTS:
            t = hexc(tint)
            tinted = [(p[0] * t[0] // 255, p[1] * t[1] // 255, p[2] * t[2] // 255, p[3]) for p in corners]
            tiles.append([over(c, over(f, b)) for c, f, b in zip(tinted, front, planks[:256])])
    # Chest front with the icon frame over the latch, as when it shows an item
    if planks:
        front, _, _ = read_png(os.path.join(ASSETS, 'block/lazy_chest_front.png'))
        frame, _, _ = read_png(os.path.join(ASSETS, 'block/lazy_chest_icon_frame.png'))
        moved = [CLEAR] * 256
        for y in range(8):
            for x in range(8):
                moved[(y + 4) * 16 + x + 4] = frame[y * 16 + x]
        tiles.append([over(m, over(f, b)) for m, f, b in zip(moved, front, planks[:256])])
    scale, cols, gap = 8, 8, 4
    rows = (len(tiles) + cols - 1) // cols
    w, h = cols * (16 * scale + gap) + gap, rows * (16 * scale + gap) + gap
    out = [(110, 110, 110, 255)] * (w * h)
    for t, px in enumerate(tiles):
        ox, oy = gap + (t % cols) * (16 * scale + gap), gap + (t // cols) * (16 * scale + gap)
        for y in range(16 * scale):
            for x in range(16 * scale):
                p = px[(y // scale) * 16 + x // scale]
                bg = (150, 150, 150, 255) if ((x // 16 + y // 16) % 2) else (130, 130, 130, 255)
                out[(oy + y) * w + ox + x] = over(p, bg)
    write_png(path, out, w, h)


def over(p, b):
    a = p[3] / 255
    return (round(p[0] * a + b[0] * (1 - a)), round(p[1] * a + b[1] * (1 - a)), round(p[2] * a + b[2] * (1 - a)), 255)


def main():
    chest_frame().save('block/lazy_chest_frame')
    chest_front().save('block/lazy_chest_front')
    chest_corners().save('block/lazy_chest_corners')
    chest_icon_frame().save('block/lazy_chest_icon_frame')
    controller_side().save('block/storage_controller_side')
    controller_top().save('block/storage_controller_top')
    controller_bottom().save('block/storage_controller_bottom')
    connector_front().save('block/storage_connector_front')
    connector_side().save('block/storage_connector_side')
    connector_top().save('block/storage_connector_top')
    linking_wand().save('item/linking_wand')
    range_upgrade().save('item/range_upgrade')
    chest_upgrade_kit().save('item/chest_upgrade_kit')
    for tier in TIERS:
        stack_upgrade(tier).save(f'item/{tier}_stack_upgrade')
    args = sys.argv[1:]
    if '--preview' in args:
        vanilla = args[args.index('--vanilla') + 1] if '--vanilla' in args else None
        preview(args[args.index('--preview') + 1], vanilla)
    print('textures written to', os.path.normpath(ASSETS))


if __name__ == '__main__':
    main()
