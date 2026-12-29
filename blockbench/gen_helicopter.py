"""Stationary depot airlift. Metres, Y up, nose toward -X. Bake only occupied cells."""
from collections import defaultdict
from math import sin, cos, pi, floor
from pathlib import Path
import struct
import numpy as np
from gen_road_props import X,Y,Z,planar,split,check_uvs,METAL_ORIGIN,SIZE,ASSET,write

cells=defaultdict(list)
skin, trim, belly, black = 0x687057,0x414939,0x343a36,0x171b1c
metal, silver, ivory, red, amber = 0x535857,0xa19e8d,0xebe7d0,0xb43521,0xeab442
glass=0x254254

def face(points, tint, normal):
    p=np.array(points,dtype=float)
    # Triangulate twisted panels before UV projection.
    if len(p)>4:
        for i in range(1,len(p)-1): face(p[[0,i,i+1]],tint,normal)
        return
    if len(p)==4 and abs(np.cross(p[1]-p[0],p[2]-p[0])@(p[3]-p[0]))>1e-7:
        face(p[[0,1,2]],tint,normal)
        face(p[[0,2,3]],tint,normal)
        return
    uv=planar(p)
    if np.ptp(uv[:,1])>np.ptp(uv[:,0]): uv=uv[:,::-1]
    uv=METAL_ORIGIN+uv*min(64,110/max(.01,abs(uv[:,0]).max()),50/max(.01,abs(uv[:,1]).max()))
    poly=np.column_stack([p+[.5,0,.5],uv/SIZE])
    if np.cross(p[1]-p[0],p[2]-p[0])@normal<0: poly=poly[::-1]
    pieces=[poly]
    for axis in range(3):
        for k in range(floor(poly[:,axis].min())+1,floor(poly[:,axis].max())+1):
            pieces=[q for piece in pieces for q in split(piece,axis,k)]
    for piece in pieces:
        key=np.floor(piece[:,:3].mean(0)).astype(int)
        piece[:,:3]-=key
        assert piece.min()>-1e-6 and piece.max()<1.000001
        for q in ([piece] if len(piece)==4 else [piece[[0,j,j+1,j+1]] for j in range(1,len(piece)-1)]):
            if np.linalg.norm(np.cross(q[1,:3]-q[0,:3],q[2,:3]-q[0,:3]))>1e-8:
                assert np.cross(q[1,:3]-q[0,:3],q[2,:3]-q[0,:3])@normal>0, (points,normal)
                cells[tuple(map(int,key))].append((tint,q))

def prism(o,u,v,w,color):
    for a,b,c in [(u,v,w),(v,w,u),(w,u,v)]:
        for p,n in [(o,-c),(o+c,c)]:
            face([p,p+a,p+a+b,p+b],color,n)

def box(x,y,z,dx,dy,dz,color):
    prism(np.array([x,y,z]),X*dx,Y*dy,Z*dz,color)

def rod(a,b,r,col,n=8,r2=None):
    a,b=np.array(a),np.array(b)
    d=b-a
    axis=d/np.linalg.norm(d)
    u=np.cross(axis,Z if abs(axis[2])<.8 else Y)
    u/=np.linalg.norm(u)
    v=np.cross(axis,u)
    loop=[u*cos(t*2*pi/n)+v*sin(t*2*pi/n) for t in range(n)]
    s=r if r2 is None else r2
    for i,k in enumerate(loop):
        j=loop[i-1]
        face([a+r*j,a+r*k,b+s*k,b+s*j],col,k+j)
        face([a,a+r*j,a+r*k],col,-axis)
        face([b,b+s*j,b+s*k],col,axis)

# Lofted belly, sloping cockpit, squared cabin and tapering tail boom.
def station(x,low,high,w):
    h=high-low
    return [np.array([x,low+h*y,w*z]) for y,z in
            [(0,-.62),(0,.62),(.2,1),(.78,1),(1,.72),(1,-.72),(.78,-1),(.2,-1)]]

rings=[station(*s) for s in [
    (-4.68,1.15,1.62,.33),(-4.32,.85,1.89,.91),(-3.58,.63,2.73,1.13),
    (-3.18,.57,2.96,1.24),(-1.8,.57,2.96,1.24),(1.95,.57,2.96,1.24),
    (3.22,.94,2.74,1.02),(4.3,1.58,2.62,.58),(8.18,2.18,2.85,.30),
    (8.44,2.21,2.87,.29),(8.73,2.24,2.88,.28),(9.04,2.27,2.90,.26),(10.1,2.44,2.96,.22)]]
