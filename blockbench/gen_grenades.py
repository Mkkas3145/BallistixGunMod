"""Build BALLISTIC throwable meshes, wrapped skins and display transforms. Run with Pillow."""
import json, math, random, struct
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont
import gui_fit

assets = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/ballistic'
(assets/'meshes').mkdir(exist_ok=True)
tau = math.tau
names = ['frag_grenade','flashbang','smoke_grenade','molotov']
# Each map wraps the entire body. The bottom rows hold the hardware swatches.
colors = [(32,35,32),(61,65,61),(102,104,93),(171,175,163),(207,162,54),
          (41,36,28),(138,41,19),(232,105,14),(255,211,76),(255,249,173)]

def skin(index):
    rng = random.Random(index)
    img = Image.new('RGB',(256,256))
    draw = ImageDraw.Draw(img)
    base = [(82,91,49),(77,81,80),(84,92,77),(76,43,17)][index]
    draw.rectangle((0,0,255,191),base)
    for i,c in enumerate(colors):
        draw.rectangle((0,192+i*6,255,197+i*6),c)
    def band(y0,y1,c):
        draw.rectangle((0,191-y1*15,255,191-y0*15),c)
    def label(y,text,size,c):
        try:
            font=ImageFont.truetype('DejaVuSans-Bold.ttf',size)
        except OSError:
            font=ImageFont.load_default(size)
        for x in (0,128,256):
            draw.text((x,y),text,fill=c,font=font,anchor='mm')
    ink=(38,43,41)
    pale=(223,213,176)
    if index==0:
        band(9.6,10.23,(225,172,41))
        band(6.05,6.2,(55,61,34))
        label(68,'FRAG',13,(228,192,88))
        label(83,'B - 07',9,pale)
        label(120,'LOT   03-12',7,(183,157,74))
    if index==1:
        for y in (1.73,10.5): band(y,y+.65,(238,133,23))
        label(99,'FLASH',10,pale)
    if index==2:
        band(2.7,9.8,pale)
        for y in (2.95,8.75): band(y,y+.72,(35,90,119))
        label(79,'SMOKE',14,ink)
        label(97,'WHITE',11,(40,83,118))
        label(115,'B   /   02',8,ink)
        label(130,'II I III I I I III II',7,ink)
    if index==3:
        band(1.9,7,(176,151,106))
        band(2.1,6.8,(118,38,22))
        band(2.3,6.6,(193,158,98))
        label(109,'★',17,(123,32,13))
        label(126,'EMBER',16,(107,32,12))
        label(143,'RESERVE',9,(74,49,23))
        band(9.6,11.4,(154,50,26))
        band(9.9,10.02,pale)
    for y in range(252):
        h=(191-y)/15
        for x in range(256):
            t=x*tau/256
            gain=.84+.14*math.cos(t-.4)+.15*math.cos(2*t-.7)
            if y<192:
                if index==0: gain*=.70+.37*math.sqrt(max(0,1-((h-7.45)/5.9)**2))
                if index==1: gain+=.26*math.cos(3*t)**16
                if index==3 and not 2<h<7: gain+=1.7*max(0,math.cos(t+.48))**180
            else: gain=.96+.22*math.cos(t)
            speck=rng.gauss(0,5) if y<234 else 0
            if rng.random()<.008: speck+=27
            img.putpixel((x,y),tuple(max(0,min(255,int(c*gain+speck))) for c in img.getpixel((x,y))))
    img.save(assets/('textures/item/'+names[index]+'.png'))

def quad(points,mat=1,uv=None):
    if uv is None:
        v=193+mat*6
        uv=[(48,v+3),(86,v+3),(86,v),(48,v)]
    layer.append([(*p,*st) for p,st in zip(points,uv)])

def xyz(a,y,r):
    return 8+r*math.sin(a),y,8+r*math.cos(a)

def shell(rows,n=36):
    # Each band shares both rim rings with its neighbours. No stacked end caps.
    for (y,r,_),(h,s,material) in zip(rows,rows[1:]):
        for i in range(n):
            u=i/n
            w=(i+1)/n
            a,b=(u-.5)*tau,(w-.5)*tau
            if material is None:
                v,z=191-y*15,191-h*15
            else:
                v,z=196+6*material,193+6*material
            left,right=.5+255*u,.5+255*w
            quad([xyz(a,y,r),xyz(b,y,r),xyz(b,h,s),xyz(a,h,s)],
                 uv=[(left,v),(right,v),(right,z),(left,z)])

