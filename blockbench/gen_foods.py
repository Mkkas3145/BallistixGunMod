"""Canned food and snacks. One generator for every pack; specialty snacks supply their own geometry.

Layers are ordered for FoodAnim: 0 = pack, 1 = closure (tin lid / box flap / bag seal / upper wrapper),
then 2 = the piece carried to the mouth (spoon, cookie, chip, cracker) or, for the bar, 2..4 = the bites from the top down.
The tin is 16-sided; RoundItemMesh joins the horizontal ring faces of its first two layers.
"""
import json
import provision_art as art
from math import pi, tan
from pathlib import Path
from PIL import Image, ImageDraw

assets = Path(__file__).resolve().parents[1] / "src/main/resources/assets/ballistic"
layers = {}


def part(name):
    global parts
    parts = layers.setdefault(name, [])


def ring(base, top, radius, uv, end=None, inside=False):
    half = radius*tan(pi/16)
    for i in range(16):
        start = ((i+7) % 16)*8
        faces = {}
        if uv:
            faces["north" if inside else "south"] = [start, uv[0], start+8, uv[1]]
        inner = radius-.05
        if end:
            # A fourth value picks a whole 8 x 8 patch instead of the flat swatch (speckled contents).
            face, inner, y = end[:3]
            faces[face] = [start, y, start+8, y+8] if len(end) > 3 else [2, y, 6, y+2]
        parts.append({
            "from": [round(8-half, 6), base, 8+inner], "to": [round(8+half, 6), top, 8+radius],
            "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": i*22.5},
            "faces": {f: {"uv": [c/8 for c in coords], "texture": "#skin"} for f, coords in faces.items()}
        })


def box(x, y, z, X, Y, Z, faces):
    """faces = {face: (u, v, w, h)} in texels; one tuple paints every face."""
    assert x < X and y < Y and z < Z
    if isinstance(faces, tuple):
        faces = {f: faces for f in "north south east west up down".split()}
    parts.append({"from": [x, y, z], "to": [X, Y, Z],
                  "faces": {f: {"uv": [u/8, v/8, (u+w)/8, (v+h)/8], "texture": "#skin"} for f, (u, v, w, h) in faces.items()}})


def display(rotation, scale):
    return {"rotation": rotation, "scale": [scale]*3}


ICON = [24, -20, -12]


def fit(skip=("opening", "spout", "piece")):
    """The inventory icon fills its slot whatever the real size of the pack (gui_fit, shared with the guns).
    Layers that are hidden until the pack is opened are left out of the measurement."""
    import gui_fit
    shown = [e for name, elements in layers.items() if name not in skip for e in elements]
    return gui_fit.fit(gui_fit.corners(shown), ICON)


def export(pack, foods, paint, held=.44, gui=1.08, lift=0):
    views = dict(gui=fit(), ground=display([0, 0, 0], .46), fixed=display([0, 180, 0], .86))
    for hand in ("left", "right"):
        views["firstperson_"+hand+"hand"] = dict(display([0, -21, -9], held), translation=[-1.5, 4.4, 0])
        views["thirdperson_"+hand+"hand"] = display([0, 0, 0], round(held*.66, 3))
    for layer, elements in layers.items():
        model = dict(textures=dict(particle="#skin", skin="ballistic:item/"+foods[0][0]), elements=elements, display=views)
        text = json.dumps(model, separators=(",", ":")).replace('},{"from"', '},\n{"from"')
        (assets/f"models/item/{pack}_{layer}.json").write_text(text+"\n", encoding="utf8")
    for food in foods:
        name = food[0]
        paint(*food).save(assets/f"textures/item/{name}.png")
        models = []
        for layer in layers:
            path = f"{name}_{layer}"
            if pack != name:
                data = dict(parent=f"ballistic:item/{pack}_{layer}", textures=dict(skin="ballistic:item/"+name))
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


STEEL = "b9c0c4"


def mix(a, b, t):
    return bytes(round(x+(y-x)*t) for x, y in zip(bytes.fromhex(a), bytes.fromhex(b))).hex()


