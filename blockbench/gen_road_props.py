"""Bake the static roadside meshes. Unit is a metre, Y up, front of sedan at -X."""
import struct
from math import sin, cos, pi
import numpy as np
from PIL import Image, ImageDraw
from gen_timber import ASSET, TEX, write


# One metre spans 96 pixels on both axes. Keep gutters around all four
# materials for mipmaps. UVs are computed before clipping to individual cells.
SIZE, PPM = 512, 96
PAINT_ORIGIN = np.array([256,112])
GLASS_ORIGIN = np.array([128,288])
METAL_ORIGIN = np.array([384,288])
STONE_Y = 432
SHAFT_X, BASE_X = 16, 224


def atlas():
    rng = np.random.default_rng(478)
    sheet = np.empty((SIZE,SIZE,3),dtype='uint8')

    def field(w,h,period,wrap=False):
        # Sample the middle tile of a repeated field for seamless concrete.
        a=rng.normal(size=(round(h/period),round(w/period))).astype('f')
        if wrap:
            image=Image.fromarray(np.tile(a,(3,3))).resize((3*w,3*h),Image.Resampling.BICUBIC)
            return np.asarray(image)[h:2*h,w:2*w]
        return np.asarray(Image.fromarray(a).resize((w,h),Image.Resampling.BICUBIC))

    def shade(rgb, level):
        return np.clip(np.array(rgb)+level[...,None],0,255).astype('uint8')

    # A single continuous paint field covers each complete side, including the
    # narrow strips between wheel arches. Corrosion collects near the sills.
    y = np.arange(224)[:,None]
    grain=field(512,224,1)
    noise=sum(field(512,224,p)*a for p,a in [(14,.55),(6,.36),(2,.25)])+grain*.18
    rust=noise+np.maximum(0,y-149)*.018
    paint=shade([81,111,111],noise*12+grain*5+field(512,224,28)*9)
    paint[rust>1.02]=shade([142,119,89],noise*13+grain*12)[rust>1.02]
    paint[rust>1.24]=shade([125,70,45],noise*-9+grain*14)[rust>1.24]
    sheet[:224]=paint
    sheet[224:352,256:]=shade([234,234,232],field(256,128,1)*7+field(256,128,9)*6)
    y,x=np.mgrid[:128,:256]
    glass=Image.fromarray(shade([39,52,57],(128-y)*.29+field(256,128,10)*3+
                                field(256,128,1)*1.6+(abs(x+y*.63-184)<8)*7))
    draw=ImageDraw.Draw(glass)
    for i in range(8):
        a=i*pi/4+.21
        p=[158,67]
        for j in range(1,6):
            q=[int(158+cos(a)*j*4+rng.normal()),int(67+sin(a)*j*4+rng.normal())]
            draw.line([tuple(p),tuple(q)],fill=(101-j*5,119-j*5,119-j*5))
            p=q
    sheet[224:352,:256]=glass

    for start,width in [(SHAFT_X,192),(BASE_X,272)]:
        grain=field(width,PPM,1,True)
        mottling=sum(field(width,PPM,p,True)*a for p,a in [(16,6),(7,4),(3,3)])
        concrete=shade([172,168,157],mottling+grain*6-23*(grain<-2.25))
        left,right=(0,216) if start==SHAFT_X else (216,SIZE)
        sheet[352:,left:right]=np.pad(concrete,((32,32),(start-left,right-start-width),(0,0)),mode='wrap')
    for kind,profile in profiles.items():
        body=sheet.copy()
        tinted=paint.astype(float)+np.array(profile[-1])-[81,111,111]
        body[:224][rust<=1.02]=np.clip(tinted[rust<=1.02],0,255)
        # Faded moss collects along paint seams, with a different pattern per vehicle.
        moss=.63*field(512,224,27)+.34*field(512,224,8)+.18*field(512,224,2)
        coverage=np.clip((moss+.19*rust-.60)*1.8,0,.85)[...,None]
        body[:224]=body[:224]*(1-coverage)+shade([73,84,42],noise*9+field(512,224,2)*8)*coverage
        name='road_prop' if kind=='sedan' else 'road_'+kind
        Image.fromarray(body).save(TEX/(name+'.png'))


