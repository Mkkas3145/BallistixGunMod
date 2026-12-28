"""Pixel illustrations for the food and drink model generators. Logical UVs stay on a 128 grid."""
from math import sin, cos, pi
from random import Random
from PIL import Image, ImageDraw

# 5x7 lettering, encoded by rows for crisp labels at small mip levels.
alphabet = {
    "A":"0e11111f111111","B":"1e11111e11111e","C":"0f10101010100f","D":"1e11111111111e",
    "E":"1f10101e10101f","F":"1f10101e101010","G":"0f10101711110f","H":"1111111f111111",
    "I":"0e04040404040e","J":"0702020212120c","K":"11121418141211","L":"1010101010101f",
    "M":"111b1515111111","N":"11191515131111","O":"0e11111111110e","P":"1e11111e101010",
    "Q":"0e11111115120d","R":"1e11111e141211","S":"0f10100e01011e","T":"1f040404040404",
    "U":"1111111111110e","V":"11111111110a04","W":"1111111515150a","X":"11110a040a1111",
    "Y":"11110a04040404","Z":"1f01020408101f"," ":"00000000000000"
}
cream, navy, gold = "fff7dd","122439","ffca40"


def tone(color, delta):
    return bytes(max(0,min(255,v+int(delta))) for v in bytes.fromhex(color)).hex()


class Art:
    def __init__(self,w,h,base):
        self.im = Image.new("RGB",(w,h),"#"+base)
        self.d = ImageDraw.Draw(self.im)
        self.w,self.h = w,h

    def box(self,x,y,w,h,c):
        self.d.rectangle((x,y,x+w-1,y+h-1),fill="#"+c)

    def oval(self,x,y,rx,ry,c):
        self.d.ellipse((x-rx,y-ry,x+rx,y+ry),fill="#"+c)

    def poly(self,c,*points):
        self.d.polygon(points,fill="#"+c)

    def word(self,x,y,text,c,scale=1,slant=False,compact=False):
        width = (6*len(text)-1)*scale
        left = x - width//2
        if compact:
            left = x - round(width*.4)
        for i,ch in enumerate(text):
            for j,row in enumerate(bytes.fromhex(alphabet[ch])):
                for k in range(5):
                    if row & (16>>k):
                        dx = (6-j)//3 if slant else 0
                        u = (6*i+k+dx)*scale
                        self.box(left+(round(u*.8) if compact else u),y+j*scale,scale,scale,c)

    def print_panel(self,x,y,w,h):
        self.box(x,y,w,h,cream)
        self.box(x+1,y+1,w-2,3,navy)
        for i in range(y+6,y+h-8,3):
            self.box(x+2,i,w-9-i%3,1,"687079")
            self.box(x+w-5,i,3,1,navy)
        for i in range(2,w-2):
            if i%5 in (1,2,4): self.box(x+i,y+h-7,1,6,navy)

    def finish(self,texture,region,shine=0):
        random=Random(42)
        for y in range(self.h):
            for x in range(self.w):
                v = random.randint(-3,3) + 7-14*y/self.h
                if shine:
                    v+=shine*(.8 if x in range(39,43) else .36 if x in (44,45,78,79) else -.3 if x in range(90,101) else 0)
                self.im.putpixel((x,y),tuple(min(255,max(0,t+round(v))) for t in self.im.getpixel((x,y))))
        x,y,w,h=region
        texture.paste(self.im.resize((2*w,2*h),Image.Resampling.NEAREST),(2*x,2*y))


def fruit(a,x,y,r,color):
    a.oval(x,y,r,r,"ee7612" if color==gold else "25873a")
    a.oval(x,y,r-2,r-2,cream)
    a.oval(x,y,r-3,r-3,color)
    for i in range(8):
        t=i*pi/4
        a.d.line((x,y,x+round((r-2)*sin(t)),y+round((r-2)*cos(t))),fill="#fff3c2")
    a.oval(x,y,2,2,cream)
    a.poly("27763d",(x,y-r),(x+3,y-r-5),(x+11,y-r-6),(x+8,y-r-1))
    a.box(x+4,y-r-3,4,1,"a3db57")


