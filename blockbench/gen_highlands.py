"""Highland strata, permanent canopies and tilled soil."""
import json
import gen_canopy
import numpy as np
from PIL import Image
from gen_timber import ASSET, DATA, TEX, write, loot

NAMES = {
    'asphalt': ('아스팔트', 'Asphalt'),
    'farmland': ('밭','Farmland'), 'deep_rock': ('심층암','Deep Rock'), 'bedrock': ('기반암','Bedrock'),
    'alpine_snow': ('만년설','Alpine Snow'), 'pine_needles': ('소나무 잎','Pine Needles'),
    'oak_leaves': ('참나무 잎','Oak Leaves'), 'spring_water': ('샘물','Spring Water')
}


def generate():
    rng = np.random.default_rng(37543)
    y,x = np.indices((32,32))
    def noise(period):
        return rng.normal(size=(32//period,32//period)).repeat(period,0).repeat(period,1)
    def save(name,base,level,holes=None):
        data = np.clip(np.array(base)+level[...,None],0,255).astype('uint8')
        if holes is not None:
            data = np.dstack([data, np.where(holes,0,255).astype('uint8')])
        Image.fromarray(data).save(TEX/(name+'.png'))
    rough = noise(4)*6+noise(2)*5+noise(1)*6
    soil = rough + np.array([-25,-9,9,21,17,7,-4,-24])[x%8]
    save('farmland',(121,78,48),soil)
    save('farmland_wet',(73,45,31),soil*.76)
    save('farmland_side',(106,71,49),rough+noise(1)*5)
    save('alpine_snow',(229,237,245),rough*.39)
    save('deep_rock',(61,59,67),rough*.8 + 9*np.sin(y*1.1+np.sin(x*.39)))
    save('bedrock',(44,43,47),rough*1.7+noise(1)*13)
    grit = noise(1)
    save('asphalt',(66,65,65), noise(4)*2 + grit*6 + np.where(grit>1.7,18,0))
    gen_canopy.generate()

    for key in NAMES:
        root = 'ballistic:block/'+key
        variants = {'':{'model':root}}
        if key=='farmland':
            variants = {}
            for i in range(8):
                suffix = '_wet' if i else ''
                variants['moisture='+str(i)]={'model':root+suffix}
                write(ASSET/f'models/block/{key}{suffix}.json',
                      dict(parent='minecraft:block/template_cube_bottom_top_indented',
                           textures=dict(top=root+suffix,side=root+'_side',bottom=root+'_side')))
        elif key=='spring_water':
            write(ASSET/f'models/block/{key}.json',dict(textures=dict(particle='minecraft:block/water_still')))
        else:
            write(ASSET/f'models/block/{key}.json', dict(parent='minecraft:block/cube_all',textures={'all':root}))
        write(ASSET/f'blockstates/{key}.json',dict(variants=variants))
        if key!='spring_water':
            write(ASSET/f'items/{key}.json',dict(model=dict(type='minecraft:model',model=root)))
            if key!='bedrock':
                loot(key,'')
    for i,locale in enumerate(['ko_kr','en_us']):
        path = ASSET/f'lang/{locale}.json'
        labels = json.loads(path.read_text('utf8'))
        labels.update({'block.ballistic.'+name: text[i] for name,text in NAMES.items()})
        path.write_text(json.dumps(labels,ensure_ascii=False,indent='\t')+'\n',encoding='utf8',newline='\n')
    for tag,entries in {'supports_crops':['farmland'], 'grows_crops':['farmland'],
                        'supports_vegetation':['farmland'], 'maintains_farmland':['wheat','tall_wheat'],
                        'leaves':['pine_needles','oak_leaves'], 'mineable/hoe':['pine_needles','oak_leaves'],
                        'mineable/pickaxe':['deep_rock','asphalt'], 'mineable/shovel':['farmland','alpine_snow']}.items():
        path=DATA/f'minecraft/tags/block/{tag}.json'
        contents=json.loads(path.read_text()) if path.exists() else dict(replace=False,values=[])
        contents['values']=list(dict.fromkeys(contents['values']+['ballistic:'+k for k in entries]))
        write(path,contents)
    rule=dict(if_true=dict(type='minecraft:all_of',predicates=[
        dict(type='minecraft:matching_blocks',blocks=['ballistic:'+s for s in
            ('soil','dry_grass','meadow_grass','mossy_soil','forest_floor')]),
        dict(type='minecraft:matching_block_tag',offset=[0,1,0],tag='minecraft:air')]),
        then=dict(id='ballistic:farmland',properties={'moisture':'0'}))
    write(DATA/'ballistic/block_transformer/till_soil.json',[dict(
        block_state_provider=dict(type='minecraft:rule_based',rules=[rule]),
        disallowed_faces=['down'],item_damage_per_use=1,sound='minecraft:item.hoe.till')])
    write(DATA/'ballistic/dimension/highlands.json',dict(type='minecraft:overworld',
        generator=dict(type='ballistic:highlands',biome='minecraft:plains')))


if __name__=='__main__':
    generate()
