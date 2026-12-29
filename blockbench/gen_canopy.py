"""Tileable leaf clusters with four transparent, feathered outer layers per species."""
from math import cos, sin, pi
from random import Random
from PIL import Image, ImageDraw
from gen_timber import TEX


def foliage(pine, rng, outer):
    # Paint through the edges for the repeating inner layer. Outer groups break up the silhouette.
    image = Image.new('RGBA', (64, 64), (0,0,0,0))
    draw = ImageDraw.Draw(image)
    palette = ([(19, 35, 32), (25, 47, 41), (33, 62, 53), (50, 80, 61), (70, 98, 72), (104, 128, 92)]
               if pine else [(23, 37, 27), (33, 49, 32), (45, 66, 38), (62, 83, 45), (85, 105, 55), (115, 133, 75)])
    def leaf(x, y, a, tone):
        dx,dy = sin(a),cos(a)
        if pine:
            for sign in (-1,1):
                for i in range(4):
                    t = i*1.3
                    b = a + sign*(.9-.14*i)
                    length = rng.uniform(2,4)
                    draw.line((x+t*dx,y+t*dy,x+t*dx+length*sin(b),y+t*dy+length*cos(b)),
                              palette[min(5,tone + rng.randint(0,1))])
        else:
            l = rng.uniform(3,5)
            w = rng.uniform(1.3,2.2)
            for sign in (-1,1):
                points = [(x,y),(x+dx*l*.25+dy*w*sign,y+dy*l*.25-dx*w*sign),
                          (x+dx*l*.72+dy*w*sign*.8,y+dy*l*.72-dx*w*sign*.8),(x+dx*l,y+dy*l)]
                draw.polygon(points,palette[tone+(sign<0)])
            if tone>=2:
                draw.point((x+dx,y+dy),palette[tone+1])

    centers = [(rng.uniform(20,44),rng.uniform(20,44)) for _ in range(10)] if outer else [
        (i+rng.uniform(-2,2),j+rng.uniform(-2,2)) for j in range(9,58,7) for i in range(9,58,7)]
    for x,y in sorted(centers,key=lambda p:-p[1]):
        base = rng.randint(1,4) if outer else rng.randint(0,3)
        for n in range(5 if pine else 7):
            a = rng.uniform(-1.36,1.36) if pine else rng.uniform(-pi,pi)
            d = rng.uniform(0,3.8)
            leaf(x+sin(a)*d,y+cos(a)*d,a,min(4,base + (n>3)))
    tile = image.crop((16,16,48,48))
    if outer:
        # Taper cutout edges so that sloping sprays end in clusters rather than square tips.
        for y in range(32):
            for x in range(32):
                if ((x-15.5)**2+(y-15.5)**2) > (14 + rng.uniform(-1.8,1.8))**2:
                    tile.putpixel((x,y), (0,0,0,0))
    return tile


def branch(pine, rng):
    """The vertical midrib is the seam shared by both wings of a folded spray."""
    image = Image.new('RGBA', (32, 32))
    pen = ImageDraw.Draw(image)
    colors = ([(23, 37, 29), (31, 55, 40), (43, 72, 53), (63, 94, 64), (94, 117, 75), (121, 142, 92)]
              if pine else [(29, 42, 24), (43, 61, 31), (61, 82, 42), (81, 103, 49),
                            (107, 126, 63), (142, 149, 80)])
    pen.line((15, 31, 15, 3), (70, 57, 37))
    pen.line((16, 31, 16, 19), (93, 76, 50))
    for i in range(9):
        for sign in (-1, 1):
            y = 30-i*2.9 + rng.uniform(-1, 1)
            dx = sign * (4 + sin((i+1)*pi/10)*rng.uniform(5, 9))
            dy = -rng.uniform(3.4, 7)
            pen.line((15.5, y, 15.5+dx, y+dy), (67, 61, 35))
            for j in range(9 if pine else 6):
                t = (j+1)/(10 if pine else 7)
                x, h = 15.5+dx*t, y+dy*t
                k = min(4, int(t*1.8 + i*.13 + rng.random()*2))
                a = sign*(.92+(-1 if j%2 else 1)*rng.uniform(.44, 1.2))
                ux, uy = sin(a), -cos(a)
                length = rng.uniform(2.7, 5.3)
                end = (x+ux*length, h+uy*length)
                if pine:
                    pen.line((x,h,*end),colors[k])
                    pen.line((x,h,x+length*(ux-.32*uy),h+length*(uy+.32*ux)),colors[k+1])
                else:
                    for side in (-1,1):
                        mid = (x+ux*length*.5+side*uy*1.7, h+uy*length*.5-side*ux*1.7)
                        pen.polygon([(x,h),mid,end],colors[k+(side==1)])
    return image


def generate():
    for key,pine in [('pine_needles',True),('oak_leaves',False)]:
        rng = Random(key)
        foliage(pine,rng,False).save(TEX/(key+'.png'))
        atlas = Image.new('RGBA',(64,64))
        for i in range(4):
            atlas.paste(foliage(pine,rng,True),(i%2*32,i//2*32))
        atlas.save(TEX/(key+'_sprays.png'))
        twigs = Image.new('RGBA',(128,128))
        for i in range(16):
            twigs.paste(branch(pine,rng),(i%4*32,i//4*32))
        twigs.save(TEX/(key+'_branches.png'))


if __name__ == '__main__':
    generate()
