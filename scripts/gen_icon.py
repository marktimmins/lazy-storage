"""Renders the mod icon: an isometric Lazy Chest (diamond-tier corners, a gem in its front frame) dozing on a dark
tile, with a few "Z"s for laziness. Pure Python, reusing gen_textures.py's overlays and PNG writer.

    python scripts/gen_icon.py

Writes:
- docs/publishing/icon.png (512x512, for Modrinth/CurseForge)
- common/src/main/resources/lazystorage.png (128x128, the in-game mod list icon)

The planks are drawn here (birch-like), not copied from Minecraft, so the icon has no Mojang textures in it.
"""
import os
import random

import gen_textures as gt

ROOT = gt.ROOT
SIZE = 512
UNIT = 10  # screen pixels per texel along a cube edge (2:1 dimetric, like inventory block icons)


# ---- faces (16x16 colour grids) ----------------------------------------------------------------------------------

def planks():
    """Light birch-like planks: four boards with dark seams and a few staggered joints."""
    base = [gt.hexc('d9c78f'), gt.hexc('cfbc83'), gt.hexc('d4c189'), gt.hexc('c6b278')]
    seam = gt.hexc('9c8656')
    rng = random.Random(7)
    c = gt.Canvas()
    for y in range(16):
        for x in range(16):
            c.set(x, y, rng.choice(base))
    for board in range(4):
        y = board * 4 + 3
        for x in range(16):
            c.set(x, y, seam)
        joint = (5, 12, 2, 9)[board]
        for dy in range(3):
            c.set(joint, board * 4 + dy, seam)
    return c


GEM = {'g': gt.hexc('d6fffb'), 'W': gt.hexc('ffffff'), 'c': gt.hexc('4de8df'), 'C': gt.hexc('1fa8a0'),
       'k': gt.hexc('0e5f5a')}


def front_face():
    c = layered(planks(), gt.chest_front(), tinted_corners())
    frame = gt.chest_icon_frame()
    for y in range(8):
        for x in range(8):
            p = frame.px[y][x]
            if p[3]:
                c.set(4 + x, 4 + y, p)
    c.stamp(5, 5, [
        '.gWcc.',
        'gWcccC',
        'cccCCk',
        '.cCCk.',
        '..Ck..',
        '...k..',
    ], GEM)
    return c


def side_face():
    return layered(planks(), gt.chest_frame(), tinted_corners())