def tube(path,r,mat,closed=False,segments=8):
    # Sweep a circular section along a path in the XY plane.
    rings=[]
    for i,(x,y,z) in enumerate(path):
        a=path[i-1] if i or closed else path[0]
        b=path[(i+1)%len(path)] if closed else path[min(i+1,len(path)-1)]
        theta=math.atan2(b[1]-a[1],b[0]-a[0])
        rings.append([(x-r*math.sin(theta)*math.cos(j*tau/segments),
                       y+r*math.cos(theta)*math.cos(j*tau/segments),
                       z+r*math.sin(j*tau/segments)) for j in range(segments)])
    for a,b in zip(rings,rings[1:]+(rings[:1] if closed else [])):
        for i in range(segments):
            quad([a[i-1],a[i],b[i],b[i-1]],mat if i%segments!=2 else min(9,mat+1))

def plate(loop,z,d,mat):
    # CCW outline in XY. Each end fan has a common centre.
    a=[(x,y,z-d) for x,y in loop]
    b=[(x,y,z+d) for x,y in loop]
    for ring in (a[::-1],b):
        center=tuple(sum(t)/len(t) for t in zip(*ring))
        for i in range(len(ring)): quad([center,ring[i-1],ring[i],center],mat)
    for i in range(len(loop)): quad([a[i-1],a[i],b[i],b[i-1]],mat+1 if i in (3,4,5) else mat)

def hardware(index):
    shell([(12.1,1.57,0),(12.44,1.6,2),(12.58,1.41,3),(12.9,1.41,1),(12.9,0,1)],24)
    plate([(6.12,13.61),(6.58,12.82),(9.52,12.82),(9.81,13.95),
           (9.42,14.51),(6.51,14.51),(6.12,14.16)],8,1.03,2)
    for x,y in ((6.92,13.71),(8.94,13.58)):
        for side in (-1,1):
            plate([(x+.32*math.cos(i*tau/16),y+.32*math.sin(i*tau/16)) for i in range(16)],8+side*1.09,.076,1)
            plate([(x+.21*math.cos(i*tau/16),y+.21*math.sin(i*tau/16)) for i in range(16)],8+side*1.18,.04,3)
    # Bent lever. Continuous strip with shared vertices across the bends.
    global layer
    layer=layers[1]
    x=12.65 if index==0 else 11.59
    path=[(6.05,14.73),(9.68,14.73),(10.04,14.62),(x-.12,11.47),
          (x,11.08),(x,5.58),(x-.22,4.74)]
    rings=[]
    for i,(u,v) in enumerate(path):
        p,q=path[max(0,i-1)],path[min(len(path)-1,i+1)]
        t=math.atan2(q[1]-p[1],q[0]-p[0])
        rings.append([(u-a*math.sin(t),v+a*math.cos(t),8+b) for a,b in
                      [(-.17,-.78),(-.17,.78),(-.09,.92),(.12,.92),(.19,.81),(.19,-.81),(.12,-.92),(-.09,-.92)]])
    for a,b in zip(rings,rings[1:]):
        for i in range(8): quad([a[i-1],b[i-1],b[i],a[i]],2 if i in (2,4,6) else 1)
    for ring in (rings[0],rings[-1][::-1]):
        for i in range(1,7): quad([ring[0],ring[i],ring[i+1],ring[0]],1)
    layer=layers[2]
    # A single closed torus threaded through the eye. Offset from the shell.
    tube([(4.37+1.41*math.cos(i*tau/40),12.37+1.41*math.sin(i*tau/40),9.07)
          for i in range(40)],.126,3,True)
    tube([(4.33,13.78,9.07),(4.65,13.94,9.06),(5,13.94,8.74),(5.36,13.85,8.4),
          (6.6,13.85,8.38)],.13,2)

