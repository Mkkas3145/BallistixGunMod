"""Medical supply layers are ordered for SupplyAnim. Coordinates in model pixels."""
from pathlib import Path
from random import Random
from PIL import Image, ImageDraw
import json

root = Path(__file__).resolve().parents[1]/"src/main/resources/assets/ballistic"


def save(path, data):
    (root/(path+".json")).write_text(json.dumps(data, separators=(",",":")).replace('},{"from"', '},\n{"from"')+"\n", encoding="utf8")


def item(name):
    return dict(type="minecraft:model", model="ballistic:item/"+name)


def display(rot, scale, y=0):
    return dict(rotation=rot, scale=[scale]*3, translation=[0,y,0])


colors = "202732 344054 697987 c7d3d7 f8f4e6 155071 217e9d 45adbc 384335 586544 889261 b4b18a 8f2432 c9393f f75a4d ffaa24 815132 c48b51 e7b777 634436 19212a 27a888 457bb6 f5de91".split()
atlas = Image.new("RGB",(256,256))
draw = ImageDraw.Draw(atlas)
for i,color in enumerate(colors):
    x,y = i%4*64,i//4*40
    draw.rectangle((x,y,x+63,y+39),fill="#"+color)
    rgb = atlas.getpixel((x,y))
    # Only the wood keeps a grain. Fabric swatches stay flat: a checker dither reads as dirt once minified.
    if i in (16,17,18,19):
        for u in range(64):
            for v in range(40):
                delta = (u*31+v//5*17)%15-7
                atlas.putpixel((x+u,y+v),tuple(c+delta for c in rgb))
atlas.save(root/"textures/item/medical_supplies.png")
layers = {}
texture = "medical_supplies"


def part(name):
    global boxes
    boxes = layers.setdefault(name,[])


def box(x,y,z,X,Y,Z,c):
    assert x<X and y<Y and z<Z
    u,v = c%4*4+2,(c//4*40+20)/16
    faces = {}
    for names,w,h in (("up down",X-x,Z-z),("east west",Z-z,Y-y),("north south",X-x,Y-y)):
        for face in names.split():
            uv = [u-w/16,v-h/16,u+w/16,v+h/16]
            if texture == "medical_kits":
                uv = [n/2 for n in uv]
            faces[face]=dict(uv=uv,texture="#skin")
    boxes.append({"from":[x,y,z],"to":[X,Y,Z],"faces":faces})


def cross(x,y,z,r,color=4):
    a = r/3
    box(x-a,y-r,z,x+a,y+r,z+.12,color)
    for lo,hi in ((-r,-a),(a,r)):
        box(x+lo,y-a,z,x+hi,y+a,z+.12,color)


def export(name, scale, gui, tilt=-8):
    views=dict(gui=display([22,-29,tilt],gui),ground=display([0,0,0],.42),fixed=display([0,0,0],.85))
    for hand in ("left","right"):
        views["firstperson_"+hand+"hand"]=display([7,-24,-8],scale,4)
        views["thirdperson_"+hand+"hand"]=display([0,0,0],.34)
    models=[]
    for layer, elements in layers.items():
        path=name+"_"+layer
        save("models/item/"+path,dict(textures=dict(particle="#skin",skin="ballistic:item/"+texture),elements=elements,display=views))
        models.append(item(path))
    save("items/"+name,dict(model=dict(type="minecraft:composite",models=models)))
    layers.clear()


# Two halves fold face to face about the pin at y=11.5, z=8.
for front in (False,True):
    part("fold" if front else "base")
    z=8.14 if front else 6.22
    for x in (4.94,8.10):
        box(x,4.5,z,x+2.96,11.44,z+1.64,17)
        box(x+.19,4.61,z+1.64,x+2.77,11.29,z+1.72,18)
        box(x+.92,4.92,z+1.72,x+2.01,5.27,z+1.8,19)
    if front:
        cross(6.4,9.74,9.86,1.12,13)
    for x in ((5.15,9.15) if front else (6.16,10.16)):
        box(x,10.68,7.57,x+.98,11.86,8.43,2)
for i,z in enumerate((6.22,8.14)):
    part("top_strap" if i else "base_strap")
    box(4.77,6.42,z-.08,11.23,8.01,z+1.85,19)
    box(7.08,6.36,z+1.85,9.27,8.07,z+2.06,2)
    box(7.36,6.59,z+2.06,8.99,7.84,z+2.15,0)
    box(8.13,7.02,z+2.15,9.18,7.42,z+2.25,3)
export("splint",.52,1.44,-21)

# Dedicated kit atlas. Keep the wood and straps on their original UV grid.
texture = "medical_kits"
rng = Random(8917)
kit = Image.new("RGB", (512,512))
kit.paste(atlas)
draw = ImageDraw.Draw(kit)
slots = [(x,y) for y in range(0,512,64) for x in range(0,512,64) if x>=256 or y>=256]
tiles = {}


def tile(key, w, h, color, style="cloth", trim=None):
    x,y = slots.pop(0)
    assert w<=60 and h<=60
    rgb=bytes.fromhex(color)
    ox,oy=x+2,y+2
    for u in range(-2,w+2):
        for v in range(-2,h+2):
            i,j=max(0,min(u,w-1)),max(0,min(v,h-1))
            edge=min(i,j,w-1-i,h-1-j)
            # Clean panels: a soft top-to-bottom gradient instead of per-pixel noise and weave dither.
            shade=round(5-10*j/max(1,h-1))
            if style=="web":
                shade += 4 if j%3==0 else -2
            shade += (-14 if edge==0 else 5 if edge==1 else 0)
            kit.putpixel((ox+u,oy+v),tuple(max(0,min(255,c+shade)) for c in rgb))
    def rect(a,b,c,d,tone):
        draw.rectangle((ox+a,oy+b,ox+a+c-1,oy+b+d-1),fill="#"+tone)
    if trim:
        # Stitching sits close to the panel color so it reads as a seam, not as speckles.
        seam=bytes((a*3+b*2)//5 for a,b in zip(rgb,bytes.fromhex(trim))).hex()
        for i in range(3,w-4,4):
            for j in (3,h-4):
                rect(i,j,3,1,seam)
        for j in range(5,h-5,4):
            for i in (3,w-4):
                rect(i,j,1,3,seam)
    tiles[key]=[ox/32,oy/32,(ox+w)/32,(oy+h)/32]
    return rect


def skin(face, key):
    for f in face.split():
        boxes[-1]["faces"][f]["uv"]=tiles[key]


def panel(coords,key,color,face="south"):
    box(*coords,color)
    skin(face,key)


def rivets(xs,y,z,size=.27):
    for x in xs:
        box(x,y,z,x+size,y+size,z+.08,2)
        box(x+.04,y+size*.48,z+.08,x+size-.04,y+size*.68,z+.10,0)


tile("flap",60,31,"19778c",trim="81c3c9")
tile("blue",54,36,"17536a",trim="5198a2")
tile("bellows",26,54,"143e52",trim="407582")
tile("inner",48,25,"244555",trim="709c9e")
tile("patch",32,26,"123243",trim="60828a")
tile("strap",42,10,"29303a","web","62666b")
tile("red",60,38,"c43835",trim="f6885e")
tile("redtop",60,36,"b5292d",trim="eb6b55")
tile("side",44,36,"ab272a",trim="e96245")
tile("base",58,24,"292a32","web")
tile("band",60,9,"ffd353","plastic")
tile("shell",60,26,"526442","plastic")
tile("metal",42,30,"3e5036","plastic")
tile("lid",60,32,"63734e","plastic")
tile("sleeve",34,32,"eee7d3",trim="b4afa4")
tile("lining",52,31,"303846","web","616d79")
tile("pad",54,26,"eeeade",trim="c5c3b5")
r=tile("tag",40,13,"e8e5ce","plastic")
for i in range(3,27):
    if i%7 in (0,1,3,5): r(i,3,1,7,"243039")
r(29,3,8,2,"223842")
r(29,7,6,2,"476977")
r=tile("directions",47,30,"ede8d6","plastic")
r(2,2,43,5,"203943")
r(4,4,17,1,"f2f0d7")
for i in range(3):
    r(4,10+i*6,4,4,"bc3827")
    r(10,10+i*6,31-4*i,1,"435769")
    r(10,12+i*6,23-2*i,1,"939997")
r=tile("tape",48,10,"eea738","plastic")
for i in range(4,45,8):
    for j in range(2,8):
        r(i+(j//2),j,3,1,"282d35")
for key,color in (("packet","288c93"),("compress","446f9e"),("pack","dc692c")):
    r=tile(key,28,34,"eeeada","plastic")
    r(2,4,24,6,color)
    r(3,23,22,4,color)
    for j in (13,16,19):r(4,j,19-j//4,1,"546977")
    for i in range(3,25,2):r(i,29,1,2,"b3ac9e")
kit.save(root/"textures/item/medical_kits.png")


# Fold-over canvas pouch, with a pleated gusset and rear belt loops.
part("pocket")
panel((3.64,2.55,5.84,12.36,12.27,8.08),"blue",5,"north")
for x in (4.51,10.21):
    box(x,3.43,5.37,x+1.28,11.66,5.84,0)
    box(x-.11,4.28,5.27,x+1.39,4.81,5.74,2)
for x in (3.17,12.11):
    panel((x,3.17,6.22,x+.72,11.86,10.15),"bellows",5,"east west")
    box(x-.08,3.56,7.21,x+.8,11.39,7.61,0)
    box(x-.06,3.61,9.19,x+.78,10.74,9.44,6)
panel((3.53,2.83,8.08,12.47,8.95,10.48),"blue",5)
box(3.94,2.36,6.29,12.06,2.85,10.22,0)
panel((3.85,3.11,10.48,12.15,6.08,10.84),"blue",6)
box(3.99,5.44,10.84,12.01,5.81,10.97,0)
panel((4.21,3.66,10.84,11.79,4.96,11.04),"strap",0)
for x in (4.28,6.53,8.79,11.04):
    box(x,3.53,11.04,x+.62,5.1,11.17,5)
box(10.91,4.94,11.19,11.23,5.71,11.28,15)
box(10.72,5.55,10.97,11.42,5.87,11.21,2)
# Spare packets sit in the pocket even when the main pad is out.
for x,c in ((3.97,4),(11.09,23)):
    box(x,8.93,8.16,x+.91,11.39,9.94,c)
    box(x-.02,10.61,9.94,x+.93,11.05,10.02,21)
part("flap")
panel((3.42,12.29,5.89,12.58,13.09,10.98),"blue",5,"up")
panel((3.78,13.09,6.22,12.22,13.31,10.39),"flap",6,"up")
panel((3.32,8.16,10.55,12.68,12.63,11.11),"flap",6)
skin("north","inner")
box(3.71,7.81,10.64,12.29,8.16,11.05,5)
box(4.18,7.56,10.72,11.82,7.81,11.02,0)
panel((5.69,8.64,11.11,10.31,12.22,11.27),"patch",0)
cross(8,10.43,11.27,1.44)
for x in (3.94,10.8):
    box(x,9.57,11.11,x+1.26,10.28,11.16,15)
part("snap")
box(7.14,6.09,10.61,8.86,8.39,11.35,0)
box(6.89,6.48,11.35,9.11,7.84,11.61,2)
box(7.07,6.57,11.61,8.93,7.68,11.73,0)
box(7.48,6.64,11.73,8.52,7.52,11.81,3)
box(7.64,6.85,11.81,8.36,7.06,11.86,2)
part("pad")
panel((5.1,9,8.15,10.9,11.97,10.19),"pad",4)
box(5.04,9.18,8.11,10.96,9.76,10.25,21)
cross(8,10.84,10.19,.82,13)
export("first_aid_pouch",.39,1.04)

# Impact-resistant shell with raised ribs and metal latch pivots.
part("case")
box(1.31,3.26,4.55,14.69,6.91,11.45,8)
panel((1.17,3.61,10.94,14.83,8.54,11.91),"shell",9)
box(1.22,6.91,4.15,14.78,8.79,5.04,9)
for x in (1.04,14.09):
    panel((x,3.62,4.28,x+.87,8.55,10.94),"metal",9,"east west")
for x in (1.02,13.32):
    box(x,3.04,4.21,x+1.66,4.06,12.01,0)
    box(x+.17,2.87,4.62,x+1.49,3.04,11.48,1)
for x in (1.34,4.73,10.72,14.11):
    box(x,3.97,11.91,x+.55,8.48,12.18,8)
    box(x+.12,4.34,12.18,x+.43,8.41,12.23,10)
for z in (4.56,6.22,9.24,10.73):
    for x in (.87,14.89):
        box(x,3.96,z,x+.24,8.49,z+.52,8)
for x in (2.58,11.62):
    box(x,6.85,11.91,x+1.8,7.8,12.15,1)
    panel((x,4.44,11.91,x+1.8,5.12,12.02),"tape",15)
box(1,8.52,11.66,15,8.91,12.01,0)
for x in (1,14.14):
    box(x,8.52,4.13,x+.86,8.91,11.66,0)
box(1.86,8.52,4.13,14.14,8.91,4.91,0)
panel((5.61,4.16,11.91,10.39,8.25,12.04),"sleeve",4)
cross(8,6.21,12.04,1.57,13)
for y in (4.47,7.67): rivets((5.95,9.81),y,12.04,.23)
panel((15.01,5.36,7.02,15.05,6.49,9.07),"tag",4,"east")
box(14.91,5.54,7.11,15.01,6.31,9,8)
# Individual ampoules in fitted cradles.
box(7.53,6.91,5.09,7.88,8.55,10.93,0)
for i,c in enumerate((3,21,4,15)):
    x=2.31+i*1.31
    box(x,6.91,5.55,x+1.08,8.39,9.45,c)
    box(x+.13,7.13,9.45,x+.95,8.19,10.01,3)
    box(x+.03,7.08,10.01,x+1.05,8.27,10.49,0)
    box(x-.02,8.39,6.3,x+1.1,8.47,7.52,4)
    box(x,8.47,6.53,x+1.08,8.51,6.78,1)
part("lid")
panel((1,8.94,4,15,10.91,12),"shell",9)
panel((1.45,10.91,4.47,14.55,11.27,11.53),"lid",9,"up")
for x in (1.48,3.24,11.99,13.75):
    box(x,11.27,4.82,x+.77,11.59,11.18,10)
    box(x+.14,11.59,5.04,x+.63,11.64,10.96,9)
for x in (1.06,13.45):
    box(x,8.98,4.08,x+1.49,11.16,5.54,0)
    box(x,8.98,10.54,x+1.49,11.16,12.09,0)
panel((6.17,9.31,12,9.83,10.43,12.09),"tag",4)
box(1.72,8.81,5.19,14.28,8.94,10.85,8)
panel((2.28,8.72,5.44,9.24,8.81,10.58),"directions",4,"down")
for x in (9.57,11.74):
    box(x,8.73,5.63,x+1.77,8.81,10.38,0)
    panel((x+.14,8.65,5.9,x+1.63,8.73,10.11),"packet",4,"down")
box(9.44,8.6,8.3,13.72,8.65,9.06,8)
for x in (4.72,10.12):
    box(x,11.27,7.13,x+1.16,11.84,8.87,8)
    box(x+.12,11.84,7.37,x+1.04,13.03,8.63,2)
    rivets((x+.36,),12.04,8.63,.42)
box(4.84,13.03,7.34,11.16,13.71,8.66,0)
for j in range(7):
    x=6.06+j*.58
    box(x,12.94,7.27,x+.37,13.76,8.73,1)
for x,name in ((2.68,"left"),(11.72,"right")):
    part(name)
    box(x,7.06,12.16,x+1.6,10.27,12.44,0)
    box(x+.18,7.71,12.44,x+1.42,9.62,12.67,2)
    box(x+.26,8.13,12.67,x+1.34,9.32,12.75,3)
    box(x+.36,8.22,12.75,x+1.24,8.69,12.82,1)
    box(x-.1,7.12,12.44,x+1.7,7.53,12.71,2)
    rivets((x+.12,x+1.21),9.83,12.44)
part("gauze")
for x,X,c,extra in ((8,9.9,4,0),(9.9,11.41,21,.05),(11.41,13.4,4,0)):
    box(x,7.02-extra,6.51,X,8.52+extra,9.68,c)
    for z in (6.03,9.68):
        box(x,7.32-extra,z,X,8.23+extra,z+.48,c)
for x in (8.12,8.39,12.92,13.19):
    box(x,8.52,6.69,x+.08,8.55,9.5,3)
export("field_medkit",.36,.92,0)

# Rescue duffel. The two side pockets sit below the zipper track.
part("bag")
panel((1.96,3.04,4.03,14.04,7.79,11.97),"redtop",12,"north")
box(2.08,7.79,4,13.92,10.03,4.61,13)
box(2.05,7.79,11.3,13.95,10.03,12,13)
for x in (.16,13.96):
    panel((x,3.63,4.62,x+1.88,9.22,11.44),"side",13,"east west")
    box(x+.14,3.33,4.84,x+1.74,3.63,11.18,0)
    panel((x-.07,5.13,4.55,x+1.95,6.12,11.51),"band",15,"east west")
    box(x-.08,7.8,4.51,x+1.96,8.17,11.55,0)
    box(x+.19,9.22,5,x+1.69,9.58,11,12)
    box(x+.27,7.61,11.55,x+1.03,8.26,11.75,2)
    box(x+.48,6.74,11.75,x+.82,8.08,11.93,0)
    box(x+.54,6.85,11.93,x+.76,7.27,11.99,15)
box(2.07,2.64,4.16,13.93,3.38,11.84,0)
for x in (3.02,10.87):
    box(x,2.47,4.27,x+2.11,2.64,11.6,1)
panel((3.22,3.85,11.97,12.78,8.73,13.42),"red",13)
box(3.49,3.6,12,12.51,3.85,13.2,12)
box(3.52,8.73,12,12.48,9.13,13.13,12)
box(3.51,8.03,13.43,12.49,8.29,13.53,0)
panel((3.28,4.22,13.42,12.72,5.14,13.57),"band",15)
panel((5.87,5.21,13.42,10.13,8.57,13.67),"redtop",12)
cross(8,6.89,13.67,1.44)
for x in (4.01,10.82):
    panel((x,3.89,13.57,x+1.17,8.94,13.93),"base",0)
    box(x,3.54,11.96,x+1.17,3.89,13.93,0)
    box(x,8.94,11.88,x+1.17,9.22,13.93,0)
    box(x,3.35,3.81,x+1.17,9.98,4.03,0)
    box(x-.15,5.79,13.93,x+1.32,7.34,14.16,1)
    box(x+.06,6.06,14.16,x+1.11,7.06,14.23,0)
    box(x+.15,6.35,14.23,x+1.02,6.72,14.28,2)
    box(x+.07,7.69,13.93,x+1.1,8.08,14.01,15)
for i in range(5):
    panel((2.5+i*2.25,7.79,5,4.46+i*2.25,8.32,11),("packet","pack","compress")[i%3],4,"up")
part("lid")
box(1.97,10.03,3.95,14.03,10.39,12.05,0)
box(2.14,10.39,4.07,13.86,11.42,11.93,13)
panel((2.55,11.42,4.49,13.45,11.89,11.51),"redtop",12,"up")
for x in (4.11,10.71):
    box(x,11.89,4.39,x+1.18,12.18,11.61,0)
    box(x,12.18,7.3,x+1.18,13.51,8.7,1)
    box(x-.12,12.35,7.16,x+1.3,12.79,8.84,2)
    box(x+.1,10.42,11.93,x+1.08,11.42,12.04,0)
box(4.11,13.51,7.29,11.89,14.09,8.71,1)
panel((5.36,13.35,7.13,10.64,14.2,8.87),"strap",0)
panel((6.45,10.51,11.93,9.55,11.31,12.02),"tag",4)
for i in range(19):
    x=2.28+i*.61
    box(x,10.12,12.05,x+.34,10.32,12.15,2)
panel((2.23,9.99,4.69,13.77,10.03,11.24),"lining",1,"down")
for i,key in enumerate(("packet","compress","pack")):
    x=2.64+3.68*i
    panel((x,9.94,5.12,x+3.29,9.99,11.04),key,4,"down")
panel((2.38,9.935,7.52,13.61,9.94,8.63),"strap",1,"down")
part("zip")
box(2.2,9.77,12.17,3.12,10.71,12.46,3)
box(2.42,8.51,12.46,2.9,10.25,12.59,15)
box(2.3,8.39,12.59,3.02,9.19,12.77,0)
part("tray")
panel((2.15,8.45,4.81,13.85,8.8,11.16),"lining",1,"up")
for x in (2.16,7.41,13.37):
    box(x,8.8,4.87,x+.47,9.85,11.11,2)
for i,c in enumerate((7,4,15)):
    x=3+i*1.44
    box(x,8.8,5.51,x+1.21,9.65,9.73,c)
    box(x+.15,8.94,9.73,x+1.06,9.59,10.37,0)
    box(x,9.65,7.32,x+1.21,9.71,8.64,4 if i!=1 else 21)
part("dressing")
panel((8.06,8.8,5.28,13.04,9.82,10.77),"sleeve",4,"up")
box(8,8.82,7.52,13.1,9.9,8.69,22)
box(9.48,9.9,7.66,11.68,9.925,8.55,4)
export("trauma_kit",.33,.84)

for name,tint in (("adrenaline","ffb52e"),("steroid","aa83ff"),("morphine","44dace")):
    save("items/"+name,dict(model=item(name)))
    save("models/item/"+name,dict(parent="ballistic:item/transfusion_kit",textures=dict(layer="ballistic:item/"+name)))
    icon=Image.new("RGBA",(18,18))
    d=ImageDraw.Draw(icon)
    if name == "morphine":
        d.rectangle((6,1,11,16),fill="#"+tint)
        d.rectangle((1,6,16,11),fill="#"+tint)
        d.rectangle((8,4,9,13),fill="white")
        d.rectangle((4,8,13,9),fill="white")
    for x in (() if name == "morphine" else (1,8)):
        for k in range(4):
            y=2+k*4
            d.polygon([(x,y),(x+3,y),(x+7,y+3),(x+3,y+6),(x,y+6),(x+4,y+3)], fill="#"+tint if k<3 else "#37445b")
    icon.save(root/f"textures/mob_effect/{name}.png")
