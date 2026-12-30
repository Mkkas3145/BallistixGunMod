"""Generate street furniture, shop fittings, surface tiles and their matching collision hulls."""
from itertools import groupby
from pathlib import Path
import json, random, os
from PIL import Image, ImageDraw, ImageFont

root=Path(__file__).resolve().parents[1]/'src/main'
assets=root/'resources/assets/ballistic'
models=assets/'models/block/street'
textures=assets/'textures/block/street'
for path in [models,textures]: path.mkdir(parents=True,exist_ok=True)
rng=random.Random(40568)
def write(path,data):
    path.write_text(json.dumps(data,separators=(',',':'))+'\n',encoding='utf8')
def paint(name,im,grain=7):
    for y in range(im.height):
        for x in range(im.width):
            delta=rng.randint(-grain,grain)
            im.putpixel((x,y),tuple(max(0,min(255,c+delta)) for c in im.getpixel((x,y))))
    im.save(textures/(name+'.png'))

for name,color in [('vermilion','#ad392b'),('amber','#e3a340'),('jade','#408277'),('navy','#244663'),
                   ('porcelain','#dfded0'),('cement','#888982'),('denim','#4c737c'),('rose','#b76668')]:
    paint(name,Image.new('RGB',(16,16),color))
# Staggered joints, a chamfer on each paver and recessed cast iron rings.
# Split the original road model into an enamel strip and two asphalt
# shoulders. Keep its particle, side faces and UV scale, including mipmaps.
for axis in ['x','z']:
    name='stripe_'+axis
    model=json.loads((models.parent/('road_paint_x.json' if axis=='x' else 'road_paint.json')).read_text())
    for part,(lo,hi) in zip(model['elements'][1:],[(0,7),(7,9),(9,16)]):
        k=2 if axis=='x' else 0
        part['from'][k]=lo
        part['to'][k]=hi
        part['faces']['up']['uv']=[part['from'][0],part['from'][2],part['to'][0],part['to'][2]]
    write(models/(name+'.json'),model)
    write(assets/('blockstates/'+name+'.json'),{'variants':{'':{'model':'ballistic:block/street/'+name}}})

