"""Folded tourniquet. The rotating handle occupies z >= 10.5, centred at (8, 8)."""
from pathlib import Path
import json
from PIL import Image, ImageDraw

root = Path(__file__).resolve().parents[1] / "src/main/resources/assets/ballistic"
tex = Image.new("RGB", (128, 128))
draw = ImageDraw.Draw(tex)
colors = ["#20242b","#333b45","#13151b","#e33425","#e8e3ce","#515a61","#858d90","#971f1c"]
centers = [(20,32),(60,32),(20,96),(104,16),(104,48),(60,96),(104,80),(104,112)]
for i, (cx, cy) in enumerate(centers):
    w, h = (24,16) if cx == 104 else (20,32)
    draw.rectangle((cx-w,cy-h,cx+w-1,cy+h-1), fill=colors[i])
    if i in (0,1):
        # Woven edges outside the smooth central strip sampled by the handle.
        rgb = tex.getpixel((cx,cy))
        for x in range(cx-17,cx+17):
            if cx-5 <= x < cx+5:
                continue
            for y in range(64):
                delta = 3 if (x+y)%2 else -3
                tex.putpixel((x,y), tuple(c+delta for c in rgb))
        for x in (cx-14,cx+13):
            for y in range(1,63,4):
                draw.line((x,y,x,y+1),fill="#616870")
tex.save(root/"textures/item/tourniquet.png")

strap = Image.new("RGB", (128,32), "#22272e")
draw = ImageDraw.Draw(strap)
for x in range(0,128,4):
    for y in (2,28):
        draw.rectangle((x,y,x+1,y+1), fill="#737575")
    draw.line((x,6,x,25), fill="#30353b")
strap.save(root/"textures/item/tourniquet_strap.png")
parts = []


def box(name, x, y, z, X, Y, Z, color):
    # Four texels per model unit, converted to Minecraft's 0..16 UV space.
    cx, cy = centers[color]
    faces = {}
    for sides, width, height in (("up down", X-x, Z-z), ("north south", X-x, Y-y), ("east west", Z-z, Y-y)):
        uv = [round(p/8,6) for p in (cx-2*width, cy-2*height, cx+2*width, cy+2*height)]
        for side in sides.split():
            faces[side] = dict(uv=uv,texture="#strap")
    parts.append({"name":name,"from":[x,y,z],"to":[X,Y,Z],"faces":faces})


box("fold",4,1.2,5,12,14.8,6.5,0)
box("webbing",4.05,1,6.5,11.95,15,7.75,1)
box("pull tab",4,13.9,7.75,12,15.2,8.26,3)
box("end",4,14.9,6.62,12,15.24,7.75,7)
box("keeper",3.82,2.4,4.76,12.18,5,8.1,2)
box("time tag",4,2.55,8.1,12,4.85,8.42,4)
box("mark",4.45,3.52,8.42,5.96,3.95,8.5,3)
box("mark",5,2.98,8.42,5.43,4.49,8.52,3)
box("line",6.6,3.16,8.42,11.53,3.36,8.49,5)
box("plate",4.45,5.38,7.75,11.55,11.2,8.74,2)
box("plate inset",4.9,5.75,8.74,11.1,10.85,9,5)
box("pivot",6.65,6.85,9,9.35,9.15,10.5,0)
for x in (4.4,10.8):
    box("buckle",x,11.35,7.75,x+.8,13.74,9.55,2)
    box("pin",x+.12,11.68,9.55,x+.67,12.23,9.66,6)
box("buckle bar",5.2,12.83,8.81,10.8,13.74,9.55,5)
box("rod",7.18,1.44,10.5,8.82,14.56,12.14,1)
box("centre",7,6.6,10.51,9,9.4,12.33,2)
for y in (1.36,11.53):
    box("grip",6.95,y,10.51,9.05,y+3.11,12.38,0)
    for i in range(4):
        b = round(y+.29+i*.72,3)
        box("rib",6.86,b,10.57,9.14,b+.27,12.48,5)
for y in (1.08,14.64):
    box("tip",6.93,y,10.51,9.07,y+.28,12.4,3)


def display(rotation, scale, shift=0):
    return dict(rotation=rotation, scale=[scale]*3, translation=[0,shift,0])


views = dict(gui=display([21,-30,-19],.94), ground=display([0,0,0],.45), fixed=display([0,0,0],.85))
for side in ["left","right"]:
    views["firstperson_"+side+"hand"] = display([3,-23,-12],.38,4.4)
    views["thirdperson_"+side+"hand"] = display([0,0,0],.30)
model = dict(textures=dict(particle="#strap",strap="ballistic:item/tourniquet"),elements=parts,display=views)
(root/"models/item/tourniquet.json").write_text(json.dumps(model,separators=(",",":")).replace('},{"name"', '},\n{"name"')+'\n')
