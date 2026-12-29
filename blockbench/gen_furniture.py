"""Build the static furniture library, blockstate rotations and matching collision hulls.
Dimensions are in sixteenths of a metre. Local fronts face south (+Z).
"""
import json
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw
from gen_timber import TEX, ASSET

PALETTE = dict(oak='855f42',wood='513c31',steel='767e79',ink='303738',black='212426',
               enamel='bcbcab',ceramic='d8d9c8',teal='496e68',sage='72877b',glass='384a4a',
               canvas='a39172',linen='c4c1a8',blue='556672',leather='534034',rust='884839',
               rubber='232626',paper='afa890',chrome='a7aaa0',signal='a73e32',brass='ac9057',
               light='efeed0',screen='182528',panel='404b50',grate='343937',dial='cdc5b0')
folder = TEX/'furniture'
models = ASSET/'models/block/furniture'
for path in (folder,models):
    path.mkdir(parents=True,exist_ok=True)
rng = np.random.default_rng(471)
y,x = np.indices((32,32))
for name, hexcode in PALETTE.items():
    base = np.array(list(bytes.fromhex(hexcode)))
    grain = rng.normal(0,4,x.shape)
    if name in ('wood','oak'):
        grain += np.sin(1.7*y + 1.5*np.sin(x*.22 + y*.15))*9 + rng.normal(0,6,(32,1))
    elif name in ('linen','canvas','blue','leather','teal'):
        grain += ((x+y)%2-.5)*9 + 4*np.sin(.73*x+.24*y)
    elif name in ('steel','chrome','ink','enamel'):
        grain += (np.sin(y*.43)+np.cos(x*.65))*4 - (rng.random(x.shape)<.028)*24
    elif name=='grate':
        grain += 32*(y%4==1)-18*(y%4==0)
    tile = Image.fromarray(np.clip(base+grain[...,None],0,255).astype('uint8'))
    pen=ImageDraw.Draw(tile)
    if name=='screen':
        for j in [6,16,26]:
            pen.line([(1,j),(6,j),(9,j-2),(11,j+2),(14,j-5),(16,j+2),(18,j),(31,j)],
                     '#639580' if j==6 else '#436c63')
    if name=='dial':
        pen.ellipse((1,1,30,30),outline='#454543',width=3)
        pen.line((16,15,24,7),fill='#904537',width=3)
    tile.save(folder/(name+'.png'))

parts = {}
def item(name):
    global elements, hulls
    elements,hulls = [],[]
    parts[name] = elements,hulls

def box(tex,x,y,z,a,b,c):
    assert x<a and y<b and z<c and min(x,y,z)>=0 and a<=16 and b<=32 and c<=32, (tex,x,y,z,a,b,c)
    elements.append((tex,x,y,z,a,b,c))

def solid(tex,*bounds):
    box(tex,*bounds)
    hulls.append(bounds)

def legs(tex,x,z,w,d,h,thick=1, wheels=False):
    for i in (x,x+w-thick):
        for j in (z,z+d-thick):
            solid(tex,i,1 if wheels else 0,j,i+thick,h,j+thick)
            if wheels:
                box('rubber',i-.35,0,j-.35,i+thick+.35,1.6,j+thick+.35)

def handle(x,y,z,width=3):
    box('chrome',x,y,z,x+width,y+.45,z+.65)

def drawers(tex,x,y,z,w,h,d,count):
    solid(tex,x,y,z,x+w,y+h,z+d-1)
    for i in range(count):
        v=y+i*h/count
        box(tex,x+.18,v+.1,z+d-1,x+w-.18,v+h/count-.12,z+d)
        handle(x+w/2-1.25,v+h/count-.9,z+d,2.5)

def monitor(x,y,z,medical=False):
    box('ink',x+1,y,z-1,x+7,y+.5,z+3)
    box('steel',x+3.5,y,z,x+4.5,y+3,z+1)
    solid('enamel' if medical else 'ink',x,y+2,z,x+8,y+7,z+1.6)
    box('screen' if medical else 'glass',x+.4,y+2.45,z+1.6,x+7.6,y+6.7,z+1.7)
    box('brass',x+7,y+2.2,z+1.6,x+7.45,y+2.4,z+1.75)

