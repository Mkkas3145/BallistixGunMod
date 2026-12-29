"""Generate the connected terrain set. Run with Python 3, NumPy and Pillow."""
import json

import numpy as np
from PIL import Image

from gen_relief_stone import ROOT, TILE, PAD, SIDE, SPAN

RES = ROOT.parents[1]
DATA = RES / "data/ballistic"
BLOCKS = {
    "meadow_grass": ("잔디", "Meadow Grass"),
    "dry_grass": ("마른 잔디", "Dry Grass"),
    "mossy_soil": ("이끼 낀 흙", "Mossy Soil"),
    "forest_floor": ("낙엽 덮인 흙", "Forest Floor"),
    "soil": ("흙", "Soil"),
    "wet_mud": ("진흙", "Mud"),
    "fine_sand": ("모래", "Sand"),
    "river_gravel": ("자갈", "River Gravel"),
}
Y, X = np.indices((SIDE, SIDE))
UV = (X + .5) / SIDE, (Y + .5) / SIDE


def field(n, seed, rows=None):
    """Periodic 2D noise, with independent frequencies for long fibres."""
    rows = rows or n
    lattice = np.random.default_rng(seed).uniform(-1, 1, (rows, n))
    x, y = UV[0]*n, UV[1]*rows
    ix, iy = x.astype(int), y.astype(int)
    def smooth(t):
        return t*t*(3-2*t)
    u, v = smooth(x-ix), smooth(y-iy)
    a = lattice[iy, ix]*(1-u) + lattice[iy, (ix+1)%n]*u
    b = lattice[(iy+1)%rows, ix]*(1-u) + lattice[(iy+1)%rows, (ix+1)%n]*u
    return a*(1-v) + b*v


def rgb(base, value):
    return np.array(base, float) + value[..., None]


def mix(a, b, t):
    f = np.clip(t, 0, 1)[..., None]
    return a*(1-f) + b*f


def cells(n, seed):
    """Worn pebbles with individual mineral colours and recessed seams."""
    rng = np.random.default_rng(seed)
    offsets = rng.uniform(.08, .92, (n, n, 2))
    shades = rng.uniform(-1, 1, (n, n))
    px = UV[0]*n + .10*field(73, 40)
    py = UV[1]*n + .10*field(73, 41)
    first = second = np.full(X.shape, np.inf)
    color = np.zeros_like(px)
    for y in range(-1, 2):
        for x in range(-1, 2):
            i, j = np.floor(px).astype(int)+x, np.floor(py).astype(int)+y
            du, dv = offsets[j%n, i%n].transpose(2, 0, 1)
            dist = np.hypot(i+du-px, j+dv-py)
            color = np.where(dist < first, shades[j%n, i%n], color)
            second = np.minimum(second, np.maximum(first, dist))
            first = np.minimum(first, dist)
    height = np.clip((second-first)*1.8 - .32*first + .08, 0, 1)
    shine = np.roll(height, 1, 0) - np.roll(height, -1, 0) + np.roll(height, 1, 1) - height
    return height, shine, color


def earth():
    rng = np.random.default_rng(438)
    lumps = 27*field(19, 20) + 21*field(52, 21) + 24*field(132, 22)
    earth = rgb([126, 86, 58], lumps + rng.normal(0, 10, X.shape))
    h, light, pebble = cells(80, 29)
    stones = rgb([137, 116, 94], 33*pebble + 36*light + 17*h)
    return mix(earth, stones, (h-.1)*2.6 * np.clip(4*field(45, 23), 0, 1))


def turf(dry):
    rng = np.random.default_rng(961 + dry)
    shade = 22*field(7, 80) + 14*field(23, 81) + 18*field(76, 82)
    base = [145, 122, 79] if dry else [65, 85, 51]
    grass = rgb(base, shade + rng.normal(0, 10, X.shape))
    grass += field(12, 83)[..., None]*[13, 7, -2]
    grass += np.maximum(0, field(8, 84))[..., None]*[24, 15, 4]
    # Cluster strokes in wind-swept tufts, rooting the darker end in the sward.
    wind = field(12, 76)
    base_color = grass.copy()
    for _ in range(4700):
        y, x = rng.integers(SIDE, size=2)
        for dx in (-1, 1):
            lean = wind[y, x] + dx*.45
            length = rng.integers(2, 6)
            tip = rng.uniform(-10, 40)
            if rng.random() < .085:
                tip += 21
            for i in range(length):
                yy, xx = (y+i)%SIDE, (x+dx+round(lean*i))%SIDE
                blade = base_color[y,x] + (tip+39)*i/(length-1) - 30
                grass[yy, xx] = grass[yy, xx]*.33 + blade*.67
    return grass


def litter(soil):
    rng = np.random.default_rng(603)
    ground = soil*.76
    palette = [[145, 81, 32], [193, 126, 46], [119, 95, 39], [119, 56, 28], [174, 99, 41]]
    for i in range(1750):
        cy, cx = rng.integers(SIDE, size=2)
        angle = rng.uniform(0, np.pi*2)
        dx, dy = np.cos(angle), np.sin(angle)
        length = rng.uniform(2, 5)
        color = np.array(palette[rng.integers(len(palette))])
        for t in range(-int(length)-1, int(length)+1):
            width = max(0, round((1 - abs(t/length)**1.4)*length*.5))
            for v in range(-width, width+1):
                x, y = round(cx+t*dx-v*dy)%SIDE, round(cy+t*dy+v*dx)%SIDE
                ground[(y-1)%SIDE, x] *= .82
                ground[y, x] = color * (1.16 if v == 0 else .86 if v < 0 else 1.0)
    return ground + rng.normal(0, 5, X.shape)[..., None]