def manhole_model(top):
    # Partition the top at the cast rim, before grain is applied. Adjacent
    # equal spans share one face. No coplanar overlay or second asphalt tile.
    model=json.loads((models.parent/'road_paint.json').read_text())
    model['elements']=model['elements'][:1]
    model['textures'].pop('paint')
    model['textures']['iron']='ballistic:block/street/manhole'
    def strip(x0,y0,x1,y1,material):
        if x0>=x1: return
        u,v,s,t=[p*16/top.width for p in (x0,y0,x1,y1)]
        model['elements'].append({'from':[u,0,v],'to':[s,16,t],
            'faces':{'up':{'texture':'#'+material,'uv':[u,v,s,t],'cullface':'up'}}})
    edge=top.getpixel((0,0))
    def margin(y):
        return next((x for x in range(top.width//2) if top.getpixel((x,y))!=edge),top.width//2)
    for inset,rows in groupby(range(top.height),margin):
        rows=list(rows)
        start,end=rows[0],rows[-1]+1
        if inset==top.width//2:
            strip(0,start,top.width,end,'road')
        else:
            strip(0,start,inset,end,'road')
            strip(inset,start,top.width-inset,end,'iron')
            strip(top.width-inset,start,top.width,end,'road')
    return model

for name in ['sidewalk','warning_tile','manhole']:
    stone=name in ['sidewalk','warning_tile']
    im=Image.new('RGB',(64,64),'#565653' if stone else '#4b4947')
    draw=ImageDraw.Draw(im)
    if name=='sidewalk':
        for row in range(4):
            for col in range(-1,2):
                x=col*32+(row%2)*16
                y=row*16
                draw.rounded_rectangle((x,y,x+30,y+14),2,'#b3afa1')
                draw.rounded_rectangle((x+1,y+1,x+30,y+14),2,rng.choice(['#97958c','#85867f','#a09b91','#95948a']))
                draw.line((x+2,y+14,x+28,y+14),'#706f69')
    elif stone:
        for x in [0,32]:
            for y in [0,32]:
                draw.rectangle((x,y,x+30,y+30),'#b99446')
                for u in [6,15,24]:
                    for v in [6,15,24]:
                        draw.ellipse((x+u-3,y+v-2,x+u+3,y+v+4),'#75562e')
                        draw.ellipse((x+u-3,y+v-3,x+u+3,y+v+2),'#deb85f')
    elif name=='manhole':
        for i,color in [(5,'#333231'),(6,'#73655a'),(9,'#262624'),(10,'#5c5750'),(11,'#373838'),(23,'#6d6252'),(24,'#383b3b')]:
            draw.ellipse((i,i,63-i,63-i),color)
        for i in range(14,54,5):
            for j in range(14,54,5):
                if 11<( (i-32)**2+(j-32)**2 )**.5<19:
                    draw.line((i-1,j+1,i+1,j-1),'#777369',2)
        for i in [13,46]: draw.rectangle((i,30,i+3,33),'#191a1b')
        draw.polygon([(26,35),(32,26),(38,35),(32,32)],fill='#8b8176')
    model=manhole_model(im) if name=='manhole' else {'parent':'minecraft:block/cube_bottom_top','textures':{
        'top':'ballistic:block/street/'+name,'side':'ballistic:block/building/fair_concrete',
        'bottom':'ballistic:block/asphalt'}}
    paint(name,im,10)
    write(models/(name+'.json'),model)
    write(assets/('blockstates/'+name+'.json'),{'variants':{'':{'model':'ballistic:block/street/'+name}}})

variants={}
parts=[]
elements=[]
materials={}
def box(mat,*coords,front=None):
    x,y,z,a,b,c=coords
    assert -16<=x<a<=32 and -16<=y<b<=32 and -16<=z<c<=32
    materials[mat]='ballistic:block/'+('street/' if (textures/(mat+'.png')).exists() else 'furniture/')+mat
    faces={d:{'texture':'#'+mat} for d in 'north east south west up down'.split()}
    if front:
        materials[front]='ballistic:block/street/'+front
        faces['north']={'texture':'#'+front,'uv':[0,0,16,16]}
    elements.append({'from':[x,y,z],'to':[a,b,c],'faces':faces})
def save(name,*hulls):
    # Same-facing, overlapping polygons at the same depth flicker as the view moves.
    planes={}
    for elem in elements:
        if 'rotation' in elem: continue
        for side in ('from','to'):
            for axis,plane in enumerate(elem[side]):
                group=planes.setdefault((side,axis,plane),[])
                for other in group:
                    assert any(elem['to'][k]<=other['from'][k] or other['to'][k]<=elem['from'][k]
                               for k in range(3) if k!=axis), (name,'overlapping faces',side,axis,plane)
                group.append(elem)
    parts.append(name.upper()+'('+','.join(str(v) for b in hulls for v in b)+')')
    write(models/(name+'.json'),{'textures':{'particle':list(materials.values())[0],**materials},'elements':elements})
    for i,face in enumerate(['north','east','south','west']):
        variants['part='+name+',facing='+face]={'model':'ballistic:block/street/'+name,'y':i*90}
    materials.clear()
    elements.clear()

# The normal inventory tile remains compact. The world top uses the same
# 32 texels/metre projection as the masonry and the gap sampler.
import sys
import numpy as np
sys.path.insert(0,str(root.parents[1]/'blockbench'))
from gen_terrain import field
from gen_material_blends import fade
def sidewalk():
    seed=np.random.default_rng(7127)
    y,x=np.indices((256,256))
    row=y//8
    offset=(row%2)*8
    col=(x+offset)//16
    u,v=(x+offset)%16,y%8
    joint=(u==15)|(v==7)
    dist=np.minimum(np.minimum(u+1,15-u),np.minimum(v+1,7-v))
    shade=seed.normal(0,8,(32,16))[row,col%16]
    wet=field(5,21)+.52*field(11,22)+.25*field(32,23)
    grain=seed.normal(0,1,x.shape)
    age=field(8,62)+.4*field(29,31)+.28*grain
    chip=(dist<=1)&(age>1.1)
    joint|=chip
    tone=shade-10*wet+5*field(40,61)+grain*5
    tone+=np.where((u==0)|(v==0),13,0)-np.where((u==14)|(v==6),10,0)
    tone=np.where(joint,-60+grain*6,tone)
    base=np.array([147,143,131])+tone[...,None]
    moss=np.clip(wet-.23*dist+.17*grain+.15,0,1)*.78
    rgb=np.clip(base*(1-moss[...,None])+np.array([72,84,48])*moss[...,None],0,255).astype('uint8')
    path=assets/'textures/block/building/sidewalk.png'
    Image.fromarray(rgb).save(path)
    layers=[np.dstack([rgb,fade(axis,False)]) for axis in [0,1]]
    Image.fromarray(np.concatenate(layers,axis=1)).save(assets/'textures/block/blend/building/sidewalk.png')
sidewalk()

# Recessed lenses, visor hoods, and a separate pedestrian signal.
box('steel',6.5,0,6.5,9.5,16,9.5)
save('pole',(6,0,6,10,16,10))
box('steel',6.5,2,6.5,9.5,16,9.5)
box('black',5,0,5,11,2,11)
box('amber',6.4,9,6.4,9.6,11,9.6)
save('pole_base',(5,0,5,11,2,11),(6,2,6,10,16,10))
for name,start in [('arm',0),('elbow',7)]:
    if start: box('steel',6.5,0,6.5,9.5,10,9.5)
    box('steel',9 if start else start,7,7,16,9,9)
    box('black',7,6.8,6.8,9,9.2,9.2)
    save(name,(start,7,7,16,9,9),*([(6,0,6,10,9,10)] if start else []))
box('steel',0,7,7,13,9,9)
box('black',0,3,4,16,12,7)
for x,m in zip([3,8,13],['vermilion','amber','jade']):
    box('rubber',x-2,5,3,x+2,10,4)
    box(m,x-1.6,5.9,2.8,x+1.6,9.1,3)
    box('black',x-2,10,.4,x+2,10.6,4.2)
    for i in [-2,1.6]: box('black',x+i,8,1,x+i+.4,10,3)
save('signal',(0,3,2,16,12,9))
box('steel',6.5,0,6.5,9.5,16,9.5)
box('black',5,2,3,11,14,6.5)
for y,m in [(4,'jade'),(10,'vermilion')]:
    box(m,6,y,2.8,10,y+2,3)
    box('rubber',5,y+2,1,11,y+2.5,3)
save('pedestrian',(5,0,3,11,16,10))
for post in [True,False]:
    if post:
        box('steel',6,1,9,10,13,11)
        box('black',5,0,8,11,1,12)
    box('chrome',0,6,7,16,13,9)
    for y in [6,11]: box('steel',0,y,6,16,y+1.9,7)
    if post:
        box('amber',6,13,8,10,15,10)
        box('black',7,9,6.5,9,10,7)
    save('rail_post' if post else 'rail',(0,6,6,16,13,9),*([(6,0,9,10,14,11)] if post else []))
box('black',4,0,4,12,1,12)
box('vermilion',5,1,5,11,12,11)
for y in [2,10]: box('rust',4.5,y,4.5,11.5,y+1,11.5)
box('vermilion',1.5,5,6,14.5,9,10)
for x in [1,13]: box('brass',x,4.5,5.5,x+2,9.5,10.5)
box('vermilion',6,12,6,10,13,10)
box('brass',7,13,7,9,14,9)
save('hydrant',(4,0,4,12,13,12),(1,5,5,15,10,11))
box('wood',6,0,6,10,16,10)
box('steel',1,1,2,15,2,6)
box('denim',2,2,1,14,12,6)
for x in range(3,14,2): box('steel',x,3,.25,x+.6,11,1)
box('steel',1.5,12,.5,14.5,12.8,6.5)
for x in [4,12]:
    box('ceramic',x-1,12.8,3,x+1,15,5)
    box('black',x-.6,15,3.4,x+.6,16,4.6)
save('transformer',(6,0,6,10,16,10),(1,1,1,15,13,7))
# Five-bay bus shelter, continuous gutter, cantilevered roof, bench and route panel.
for name in ['shelter_support','bench','shelter_back','timetable','roof','stop_roof']:
    if name=='shelter_support':
        box('navy',6,0,11,10,16,15)
        box('steel',6.5,0,3,9.5,16,6)
        box('jade',6,6,6,10,8,11)
        save(name,(6,0,3,10,16,15))
    elif name=='bench':
        for y in [0,4]: box('steel',6,y,5,10,y+4,10)
        for z in [2,5.5,9]: box('wood',0,8,z,16,9,z+3.2)
        for y in [9,12.5]: box('wood',0,y,12,16,y+3,13)
        save(name,(0,0,2,16,9,13),(0,9,12,16,16,14))
    elif name in ['roof','stop_roof']:
        box('steel',0,12,-5,16,14,16)
        box('navy',0,10,-6,16,14,-5)
        box('jade',0,13,-6.15,16,14,-6)
        if name=='stop_roof':
            for z in [3,11]: box('navy',6,0,z,10,12,z+3)
        save(name,(0,11,0,16,14,16),*([(6,0,3,10,12,15)] if name=='stop_roof' else []))
    else:
        box('navy',0,0,12,16,1,14)
        box('navy',0,15,12,16,16,14)
        if name=='timetable':
            box('porcelain',0,1,12,16,15,14)
            box('jade',0,12,11.7,16,15,12)
            for x in [2,7,12]:
                box('navy',x,3,11.6,x+.5,11,12)
                for y in [3,6,9]: box('vermilion',x-.4,y,11.5,x+.9,y+1,11.6)
            save(name,(0,0,12,16,16,14))
        else:
            for x in [3,11]: box('steel',x,1,12.5,x+1,15,13.5)
            save(name,(0,0,12,16,16,14))

# Special equipment. All machines face north in model space.
for name,finish in [('atm','navy'),('dispenser','vermilion'),('parcel_box','vermilion'),('kiosk','jade')]:
    box('black',2,0,4,14,1,14)
    box(finish,2,1,4,14,15,14)
    box('steel',2,15,4,14,16,14)
    if name=='parcel_box':
        box('black',3,11,3,13,12,4)
        box('porcelain',4,5,3.8,12,9,4)
        box('brass',7,2,3,9,3,4)
    else:
        box('black',3,9,3.5,13,14,4)
        box('screen',4,10,3.4,12,13,3.5)
        box('steel',3,7,1.8,13,8,4)
        for x in [5,7,9]: box('black',x,8,2,x+1,8.25,3)
        box('black',4,4,3.7,12,5,4)
        if name=='dispenser':
            box('black',14,1,7,16,2,9)
            box('rubber',15,2,7,16,14,9)
            box('amber',14,12,7,15,15,9)
    save(name,(2,0,4,14,16,14),(3,7,2,13,9,4))
box('porcelain',1,0,1,15,15,15)
box('steel',1,12,.5,15,14.5,1)
box('screen',2,12.5,.3,7,14,.5)
for y,a in [(2,5),(3,4),(4,3),(9,4),(10,5)]:
    box('black',a,y,.5,16-a,9 if y==4 else y+1,1)
box('denim',5,4,.25,11,9,.5)
save('washer',(1,0,1,15,15,15))
box('chrome',3,0,3,13,1,13)
box('steel',7,1,7,9,6,9)
box('leather',3,6,3,13,8,13)
box('leather',3,8,11,13,15,13)
for x in [2,12]:
    box('steel',x,8,5,x+2,10,7)
    box('leather',x,10,4,x+2,11,11)
save('barber_chair',(2,0,3,14,9,13),(3,9,11,13,15,13))
box('oak',0,0,10,16,9,16)
box('steel',1,9,13,15,16,16)
box('denim',2,9.4,12.8,14,15.5,13)
save('vanity',(0,0,10,16,9,16),(1,9,13,15,16,16))
# A continuous worktop at y=16 supports the entire tray above it.
box('black',.5,0,1,15.5,1,15)
box('wood',0,1,1,16,14,15)
for x in [0,8]:
    box('oak',x+.25,1.5,.5,x+7.75,13.5,1)
    box('brass',x+2,11,.25,x+6,11.5,.5)
box('enamel',0,14,0,16,16,16)
save('coffee_counter',(0,0,0,16,16,16))

# Twin group espresso machine. Upper housing rests on the rear boiler cover.
box('steel',1,0,2,15,1,14)
box('grate',2,1,2.5,14,1.4,9)
box('black',1.5,1,9,14.5,6.5,13.5)
box('vermilion',1,6.5,2,15,10,14)
box('chrome',1.5,6.9,1.75,14.5,9.6,2)
# Customer side: a brushed back panel with two vent banks and a brass badge.
box('steel',2,1.5,13.5,14,6,13.75)
for x in [3,10]:
    for y in [2.3,3.5,4.7]:
        box('ink',x,y,13.75,x+3,y+.5,14)
box('chrome',1,9.4,14,15,9.9,14.25)
box('brass',6,7.3,14,10,8.8,14.25)
box('steel',1.5,10,2.5,14.5,10.5,13.5)
for x in [4.5,11.5]:
    for i in [-1,0,1]:
        box('black',x+i-.32,8,1.5,x+i+.32,8.8,1.75)
    box('chrome',x-1.5,5.75,4,x+1.5,6.5,7)
    box('black',x-.45,5.85,1,x+.45,6.4,4)
    box('chrome',x-.35,5,5,x+.35,5.75,6)
    box('porcelain',x-1.4,1.4,4,x+1.4,3.9,7)
    box('ink',x-1,3.9,4.4,x+1,4,6.6)
    box('porcelain',x+1.4,2,4.8,x+2.2,3.5,6.2)
for x in [3,6.5,10]:
    box('porcelain',x,10.5,8,x+2.5,12.5,10.5)
    box('porcelain',x+.3,12.5,8.3,x+2.2,12.8,10.2)
save('espresso',(1,0,2,15,1.5,14),(1.5,1.5,9,14.5,6.5,13.5),(1,6.5,2,15,10.5,14))

box('wood',2,0,3,14,1,13)
box('oak',3,1,4,13,12,12)
box('wood',1,12,2,15,13,14)
box('brass',4,8,3.7,12,8.5,4)
box('paper',5,13,5,12,13.2,12)
box('steel',3,13,5,4,15,6)
box('rubber',2.75,15,4.75,4.25,16,9)
save('lectern',(2,0,3,14,13,13))
box('ink',2,0,3,14,15,13)
box('grate',2.5,.5,2.75,13.5,14.5,3)
for y,d in [(5,3),(12,1.75)]:
    box('black',8-d,y-d,2.5,8+d,y+d,2.75)
    box('steel',7,y-1,2.3,9,y+1,2.5)
save('pa_speaker',(2,0,2,14,15,13))
for name,mat in [('stall','vermilion'),('awning','jade'),('canopy','amber')]:
    for x in range(0,16,4):
        color=mat if x%8==0 else 'porcelain'
        box(color,x,12,0,x+4,15,16)
        box(color,x,8,0,x+4,12,2)
    save(name,(0,12,0,16,15,16),(0,8,0,16,12,2))
for name,mat in [('locker_grid','navy'),('medicine','jade'),('safe','cement'),('toy_shelf','amber')]:
    box(mat,1,0,4,15,16,15)
    if name=='safe':
        box('steel',2,1,3,14,15,4)
        box('black',6,5,2,10,11,3)
        box('chrome',4,7,1,12,9,2)
    else:
        for x in [2,8.5]:
            for y in [1,6,11]:
                box('porcelain',x,y,3,x+5.5,y+4,4)
                box(rng.choice(['rose','navy','jade']) if name=='toy_shelf' else mat,x+1,y+2,2.7,x+4,y+3,3)
    save(name,(1,0,3,15,16,15))
box('black',1,0,1,15,1,15)
box('porcelain',2,1,2,14,4,14)
box('vermilion',3,4,3,13,5,13)
save('mat',(1,0,1,15,5,15))
for name,mat in [('shutter','steel'),('blast_door','sage')]:
    for seam in range(4,17,4): box('black',0,seam-.4,7,16,seam,9)
    for y in range(0,16,4): box(mat,0,y,6,16,y+3.6,10)
    if name=='blast_door':
        for x in [2,12]: box('rust',x,0,5,x+2,16,6)
        box('amber',5,7,5,11,9,6)
    save(name,(0,0,6,16,16,10))

for name,mat in [('pump_base','vermilion'),('machine_base','navy')]:
    box('black',1,0,3,15,2,15)
    box(mat,2,2,4,14,16,14)
    box('steel',3,3,3.6,13,13,4)
    for y in range(5,12,2): box('black',4,y,3.5,12,y+.4,3.6)
    if name=='pump_base':
        box('rubber',14,2,7,16,4,9)
        box('rubber',15,4,7,16,16,9)
    save(name,(1,0,3,15,16,15))
for color,name in [('jade','rx_cross'),('vermilion','aid_cross')]:
    box('steel',7,7,7,9,9,16)
    box('porcelain',.5,.5,4,15.5,15.5,7)
    box(color,6,2,3,10,14,4)
    for x in [2,10]: box(color,x,6,3,x+4,10,4)
    save(name)
box('steel',7,7,9,9,9,16)
for y in [1,13]: box('chrome',5,y,4,11,y+2,10)
for i in range(5): box(['navy','porcelain','vermilion','porcelain','navy'][i],6,3+2*i,5,10,5+2*i,9)
save('barber_pole')
for y in [0,3,6,9,12,15]: box('black',0,y,7,16,y+1,9)
for x in [1,13]: box('steel',x,0,6,x+2,16,7)
save('cell_bars',(0,0,6,16,16,9))
# A single fascia spans three blocks, fixed to the lintel behind it.
names="""convenience 편의점 MART jade
supermarket 한빛슈퍼 SUPERMARKET vermilion
restaurant 백반식당 KITCHEN vermilion
cafe 모퉁이커피 COFFEE navy
pharmacy 온누리약국 PHARMACY jade
bank 새봄은행 BANK navy
laundry 세탁소 LAUNDRY denim
salon 다온미용실 HAIR rose
fuel 주유소 OIL amber
bazaar 중앙시장 MARKET vermilion
police 경찰서 POLICE navy
station 파출소 POLICE navy
fire 소방서 FIRE vermilion
civic 주민센터 COMMUNITY denim
hall 마을회관 HALL jade
senior 경로당 SENIOR jade
post 우체국 POST vermilion
nursery 어린이집 KIDS rose
library 도서관 LIBRARY navy
clinic 보건소 HEALTH jade
wc 공중화장실 RESTROOM denim
refuge 대피소 SHELTER navy
parking 공영주차장 PARKING navy
bus 버스정류장 BUS jade
hospital 종합병원 HOSPITAL jade
school 초등학교 SCHOOL navy
depot 물류창고 STORAGE denim
villa 한빛빌라 VILLA denim"""
font=os.environ.get('KOREAN_FONT','C:/Windows/Fonts/malgunbd.ttf')
# The trestle reaches a continuous eave beam. Rafters and fabric share
# one slope so adjacent rotated panels meet at matching world edges.
import math
def slope(mat,x,y,z,width,thickness,run):
    length=run/math.cos(math.pi/8)
    box(mat,x,y-thickness/2,z-length/2,x+width,y+thickness/2,z+length/2)
    elements[-1]['rotation']={'axis':'x','angle':-22.5,'origin':[x+width/2,y,z]}
for tier in ['foot','post','collar']:
    box('steel',6.5,6 if tier=='foot' else 0,6.5,9.5,13 if tier=='collar' else 16,9.5)
    if tier=='foot':
        box('cement',5,0,5,11,2,11)
        box('rust',6,2,6,10,6,10)
    if tier=='collar':
        box('black',6,13,6,10,15,10)
        box('steel',5,15,5,11,16,11)
    save('tent_'+tier,(6,0,6,10,16,10))
for tint in ['vermilion','jade','amber','navy']:
    for index in range(3):
        y=1.5+(8+16*index)*math.tan(math.pi/8)
        for x,w,mat in [(0,3,tint),(3,3,'linen'),(6,4,tint),(10,3,'linen'),(13,3,tint)]:
            slope(mat,x,y,8,w,1.1,16.03)
            if index==0: box(mat,x,-2,0,x+w,1.6,.7)
        slope('steel',7,y-1.28,8,2,1.6,16.03)
        if index==0: box('steel',0,0,6.5,16,3.9,9.5)
        if index==2: box('steel',0,17.7,14.5,16,19.75,16)
        save('tent_'+tint+'_'+str(index),*[(0,y-3+(z-8)*math.tan(math.pi/8),z,16,y+1+(z-4)*math.tan(math.pi/8),z+4) for z in range(0,16,4)])
# Individual crates and crates of ice on trestles.
for name in ['fruit','vegetables','fish','loaves','empty_crate']:
    if name!='empty_crate':
        for x in [1,13]:
            for z in [2,12]: box('wood',x,0,z,x+2,8,z+2)
        box('oak',0,8,1,16,9,15)
    y=0 if name=='empty_crate' else 9
    box('wood',1,y,1,15,y+1,15)
    for z in [1,14]: box('oak',1,y+1,z,15,y+3.5,z+1)
    for x in [1,14]: box('wood',x,y+1,2,x+1,y+3.5,14)
    if name=='fish':
        box('porcelain',2,y+1,2,14,y+3,14)
        for z in [3,7,11]:
            box('denim',3,y+3,z,11,y+4.2,z+2)
            box('chrome',11,y+3,z-.5,13,y+4,z+2.5)
            box('black',3.5,y+4.2,z+.5,4,y+4.4,z+1)
    if name=='loaves':
        for x in [2.5,6.5,10.5]:
            box('amber',x,y+1,3,x+3,y+4.7,13)
            for z in [4,7,10]: box('linen',x+.5,y+4.7,z,x+2.5,y+4.9,z+.5)
    if name in ['fruit','vegetables']:
        for x in [2.5,6.5,10.5]:
            for z in [2.5,6.5,10.5]:
                h=y+rng.uniform(3.8,5.1)
                m=rng.choice(['amber','vermilion','vermilion']) if name=='fruit' else rng.choice(['jade','sage'])
                box(m,x,y+1,z,x+3,h,z+3)
                box('sage',x+1,h,z+1,x+2,h+.5,z+2)
    save(name,(1,0,1,15,y+3.5,15))
for name,label,tint in [('fruit','과일','#943c2d'),('vegetables','채소','#316253'),('fish','수산','#22405e'),('loaves','빵집','#835320')]:
    im=Image.new('RGB',(96,40),tint)
    d=ImageDraw.Draw(im)
    d.rectangle((1,1,94,38),outline='#d3bb8d')
    d.text((48,18),label,font=ImageFont.truetype(font,26),anchor='mm',fill='#fff5da')
    paint('label_'+name,im)
    for x in [3,12]: box('steel',x,12,7,x+.8,16,8)
    box('wood',-1,5,6,17,12,9,front='label_'+name)
    save('board_'+name)

for line in names.splitlines():
    name,label,sub,mat=line.split()
    im=Image.new('RGB',(192,64),{'jade':'#225950','navy':'#203957','rose':'#8c4553','denim':'#365665',
                                  'amber':'#895319','vermilion':'#842f22'}[mat])
    d=ImageDraw.Draw(im)
    d.rectangle((2,2,189,61),outline='#c9bf99',width=1)
    d.text((96,22),label,font=ImageFont.truetype(font,28),anchor='mm',fill='#fff5da')
    d.text((96,48),' '.join(sub),font=ImageFont.truetype(font,11),anchor='mm',fill='#edca87')
    paint(name,im,6)
    if name=='bus':
        box('steel',0,12,-5,16,14,16)
        box('navy',-8,7,-6.5,24,15,-5,front=name)
        save('sign_bus',(0,11,0,16,14,16))
    else:
        for x in [-4,17]: box('black',x,6,8,x+3,10,16)
        box('steel',-16,1,6,32,15,8,front=name)
        save('sign_'+name)
write(assets/'blockstates/street_fixture.json',{'variants':variants})
lines={}
for village,p in [(False,22),(True,18)]:
    for n in range(1,p):
        for axis in ['x','z']:
            turn=90 if axis=='z' else 0
            if n==1: turn+=180
            model='cable_end' if n in [1,p-1] else 'cable'
            lines[f'axis={axis},short_span={str(village).lower()},position={n}']={'model':'ballistic:block/remnants/'+model,'y':turn}
for n in range(18,22):
    for axis in ['x','z']:
        lines[f'axis={axis},short_span=true,position={n}']=lines[f'axis={axis},short_span=false,position={n}']
write(assets/'blockstates/utility_line.json',{'variants':lines})
source="""package com.ballistic;

import net.minecraft.util.StringRepresentable;
import java.util.Locale;

// Generated by tools/make_streets.py together with the block geometry.
public enum StreetPart implements StringRepresentable {
\t"""+',\n\t'.join(parts)+""";

\tfinal double[] hulls;
\tStreetPart(double... hulls) { this.hulls=hulls; }
\t@Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
}
"""
(root/'java/com/ballistic/StreetPart.java').write_text(source,encoding='utf8')