def basin():
    solid('ceramic',1,11,2,15,12,13)
    for x in [1,13]: box('ceramic',x,12,2,x+2,14,13)
    for z in [2,11]: box('ceramic',3,12,z,13,14,z+2)
    box('steel',7,12,7,9,12.2,9)
    solid('chrome',7.5,14,3,8.5,16,4)
    box('chrome',7.5,15.5,4,8.5,16,7)
    for x in [5,10]: box('chrome',x,14,3,x+1,15,4)

# Distinct frames, wheels, rails, pillow, drape and actuators.
for kind in ['ward_bed','gurney','operating_table','bed']:
    item(kind)
    home = kind=='bed'
    op = kind=='operating_table'
    y = 5 if home else 11 if op else 8
    if op:
        solid('steel',3,0,7,13,2,25)
        solid('chrome',5,2,11,11,11,21)
        for z in (4,17):
            for x in (0,14): box('steel',x,11,z,x+2,13,z+11)
    else:
        legs('wood' if home else 'steel',1.5,2,13,28,y,1.5,not home)
        if not home:
            for x in (2,13): box('chrome',x,3,3,x+1,4,29)
            box('steel',4,4,9,12,8,23)
    solid('wood' if home else 'steel',1,y,1,15,y+1.5,31)
    if op:
        for z,d in [(1,6),(7.5,13),(21,10)]: solid('teal',1.5,12.5,z,14.5,15,z+d)
    else:
        solid('linen',1.3,y+1.5,1.5,14.7,y+4,30.5)
        box('ceramic',3,y+4,2.5,13,y+5.5,8)
        solid('blue' if home else 'sage',1,y+3.3,11,15,y+4.7,31)
        box('linen',1,y+4.7,11,15,y+5.2,13)
        if kind!='gurney':
            solid('oak' if home else 'enamel',.5,y,.25,15.5,y+7,1.5)
            box('wood' if home else 'teal',1.5,y+3,1.5,14.5,y+6,1.7)
            solid('wood' if home else 'enamel',.5,y,30.9,15.5,y+5.5,31.9)
        if not home:
            for x in (.15,15):
                for z in [6,12,18]: box('chrome',x,y,z,x+.85,15,z+.8)
                solid('steel',x,14.7,5,x+.85,15.6,19)

for name,mat in [('chair','oak'),('waiting_seat','teal'),('office_chair','blue'),('sofa','leather')]:
    item(name)
    if name=='sofa':
        legs('wood',1,1,14,14,3,2)
        solid('leather',0,2,1,16,6,15)
        solid('canvas',.4,6,5,15.6,8,15.5)
        solid(mat,0,6,1,16,14,5)
        box('canvas',.5,8,4,15.5,13.5,6)
        continue
    if name=='office_chair':
        solid('chrome',7,1,7,9,7,9)
        for a in [3,11]:
            box('rubber',a,0,7,a+2,1,9)
            box('rubber',7,0,a,9,1,a+2)
        box('ink',3,1,7,13,2,9)
        box('ink',7,1,3,9,2,13)
    else:
        legs('wood' if name=='chair' else 'steel',3,3,10,10,7)
    solid(mat,2.5,6.5,2.5,13.5,8,13.5)
    for x in (3,12): box('ink',x,7,2,x+1,14,3)
    solid(mat,2.5,10,2,13.5,15,3.5)
    if name!='chair':
        for x in [1.5,13.5]:
            solid('steel',x,6,6,x+1,11,7)
            box('ink',x,10.5,4,x+1,11.5,12)

