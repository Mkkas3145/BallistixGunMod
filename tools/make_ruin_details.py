"""Rebuild BALLISTIC's small, static prop models from local material references."""
import json
from pathlib import Path

assets = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/ballistic'
folder = assets / 'models/block/remnants'
folder.mkdir(parents=True, exist_ok=True)
variants = {}
elements = []
materials = {}
special = {'cast': 'building_icon/fair_concrete', 'oxide': 'rusted_steel',
           'bark': 'pine_bark', 'moss': 'mossy_soil_particle'}

def texture(name):
    return 'ballistic:block/' + special.get(name, 'furniture/' + name)

def box(mat, x, y, z, a, b, c, angle=0, axis='y'):
    materials[mat] = texture(mat)
    assert x < a and y < b and z < c
    element = {'from': [x,y,z], 'to': [a,b,c],
               'faces': {d:{'texture':'#'+mat} for d in 'north east south west down up'.split()}}
    if angle:
        element['rotation'] = {'axis':axis, 'angle':angle, 'origin':[(x+a)/2,(y+b)/2,(z+c)/2]}
    elements.append(element)

def save(name, particle='oxide'):
    model = {'textures': {'particle': texture(particle), **materials}, 'elements': elements}
    (folder / (name+'.json')).write_text(json.dumps(model,separators=(',',':'))+'\n')
    for turn, side in enumerate(('north','east','south','west')):
        variants[f'kind={name},facing={side}'] = {'model':'ballistic:block/remnants/'+name, 'y':turn*90}
    elements.clear()
    materials.clear()

# Mesh-only assets are baked by RuinMeshes, with shared particle materials.
for name in ['scrub','bramble','sapling','weeds','roots']:
    save(name,'moss')
for name in ['rebar','spall','slab']:
    save(name,'cast')
box('oxide',0,0,6.5,16,1.1,9.5)
box('steel',0,1.1,7,1,16,9)
box('oxide',15,1.1,7,16,16,9)
save('broken_pane')
save('debris','cast')

# Suitcase with inset bands, metal clasps and raised handle
box('leather',2,.45,4,14,9,11)
for x in [3,12]:
    box('ink',x,.27,3.85,x+1,9.18,11.15)
    box('brass',x-.14,6,3.65,x+1.14,7.5,3.84)
    box('rubber',x,0,5,x+1,1,10)
for x in [6,9]:
    box('brass',x,9,7,x+.8,10.5,8)
box('wood',6,10.5,7,9.8,11.2,8)
box('paper',7,3,3.89,10,5,4,-22.5,'z')
save('case','leather')
for x,z,w,h in [(1,5,7,9),(9,9,6,6),(8,1,5,5)]:
    box('rubber',x,0,z,x+w,h*.69,z+w,-22.5)
    box('ink',x+1,h*.69,z+1,x+w-1,h,z+w-1,-22.5)
    box('rubber',x+2,h,z+2,x+w-2,h+1.5,z+w-2,22.5)
box('paper',3,.05,1,6,.16,4,22.5)
save('refuse','rubber')
# Tapered shopping trolley with an open basket
for x in [3,12]:
    for z in [2,12]:
        box('rubber',x,0,z,x+1,2,z+2)
        box('steel',x+.23,2,z+.66,x+.77,4,z+1.34)
    box('steel',x,3,1,x+.78,3.76,14)
    box('steel',x,3.76,13,x+.78,14,13.8)
    for z in [2,5,8,11]:
        box('chrome',x+.2,6,z,x+.55,12,z+.38)
    for y in [7.5,9.5,12]:
        box('steel',x,y,1,x+.78,y+.39,13)
for z in [1,12.4]:
    for x in [5,7,9,11]:
        box('steel',x,6,z,x+.36,12,z+.4)
    for y in [7.5,9.5,12]:
        box('steel',3.8,y,z,12,y+.39,z+.48)
box('grate',3,5.35,1,12.8,6,13)
box('signal',2.5,14,13,13.4,15,14.4)
box('canvas',5,6,6,9,9,10,22.5)
save('cart','steel')
box('wood',3,0,7,13,9,8)
for x in [3,12]:
    for y in [.12,8]:
        box('oak',x,y,8,x+.85,y+.82,15)
    box('wood',x,0,1,x+.85,1,7)
box('leather',4.1,.25,1,11.9,1.4,6)
save('chair_down','wood')
box('sage',2,0,.5,14,1.4,15.5)
box('canvas',2.4,1.4,5,13.6,2.3,15.2)
box('linen',3,1.4,1,13,3.2,4.7)
box('teal',2.3,2.3,5,13.7,2.85,7)
box('leather',3,2.3,12,13,4.8,15,22.5,'x')
save('bedroll','canvas')

# Emergency wayfinding symbols
box('paper',2,1,15.6,14,15,15.98)
box('signal',2.2,12,15.48,13.8,14.7,15.59)
for y in [3,4.4,5.7]:
    box('ink',3,y,15.5,11+y%2,y+.41,15.59)
box('teal',4,8.5,15.45,10,10,15.59)
for y,a in [(8,-45),(10.4,45)]:
    box('teal',8.5,y,15.38,12,y+1,15.46,a,'z')
save('poster','paper')
box('oxide',.1,1,14,15.9,15,15.9)
box('signal',.6,2,13.8,15.4,14,14)
box('linen',6.5,3,13.53,9.5,13,13.8)
box('linen',3,6.5,13.52,13,9.5,13.79)
save('pennant')
box('oxide',7,0,7,9,14,9)
box('steel',1,9,5,15,16,7,-22.5,'z')
box('sage',1.35,9.3,4.8,14.65,15.7,5,-22.5,'z')
box('paper',4,11.8,4.6,12,13.2,4.8,-22.5,'z')
save('sign')
for x in [1,5,9,13]:
    box('oxide',x,0,7,x+.76,15,8)
for y in [2,11]:
    box('steel',0,y,8,16,y+.88,9)
save('fence')
box('steel',0,0,6,11,2,8)
box('oxide',11,0,5,15,3,10)
box('linen',11.3,.3,4.8,14.7,2.7,5)
box('black',2,.12,8,2.36,.53,15,22.5)
save('lamp')
box('bark',6,0,6,10,16,10)
box('oxide',5.7,12,5.7,10.3,13,10.3)
save('mast')
# Local +X runs along the span. Seat each cable in its own insulator cap.
box('wood',6,0,0,10,2,16)
box('oxide',5.85,0,7.25,10.15,2.14,8.75)
for z in [3,13]:
    box('steel',6.7,2,z-1.3,9.3,2.4,z+1.3)
    box('ceramic',7.25,2.4,z-.75,8.75,5,z+.75)
    for y in [2.85,3.85]:
        box('ceramic',6.85,y,z-1.15,9.15,y+.45,z+1.15)
    box('black',7,5,z-1,9,5.8,z+1)
    box('steel',7.6,5.8,z-.55,8.4,6,z+.55)
save('wire')

# Half-block sections share edges when RuinsModel bends the span. The
# final section extends into the pole cell, up to the centre of its cap.
for name, length in [('cable',16), ('cable_end',24)]:
    for z in [3,13]:
        for x in range(0,length,8):
            box('rubber',x,5.18,z-.22,x+8,5.62,z+.22)
            faces = elements[-1]['faces']
            del faces['east'], faces['west']
            for face in faces.values():
                face['uv'] = [4,7.75,12,8.25]
    save(name,'rubber')
(assets / 'blockstates/ruin_detail.json').write_text(json.dumps({'variants':variants},indent=2)+'\n')