def drinks(tex,name,base,accent,ink):
    out=tex.resize((256,256),Image.Resampling.NEAREST)
    can=name in ("energy_drink","beer","canned_coffee")
    h=70 if can else 60
    a=Art(128,h,base)
    x=60
    b,o,p,w=a.box,a.oval,a.poly,a.word
    for i in range(7):
        b(82,11+i*4,15-i%4*2,1,ink)
    if name=="water":
        for j,c in enumerate(("7ad7f5","3c95d8","1d589d")):
            p(c,(26,37),(45,13+j*6),(51,22+j*4),(61,6+j*6),(77,25+j*4),(84,17+j*6),(94,37))
        p("ffffff",(52,17),(61,6),(71,18),(64,15),(62,19),(59,14))
        b(0,31,128,17,"153f7b")
        w(x,33,"AQUA","ffffff",2,compact=True)
        for i in range(128):
            b(i,51+round(2*sin(i*.2)),1,2,"99ebff")
    elif name=="cola":
        for i in range(128):
            b(i,39+round(4*sin(.14*i)),1,7,cream)
            b(i,49+round(4*sin(.14*i)),1,2,"ff9a51")
        w(x,6,"CLASSIC",cream)
        w(x,20,"COLA","78121a",2,True,True)
        w(x,18,"COLA","ffffff",2,True,True)
        for i,j in [(45,15),(72,11),(78,34),(42,37)]:o(i,j,1,1,cream)
    elif name in ("orange_juice","fanta","cider"):
        lime=name=="cider"
        for i in range(128):
            b(i,42+round(6*sin(.13*i)),1,16,"a7dc42" if lime else "ff9a1c")
        fruit(a,60,39,13 if name=="orange_juice" else 15,"bdda34" if lime else gold)
        if name=="orange_juice":
            w(x,5,"ORANGE","a93709")
            w(x,13,"JUICE","c45112")
        else:
            p("13395d",(35,11),(86,6),(83,21),(36,26))
            w(x,13,"CIDER" if lime else "FIZZ","ffffff",1,True)
        for i,j in ((41,29),(78,37),(44,47),(74,26)):
            o(i,j,1,1,"ffffff")
    elif name=="energy_drink":
        for i in (11,22,37,72,86,98):
            p("1e5684",(i,65),(i+10,39),(i+4,62))
        p("3094dd",(46,43),(58,8),(77,8),(65,25),(73,25),(50,50))
        p(accent,(49,30),(61,6),(72,6),(61,23),(70,23),(50,47),(57,30))
        w(x,49,"VOLT","ffffff",2,True,True)
    elif name=="beer":
        b(0,6,128,56,"f4d062")
        for i in range(0,128,4):b(i,7,1,54,"deb040")
        o(x,33,19,24,"8e4a19")
        o(x,33,17,22,cream)
        for j in range(3):
            for d in (-1,1):o(x+d*3,16+j*4,2,2,"c4821b")
        b(38,28,44,14,"204f40")
        w(x,31,"LAGER",cream)
        w(x,44,"GOLD","93561e")
    else:
        b(0,6,128,54,"382338")
        for i in (10,13,55,58):b(0,i,128,1,"d99c59")
        o(60,28,13,10,"a96833")
        o(60,27,11,8,"e8af64")
        p("663116",(51,34),(58,26),(70,21),(61,29))
        w(x,41,"COFFEE",cream)
    a.print_panel(5,7,24,h-15)
    for j in (0,h-3):
        b(0,j,128,3,accent)
        b(0,j+1,128,1,tone(accent,-28))
    a.finish(out,(0,0,128,32),22)
    # Long reflections and moulded grooves on the exposed bottle wall.
    if not can:
        for u in range(256):
            for v in range(64,192):
                if 96<=v<128:continue
                d=22 if u%108 in (0,1,2,6) else -12 if u%108 in (9,10) else 0
                if v in (78,89,165,175,185):d-=22
                if v in (79,90,166,176,186):d+=24
                out.putpixel((u,v),tuple(max(0,min(255,q+d)) for q in out.getpixel((u,v))))
    return out


