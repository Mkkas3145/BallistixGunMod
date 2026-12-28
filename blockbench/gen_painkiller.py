"""Generate the 16-sided pill bottle. RoundItemMesh joins the horizontal ring faces."""
import json
from math import pi, tan
from pathlib import Path
from PIL import Image, ImageDraw

assets = Path(__file__).resolve().parents[1] / "src/main/resources/assets/ballistic"
tex = Image.new("RGB", (128, 128), "#ffe8a3")
draw = ImageDraw.Draw(tex)


def rect(x, y, w, h, color):
    draw.rectangle((x, y, x+w-1, y+h-1), fill="#"+color)


# Unwrapped side texture, eight texels per panel. Seams run down the back.
for y, h, color in [
    (0, 32, "fcf7e9"), (0, 4, "143554"), (4, 2, "009b9b"), (26, 2, "009b9b"),
    (28, 4, "143554"), (32, 16, "e77813"), (32, 2, "ffa51f"), (34, 2, "f7931b"),
    (45, 2, "ce550e"), (47, 1, "9c330d"), (48, 16, "e4e8e3"),
    (64, 16, "e8eeec"), (64, 2, "faf9ef"), (77, 1, "c6d2d3"), (78, 2, "8d9da6"),
    (80, 16, "9b350e"), (80, 3, "e98019"), (83, 2, "ffb43a"), (85, 3, "c0590b"),
    (96, 8, "52200d"), (104, 8, "ffac29"), (112, 8, "fffef6"), (120, 8, "c7d3d6")
]:
    rect(0, y, 128, h, color)
for i in range(0, 128, 4):
    rect(i, 49, 1, 14, "a7b6bf")
    rect(i+1, 49, 1, 14, "fffef5")
rect(57, 8, 6, 16, "e34b28")
rect(52, 13, 16, 6, "e34b28")
for x in [24, 73]:
    for j, length in enumerate([18, 22, 16, 20, 12]):
        rect(x, 9+j*3, length, 1, "627285")
    rect(x, 8, 18, 2, "173955")
for x in [6, 8, 11, 12, 15, 18, 20, 105, 107, 108, 111, 113, 116]:
    rect(x, 10, 1, 11, "203651")
for x in (18, 42, 77, 93):
    rect(x, 35, 2, 8, "ffb534")
    rect(x+2, 35, 1, 9, "f69017")
tex.save(assets/"textures/item/painkiller.png")

# Share the bottle geometry and cap pivot. The two or four bars identify each dose.
def medicine(name, hearts, dark, base, accent, light):
    bottle = Image.new("RGB", (128,128), "#"+base)
    brush = ImageDraw.Draw(bottle)

    def stripe(x, y, w, h, color):
        brush.rectangle((x,y,x+w-1,y+h-1), fill="#"+color)

    for y, h, color in [
        (0,32,"f6f8f2"),(0,5,dark),(5,2,accent),(25,2,accent),(27,5,dark),
        (32,2,light),(34,2,accent),(45,3,dark),(48,16,base),(64,16,accent),
        (64,2,light),(77,3,dark),(80,16,dark),(81,4,accent),(96,8,"192533"),
        (104,8,light),(112,8,"fffffc"),(120,8,light)
    ]:
        stripe(0,y,128,h,color)
    for x in range(0,128,4):
        stripe(x,49,1,14,dark)
        stripe(x+1,49,1,14,accent)
    for x in (6,8,11,12,15,18,20,105,107,108,111,113,116):
        stripe(x,10,1,11,"203651")
    for x in (26,76):
        for j,length in enumerate([19,14,17,11]):
            stripe(x,10+j*3,length,1,"627285" if j else dark)
    stripe(57,9,6,14,base)
    stripe(53,13,14,6,base)
    for j in range(hearts):
        stripe(60-4*hearts+j*8,28,5,3,"ffffff")
    for x in (16,43,78,95):
        stripe(x,36,2,8,accent)
    bottle.save(assets/f"textures/item/{name}.png")
    for folder, data in [
        ("items",dict(model=dict(type="minecraft:model",model="ballistic:item/"+name))),
        ("models/item",dict(parent="ballistic:item/painkiller", textures=dict(bottle="ballistic:item/"+name)))
    ]:
        (assets/f"{folder}/{name}.json").write_text(json.dumps(data)+chr(10), encoding="utf8")


medicine("anti_inflammatory",2,"153b78","2365ba","54ace3","bbecff")
medicine("antibiotic",4,"0a493b","10855c","53cc8b","bbf5cd")

parts = []


def ring(name, base, top, radius, uv, inside=False, end=None):
    half = radius*tan(pi/16)
    for i in range(16):
        side = "north" if inside else "south"
        start = ((i+7) % 16)*8
        faces = {}
        if uv:
            faces[side] = [start, uv[0], start+8, uv[1]]
        inner = radius-.05
        if end:
            face, inner, y = end
            faces[face] = [2, y, 6, y+2]
        parts.append({
            "name": name, "from": [round(8-half, 6), base, 8+inner], "to": [round(8+half, 6), top, 8+radius],
            "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": i*22.5},
            "faces": {f: {"uv":[c/8 for c in coords], "texture":"#bottle"} for f, coords in faces.items()}
        })


ring("foot", 1, 1.38, 3.63, (86, 93), end=("down", 0, 92))
ring("base", 1.38, 3.62, 3.96, (32, 48), end=("down", 3.63, 90))
ring("label", 3.62, 9.47, 3.96, (0, 32))
ring("shoulder", 9.47, 10.35, 3.96, (32, 40), end=("up", 3.59, 105))
ring("step", 10.35, 10.77, 3.59, (83, 90), end=("up", 2.81, 105))
ring("neck", 10.77, 11.60, 2.81, (80, 95))
ring("lip", 11.60, 11.995, 3.02, (81, 89), end=("up", 2.42, 105))
ring("rim", 11.59, 11.60, 3.02, None, end=("down", 2.81, 92))
ring("inside", 8.2, 11.995, 2.42, (86, 103), inside=True)
ring("shadow", 8.19, 8.2, 2.42, None, end=("up", 0, 100))
# Caps are animated around y=13.5 and split from the body at y=12.
ring("lid seat", 12, 12.44, 3.63, (72, 80), end=("down", 3.21, 122))
ring("lid wall", 12, 14.53, 3.21, (78, 79), inside=True)
ring("lid inside", 14.53, 14.54, 3.22, None, end=("down", 0, 122))
ring("grip", 12.44, 14.54, 3.92, (48, 64), end=("down", 3.63, 122))
ring("bead", 14.54, 14.78, 3.92, (65, 71), end=("up", 3.66, 114))
ring("lid top", 14.78, 15, 3.66, (68, 75), end=("up", 0, 114))


def display(rotation, scale):
    return {"rotation": rotation, "scale": [scale]*3}


views = dict(gui=display([24, -20, -12], 1), ground=display([0, 0, 0], .46), fixed=display([0, 180, 0], .86))
for hand in ("left", "right"):
    views["firstperson_"+hand+"hand"] = dict(display([0, -21, -9], .41), translation=[-1.5, 4.6, 0])
    views["thirdperson_"+hand+"hand"] = display([0, 0, 0], .30)
model = dict(textures=dict(particle="#bottle", bottle="ballistic:item/painkiller"), elements=parts, display=views)
(assets/"models/item/painkiller.json").write_text(json.dumps(model, separators=(",", ":")).replace('},{"name"', '},\n{"name"')+'\n', encoding="utf8")
