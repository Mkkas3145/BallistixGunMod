"""Drinks. One generator for every container; each drink only supplies a texture.

Layers are ordered for DrinkAnim: 0 = body, 1 = closure (cap / carton flap / pull tab), 2 = opening (hidden until opened).
Round containers are 16-sided; RoundItemMesh joins their horizontal ring faces.
"""
import json
import provision_art as art
from math import cos, pi, tan
from pathlib import Path
from PIL import Image, ImageDraw

assets = Path(__file__).resolve().parents[1] / "src/main/resources/assets/ballistic"
layers = {}


def part(name):
    global parts
    parts = layers.setdefault(name, [])


def ring(base, top, radius, uv, end=None, inside=False):
    """One 16-sided band. uv = (v0, v1) rows of the wrapped side art; end = (face, inner radius, swatch row)."""
    half = radius*tan(pi/16)
    for i in range(16):
        start = ((i+7) % 16)*8
        faces = {}
        if uv:
            faces["north" if inside else "south"] = [start, uv[0], start+8, uv[1]]
        inner = radius-.05
        if end:
            face, inner, y = end
            faces[face] = [2, y, 6, y+2]
        parts.append({
            "from": [round(8-half, 6), base, 8+inner], "to": [round(8+half, 6), top, 8+radius],
            "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": i*22.5},
            "faces": {f: {"uv": [c/8 for c in coords], "texture": "#skin"} for f, coords in faces.items()}
        })


def box(x, y, z, X, Y, Z, faces, rotation=None):
    """faces = {face: (u, v, w, h)} in texels."""
    assert x < X and y < Y and z < Z
    element = {"from": [x, y, z], "to": [X, Y, Z],
               "faces": {f: {"uv": [u/8, v/8, (u+w)/8, (v+h)/8], "texture": "#skin"} for f, (u, v, w, h) in faces.items()}}
    if rotation:
        origin, axis, angle = rotation
        element["rotation"] = {"origin": origin, "axis": axis, "angle": angle}
    parts.append(element)


def display(rotation, scale):
    return {"rotation": rotation, "scale": [scale]*3}


ICON = [24, -20, -12]


def fit(skip=("opening", "spout", "piece")):
    """The inventory icon fills its slot whatever the real size of the pack (gui_fit, shared with the guns).
    Layers that are hidden until the pack is opened are left out of the measurement."""
    import gui_fit
    shown = [e for name, elements in layers.items() if name not in skip for e in elements]
    return gui_fit.fit(gui_fit.corners(shown), ICON)


def export(container, drinks, paint, held=.44, lift=0):
    views = dict(gui=fit(), ground=display([0, 0, 0], .46), fixed=display([0, 180, 0], .86))
    for hand in ("left", "right"):
        views["firstperson_"+hand+"hand"] = dict(display([0, -21, -9], held), translation=[-1.5, 4.4, 0])
        views["thirdperson_"+hand+"hand"] = display([0, 0, 0], .32)
    for layer, elements in layers.items():
        model = dict(textures=dict(particle="#skin", skin="ballistic:item/"+drinks[0][0]), elements=elements, display=views)
        text = json.dumps(model, separators=(",", ":")).replace('},{"from"', '},\n{"from"')
        (assets/f"models/item/{container}_{layer}.json").write_text(text+"\n", encoding="utf8")
    for drink in drinks:
        name = drink[0]
        paint(*drink).save(assets/f"textures/item/{name}.png")
        models = []
        for layer in layers:
            path = f"{name}_{layer}"
            data = dict(parent=f"ballistic:item/{container}_{layer}", textures=dict(skin="ballistic:item/"+name))
            (assets/f"models/item/{path}.json").write_text(json.dumps(data)+"\n", encoding="utf8")
            models.append(dict(type="minecraft:model", model="ballistic:item/"+path))
        item = dict(model=dict(type="minecraft:composite", models=models))
        (assets/f"items/{name}.json").write_text(json.dumps(item)+"\n", encoding="utf8")
    layers.clear()


def canvas(color):
    image = Image.new("RGB", (128, 128), "#"+color)
    brush = ImageDraw.Draw(image)

    def rect(x, y, w, h, tone):
        brush.rectangle((x, y, x+w-1, y+h-1), fill="#"+tone)
    return image, rect


def shade(color, amount):
    return bytes(max(0, min(255, c+amount)) for c in bytes.fromhex(color)).hex()