def tinted_corners():
    tint = gt.hexc(gt.CORNER_TINTS[3])  # diamond
    c = gt.chest_corners()
    for row in c.px:
        for i, p in enumerate(row):
            if p[3]:
                row[i] = (p[0] * tint[0] // 255, p[1] * tint[1] // 255, p[2] * tint[2] // 255, p[3])
    return c


def layered(*canvases):
    out = gt.Canvas()
    for y in range(16):
        for x in range(16):
            color = (0, 0, 0, 0)
            for canvas in canvases:
                p = canvas.px[y][x]
                if p[3]:
                    color = gt.over(p, color) if color[3] else p
            out.set(x, y, color)
    return out


def shade(p, factor):
    return (round(p[0] * factor), round(p[1] * factor), round(p[2] * factor), p[3])


# ---- drawing --------------------------------------------------------------------------------------------------

def blend(dst, src):
    a = src[3] / 255
    if a <= 0:
        return dst
    out_a = a + dst[3] / 255 * (1 - a)
    if out_a <= 0:
        return (0, 0, 0, 0)
    return tuple(round((src[i] * a + dst[i] * dst[3] / 255 * (1 - a)) / out_a) for i in range(3)) + (round(out_a * 255),)


def background(img):
    """A rounded dark tile with a soft vertical gradient and a glow behind the chest."""
    radius = 72
    top, bottom = gt.hexc('233446'), gt.hexc('121a24')
    cx, cy = SIZE / 2, SIZE * 0.55
    for y in range(SIZE):
        t = y / (SIZE - 1)
        row = tuple(round(top[i] * (1 - t) + bottom[i] * t) for i in range(3))
        for x in range(SIZE):
            # rounded corners
            dx = max(radius - x, 0, x - (SIZE - 1 - radius))
            dy = max(radius - y, 0, y - (SIZE - 1 - radius))
            if dx * dx + dy * dy > radius * radius:
                continue
            d = ((x - cx) ** 2 + (y - cy) ** 2) ** 0.5 / (SIZE * 0.5)
            glow = max(0.0, 1 - d) ** 2 * 0.35
            img[y][x] = (min(255, round(row[0] + 70 * glow)), min(255, round(row[1] + 120 * glow)),
                         min(255, round(row[2] + 115 * glow)), 255)


def shadow(img, cx, cy, rx, ry):
    for y in range(int(cy - ry), int(cy + ry) + 1):
        for x in range(int(cx - rx), int(cx + rx) + 1):
            d = ((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2
            if d < 1:
                img[y][x] = blend(img[y][x], (0, 0, 0, round(110 * (1 - d))))


def cube(img, ox, oy, top, left, right):
    """Draws a 16-texel cube. (ox, oy) is the screen position of the top face's back corner.
    Screen: sx = (x - z) * UNIT, sy = ((x + z) / 2 - y) * UNIT, with y up; faces x=16 (right) and z=16 (left) face us.
    """
    for py in range(SIZE):
        for px in range(SIZE):
            sx = (px + 0.5 - ox) / UNIT
            sy = (py + 0.5 - oy) / UNIT
            color = None
            # top face (y = 16): x = sy + 16 + sx / 2 ... with the back corner at the origin, sy is offset by 16
            tx = sy + sx / 2
            tz = sy - sx / 2
            if 0 <= tx < 16 and 0 <= tz < 16:
                color = shade(top.px[int(tz)][int(tx)], 1.0)
            elif -16 <= sx < 0:
                # left face (z = 16): x = sx + 16, height y from the top edge down
                x = sx + 16
                v = sy - (x + 16) / 2
                if 0 <= v < 16:
                    color = shade(left.px[int(v)][int(x)], 0.82)
            elif 0 <= sx < 16:
                # right face (x = 16): z = 16 - sx
                z = 16 - sx
                v = sy - (16 + z) / 2
                if 0 <= v < 16:
                    color = shade(right.px[int(v)][int(16 - z)], 0.64)
            if color is not None and color[3]:
                img[py][px] = blend(img[py][px], color)


Z_GLYPH = [
    '#####',
    '...#.',
    '..#..',
    '.#...',
    '#####',
]


def letter_z(img, x0, y0, scale, alpha):
    for j, row in enumerate(Z_GLYPH):
        for i, ch in enumerate(row):
            if ch != '#':
                continue
            for y in range(y0 + j * scale, y0 + (j + 1) * scale):
                for x in range(x0 + i * scale, x0 + (i + 1) * scale):
                    # a dark outline offset for readability, then the letter
                    img[y + scale // 3][x + scale // 3] = blend(img[y + scale // 3][x + scale // 3], (10, 16, 24, alpha // 2))
            for y in range(y0 + j * scale, y0 + (j + 1) * scale):
                for x in range(x0 + i * scale, x0 + (i + 1) * scale):
                    img[y][x] = blend(img[y][x], (235, 250, 255, alpha))


def downscale(img, factor):
    out = []
    for y in range(0, SIZE, factor):
        row = []
        for x in range(0, SIZE, factor):
            acc = [0, 0, 0, 0]
            weight = 0
            for dy in range(factor):
                for dx in range(factor):
                    p = img[y + dy][x + dx]
                    a = p[3]
                    acc[0] += p[0] * a
                    acc[1] += p[1] * a
                    acc[2] += p[2] * a
                    acc[3] += a
                    weight += 1
            row.append((acc[0] // acc[3], acc[1] // acc[3], acc[2] // acc[3], acc[3] // weight) if acc[3] else (0, 0, 0, 0))
        out.append(row)
    return out


def main():
    img = [[(0, 0, 0, 0)] * SIZE for _ in range(SIZE)]
    background(img)
    ox, oy = SIZE // 2 - 20, 128  # back corner of the top face
    shadow(img, ox, oy + 32 * UNIT - 12, 17 * UNIT, 4 * UNIT)
    side = side_face()
    cube(img, ox, oy, side, front_face(), side)
    letter_z(img, 352, 118, 6, 230)
    letter_z(img, 398, 74, 8, 200)
    letter_z(img, 440, 26, 9, 160)

    flat = [p for row in img for p in row]
    publishing = os.path.join(ROOT, 'docs', 'publishing', 'icon.png')
    gt.write_png(publishing, flat, SIZE, SIZE)
    small = downscale(img, 4)
    gt.write_png(os.path.join(ROOT, 'common', 'src', 'main', 'resources', 'lazystorage.png'),
                 [p for row in small for p in row], SIZE // 4, SIZE // 4)
    print('icon written to', os.path.normpath(publishing))


if __name__ == '__main__':
    main()
