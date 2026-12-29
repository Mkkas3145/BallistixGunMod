"""Rasterize the meadow atlas, fallback models and inventory art from the same plant parts."""
from pathlib import Path
from math import cos, sin, tau
from random import Random

import numpy as np
from PIL import Image, ImageDraw

DEST = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/ballistic/textures'
PLANTS = ["clover","bracken","foxtail","silver_grass","daisy","field_poppy","cornflower","cosmos","lavender","wheat","tall_wheat","sunflower"]
ATLAS = Image.new('RGBA', (256, 256))
parts = {}


def add(slot, img):
    # Cool the foliage in shadow without tinting petals or wheat ears.
    pixels = np.array(img)
    r, g, b = pixels[:, :, :3].astype(float).transpose(2, 0, 1)
    green = (g > r*1.03) & (g > b*1.2)
    pixels[green, :3] = pixels[green, :3] * [.78, .70, .94]
    img = Image.fromarray(pixels)
    parts[slot] = img
    ATLAS.paste(img, (slot % 8 * 32, slot // 8 * 32))


def paint(slot, rgb, alpha):
    data = np.zeros((32, 32, 4), np.uint8)
    data[:, :, :3] = np.clip(rgb, 0, 255)
    data[:, :, 3] = 255 * alpha
    add(slot, Image.fromarray(data))


def foliage():
    y, x = np.mgrid[:32, :32] + .5
    t = 1-y/32
    u = (x-16)/16
    for slot in (0, 12):
        light = .58 + t*.19 + .27*np.cos(u*2.5+.7) + .06*np.sin(x*2.1)
        paint(slot, light[..., None]*[133, 172, 60], True)
    for slot, power in ((3, .82), (4, 1.3), (13, .62)):
        width = np.sin(np.pi*t)**power * (.98 if slot != 13 else 1.26-.73*t)
        width += .045*np.cos(y*2.8)
        spine = abs(u) < .05
        ribs = (t - abs(u)*.23) % .15 < .027
        light = .56+.41*t+.16*(u<0)+.28*spine+.09*ribs
        paint(slot, light[..., None]*[100, 153, 49], (abs(u)<width) | (spine & (t<.9)))
    img = Image.new('RGBA', (32, 32))
    d = ImageDraw.Draw(img)
    d.line((15, 31, 15, 2), (147, 192, 61), 2)
    for k in range(9):
        for side in [-1, 1]:
            v = 30-k*3.2+(side-1)*.52
            w = (14-k**1.4*.57)*side
            d.polygon([(16, v), (16+w*.54, v-3), (16+w, v-5), (16+w*.65, v-2), (16, v)],
                      (69+k*7, 124+k*7, 38+k*3))
            d.line((16, v, 16+w*.72, v-3), (121+k*6, 164+k*5, 53))
    add(2, img)
    # Thin blades that bend away from the central stems.
    mask = abs(u) < .915*(1-t**1.6)
    value = .57+.42*t+.15*(u<0)+.15*(abs(u)<.08)
    paint(5, value[..., None]*[140, 166, 56], mask)
    paint(34, value[..., None]*[222, 171, 70], mask)
    paint(35, value[..., None]*[125, 82, 33], True)
    a = np.arctan2(y-16, x-16)
    r = np.hypot(x-16, y-16)/16
    lobes = ((a + np.pi/2 + np.pi/3) % (tau/3))-np.pi/3
    edge = .99*np.cos(lobes*1.42)**.53-.14*np.exp(-(lobes*8)**2)
    pale = abs(r-.43-abs(lobes)*.24)<.07
    light = .51+.48*r+.13*(lobes<0)+.48*pale
    paint(1, light[..., None]*[91, 159, 66], r < edge)


def flowers():
    y, x = np.mgrid[:32, :32]+.5
    r = np.hypot(x-16, y-16)/16
    a = np.arctan2(y-16, x-16)
    speck = np.random.default_rng(72).uniform(-.10, .10, r.shape)
    for slot, petals, color, center in [
            (6, 14, [254, 251, 237], [255, 179, 22]), (7, 5, [242, 48, 33], [54, 20, 42]),
            (8, 11, [64, 125, 252], [43, 40, 125]), (9, 8, [255, 131, 179], [255, 186, 29]),
            (10, 21, [255, 199, 12], [103, 54, 22]), (11, 15, [95, 144, 33], [81, 117, 30]),
            (14, 0, [255, 196, 36], [255, 196, 36]), (15, 0, [44, 22, 50], [44, 22, 50]),
            (32, 0, [90, 54, 30], [90, 54, 30]), (33, 0, [52, 52, 145], [52, 52, 145])]:
        lobe = np.cos(a*petals + .8*r)
        edge = .80+.17*lobe+.04*np.sin(a*7)
        if slot == 7:
            edge = .90+.07*lobe+.03*np.cos(a*13)
        if slot in (8, 9):
            edge -= .095*np.cos(a*petals*3)
        shine = .66+.39*r+.10*lobe+.52*speck
        rgb = shine[..., None]*color
        if slot == 10:
            rgb[:, :, 1] *= .54+.52*r
        if slot == 7:
            rgb[:, :, 1:] *= r[..., None]**1.4
        radius = .94 if not petals else .44 if slot in (10, 11) else .25
        seeds = .91+speck*2.2 + .19*np.sin(a*9+r*33) + .18*(r > radius*.73)
        if slot in (32, 10):
            seeds += .32*(r > radius*.83)
        rgb = np.where((r<radius)[..., None], seeds[..., None]*center, rgb)
        paint(slot, rgb, r < (edge if petals else radius))


def sprays(slot):
    rng = Random(842 + slot)
    height = 96 if slot >= 40 else 64
    floor = height - 1
    img = Image.new('RGBA', (32, height))
    d = ImageDraw.Draw(img)
    wheat = slot in (16, 17, 18, 40, 41, 42)
    lavender = slot == 21
    plume = slot == 20
    for i in range(6 if wheat else 5):
        x = rng.choice([8, 16, 24]) if wheat else rng.choice([10, 19])
        end = rng.randrange(1, 31)
        y = rng.randint(25, floor-8)
        v = rng.randint(0, 55)
        rgb = (147+v, 100+v, 31+v//2) if wheat else (45+v, 95+v, 34+v//2)
        mid = (floor + y)//2
        d.polygon([(x, floor), (x-1, mid), (end, y), (x+1, mid)], rgb)
        d.line((x, floor, x, mid, end, y), tuple(c+27 for c in rgb))
    # A second, lower spray fills out the crown without a solid rectangular base.
    for i in range(8 if plume else 5):
        root = rng.choice([8, 16, 24]) if wheat else rng.choice([10, 19])
        dx = rng.choice([-1, 1])*rng.randrange(4, 13)
        length = rng.randrange(14, height//2)
        shade = rng.choice(['#cea34d', '#d5b95c', '#ad8c41'] if wheat else
                           ['#73a23b', '#9abf4b', '#578138', '#88ab41'])
        d.polygon([(root, floor), (root+dx*.15-1, floor-length*.58), (root+dx, floor-length),
                   (root+dx*.15+1, floor-length*.58)], shade)
    heads = 3 if wheat or lavender else 2
    for i in range(heads):
        x = int(16+(i-(heads-1)/2)*10)+rng.randrange(-1, 2)
        y = 3 if i == 1 else rng.randint(8, 19)
        bottom = 8 + i*8 if wheat else 10+i*9
        stem = (224, 181, 73) if wheat else (138, 157, 63)
        d.line((bottom, floor, x, y+15, x, y), stem, 1)
        for j in range(15):
            s = -1 if j % 2 else 1
            v = y + j*(1.45 if lavender else 1.04)
            if plume:
                extent = rng.uniform(3, 8)
                d.line((x, v+3, x+s*extent, v-rng.randrange(2, 7)), rng.choice(['#e9dcc3','#c9b28f','#fff5dc']))
            elif lavender:
                d.ellipse((x+s-1, v, x+s+1, v+3), rng.choice(['#ab82ed','#6e4aab','#523988','#dbbaff']))
            elif wheat:
                d.line((x+s, v+2, x+s*3, v-3), '#e7c263')
                d.polygon([(x, v+3), (x+s*3, v-1), (x+s*3, v+2), (x, v+5)], '#b57a23')
                d.line((x, v+3, x+s*2, v), rng.choice(['#ffe69b','#eebd58','#f8d673']), 2)
            else:
                d.line((x, v+2, x+s*(1 if j<3 else 3), v-2), rng.choice(['#d4ce61','#a0b344','#bdb54d']), 2)
    raw = np.array(img)
    raw[:, :, :3] = raw[:, :, :3]*np.linspace(1, .57, height)[:, None, None]
    add(slot, Image.fromarray(raw))


def icons():
    for name in PLANTS:
        tall = name in ('tall_wheat', 'sunflower', 'silver_grass')
        h = 128 if tall else 64
        art = Image.new('RGBA', (64, h))
        d = ImageDraw.Draw(art)
        def stamp(slot, x, y, width, height, angle=0):
            part = parts[slot].resize((width, height), Image.Resampling.NEAREST)
            if angle:
                part = part.rotate(angle, expand=True)
            art.alpha_composite(part, (int(x-part.width/2), int(y-part.height/2)))
        if name in ('clover', 'bracken'):
            for i in range(-2, 3):
                if name == 'bracken':
                    stamp(2, 32+i*8, 36+abs(i)*4, 23, 54-abs(i)*7, -i*23)
                else:
                    y = 17+abs(i)*14
                    d.line((32, 62, 32+i*9, y), '#66893d', 2)
                    stamp(1, 32+i*9, y, 29, 25, i*24)
        elif name in ('wheat','tall_wheat','foxtail','silver_grass','lavender'):
            for i in [-1, 1, 0]:
                slot = {'foxtail':19, 'silver_grass':20, 'lavender':21, 'tall_wheat':41+i}.get(name,17+i)
                stamp(slot, 32+i*12, h//2+abs(i)*6, 37, h-abs(i)*12, -i*9)
        elif name == 'sunflower':
            d.line((32, h, 32, 27), '#719333', 5)
            for i in range(5):
                side = 1 if i%2 else -1
                stamp(13, 32+side*13, 107-i*13, 24, 41, -side*55)
            stamp(10, 32, 31, 62, 62)
        else:
            for i in [-1, 1, 0]:
                x, y = 32+i*17, 14+abs(i)*16+3*i
                d.line((32+i*6, 64, x, y), '#658932', 2)
                stamp(3, x, 48, 12, 24, -i*36)
                stamp({'daisy':6, 'field_poppy':7, 'cornflower':8, 'cosmos':9}[name], x, y, 26, 26)
        if tall:
            art.crop((0, 0, 64, 64)).save(DEST / f'block/{name}_upper.png')
            art.crop((0, 64, 64, 128)).save(DEST / f'block/{name}_lower.png')
            icon = Image.new('RGBA', (64, 64))
            icon.paste(art.resize((44, 64), Image.Resampling.NEAREST), (10, 0))
        else:
            art.save(DEST / f'block/{name}.png')
            icon = art
        icon.save(DEST / f'item/{name}.png')


if __name__ == '__main__':
    foliage()
    flowers()
    for slot in [*range(16, 22), 40, 41, 42]:
        sprays(slot)
    ATLAS.save(DEST / 'block/meadow_plants.png')
    icons()
