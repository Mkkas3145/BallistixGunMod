"""Printed ammunition sleeves, sliding kraft trays and exposed rounds.
Run python blockbench/gen_ammo_boxes.py with NumPy and Pillow.
"""
import json
import math
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

import gui_fit

ROOT = Path(__file__).resolve().parents[1]/"src/main/resources/assets/ballistic"
# Keep the established inventory colors, with a darker ink on the folded sides.
VARIANTS = [
    ("9mm","9mm","PISTOL","209ad9","pistol"),
    ("45",".45 ACP","PISTOL","8052c7","pistol"),
    ("556","5.56mm","RIFLE","529b42","rifle"),
    ("762","7.62mm","RIFLE","d57a20","rifle"),
    ("12g","12 GA","SHOTGUN","c63b38","shell"),
    ("50",".50","HEAVY RIFLE","e0b726","rifle"),
]
PARENTS = {"rifle":"ammo_box", "pistol":"ammo_box_pistol", "shell":"ammo_box_shell"}
TOP = (2,2,178,130)
FRONT = (2,134,178,182)
END = (2,186,130,234)
TRAY = (184,2,252,34)
LIP = (184,38,252,62)
FOLD = (184,66,252,90)
PAPER = (2,238,178,254)
INK = "#211f1b"
CREAM = "#ffefc5"