for name in ['desk','reception','table','coffee_table','checkout','workbench','nurse_station']:
    item(name)
    h = 7 if name=='coffee_table' else 13 if name in ('workbench','checkout') else 11
    mat = 'oak' if name in ('coffee_table','table','desk') else 'enamel' if name!='workbench' else 'steel'
    legs('wood' if mat=='oak' else 'ink',1,2,14,12,h)
    solid(mat,0,h,1,16,h+1.3,15)
    if name in ('table','coffee_table'): continue
    drawers('wood' if mat=='oak' else 'sage',1,1,3,5,h-1,11,3)
    if name in ('reception','checkout','nurse_station'):
        solid('teal' if name!='checkout' else 'rust',0,1,1,16,h,2)
        if name!='checkout':
            solid('sage',0,h+1.3,1,16,15,2)
            solid('wood',0,15,0,16,16,4)
    if name=='workbench':
        solid('grate',0,14,1,16,26,2)
        for i in range(4):
            box('steel',2+i*3,19,2,2.6+i*3,24,3)
            box('rust',1.6+i*3,17,2,3+i*3,20,3)
    elif name!='reception':
        monitor(5,h+1.3,5,name=='nurse_station')
        box('ink',5,h+1.3,10,13,h+1.9,13)
        box('grate',5.5,h+1.9,10.5,12.5,h+2,12.5)
        box('black',13.5,h+1.3,10,15,h+2,12)
    else:
        box('paper',1,12.3,7,6,12.8,12)
        box('ink',10,12.3,6,14,13.7,10)

for name in ['nightstand','medicine_cart','monitor_cart','tool_cart','filing_cabinet','kitchen_unit']:
    item(name)
    wheels = name.endswith('cart')
    h=13 if wheels else 11 if name=='nightstand' else 22 if name=='filing_cabinet' else 14
    material = dict(nightstand='oak',tool_cart='rust',kitchen_unit='sage',filing_cabinet='steel').get(name,'enamel')
    legs('steel',2,2,12,11,3,1.5,wheels)
    drawers(material,1,2,1,14,h-2,13,4 if h>12 else 2)
    solid('chrome' if wheels else 'wood',.5,h,.5,15.5,h+.9,14.5)
    if name=='monitor_cart': monitor(4,14,7,True)
    if name=='medicine_cart':
        for x in (1,14): box('teal',x,14,2,x+1,16,14)
        box('signal',6,14,3,10,14.5,10)
        box('signal',4,14,5,12,14.5,7)
    if name=='tool_cart': handle(5,14,12,6)

for name in ['wardrobe','locker','fridge','supply_cabinet','bookcase','market_shelf','rack']:
    item(name)
    tall = name not in ('market_shelf','bookcase')
    h=31 if tall else 24
    steel = name in ('locker','rack','market_shelf')
    mat = 'steel' if steel else 'wood' if name in ('wardrobe','bookcase') else 'enamel'
    d = 10 if name in ('market_shelf','bookcase') else 14
    for x in (0,15): solid(mat,x,0,1,x+1,h,d)
    for y in (0,h-1): solid(mat,1,y,1,15,y+1,d)
    if name!='rack': solid(mat,1,1,1,15,h-1,2)
    if name in ('market_shelf','bookcase','rack'):
        shelves = (7,15) if name=='bookcase' else range(6,h-2,7)
        for y in shelves:
            solid(mat,1,y,1,15,y+1,d)
            box('rust' if steel else 'oak',1,y,d,15,y+1,d+.4)
        if name=='bookcase':
            # Measure each bay from its support to the underside of the next board.
            spines = ('sage','leather','paper','blue','rust','canvas')
            widths = (1.1,1.4,.9,1.3,1.05,1.5)
            for row,(support,ceiling) in enumerate(zip((0,*shelves),(*shelves,h-1))):
                y = support+1
                x = (1.2,6.1,1.35)[row]
                for i in range(6):
                    k = (i+row*2)%6
                    top = ceiling-.6-(i*3+row)%5*.45
                    end = x+widths[k]
                    assert 1<=x<end<=15 and y<top<ceiling
                    box(spines[k],x,y,3,end,top,8.6-.25*(k%3))
                    x = end+.08
        continue
    for x in (1,8):
        solid('glass' if name=='supply_cabinet' else mat,x+.12,1,d-1,x+6.88,h-1,d)
        box('chrome',x+(5.7 if x==1 else .6),11,d,x+(6.4 if x==1 else 1.3),16,d+.9)
        if name=='locker': box('grate',x+1,23,d,x+6,27,d+.3)
    if name=='fridge': box('ink',1,21,d,15,21.5,d+.2)
    if name=='supply_cabinet':
        for y in (5,11,17,23,29): box('enamel',1,y,d,15,y+.7,d+.4)