def build(index):
    global layer,layers
    layers=[[],[],[]]
    layer=layers[0]
    if index==0:
        profile=[(1.23,0,0),(1.23,1.21,1)]
        for i in range(21):
            h=1.34+i*.515
            profile.append((h,4.28*math.sqrt(1-((h-6.55)/5.52)**2),None))
        shell(profile+[(11.84,1.75,1),(12.1,1.57,2)])
    elif index==1:
        shell([(1,0,1),(1,2.88,2),(1.24,3.13,3),(1.6,3.13,1),(1.77,2.9,2),
               (2.49,2.9,None),(2.58,2.82,2),(10.37,2.82,None),(10.5,2.9,2),
               (11.16,2.9,None),(11.31,3.12,2),(11.8,3.12,1),(12,2.9,3),(12.1,1.57,2)],48)
        # Dark recessed ports with a bevel following the curvature of the sleeve.
        for j,y in enumerate([3.48,5.22,7.61,9.43]):
            for i in range(8):
                a=tau*(i+.5*(j%2))/8
                def port(k,r,depth):
                    t=tau*k/16
                    return xyz(a+r*math.cos(t)/2.82,y+r*math.sin(t),depth)
                for k in range(16):
                    quad([port(k,.743,2.827),port(k+1,.743,2.827),port(k+1,.632,2.94),port(k,.632,2.94)],2)
                    quad([port(k,.632,2.94),port(k+1,.632,2.94),port(k+1,0,2.855),port(k,0,2.855)],0)
    elif index==2:
        shell([(.64,0,1),(.64,2.9,1),(.72,3.12,3),(1,3.12,2),(1.12,3,1),
               (1.52,3,None),(1.61,3.06,2),(1.73,3,None),(10.86,3,None),(10.98,3.06,2),
               (11.1,3,1),(11.62,3,None),(11.72,3.12,2),(11.99,3.12,2),(12.1,2.96,3),(12.1,1.57,1)])
    else:
        shell([(.34,0,0),(.34,1.67,0),(.48,1.9,None),(.78,2.05,None),(7.48,2.05,None),
               (7.91,1.99,None),(8.31,1.82,None),(8.91,1.22,None),(9.22,1.04,None),
               (9.56,.94,None),(11.7,.79,None),(11.79,.93,1),(12.15,.93,1),(12.23,.79,2),(12.23,0,0)])
        layer=layers[1]
        tube([(8,12,8),(8.22,12.69,8),(8.11,13.32,8),(7.72,13.91,8),(7,14.14,8),
              (6.32,14,8),(5.82,13.49,8),(5.32,13.31,8)],.37,5)
        layer=layers[2]
        for j,(x,z,r,h) in enumerate([(5.39,8,.58,2.52),(5.9,8.35,.36,1.7),(4.96,8.2,.3,1.36)]):
            rows=[(x,13.14,.045),(x,13.65,r),(x+.15,13.25+h*.58,r*.65),(x-.19,13.25+h,.01)]
            for k,(a,b) in enumerate(zip(rows,rows[1:])):
                for i in range(9):
                    def pt(v,i): return v[0]+v[2]*math.sin(i*tau/9),v[1],z+v[2]*math.cos(i*tau/9)
                    quad([pt(a,i),pt(a,i+1),pt(b,i+1),pt(b,i)],9-k)
    if index!=3: hardware(index)

def save(path,doc):
    (assets/path).write_text(json.dumps(doc,separators=(',',':'))+'\n',encoding='utf8')

for index,name in enumerate(names):
    skin(index)
    build(index)
    # The unlit inventory bottle shows the body and wick only.
    visible=layers[:2] if name=='molotov' else layers
    points=[v[:3] for batch in visible for face in batch for v in face]
    view=[19,-21,-21]
    tilt=gui_fit.best_tilt(points,view,-1) if name=='molotov' else 0
    display={'gui':gui_fit.fit(points,view,tilt),'ground':{'scale':[.33]*3},'fixed':{'scale':[.7]*3}}
    for side in ('left','right'):
        display['thirdperson_'+side+'hand']={'rotation':[70,0,0],'translation':[0,2,1],'scale':[.21]*3}
        display['firstperson_'+side+'hand']={'rotation':[0,-21,-9],'translation':[-1.5,4.4,0],'scale':[.35]*3}
    with (assets/('meshes/'+name+'.mesh')).open('wb') as f:
        f.write(b'BG01')
        for batch in layers:
            f.write(struct.pack('>H',len(batch)))
            for face in batch:
                for x,y,z,u,v in face:
                    f.write(struct.pack('>5f',x/16,y/16,z/16,u/256,v/256))
    parts=[name,name+'_lever',name+'_pin'] if index!=3 else [name,name+'_cloth',name+'_flame']
    for part in parts:
        # Single material carrier, replaced with the corresponding mesh at bake time.
        save('models/item/'+part+'.json',dict(display=display,textures=dict(particle='ballistic:item/'+name),
             elements=[{'from':[3,0,3],'to':[13,16,13],'faces':{'south':{'texture':'#particle'}}}]))
    save('items/'+name+'.json',{'model':{'type':'minecraft:composite','models':[
        {'type':'minecraft:model','model':'ballistic:item/'+part} for part in parts]}})
    print(name, list(map(len,layers)),display['gui'])
