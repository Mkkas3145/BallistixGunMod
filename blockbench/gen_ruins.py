"""Periodic weathering fields and cutout vegetation used by the Highlands renderer."""
from math import cos, sin, pi
from random import Random

import numpy as np
from PIL import Image, ImageDraw

ROOFS = {'black_giwa', 'barrel_roof', 'slate_roof', 'cedar_roof', 'iron_roof'}
WALLS = {'red_bricks', 'buff_bricks', 'limewashed_bricks', 'reclaimed_bricks', 'white_stucco',
         'cinder_blocks', 'board_concrete', 'fair_concrete', 'basalt_ashlar', 'fieldstone'}


def noise(rng, n, cols, rows=None):
    """Smooth, tileable lattice. All frequencies divide the same physical sheet."""
    rows = rows or cols
    grid = rng.uniform(-1, 1, (rows, cols))

    def axis(k):
        p = np.arange(n)*k/n
        i = p.astype(int)
        f = p - i
        return i, (i+1)%k, f*f*(3-2*f)

    a, b, t = axis(cols)
    line = grid[:, a]*(1-t) + grid[:, b]*t
    a, b, t = axis(rows)
    return line[a]*(1-t[:, None]) + line[b]*t[:, None]


def aged(name, rgb):
    if name not in WALLS | ROOFS | {'flagstone', 'tread_plate'}:
        return rgb
    roof = name in ROOFS
    rgb = rgb.astype(float) if roof else np.tile(rgb, (2, 2, 1)).astype(float)
    n = len(rgb)
    rng = np.random.default_rng(5803 + sum(map(ord, name)))
    y, x = np.indices((n, n))
    def field(i, j=None):
        return noise(rng, n, i, j)

    def mix(color, amount):
        a = np.clip(amount, 0, 1)[..., None]
        rgb[:] = rgb*(1-a) + color*a

    # Dusty mineral colour, dark capillaries, pitting and irregular salt deposits.
    luma = rgb.mean(axis=2)
    rgb[:] = .62*rgb + .38*luma[..., None]
    rgb[:] = rgb*[.90, .91, .84] + [4, 5, 5]
    if name == 'barrel_roof':
        rgb *= [.82, .91, .94]
    grain = rng.normal(0, 1, x.shape)
    patch = field(5)*.68 + field(13)*.44 + field(38)*.25 + field(93)*.15
    grit = field(97)*.47 + grain*.20
    streak = field(43, 4)*.53 + field(107, 9)*.37 + field(188, 15)*.21
    rgb += (19*patch + 13*grit + 3*grain)[..., None]
    if name in WALLS:
        rgb += (13*streak)[..., None]
        damp = np.clip((streak*.7 - patch*.67 + grit*.18 - .18)*1.25, 0, .74)
        mix([46, 49, 37], damp)
        mix([196, 188, 162], .28*np.clip((patch + .32*grit - .54)*3, 0, 1))
        if name in ('white_stucco', 'board_concrete', 'fair_concrete', 'limewashed_bricks'):
            # Separate the chipped lip from the coarse backing coat.
            edge = field(7, 4)*.66 + field(18)*.46 + field(71)*.2 + grit*.22
            mix([214, 208, 184], .52*((edge > .65) & (edge < .71)))
            mix([99, 90, 74] + (grain*12 + grit*14)[..., None], (edge-.68)*11)
            mix([44, 42, 33], .5*((edge > .71) & (np.roll(edge, 1, 0) < .71)))
            # Fractures wander with the plaster grain and die out in dry patches.
            fault = field(9, 7) + .19*field(30) + .07*field(91)
            crack = np.maximum.reduce([fault*np.roll(fault, 1, axis) < 0 for axis in (0, 1)])
            mix([42, 42, 34], crack*np.clip((edge-.18)*1.7, 0, .72))
    else:
        # Discolouration follows low joints, including where tiles wrap.
        joint = np.clip((np.median(luma)-luma)/41, 0, 1)
        moss = np.clip((patch*.86 + grit*.37 + .43*joint - .36)*2.5, 0, .85)
        mix([55, 68, 37] + (grain*9)[..., None], moss)
        if name == 'flagstone':
            rgb *= .85
            mix([57, 53, 42], np.clip((joint*.6 - patch*.63)*.68, 0, .65))
    return rgb