item('sink')
solid('ceramic',5,0,4,11,11,10)
basin()
item('toilet')
solid('ceramic',3,0,1,13,12,5)
box('chrome',9,12,2,11,12.5,4)
solid('ceramic',5,0,5,11,5,12)
solid('ceramic',3,5,4,13,7,14)
box('glass',5,7,6,11,7.1,12)
for x in (3,11): box('linen',x,7,4,x+2,8,14)
for z in (4,12): box('linen',5,7,z,11,8,z+2)

item('stove')
solid('ink',1,0,1,15,13,14)
box('glass',2,2,14,14,9,14.2)
handle(3,9,14,10)
for x in [2,5,8,11]: box('chrome',x,11,14,x+1,12,14.7)
solid('steel',0,13,0,16,14,15)
for x in [2,9]:
    for z in [2,9]: box('grate',x,14,z,x+5,14.4,z+5)

item('iv_pole')
solid('steel',7.5,1,7.5,8.5,31,8.5)
for t in (3,11):
    box('rubber',t,0,7,t+2,1,9)
    box('rubber',7,0,t,9,1,t+2)
solid('chrome',3,1,7,13,2,9)
solid('chrome',7,1,3,9,2,13)
solid('steel',3,30,7.5,13,31,8.5)
box('chrome',4,29,7.7,5,30,8.3)
solid('glass',3,23,7,6,29,9)
box('paper',3.3,25,9,5.7,27,9.1)
box('teal',4.3,13,8,4.7,23,8.5)

item('screen')
for x in (1,14):
    solid('steel',x,0,7,x+1,27,8)
    solid('ink',x-.5,0,3,x+1.5,1,12)
solid('chrome',1,26,7,15,27,8)
for i in range(6): box('sage' if i%2 else 'teal',2+i*2,5,7-i%2*.75,4+i*2,26,8)
hulls.append((2,5,7,14,26,8))

item('surgical_light')
solid('chrome',7,8,7,9,16,9)
solid('steel',2,6,3,14,8,13)
for x in (3,7,11):
    for z in (4,9): box('panel',x,5,z,x+2,6,z+3)
box('teal',7,3,7,9,6,9)
item('strip_light')
solid('steel',0,14,5,16,16,11)
for z in (6,9): box('panel',.6,13,z,15.4,14,z+1.2)

item('xray')
solid('ink',1,0,1,15,1,15)
solid('steel',2,1,2,14,29,5)
solid('enamel',1,7,5,15,24,8)
box('glass',2,8,8,14,23,8.2)
box('chrome',7.8,8,8.2,8.2,23,8.3)
for x in (1,14): solid('chrome',x,10,8,x+1,19,10)
item('lift_panel')
solid('steel',0,0,1,16,32,4)
for x in [0,8]: box('chrome',x+.2,0,4,x+7.8,31,4.4)
box('black',13,18,4.4,15,22,4.6)
for h in [19,21]: box('brass',13.6,h,4.6,14.4,h+.6,4.8)
item('radiator')
solid('ink',1,1,2,15,10,4)
for x in range(1,15,2): box('steel',x,1,1,x+1,11,5)
for x in (2,12): solid('chrome',x,0,2,x+1,2,3)
item('pump')
solid('steel',1,0,2,15,3,14)
solid('rust',2,3,3,14,13,13)
solid('enamel',1,13,2,15,24,14)
for x in [3,9]: box('dial',x,17,14,x+4,21,14.4)
box('black',2,14,14,14,16,14.5)
for x in [3,6,9,12]: box('brass',x,14.3,14.5,x+1,15.5,14.7)