# ---- Wrapped side art for the round containers (128 wide = 16 panels of 8 texels; the front panel is x 56..64).
# Rows: 0 label, 32 liquid, 48 cap side, 64 neck / bare metal, 80 base. Flat swatches: 96 cap top, 104 underside, 112 opening, 120 top.
def round_art(liquid, label, accent, ink, cap, bare):
    image, rect = canvas(liquid)
    rect(0, 32, 128, 16, liquid)
    for x in (36, 84):
        rect(x, 32, 3, 16, shade(liquid, 26))
    rect(0, 48, 128, 16, cap)
    for x in range(0, 128, 4):
        rect(x, 50, 1, 12, shade(cap, -22))
    rect(0, 48, 128, 2, shade(cap, 18))
    rect(0, 64, 128, 16, bare)
    rect(0, 64, 128, 2, shade(bare, 20))
    rect(0, 78, 128, 2, shade(bare, -18))
    rect(0, 80, 128, 16, shade(liquid, -14))
    for x in (36, 84):
        rect(x, 80, 3, 16, shade(liquid, 10))
    rect(0, 96, 128, 8, shade(cap, 10))
    rect(0, 104, 128, 8, shade(liquid, -30))
    rect(0, 112, 128, 8, "14171c")
    rect(0, 120, 128, 8, shade(bare, 8))
    return image


def pet_art(name, liquid, label, accent, ink, cap):
    image = round_art(liquid, label, accent, ink, cap, shade(liquid, 34))
    return art.drinks(image,name,label,accent,ink)


def can_art(name, body, accent, ink, band):
    image = round_art(body, body, accent, ink, "b9c0c4", "b9c0c4")
    return art.drinks(image,name,body,accent,ink)


# ---- PET bottle: tall and slim. The cap is the second layer.
# Bands marked "tapered" are built as straight cylinders at their bottom radius; RoundItemMesh pulls their
# top edge in to the next radius, so the foot and the shoulder are true slopes instead of stacked discs.
# Keep these numbers in step with RoundItemMesh.PET.
part("body")
ring(.8, 1.1, 1.8, (88, 92), end=("down", 0, 105))  # tapered .8..1.1: 1.8 -> 2.1
# Recessed grip ribs bounded by sloped walls.
for y,Y,r,v,V in [(1.1,1.6,2.1,92,96),(1.6,1.75,2.1,91,92),(1.75,1.9,1.99,90,91),
                   (1.9,2.36,2.1,86,90),(2.36,2.51,2.1,85,86),(2.51,2.66,1.99,84,85),
                   (2.66,3.2,2.1,80,84)]:
    ring(y,Y,r,(v,V))
# The label is flush with the bottle: a proud label leaves a lip you can see into from above.
ring(3.2, 9.5, 2.1, (0, 32))
ring(9.5, 10.6, 2.1, (32, 48))
for i in range(6):  # tapered 10.6..12.6: quarter-round 2.1 -> 1.0
    y = 10.6+i/3
    # Each band takes the next two texel rows of the plain area, so the shoulder has no stripe per band.
    ring(round(y, 4), round(y+1/3, 4), round(1.0+1.1*cos((y-10.6)/2*pi/2), 4), (76-2*i, 78-2*i))
ring(12.6, 13.75, 1.0, (66, 78))
ring(13.1, 13.3, 1.26, (68, 72), end=("down", 1.0, 70))
ring(13.3, 13.31, 1.26, None, end=("up", 1.0, 66))
ring(13.43,13.68,1.22,(52,61),end=("down",1.0,98))
ring(13.68,13.69,1.22,None,end=("up",1.0,97))
ring(13.74, 13.75, 1.0, None, end=("up", 0, 113))
part("cap")
# The cap is seen from below once it is off the bottle, so its underside is a full disc.
ring(13.8,14.93,1.3,(48,64),end=("down",0,97))
ring(14.93,15,1.3,(48,50),end=("up",1.16,97))
ring(14.99,15,1.16,None,end=("up",0,99))
export("pet_bottle", [
    ("water", "bfe4ef", "2f7fc4", "ffffff", "16406e", "2f7fc4"),
    ("cola", "3a1c12", "c8202a", "ffffff", "c8202a", "c8202a"),
    ("cider", "dcefd6", "2f9a4e", "ffffff", "17643a", "2f9a4e"),
    ("orange_juice", "f39a1f", "fff3d6", "f39a1f", "c4600f", "f2f2ee"),
    ("fanta", "f7741c", "1f4fa3", "f7741c", "ffffff", "1f4fa3"),
], pet_art, .5)


# ---- Gable-top carton. The ridge runs front to back; the spout is pulled out of the front gable end (+z),
# so it faces the mouth when the carton is tipped. Layers: body, spout lip (hinged on the front eave at
# y = 9.5, z = 10.3, drawn pulled out), dark opening. DrinkAnim hides the last two until the carton is opened.
# Texture: front/back art at x 0..40, side art at x 40..80 (rows 0..24 roof, 24..64 wall); swatches at x 88.
def carton_art(name, base, accent, ink, spot):
    image, rect = canvas(base)
    for x in (0, 40):
        rect(x, 0, 40, 64, base)
        rect(x, 24, 40, 5, accent)
        rect(x, 58, 40, 6, accent)
        rect(x, 0, 40, 2, shade(base, -16))
    rect(88, 0, 8, 8, shade(base, -10))
    rect(96, 0, 8, 8, "14171c")
    rect(104, 0, 8, 8, shade(base, -34))
    return art.carton(image,name,base,accent,ink)


