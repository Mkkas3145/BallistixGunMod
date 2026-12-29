"""Road wear, municipal finishes and salvage props for the highland settlements."""
import json
import numpy as np
from PIL import Image
from gen_timber import ASSET, DATA, TEX, write, loot

LABELS = {
    'cracked_asphalt': ('갈라진 아스팔트', 'Cracked Asphalt'),
    'road_paint': ('바랜 차선', 'Worn Road Marking'),
    'rusted_steel': ('녹슨 강판', 'Rusted Steel'),
    'olive_steel': ('국방색 강판', 'Olive Steel'),
    'red_panel': ('적색 외장 패널', 'Red Cladding'),
    'vent_grille': ('환기구', 'Vent Grille'),
    'hazard_barrier': ('경고 줄무늬 바리케이드', 'Hazard Barrier'),
    'dusty_glass': ('낡은 창유리', 'Weathered Glass'),
    'rubber_block': ('고무 블록', 'Rubber Block'),
}
BLENDED = ('asphalt','deep_rock','alpine_snow','bedrock','farmland','farmland_side','farmland_wet',
           'cracked_asphalt','rusted_steel','olive_steel','red_panel','rubber_block',
           'vent_grille','hazard_barrier_cement')


DIRECTIONS = ('north','east','south','west')
FACES = (*DIRECTIONS,'up','down')


