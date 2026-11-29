"""Renders the item pictures for the wiki's item pages from the mod's own textures (no screenshots needed).

    python scripts/gen_wiki_items.py

Writes docs/wiki/images/items/<item id>.png, 128x128:
- flat items (upgrades, wand, kit): the 16x16 item texture scaled up 8x, crisp;
- blocks (Lazy Chest, Storage Controller, Storage Connector): an isometric cube like the inventory icon.

The Lazy Chest's planks are drawn by gen_icon.py (the real chest uses vanilla birch planks, which aren't ours to
copy). Rerun this after changing textures (scripts/gen_textures.py).
"""
import os

import gen_icon as gi
import gen_textures as gt

ROOT = gt.ROOT
TEXTURES = gt.ASSETS
OUT = os.path.join(ROOT, 'docs', 'wiki', 'images', 'items')
SIZE = 128

FLAT_ITEMS = ['chest_upgrade_kit', 'linking_wand', 'range_upgrade', 'iron_stack_upgrade', 'gold_stack_upgrade',
              'diamond_stack_upgrade', 'netherite_stack_upgrade']


def load(path):
    """A 16x16 texture as a gen_textures Canvas (the top 16x16 of animated or bigger textures)."""
    pixels, width, height = gt.read_png(path)
    c = gt.Canvas()
    for y in range(16):
        for x in range(16):
            c.set(x, y, pixels[y * width + x])
    return c


def flat(name):
    c = load(os.path.join(TEXTURES, 'item', name + '.png'))
    scale = SIZE // 16
    return [[c.px[y // scale][x // scale] for x in range(SIZE)] for y in range(SIZE)]


def cube(top, left, right):
    """An isometric cube filling the 128x128 image (gen_icon's renderer, scaled down)."""
    gi.SIZE, gi.UNIT = SIZE, SIZE // 32
    img = [[(0, 0, 0, 0)] * SIZE for _ in range(SIZE)]
    gi.cube(img, SIZE // 2, 0, top, left, right)
    return img


def lazy_chest():
    corners = gt.chest_corners()
    tint = gt.hexc(gt.CORNER_TINTS[0])  # no stack upgrade: wood-coloured brackets
    for row in corners.px:
        for i, p in enumerate(row):
            if p[3]:
                row[i] = (p[0] * tint[0] // 255, p[1] * tint[1] // 255, p[2] * tint[2] // 255, p[3])
    planks = gi.planks()
    front = gi.layered(planks, gt.chest_front(), corners)
    side = gi.layered(planks, gt.chest_frame(), corners)
    return cube(side, front, side)


def block(name, top, left, right):
    t = os.path.join(TEXTURES, 'block')
    return cube(load(os.path.join(t, f'{name}_{top}.png')), load(os.path.join(t, f'{name}_{left}.png')),
                load(os.path.join(t, f'{name}_{right}.png')))


def save(name, img):
    gt.write_png(os.path.join(OUT, name + '.png'), [p for row in img for p in row], SIZE, SIZE)


def main():
    save('lazy_chest', lazy_chest())
    save('storage_controller', block('storage_controller', 'top', 'side', 'side'))
    save('storage_connector', block('storage_connector', 'top', 'front', 'side'))
    for name in FLAT_ITEMS:
        save(name, flat(name))
    print('item images written to', os.path.normpath(OUT))


if __name__ == '__main__':
    main()
