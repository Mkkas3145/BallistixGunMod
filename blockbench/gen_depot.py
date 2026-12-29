"""Build the mod's wayfinding panels and blockstate variants."""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont
import json
from random import Random

assets = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/ballistic'
boards = [
    ('market','중앙 교역소','CENTRAL EXCHANGE','07','205856'),
    ('armory','무기 상점','ARMORY','01','49563c'),
    ('food','식료품점','PROVISIONS','02','995125'),
    ('clinic','의약품','MEDICAL SUPPLIES','+','913c34'),
    ('tools','공구 상점','TOOLS & PARTS','04','36516a'),
    ('lodging','생활관','RESIDENTS','B','4d675e'),
    ('repair','정비소','MOTOR POOL','A','a6622b'),
    ('sealed','출입 금지','GATE SEALED','!!','883d30'),
    ('base','군사 통제구역','RESTRICTED AREA','17','433e32'),
    ('hq','지휘 본부','COMMAND','HQ','384640'),
    ('barracks','병영','BARRACKS','B','4b5339'),
    ('hangar','격납고','HANGAR','H','404c51'),
    ('storage','군수 창고','LOGISTICS','L','52543b'),
    ('range','야외 사격장','FIRING RANGE','R','965023'),
    ('course','장애물 코스','TRAINING COURSE','T','2e6065'),
    ('flight','헬기 착륙장','FLIGHT LINE','H','355663'),
    ('garden','휴게 정원','GARDEN','C','496446'),
    ('short_lane','10 m','SHORT RANGE','1','385c53'),
    ('mid_lane','25 m','MID RANGE','2','4b5668'),
    ('long_lane','50 m','LONG RANGE','3','774335'),
]

def save(path, value):
    (assets/path).write_text(json.dumps(value,separators=(',',':'))+'\n', encoding='utf8')

folder=assets/'textures/block/depot'
folder.mkdir(exist_ok=True)
(assets/'models/block/depot').mkdir(exist_ok=True)
variants={}
rng=Random(734)
for name,ko,en,tag,color in boards:
    img=Image.new('RGB',(320,64),'#'+color)
    g=ImageDraw.Draw(img)
    cream='#f5eaca'
    g.rectangle((1,1,318,62),outline='#262f2a',width=2)
    g.rectangle((4,4,315,59),outline=cream)
    g.rectangle((8,8,59,55),fill=cream)
    def label(x,y,string,font,size,ink):
        f=ImageFont.truetype('C:/Windows/Fonts/'+font+'.ttf',size)
        a,b,c,d=g.textbbox((0,0),string,font=f)
        g.text((x-(a+c)/2,y-(b+d)/2),string,font=f,fill=ink)
    label(34,32,tag,'arialbd',31,'#'+color)
    label(189,24,ko,'malgunbd',31,cream)
    label(189,49,' '.join(en),'arialbd',11,cream)
    for x in (5,314):
        for y in (5,58):
            g.ellipse((x-2,y-2,x+2,y+2),fill='#292920')
            g.ellipse((x-1,y-1,x+1,y+1),fill='#a79d80')
    for x in range(320):
        for y in range(64):
            wear=rng.randrange(-9,9) - (rng.randrange(40,75) if rng.random()<.008 else 0)
            img.putpixel((x,y),tuple(v+wear for v in img.getpixel((x,y))))
    for i in range(5):
        part=f'{name}_{i}'
        img.crop((64*i,0,64*i+64,64)).save(folder/(part+'.png'))
        path='ballistic:block/depot/'+part
        # Sample two units of steel on the two-unit rim. Keep front art at 1:1.
        faces={side:{'texture':'#art' if side=='north' else '#metal','uv':uv}
               for side,uv in dict(up=[0,7,16,9],down=[0,7,16,9],east=[7,0,9,16],
                                   west=[7,0,9,16],north=[0,0,16,16],south=[0,0,16,16]).items()}
        save('models/block/depot/'+part+'.json',{'textures':{'particle':'#metal','art':path,
             'metal':'ballistic:block/olive_steel'},'elements':[{'from':[0,0,14],'to':[16,16,16],'faces':faces}]})
        for n,direction in enumerate(('north','east','south','west')):
            variants[f'board={name},facing={direction},panel={i}']={'model':path,'y':90*n}
save('blockstates/depot_sign.json',{'variants':variants})

# Fixtures used exclusively by the maintained depot.
def fixture(name,model):
    save('models/block/'+name+'.json',model)
    save('blockstates/'+name+'.json',{'variants':{'':{'model':'ballistic:block/'+name}}})

def cube(name,img):
    img.save(folder.parent/(name+'.png'))
    fixture(name,dict(parent='minecraft:block/cube_all',textures={'all':'ballistic:block/'+name}))

