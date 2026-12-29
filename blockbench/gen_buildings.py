"""Generate Three Blocks architectural finishes, models and recipes (NumPy, Pillow).
Read vanilla shape mappings from the project's Loom cache, never copy textures.
"""
import json
from os import environ
from pathlib import Path
from zipfile import ZipFile

import numpy as np
from PIL import Image

from gen_ruins import aged as weather, vegetation
from gen_timber import ASSET, TEX, RES, DATA, write, loot

# id, labels, profile, block properties, stonecutter input, pigment
MATERIALS = [
    ("black_giwa", "먹기와", "Charcoal Giwa", "PAN", "BRICKS", "black_terracotta", "414450"),
    ("blue_giwa", "청기와", "Blue Glazed Giwa", "PAN", "BRICKS", "blue_terracotta", "206184"),
    ("barrel_roof", "스페인식 기와", "Spanish Barrel Tile", "PAN", "BRICKS", "terracotta", "c25932"),
    ("french_roof", "프랑스식 기와", "French Interlocking Tile", "FLUTE", "BRICKS", "red_terracotta", "9f4430"),
    ("scallop_roof", "비늘 기와", "Scalloped Roof Tile", "LAP", "BRICKS", "orange_terracotta", "ca7246"),
    ("slate_roof", "천연 슬레이트 지붕", "Natural Slate Roof", "LAP", "DEEPSLATE", "deepslate", "525967"),
    ("asphalt_roof", "육각 아스팔트 슁글", "Hexagonal Asphalt Shingles", "LAP", "STONE", "blackstone", "414640"),
    ("cedar_roof", "삼나무 너와지붕", "Cedar Shake Roof", "LAP", "OAK_PLANKS", "spruce_planks", "926041"),
    ("thatch_roof", "초가지붕", "Thatch Roof", "LAP", "HAY_BLOCK", "hay_block", "b68946"),
    ("zinc_roof", "징크 지붕", "Standing Seam Zinc Roof", "SEAM", "IRON_BLOCK", "iron_block", "687783"),
    ("patina_roof", "녹청 동판 지붕", "Patinated Copper Roof", "SEAM", "IRON_BLOCK", "oxidized_copper", "499883"),
    ("iron_roof", "골함석 지붕", "Corrugated Iron Roof", "FLUTE", "IRON_BLOCK", "iron_block", "98867b"),
    ("red_bricks", "적벽돌", "Red Brick", "MASONRY", "BRICKS", "bricks", "ae4930"),
    ("reclaimed_bricks", "고벽돌", "Reclaimed Brick", "MASONRY", "BRICKS", "bricks", "905541"),
    ("buff_bricks", "황토 벽돌", "Buff Brick", "MASONRY", "BRICKS", "mud_bricks", "d0a371"),
    ("clinker_bricks", "흑벽돌", "Clinker Brick", "MASONRY", "BRICKS", "nether_bricks", "4c3c39"),
    ("limewashed_bricks", "회칠 벽돌", "Limewashed Brick", "MASONRY", "BRICKS", "white_terracotta", "ccc2b1"),
    ("roman_bricks", "로마식 긴 벽돌", "Roman Brick", "MASONRY", "BRICKS", "bricks", "b15b45"),
    ("limestone_ashlar", "석회암 석재", "Limestone Ashlar", "MASONRY", "STONE", "calcite", "c9bda2"),
    ("basalt_ashlar", "현무암 석재", "Basalt Ashlar", "MASONRY", "DEEPSLATE", "basalt", "494850"),
    ("sandstone_ashlar", "사암 석재", "Sandstone Ashlar", "MASONRY", "SANDSTONE", "sandstone", "d2aa70"),
    ("fieldstone", "자연석 쌓기", "Fieldstone", "MASONRY", "COBBLESTONE", "cobblestone", "938977"),
    ("stacked_schist", "층층이 쌓은 판석", "Stacked Schist", "MASONRY", "STONE", "tuff", "786f64"),
    ("granite_rubble", "화강암 돌쌓기", "Granite Rubble", "MASONRY", "STONE", "granite", "ad8574"),
    ("fair_concrete", "노출 콘크리트", "Exposed Concrete", "PLAIN", "STONE", "light_gray_concrete", "a5a39d"),
    ("board_concrete", "송판 노출 콘크리트", "Board-Formed Concrete", "PLAIN", "STONE", "gray_concrete", "898882"),
    ("cinder_blocks", "시멘트 블록", "Concrete Masonry", "PLAIN", "STONE", "stone", "90908c"),
    ("white_stucco", "백색 스타코", "White Stucco", "PLAIN", "STONE", "white_concrete", "eee6d8"),
    ("earthen_render", "황토 미장", "Earthen Plaster", "PLAIN", "MUD_BRICKS", "packed_mud", "c88d57"),
    ("half_timber", "목골 회벽", "Half-Timbered Plaster", "PLAIN", "OAK_PLANKS", "dark_oak_planks", "e1cfae"),
    ("fan_pavers", "부채꼴 포석", "Fan Cobblestone", "PLAIN", "COBBLESTONE", "andesite", "85817a"),
    ("flagstone", "부정형 판석", "Flagstone Paving", "PLAIN", "STONE", "smooth_stone", "ad9e83"),
    ("basketweave_pavers", "바구니 짜임 보도블록", "Basketweave Pavers", "PLAIN", "BRICKS", "bricks", "ab684b"),
    ("pebble_wash", "콩자갈 포장", "Exposed Aggregate", "PLAIN", "STONE", "gravel", "a8977b"),
    ("herringbone_parquet", "헤링본 마루", "Herringbone Parquet", "PLAIN", "OAK_PLANKS", "oak_planks", "ad7446"),
    ("tread_plate", "미끄럼 방지 철판", "Steel Tread Plate", "PLAIN", "IRON_BLOCK", "iron_block", "67707a"),
]

