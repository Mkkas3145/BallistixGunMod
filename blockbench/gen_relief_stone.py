"""Bake a periodic 3D stone field at 32 texels and 8 mesh intervals per block.
Dependencies: NumPy and Pillow. Keep dimensions in sync with ReliefBlockModel.
"""
import json
from pathlib import Path
import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parents[1] / "src/main/resources/assets/ballistic"
PERIOD, TILE, MESH, PAD = 8, 32, 8, 16
SIDE = PERIOD*TILE
SPAN = SIDE + 2*PAD
DIRECTIONS = (("west","east"),("down","up"),("north","south"))


def noise(x,y,z,frequency,seed):
    # Periodic, quintic-interpolated lattice noise. All planes sample one volume.
    rng = np.random.default_rng(seed)
    lattice = rng.uniform(-1,1,(frequency,)*3).astype('f')
    def axis(p):
        p = p*(frequency/PERIOD)
        i = np.floor(p).astype('i')
        t = p-i
        return i%frequency, (i+1)%frequency, t*t*t*(t*(t*6-15)+10)
    a,b,u = axis(x)
    c,d,v = axis(y)
    e,f,w = axis(z)
    def layer(i):
        return ((1-u)*lattice[a,c,i]+u*lattice[b,c,i])*(1-v)+((1-u)*lattice[a,d,i]+u*lattice[b,d,i])*v
    return layer(e)*(1-w)+layer(f)*w


def field(x,y,z,detail=False):
    n = lambda f,s: noise(x,y,z,f,s)
    warp = n(7,1)*.17 + n(24,2)*.035
    # Oblique strata and wispy mineral bands cut across the three axes.
    a,b,c = x+warp, y+.45*warp, z-.6*warp
    bed = noise(a,b,c,9,9)
    rift = np.abs(noise(a,b,c,15,4)+.18*n(42,6))
    chip = noise(a,b,c,24,13)
    ridge = np.exp(-rift*5)
    depth = np.clip(.51+.83*bed+.34*chip+.68*ridge+.17*n(36,3),0,2.2)
    if not detail:
        return depth
    quartz = np.exp(-np.abs(noise(a,b,c,6,21)+.18*chip+.055*n(84,11))*35)
    stratum = np.sin(2*np.pi/PERIOD*(8*a+26*b-7*c)+1.4*chip)
    iron = np.maximum(0,n(10,15)+.31*n(31,8)-.18)
    value = (151 - 30*depth - 29*np.exp(-rift*23) + 11*chip + 11*stratum +
             21*n(57,20) + 23*n(121,30) + 19*n(238,31) + 57*quartz)
    return depth,np.stack((value-6+23*iron+9*quartz,value-1+4*iron,value+4-17*iron),axis=-1)


def sample(axis,plane,res,offset,detail=False):
    q = (np.arange(res*PERIOD)+offset)/res
    u,v = np.meshgrid(q,q)
    return field(*((plane,u,v),(v,plane,u),(u,v,plane))[axis],detail=detail)


def generate():
    textures = {"particle":"ballistic:block/relief_stone"}
    faces = {}
    heights = bytearray()
    folder = ROOT/"textures/block"
    folder.mkdir(exist_ok=True,parents=True)
    for axis,dirs in enumerate(DIRECTIONS):
        sheet = np.zeros((SPAN*2,SPAN*4,3),dtype='uint8')
        for plane in range(PERIOD):
            depth,color = sample(axis,plane,TILE,.5,True)
            # Stable microrelief lighting. Wrap derivative taps as well as the gutter.
            shade = sum(np.roll(depth,1,dim)-np.roll(depth,-1,dim) for dim in (0,1))
            pixels = np.clip(color+shade[:,:,None]*22,22,238).astype('uint8')
            x,y = plane%4*SPAN,plane//4*SPAN
            sheet[y:y+SPAN,x:x+SPAN] = np.pad(pixels,((PAD,PAD),(PAD,PAD),(0,0)),mode='wrap')
            if axis==2 and plane==0:
                Image.fromarray(pixels[:TILE,:TILE]).save(folder/"relief_stone.png")
            grid = sample(axis,plane,MESH,0)
            heights.extend(np.rint(100*grid).astype('uint8').tobytes())
        name = "relief_stone_"+"xyz"[axis]
        Image.fromarray(sheet).save(folder/(name+".png"))
        textures["xyz"[axis]] = "ballistic:block/"+name
        for plane,side in enumerate(dirs):
            u,v = (plane*SPAN+PAD)*16/(4*SPAN),PAD*16/(2*SPAN)
            uv = [u,v,u+TILE*16/(4*SPAN),v+TILE*16/(2*SPAN)]
            faces[side] = dict(texture="#"+"xyz"[axis],uv=uv,cullface=side)
    model = ROOT/"models/block/relief_stone.json"
    model.parent.mkdir(exist_ok=True,parents=True)
    cube = {"from":[0,0,0],"to":[16,16,16],"faces":faces}
    data = dict(parent="minecraft:block/block", textures=textures, elements=[cube])
    model.write_text(json.dumps(data,indent=2)+"\n",encoding="utf8",newline="\n")
    (ROOT/"relief").mkdir(exist_ok=True)
    (ROOT/"relief/stone.bin").write_bytes(heights)


if __name__ == "__main__":
    generate()