def carton(tex,name,base,accent,ink):
    out=tex.resize((256,256),Image.Resampling.NEAREST)
    a=Art(40,74,base)
    b,o,p,w=a.box,a.oval,a.poly,a.word
    b(0,0,40,4,accent)
    b(0,57,40,17,accent)
    for u in range(40):
        b(u,53+round(3*sin(.2*u)),1,6,accent)
    w(20,8,{"milk":"FRESH","banana_milk":"BANANA","choco_milk":"COCOA"}[name],ink)
    w(20,63,"MILK",ink if name=="banana_milk" else cream)
    if name=="milk":
        o(20,36,17,17,"86cef4")
        for d in (-1,1):
            o(20+d*12,29,4,4,navy)
            o(20+d*6,25,2,4,gold)
        o(20,36,11,11,"faf7e8")
        o(25,32,5,6,navy)
        for i in (15,25):b(i-1,33,2,3,navy if i==15 else cream)
        o(20,41,8,5,"f7afa3")
        for i in (17,23):b(i,40,1,2,"823938")
    elif name=="banana_milk":
        o(20,36,16,16,"27856c")
        p("d1870e",(7,33),(12,37),(24,36),(29,24),(32,32),(26,44),(14,45),(8,39))
        p("ffdd39",(7,32),(14,36),(24,33),(29,23),(31,32),(25,41),(14,43),(9,38))
        b(27,21,3,4,ink)
        b(13,38,9,2,cream)
    else:
        o(20,36,16,16,"c6824a")
        for i in (10,21):
            for j in (24,33,42):
                b(i,j,10,8,"482020")
                b(i+1,j+1,8,5,"894425")
                b(i+1,j+1,7,1,"eda15f")
    a.finish(out,(0,24,40,40))
    a=Art(40,74,base)
    a.print_panel(6,9,28,46)
    a.box(0,57,40,17,accent)
    a.finish(out,(40,24,40,40))
    a=Art(40,24,accent)
    a.word(20,8,"MILK",ink if name=="banana_milk" else cream)
    a.finish(out,(40,0,40,24))
    return out

def tin(tex,name,base,accent,ink,food):
    out=tex.resize((256,256),Image.Resampling.NEAREST)
    name=name.removeprefix("canned_")
    a=Art(256,56,base)
    b,o,p,w=a.box,a.oval,a.poly,a.word
    b(0,0,256,4,accent)
    b(0,52,256,4,accent)
    a.print_panel(12,7,42,42)
    for i in range(6):b(177,12+i*6,42-i%4*5,2,ink)
    o(120,27,42,23,accent)
    o(120,27,39,21,cream)
    if name in ("tuna","saury"):
        y=21
        p("193854",(93,11),(107,y),(93,32))
        o(124,y,24,8 if name=="tuna" else 5,"276383")
        o(124,y+3,22,4,"79bad6")
        p("193854",(111,17),(119,8),(128,17))
        o(137,y-2,2,2,navy)
        p("193854",(114,25),(125,22),(119,29))
    elif name=="ham":
        for i in (0,4,8):
            b(98+i,12+i,36,12,"9a442b")
            b(100+i,13+i,32,9,"f58e85")
            b(102+i,15+i,29,2,"ffd4ab")
    elif name=="corn":
        p("297b33",(95,14),(129,25),(145,11),(133,28),(110,31))
        for i in range(8):
            for j in range(3):
                b(102+i*5,14+j*4,4,4,"efa912")
                b(102+i*5,14+j*4,3,2,"ffe741")
    elif name=="beans":
        for i in range(3):
            for j in range(2):
                x,y=103+i*13+j*5,16+j*9
                o(x,y,6,4,"8c231e")
                o(x-1,y-1,4,2,"d86537")
                o(x+1,y+3,2,1,cream)
    else:
        for x in (110,127):
            o(x,21,11,10,"ff9431")
            o(x-2,21,8,8,"ffcc3e")
            o(x+1,22,4,4,"df6322")
        p("348848",(128,14),(132,8),(144,9),(139,14))
    b(82,31,76,16,navy)
    w(120,32,name.upper(),cream,2)
    a.finish(out,(0,0,128,32),24)
    # The top of the contents is divided into sixteen UV wedges.
    rng=Random(name)
    for x in range(0,256,16):
        for j in range(12):
            px=x+rng.randrange(12)
            py=192+rng.randrange(13)
            ImageDraw.Draw(out).ellipse((px,py,px+3,py+2),fill="#"+tone(food,rng.randrange(-48,42)))
    return out


