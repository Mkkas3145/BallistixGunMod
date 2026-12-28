"""야전삽과 쇠파이프. 손잡이 원점 (8, 0, 8), 자루 축 +Y."""
import math
import os
import random
from gen_shotgun import g

g.TEX = 512
g.MATS.update({
    "olive": ((81, 91, 59, 255), 6),
    "rim": ((49, 57, 38, 255), 4),
    "edge": ((165, 175, 172, 255), 6),
    "steel": ((93, 102, 106, 255), 7),
    "oxide": ((132, 72, 40, 255), 9),
    "iron": ((49, 54, 59, 255), 4),
    "bore": ((23, 24, 26, 255), 2),
    "wrap": ((46, 42, 40, 255), 4),
    "sand": ((204, 179, 112, 255), 4),
})


def block(name, mat, x, y, width, height, depth, angle=0):
    g.box(name, mat, 22-depth/2, 22+depth/2, y-10-height/2, y-10+height/2,
          x-width/2, x+width/2, rot=("z", angle, (x, y-10, 22)) if angle else None)


def shovel():
    block("shaft", "olive", 0, 1, 1.22, 12, 1.07)
    block("grip", "rim", 0, -.32, 1.31, 8.28, 1.18)
    for i in range(11):
        block(f"rubber{i}", "wrap", 0, -4+i*.735, 1.39, .58, 1.24)
    for side in (-1, 1):
        block(f"yoke{side}", "olive", 1.02*side, -5.88, .49, 3.61, .76, 32*side)
    block("crossbar", "rim", 0, -7.32, 4.33, .73, .86)
    block("palm", "wrap", 0, -7.32, 3.19, .85, .96)
    for side in (-1, 1):
        block(f"step{side}", "rim", 1.65*side, 8.14, 1.95, .29, .88)
        block(f"step_edge{side}", "steel", 1.65*side, 8.04, 1.91, .1, .91)
    block("lock", "iron", 0, 6, 1.67, 1.37, 1.51)
    for i in range(4):
        block(f"thread{i}", "steel", 0, 5.5+i*.31, 1.79, .13, 1.61)
    block("hinge", "rim", 0, 7.28, 1.92, 1.49, 1.66)
    block("pin", "steel", 0, 7.28, 2.36, .75, .89)
    block("socket", "olive", 0, 8.95, 1.15, 2.7, .98)
    for y in (8.46, 9.7):
        block(f"bolt{y}", "edge", 0, y, .32, .32, 1.04, 45)

    # BatMesh.shovel에서 양쪽 절삭면과 가운데 보강 능선이 만나는 정점을 공유한다.
    xs = [-3, -2.74, -2.58, -1.93, -1.47, -1.24, -1.04, -.65, -.29, 0, .29, .65, 1.04, 1.24, 1.47, 1.93, 2.58, 2.74, 3]
    ys = [8, 8.4, 9.2, 11.3, 13, 14.2, 15, 15.64, 16]
    for j, (lo, hi) in enumerate(zip(ys, ys[1:])):
        for i, (a, b) in enumerate(zip(xs, xs[1:])):
            m = abs((a+b)/2)
            faces = ["north", "south"]
            if lo == 8:
                faces.append("down")
            if hi == 16:
                faces.append("up")
            if a == -3:
                faces.append("west")
            if b == 3:
                faces.append("east")
            mat = "edge" if m > 2.74 or hi == 16 else "rim" if m > 2.58 or lo == 8 else "olive"
            shade = 11 if m < .29 else -11 if m < .65 else 7 if m > 1.93 else 0
            if 1.04 < m < 1.47 and 8.4 <= lo < 13:
                shade = 16 if m < 1.24 else -16
            g.box(f"spade{j}_{i}", mat+"|flat", 20.75, 23.25, lo-10, hi-10, a, b, only=faces, shade=shade)


def pipe():
    # 입구부터 손잡이 끝까지 같은 반경의 16각 강관.
    count = 16
    def ring(name, mat, lo, hi, radius, inner, faces):
        half = radius*math.tan(math.pi/count)
        for i in range(count):
            a = 360*i/count
            light = 12*math.cos(math.radians(a+35)) + 9*math.cos(math.radians(2*a))
            g.box(f"{name}_{i}", mat, 22+inner, 22+radius, lo-10, hi-10, -half, half,
                  rot=("y", a, (0, -10, 22)), only=faces, shade=round(light))
    ring("wall", "steel", -5.8, 16, .92, .705, ["south"])
    ring("bore", "bore", -5.8, 16, .92, .705, ["north"])
    ring("cut", "edge|flat", -5.8, 16, .92, .705, ["up", "down"])


def patina(atlas, positions):
    # 재질별 UV 안쪽에 긴 연마 자국과 군데군데 부식된 도장을 남긴다.
    rng = random.Random(301)
    for (mat, w, h, shade), (u, v) in positions.items():
        if mat != "steel":
            continue
        for x in range(w):
            polish = rng.randrange(-12, 14)
            for y in range(h):
                d = polish + rng.randrange(-7, 8) + shade
                color = (112+d, 120+d, 124+d)
                if y < 2:
                    color = (164+d, 170+d, 169+d)
                atlas.putpixel((u+x, v+y), (*color, 255))
        for _ in range(14):
            x, y = rng.randrange(w), rng.randrange(h)
            for j in range(rng.randint(2, 14)):
                if y+j >= h:
                    break
                d = rng.randrange(-13, 14) + shade
                atlas.putpixel((u+x, v+y+j), (103+d, 63+d, 42+d, 255))
                x = max(0, min(w-1, x+rng.choice([-1, 0, 0, 1])))


def display(rotation, translation, scale):
    return dict(rotation=rotation, translation=translation, scale=[scale]*3)


def export(name):
    # GUI 회전 중심은 Y=8이므로 모델의 실제 중점과의 차이를 보상한다.
    scale = .74 if name == "field_shovel" else .81
    offset = (3.91 if name == "field_shovel" else 2.44)*scale
    center = [round(offset*math.sin(math.radians(42)), 3), round(offset*math.cos(math.radians(42)), 3), 0]
    transforms = {
        "gui": display([0, -15, -42], center, scale),
        "fixed": display([0, 0, -42], center, scale),
        "ground": display([0, 0, 90], [-.62, 1.3, 0], .48),
    }
    for hand in ("righthand", "lefthand"):
        transforms["firstperson_" + hand] = display([0, 0, 0], [0, 4.8, 0], .6)
        transforms["thirdperson_" + hand] = display([0, 0, 0], [0, 3.315, 0], .65)
    atlas, positions = g.build()
    if name == "steel_pipe":
        patina(atlas, positions)
    atlas.save(os.path.join(g.RES, "textures", "item", name + ".png"))
    g.dump(g.model(positions, [0, 0, 0], transforms, name), "models", "item", name + ".json")
    g.dump({"model": {"type": "minecraft:model", "model": "ballistic:item/" + name}}, "items", name + ".json")


if __name__ == "__main__":
    for name, generate in (("field_shovel", shovel), ("steel_pipe", pipe)):
        g.elements.clear()
        generate()
        export(name)
