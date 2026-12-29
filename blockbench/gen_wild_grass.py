"""Build the cutout leaf fans and the inventory/particle tuft for WildGrassModel."""
from pathlib import Path
from random import Random

import numpy as np
from PIL import Image

DEST = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/ballistic/textures/block'


def fan(index, tall=False):
    length = 128 if tall else 64
    root = length - 2
    rng = Random((17599 if tall else 41779) + index)
    image = np.zeros((length, 32, 4), np.uint8)
    y, x = np.mgrid[:length, :32] + .5
    # Short outer leaves arch down from the central spear. The geometry bends
    # perpendicular to this curve, so a tuft still has volume from above.
    count = rng.randint(7, 10)
    order = list(range(count))
    rng.shuffle(order)
    for i in order:
        spread = i / (count - 1) * 2 - 1
        height = (1 - .43 * abs(spread)) * rng.uniform(.75, 1)
        height *= 125 if tall else 61
        if i == count // 2:
            height = root - 3
        start = 16 + spread * 4 + rng.uniform(-2, 2)
        end = 16 + spread * 13 + rng.uniform(-1, 1)
        t = np.clip((root-y) / height, 0, 1)
        center = start + (end-start) * (.3*t + .7*t**2) + rng.uniform(-2, 2)*np.sin(t*np.pi)
        half = rng.uniform(.75, 1.46) * (.94 - .72*t**2.0)
        d = (x-center) / half
        mask = (np.abs(x-center) <= np.maximum(.52, half)) & (y > root-height)
        value = (69 + 171*t**.76) * rng.uniform(.72, 1.05)
        value += np.where(d < -.28, 11, -9) + 18*(abs(d) < .25)
        value += np.array([rng.uniform(-5, 5) for _ in range(length)])[:, None]
        color = np.stack([value*(.85+.22*t), value, value*(.33+.32*t)], axis=2)
        image[mask, :3] = np.clip(color[mask], 0, 255)
        image[mask, 3] = 255
    return Image.fromarray(image)


def generate():
    atlas = Image.new('RGBA', (128, 128))
    for i in range(8):
        atlas.paste(fan(i), (32*(i % 4), 64*(i // 4)))
    atlas.save(DEST / 'wild_grass_blades.png')

    icon = Image.new('RGBA', (64, 64))
    for i, left, w, h in [(6, 18, 32, 64), (3, 2, 38, 49), (1, 25, 37, 44), (4, 13, 36, 32)]:
        leaves = fan(i).resize((w, h), Image.Resampling.NEAREST)
        icon.alpha_composite(leaves, (left, 62-h))
    icon = np.asarray(icon) * [.64, .94, .5, 1]
    Image.fromarray(icon.astype('uint8')).save(DEST / 'wild_grass.png')

    tall_atlas = Image.new('RGBA', (128, 256))
    for i in range(8):
        tall_atlas.paste(fan(i, tall=True), (32*(i % 4), 128*(i // 4)))
    tall_atlas.save(DEST / 'tall_wild_grass_blades.png')

    # Two continuous fallback sprites for renderers without the custom mesh.
    tuft = Image.new('RGBA', (64, 128))
    for i, left, w, h in [(6, 15, 35, 128), (7, 4, 34, 114), (1, 22, 42, 100),
                          (2, 0, 39, 85), (4, 14, 44, 65)]:
        leaves = fan(i, tall=True).resize((w, h), Image.Resampling.NEAREST)
        tuft.alpha_composite(leaves, (left, 128-h))
    green = np.asarray(tuft) * [.64, .94, .5, 1]
    tuft = Image.fromarray(green.astype('uint8'))
    tuft.crop((0, 0, 64, 64)).save(DEST / 'tall_wild_grass_upper.png')
    tuft.crop((0, 64, 64, 128)).save(DEST / 'tall_wild_grass_lower.png')
    icon = Image.new('RGBA', (64, 64))
    icon.paste(tuft.resize((46, 64), Image.Resampling.NEAREST), (9, 0))
    icon.save(DEST.parent / 'item/tall_wild_grass.png')


if __name__ == '__main__':
    generate()