def snack(tex,name,base,accent,ink,piece,detail):
    out=tex.resize((256,256),Image.Resampling.NEAREST)
    bag=name in ("gummy","potato_chips")
    h=60 if bag else 48
    a=Art(48,h,base)
    b,o,p,w=a.box,a.oval,a.poly,a.word
    for i in range(0,48,8):
        p(tone(base,16),(24,26),(i,0),(i+4,0))
        p(tone(base,-12),(24,26),(i,h),(i+4,h))
    b(0,4,48,13,accent)
    b(0,17,48,2,navy)
    text={"choco_chip_cookie":"COOKIE","cracker":"CRACKER","potato_chips":"CHIPS","gummy":"GUMMY"}[name]
    w(24,7,text,cream if name=="potato_chips" else navy)
    if name=="choco_chip_cookie":
        for x,y in ((31,29),(17,34)):
            o(x,y,11,10,"85441d")
            o(x,y-2,10,9,piece)
            for dx,dy in [(-4,-5),(0,2),(6,-2),(-6,1),(2,-7)]:o(x+dx,y+dy,1,1,detail)
    elif name=="cracker":
        for x,y in ((7,24),(20,21)):
            b(x,y,20,19,"98441c")
            b(x+1,y+1,18,16,piece)
            for i in (3,8,13):
                for j in (3,8,13):b(x+i,y+j,2,2,detail)
    elif name=="potato_chips":
        o(24,35,18,15,"b0421a")
        for x,y in [(18,29),(28,35),(14,42)]:
            o(x,y,11,6,"a85512")
            o(x,y-2,11,6,"ffdd75")
            for i in range(-6,7,3):b(x+i,y-6,1,8,"f4b427")
    else:
        for x,y,c in ((13,31,"ffb820"),(35,31,"52e88c"),(24,42,"ff4938")):
            for dx,dy,r in ((-4,-6,3),(4,-6,3),(0,-3,6),(0,5,5),(-4,9,3),(4,9,3)):
                o(x+dx,y+dy,r,r,tone(c,-49))
                o(x+dx,y+dy-1,r-1,r-1,c)
            b(x-3,y-6,2,2,cream)
            for dx in (-2,2):b(x+dx,y-4,1,2,navy)
    if bag:
        for x in range(0,48,2):
            for y in (0,h-4):b(x,y,1,4,tone(base,-45))
        b(2,19,2,30,tone(base,48))
    a.finish(out,(0,0,48,48))
    a=Art(40,24,accent)
    a.word(20,8,text if len(text)<7 else "CRISP",navy)
    a.finish(out,(80,0,32,48))
    a=Art(36,22,"543521")
    for j in range(3):
        for i in range(5):
            c=piece if name!="gummy" else ("f64948","f4ce39","42d899")[(i+j)%3]
            a.oval(4+7*i,4+7*j,3,3,c)
            a.box(2+7*i,2+7*j,3,1,tone(c,34))
    a.finish(out,(0,76,36,22))
    for i in range(8):
        for j in range(8):
            out.putpixel((66+i,130+j),tuple(bytes.fromhex(tone(base,32))))
    return out


