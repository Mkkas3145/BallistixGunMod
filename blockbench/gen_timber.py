"""Real timber assets. Run with Python, NumPy and Pillow. 32 texels per block,
four blocks per grain repeat. The end grain is a separate cross section.
"""
import json
from pathlib import Path
import numpy as np
from PIL import Image

RES = Path(__file__).resolve().parents[1]/"src/main/resources"
ASSET = RES/"assets/ballistic"
TEX = ASSET/"textures/block"
DATA = RES/"data"
# ID, display names, bark, heartwood, sapwood, ring count, contrast, bark furrows
WOODS = [
    ("pine","소나무","Pine","855032","dc9956","ffe1a6",6,1.2,5),
    ("spruce","가문비나무","Spruce","5d4232","dcba85","fff0c4",8,.72,7),
    ("douglas_fir","더글러스퍼","Douglas Fir","614739","c87543","f8bd84",7,1.32,4),
    ("larch","낙엽송","Larch","83543f","cb8243","ffd099",9,1.22,6),
    ("sugi","삼나무","Japanese Cedar","783b2b","ad5240","f6c394",7,1.03,8),
    ("hinoki","편백나무","Hinoki Cypress","927157","e7bd8e","ffead0",9,.54,6),
    ("white_oak","화이트오크","White Oak","776859","b68e61","e2c290",5,1.16,5),
    ("birch","자작나무","Birch","dfdacf","e4bd93","fff4cf",5,.53,2),
    ("maple","단풍나무","Maple","766254","d4a277","ffdfb7",6,.73,4),
    ("beech","너도밤나무","Beech","918983","d59470","f5c9a0",6,.66,2),
    ("ash","물푸레나무","Ash","726859","c49e74","ffebbc",5,1.37,6),
    ("walnut","호두나무","Walnut","56423b","603827","ae7953",5,1.13,5),
]


def write(path,obj):
    path.parent.mkdir(exist_ok=True,parents=True)
    path.write_text(json.dumps(obj,ensure_ascii=False,indent=2)+"\n",encoding="utf8",newline="\n")


def color(s):
    return np.array(list(bytes.fromhex(s)))


def mix(a,b,t):
    return a+(b-a)*np.asarray(t)[...,None]


def save(name,pixels):
    Image.fromarray(np.clip(pixels,8,255).astype('uint8')).save(TEX/(name+".png"))


def noise(rng,x,y,h,w):
    # Smooth periodic grain, with independently controllable longitudinal scale.
    field = rng.uniform(-1,1,(h,w))
    def interp(x,n):
        a = x*n/128
        i = np.floor(a).astype(int)
        t = a-i
        return i%n,(i+1)%n,t*t*(3-2*t)
    a,b,u = interp(x,w)
    c,d,v = interp(y,h)
    return (field[c,a]*(1-u)+field[c,b]*u)*(1-v)+(field[d,a]*(1-u)+field[d,b]*u)*v


