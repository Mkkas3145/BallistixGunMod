"""Bake edge opacity into copies of the Three Blocks textures, after the material generators.

Minecraft terrain uses texture alpha for transparency. Each sprite contains a U
and a V falloff side by side. A signed, periodic displacement gives opposing
sides of a join complementary coverage, including at negative coordinates.
"""
import numpy as np
from PIL import Image

from gen_terrain import BLOCKS, field
from gen_timber import TEX, WOODS
from gen_tiles import TILES
from gen_settlements import BLENDED

OUT = TEX / "blend"
TILE = 32


def fade(axis, natural):
    y, x = np.indices((256, 256))
    p = (x if axis == 0 else y) % TILE
    distance = np.minimum(p, TILE-1-p) + .5
    # Each side samples the same displacement at the shared boundary.
    row, col = (y, (x+16)//32*32 % 256) if axis == 0 else ((y+16)//32*32 % 256, x)
    seed = 301 + 10*axis
    shift = 3.3*field(9, seed) + 2.5*field(28, seed+1) + 1.7*field(86, seed+2)
    if not natural:
        row, col = row % 128, col % 128
    grain = np.random.default_rng(seed+3).uniform(-1, 1, p.shape)
    offset = shift[row,col]*np.where(p < 16, 1, -1) + 1.25*grain
    if natural:
        value = .5 - (distance + offset)/13
    else:
        value = .5 - (distance + .27*offset)/7
    t = np.clip(value, 0, 1)
    return np.rint(255*t*t*(3-2*t)).astype('uint8')


def generate(only_buildings=False, only_extensions=False):
    OUT.mkdir(parents=True, exist_ok=True)
    masks = {n: [fade(i,n) for i in range(2)] for n in (True, False)}

    def bake(name, natural=False, stone=False):
        rgb = np.asarray(Image.open(TEX/(name+".png")).convert("RGB"))
        if stone:
            # Eight 256x256 planes in the same order as ReliefBlockModel.
            rgb = np.concatenate([np.concatenate([rgb[y+16:y+272, x+16:x+272]
                                  for x in range(0,1152,288)], axis=1) for y in (0,288)])
        elif natural and rgb.shape[0] > 32:
            rgb = rgb[16:-16,16:-16]
        h,w = rgb.shape[:2]
        assert h % TILE == w % TILE == 0
        layers = [np.dstack([rgb, np.tile(a, ((h+255)//256, (w+255)//256))[:h,:w]])
                  for a in masks[natural]]
        # Retain a one-texel colour gutter for filtering, omit invisible interiors.
        for i, layer in enumerate(layers):
            a = layer[...,3]
            empty = (a == 0) & (np.roll(a,1,1-i) == 0) & (np.roll(a,-1,1-i) == 0)
            layer[empty] = 0
        Image.fromarray(np.concatenate(layers,axis=1)).save(OUT/(name+".png"))

    for name in BLENDED:
        bake(name, name not in ('rusted_steel','olive_steel','red_panel','rubber_block','vent_grille','hazard_barrier_cement'))
    for name in ('safety_yellow','depot_light','range_target'):
        bake(name)
    if only_extensions:
        return
    (OUT/"building").mkdir(exist_ok=True)
    for path in (TEX/"building").glob("*.png"):
        bake("building/"+path.stem)
    if only_buildings:
        return
    for name in BLOCKS:
        bake(name, True)
        if (TEX/(name+"_side.png")).exists():
            bake(name+"_side", True)
    for axis in "xyz":
        bake("relief_stone_"+axis, True, True)
    for name, *_ in TILES:
        bake(name+"_tiles")
    for name, *_ in WOODS:
        for suffix in ("bark","end","peeled","stripped_end","planks","board"):
            bake(name+"_"+suffix)


if __name__ == "__main__":
    generate()