def bar(tex,name,base,accent,ink):
    out=tex.resize((256,256),Image.Resampling.NEAREST)
    a=Art(32,86,base)
    choco=name=="choco_bar"
    for i in range(-30,86,8):
        a.poly(tone(base,13),(0,i),(31,i+21),(31,i+26),(0,i+5))
    for y in (4,78):a.box(0,y,32,3,accent)
    for x in (1,29):a.box(x,6,1,72,tone(base,48))
    a.box(2,10,28,15,accent)
    a.word(16,14,"DARK" if choco else "OATS",navy)
    if choco:
        for x in (6,17):
            for y in (31,42,53):
                a.box(x,y,10,10,"361819")
                a.box(x+1,y+1,8,7,"914923")
                a.box(x+1,y+1,6,1,"e99c5a")
        a.word(16,67,"COCOA",cream)
    else:
        for i in range(5):
            y=30+i*6
            a.oval(12,y,3,3,gold)
            a.oval(20,y+2,3,3,"f6d883")
        a.box(15,30,2,32,cream)
        a.word(16,67,"FUEL",cream)
    a.finish(out,(0,0,48,48))
    a=Art(32,12,tone(base,-25))
    for x in range(0,32,3): a.box(x,0,1,12,tone(base,22))
    a.finish(out,(0,84,32,12))
    return out


# Twelve-pixel Hangul labels, independent of the host's installed fonts.
def hangul(a, text, y, color):
    for i,ch in enumerate(text):
        x=(a.w-14*len(text))//2+1+14*i
        def b(u,v,w,h):
            a.box(x+u,y+v,w,h,color)
        def circle(u,v,w,h):
            b(u+1,v,w-2,2)
            b(u+1,v+h-2,w-2,2)
            b(u,v+1,2,h-2)
            b(u+w-2,v+1,2,h-2)
        if ch in "초콘":
            b(1,2,10,2)
            if ch=="초":
                b(4,0,4,2)
                for j in range(4):
                    b(4-j,4+j,2,1)
                    b(6+j,4+j,2,1)
                b(5,7,2,4)
                b(0,10,12,2)
            else:
                b(1,0,10,1)
                b(9,0,2,5)
                b(5,4,2,2)
                b(0,6,12,2)
                b(1,9,2,3)
                b(1,11,10,2)
        elif ch=="코":
            b(1,0,10,2)
            b(9,2,2,6)
            b(1,4,9,2)
            b(5,6,2,5)
            b(0,10,12,2)
        elif ch=="이":
            circle(0,1,8,10)
            b(10,0,2,13)
        else:
            if ch=="양":
                circle(0,0,7,7)
            elif ch in "갱건":
                b(0,0,6,2)
                b(4,2,2,3)
                b(2,4,3,2)
                b(0,5,3,2)
            elif ch in "파팝":
                h=10 if ch=="파" else 6
                b(0,0,8,2)
                b(1,2,2,h-3)
                b(5,2,2,h-3)
                b(0,h-2,8,2)
            elif ch=="빵":
                for j in (0,4):
                    b(j,0,1,7)
                    b(j+2,0,1,7)
                    b(j,3,3,1)
                    b(j,5,3,2)
            if ch=="갱":
                b(7,0,2,7)
                b(10,0,2,7)
                b(9,2,1,2)
            elif ch=="건":
                b(9,0,2,9)
                b(6,3,3,1)
                b(1,8,2,5)
                b(2,11,9,2)
            else:
                b(8 if ch!="파" and ch!="팝" else 9,0,2,13 if ch=="파" else 7)
                b(10,1 if ch=="양" else 3,2,2)
                if ch=="양": b(10,5,2,2)
            if ch in "양갱빵":
                circle(2,8,9,5)
            if ch=="팝":
                b(2,7,2,6)
                b(9,7,2,6)
                b(3,9,7,1)
                b(3,11,7,2)