def textures(wood,idx):
    name,_,_,outer,heart,sap,rings,contrast,fissures = wood
    bark,core,light = map(color,(outer,heart,sap))
    rng = np.random.default_rng(8182+idx)
    y,x = np.mgrid[:128,:128]+.5
    n = lambda h,w: noise(rng,x,y,h,w)
    # Split bark plates with darker cracks and narrow sunlit edges.
    phase = x + 1.8*n(6,13) + .62*n(17,22)
    r = np.cos(phase*np.pi*2*(fissures*4+1)/128)
    split = np.maximum(0,r)**5
    values = 28*n(7,32)+19*n(18,57)+13*n(48,92)+rng.normal(0,9,x.shape)
    if name=='birch':
        values = 16*n(28,6)+9*n(87,23)+rng.normal(0,5,x.shape)
        values -= 158*(n(98,14)>.47) + 42*(n(53,9)>.52)
    elif name=='beech':
        values = .51*values-21*split+11*n(18,10)
    else:
        values += 17*np.roll(split,1,axis=1)-39*split
        if name in ('pine','larch','spruce'):
            values += 23*np.round(n(18,26))-30*(n(53,17)>.59)
        if name=='ash':
            values -= 29*(np.abs(np.cos(y*np.pi/12.8)-r)<.18)
    save(name+"_bark",bark+values[...,None])
    # Quartersawn and flat-sawn boards with local knots and growth lines bent around them.
    board = ((y+3)//8).astype(int)%16
    base = rng.uniform(.13,.57,16)[board]
    warp = 1.3*n(10,4)+.36*n(31,10)
    knots = np.zeros_like(x)
    for j in range(16):
        if rng.random()>(.77 if idx<6 else .42) and j!=1:
            continue
        cx = 10+(idx*7)%14 if j==1 else rng.integers(0,128)
        cy = 8*j+rng.uniform(-.8,.8)
        dx,dy = (x-cx+64)%128-64,(y-cy+64)%128-64
        rad = np.hypot(dx*.56,dy)
        warp += dy*1.45*np.exp(-rad**2/14)
        knots += np.exp(-rad**2/2.8)*72 + np.exp(-((rad-2.5)**2)/.22)*26
    arch = np.cos(2*np.pi*(x/128*3+n(4,3)*.16))
    flow = y+warp+arch*1.28
    annual = np.cos(flow*(rings+3)*np.pi/16)
    streak = noise(rng,x,flow,75,7)
    jump = 9*n(22,7)+13*streak-19*np.maximum(0,annual)**4+5*annual
    if name in ("ash","white_oak","walnut"):
        jump -= 18*(streak<-.5)
    if name in ("beech","white_oak"):
        jump += 18*(n(122,35)>.54)
    values = contrast*jump-1.22*knots+rng.normal(0,4.4,x.shape)
    row = y.astype(int)%8
    values += np.where(row==4,-64,np.where(row==5,17,np.where(row==3,-9,0)))
    # Stagger end joints across the boards.
    joint = (x.astype(int)+19*board+idx*7)%64
    values += np.where(joint==0,-52,np.where(joint==1,10,0))
    save(name+"_planks",mix(core,light,base)+values[...,None])
    # Cross-cut growth rings, sapwood rim, medullary rays and occasional radial checks.
    y,x = np.mgrid[:32,:32]+.5
    u,v = x-16+rng.uniform(-2,2),y-16+rng.uniform(-2,2)
    angle = np.arctan2(v,u)
    radius = np.hypot(u,v)*(1+.045*np.sin(3*angle+idx)+.033*np.cos(5*angle))+.21*n(27,27)
    edge = np.maximum(abs(x-16),abs(y-16))
    growth = np.cos((radius+.16*np.sin(radius*1.2))*(rings+3)*np.pi/18)
    values = (contrast+.4)*(10*growth-29*np.maximum(0,growth)**2)+rng.normal(0,3.5,x.shape)
    values -= 61*np.exp(-radius**2/2)
    for a in rng.uniform(-np.pi,np.pi,3):
        values -= 52*((np.abs(np.sin(angle-a)*radius)<.37)&(np.cos(angle-a)>0)&(radius>rng.uniform(7,12)))
    cut = mix(core,light,np.clip((radius-8)/5,.12,.92))+values[...,None]
    save(name+"_stripped_end",cut)
    rim = (edge>=14.5+.53*n(53,39))
    cut[rim] = (bark+rng.normal(0,12,(32,32,1)))[rim]
    save(name+"_end",cut)


# Local axes: east, up, south. Emit the exposed rectangles of a solid voxel field.
DIRS = (("west","east"),("down","up"),("north","south"))


def solid(log,idx):
    # Each entry specifies a one-texel cut in the bark or a recessed board seam.
    x,y,z = np.indices((32,)*3)
    mask = np.ones(x.shape,dtype=bool)
    rng = np.random.default_rng(733+idx)
    if log:
        dx,dz = np.minimum(x,31-x),np.minimum(z,31-z)
        mask &= dx+dz >= (2 if idx in (7,9) else 3)
        for i,(depth,across) in enumerate(((x,z),(31-x,z),(z,x),(31-z,x))):
            count = WOODS[idx][-1]
            for k in range(count):
                center = round(4+23*(k+rng.uniform(.15,.85))/count)
                start = rng.integers(1,18)
                width = 1 if count>=6 else 2
                cut = (across>=center)&(across<center+width)
                if idx in (7,9):
                    cut = (abs(across-center)<4)&(y==start+6)
                elif k%2==0:
                    # End profiles must match on both sides of every axial join.
                    # Alternate short checks with checks that cross the joint.
                    segment = (y>=start)&(y<start+13)
                    cut &= segment if k%4==0 else ~segment
                mask &= ~((depth==0)&cut)
    else:
        # The same seam spacing is used by the texture and the physical boards.
        mask &= ~(((31-y)%8==4)&((x==0)|(x==31)|(z==0)|(z==31)))
        mask &= ~((((z%8==4)&(y==31))|(((31-z)%8==4)&(y==0))))
    return mask


def rectangles(grid):
    for j in range(32):
        for i in range(32):
            if not grid[j,i]:
                continue
            I,J = i+1,j+1
            while I<32 and grid[j,I]:
                I+=1
            while J<32 and grid[J,i:I].all():
                J+=1
            grid[j:J,i:I] = False
            yield i,j,I,J


def mesh(log,idx,shape=None):
    volume = solid(log,idx)
    if shape in ("slab","slab_top","stairs","stairs_inner","stairs_outer"):
        x,y,z=np.indices(volume.shape)
        high=x>=16
        if shape=="stairs_inner": high=high|(z>=16)
        if shape=="stairs_outer": high=high&(z>=16)
        if shape=="slab": high=np.zeros_like(high)
        if shape=="slab_top":
            volume &= y>=16
            volume &= ~((y==16)&((31-z)%8==4))
        else:
            volume &= (y<16)|high
            volume &= ~(~high & (y==15) & (z%8==4))
            if shape.startswith("stairs"):
                riser = high & ((~np.roll(high,1,0) & (x==16)) | (~np.roll(high,1,2) & (z==16)))
                volume &= ~((y>=16)&((31-y)%8==4)&riser)
    result = []
    for axis,sides in enumerate(DIRS):
        # Each slice has axes (normal, vertical, horizontal).
        slices = volume.transpose(axis,2 if axis==1 else 1,2 if axis==0 else 0)
        cells = np.diff(np.pad(slices.astype('i1'),((1,1),(0,0),(0,0))),axis=0)
        for sign,face in enumerate(sides):
            for plane in np.where((cells==(1-2*sign)).any(axis=(1,2)))[0]:
                for u,v,U,V in rectangles(cells[plane]==(1-2*sign)):
                    lo,hi = ([v,u],[V,U]) if axis==0 else ([u,v],[U,V])
                    lo.insert(axis,int(plane))
                    hi.insert(axis,int(plane))
                    if face in ("north","east"):
                        u,U=32-U,32-u
                    if face!="up":
                        v,V=32-V,32-v
                    end = log and axis==1
                    scale = 2 if end or (not log and shape!="planks") else 8
                    uv = [n/scale for n in (u,v,U,V)]
                    # Only faces on the block boundary can be hidden by a neighbour.
                    desc = dict(texture="#end" if end else "#grain",uv=uv)
                    if plane in (0,32):
                        desc["cullface"] = face
                    result.append({"from":[p/2 for p in lo],"to":[p/2 for p in hi],"faces":{face:desc}})
    return result


def joinery(wood,idx):
    name,_,_,outer,heart,sap,*_=wood
    rng = np.random.default_rng(110+idx)
    core,light=color(heart),color(sap)
    y,x = np.mgrid[:128,:128]+.5
    phase = x+.84*noise(rng,x,y,7,23)
    grain = 14*noise(rng,phase,y,4,87)+11*noise(rng,phase,y,16,55)
    grain += rng.normal(0,4,x.shape)
    raw = np.clip(mix(core,light,.38)+grain[...,None],0,255)
    save(name+"_peeled",raw)
    bark = np.array(Image.open(TEX/(name+"_bark.png")))
    save(name+"_bark_cap",bark[:32,:32])
    boards = np.array(Image.open(TEX/(name+"_planks.png")))
    save(name+"_board",boards[:32,:32])
    # Mortised panels, raised rails, paired dark strap hinges and a brass handle.
    door = raw[:64,:32].copy()
    for top,bottom in [(4,31),(35,60)]:
        for l,r in ([(4,15),(17,28)] if idx%3==0 else [(4,28)]):
            door[top:bottom,l:r] *= .56
            door[top+1:bottom-1,l+1:r-1] *= 1.39
            door[top+2:bottom-2,l+2:r-2] *= 1.15
            door[bottom-2,l+1:r-1] *= 1.38
            door[top+1:bottom-1,r-2] *= 1.38
    for at in (1,31,60):
        door[at:at+3,3:29]=raw[40:66,15:18].transpose(1,0,2)
    door[:,0]*=.72
    door[:,-1]*=.65
    for at in (7,54):
        door[at:at+3,:9]=[43,39,38]
        door[at,:8]=[85,76,65]
        door[at+1,[1,6]]=[161,142,109]
    door[30:37,26:30]=[56,43,26]
    door[31:34,23:29]=[183,116,39]
    door[31,23:29]=[251,207,117]
    save(name+"_door_top",door[:32])
    save(name+"_door_bottom",door[32:])
    icon = np.zeros((64,64,4),dtype='uint8')
    icon[:,16:48,:3],icon[:,16:48,3]=door,255
    save_icon=TEX.parent/"item"/(name+"_door.png")
    Image.fromarray(icon).save(save_icon)
    hatch=raw[:32,:32].copy()
    for k in (8,16,24):
        hatch[:,k]*=.58
        hatch[:,k+1]*=1.17
    for k in (4,24):
        hatch[k:k+4,:]=raw[32:64,30:34].transpose(1,0,2)*.84
        hatch[k,:]*=1.26
        hatch[k+3,:]*=.65
        for x0 in (2,28):
            hatch[k+1:k+3,x0:x0+2]=[61,52,44]
    hatch[12:20,3:9]=[48,45,40]
    hatch[13:19,4:8]=[150,110,63]
    hatch[14:18,5:7]=[42,34,30]
    save(name+"_trapdoor",hatch)


PARTS = {
    "log":("원목","Log"), "wood":("나무","Wood"), "planks":("판자","Planks"),
    "stairs":("계단","Stairs"), "slab":("반 블록","Slab"), "fence":("울타리","Fence"),
    "fence_gate":("울타리 문","Fence Gate"), "door":("문","Door"),
    "trapdoor":("다락문","Trapdoor")
}
TAGS = {"stairs":"wooden_stairs","slab":"wooden_slabs","fence":"wooden_fences",
        "fence_gate":"fence_gates","door":"wooden_doors","trapdoor":"wooden_trapdoors",
        "planks":"planks"}
SHAPES = {"stairs":(["P  ","PP ","PPP"],4),"slab":(["PPP"],6),
          "fence":(["PSP","PSP"],3),"fence_gate":(["SPS","SPS"],1),
          "door":(["PP","PP","PP"],3),"trapdoor":(["PPP","PPP"],2)}


def loot(block,part):
    item = "ballistic:"+block
    entry = dict(type="minecraft:item",name=item)
    pool = dict(rolls=1,entries=[entry])
    if part=="slab":
        pair=dict(type="minecraft:match_block",blocks=item,state={"type":"double"})
        entry["modifier"]=[dict(type="minecraft:set_count",condition=pair,count=2),dict(type="minecraft:explosion_decay")]
    else:
        pool["condition"]=dict(type="minecraft:survives_explosion")
        if part=="door":
            entry["condition"]=dict(type="minecraft:match_block",blocks=item,state={"half":"lower"})
    write(DATA/f"ballistic/loot_table/blocks/{block}.json",dict(type="minecraft:block",pools=[pool]))


def generate():
    # Read only vanilla state-to-model mappings and template IDs from the local game.
    from zipfile import ZipFile
    from os import environ
    cache=Path(environ.get("GRADLE_USER_HOME",Path.home()/".gradle"))
    version=next(v.split("=")[1] for v in (RES.parents[2]/"gradle.properties").read_text().splitlines()
                 if v.startswith("minecraft_version="))
    game=ZipFile(cache/f"caches/fabric-loom/{version}/minecraft-client.jar")
    def vanilla(path):
        return json.loads(game.read("assets/minecraft/"+path+".json"))

    TEX.mkdir(parents=True,exist_ok=True)
    models = ASSET/"models/block"
    models.mkdir(parents=True,exist_ok=True)
    lang = {loc:{} for loc in ("ko_kr","en_us")}
    tags={k:[] for k in [*TAGS.values(),"logs_that_burn","mineable/axe"]}
    rules=[]
    def template(name,images,elements):
        obj=dict(parent="minecraft:block/block",textures=images,elements=elements)
        text=json.dumps(obj,separators=(",",":")).replace('},{"from"', '},\n{"from"')
        (models/(name+".json")).write_text(text+"\n",encoding="utf8",newline="\n")

    for shape in ("planks","stairs","stairs_inner","stairs_outer","slab","slab_top"):
        template("timber_"+shape,dict(particle="#grain",grain="ballistic:block/pine_board"),mesh(False,0,shape))
    # Inventory uses one 32px region. In the world the renderer selects it by position.
    for kind in ("log","wood"):
        faces={}
        for side in sum(DIRS,()):
            end = side in DIRS[1]
            size = 16 if end and kind=="log" else 4
            faces[side]=dict(texture="#end" if end else "#side",uv=[0,0,size,size],cullface=side)
        template("timber_stripped_"+kind,dict(particle="#side",side="ballistic:block/pine_peeled",
                 end="ballistic:block/pine_stripped_end" if kind=="log" else "#side"),
                 [{"from":[0,0,0],"to":[16,16,16],"faces":faces}])
    for idx,wood in enumerate(WOODS):
        key,ko,en = wood[:3]
        root = "ballistic:block/"+key
        textures(wood,idx)
        joinery(wood,idx)
        template(key+"_log",dict(particle="#grain",grain=root+"_bark",end=root+"_end"),mesh(True,idx))
        write(models/(key+"_wood.json"),dict(parent=root+"_log",textures={"end":root+"_bark"}))
        write(models/(key+"_wood_inventory.json"),dict(parent=root+"_log",textures={"end":root+"_bark_cap"}))
        for kind in ("log","wood"):
            new = "stripped_"+key+"_"+kind
            end = root+("_stripped_end" if kind=="log" else "_peeled")
            write(models/(new+".json"),dict(parent="ballistic:block/timber_stripped_"+kind,textures=dict(side=root+"_peeled",end=end)))
            rules.append(dict(if_true=dict(type="minecraft:matching_blocks",blocks="ballistic:"+key+"_"+kind),
                         then=dict(type="minecraft:copy_properties",source=dict(id="ballistic:"+new,properties={"axis":"y"}))))
        all_logs=[]
        for part in [*PARTS,"stripped_log","stripped_wood"]:
            stripped=part.startswith("stripped_")
            kind=part.removeprefix("stripped_")
            block=("stripped_" if stripped else "")+key+"_"+kind
            item="ballistic:"+block
            tag=TAGS.get(kind,"logs_that_burn")
            tags[tag].append(item)
            tags["mineable/axe"].append(item)
            if kind in ("log","wood"):
                all_logs.append(item)
            lang["ko_kr"]["block.ballistic."+block]=("껍질 벗긴 " if stripped else "")+ko+" "+PARTS[kind][0]
            lang["en_us"]["block.ballistic."+block]=("Stripped " if stripped else "")+en+" "+PARTS[kind][1]
            loot(block,kind)
            variants = vanilla("blockstates/oak_"+kind)
            names=set()
            def remap(node):
                if isinstance(node,list):
                    for child in node: remap(child)
                elif isinstance(node,dict):
                    for k,value in node.items():
                        if k=="model":
                            suffix=value.split("block/oak_")[1]
                            if kind=="log": suffix="log"
                            node[k]="ballistic:block/"+(("stripped_" if stripped else "")+key+"_"+suffix)
                            names.add(suffix)
                        else: remap(value)
            remap(variants)
            write(ASSET/f"blockstates/{block}.json",variants)
            icon={"fence":"fence_inventory","trapdoor":"trapdoor_bottom"}.get(kind,kind)
            if kind=="fence": names.add(icon)
            model="ballistic:block/"+block if stripped else root+"_"+icon
            if part=="wood": model+="_inventory"
            if kind=="door":
                model="ballistic:item/"+block
                write(ASSET/f"models/item/{block}.json",dict(parent="minecraft:item/generated",textures=dict(layer0=model)))
            write(ASSET/f"items/{block}.json",dict(model=dict(type="minecraft:model",model=model)))
            if kind in ("log","wood"):continue
            for suffix in names:
                if suffix.startswith(("stairs","slab","planks")):
                    parent="ballistic:block/timber_"+suffix
                    images=dict(grain=root+("_planks" if suffix=="planks" else "_board"))
                else:
                    parent=vanilla("models/block/oak_"+suffix)["parent"]
                    if kind=="door":images=dict(top=root+"_door_top",bottom=root+"_door_bottom")
                    else:images=dict(texture=root+("_trapdoor" if kind=="trapdoor" else "_board"))
                write(models/(key+"_"+suffix+".json"),dict(parent=parent,textures=images))
            if kind in SHAPES:
                pattern,count=SHAPES[kind]
                keys={"P":"ballistic:"+key+"_planks"}
                if any("S" in line for line in pattern): keys["S"]="minecraft:stick"
                write(DATA/f"ballistic/recipe/{block}.json",dict(type="minecraft:crafting_shaped",group=tag,
                      category="redstone" if kind in ("door","trapdoor","fence_gate") else "building",
                      key=keys,pattern=pattern,result=dict(id=item,count=count)))
        for prefix in ("","stripped_"):
            base=prefix+key
            write(DATA/f"ballistic/recipe/{base}_wood.json",dict(type="minecraft:crafting_shaped",group="bark",
                  category="building",key={"L":"ballistic:"+base+"_log"},pattern=["LL","LL"],
                  result=dict(id="ballistic:"+base+"_wood",count=3)))
        write(DATA/f"ballistic/tags/item/{key}_logs.json",dict(values=all_logs))
        write(DATA/f"ballistic/recipe/{key}_planks.json",dict(type="minecraft:crafting_shapeless",category="building",
              group="planks",ingredients=["#ballistic:"+key+"_logs"],result=dict(id="ballistic:"+key+"_planks",count=4)))
    write(DATA/"ballistic/block_transformer/strip_timber.json",
          [dict(block_state_provider=dict(type="minecraft:rule_based",rules=rules),item_damage_per_use=1,sound="minecraft:item.axe.strip")])
    for loc,labels in lang.items():
        path = ASSET/f"lang/{loc}.json"
        current = json.loads(path.read_text(encoding="utf8"))
        path.write_text(json.dumps({**current,**labels},ensure_ascii=False,indent="\t")+"\n",encoding="utf8",newline="\n")
    for tag,items in tags.items():
        for kind in ("block","item"):
            if kind=="item" and "/" in tag:continue
            path = DATA/f"minecraft/tags/{kind}/{tag}.json"
            # Other construction sets also use the axe.
            if tag == "mineable/axe" and path.exists():
                items = list(dict.fromkeys(items + json.loads(path.read_text())["values"]))
            write(path,dict(replace=False,values=items))


if __name__=="__main__":
    generate()