def planar(p):
    # Orthonormal axes keep sloped windscreens, rims, trim and trapezoids
    # proportional. The last edge may not be perpendicular to the first.
    u=p[1]-p[0]
    u=u/np.linalg.norm(u)
    v=p[-1]-p[0]
    v-=u*(v@u)
    v/=np.linalg.norm(v)
    st=p@np.stack([u,v],axis=1)
    return st-(st.min(0)+st.max(0))*.5


def project(p,slot,normal):
    if slot==1:
        normal=normal/np.linalg.norm(normal)
        x,y,z=p.T
        if abs(normal[1])>.5:  # roof, hood and boot
            st=np.column_stack([x-2.5,z-1])
        elif abs(normal[2])>.5:  # both flanks share the longitudinal axis
            st=np.column_stack([(x-2.5)*normal[2],.86-y])
        else:
            # Windshield headers incline along X. Measure the slant rather
            # than compressing it into the small change in height.
            down=.75-y
            if np.ptp(x)>1e-6:
                down=(y.max()-y)*np.hypot(np.ptp(x),np.ptp(y))/np.ptp(y)
            st=np.column_stack([z-1,down])
        return PAINT_ORIGIN+st*min(PPM,103/max(.01,np.max(abs(st[:,1]))))
    st=planar(p)
    if slot==2:
        # The side windows avoid the impact star. Rear and front windows
        # sample different portions of the same reflection gradient.
        offset=0 if normal[0]<0 else -61 if normal[2] else -30
        return GLASS_ORIGIN+[offset,0]+st*min(PPM,56/max(.01,np.max(abs(st[:,1]))))
    if np.ptp(st[:,1])>np.ptp(st[:,0]):
        st=st[:,::-1]
    # The hidden chassis is larger than the metal patch. Scale it uniformly.
    return METAL_ORIGIN+st*min(PPM,112/np.abs(st[:,0]).max(),52/np.abs(st[:,1]).max())


cells = [[] for _ in range(129)]
vehicle = None
mode = None
# Material index and vertex tint.
paint, glass, stone = (1,0xffffff),(2,0xffffff),(3,0xffffff)
rubber, iron, bright, dark = 0x252426,0x545759,0xc2beb1,0x14171a
X,Y,Z = np.eye(3)


def split(poly,axis,k):
    if poly[:,axis].min()>=k-1e-7 or poly[:,axis].max()<=k+1e-7:
        return [poly]
    halves = [[],[]]
    a=poly[-1]
    for b in poly:
        da,db = a[axis]-k,b[axis]-k
        if da*db < 0 and min(abs(da),abs(db))>1e-7:
            m = a+(b-a)*(da/(da-db))
            for h in halves: h.append(m)
        if db<=1e-7: halves[0].append(b)
        if db>=-1e-7: halves[1].append(b)
        a=b
    return [np.array(h) for h in halves if len(h)>=3]


def face(points,mat,normal,uv=None):
    slot,tint = mat if isinstance(mat,tuple) else (0,mat)
    p = np.array(points,dtype=float)
    if uv is None:
        uv=project(p,slot,normal)
    poly = np.column_stack([p,uv/SIZE])
    if np.cross(p[1]-p[0],p[2]-p[0])@normal < 0: poly=poly[::-1]
    # Preserve UVs where a face crosses the border of a chunk or lighting cell.
    pieces = [poly]
    if mode=='car' or mode=='arm':
        for ax in range(3):
            for k in range(int(p[:,ax].min())+1,int(p[:,ax].max())+1):
                pieces=[sub for piece in pieces for sub in split(piece,ax,k)]
    for piece in pieces:
        cell=mode
        if mode in ('car','arm'):
            x,y,z = np.floor(piece[:,:3].mean(0)).astype(int)
            if mode=='car':
                length=3 if vehicle=='sedan' else 4
                assert 0<=z<2 and 0<=y<(3 if vehicle in ('van','ambulance') else 2),(x,y,z,p)
                assert (0<=x<5 if y==0 else 1<=x<=length),(x,y,z,p)
                cell=profiles[vehicle][0]+(x+5*z if not y else 9+x+length*(z+2*(y-1)))
            else:
                cell=21+x
            piece[:,:3]-=[x,y,z]
        assert piece.min()>-1e-6 and piece.max()<1.000001,p
        quads=[piece] if len(piece)==4 else [piece[[0,i,i+1,i+1]] for i in range(1,len(piece)-1)]
        for q in quads:
            if np.linalg.norm(np.cross(q[1,:3]-q[0,:3],q[2,:3]-q[0,:3]))>1e-8:
                cells[cell].append((tint,q))