def light(image, box, top, bottom):
    """Shade a region from +top at its first row to -bottom at its last: printed packs are never one flat tone."""
    x, y, w, h = box
    for j in range(h):
        d = round(top-(top+bottom)*j/max(1, h-1))
        for i in range(w):
            image.putpixel((x+i, y+j), tuple(max(0, min(255, c+d)) for c in image.getpixel((x+i, y+j))))


# ---- Tin. Wrapped label rows 0..32 (front panel at x 56..64), bare steel rows 64..80.
# Flat swatches: 104 underside, 112 lid, 120 steel. Rows 96..104: the contents, with an 8 x 8 speckled patch at x 0.
def tin_art(name, label, accent, ink, food):
    image, rect = canvas(STEEL)
    # Bare steel: bright bead at the top, darker bead at the bottom, a fine ridge between.
    rect(0, 64, 128, 2, shade(STEEL, 26))
    rect(0, 69, 128, 1, shade(STEEL, -14))
    rect(0, 70, 128, 1, shade(STEEL, 12))
    rect(0, 78, 128, 2, shade(STEEL, -24))
    rect(0, 96, 128, 8, food)
    for x, y, d in ((1, 97, 30), (5, 98, -34), (3, 101, -22), (6, 102, 26), (1, 103, -30), (4, 96, 18)):
        rect(x, y, 2, 1, shade(food, d))
    rect(0, 104, 128, 8, shade(STEEL, -30))
    rect(0, 112, 128, 8, shade(STEEL, 12))
    rect(0, 120, 128, 8, STEEL)
    return art.tin(image,name,label,accent,ink,food)


# The tin is hollow, so the contents can sink as they are eaten. Layers: body, lid, contents, pull ring.
# The lid hinges on the back rim (y = 8, z = 5.2); the ring lies on the front of the lid and hinges on its rivet (y = 8.1, z = 9.5).
METAL, DIM = (2, 121, 4, 2), (2, 105, 4, 2)
part("body")
ring(3,3.13,3.04,(64,70),end=("down",0,105))
ring(3.13,3.14,3.04,None,end=("up",2.85,121))
ring(3.13,3.3,2.85,(72,78))
ring(3.3, 7.4, 3.0, (0, 32), end=("down", 2.85, 105))
ring(7.4, 8.0, 3.0, (64, 72))
ring(8.0, 8.01, 3.0, None, end=("up", 2.85, 121))
ring(3.5, 8.0, 2.85, (64, 80), inside=True)
ring(3.49, 3.5, 2.85, None, end=("up", 0, 105))
part("lid")
ring(8.0, 8.12, 2.8, (64, 66), end=("up", 2.45, 113))
ring(8,8.05,2.45,None,end=("up",0,121))
ring(8.05,8.09,2.08,(77,79),end=("up",1.92,65))
ring(8.05,8.09,1.92,(75,78),inside=True)
ring(8.05,8.09,1.39,(75,77),end=("up",1.24,66))
ring(8.05,8.09,1.24,(75,78),inside=True)
ring(7.99, 8.0, 2.8, None, end=("down", 0, 121))
part("contents")
ring(7.29, 7.3, 2.85, None, end=("up", 0, 96, "patch"))
part("ring")
box(7.69,8.09,9.15,8.31,8.13,9.81,METAL)
for x in (7.23,8.51):
    box(x,8.13,9.77,x+.26,8.28,10.33,DIM)
box(7.23,8.13,10.33,8.77,8.28,10.58,DIM)
box(7.23,8.13,9.5,8.77,8.28,9.77,DIM)
box(7.84,8.28,9.53,8.16,8.36,9.75,METAL)
export("food_tin", [
    ("canned_tuna", "1f5fa8", "f2c230", "ffffff", "d9b79a"),
    ("canned_ham", "1c3f7a", "f2c230", "ffffff", "e08a86"),
    ("canned_corn", "2f9a4e", "f7d23a", "ffffff", "f5cf3d"),
    ("canned_beans", "b5372b", "f4e6c8", "ffffff", "b8612f"),
    ("canned_peach", "f0a23c", "fff1d0", "8a4a0c", "f6b24a"),
    ("canned_saury", "5c6f7d", "e8edf0", "ffffff", "8a7a6a"),
], tin_art, .68, 1.3, 3.2)