def specialty(name,base,accent,ink,*_):
    out=Image.new("RGB",(256,256),"#"+base)
    pie=name=="choco_pie"
    jelly=name=="yokan"
    corn=name=="popcorn"
    a=Art(40,104,base) if jelly else Art(72,72 if pie else 90,base)
    b,o,p,w=a.box,a.oval,a.poly,a.word
    if jelly:
        for j in range(0,104,6):
            for i in range(-4,42,8):
                o(i+j%4,j,4,3,"752543")
                o(i+j%4,j,3,2,base)
        for y in (2,99): b(0,y,40,3,accent)
        b(3,10,34,32,accent)
        b(4,11,32,30,"fff1c9")
        hangul(a,"양갱",16,"52152e")
        w(20,32,"BEAN","922938")
        for x,y in ((15,57),(6,67)):
            p("421022",(x,y),(x+18,y+3),(x+18,y+15),(x,y+12))
            p("af4e5c",(x,y),(x+7,y-6),(x+25,y-3),(x+18,y+3))
            p("63142e",(x+18,y+3),(x+25,y-3),(x+25,y+9),(x+18,y+15))
            b(x+5,y-2,7,1,"f09288")
        w(20,87,"YOKAN",cream)
    elif pie:
        for x in range(-90,100,12):p("aa162d",(x,72),(x+7,72),(43,0))
        for y in (2,68):b(0,y,72,2,accent)
        w(36,7,"CHOCO PIE",accent)
        hangul(a,"초코파이",17,cream)
        for x,y,r in ((46,43,18),(26,52,21)):
            for dy,c in ((6,"401c1b"),(4,"96532c"),(2,"fff1d1"),(-1,"edaf6c"),(-4,"54201d"),(-6,"793426")):
                o(x,y+dy,r,9,c)
            o(x-5,y-10,9,2,"a95232")
            b(x-10,y-11,7,1,"ffb878")
    elif corn:
        for x in range(0,72,12):b(x,0,6,90,cream)
        for radius,c in ((34,navy),(32,accent),(30,base)):
            o(36,32,radius,radius-9,c)
        hangul(a,"팝콘",16,cream)
        w(36,34,"POPCORN",cream)
        for x,y in ((15,65),(38,57),(56,63),(27,71),(49,73)):
            for dx,dy in ((-7,0),(5,-3),(-1,-6),(1,4)):
                o(x+dx,y+dy,7,7,"bd6820")
                o(x+dx,y+dy-2,6,6,"ffdb78")
                o(x+dx,y+dy-4,5,4,cream)
            o(x,y,3,2,"d68820")
    else:
        for j in range(27):
            x,y=(j*31)%72,(j*13)%90
            b(x,y,13,6,"505933")
            b(x-5,y+3,11,5,"303e29")
        b(5,8,62,34,accent)
        b(7,10,58,30,base)
        hangul(a,"건빵",14,cream)
        w(36,30,"HARDTACK",accent)
        for x,y in ((9,49),(36,45),(30,65),(15,59)):
            for dy,c in ((4,"753816"),(2,"bc722c"),(0,"f9c470")):
                b(x,y+dy+2,25,11,c)
                b(x+2,y+dy,21,15,c)
            b(x+3,y+1,18,2,cream)
            for dx in (7,16):o(x+dx,y+7,1,2,"89421b")
    a.finish(out,(0,0,48,48))
    label={"choco_pie":"CHOCO PIE","hardtack":"HARDTACK","popcorn":"POPCORN","yokan":"YOKAN"}[name]
    side=Art(32,64,base)
    side.print_panel(3,6,26,53)
    side.finish(out,(48,0,32,48))
    lid=Art(64,32,base)
    lid.word(32,12,label,ink)
    for y in (3,27):lid.box(0,y,64,2,accent)
    lid.finish(out,(80,0,32,48))
    inside=Art(48,24,"39221d")
    for j in range(3):
        for i in range(4):
            x,y=6+i*12,4+j*8
            if pie:
                inside.oval(x,y,5,3,"884531")
                inside.box(x-3,y-2,5,1,"cb8360")
            elif corn:
                for dx,dy in ((-3,1),(2,1),(0,-2)):inside.oval(x+dx,y+dy,3,3,cream)
                inside.box(x,y,3,2,"eba52d")
            else:
                inside.box(x-5,y-3,10,6,"e3a351")
                for dx in (-2,2):inside.box(x+dx,y,1,1,"75401e")
    inside.finish(out,(0,76,36,22))
    colors=[base,accent,tone(base,-24),tone(base,22),"572521","8d4930","fff0cd","dfa458",
            "ffc875","854322","fff9de","ffe397","d2852f","56162a","84334a","b75a67"]
    for i,c in enumerate(colors):
        Art(8,8,c).finish(out,(8*i,64,8,8))
    return out