def check_uvs(batch):
    # A planar mapping should scale both tangent axes equally. Check both
    # triangles after clipping, skipping the repeated vertex in triangle fans.
    points=np.stack([q for _,q in batch])
    for indices in ([0,1,2],[0,2,3]):
        edges=np.diff(points[:,indices],axis=1)
        xyz=edges[:,:,:3]
        valid=np.linalg.norm(np.cross(xyz[:,0],xyz[:,1]),axis=1)>1e-8
        mapping=np.linalg.pinv(xyz[valid])@(edges[valid,:,3:]*SIZE)
        scales=np.linalg.svd(mapping,compute_uv=False)
        assert np.all(scales[:,1]>0) and np.all(scales[:,0]<=1.2*scales[:,1]), 'Distorted road prop UVs'


def box(x,y,z,x1,y1,z1,mat):
    a=np.array([x,y,z])
    u,v,w=X*(x1-x),Y*(y1-y),Z*(z1-z)
    for i,j,k in [(u,v,w),(w,v,u),(u,w,v)]:
        for p,n in [(a,-k),(a+k,k)]:
            face([p+j,p+j+i,p+i,p],mat,n)


def lathe(origin,u,v,sections,n=12,offset=0):
    axis=np.cross(u,v)
    prev=None
    for h,r,mat in sections:
        c=origin+h*axis
        ring=[c+(cos(a)*u+sin(a)*v)*r for a in (2*pi*(i+offset)/n for i in range(n))]
        if prev is not None and mat is not None:
            for i in range(n):
                a,b,d,e=prev[i-1],prev[i],ring[i],ring[i-1]
                normal=np.cross(b-a,e-a)
                uv=None
                if mat==stone:
                    # Develop the shaft into a strip once around the circumference.
                    # The last edge meets the first on the wrapped atlas. Wider
                    # collars have their own strip; the bevel uses its slant height.
                    start,width=(SHAFT_X,192) if max(r,prev_r)<.4 else (BASE_X,272)
                    u0,u1=start+i*width/n,start+(i+1)*width/n
                    mid=(u0+u1)*.5
                    a0,a1=(t*sin(pi/n)*PPM for t in (prev_r,r))
                    v0=STONE_Y+(.5-prev_h)*PPM
                    v1=v0-np.hypot(h-prev_h,(prev_r-r)*cos(pi/n))*PPM
                    if prev_r==r:
                        uv=np.array([(u0,v0),(u1,v0),(u1,v1),(u0,v1)])
                    else:
                        uv=np.array([(mid-a0,v0),(mid+a0,v0),(mid+a1,v1),(mid-a1,v1)])
                face([a,b,d,e] if r else [a,b,c],mat,normal,uv)
        prev_h,prev_r=h,r
        prev=ring


def uprights():
    global mode
    for mode in (16,17,18):
        profile=[(0,.321,None),(1,.321,stone)]
        if mode==16:
            profile=[(0,.47,None),(.10,.47,iron),(.135,.44,bright),(.26,.44,stone),(.33,.321,stone),(1,.321,stone)]
        if mode==18:
            profile=[(0,.321,None),(.68,.321,stone),(.82,.46,stone),(.91,.46,stone),(.93,.47,iron),(1,.47,iron)]
        # Close the capital, including when the awning above has been destroyed.
        if mode==18:
            profile.append((1,0,iron))
        lathe([.5,0,.5],X,-Z,profile,12,.5)
    mode=19
    lathe([.5,0,.5],X,-Z,[(0,.258,None),(.12,.258,iron),(.18,.19,iron),(.67,.17,0x445254),
          (.72,.17,bright),(.83,.096,iron),(1,.096,iron)],10)
    for x in (.34,.66):
        for z in (.34,.66): box(x-.027,0,z-.027,x+.027,.145,z+.027,0x725540)
    mode=20
    lathe([.5,0,.5],X,-Z,[(0,.096,None),(1,.096,iron)],10)
    mode='arm'
    lathe([.5,0,.5],X,-Z,[(0,.096,None),(.29,.096,iron),(.34,.08,bright),(.36,0,iron)],10)
    axis=np.array([.79,.46,0])
    lathe([.49,.26,.5],Z,np.cross(axis/np.linalg.norm(axis),Z),
          [(0,.076,None),(np.linalg.norm(axis),.057,iron)],8)
    box(1.15,.63,.31,1.95,.76,.69,0x414a4c)
    box(1.23,.56,.355,1.91,.63,.645,0xe5dcbb)
    box(1.22,.76,.34,1.84,.81,.66,iron)