# ---- Box and bag. Texture: front art at x 0..48 (48 tall), side at x 48..80, top at x 80..112; swatches on row 64:
# x 0 food (what shows inside), x 8 piece, x 16 piece detail, x 24 plain pack color.
def pack_art(name, base, accent, ink, food, piece, detail):
    image, rect = canvas(base)
    # Side: nutrition table. Top: logo plate.
    rect(48, 0, 32, 48, mix(base, "000000", .12))
    rect(48, 0, 32, 7, accent)
    rect(48, 41, 32, 7, accent)
    rect(52, 11, 24, 26, "f4f1e6")
    rect(52, 11, 24, 4, "22262d")
    for j in range(5):
        rect(54, 18+j*4, 14-j % 2*3, 1, "5c626c")
        rect(71, 18+j*4, 3, 1, "22262d")
    light(image, (48, 0, 32, 48), 10, 14)
    rect(80, 0, 32, 48, mix(base, "000000", .08))
    rect(83, 16, 26, 16, accent)
    rect(85, 18, 22, 12, mix(accent, "ffffff", .35))
    rect(88, 22, 16, 4, ink)
    rect(0, 64, 8, 8, food)
    rect(8, 64, 8, 8, piece)
    rect(16, 64, 8, 8, detail)
    rect(24, 64, 8, 8, shade(base, -18))
    return art.snack(image,name,base,accent,ink,piece,detail)


ART, EDGE, TOP = (0, 0, 48, 48), (48, 0, 32, 48), (80, 0, 32, 48)
FOOD, PIECE, DETAIL, PLAIN = (1, 65, 6, 6), (9, 65, 6, 6), (17, 65, 6, 6), (25, 65, 6, 6)

part("body")
box(5,3,6.2,11,9,9.8,dict(north=ART,south=ART,east=EDGE,west=EDGE,down=PLAIN))
box(5.05,8.77,6.25,10.95,8.8,9.75,dict(up=(0,76,36,22)))
for x in (5,10.58):
    box(x,8.8,6.2,x+.42,8.99,9.8,dict(up=PLAIN,east=PLAIN,west=PLAIN))
for z in (6.2,9.68):
    box(5.42,8.8,z,10.58,8.99,z+.12,dict(up=PLAIN,north=PLAIN,south=PLAIN))
part("flap")
box(5, 9, 6.2, 11, 9.14, 9.8, dict(up=TOP, down=PLAIN, north=PLAIN, south=PLAIN, east=PLAIN, west=PLAIN))
box(5.2,8.58,9.8,10.8,9.14,9.9,PLAIN)
box(7.22,8.36,9.8,8.78,8.58,9.9,PLAIN)
part("piece")
# Cookie with clipped corners; the cracker overrides this layer.
box(6.7,9.3,7.24,9.3,9.66,8.76,PIECE)
for z in (6.86,8.76):
    box(7.08,9.3,z,8.92,9.66,z+.38,PIECE)
for x,z in ((7.16,7.3),(8.41,7.9),(7.5,8.51),(7.83,7.12),(7.21,8.02)):
    box(x,9.66,z,x+.33,9.73,z+.29,DETAIL)
export("food_box", [
    ("choco_chip_cookie", "2a62b8", "f2c230", "ffffff", "b9803f", "c98f4e", "4a2a14"),
    ("cracker", "c8352b", "f7e3b0", "ffffff", "e6c27a", "efcf8c", "c79a4a"),
], pack_art, .64, 1.2, 2.3)