def chip(i):
    x,y = 184+8*(i%8), 96+8*(i//8)
    return x+1,y+1,x+7,y+7


def cap(kind):
    x,y = 182+24*(kind%3),174+24*(kind//3)
    return x,y,x+22,y+22


def make_atlas(key,label,category,hexcode,kind):
    rng = np.random.default_rng(679)
    base = np.array(list(bytes.fromhex(hexcode)),dtype=float)
    def tone(k,white=0):
        return tuple(np.clip(base*k+white,0,255).astype(int))
    img=Image.new("RGBA",(256,256),"#876340")
    pen=ImageDraw.Draw(img)
    def rect(box,c):
        x,y,X,Y=box
        pen.rectangle((x,y,X-1,Y-1),fill=c)
    def stamp(x,y,text,size,c,face="arialbd.ttf",anchor="lt"):
        font=ImageFont.truetype(face,size)
        pen.text((x,y),text,c,font=font,anchor=anchor)
    def target(x,y,r):
        for scale,c in [(1,INK),(.94,"#b6ae91"),(.76,INK),(.7,"#ddd1ac"),(.51,INK),(.45,"#e0d6b9")]:
            t=round(r*scale)
            pen.ellipse((x-t,y-t,x+t,y+t),fill=c)
        pen.line((x-r-5,y,x+r+5,y),INK,1)
        pen.line((x,y-r-5,x,y+r+5),INK,1)
        t=round(.34*r)
        pen.ellipse((x-t,y-t,x+t,y+t),fill="#be2818",outline=INK)
        pen.ellipse((x-2,y-2,x+2,y+2),fill=CREAM)
    # Full-bleed color field and aged paper registration border.
    rect(TOP,"#c79e70")
    rect((4,4,176,128),INK)
    rect((6,6,106,126),tone(.79,37))
    rect((108,6,174,126),"#898976")
    rect((8,8,104,22),INK)
    stamp(13,10,"B A L L I S T I C",12,CREAM,"arialbd.ttf")
    stamp(10,26,label,30 if len(label)<5 else 23 if key=="45" else 25,INK,"arialbd.ttf")
    stamp(11,54,"AMMUNITION",16,INK,"ARIALNB.TTF")
    rect((10,70,102,72),INK)
    stamp(11,75,category+"   /   SERIES "+key.upper(),8,INK,"ARIALNB.TTF")
    pen.rectangle((112,11,169,37),outline="#582d22",width=1)
    stamp(141,16,"CAUTION",10,"#592115","arialbd.ttf","mt")
    stamp(141,28,"KEEP DRY",7,"#582d22","arialbd.ttf","mt")
    target(141,82,28)
    stamp(141,118,"B  /  "+key.upper(),8,INK,"consolab.ttf","mm")
    # Illustrated cartridge row on the lid.
    for x in range(19,101,18):
        y=122
        if kind=="shell":
            pen.rectangle((x-6,87,x+6,y),"#792d22",INK)
            rect((x-3,88,x,115),"#c55b39")
        else:
            neck=98 if kind=="rifle" else 102
            pen.polygon([(x-4,neck),(x-3,neck-7),(x,neck-14),(x+3,neck-7),(x+4,neck)],"#954b2b",INK)
            pen.line((x-1,neck-9,x-2,neck-2),"#ffc998",2)
            pen.polygon([(x-5,y),(x-5,neck+6),(x-3,neck+3),(x-3,neck),(x+3,neck),
                         (x+3,neck+3),(x+5,neck+6),(x+5,y)],"#af8044",INK)
            rect((x-3,neck+6,x-1,119),"#fff5b8")
            rect((x+2,neck+6,x+4,119),"#76502c")
        pen.rectangle((x-6,116 if kind=="shell" else 119,x+6,y),"#e3b969",INK)
    rect(FRONT,"#c7a275")
    rect((3,135,177,141),tone(.93))
    rect((3,141,177,142),INK)
    target(23,161,15)
    stamp(46,145,label,16,INK)
    stamp(46,164,"BALLISTIC  /  "+category,8,INK,"ARIALNB.TTF")
    stamp(46,174,"LOT  08-"+key.upper()+"-26",6,INK,"consolab.ttf")
    rect((126,147,173,176),"#eee6cc")
    for i in range(129,171,2):
        rect((i,149,i+int(rng.integers(1,3)),170),INK)
    stamp(129,171,"8  06517  03",5,INK,"consolab.ttf")
    rect(END,"#bea17c")
    rect((4,188,128,232),tone(.77))
    rect((6,190,126,230),tone(.92,18))
    stamp(66,194,label,24,INK,"arialbd.ttf","mt")
    stamp(66,219,"B A L L I S T I C",9,INK,"arialbd.ttf","mt")
    for box in (FOLD,TRAY,LIP,PAPER):
        l,t,r,b=box
        rect(box,"#ac835b")
        rect((l,t,r,t+2),"#ecd3a3")
        rect((l,b-3,r,b),"#765133")
        pen.line((l+1,t+3,l+10,b-4),"#805634")
        pen.line((r-2,t+3,r-10,b-4),"#805634")
    rect((186,6,250,30),"#86633f")
    stamp(218,18,key.upper(),14,"#dcc299","consolab.ttf","mm")
    # Flyspecks, paper fibers and scuffed print.
    pixels=np.array(img,dtype=float)
    pixels[:,:,:3]+=rng.normal(0,5,(256,256,1))
    for a,b,c,d in (TOP,FRONT,END):
        for _ in range(45):
            x,y=rng.integers(a,c),rng.integers(b,d)
            if rng.random()<.5: y=rng.choice([b+1,d-2])
            pixels[y,x:x+3,:3]+=rng.uniform(15,48)
    img=Image.fromarray(pixels.clip(0,255).astype("uint8"))
    pen=ImageDraw.Draw(img)
    for i,c in enumerate(["#d1ad7a","#563922","#734f32","#342920","#191814","#f0d2a4","#94683b"]):
        rect(chip(i),c)
    # Octagonal face highlights share the same bands across both visible rounds.
    metal=["af8240","ba602b","a09269","a2231b","492f20"]
    if key=="762":metal[0]="737643"
    for j,metal_hex in enumerate(metal):
        color=np.array(list(bytes.fromhex(metal_hex)))
        for i,k in enumerate([1.25,1.06,.76,.59,.55,.77,1.04,1.60]):
            l,t,r,b=chip(8+8*j+i)
            # Fine lengthwise glints and a dark rolled edge on the exposed cases.
            strength=.35 if j in (3,4) else 1
            for a,m in enumerate((-.16,-.07,.04,.16,.09,-.05)):
                c=tuple(np.clip(color*(k+strength*m),1,255).astype(int))
                rect((l+a,t,l+a+1,b) if i%4<2 else (l,t+a,r,t+a+1),c)
        x,y,X,Y=cap(j)
        pen.rectangle((x,y,X-1,Y-1),fill=(0,0,0,0))
        xy=[(x+6,y),(X-7,y),(X-1,y+6),(X-1,Y-7),(X-7,Y-1),(x+6,Y-1),(x,Y-7),(x,y+6)]
        pen.polygon(xy,"#"+metal_hex,outline="#5d4023")
        if j==2:
            pen.ellipse((x+5,y+5,x+16,y+16),fill="#c6ac76",outline="#483122",width=2)
        if j==3:
            for k in range(8):
                a=k*math.pi/4
                pen.line((x+11,y+11,x+11+9*math.cos(a),y+11+9*math.sin(a)),"#611914")
    img.save(ROOT/f"textures/item/ammo_{key}.png")


def model(kind):
    elements=[]
    def box(name,low,high,material=None,faces=None,angle=0,pivot=None):
        def uv(coords):
            return dict(texture="#box",uv=[a/16 for a in coords])
        mapping = {d:uv(chip(material)) for d in ("west","east","north","south","up","down")} if material is not None else {}
        mapping.update({d:uv(coords) for d,coords in (faces or {}).items()})
        obj={"name":name,"from":[round(v,5) for v in low],"to":[round(v,5) for v in high],"faces":mapping}
        if angle:
            obj["rotation"]=dict(angle=angle,axis="z",origin=pivot)
        elements.append(obj)

    # The sleeve and the drawer are hollow at the opening. Leave the dark reveal
    # between them visible from the end and the top.
    box("sleeve top",[.45,9.47,4],[11.35,9.63,12],0,dict(up=TOP,east=PAPER))
    box("sleeve bottom",[.45,6.37,4],[11.35,6.53,12],2,dict(down=PAPER,east=PAPER))
    box("front label",[.45,6.53,11.83],[11.35,9.47,12],1,dict(south=FRONT,east=PAPER))
    box("rear label",[.45,6.53,4],[11.35,9.47,4.17],1,dict(north=FRONT,east=PAPER))
    box("closed end",[.45,6.53,4.17],[.62,9.47,11.83],2,dict(west=END))
    box("shadow",[10.85,6.53,4.17],[11.03,9.47,11.83],4)
    box("insert base",[11.02,6.58,4.22],[15.55,6.81,11.78],2,dict(up=PAPER))
    box("tray front",[11.02,6.81,11.58],[15.55,9.33,11.78],2,dict(south=FOLD,up=chip(5)))
    box("tray rear",[11.02,6.81,4.22],[15.55,9.33,4.42],2,dict(north=FOLD,up=chip(5)))
    box("folded end",[15.33,6.81,4.42],[15.55,9.33,11.58],2,dict(east=TRAY,up=chip(5)))
    box("liner",[11.04,6.81,4.43],[15.33,7.58,11.57],3,dict(up=chip(4)))
    box("separator",[13.17,7.58,4.43],[13.31,8.05,11.57],2,dict(up=chip(0)))

    def round_in_tray(x,z,length,sign):
        y=8.34
        # Fraction along the visible model, radius and material swatch.
        profiles={
            "rifle":[(.032,.875,2),(.064,.72,4),(.69,.83,0),(.73,.71,0),
                     (.81,.55,0),(.91,.48,1),(.96,.34,1),(1,.18,1)],
            "pistol":[(.065,.85,2),(.11,.70,4),(.69,.82,0),(.87,.744,1),
                      (.95,.62,1),(1,.4,1)],
            "shell":[(.05,.94,2),(.24,.88,0),(.27,.85,4),(.97,.87,3),(1,.83,3)]
        }
        start=0
        profile=profiles[kind]
        for j,(finish,r,mat) in enumerate(profile):
            a,b=sorted([z+sign*length*start,z+sign*length*finish])
            w=math.tan(math.pi/8)*r
            for k in range(2):
                tiles=[chip(8+mat*8+(i+k)%8) for i in (0,2,4,6)]
                box("round",[x-w,y-r,a],[x+w,y+r,b],faces=dict(up=tiles[0],down=tiles[2]),
                    angle=k*45,pivot=[x,y,8])
                box("round",[x-r,y-w,a],[x+r,y+w,b],faces=dict(west=tiles[1],east=tiles[3]),
                    angle=k*45,pivot=[x,y,8])
            caps={}
            if j==0 or profile[j-1][1]<r:
                caps["south" if sign<0 else "north"]=cap(mat)
            if j==len(profile)-1 or profile[j+1][1]<r:
                caps["north" if sign<0 else "south"]=cap(mat)
            if caps:
                h=r+w*.405
                box("rim",[x-h,y-h,a],[x+h,y+h,b],faces=caps)
            start=finish

    for x,sign in [(12.23,-1),(14.30,1)]:
        if kind=="pistol":
            for center in (6.25,9.75):
                round_in_tray(x,center-sign*1.62,3.24,sign)
        else:
            length=6.85 if kind=="rifle" else 6.18
            round_in_tray(x,8-sign*length/2,length,sign)
    def transform(rot,pos,k):
        return dict(rotation=rot,translation=pos,scale=[k]*3)
    display={"gui":gui_fit.fit(gui_fit.corners(elements),[48,-31,0]),
             "ground":transform([0,0,0],[0,1.6,0],.61),
             "fixed":transform([-90,180,0],[0,0,0],.98),
             "head":transform([0,180,0],[0,7,0],.8)}
    for hand in ("righthand","lefthand"):
        display["firstperson_"+hand]=transform([21,-28,0],[.65,.85,0],.56)
        display["thirdperson_"+hand]=transform([0,90,0],[0,-1.9,0],.5)
    return dict(gui_light="side",textures={"particle":"#box"},display=display,elements=elements)


def generate():
    models=ROOT/"models/item"
    for kind,name in PARENTS.items():
        text=json.dumps(model(kind),separators=(",",":")).replace('},{"name"', '},\n{"name"')
        (models/(name+".json")).write_text(text+"\n",encoding="utf8",newline="\n")
    for key,label,category,color,kind in VARIANTS:
        make_atlas(key,label,category,color,kind)
        item={"parent":"ballistic:item/"+PARENTS[kind],"textures":{"box":"ballistic:item/ammo_"+key}}
        (models/f"ammo_{key}.json").write_text(json.dumps(item,indent="\t")+"\n",encoding="utf8",newline="\n")


if __name__=="__main__":
    generate()