def ivy(folder):
    # Grow winding stems on a torus. Split tips from shadowed leaves for parallax.
    rng = Random(47216)
    size = 512
    layers = [Image.new('RGBA', (size, size)) for _ in range(2)]
    draw = [ImageDraw.Draw(layer) for layer in layers]
    palette = [(22, 33, 24), (31, 47, 28), (42, 61, 32), (56, 77, 38),
               (74, 91, 44), (92, 112, 54), (122, 135, 74), (148, 151, 86)]

    def paint(layer, points, color, line=False):
        x, y = points[0]
        for u in ([-size, 0] if x%size > size-12 else [0, size] if x%size < 12 else [0]):
            for v in ([-size, 0] if y%size > size-12 else [0, size] if y%size < 12 else [0]):
                p = [(round(a-x+x%size+u), round(b-y+y%size+v)) for a,b in points]
                (draw[layer].line if line else draw[layer].polygon)(p, color)

    def leaf(x, y, tone, layer):
        a, s = rng.uniform(-1.8, 1.8), rng.uniform(2, 5.3)
        dx, dy = sin(a)*s, cos(a)*s
        tip = (x+dx, y+dy)
        for sign in (-1, 1):
            paint(layer, [(x, y), (x+.2*dx+sign*.53*dy, y+.2*dy-sign*.53*dx),
                          (x+.58*dx+sign*.36*dy, y+.58*dy-sign*.36*dx), tip],
                  palette[tone+(sign == 1)])

    def tendril(x, y, length, lean, width):
        phase = rng.random()*6.28
        for j in range(length):
            k = j/length
            dx = lean + .42*sin(phase+j*.101) + rng.uniform(-.66, .66)
            paint(0, [(x, y), (x+dx, y+1)], (63, 58, 34), True)
            x, y = x+dx, y+1
            if rng.random() > .62: continue
            spread = 1 + width*(1-k**2)*(.7+.3*cos(j*.24+phase))
            for _ in range(int(spread*.68)+1):
                u, v = x+rng.uniform(-spread, spread), y+rng.uniform(-3, 3)
                leaf(u+.7, v+1, rng.randrange(2), 0)
                raised = rng.random()<.23
                leaf(u, v, rng.randrange(3, 7) if raised else rng.randrange(1, 5), raised)
        leaf(x, y, 3, 0)

    for x in (21, 123, 205, 336, 406):
        origin = rng.randrange(size)
        for j in range(4):
            y = origin + j*128
            root = x+rng.uniform(-12, 12)
            tendril(root, y, rng.randrange(116, 195), rng.uniform(-.09,.09), rng.uniform(6, 15))
            for sign in (-1, 1):
                for _ in range(4):
                    tendril(root, y+rng.randrange(95), rng.randrange(34, 121),
                            sign*rng.uniform(.12, .52), rng.uniform(2, 8))
    for img, name in zip(layers, ('ivy', 'tips')):
        img.save(folder / (name+'.png'))


def vegetation(folder):
    folder.mkdir(exist_ok=True)
    ivy(folder)
    glass = np.random.default_rng(4934)
    dust = noise(glass,128,7,7)*11 + noise(glass,128,64,6)*12 + glass.normal(0,3,(128,128))
    pane = np.empty((128,128,4), dtype=np.uint8)
    pane[:,:,:3] = [118, 142, 142] + dust[...,None]
    pane[:,:,3] = np.clip(42 + dust + (dust>18)*18, 23, 82)
    Image.fromarray(pane).save(folder/'glass.png')
    rng = Random(2531)
    grass = Image.new('RGBA', (128, 128))
    draw = ImageDraw.Draw(grass)
    for tile in range(16):
        x, y = tile%4*32+16, tile//4*32+31
        for _ in range(49):
            root = x+rng.uniform(-7, 7)
            h = rng.uniform(7, 28)
            lean = rng.uniform(-8, 8)
            dry = rng.random() < .12+.1*(tile%4)
            col = (164, 142, 88) if dry else rng.choice([(63, 76, 36), (84, 102, 51), (118, 129, 70)])
            for j in range(int(h)):
                t = j/h
                draw.point((root+lean*t*t, y-j), tuple(int(v*(.33+.83*t)) for v in col))
            if h>22 and dry:
                draw.line((root+lean, y-h, root+lean+1, y-h-3), (182, 167, 116))
    grass.save(folder/'rushes.png')
    rng = np.random.default_rng(5289)
    y, x = np.indices((128,128))
    stain = .48*noise(rng,128,65,9)+.35*noise(rng,128,24,4)+.18*noise(rng,128,112,38)
    alpha = np.clip((.47+stain)*(1-y%32/31)**1.45, 0, .78)
    color = [49, 46, 32]+rng.normal(0,5,(*y.shape,1))
    Image.fromarray(np.dstack([color, alpha*255]).astype('uint8')).save(folder/'runoff.png')
    rust = noise(rng,32,6,8)+.37*noise(rng,32,23)
    metal = np.where((rust>.57)[...,None], [109, 71, 46], [51, 54, 47])
    Image.fromarray((metal + rust[...,None]*13).astype('uint8')).save(folder/'trim.png')


if __name__ == '__main__':
    from gen_buildings import MATERIALS, finish, TEX
    for i, (name, _, _, profile, _, _, pigment) in enumerate(MATERIALS):
        if name in WALLS | ROOFS | {'flagstone', 'tread_plate'}:
            art = Image.fromarray(finish(i, name, profile, pigment))
            art.save(TEX / f'building/{name}.png')
            art.crop((0, 0, 32, 32)).save(TEX / f'building_icon/{name}.png')
    vegetation(TEX / 'ruins')