N = 128
Y, X = np.indices((N, N)) + .5


def noise(rng, nx, ny=None):
    ny = ny or nx
    a = rng.uniform(-1, 1, (ny, nx))
    x, y = X*nx/N, Y*ny/N
    i, j = x.astype(int), y.astype(int)
    u, v = x-i, y-j
    u, v = u*u*(3-2*u), v*v*(3-2*v)
    return ((1-v)*((1-u)*a[j, i] + u*a[j, (i+1)%nx]) +
            v*((1-u)*a[(j+1)%ny, i] + u*a[(j+1)%ny, (i+1)%nx]))


def shade(rgb, value):
    return np.asarray(rgb) + np.asarray(value)[..., None]


def mix(a, b, t):
    return a + (np.asarray(b)-a)*np.clip(t, 0., 1.)[..., None]


def blocks(x, y, w, h, stagger=True):
    row = np.floor(y/h)
    xx = x + (row % 2)*w/2 if stagger else x
    u, v = xx % w, y % h
    return np.minimum(np.minimum(u, w-u), np.minimum(v, h-v)), np.floor(xx/w) % (N//w), row % (N//h)


def cells(rng, n, m, jitter):
    # Toroidal Voronoi joints. Distance to the second seed gives a continuous mortar line.
    p = rng.uniform(-jitter, jitter, (m, n, 2))
    x, y = X*n/N, Y*m/N
    best, second = np.full(X.shape, 20.), np.full(X.shape, 20.)
    ident = np.zeros_like(X, int)
    for a in [-1, 0, 1]:
        for b in [-1, 0, 1]:
            i, j = x.astype(int)+a, y.astype(int)+b
            dx, dy = p[j%m, i%n].transpose(2, 0, 1)
            d = np.hypot(x-i-.5-dx, y-j-.5-dy)
            ident = np.where(d<best, (j%m)*n+i%n, ident)
            second = np.minimum(second, np.maximum(best, d))
            best = np.minimum(best, d)
    return (second-best)*(N/(n+m)), ident % n, ident//n


def finish(index, name, profile, pigment):
    rng = np.random.default_rng(2093 + index)
    base = np.array(list(bytes.fromhex(pigment)), float)
    broad, detail = noise(rng, 6), noise(rng, 30)
    speck = rng.normal(size=X.shape)
    grain = broad*8 + detail*5 + speck*4
    pigment_shift = rng.normal(size=(128, 128))
    def batch(col, row):
        return pigment_shift[row.astype(int)%128, col.astype(int)%128].clip(-2, 2)
    def relief(d, strength=12):
        # Only use periodic neighbours for bevels, including the two sheet edges.
        f = np.clip(d, 0, 2)
        return strength*(np.roll(f, -1, 1)-np.roll(f, 1, 1)+np.roll(f, -1, 0)-np.roll(f, 1, 0))*.5
    def masonry(d, col, row, mortar, contrast=12, gap=.64, rough=.15):
        d = d + rough*(detail + .5*speck)
        b = batch(col, row)
        stone = shade(base, grain + b*contrast + relief(d, 14) - 9*np.maximum(0, 1.7-d))
        stone += batch(row+32, col)[..., None]*[5, 1, -5]
        return mix(shade(mortar, grain*.7), stone, (d-gap)*1.7+.5)

    if profile in ('PAN','FLUTE','SEAM'):
        pitch = 16 if profile == 'SEAM' else 8
        center = abs(X%pitch-pitch/2)
        v = Y % 16
        tone = batch(X//pitch, Y//16)*6
        if profile == 'PAN':
            # Convex cover tiles over concave channels. Geometry follows the same pitch.
            light = np.array([-16, -7, 13, 30, 10, -13, -24, -19])[X.astype(int)%8]
            light += np.where(v<1, -23, np.where(v>15, 14, 0))
            rgb = shade(base, light+grain*.69+tone)
            if name == 'blue_giwa':
                rgb += np.maximum(0, broad+.22)[..., None]*[10, 23, 29]
        elif name == 'french_roof':
            light = np.array([-22, 14, -9, 25, 9, -25, 4, -12])[X.astype(int)%8]
            rgb = shade(base, grain+tone+light-33*(v<1)+16*(v>15))
        elif name == 'iron_roof':
            stripe = 24*np.sin((X-1)/8*np.pi*2)
            rust = noise(rng, 18, 6)+broad*.8+speck*.14
            rgb = mix(shade([147, 155, 154], grain+stripe), shade([143, 71, 37], stripe+2*grain), rust*2-.65)
            rgb = shade(rgb, -34*(v<1)+24*(v>15))
        else:
            stripe = np.where(center<1, np.where(X%pitch<8, 36, -37), 0)
            rgb = shade(base, grain*.5 + stripe + noise(rng, 70, 3)*6 + tone*.55)
            rgb = shade(rgb, -13*((Y+16*(X//16))%32<1))
            if name == 'patina_roof':
                rgb += (broad+detail*.5)[..., None]*[10, 24, 19]
                rgb = mix(rgb, shade([130, 86, 57], grain+stripe), .9*broad+.6*detail-.72)
    elif profile == 'LAP':
        row = Y//8
        v = Y%8
        u = (X+row*8)%16
        if name == 'scallop_roof':
            u = (X+row*4)%8
            # Lay the next course over the shoulders of the row below.
            rgb = shade(base, grain)
            for n in (0, 1):
                xx = X+(row-n)*4
                d = np.hypot(xx%8-4, np.maximum(0, v+8*n-6))
                value = batch(xx//8%16, (row-n)%16)*12 + grain - 3*(v+8*n)
                tile = shade(base, value+21-38*(d>3.48)+16*(d<2.9)*(d>2.1))
                rgb = mix(rgb, tile, (4.15-d)*3)
        elif name == 'asphalt_roof':
            # Offset alternate rows by half a shingle, with a cut corner at each end.
            u = (X+row*8)%16
            start = np.maximum(0, 4-np.minimum(u, 16-u))
            above = v < start
            j = (row - above) % 16
            xx = X+j*8
            seam = np.minimum(abs(v-start), abs(8-v-np.maximum(0, 4-abs(u-8))))
            rgb = shade(base, batch(xx//16%8, j)*9+speck*7-25*(seam<.65)-20*(xx%16<1))
        elif name == 'thatch_roof':
            fibre = noise(rng, 124, 9)
            rgb = shade(base, grain + 40*fibre + 9*noise(rng, 80, 30) + 12*(v/8) - 27*((Y+fibre*2)%8<1.6))
        else:
            w = 8 if name == 'cedar_roof' else 16
            d, i, j = blocks(X, Y, w, 8)
            variation = noise(rng, 117, 9)*16 if w==8 else noise(rng, 19, 48)*7
            rgb = shade(base, batch(i,j)*12 + grain + variation - 28*(d<1) + 3*v - 10 + 16*(v>7))
    elif name in ('fieldstone', 'granite_rubble', 'flagstone', 'pebble_wash'):
        n,m = {'fieldstone':(10,13), 'granite_rubble':(8,10), 'flagstone':(6,7), 'pebble_wash':(37,39)}[name]
        d,i,j = cells(rng,n,m,.45)
        rgb = masonry(d,i,j,[75,71,65], 23 if n>20 else 16, .23 if n>20 else .7, .1)
    elif profile == 'MASONRY' or name == 'cinder_blocks':
        w,h = {'roman_bricks':(32,4),'limestone_ashlar':(32,16),'sandstone_ashlar':(32,16),
               'basalt_ashlar':(16,16),'cinder_blocks':(32,16),'stacked_schist':(16,4)}.get(name,(16,8))
        aged = name in ('reclaimed_bricks','stacked_schist')
        mortar = [176,166,147] if name in ('red_bricks','buff_bricks','roman_bricks') else base*.64
        if name == 'clinker_bricks':
            mortar = [125,118,110]
        shift = rng.integers(0,16,N//h)[(Y//h).astype(int)] if name=='stacked_schist' else 0
        d,i,j = blocks(X+shift,Y,w,h)
        rgb = masonry(d,i,j,mortar,18 if aged else 9,.61,.48 if aged else .12)
        if name == 'reclaimed_bricks':
            rgb = mix(rgb, shade([190,173,148],grain), broad+detail*.66+.1*speck-.38)
        if name == 'limewashed_bricks':
            rgb = mix(rgb, shade([144,76,49],grain), (broad+detail*.5+speck*.13-.75)*2)
        if name == 'basalt_ashlar':
            rgb = shade(rgb, -25*(speck>1.38)+10*(speck< -1.45))
        if name == 'sandstone_ashlar':
            rgb = shade(rgb, noise(rng, 4, 66)*11)
    elif name == 'fair_concrete':
        u, v = X%32, Y%32
        hole = np.hypot(np.minimum(u,32-u)-5,np.minimum(v,32-v)-5)
        d,i,j = blocks(X,Y,32,32,False)
        rgb = shade(base, grain*.71 + batch(i,j)*5 - 17*(d<1)+relief(d,6) - 31*(hole<1.1)+6*(hole<1.8))
    elif name == 'board_concrete':
        d,i,j = blocks(X,Y,64,8)
        rgb = shade(base, grain*.7+noise(rng, 5, 116)*13 + batch(i,j)*6-18*(d<1)+12*(Y%8>7))
    elif name in ('white_stucco','earthen_render'):
        rgb = shade(base, grain*.58+noise(rng,75)*6 + speck*2 - 13*(speck>1.8))
    elif name == 'half_timber':
        u,v = X%32,Y%32
        slant = abs(np.where((X//32+Y//32)%2==0, u,32-u)-v)/1.414
        d = np.minimum(np.minimum(32-u,32-v), np.minimum(u,v))
        rgb = mix(shade(base,grain),shade([77,49,35],grain+9*noise(rng,80,6)), 2.9-np.minimum(d,slant))
    elif name == 'fan_pavers':
        # Repeated semicircular courses of small stone setts.
        row = Y//32
        x = ((X+32*row+32)%64)-32
        y = Y%32
        r = np.hypot(x,32-y)
        a = np.arctan2(x,32-y)
        arch = np.floor(r/5.33)
        count = 2 + 3*arch
        f = (a/np.pi+.5)*count
        d = np.minimum(np.minimum(r%5.33,5.33-r%5.33),5.33*np.minimum(f%1,1-f%1))
        rgb = masonry(d, np.floor(f)+arch*8,row, [62,58,55],13,.49,.09)
    elif name in ('basketweave_pavers','herringbone_parquet'):
        parquet = name == 'herringbone_parquet'
        w = 4 if parquet else 8
        n = 4 if parquet else 2
        x,y = X//w, Y//w
        k = (x+y)%(n*2)
        if parquet:
            horiz = k<n
            start = np.where(horiz, x-k, x) % (N//w)
            row = np.where(horiz, y, y-k+n) % (N//w)
        else:
            horiz = (x//2+y//2)%2==0
            start = np.where(horiz, x//2*2, x)
            row = np.where(horiz, y, y//2*2)
            k = np.where(horiz, x, y)
        u,v = (k%n)*w + np.where(horiz,X,Y)%w, np.where(horiz,Y,X)%w
        d = np.minimum(np.minimum(u,n*w-u),np.minimum(v,w-v))
        if parquet:
            fibre = np.where(horiz,noise(rng,12,121),noise(rng,121,12))
            rgb = shade(base,batch(start,row)*15+grain*.65+fibre*13-23*(d<1)+relief(d,8))
        else:
            rgb = masonry(d,start,row,[94,85,75],14)
    elif name == 'tread_plate':
        x,y = X%8-4, Y%8-4
        sign = 1-2*((X//8+Y//8)%2)
        d = np.hypot((x+y*sign)/5,(x-y*sign)/1.7)
        rgb = shade(base,grain*.7 + 25*(d<1) - relief(np.minimum(d,2),30))
    else:
        raise ValueError(name)
    return np.clip(weather(name, rgb),0,255).astype('uint8')


PARTS = {
    '': ('', '', ['']),
    '_stairs': (' 계단', ' Stairs', ['_stairs', '_stairs_inner', '_stairs_outer']),
    '_slab': (' 반 블록', ' Slab', ['_slab', '_slab_top']),
    '_wall': (' 담장', ' Wall', ['_wall_post', '_wall_side', '_wall_side_tall', '_wall_inventory']),
}


def recipes(name, part, source):
    block = 'ballistic:' + name
    path = DATA/'ballistic/recipe'
    result = dict(id=block+part)
    if not part:
        # Use separate saw/cutter inputs for the full finishes; no competing crafting patterns.
        write(path/f'{name}.json', dict(type='minecraft:stonecutting', ingredient='minecraft:'+source, result=result))
        return
    rows, amount = {'_stairs': (['X  ', 'XX ', 'XXX'], 4), '_slab': (['XXX'], 6),
                    '_wall': (['XXX', 'XXX'], 6)}[part]
    write(path/f'{name}{part}.json', dict(type='minecraft:crafting_shaped', category='building',
          key={'X': block}, pattern=rows, result=dict(result, count=amount)))
    write(path/f'{name}{part}_stonecutting.json', dict(type='minecraft:stonecutting', ingredient=block,
          result=dict(result, count=2 if part == '_slab' else 1)))


def generate():
    cache = Path(environ.get('GRADLE_USER_HOME', Path.home()/'.gradle'))
    version = next(v.split('=')[1] for v in (RES.parents[2]/'gradle.properties').read_text().splitlines()
                   if v.startswith('minecraft_version='))
    lang = {loc: {} for loc in ('ko_kr', 'en_us')}
    tags = {}
    (TEX/'building').mkdir(parents=True, exist_ok=True)
    (TEX/'building_icon').mkdir(parents=True, exist_ok=True)
    with ZipFile(cache/f'caches/fabric-loom/{version}/minecraft-client.jar') as game:
        mappings = {part: game.read(f'assets/minecraft/blockstates/brick{part}.json').decode()
                    for part in PARTS if part}
        templates = {suffix: json.loads(game.read('assets/minecraft/models/block/' +
                     ('brick'+suffix if suffix else 'bricks') + '.json')) for _,_,parts in PARTS.values()
                     for suffix in parts}
        for idx, (name, ko, en, profile, properties, source, color) in enumerate(MATERIALS):
            pixels = Image.fromarray(finish(idx,name,profile,color))
            pixels.save(TEX/f'building/{name}.png')
            pixels.crop((0,0,32,32)).save(TEX/f'building_icon/{name}.png')
            tool = {'OAK_PLANKS':'axe','HAY_BLOCK':'hoe'}.get(properties,'pickaxe')
            model = 'ballistic:block/'+name
            for part, (kr, us, parts) in PARTS.items():
                if part == '_wall' and profile != 'MASONRY':
                    continue
                key = name + part
                tags.setdefault('mineable/'+tool, []).append('ballistic:'+key)
                if part:
                    tag = {'_stairs':'stairs','_slab':'slabs','_wall':'walls'}[part]
                    tags.setdefault(tag, []).append('ballistic:'+key)
                    state = json.loads(mappings[part].replace('minecraft:block/bricks', model)
                                       .replace('minecraft:block/brick_', model+'_'))
                else:
                    state = {'variants':{'':{'model':model}}}
                write(ASSET/f'blockstates/{key}.json', state)
                for suffix in parts:
                    template = templates[suffix]
                    textures = {k: 'ballistic:block/building_icon/'+name for k in template['textures']}
                    write(ASSET/f'models/block/{name}{suffix}.json', dict(parent=template['parent'], textures=textures))
                item = model+part+('_inventory' if part == '_wall' else '')
                write(ASSET/f'items/{key}.json', dict(model=dict(type='minecraft:model', model=item)))
                lang['ko_kr']['block.ballistic.'+key] = ko+kr
                lang['en_us']['block.ballistic.'+key] = en+us
                loot(key, part[1:])
                recipes(name, part, source)

    for loc, additions in lang.items():
        path = ASSET/f'lang/{loc}.json'
        labels = json.loads(path.read_text(encoding='utf8'))
        path.write_text(json.dumps({**labels, **additions}, ensure_ascii=False, indent='\t')+'\n', encoding='utf8', newline='\n')
    for tag, values in tags.items():
        for kind in ('block', 'item'):
            if kind=='item' and '/' in tag:
                continue
            path = DATA/f'minecraft/tags/{kind}/{tag}.json'
            existing = json.loads(path.read_text())['values'] if path.exists() else []
            write(path, dict(replace=False, values=list(dict.fromkeys(existing+values))))
    vegetation(TEX / "ruins")
    import gen_material_blends
    gen_material_blends.generate(only_buildings=True)


if __name__ == '__main__':
    generate()