def wheels():
    # Revolve radial profiles around each axle. Rear wheels are open, with
    # matching push rims; the small swivelling casters use solid hubs.
    import struct
    from math import cos,sin,pi
    import gen_road_props as mesh
    from gen_road_props import X,Y,Z
    batch=[]
    mesh.mode=0
    mesh.cells[0]=batch
    rubber,steel,alloy,ink=0x232526,0x717e80,0xc1c4bb,0x353d40
    def profile(center,rings,n):
        mesh.lathe(center/16,Y,Z,[(u/16,r/16,mat) for u,r,mat in rings],n)
    def tube(a,b,r,color):
        d=b-a
        u=np.cross(X,d)
        u/=np.linalg.norm(u)
        v=np.cross(d/np.linalg.norm(d),u)
        mesh.lathe(a/16,u,v,[(0,r/16,None),(np.linalg.norm(d)/16,r/16,color)],4)
    for side in [-1,1]:
        center=np.array([8+6*side,5,6])
        profile(center,[(-.52,4.36,None),(-.52,4.77,rubber),(-.31,5,rubber),(.31,5,rubber),
                        (.52,4.77,rubber),(.52,4.36,rubber),(.33,4.32,steel),(.32,4.01,alloy),
                        (-.32,4.01,steel),(-.33,4.32,alloy),(-.52,4.36,steel)],28)
        profile(center,[(-1.12,.59,None),(1.12,.59,ink),(1.12,0,alloy)],12)
        profile(center,[(-1.12,.59,None),(-1.12,0,alloy)],12)
        grip=center+side*.95*X
        profile(grip,[(-.12,3.6,None),(-.12,3.85,steel),(.12,3.85,alloy),(.12,3.6,alloy),(-.12,3.6,steel)],28)
        for i in range(14):
            t=i*2*pi/14
            rim=cos(t)*Y+sin(t)*Z
            tube(center+X*(.3 if i%2 else -.3),center+rim*4.10,.057,alloy)
            if i%4==0: tube(center+rim*4.13,grip+rim*3.73,.08,steel)
        front=np.array([center[0],1.13,12.3])
        profile(front,[(-.34,.65,None),(-.34,.98,rubber),(-.18,1.13,rubber),(.18,1.13,rubber),
                       (.34,.98,rubber),(.34,.65,rubber),(.31,0,steel)],14)
        profile(front,[(-.34,.65,None),(-.34,0,steel)],14)
    mesh.check_uvs(batch)
    with (ASSET/'relief/wheelchair.bin').open('wb') as out:
        out.write(struct.pack('>H',len(batch)))
        for color,q in batch:
            out.write(struct.pack('>I20f',0xff000000|color,*q.flatten()))

wheels()
item('wheelchair')
for x in (1,13):
    hulls.append((x,0,1,x+2,10,11))
    hulls.append((x,0,11,x+2,2.5,13.5))
    for dx in (.38,1.4):
        box('steel',x+dx,1,11.95,x+dx+.22,2.7,12.65)
    box('steel',x+.38,2.5,11.8,x+1.62,2.85,12.8)
    box('chrome',x+.7,2.7,12,x+1.3,4,12.6)
    # Keep the chassis inside the wheel plane and connect the fork at the front.
    beam=3.35 if x==1 else 12.65
    box('steel',beam-.24,3.7,5.8,beam+.24,4.15,12.6)
    box('steel',min(beam,x+1)-.24,3.7,12,max(beam,x+1)+.24,4.15,12.6)
    box('steel',beam-.26,4,5.65,beam+.26,7,6.35)
    box('steel',min(beam,x+1),4.78,5.78,max(beam,x+1),5.22,6.22)
    solid('steel',beam-.27,4,3,beam+.27,11,3.6)
    box('black',beam-.66,11,3,beam+.66,11.8,10)
solid('blue',3,7,2,13,8,12)
solid('blue',3,8,2,13,16,3)
for x in (3,9):
    box('chrome',x,2,11,x+1,7,12)
    solid('ink',x,2,11,x+4,3,16)

# Split at cell boundaries so large pieces don't disappear at section edges.
def split(b,dy,dz):
    x,y,z,u,v,w = b
    y,z,v,w = max(0,y-dy),max(0,z-dz),min(16,v-dy),min(16,w-dz)
    if y<v and z<w:
        return [round(c,3) for c in (x,y,z,u,v,w)]