img=Image.new('RGB',(32,32))
for y in range(32):
    for x in range(32):
        n=rng.randrange(-9,10)
        img.putpixel((x,y),(223+n,158+n,52+n))
cube('safety_yellow',img)
save('blockstates/yellow_road_paint.json',{'variants':{'':{'model':'ballistic:block/safety_yellow'}}})
img=Image.new('RGB',(64,64),'#383933')
g=ImageDraw.Draw(img)
g.rectangle((1,1,62,62),fill='#eee1bc')
for radius in range(29,0,-3):
    g.ellipse((32-radius,32-radius,31+radius,31+radius),outline='#534b43',
              fill='#c8361c' if radius<8 else '#262b2c' if radius<20 else '#eee1bc')
g.ellipse((30,30,33,33),fill='#fff6c9')
cube('range_target',img)
img=Image.new('RGB',(32,32),'#232d30')
g=ImageDraw.Draw(img)
g.rectangle((1,1,30,30),outline='#555957')
g.rectangle((3,3,28,28),fill='#edb565')
g.rectangle((4,4,27,27),fill='#fff5cf')
for i in (9,15,21): g.rectangle((3,i,28,i+1),fill='#796953')
cube('depot_light',img)
fixture('depot_boundary',{'textures':{'particle':'ballistic:block/olive_steel'}})
def frame(name,boxes):
    parts=[{'from':a,'to':b,'faces':{d:{'texture':'#metal'} for d in ('east','west','up','down','north','south')}} for a,b in boxes]
    fixture(name,{'textures':{'metal':'ballistic:block/olive_steel','particle':'#metal'},'elements':parts})

frame('depot_skylight',[([x,0,0],[x+1,16,16]) for x in [0,15]]+
      [([1,0,z],[15,16,z+1]) for z in [0,15]]+[([7,14,1],[9,16,15])])
def iron_ladder():
    # One metre module. Keep the front flush with LadderBlock's three-pixel depth.
    rng=Random(987)
    sheet=Image.new('RGB',(64,64))
    for y in range(64):
        for x in range(64):
            if x<16:
                v=[64,146,105,99,101,94,87,53][x%8]
                if x>=8: v-=24
            else:
                v=[178,140,122,86,61,48,81,95][y%8]
                if x<20 or x>=60: v-=34
            v+=rng.randint(-10,10)
            color=(v-8,v,v+3)
            if rng.random()<.024 and (x<16 or x<21 or x>=59):
                color=(114,78,54)
            sheet.putpixel((x,y),color)
    sheet.save(folder/'ladder_steel.png')
    parts=[]
    def piece(lo,hi,uv,skip=()):
        faces={d:{'texture':'#metal','uv':uv} for d in ('east','west','up','down','north','south') if d not in skip}
        parts.append({'from':lo,'to':hi,'faces':faces})
    for x in (2,14):
        piece([x-1,0,13.25],[x+1,16,14.75],[0,0,2,16])
        piece([x-1.5,6.5,15.5],[x+1.5,9.5,16],[2,0,4,3],['south'])
        piece([x-.75,7,14.75],[x+.75,9,15.5],[2,3,4,5],['north','south'])
        piece([x-.5,7.5,13],[x+.5,8.5,13.25],[4,0,5,1],['south'])
    for y in (2,6,10,14):
        piece([3,y-.625,13.375],[13,y+.625,14.625],[4,y-2,16,y-.75],['east','west'])
    fixture('depot_ladder',{'textures':{'metal':'ballistic:block/depot/ladder_steel','particle':'#metal'},'elements':parts})
iron_ladder()
save('blockstates/depot_ladder.json',{'variants':{'facing='+d:{'model':'ballistic:block/depot_ladder','y':90*i}
      for i,d in enumerate(('north','east','south','west'))}})
save('../../data/minecraft/tags/block/climbable.json',{'replace':False,'values':['ballistic:depot_ladder']})

def beacon():
    parts=[]
    def panel(lo,hi,key):
        faces={d:dict(texture=key) for d in ('north','south','west','east','down','up')}
        parts.append({'from':lo,'to':hi,'faces':faces})
    panel([5,0,5],[11,3,11],'#body')
    panel([2,3,2],[14,4,14],'#body')
    panel([3,4,3],[13,11,13],'#bulb')
    for x in (2,13):
        for z in (2,13): panel([x,4,z],[x+1,11,z+1],'#body')
    panel([1,11,1],[15,12,15],'#body')
    panel([3,12,3],[13,13,13],'#body')
    fixture('depot_beacon',dict(textures=dict(particle='#body',body='ballistic:block/olive_steel',
            bulb='ballistic:block/depot_light'),elements=parts))