def cracked_road(road):
    # A periodic, warped Voronoi field on the same 8x8 sheet used by terrain.
    from gen_terrain import field, UV, SIDE, PAD, SPAN, TILE
    rng = np.random.default_rng(381)
    grit = rng.normal(size=(SIDE,SIDE))
    def fracture(n, seed):
        sites = rng.uniform(.12,.88,(n,n,2))
        px,py = [n*(coord + (.011*field(10,i)+.006*field(29,i+1)+.003*field(91,i+2)))
                 for coord,i in zip(UV,(seed,seed+3))]
        first = second = np.full_like(px,np.inf)
        for dy in range(-1,2):
            for dx in range(-1,2):
                i,j = np.floor(px).astype(int)+dx,np.floor(py).astype(int)+dy
                a,b = sites[j%n,i%n].transpose(2,0,1)
                d = np.hypot(i+a-px,j+b-py)
                second = np.minimum(second,np.maximum(first,d))
                first = np.minimum(first,d)
        return (second-first)*SIDE/n
    main = fracture(6,538)
    branches = fracture(13,561)
    wear = .57*field(5,580)+.28*field(14,581)+.15*field(47,582)
    primary = np.clip((1.55+wear*1.6-main)*1.1,0,1)
    secondary = np.clip(1.1-branches,0,1)*np.clip(1.3-main/9+wear,0,1)
    cracks = np.maximum(primary,secondary*.84)
    lip = np.roll(cracks,1,axis=0)*(1-cracks)
    # Match the plain cube's top face. Terrain UVs run along Z then X.
    base = np.tile(np.asarray(road).swapaxes(0,1), (SIDE//TILE,SIDE//TILE,1))
    rgb = base + (lip*(16+grit*2))[...,None]
    rgb = rgb*(1-cracks[...,None])+np.array([24,23,22])*cracks[...,None]
    pixels = np.uint8(np.clip(rgb,0,255))
    Image.fromarray(np.pad(pixels,((PAD,PAD),(PAD,PAD),(0,0)),mode='wrap')).save(TEX/'cracked_asphalt.png')
    Image.fromarray(pixels[:TILE,:TILE]).save(TEX/'cracked_asphalt_particle.png')
    uv = [16*PAD/SPAN]*2+[16*(PAD+TILE)/SPAN]*2
    cube = {'from':[0,0,0],'to':[16,16,16],
            'faces':{d:dict(texture='#surface',uv=uv,cullface=d) for d in FACES}}
    ref = 'ballistic:block/cracked_asphalt'
    write(ASSET/'models/block/cracked_asphalt.json',dict(parent='minecraft:block/block',
          textures=dict(surface=ref,particle=ref+'_particle'),elements=[cube]))


def barrier_model():
    ref = 'ballistic:block/hazard_barrier'
    elements = []
    def piece(lo,hi,visible=FACES,angle=0,stripe=False):
        x,y,z = lo
        a,b,c = hi
        faces = {}
        for d in visible:
            paint = stripe and d in ('north','south')
            if d in ('up','down'):
                uv = [x,z,a,c]
            elif d in ('east','west'):
                uv = [z,16-b,c,16-y]
            else:
                uv = [x,16-b,a,16-y]
            faces[d] = dict(texture='#stripe' if paint else '#cement',uv=uv)
        part = {'from':lo,'to':hi,'faces':faces}
        if angle:
            part['rotation'] = dict(origin=[8,3,2 if angle>0 else 14],axis='x',angle=angle)
        elements.append(part)
    for a,b in ((0,2.5),(5,11),(13.5,16)):
        piece([a,0,2],[b,1.5,14],(*DIRECTIONS,'down'))
    piece([0,1.5,2],[16,3,14],(*DIRECTIONS,'down'))
    # The two 22.5 degree ramps rise just over six pixels and converge on a 7px cap.
    rise = 2.5/np.tan(np.pi/8)
    run = 2.5/np.sin(np.pi/8)
    piece([0,3,2],[16,3+run,4.72],('north','east','west'),22.5)
    piece([0,3,11.28],[16,3+run,14],('south','east','west'),-22.5)
    piece([.025,3,4.5],[15.975,3+rise,11.5],('west','east'))
    piece([0,3+rise,4.5],[16,16,11.5],(*DIRECTIONS,'up'),stripe=True)
    write(ASSET/'models/block/hazard_barrier.json',dict(parent='minecraft:block/block',
          textures=dict(stripe=ref,cement=ref+'_cement',particle=ref+'_cement'),elements=elements))
    write(ASSET/'blockstates/hazard_barrier.json',dict(variants={
          'facing='+d:dict(model=ref,y=i*90) for i,d in enumerate(DIRECTIONS)}))


def glass_models():
    # Two-pixel pane, cut from one UV plane. Only exposed end caps have trim.
    ref = 'ballistic:block/dusty_glass'
    parts = []
    def part(name,lo,hi,visible,when=None):
        x,_,z = lo
        a,_,c = hi
        faces = {}
        for d in visible:
            uv = {'north':[a,0,x,16],'south':[x,0,a,16],
                  'west':[z,0,c,16],'east':[c,0,z,16]}.get(d,[x,z,a,c])
            cap = d in ('up','down') or d==name or (not name and d in ('east','west'))
            faces[d] = dict(texture='#rim' if cap else '#glass',uv=uv)
            if cap:
                faces[d]['cullface'] = d
        suffix = '_'+name if name else ''
        write(ASSET/f'models/block/dusty_glass{suffix}.json',dict(parent='minecraft:block/block',
              textures=dict(particle=ref,glass=ref,rim=ref+'_rim'),
              elements=[{'from':lo,'to':hi,'faces':faces}]))
        if name:
            entry = dict(apply=dict(model=ref+suffix))
            if when:
                entry['when'] = when
            parts.append(entry)
    part('',[0,0,7],[16,16,9],FACES)
    part('core',[7,0,7],[9,16,9],('up','down'))
    for d,(x,z,a,c) in zip(DIRECTIONS,((7,0,9,7),(9,7,16,9),(7,9,9,16),(0,7,7,9))):
        sides = ('east','west') if a-x==2 else ('north','south')
        part(d,[x,0,z],[a,16,c],(*sides,d,'up','down'),{d:'true'})
        part(d+'_face',[7,0,7],[9,16,9],(d,),{d:'false'})
    write(ASSET/'blockstates/dusty_glass.json',dict(multipart=parts))


def markings(road, paint, wear):
    # A separate opaque paint sprite keeps even the smallest mip inside the stripe.
    pixels = np.where((wear < 1.75)[...,None], paint, np.asarray(road))
    Image.fromarray(pixels).save(TEX/'road_enamel.png')
    variants = {}
    for crossing, width in [(False,3),(True,7)]:
        for axis in ('z','x'):
            name = 'road_paint' + ('_crossing' if crossing else '') + ('_x' if axis=='x' else '')
            variants[f'axis={axis},crosswalk={str(crossing).lower()}'] = {'model':'ballistic:block/'+name}
            faces = {d:dict(texture='#road',uv=[0,0,16,16],cullface=d) for d in FACES if d!='up'}
            parts = [{'from':[0,0,0],'to':[16,16,16],'faces':faces}]
            a,b = 8-width/2,8+width/2
            for lo,hi,key in [(0,a,'#road'),(a,b,'#paint'),(b,16,'#road')]:
                x,z,u,v = (lo,0,hi,16) if axis=='z' else (0,lo,16,hi)
                top = dict(texture=key,uv=[x,z,u,v],cullface='up')
                parts.append({'from':[x,0,z],'to':[u,16,v],'faces':{'up':top}})
            write(ASSET/f'models/block/{name}.json',dict(parent='minecraft:block/block',elements=parts,
                  textures=dict(particle='#road',road='ballistic:block/asphalt',paint='ballistic:block/road_enamel')))
    write(ASSET/'blockstates/road_paint.json',dict(variants=variants))


def generate():
    rng = np.random.default_rng(1819)
    y,x = np.indices((32,32))
    def speckle(period):
        return rng.normal(size=(32//period,32//period)).repeat(period,0).repeat(period,1)
    n = speckle(1)
    wear = n*.4 + speckle(2)*.5 + speckle(4)*.63 + speckle(8)*.36
    edge = np.minimum.reduce([x,y,31-x,31-y])
    def tint(rgb,shade):
        return np.uint8(np.clip(np.array(rgb) + shade[...,None],0,255))
    def save(key, pixels):
        Image.fromarray(pixels).save(TEX/(key+'.png'))
    road = Image.open(TEX/'asphalt.png').convert('RGB')
    paint = tint((217,207,164),wear*10+n*8)

    for key,rgb in [('rusted_steel',(98,85,75)),('olive_steel',(79,87,65)),('red_panel',(149,54,39))]:
        panel = tint(rgb,wear*5+n*3+(edge==1)*14-(edge==0)*23)
        corrosion = wear + .6*(edge<3) > (0.5 if key=='rusted_steel' else 1.9)
        panel[corrosion] = tint((128,71,41),n*11)[corrosion]
        panel[np.isin(x,[3,28]) & np.isin(y,[3,28])] = [47,47,44]
        save(key,panel)
    save('vent_grille',tint((75,78,78),n*4+np.where(edge<=2,10,np.array([-34,19,-9,-43])[y%4])))
    save('rubber_block',tint((35,35,33),n*3+((y+np.abs(x-16)//3)%5==0)*-9))
    cement = tint((148,144,133),wear*6+n*7-5*np.maximum(0,y-24)+11*(y==0))
    save('hazard_barrier_cement',cement)
    barrier = cement.copy()
    band = (y>=2)&(y<=11)&(wear+n*.45<1.86)
    barrier[band] = tint((39,38,34),n*6)[band]
    mask = ((x+y)%16<8)&band
    barrier[mask] = tint((226,164,51),n*10)[mask]
    barrier[np.isin(x,[2,29])&np.isin(y,[1,12])] = [66,64,58]
    save('hazard_barrier',barrier)
    pane = tint((131,165,171),n*6)
    glare = (x+y)%32
    pane[glare==2] = [182,202,201]
    save('dusty_glass',np.dstack([pane,np.uint8((wear>1.9)|(glare==2)|(glare==6))*255]))
    save('dusty_glass_rim',tint((80,102,104),n*5))
    for name in LABELS:
        ref='ballistic:block/'+name
        write(ASSET/f'blockstates/{name}.json',{'variants':{'':{'model':ref}}})
        if name not in ('hazard_barrier','dusty_glass','cracked_asphalt'):
            write(ASSET/f'models/block/{name}.json',dict(parent='minecraft:block/cube_all',textures={'all':ref}))
        write(ASSET/f'items/{name}.json',dict(model=dict(type='minecraft:model',model=ref)))
        loot(name,'')
    markings(road,paint,wear+n*.4)
    cracked_road(road)
    barrier_model()
    glass_models()
    for i,locale in enumerate(['ko_kr','en_us']):
        path=ASSET/f'lang/{locale}.json'
        labels=json.loads(path.read_text('utf8'))
        labels.update({'block.ballistic.'+name:text[i] for name,text in LABELS.items()})
        for key, names in {'garage':('정비소','Garage'), 'relay':('중계소','Relay station'),
                           'farm':('농가','Farm'),'lodge':('산장','Lodge')}.items():
            labels['ballistic.highlands.'+key] = names[i]+' (X, Z)  (%s, %s)'
        labels['ballistic.highlands.cities']=['도시 (X, Z)  %s','Cities (X, Z)  %s'][i]
        labels['ballistic.highlands.villages']=['마을 (X, Z)  %s','Villages (X, Z)  %s'][i]
        path.write_text(json.dumps(labels,ensure_ascii=False,indent='\t')+'\n',encoding='utf8',newline='\n')
    path=DATA/'minecraft/tags/block/mineable/pickaxe.json'
    tag=json.loads(path.read_text())
    tag['values']=list(dict.fromkeys(tag['values']+['ballistic:'+name for name in LABELS]))
    write(path,tag)


if __name__=='__main__':
    generate()