for i,(a,b) in enumerate(zip(rings,rings[1:])):
    for k in range(8):
        j=(k+1)%8
        # Each ring starts along +Z at the keel. Its outward normal is -Y there.
        normal=np.cross(X,a[j]-a[k])
        assert normal@(a[k]-np.mean(a,axis=0))>0, (i,k)
        col=belly if k==0 else trim if k in (1,7) else skin
        if i in (1,2) and k in (3,4,5): col=glass
        if i in (8,10): col=amber
        face([a[k],a[j],b[j],b[k]],col,normal)
for ring,n in [(rings[0],-X),(rings[-1],X)]:
    for i in range(8): face([np.mean(ring,0),ring[i-1],ring[i]],trim,n)

# Glazing forms the shell itself. Follow the two slopes with mullions,
# so neither an opaque skin nor intersecting decals cover the windscreen.
box(-3.23,2.945,-.94,.26,.09,1.88,trim)
for ring in (rings[1],rings[3]):
    for j in range(3,6): rod(ring[j],ring[j+1],.034,black,6)
for a,b in zip(rings[1:3],rings[2:4]):
    for j in range(3,7): rod(a[j],b[j],.033,black,6)
    rod((a[4]+a[5])/2,(b[4]+b[5])/2,.044,black,8)
for s in [-1,1]:
    rod([-4.35,1.92,.47*s],[-3.9,2.432,.23*s],.018,metal,5)
    # Cockpit and sliding cabin doors, narrow seals and raised window surrounds.
    for lo,hi in [(-3.15,-1.83),(-1.69,.12),(.15,1.89)]:
        box(lo,.99,1.238*s,hi-lo,1.47,.026*s,trim)
        box(lo+.025,1.02,1.26*s,hi-lo-.05,1.39,.018*s,skin)
        box(lo+.115,1.58,1.276*s,hi-lo-.23,.78,.027*s,black)
        box(lo+.16,1.62,1.302*s,hi-lo-.32,.70,.012*s,glass)
        box(hi-.37,1.41,1.28*s,.26,.05,.06*s,silver)
    for y in [1.01,2.45]: box(-1.77,y,1.24*s,3.91,.04,.078*s,metal)
    # Rescue crosses on each sliding door, struts and boarding steps.
    box(-1.12,1.07,1.28*s,.45,.45,.02*s,ivory)
    box(-.965,1.10,1.301*s,.14,.39,.01*s,red)
    box(-1.09,1.23,1.302*s,.39,.13,.012*s,red)
    rod([-1.61,.59,1.56*s],[1.45,.59,1.56*s],.042,metal)
    for x in [-1.58,.06,1.43]:
        rod([x,.78,.94*s],[x,.59,1.56*s],.034,metal)
    # Twin turboshafts, intake collars, ribbed cowl and swept exhausts.
    z=.64*s
    rod([-1.35,2.91,z],[1.8,2.91,z],.44,trim,12)
    rod([-1.39,2.91,z],[-1.28,2.91,z],.38,metal,12)
    rod([-1.40,2.91,z],[-1.39,2.91,z],.32,black,12)
    rod([-1.45,2.91,z],[-1.4,2.91,z],.11,silver)
    for i in range(7): box(.87+i*.105,2.81,1.065*s,.052,.19,.03*s,black)
    rod([1.72,2.96,z],[2.55,3.05,1.05*s],.31,metal,12,.24)
    rod([2.5,3.05,1.03*s],[2.56,3.055,1.055*s],.202,black,12)
    # Equipment bay hatch, louvres, rescue livery and lower rub rails.
    def hull(x,y):
        return np.array([x,y,s*(1.255-(x-1.95)*.22/1.27)])
    def stencil(x,y,w,h,tint):
        face([hull(x,y),hull(x+w,y),hull(x+w,y+h),hull(x,y+h)],tint,s*Z)
    for i,line in enumerate(['1110111','1010001','1010010','1010100','1110100']):
        for j,lit in enumerate(line):
            if lit=='1': stencil(2.24+(j if s>0 else 6-j)*.096,1.87-i*.096,.096,.096,ivory)
    for k in range(6): stencil(2.22+.12*k,2.05,.069,.18,black)
    box(-3.18,1.06,1.28*s,1.32,.105,.02*s,amber)
    box(-3.16,.925,1.20*s,5.1,.055,.056*s,trim)
    box(-2.79,2.42,1.22*s,.2,.065,.08*s,red if s>0 else 0x57b799)
    rod([-4.29,1.32,.705*s],[-4.435,1.315,.71*s],.116,ivory)
    # Wheeled undercarriage.
    for x,r,w in [(-3,.27,1.01),(2.34,.39,1.52)]:
        rod([x-.39,1.15,.85*s],[x,r,w*s],.079,metal)
        rod([x+.35,.84,.83*s],[x,r,w*s],.055,silver)
        rod([x,r,(w-.135)*s],[x,r,(w+.135)*s],r,black,16)
        rod([x,r,(w+.135)*s],[x,r,(w+.15)*s],r*.53,metal,12)
        rod([x,r,(w+.15)*s],[x,r,(w+.176)*s],r*.24,silver)
    box(7.45,2.67,.16*s,1.04,.103,1.98*s,skin)
    box(7.45,2.66,2.14*s,1.04,.13,.122*s,red if s<0 else amber)
    rod([-3.10,1.47,1.21*s],[-3.43,1.91,1.57*s],.025,black)
    box(-3.51,1.86,1.55*s,.17,.27,.055*s,trim)