FRONT, SIDE = (0, 24, 40, 40), (40, 24, 40, 40)
ROOF, FOLD, FIN, DARK = (40, 0, 40, 24), (0, 0, 40, 24), (88, 0, 8, 8), (96, 0, 8, 8)
part("body")
box(5.7, 1, 5.7, 10.3, 9.5, 10.3, dict(north=FRONT, south=FRONT, east=SIDE, west=SIDE, down=(104, 0, 8, 8), up=FIN))
box(5.7, 9.45, 5.7, 8.95, 9.5, 10.3, dict(up=ROOF, down=FIN, north=FIN, south=FIN), ([5.7, 9.5, 8], "z", 45))
box(7.05, 9.45, 5.7, 10.3, 9.5, 10.3, dict(up=ROOF, down=FIN, north=FIN, south=FIN), ([10.3, 9.5, 8], "z", -45))
# The gable ends are folded in. A square prism turned 45 degrees is a diamond whose upper half is exactly the
# gable triangle (the lower half sits inside the body), so the ends are flat triangles rather than steps.
HALF = 2.3/2**.5
box(8-HALF, 9.5-HALF, 5.95, 8+HALF, 9.5+HALF, 10.05, dict(north=FOLD, south=FOLD), ([8, 9.5, 8], "z", 45))
box(7.86, 11.7, 5.7, 8.14, 12.64, 10.3, dict(north=FIN, south=FIN, east=FIN, west=FIN, up=FIN))
# Raised sealed ridge and lower paper fold.
box(7.81,12.64,5.68,8.19,12.96,10.32,dict(up=FIN,east=ROOF,west=ROOF,north=FIN,south=FIN))
box(5.66,.98,5.66,10.34,1.18,10.34,dict(north=FIN,south=FIN,east=FIN,west=FIN,up=FIN))
part("spout")
LIP = dict(up=FIN, down=FIN, north=FIN, south=FIN, east=FIN, west=FIN)
box(6.5, 9.44, 10.3, 9.5, 9.5, 11.9, LIP, ([8, 9.5, 10.3], "x", -35))
for x in (6.44, 9.5):
    box(x, 9.5, 10.3, x+.06, 10.2, 11.5, LIP, ([8, 9.5, 10.3], "x", -35))
part("opening")
HOLE = 1.7/2**.5
box(8-HOLE, 9.5-HOLE, 10.05, 8+HOLE, 9.5+HOLE, 10.1, dict(south=DARK), ([8, 9.5, 8], "z", 45))
export("milk_carton", [
    ("milk", "f4f6f8", "2f6fd0", "24406e", "2f6fd0"),
    ("choco_milk", "f1e6d6", "6b3f24", "40230f", "6b3f24"),
    ("banana_milk", "fbf4cf", "f0c21c", "8a6a05", "f0c21c"),
], carton_art, lift=1.3)


# ---- Can. The pull tab pivots on its rivet at y = 12.56, z = 8.
METAL, DARK = (2, 121, 4, 2), (2, 113, 4, 2)
# Keep the tapered bands in step with RoundItemMesh.CAN.
part("body")
ring(1.5, 2.4, 2.0, (64, 72))  # tapered 1.5..2.4: 2.0 -> 2.6
ring(2.4, 11.6, 2.6, (0, 32))
ring(11.6, 12.1, 2.6, (64, 72))  # tapered 11.6..12.1: 2.6 -> 2.2
ring(12.1,12.5,2.2,(64,70),end=("up",0,121))
ring(12.5,12.69,2.2,(64,69),end=("up",2.04,65))
ring(12.5,12.69,2.04,(74,79),inside=True)
ring(1.47,1.5,2.0,(67,72),end=("down",0,76))
part("tab")
box(7.75, 12.5, 7.75, 8.25, 12.62, 8.25, dict(up=METAL, north=METAL, south=METAL, east=METAL, west=METAL))
# The opening is on the front (+z): tipped toward the face, that edge is the lower one, at the lips.
# The tab lies back from the rivet, away from the opening.
def tab(x,z,X,Z):
    box(x,12.62,z,X,12.76,Z,dict(up=(2,78,4,2),down=METAL,north=METAL,south=METAL,east=METAL,west=METAL))


tab(7.46,7.53,8.54,8.36)
tab(7.46,6.54,7.71,7.53)
tab(8.29,6.54,8.54,7.53)
tab(7.46,6.27,8.54,6.54)
box(7.84,12.76,7.84,8.16,12.82,8.16,dict(up=(2,76,3,2),north=METAL,south=METAL,east=METAL,west=METAL))
part("opening")
box(7.3, 12.5, 8.45, 8.7, 12.53, 9.75, dict(up=DARK, north=DARK, south=DARK, east=DARK, west=DARK))
export("drink_can", [
    ("canned_coffee", "5a3a24", "e8d5b0", "3a2414", "c79a5a"),
    ("energy_drink", "16233f", "b8e02a", "16233f", "2f7fe0"),
    ("beer", "d9a521", "f7f1dc", "7a4a0c", "a8741a"),
], can_art, lift=1.1)