part("body")
box(5, 2.5, 7, 11, 10, 9, dict(north=ART, south=ART, east=EDGE, west=EDGE, down=PLAIN, up=(0,76,36,22)))
# Folded side gussets and crimped ends.
for x in (4.87,11):
    box(x,2.84,7.35,x+.13,9.61,8.65,dict(east=EDGE,west=EDGE,north=PLAIN,south=PLAIN,up=PLAIN,down=PLAIN))
CRIMP = (33,65,4,4)
box(5,2.36,7.18,11,2.5,8.82,PLAIN)
box(5,2.23,7.43,11,2.36,8.57,PLAIN)
box(5,1.8,7.7,11,2.23,8.3,PLAIN)
for i in range(15):
    x=5.09+.39*i
    box(x,1.88,8.3,x+.17,2.23,8.39,CRIMP)
part("seal")
box(5,10,7,11,10.12,9,PLAIN)
box(5,10.12,7.2,11,10.27,8.8,PLAIN)
box(5,10.27,7.42,11,10.39,8.58,PLAIN)
box(5,10.39,7.6,11,11,8.4,PLAIN)
for i in range(15):
    x=5.09+.39*i
    box(x,10.39,8.4,x+.17,10.95,8.49,CRIMP)
part("piece")
box(7.37,10.38,7.34,8.63,10.52,8.66,PIECE)
for x in (7.03,8.63):
    box(x,10.46,7.57,x+.34,10.61,8.43,PIECE)
for x in (7.51,7.84,8.17,8.5):
    box(x,10.52,7.44,x+.085,10.55,8.56,DETAIL)
export("food_bag", [
    ("potato_chips", "e2b01e", "c8352b", "7a1a12", "3a2a12", "f1d06a", "d9b24a"),
    ("gummy", "d93a7a", "ffe36e", "ffffff", "5a1030", "f24a4a", "601c31"),
], pack_art, .66, 1.1, 1.8)


# ---- Bar. Texture: wrapper front at x 0..48 (rows 0..24 upper half, 24..48 lower half), swatches on row 64:
# x 0 bar, x 8 bitten face, x 24 plain wrapper.
def bar_art(name, base, accent, ink, bar, inside):
    image, rect = canvas(base)
    rect(0, 64, 8, 8, bar)
    rect(8, 64, 8, 8, inside)
    rect(24, 64, 8, 8, shade(base, -18))
    return art.bar(image,name,base,accent,ink)


UPPER, LOWER, BITE = (0, 0, 48, 24), (0, 24, 48, 24), (9, 65, 6, 6)
# The wrapper is seen from inside once it is peeled open, and a box only has outward faces. So the lower half is
# capped where the bar comes out, and the upper half is four thin walls and a top, each with both of its sides.
part("lower")
box(6.2, 2.6, 7.3, 9.8, 7.5, 8.7, dict(north=LOWER, south=LOWER, east=PLAIN, west=PLAIN, down=PLAIN, up=PLAIN))
box(6.2, 2, 7.85, 9.8, 2.6, 8.15, (0,84,32,12))
box(6.5, 7.5, 7.5, 9.5, 7.56, 8.5, dict(up=BITE, north=FOOD, south=FOOD, east=FOOD, west=FOOD))
part("upper")
WALL = dict(up=PLAIN, down=PLAIN, east=PLAIN, west=PLAIN)
box(6.2, 7.5, 8.6, 9.8, 12.2, 8.7, dict(WALL, south=UPPER, north=PLAIN))
box(6.2, 7.5, 7.3, 9.8, 12.2, 7.4, dict(WALL, north=UPPER, south=PLAIN))
box(6.2, 7.5, 7.4, 6.3, 12.2, 8.6, PLAIN)
box(9.7, 7.5, 7.4, 9.8, 12.2, 8.6, PLAIN)
box(6.3, 12.1, 7.4, 9.7, 12.2, 8.6, PLAIN)
box(6.2, 12.2, 7.85, 9.8, 12.8, 8.15, (0,84,32,12))
for i, (y, Y) in enumerate(((10.5, 12), (9, 10.5), (7.56, 9))):
    part(f"bite{i+1}")
    box(6.5, y, 7.5, 9.5, Y, 8.5, dict(north=FOOD, south=FOOD, east=FOOD, west=FOOD, up=FOOD))
    for x in (6.61,8.05):
        box(x,y+.09,8.5,x+1.32,Y-.09,8.59,dict(south=FOOD,east=BITE,west=BITE,up=BITE,down=BITE))
