"""Three Blocks tile sets. Run python blockbench/gen_tiles.py with NumPy and Pillow."""
import json
from pathlib import Path

import numpy as np
from PIL import Image

from gen_timber import noise, write

RES = Path(__file__).resolve().parents[1] / "src/main/resources"
ASSET = RES / "assets/ballistic"
DATA = RES / "data/ballistic"
# Registry stem, Korean, English, layout, stonecutter input, body color, grout.
TILES = [
    ("white_porcelain", "백색 포세린", "White Porcelain", "square", "quartz_block", "e8e5de", "ada99f"),
    ("charcoal_porcelain", "차콜 포세린", "Charcoal Porcelain", "square", "gray_terracotta", "45494b", "242729"),
    ("white_marble", "백색 대리석", "White Marble", "large", "calcite", "eeeae1", "a7a298"),
    ("black_marble", "흑색 대리석", "Black Marble", "large", "polished_blackstone", "23242a", "58504a"),
    ("travertine", "트래버틴", "Travertine", "wide", "smooth_sandstone", "cfb695", "94816e"),
    ("slate", "점판암", "Slate", "wide", "polished_deepslate", "505962", "272d32"),
    ("terracotta", "테라코타", "Terracotta", "square", "terracotta", "bb6141", "e1c7a1"),
    ("terrazzo", "테라조", "Terrazzo", "large", "polished_diorite", "cec4af", "928778"),
    ("white_subway", "백색 서브웨이", "White Subway", "strip", "white_terracotta", "e6ebea", "808484"),
    ("jade_weave", "비취색 바구니무늬", "Jade Basketweave", "weave", "green_terracotta", "337668", "acc5ac"),
    ("pool_mosaic", "수영장 모자이크", "Pool Mosaic", "mosaic", "light_blue_terracotta", "2387af", "d1e7e6"),
    ("azulejo", "아줄레주", "Azulejo", "square", "blue_terracotta", "f1e8cc", "b5ab91"),
]


def rgb(s):
    return np.array(list(bytes.fromhex(s)), dtype=float)


def panels(layout):
    if layout == "weave":
        for y in (0, 16):
            for x in (0, 16):
                for i in (0, 8):
                    yield (x+i, y, 8, 16) if x == y else (x, y+i, 16, 8)
    else:
        w,h = {"large": (32,32), "square": (16,16), "wide": (32,16),
               "strip": (32,8), "mosaic": (8,8)}[layout]
        for y in range(0,32,h):
            for x in range(0,32,w):
                yield x,y,w,h


def texture(key, layout, base, index):
    rng = np.random.default_rng(5307+index)
    y,x = np.mgrid[:128,:128]+.5
    n = lambda h,w: noise(rng,x,y,h,w)
    grain = rng.standard_normal(x.shape)
    body = np.broadcast_to(rgb(base), (*x.shape,3)).copy()
    shade = n(8,8)*5 + n(27,27)*3 + grain*2
    if "marble" in key:
        # Periodic fault lines, narrow mineral branches and soft cloudy deposits.
        warp = 6*n(5,5)+2.5*n(13,13)+.85*n(39,39)
        d = np.abs(np.sin((3*x-2*y+warp*3)*np.pi/128))
        branch = np.abs(np.sin((x+4*y+warp*2)*np.pi/128))
        vein = .73*np.exp(-d*21)+.29*np.exp(-d*4)+.52*np.exp(-branch*26)*(n(7,7)>.05)
        body += vein[...,None] * ([-115,-108,-95] if key=="white_marble" else [188,145,83])
        shade += 10*n(10,10)+6*n(30,30)
    elif key == "travertine":
        flow = y + 3*n(6,3)+1.2*n(13,7)
        shade += 17*noise(rng,x,flow,38,6)+9*n(76,18)-44*(n(90,55)>.63)
    elif key == "slate":
        shade += 15*n(19,9)+12*np.round(n(38,13))+7*np.sign(n(8,7))+grain*3
    elif key == "terracotta":
        shade += 15*n(16,14)+8*n(44,44)+grain*4-32*(grain<-2.1)
    elif key == "terrazzo":
        colors = [rgb(s) for s in ("303c45","faf1da","9d6249","667e76","f6e7c6","8b847b")]
        for _ in range(1090):
            cy,cx = rng.integers(0,128,2)
            r = rng.uniform(.65,2.35)
            a = rng.uniform(0,2*np.pi)
            dy,dx = np.mgrid[-3:4,-3:4]
            u,v = (dx*np.cos(a)+dy*np.sin(a)),(dy*np.cos(a)-dx*np.sin(a))
            chip = (np.abs(u)+.52*np.abs(v)<r)&(np.abs(v-.2*u)<.68*r)&(v+u<.93*r)
            body[(cy+dy[chip])%128,(cx+dx[chip])%128] = colors[rng.integers(len(colors))]
    elif key == "azulejo":
        # Mirrored cobalt petals, a brass centre and quarter rosettes at the corners.
        a,b = np.abs(x%16-8),np.abs(y%16-8)
        u,v = np.maximum(a,b),np.minimum(a,b)
        petals = ((u-4)**2/12 + v**2/5 < 1)
        body[petals] = rgb("1e4376")
        body[petals & (v<1) & (u<6)] = rgb("488dad")
        body[(u-v<1)&(u>2)] = rgb("306ba0")
        corners = np.hypot(8-a,8-b)
        body[corners<4] = rgb("1c436f")
        body[corners<2.3] = rgb("60a0bb")
        body[np.hypot(a,b)<2.2] = rgb("cc872b")
        shade += grain*2
    for oy in range(0,128,32):
        for ox in range(0,128,32):
            for i,j,w,h in panels(layout):
                sl = np.s_[oy+j:oy+j+h, ox+i:ox+i+w]
                u,v = x[sl]-ox-i, y[sl]-oy-j
                delta = 5
                if key in ("jade_weave","pool_mosaic"):
                    delta = 31
                    body[sl] += rng.uniform(-1,1)*np.array([8,14,27])
                elif key in ("slate","terracotta"):
                    delta = 13
                shade[sl] += rng.uniform(-delta,delta)
                polished = layout in ("strip","weave","mosaic")
                if polished:
                    shade[sl] += 12*np.cos(np.pi*v/h) + 6*np.cos(np.pi*u/w)
                # Directional edge highlights remain legible as the grout recedes.
                shade[sl] += (27 if polished else 12)*((u==.5)|(v==.5))
                shade[sl] -= (19 if polished else 10)*((u==w-.5)|(v==h-.5))
    return np.clip(body+shade[...,None], 6, 252).astype("uint8")


