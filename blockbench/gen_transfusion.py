"""16-sided graduated syringe. RoundItemMesh closes each horizontal annulus."""
from math import pi, tan
from pathlib import Path
import json
from PIL import Image, ImageDraw

root = Path(__file__).resolve().parents[1] / "src/main/resources/assets/ballistic"
tex = Image.new("RGBA", (128, 128))
draw = ImageDraw.Draw(tex)
palette = ["#20303b","#687e8b","#afc8d1","#edf6fa","#127d87","#53c8c3","#a31732","#e42a40"]
for i, color in enumerate(palette):
    draw.rectangle((0,64+i*8,127,71+i*8),fill=color)
# Clear windows, graduations and narrow glass highlights.
for x in (0,64):
    draw.rectangle((x,0,x+9,63),fill="#b9d6dc")
    draw.rectangle((x+2,0,x+5,63),fill="#f7ffff")
    draw.rectangle((x+50,0,x+52,63),fill="#d5f8fa")
    for j in range(11):
        y = 6+j*5
        draw.rectangle((x+10,y,x+(26 if j%2==0 else 19),y+1),fill="#182937")
    draw.rectangle((x+34,6,x+36,41),fill="#eefcff")
    draw.rectangle((x+34,45,x+36,49),fill="#eefcff")
tex.save(root/"textures/item/transfusion_kit.png")
for name, tones in (("adrenaline", ("#b55a0b","#ffaf21","#ac4b0a","#ffbd35")),
                    ("steroid", ("#513287","#b494ff","#6029b2","#a766f3")),
                    ("morphine", ("#0e6964","#56e3ca","#119b98","#43e7cd"))):
    for i, tone in enumerate(tones):
        draw.rectangle((0,96+i*8,127,103+i*8),fill=tone)
    tex.save(root/f"textures/item/{name}.png")
parts = []


def ring(name, y, top, radius, color, bottom=None, lid=None):
    half = radius*tan(pi/16)
    inner = min(v for v in (radius-.025, bottom, lid) if v is not None)
    for i in range(16):
        u = ((i+3)%16)*8
        shade = color
        if name == "fluid" and i%8 in (2,3,4,5):
            shade = 7
        if name in ("needle","stem") and i%8 in (1,2,3):
            shade = 3
        v = 66+shade*8
        faces = {"south":[u,1,u+8,63] if name=="glass" else [u,v,u+8,v+4]}
        if bottom is not None:
            faces["down"] = [u,v,u+8,v+4]
        if lid is not None:
            faces["up"] = [u,v,u+8,v+4]
        parts.append(dict(name=name, **{"from":[8-half,y,8+inner],"to":[8+half,top,8+radius]},
            rotation=dict(origin=[8,8,8],axis="y",angle=i*22.5),
            faces={k:dict(uv=[round(p/8,5) for p in coords],texture="#layer") for k,coords in faces.items()}))


# TransfusionAnim identifies moving parts by their vertical bounds.
ring("pad",.04,.29,1.27,4,0,0)
ring("pad bevel",.29,.42,1.15,5,lid=.38)
ring("stem",.42,5.77,.38,2)
ring("piston",5.77,6.17,1.015,0,0,0)
ring("flange",5.12,5.32,1.87,2,.4,.4)
ring("lip",5.32,5.42,1.78,3,lid=1.12)
ring("seal",5.42,5.53,1.12,0)
ring("rim",5.53,5.66,1.16,3,.4,.4)
ring("glass",5.66,10.91,1.11,2)
ring("fluid",6.18,10.88,1.015,6,0,0)
ring("collar",10.91,11.19,1.14,2,0,1.06)
ring("lock",11.19,11.43,1.06,4,lid=.84)
ring("neck",11.43,11.66,.84,3,lid=.58)
ring("hub",11.66,12.31,.58,5,lid=.38)
ring("crimp",12.31,12.62,.38,1,lid=.21)
ring("ferrule",12.62,12.89,.21,2,lid=.068)
ring("needle",12.89,15.98,.068,1,lid=0)


def display(rotation, scale, shift=0):
    return dict(rotation=rotation,scale=[scale]*3,translation=[0,shift,0])


views = dict(gui=display([12,-24,-37],1.2),ground=display([0,0,0],.45),fixed=display([0,0,0],.85))
for side in ["left","right"]:
    views["firstperson_"+side+"hand"] = display([-12,-22,-19],.45,4.1)
    views["thirdperson_"+side+"hand"] = dict(rotation=[-90,0,0],scale=[.42]*3,translation=[0,0,-1.2])
model = dict(textures=dict(particle="#layer",layer="ballistic:item/transfusion_kit"),elements=parts,display=views)
(root/"models/item/transfusion_kit.json").write_text(json.dumps(model,separators=(",",":")).replace('},{"name"', '},\n{"name"')+'\n')