box(-.83,2.91,-.43,1.61,.51,.86,skin)
rod([-4.25,1.03,0],[-4.47,.81,0],.192,black)
rod([-4.48,.89,0],[-4.58,.84,0],.129,ivory)
rod([2.8,2.64,0],[3.13,3.64,0],.026,black)
# High swept fin and four-blade anti-torque rotor.
prism(np.array([9.11,2.62,-.11]),X*.92,X*.78+Y*2.02,Z*.22,skin)
box(9.86,4.61,-.12,.99,.12,.24,amber)
rod([10.1,4.02,-.40],[10.1,4.02,.29],.135,metal)
rod([0,3.31,0],[0,4.20,0],.14,metal)
for y,r in [(3.58,.32),(3.94,.28),(4.08,.38)]:
    rod([0,y,0],[0,y+.11,0],r,trim,12)
for i in range(4):
    a=i*pi/2+.41
    for hub,u,v,span,chord,h in [
        (np.array([0,4.09,0]),X*cos(a)+Z*sin(a),Z*cos(a)-X*sin(a),7.9,.43,.068),
        (np.array([10.1,4.02,-.32]),X*cos(a)+Y*sin(a),Y*cos(a)-X*sin(a),1.49,.16,.044)]:
        n=np.cross(u,v)
        root=span*.108
        rod(hub,hub+root*u,h,metal)
        for lo,hi,col in [(root,span*.944,black),(.944*span,span,amber)]:
            prism(hub+u*lo-v*chord/2-n*h/2,u*(hi-lo),v*chord,n*h,col)
    rod([.17*cos(a),3.56,.17*sin(a)],[.77*cos(a),4.09,.77*sin(a)],.043,silver)

# One local bound per occupied cell. Keep empty space below the belly and between rotor blades.
rows=[]
with (ASSET/'relief/helicopter.bin').open('wb') as out:
    for key,batch in sorted(cells.items()):
        check_uvs(batch)
        pts=np.vstack([q[:,:3] for _,q in batch])
        lo=np.clip(pts.min(0),0,.99)
        hi=np.clip(pts.max(0),lo+.01,1)
        rows.append('        {'+', '.join(map(str,key))+', '+', '.join(f'{v:.5f}' for v in [*lo,*hi])+'}')
        assert 0<len(batch)<4096
        out.write(struct.pack('>H',len(batch)))
        for col,q in batch: out.write(struct.pack('>I20f',0xff000000|col,*q.flatten()))
path=Path(__file__).resolve().parents[1]/'src/main/java/com/ballistic/HelicopterGeometry.java'
path.write_text('package com.ballistic;\n\n// Generated by blockbench/gen_helicopter.py. Cell offsets and local bounds.\n'
                'final class HelicopterGeometry {\n    static final double[][] CELLS = {\n'+',\n'.join(rows)+'\n    };\n}\n',encoding='utf8')
write(ASSET/'blockstates/helicopter.json',{'variants':{'':{'model':'ballistic:block/road_prop'}}})
print(len(rows),'cells,',sum(map(len,cells.values())),'faces')