def wheel(x,s):
    lathe([x,.35,1],X,s*Y,[(.68,.35,None),(.87,.35,rubber),(.91,.316,0x303033),
          (.92,.247,rubber),(.92,.225,bright),(.9,.203,iron),(.9,0,dark)],12)
    for j in range(6):
        a=j*pi/3+.2
        def at(r,da):
            return (x+r*cos(a+da),.35+r*sin(a+da),1+s*.914)
        face([at(.071,-.4),at(.2,-.21),at(.2,.21),at(.071,.4)],0x99958b,s*Z)
    lathe([x,.35,1],X,s*Y,[(.901,.09,None),(.922,.09,iron),(.938,.074,bright),(.938,0,iron)],6)


# First mesh cell, cabin base and top along X, height, lower/upper half-width, paint.
# The original sedan mesh remains at indices 0..15 (16..22 are column and lamp parts).
profiles = {
    'sedan': (0,1.32,3.99,1.94,3.27,1.483,.88,.723,(81,111,111)),
    'suv': (23,1.22,4.69,1.86,4.44,1.71,.88,.77,(95,104,71)),
    'pickup': (41,1.28,2.83,1.91,2.73,1.67,.88,.76,(142,65,48)),
    'van': (59,1.04,4.735,1.64,4.65,2.19,.895,.825,(76,98,139)),
    'ambulance': (85,1.04,4.735,1.64,4.65,2.31,.895,.84,(209,202,171)),
    'patrol': (111,1.22,4.69,1.86,4.44,1.71,.88,.77,(198,196,174)),
}


# Coarse solids share the same stations as the paint mesh. Slice sloping
# glazing by height, leaving the pickup's bed open to selection and movement.
def hulls(kind):
    _,a,b,c,d,top,w,r,_=profiles[kind]
    yield (.18,.182,.325,4.82,.72,1.675)
    yield (.104,.302,.175,4.896,.477,1.825)
    for x,x1,y,z in [(.16,.38,.817,.82),(.38,.9,.90,.89),(.9,1.35,.96,.91),
                     (1.35,3.98,.993,.92),(3.98,4.62,.975,.90),(4.62,4.84,.92,.82)]:
        yield (x,.225,1-z,x1,y,1+z)
    for x in (1.01,3.97):
        for z in (.08,1.68):
            yield (x-.18,0,z,x+.18,.24,z+.24)
            yield (x-.32,.15,z,x+.32,.56,z+.24)
    for z in (.007,1.863):
        yield (1.47,.963,z,1.654,1.079,z+.13)
    cut=.942 if kind=='sedan' else .918
    for j in range(6):
        t=(j+.5)/6
        side=w+(r-w)*t
        yield (a+(c-a)*t,cut+(top-cut)*j/6,1-side,b+(d-b)*t,cut+(top-cut)*(j+1)/6,1+side)
    yield (c,top,1-r,d,top+(.053 if kind=='sedan' else .048),1+r)
    if kind=='patrol':
        yield (2.06,top+.048,.30,2.36,top+.215,1.70)
    if kind=='suv':
        for z in (.59,1.59): yield (1.96,top+.048,z,4.3,top+.17,z+.08)
    if kind=='pickup':
        for z in (.104,1.776): yield (b-.02,.91,z,4.765,1.289,z+.12)
        yield (4.635,.91,.224,4.755,1.26,1.776)
        yield (b,.96,.224,4.635,1.027,1.776)
    if kind=='ambulance':
        yield (1.81,top+.048,.27,2.065,top+.234,1.73)
        yield (3.14,top+.048,.52,3.87,top+.18,1.48)