def subtract_face(rect, mask, axes):
    # Keep up to four strips around the obscured part. Preserve the original
    # coordinates so implicit texture UVs still meet at every new edge.
    a,b=axes
    if any(max(rect[k],mask[k])>=min(rect[k+3],mask[k+3]) for k in axes):
        yield rect
        return
    rest=rect.copy()
    for k in (a,b):
        if rest[k]<mask[k]:
            strip=rest.copy()
            strip[k+3]=rest[k]=mask[k]
            yield strip
        if rest[k+3]>mask[k+3]:
            strip=rest.copy()
            strip[k]=rest[k+3]=mask[k+3]
            yield strip

def visible_mesh(pieces,dy,dz):
    # Resolve the union before cutting it into block cells. Artificial cuts
    # between a bed and its foot or cabinet halves must never get end caps.
    boxes=[[round(v,3) for v in bounds] for _,*bounds in pieces]
    groups={}
    for i,(tex,*_) in enumerate(pieces):
        bounds=boxes[i]
        if not split(bounds,dy,dz): continue
        for face,side in enumerate(('west','down','north','east','up','south')):
            axis=face%3
            other=[k for k in range(3) if k!=axis]
            pos=bounds[face]
            if face==1 and pos<dy or face==4 and pos>dy+16: continue
            if face==2 and pos<dz or face==5 and pos>dz+16: continue
            visible=[bounds]
            for j,mask in enumerate(boxes):
                if i==j or not mask[axis]<=pos<=mask[axis+3]: continue
                # A flush detail wins over its backing. Any volume projecting
                # farther out hides this part of the face regardless of order.
                if mask[face]==pos and j<i: continue
                visible=[strip for rect in visible for strip in subtract_face(rect,mask,other)]
                if not visible: break
            for rect in visible:
                cell=split(rect,dy,dz)
                if not cell: continue
                info={'texture':'#'+tex}
                if tex in ('dial','screen') and side=='south':
                    assert rect==bounds
                    info['uv']=[0,0,16,16]
                faces=groups.setdefault(tuple(cell),{})
                assert side not in faces
                faces[side]=info
    return [{'from':k[:3],'to':k[3:],'faces':v} for k,v in groups.items()]

def save(path,data):
    path.write_text(json.dumps(data,separators=(',',':'))+'\n',encoding='utf8',newline='\n')

variants={}
enum=[]
for name,(pieces,hulls) in parts.items():
    up = max(b[5] for b in pieces)>16
    long = max(b[6] for b in pieces)>16
    assert not (up and long)
    for dy,dz in [(0,0)]+([(16,0)] if up else [(0,16)] if long else []):
        key = name+('_upper' if dy else '_foot' if dz else '')
        textures={'particle':'ballistic:block/furniture/'+pieces[0][0]}
        elements=visible_mesh(pieces,dy,dz)
        for element in elements:
            for info in element['faces'].values():
                tex=info['texture'][1:]
                textures[tex]='ballistic:block/furniture/'+tex
        save(models/(key+'.json'),dict(textures=textures,elements=elements))
        for i,direction in enumerate(['south','west','north','east']):
            variants[f'part={key},facing={direction}']=dict(model='ballistic:block/furniture/'+key,y=90*i)
        collision=[str(n) for bounds in hulls for n in (split(bounds,dy,dz) or [])]
        assert collision,key
        link = -1 if dy else -2 if dz else 1 if up else 2 if long else 0
        enum.append(key.upper()+'('+str(link)+', '+', '.join(collision)+')')
save(ASSET/'blockstates/furniture.json',dict(variants=variants))
source=Path(__file__).resolve().parents[1]/'src/main/java/com/ballistic/Fixture.java'
source.write_text('''package com.ballistic;

import net.minecraft.util.StringRepresentable;
import java.util.Locale;

// Generated by blockbench/gen_furniture.py from the same dimensions as the meshes.
public enum Fixture implements StringRepresentable {
\t'''+',\n\t'.join(enum)+''';

\tfinal int link;
\tfinal double[] hulls;
\tFixture(int link, double... hulls) {
\t\tthis.link=link;
\t\tthis.hulls=hulls;
\t}

\t@Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
}
''',encoding='utf8',newline='\n')
print(len(parts),'pieces',len(enum),'cells',len(variants),'variants')