export("food_bar", [
    ("choco_bar", "6b2f1a", "e9b43a", "fff3d6", "5a3320", "7a4a2e"),
    ("energy_bar", "2f7a4a", "f4f1e2", "ffffff", "b98a4e", "d2a868"),
], bar_art, .62, 1.08, .7)


# Item-specific bites retain the grip centre and animation layer index of the shared pack.
def piece_model(name, parent):
    template=json.loads((assets/f"models/item/{parent}.json").read_text())
    template["textures"]["skin"]="ballistic:item/"+name
    template["elements"]=parts
    (assets/f"models/item/{name}_piece.json").write_text(json.dumps(template,separators=(",",":"))+chr(10))
    layers.clear()


part("piece")
box(6.71,9.34,6.81,9.29,9.59,9.19,PIECE)
for x in (7.08,7.92,8.76):
    for z in (7.18,7.91,8.64):
        box(x,9.59,z,x+.18,9.61,z+.18,DETAIL)
piece_model("cracker","food_box_piece")
part("piece")
box(7.46,10.24,7.31,8.54,10.77,7.98,PIECE)
box(7.56,10.27,7.98,8.44,10.74,8.68,PIECE)
box(7.83,10.77,7.69,8.17,10.83,7.9,PIECE)
box(7.93,10.83,7.71,8.07,10.85,7.8,DETAIL)
for x in (7.72,8.17):
    box(x,10.77,7.49,x+.11,10.81,7.61,DETAIL)
for x in (7.36,8.32):
    box(x,10.3,7.12,x+.32,10.71,7.44,PIECE)
    box(x-.06,10.33,8.04,x+.38,10.69,8.32,PIECE)
    box(x,10.29,8.49,x+.32,10.8,8.85,PIECE)
piece_model("gummy","food_bag_piece")

# Separate wrappers and bites, retaining FoodAnim's hinge and grip coordinates.
def swatch(i):
    return (8*i+1,65,6,6)


def slab(x,y,z,X,Y,Z,color,omit="",**paint):
    faces={f:swatch(color) for f in "north south east west up down".split() if f not in omit.split()}
    box(x,y,z,X,Y,Z,dict(faces,**paint))


def seal_strip(y,Y,z,Z,join):
    slab(5,y,z,11,Y,Z,2,join)
    for i in range(14):
        x=5.1+.42*i
        slab(x,y+.04,Z,x+.2,Y-.04,Z+.08,3,"north")


for name,base,accent in (("hardtack","394729","edc780"),("popcorn","ce2135","ffcb45")):
    part("body")
    # Inset the contents below the rim. No outer wall is duplicated by a rim strip.
    slab(5,2.5,7,11,9.84,9,0,north=ART,south=ART,east=EDGE,west=EDGE,up=(0,76,36,22))
    for x in (5,10.83):
        slab(x,9.84,7,x+.17,10,9,2,"down")
    for z in (7,8.87):
        slab(5.17,9.84,z,10.83,10,z+.13,0,"down east west")
    for x,side in ((4.82,"east"),(11,"west")):
        slab(x,2.94,7.43,x+.18,9.5,8.57,2,side)
    slab(5,2.3,7.24,11,2.5,8.76,0,"up")
    seal_strip(1.81,2.3,7.72,8.28,"up")
    part("seal")
    slab(5,10.01,7,11,10.19,9,0)
    slab(5,10.19,7.29,11,10.39,8.71,3,"down")
    seal_strip(10.39,11,7.64,8.36,"down")
    part("piece")
    if name=="hardtack":
        slab(7,10.29,7.47,9,10.67,8.53,7)
        for z in (7.28,8.53):
            slab(7.16,10.29,z,8.84,10.67,z+.19,7,"south" if z<8 else "north")
        slab(7.1,10.67,7.44,8.9,10.74,8.56,8,"down")
        for x in (7.52,8.29):
            slab(x,10.74,7.91,x+.18,10.76,8.09,9,"down")
    else:
        slab(7.54,10.06,7.55,8.48,10.61,8.45,12)
        for x,y,z,w,h,d,c in ((7.12,10.21,7.54,.71,.73,.81,10),(7.72,10.23,7.19,.65,.57,.69,11),
                              (8.22,10.14,7.76,.61,.77,.74,10),(7.57,10.32,8.18,.77,.54,.61,11),
                              (7.62,10.59,7.52,.79,.58,.65,10),(7.91,10.77,8.09,.36,.2,.32,12)):
            slab(x,y,z,x+w,y+h,z+d,c)
    export(name,[(name,base,accent,art.cream)],art.specialty,.66)