def write_geometry():
    source=ASSET.parents[2]/'java/com/ballistic/VehicleGeometry.java'
    lines=['package com.ballistic;', '', '// Generated by blockbench/gen_road_props.py in the same coordinates as road_props.bin.',
           'final class VehicleGeometry {']
    for kind,(start,*_) in profiles.items():
        lines.append(f'\tstatic final int {kind.upper()} = {start};')
    lines.append(f'\tstatic final int COUNT = {len(cells)};')
    lines.append('\tstatic final double[][][] HULLS = {')
    for kind in profiles:
        lines.append('\t\t{ // '+kind)
        for bounds in hulls(kind):
            lines.append('\t\t\t{'+', '.join(str(round(v,5)) for v in bounds)+'},')
        lines.append('\t\t},')
    lines.extend(['\t};','}'])
    source.write_text('\n'.join(lines)+'\n',encoding='utf8',newline='\n')


def cabin(kind):
    _,front,back,left,right,h,r,w,_=profiles[kind]
    high=kind in ('van','ambulance')
    lo=.918
    def width(y):
        return r+(w-r)*(y-lo)/(h-lo)
    for s in (-1,1):
        def side(a,b,c,d,y,t,mat,off=0):
            za=1+s*(width(y)+off)
            zb=1+s*(width(t)+off)
            face([(a,y,za),(b,y,za),(d,t,zb),(c,t,zb)],mat,s*Z)
        side(front,back,left,right,lo,h,paint)
        def pane(a,b,c,d,top):
            side(a,b,c,d,1.01,top,rubber,.009)
            side(a+.05,b-.04,c+.04,d-.04,1.052,top-.04,(2,0xb4c3c3),.016)
        pane(front+.16,2.52,left+.04,2.52,h-.23 if high else h-.06)
        side(2.52,2.538,2.52,2.538,.94,h-.034,rubber,.007)
        if kind in ('suv','patrol'):
            pane(2.57,3.5,2.57,3.5,1.64)
            pane(3.55,4.57,3.55,4.37,1.64)
        if kind=='suv':
            z=1+s*.63
            for x in (2,4.16): box(x,h,z-.04,x+.085,h+.12,z+.04,iron)
            box(1.96,h+.117,z-.036,4.3,h+.17,z+.036,rubber)
        if high:
            side(2.66,4.53,2.66,4.53,1.06,h-.12,0x43494a,.008)
            side(2.684,4.506,2.684,4.506,1.084,h-.144,paint,.014)
            side(2.7,2.86,2.7,2.86,1.18,1.23,rubber,.022)
            if kind=='ambulance':
                side(1.15,4.71,1.22,4.7,1.005,1.125,0xc53820,.026)
                side(3.48,3.68,3.48,3.68,1.25,1.94,0xb62118,.022)
                for x in (3.235,3.68):
                    side(x,x+.245,x,x+.245,1.495,1.695,0xb62118,.022)
            else:
                side(2.93,4.43,2.93,4.43,1.27,1.31,iron,.027)
                for y in (1.51,1.65,1.79): side(3.99,4.34,3.99,4.34,y,y+.052,dark,.022)
    for direction,start,end in [(-1,front,left),(1,back,right)]:
        def span(y,a,mat):
            def pt(t,s): return [start+(end-start)*(t-lo)/(h-lo),t,1+s*width(t)]
            face([pt(y,-1),pt(y,1),pt(a,1),pt(a,-1)],mat,direction*X)
        if high and direction>0:
            span(lo,h,paint)
            for z in (.25,1.06): box(4.695,1.32,z,4.748,1.99,z+.69,rubber)
            for z in (.30,1.11): box(4.749,1.37,z,4.756,1.94,z+.59,glass)
            box(4.722,.98,.981,4.756,h-.05,1.019,iron)
        else:
            border=h-(.21 if high else .055)
            span(lo,1.01,rubber)
            span(1.01,border,glass)
            span(border,h,paint)
    box(left,h,1-w,right,h+.048,1+w,paint)
    if kind=='pickup':
        box(back,.994,.12,4.76,.999,1.88,rubber)
        for z in (.104,1.776):
            box(back-.02,.91,z,4.765,1.26,z+.12,paint)
            box(back-.02,1.26,z,4.765,1.289,z+.12,rubber)
        box(4.635,.91,.224,4.755,1.26,1.776,paint)
        for k in range(7):
            z=.30+.22*k
            box(2.9,.999,z,4.61,1.027,z+.04,iron)
    if kind=='patrol':
        box(2.06,h+.048,.30,2.36,h+.11,1.70,rubber)
        for z,color in ((.32,0x953322),(.79,0xb2ab8f),(1.26,0x294676)):
            box(2.08,h+.11,z,2.34,h+.215,z+.42,color)
    if kind=='ambulance':
        box(1.81,h+.048,.27,2.065,h+.108,1.73,dark)
        for z,color in ((.29,0xa82017),(.78,0xd1cbbf),(1.27,0x224987)):
            box(1.83,h+.108,z,2.045,h+.234,z+.44,color)
        box(3.14,h+.048,.52,3.87,h+.18,1.48,bright)


