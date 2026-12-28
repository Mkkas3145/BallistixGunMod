"""양손 대형 망치. (8,0,8)이 양손 중심이고 망치 머리는 X축 방향."""
import os
from gen_shotgun import g

g.elements.clear()
g.TEX = 512
g.MATS.update({
    "forged": ((61, 67, 75, 255), 4),
    "steel": ((107, 117, 125, 255), 4),
    "polish": ((167, 176, 179, 255), 4),
    "cheek": ((42, 47, 55, 255), 3),
    "grip": ((34, 36, 39, 255), 3),
    "rubber": ((55, 56, 58, 255), 2),
    "amber": ((215, 132, 27, 255), 4),
    "stripe": ((249, 184, 59, 255), 3),
})


def box(name, mat, width, y0, y1, depth, shade=0):
    g.box(name, mat, 22-depth/2, 22+depth/2, y0-10, y1-10, -width/2, width/2, shade=shade)


# 자루의 주황색 심재와 검은 양면 덧대
box("shaft", "amber", 1.39, -6.98, 13.96, 1.15)
box("shaft_inlay", "stripe", .55, 4.14, 11.14, 1.17)
box("core", "grip", 1.50, -7.07, 4.04, 1.30)
for i in range(15):
    y = -6.83 + i*.70
    r = .77 + .045*abs(i-7)/7
    box(f"rib{i}", "rubber", 2*r, y, y+.57, 1.37, -9)
    for side in (-1, 1):
        x = side*.335
        g.box(f"tread{i}_{side}", "grip", 21.3, 22.7, y-9.78, y-9.65, x-.336, x+.336,
              rot=("z", side*19, (x, y-9.71, 22)))
box("heel", "grip", 1.77, -7.4, -6.94, 1.55)
box("butt", "amber", 1.54, -7.5, -7.4, 1.34)
box("stop", "grip", 1.66, 3.61, 4.08, 1.42)
box("band", "stripe", 1.47, 4.08, 4.28, 1.24)
box("guard", "grip", 1.62, 10.53, 13.97, 1.39)
for i in range(6):
    box(f"guard{i}", "rubber", 1.72+i*.044, 10.74+i*.45, 11.05+i*.45, 1.50+i*.04, -7)
box("socket", "cheek", 2.06, 13.39, 14.01, 1.81)
box("collar", "steel", 2.12, 13.69, 13.83, 1.87)
box("wedge", "cheek", 1.59, 18.04, 18.19, 1.27)
box("cap", "amber", 1.27, 18.19, 18.22, .93)
box("key", "steel", .24, 18.22, 18.28, 1.04)

# 단면을 공유하는 팔각 몸체. BatMesh.hammer가 끝으로 갈수록 목을 좁히고 모따기를 만든다.
def segment(name, lo, hi, mat, shade, cap=None):
    for j, (a, b) in enumerate([(-2, -1.2), (-1.2, 1.2), (1.2, 2)]):
        faces = ["north", "south"]
        if j == 0:
            faces.append("down")
        if j == 2:
            faces.append("up")
        g.box(f"{name}_{j}", mat, 20, 24, 6+a, 6+b, lo, hi,
              only=faces, shade=shade+(-17, 0, 19)[j])
        if cap:
            g.box(f"cap_{name}_{j}", "polish", 20, 24, 6+a, 6+b, lo, hi, only=[cap])


segment("eye", -1.44, 1.44, "cheek", 7)
for side in (-1, 1):
    for i, (lo, hi, mat, shade) in enumerate([
            (1.44, 1.62, "forged", 14), (1.62, 3.39, "forged", 7),
            (3.39, 3.85, "forged", -2), (3.85, 4.19, "forged", 2),
            (4.19, 4.67, "steel", -8), (4.67, 4.96, "polish", -20)]):
        ends = sorted((side*lo, side*hi))
        cap = ("east" if side > 0 else "west") if i == 5 else None
        segment(f"forge{side}_{i}", *ends, mat, shade, cap)
box("plate", "steel", 2.22, 15.14, 16.86, 3.79)
box("inset", "grip", 2.09, 15.21, 16.79, 3.81)
for i in (-1, 0, 1):
    x = i*.47
    g.box(f"stamp{i}", "stripe", 20.08, 23.92, 5.52, 6.48, x-.135, x+.135,
          rot=("z", -22, (x, 6, 22)))


def display(rotation, translation, scale):
    return dict(rotation=rotation, translation=translation, scale=[scale]*3)


if __name__ == "__main__":
    transforms = {
        "gui": display([0, -15, -42], [.27, .24, 0], .68),
        "fixed": display([0, 0, -42], [.27, .24, 0], .68),
        "ground": display([0, 0, 90], [-.62, 1.3, 0], .48),
    }
    for hand in ("righthand", "lefthand"):
        transforms["firstperson_" + hand] = display([0, 0, 0], [0, 4.8, 0], .6)
        transforms["thirdperson_" + hand] = display([0, 0, 0], [0, 3.315, 0], .65)
    atlas, positions = g.build()
    atlas.save(os.path.join(g.RES, "textures", "item", "sledgehammer.png"))
    g.dump(g.model(positions, [0, 0, 0], transforms, "sledgehammer"), "models", "item", "sledgehammer.json")
    g.dump({"model": {"type": "minecraft:model", "model": "ballistic:item/sledgehammer"}}, "items", "sledgehammer.json")