part("body")
slab(5,3,6.2,11,8.74,9.8,0,north=ART,south=ART,west=EDGE,east=EDGE,up=(0,76,36,22))
for x in (5,10.71):
    slab(x,8.74,6.2,x+.29,9,9.8,1,"down")
for z in (6.2,9.64):
    slab(5.29,8.74,z,10.71,9,z+.16,2,"down east west")
part("flap")
slab(5,9.01,6.2,11,9.16,9.8,0,up=TOP)
slab(5.32,8.68,9.8,10.68,9.16,9.93,2,"north")
slab(7.28,8.49,9.81,8.72,8.68,9.92,1,"up")
part("piece")
# Stepped round cake with a marshmallow centre.
cake = [(9.03,9.15,1.23,4),(9.15,9.36,1.36,5),(9.36,9.56,1.32,6),
        (9.56,9.77,1.36,5),(9.77,9.91,1.31,4),(9.91,9.98,1.15,5)]
for i,(y,Y,r,c) in enumerate(cake):
    # Only the wider tier needs a face at each joint.
    hidden = ""
    if i and cake[i-1][2]>=r: hidden+=" down"
    if i+1<len(cake) and cake[i+1][2]>r: hidden+=" up"
    for j,(lo,hi,width) in enumerate(((-1,-.78,.48),(-.78,-.42,.82),(-.42,.42,1),(.42,.78,.82),(.78,1,.48))):
        omit=("south" if j<2 else "north" if j>2 else "")
        slab(8-width*r,y,8+lo*r,8+width*r,Y,8+hi*r,c,omit+hidden)
export("choco_pie",[("choco_pie","bd1933","ffc76b",art.cream)],art.specialty,.64)


part("lower")
slab(6.2,2.6,7.3,9.8,7.5,8.7,2,north=LOWER,south=LOWER,up=swatch(14))
slab(6.2,2,7.85,9.8,2.6,8.15,1,"up")
part("upper")
for z,face in ((7.3,"north"),(8.6,"south")):
    slab(6.2,7.51,z,9.8,12.2,z+.1,2,**{face:UPPER})
for x in (6.2,9.7):
    slab(x,7.51,7.4,x+.1,12.2,8.6,2,"north south")
slab(6.3,12.1,7.4,9.7,12.2,8.6,0,"north south east west")
slab(6.2,12.2,7.85,9.8,12.8,8.15,1,"down")
for i,(y,Y) in enumerate(((10.5,12),(9,10.5),(7.5,9))):
    part(f"bite{i+1}")
    slab(6.54,y,7.53,9.46,Y,8.47,13,"down",up=swatch(14))
    slab(6.54,y,8.47,6.73,Y,8.53,14,"north down")
    slab(6.73,y,8.47,9.46,Y,8.53,13,"north west down",up=swatch(14))
export("yokan",[("yokan","641634","f0bf62",art.cream)],art.specialty,.62)