# Local face coordinates go right, down, into the block. Group each panel's
# returns with its front, so a hidden block face costs no terrain quads.
BASIS = {"south":(1,-2,-3), "north":(-1,-2,3), "west":(3,-2,1),
         "east":(-3,-2,-1), "up":(1,3,-2), "down":(1,-3,2)}
NORMAL = {1:"east",-1:"west",2:"up",-2:"down",3:"south",-3:"north"}


def elements(layout):
    depth = .25   # texels at 32 px per block
    yield {"from":[depth/2]*3,"to":[16-depth/2]*3,
           "faces":{d:dict(uv=[0,0,16,16],texture="#grout",cullface=d) for d in BASIS}}
    for face,(right,down,inside) in BASIS.items():
        def point(u,v,d):
            p = [0]*3
            for axis,value in zip((right,down,inside),(u,v,d)):
                p[abs(axis)-1] = (value if axis>0 else 32-value)/2
            return p
        for x,y,w,h in panels(layout):
            l,t,r,b = x+.5,y+.5,x+w-.5,y+h-.5
            p,q = point(l,t,0),point(r,b,depth)
            def panel(*uv):
                return dict(uv=[v/8 for v in uv],texture="#tile",cullface=face)
            faces = {face:panel(l,t,r,b),
                     NORMAL[-right]:panel(l,t,l+.5,b), NORMAL[right]:panel(r-.5,t,r,b),
                     NORMAL[-down]:panel(l,t,r,t+.5), NORMAL[down]:panel(l,b-.5,r,b)}
            yield {"from":list(map(min,p,q)),"to":list(map(max,p,q)),"faces":faces}


def generate():
    models = ASSET/"models/block"
    for layout in sorted({t[3] for t in TILES}):
        obj = dict(parent="minecraft:block/block",textures=dict(particle="#tile"),elements=list(elements(layout)))
        s = json.dumps(obj,separators=(",",":")).replace('},{"from"', '},\n{"from"')
        (models/f"tile_{layout}.json").write_text(s+"\n",encoding="utf8",newline="\n")
    labels = {k:{} for k in ("ko_kr","en_us")}
    ids = []
    for index,(key,ko,en,layout,ingredient,base,grout) in enumerate(TILES):
        name = key+"_tiles"
        item = "ballistic:"+name
        ids.append(item)
        labels["ko_kr"]["block.ballistic."+name] = ko+" 타일"
        labels["en_us"]["block.ballistic."+name] = en+" Tiles"
        pixels = texture(key,layout,base,index)
        mortar = rgb(grout)+np.random.default_rng(902+index).normal(0,3,(32,32,1))
        folder = ASSET/"textures/block"
        Image.fromarray(pixels).save(folder/(name+".png"))
        Image.fromarray(mortar.astype("uint8")).save(folder/(name+"_grout.png"))
        model = "ballistic:block/"+name
        write(models/(name+".json"),dict(parent="ballistic:block/tile_"+layout,
              textures=dict(tile=model,grout=model+"_grout")))
        write(ASSET/f"blockstates/{name}.json",dict(variants={"":dict(model=model)}))
        write(ASSET/f"items/{name}.json",dict(model=dict(type="minecraft:model",model=model)))
        write(DATA/f"recipe/{name}.json",dict(type="minecraft:stonecutting",
              ingredient="minecraft:"+ingredient,result=dict(id=item)))
        entry = dict(type="minecraft:item",name=item)
        pool = dict(condition=dict(type="minecraft:survives_explosion"),rolls=1,entries=[entry])
        write(DATA/f"loot_table/blocks/{name}.json",dict(type="minecraft:block",pools=[pool]))
    for loc,changes in labels.items():
        path = ASSET/f"lang/{loc}.json"
        lang = json.loads(path.read_text(encoding="utf8"))
        path.write_text(json.dumps({**lang,**changes},ensure_ascii=False,indent="\t")+"\n",encoding="utf8",newline="\n")
    tag = RES/"data/minecraft/tags/block/mineable/pickaxe.json"
    data = json.loads(tag.read_text(encoding="utf8"))
    data["values"] = list(dict.fromkeys(data["values"]+ids))
    write(tag,data)


if __name__ == "__main__":
    generate()