def materials(h, shine, shade):
    rng = np.random.default_rng(124)
    soil = earth()
    gravel = rgb([92, 90, 80], 22*shade + 25*h + 23*shine - 28*(h < .08) + 10*field(99, 88))
    gravel += np.sign(shade)[..., None]*[9, 1, -9]
    ripple = 2*np.pi*(6*UV[0] + 23*UV[1]) + 2*field(5, 16) + .54*field(20, 39)
    sand = rgb([184, 165, 130], 8*np.sin(ripple) + 3*np.sin(2*ripple)
               + 9*field(11, 17) + rng.normal(0, 7, X.shape) - (rng.random(X.shape)<.021)*30)
    clods, shine, _ = cells(25, 901)
    mud = rgb([89, 68, 55], 18*field(11, 75)+12*field(57, 74)+9*field(160, 79)+16*clods+25*shine)
    mud = mix(mud, rgb([78, 73, 68], 17*field(100, 77)+22*shine), field(12, 34)*2-.35)
    moss = rgb([52, 71, 40], 26*field(9, 35)+21*field(36, 30)+16*field(111, 33)+rng.normal(0, 6, X.shape))
    moss += np.maximum(0, field(50, 31))[..., None]*[23, 26, 9]
    tops = dict(meadow_grass=turf(False), dry_grass=turf(True), mossy_soil=moss, forest_floor=litter(soil))
    flat = dict(soil=soil, wet_mud=mud, fine_sand=sand, river_gravel=gravel)
    for k, (name, top) in enumerate(tops.items()):
        # Surface height varies across the block boundaries. Local +Y points up.
        thickness = [7, 5, 10, 4][k] + 3*field(17, 87+k, 8) + 2*field(77, 89+k, 18)
        fibre = field(164, 97+k, 35)
        depth = TILE - .5 - Y%TILE
        border = thickness - depth + 2*fibre
        roots = np.exp(-np.abs(border+1.7)*.48)
        side = mix(soil*(1-.37*roots[..., None]), top*(1-.027*depth[..., None]), border+.5)
        yield name, top, side
    for name, top in flat.items():
        yield name, top, None


def gravel_mask(height):
    # Only raise the substantial parts of pebbles. Open the mask with a
    # 3x3 footprint to remove isolated pixels; wrap before splitting tiles.
    solid = height > .38
    offsets = [(i,j) for i in (-1,0,1) for j in (-1,0,1)]
    core = np.logical_and.reduce([np.roll(solid, d, (0,1)) for d in offsets])
    raised = np.logical_or.reduce([np.roll(core, d, (0,1)) for d in offsets])
    return raised.astype('uint8').tobytes()


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2)+"\n", encoding="utf8", newline="\n")


def generate():
    (ROOT/"relief").mkdir(exist_ok=True)
    gravel = cells(53, 210)
    (ROOT/"relief/terrain.bin").write_bytes(gravel_mask(gravel[0]))
    folder = ROOT/"textures/block"
    folder.mkdir(exist_ok=True, parents=True)
    def sheet(name, pixels):
        padded = np.pad(pixels, ((PAD,PAD),(PAD,PAD),(0,0)), mode="wrap")
        Image.fromarray(np.clip(padded, 0, 255).astype("uint8")).save(folder/(name+".png"))
        return "ballistic:block/"+name

    uv = [16*PAD/SPAN]*2 + [16*(PAD+TILE)/SPAN]*2
    for name, top, side in materials(*gravel):
        item = "ballistic:"+name
        model = "ballistic:block/"+name
        tex = sheet(name, top)
        particle = name+"_particle"
        Image.fromarray(np.clip(top[:TILE,:TILE], 0, 255).astype("uint8")).save(folder/(particle+".png"))
        textures = dict(particle="ballistic:block/"+particle, top=tex,
                        bottom="ballistic:block/soil" if side is not None else tex,
                        side=sheet(name+"_side", side) if side is not None else tex)
        faces = {}
        for face in ("up","down","north","south","east","west"):
            slot = {"up":"#top", "down":"#bottom"}.get(face, "#side")
            faces[face] = dict(texture=slot, uv=uv, cullface=face)
        cube = {"from":[0,0,0], "to":[16,16,16], "faces":faces}
        write(ROOT/f"models/block/{name}.json", dict(parent="minecraft:block/block", textures=textures, elements=[cube]))
        write(ROOT/f"blockstates/{name}.json", dict(variants={"":dict(model=model)}))
        write(ROOT/f"items/{name}.json", dict(model=dict(type="minecraft:model", model=model)))
        pool = dict(rolls=1, condition=dict(type="minecraft:survives_explosion"),
                    entries=[dict(type="minecraft:item", name=item)])
        write(DATA/f"loot_table/blocks/{name}.json", dict(type="minecraft:block", pools=[pool]))
    for i, loc in enumerate(("ko_kr","en_us")):
        path = ROOT/f"lang/{loc}.json"
        labels = json.loads(path.read_text(encoding="utf8"))
        labels.update({"block.ballistic."+name: pair[i] for name, pair in BLOCKS.items()})
        path.write_text(json.dumps(labels, ensure_ascii=False, indent="\t")+"\n", encoding="utf8", newline="\n")
    for tag, names in {
        "mineable/shovel": BLOCKS,
        "grass_blocks": ["meadow_grass","dry_grass","mossy_soil","forest_floor"],
        "dirt": ["soil","wet_mud"],
        "sand": ["fine_sand"],
    }.items():
        path = RES/f"data/minecraft/tags/block/{tag}.json"
        data = json.loads(path.read_text(encoding="utf8")) if path.exists() else dict(replace=False, values=[])
        data["values"] = list(dict.fromkeys(data["values"] + ["ballistic:"+k for k in names]))
        write(path, data)


if __name__ == "__main__":
    generate()