def vehicle_mesh(kind):
    global mode,vehicle
    vehicle=kind
    mode='car'
    # Longitudinal stations describe the shoulder line and the two hood creases.
    stations=[(.16,.77,.78),(.38,.835,.89),(1.35,.935,.92),(2.65,.949,.92),
              (3.98,.949,.92),(4.62,.92,.89),(4.84,.85,.79)]
    def belt(x):
        return np.array([x,*[np.interp(x,*[np.array(stations)[:,j] for j in (0,i)]) for i in (1,2)]])
    def roof(x):
        p=belt(x)
        return p+[0,.044,-.108]
    for s in (-1,1):
        def side(p):
            return [p[0],p[1],1+s*p[2]]
        # Wheel openings are cut into the actual silhouette, with a recessed inner liner.
        profile=[(.16,.31),(.38,.225)]
        for x in (1.01,3.97):
            wheel(x,s)
            arch=[(x+.405*cos(i*pi/10),.345+.405*sin(i*pi/10)) for i in range(10,-1,-1)]
            profile.extend([(x-.405,.225),*arch,(x+.405,.225)])
            for a,b in zip(arch,arch[1:]):
                face([side((*a,belt(a[0])[2])),side((*b,belt(b[0])[2])),
                      side((*b,.65)),side((*a,.65))],dark,-Y)
        profile.extend([(4.62,.225),(4.84,.31)])
        for a,b in zip(profile,profile[1:]):
            if b[0]<=a[0]:
                face([side((*a,.65)),side((*a,.92)),side((*b,.92)),side((*b,.65))],dark,X*(b[1]-a[1]))
                continue
            cuts=[a]+[(x,a[1]+(b[1]-a[1])*(x-a[0])/(b[0]-a[0])) for x,_,_ in stations
                      if a[0]<x<b[0]]+[b]
            for start,end in zip(cuts,cuts[1:]):
                l,r=belt(start[0]),belt(end[0])
                face([side(l),side(r),side((*end,r[2])),side((*start,l[2]))],paint,s*Z)
                if start[1]<.34 and end[1]<.34:
                    face([side((*start,l[2])),side((*end,r[2])),side((*end,.64)),side((*start,.64))],iron,-Y)
        for a,b in zip(stations,stations[1:]):
            l,r=roof(a[0]),roof(b[0])
            face([side(a),side(b),side(r),side(l)],paint,Y)
            if s==1:
                face([side(l),side(r),side(r*[1,1,-1]),side(l*[1,1,-1])],paint,Y)
        def panel(x0,x1,h0,h1,w,mat):
            face([side((x0,h1,w)),side((x1,h1,w)),side((x1,h0,w)),side((x0,h0,w))],mat,s*Z)
        if kind=='patrol':
            panel(1.44,3.62,.536,.76,.926,0x223a59)
            panel(1.44,3.62,.55,.584,.929,0xb5a556)
            for j in range(3):
                panel(1.74+.17*j,1.82+.17*j,.61,.73,.929,0xb5b69f)
        panel(1.42,3.56,.245,.324,.924,iron)
        panel(1.42,3.56,.48,.521,.925,rubber)
        for x in (1.49,2.64,3.51):
            panel(x,x+.014,.32,.94,.923,0x263230)
        for x in (2.35,3.24):
            panel(x,x+.203,.78,.838,.927,dark)
            panel(x+.012,x+.19,.802,.829,.932,bright)
        # Four framed side lights, with a physical pillar between doors.
        def window(a,b,c,d,lo,hi,mat,w):
            def pt(x,h):
                return side((x,h,w-.29*(h-1)))
            face([pt(c,hi),pt(d,hi),pt(b,lo),pt(a,lo)],mat,s*Z)
        if kind=='sedan':
            window(1.32,3.99,1.94,3.27,.942,1.483,paint,.863)
            window(1.39,3.87,1.98,3.22,.98,1.456,rubber,.868)
            for a,b,c,d in [(1.46,2.56,2.01,2.56),(2.67,3.79,2.67,3.205)]:
                window(a,b,c,d,1.004,1.423,(2,0xb4c3c3),.871)
            panel(1.345,3.97,.944,.967,.887,bright)
        z=1+s*.928
        box(1.478,.982,z-.065,1.654,1.079,z+.065,iron)
        box(1.465,.963,min(z,1+s*.86),1.53,1.00,max(z,1+s*.86),dark)
    box(.18,.182,.325,4.82,.724,1.675,dark)
    if kind!='sedan':
        cabin(kind)
    else:
        for at,top,direction in [(1.32,1.94,-1),(3.99,3.27,1)]:
            def slope(t,width):
                h=.942+t*.541
                w=(.863-.29*(h-1))*width
                return [[at+(top-at)*t,h,1+s*w] for s in (-1,1)]
            for a,b,mat in [(0,.1,rubber),(.1,.94,glass),(.94,1,paint)]:
                l,r=slope(b,1)
                u,v=slope(a,1)
                face([l,r,v,u],mat,direction*X)
        for a,b,mat in [(1.94,2.065,paint),(2.065,3.15,paint),(3.15,3.27,paint)]:
            def top(x):
                return [[x,1.483 if x in (1.94,3.27) else 1.536,1+s*.723] for s in (-1,1)]
            l,r=top(a)
            u,v=top(b)
            face([l,r,v,u],mat,Y)
            for p,q,s in [(l,u,-1),(r,v,1)]:
                face([p,q,[q[0],1.478,q[2]],[p[0],1.478,p[2]]],paint,s*Z)
    for x,h,w,s in [(.16,.77,.78,-1),(4.84,.85,.79,1)]:
        def fascia(z0,z1,h0,h1,offset,mat):
            f=x+offset*s
            face([(f,h1,z0),(f,h1,z1),(f,h0,z1),(f,h0,z0)],mat,s*X)
        fascia(1-w,1+w,.31,h,0,paint)
        face([(x,h,1-w),(x,h,1+w),(x,h+.044,1+w-.108),(x,h+.044,1-w+.108)],paint,s*X)
        box(x-.056,.302,.175,x+.056,.477,1.825,iron)
        fascia(.18,1.82,.34,.42,.058,rubber)
        fascia(.801,1.199,.335,.458,.06,0xcac2a1)
        for t in (-1,1):
            z=1+t*.535
            fascia(z-.201,z+.201,h-.215,h-.032,.008,rubber)
            fascia(z-.185,z+.185,h-.194,h-.052,.012,0xe9dbb7 if s<0 else 0xb13224)
            z+=t*.146
            fascia(z-.038,z+.038,h-.194,h-.052,.016,0xe6822a)
        if s<0:
            fascia(.656,1.344,.499,.756,.01,dark)
            for y in (.521,.59,.66,.725): fascia(.657,1.343,y,y+.014,.015,0x888987)
            fascia(.95,1.05,.596,.692,.02,bright)
        else:
            fascia(.64,1.36,.618,.67,.01,iron)


if __name__=='__main__':
    atlas()
    for kind in profiles: vehicle_mesh(kind)
    uprights()
    write_geometry()
    for batch in cells:
        check_uvs(batch)
    with (ASSET/'relief/road_props.bin').open('wb') as out:
        for batch in cells:
            assert 0<len(batch)<4096
            out.write(struct.pack('>H',len(batch)))
            for color,q in batch:
                out.write(struct.pack('>I20f',0xff000000|color,*q.flatten()))
    print('Car, pillars and lamp:',[len(c) for c in cells])
    ref='ballistic:block/road_prop'
    write(ASSET/'blockstates/road_prop.json',{'variants':{'':{'model':ref}}})
    write(ASSET/'models/block/road_prop.json',dict(parent='minecraft:block/cube_all',textures={'all':ref}))