beacon()

# Steel bars and hardware use the same metal finishes as the furniture.
def metalwork():
    parts=[]
    def box(material,lo,hi,rotation=None,skip=()):
        faces={d:{'texture':'#'+material} for d in ('north','south','east','west','up','down') if d not in skip}
        part={'from':lo,'to':hi,'faces':faces}
        if rotation:
            axis,angle,origin=rotation
            part['rotation']=dict(axis=axis,angle=angle,origin=origin)
        parts.append(part)

    def model(name):
        keys={f['texture'][1:] for part in parts for f in part['faces'].values()}
        textures={k:'ballistic:block/furniture/'+k for k in sorted(keys)}
        textures['particle']='ballistic:block/furniture/steel'
        save('models/block/'+name+'.json',dict(textures=textures,elements=parts))
        parts.clear()

    box('panel',[7,1,7],[9,15,9])
    box('steel',[6.5,0,6.5],[9.5,1,9.5])
    box('steel',[6.75,15,6.75],[9.25,16,9.25])
    model('steel_post')
    for y in (1.5,13):
        box('panel',[7.25,y,0],[8.75,y+1.5,7],skip=('north','south'))
    for z in (1.5,5):
        box('steel',[7.5,3,z],[8.5,13,z+1],skip=('up','down'))
    model('steel_rail')
    rails=[{'apply':{'model':'ballistic:block/steel_post'}}]
    for i,d in enumerate(('north','east','south','west')):
        rails.append({'when':{d:'true'},'apply':{'model':'ballistic:block/steel_rail','y':90*i}})
    save('blockstates/steel_bars.json',{'multipart':rails})

    variants={}
    def fitting(name):
        model('depot_'+name)
        variants['part='+name]={'model':'ballistic:block/depot_'+name}

    # Four pairs of faces form an octagon. Only the two axial ends are hidden.
    def tube(radius,y0,y1,material):
        w=round(radius*(2**.5-1),5)
        for angle in (0,45):
            rot=('y',angle,[8,8,8]) if angle else None
            box(material,[8-w,y0,8-radius],[8+w,y1,8+radius],rot,('east','west','up','down'))
            box(material,[8-radius,y0,8-w],[8+radius,y1,8+w],rot,('north','south','up','down'))

    for name in ('pipe','flange','valve'):
        tube(3,0,16,'steel')
        if name=='flange':
            for y in (6,8):
                box('panel',[4,y,4],[12,y+1.5,12])
            box('rubber',[4.25,7.5,4.25],[11.75,8,11.75])
            for x in (4.5,10.5):
                for z in (4.5,10.5):
                    box('chrome',[x,5.5,z],[x+1,10,z+1])
        if name=='valve':
            box('panel',[4,5,4],[12,11,12])
            box('brass',[6,6,12],[10,10,13])
            box('steel',[7,7,13],[9,9,16])
            for a in (0,45):
                rot=('z',a,[8,8,15]) if a else None
                for offset in (3,12):
                    box('signal',[6,offset,14],[10,offset+1,15.5],rot)
                    box('signal',[offset,6,14],[offset+1,10,15.5],rot)
            for k in (4,9):
                box('signal',[7.5,k,14.25],[8.5,k+3,15.25])
                box('signal',[k,7.5,14.25],[k+3,8.5,15.25])
        fitting(name)

    # The two rods lie just off the east face, with brackets anchored in the doors.
    for row,name in enumerate(('lock_bottom','lock_handle','lock_top')):
        box('black',[0,0,7.75],[.25,16,8.25])
        for z in (3,13):
            box('steel',[.75,1 if row==0 else 0,z-.625],[2,15 if row==2 else 16,z+.625])
            for y in ((2,12),(10,),(2,12))[row]:
                box('panel',[0,y,z-1.5],[2.5,y+2,z+1.5])
                box('chrome',[2.5,y+.5,z-.5],[2.75,y+1.5,z+.5])
            if row==1:
                box('panel',[0,4,z-1],[3,6,z+1])
                box('chrome',[3,4.5,min(z,8+(z-8)*.25)],[4,5.5,max(z,8+(z-8)*.25)])
        fitting(name)
    box('steel',[7,0,7],[9,16,9])
    box('panel',[6.5,0,6.5],[9.5,1,9.5])
    fitting('mast')
    box('panel',[5,0,5],[11,2,11])
    box('signal',[5.5,2,5.5],[10.5,9,10.5])
    box('steel',[5,9,5],[11,10,11])
    fitting('mast_light')
    save('blockstates/depot_fitting.json',{'variants':variants})

metalwork()
