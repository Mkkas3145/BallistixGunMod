"""빠루: 손잡이 중심 (8, 0, 8), 갈고리는 -X 방향. python blockbench/gen_crowbar.py"""
import math
import os
from gen_shotgun import g

g.elements.clear()
g.MATS.update({
    "steel_red": ((165, 37, 30, 255), 3),
    "steel_worn": ((104, 29, 25, 255), 2),
    "steel_bare": ((124, 135, 146, 255), 2),
    "steel_edge": ((196, 201, 207, 255), 2),
    "steel_forge": ((62, 68, 78, 255), 2),
    "tape": ((35, 37, 42, 255), 3),
    "tape_rim": ((64, 62, 61, 255), 2),
})


def link(name, mat, a, b, width, depth, z=0, shade=0, lap=.035):
    """중심선을 따라 단조 부품을 잇는다."""
    dx, dy = b[0] - a[0], b[1] - a[1]
    x, y = (a[0] + b[0]) / 2, (a[1] + b[1]) / 2
    half = math.hypot(dx, dy) / 2 + lap
    g.box(name, mat, 22 + z - depth / 2, 22 + z + depth / 2,
          y - 10 - half, y - 10 + half, x - width / 2, x + width / 2,
          rot=("z", math.degrees(math.atan2(-dx, dy)), (x, y - 10, 22 + z)), shade=shade)


# 팔각 단면의 도장된 강철 축과 감은 손잡이
def shaft(name, mat, bottom, top, radius):
    half = radius * math.tan(math.pi / 8) + .001
    for k in range(8):
        g.box(f"{name}_{k}", mat, 22, 22 + radius, bottom - 10, top - 10, -half, half,
              rot=("y", 45 * k, (0, -10, 22)), only=("south",),
              shade=(11, -12, -22, -9, 8, 25, -6, 34)[k])


shaft("bar", "steel_red", -5.4, 12.45, .475)
for i in range(10):
    bottom = -3.3 + i * .66
    shaft(f"wrap{i}", "tape", bottom, bottom + .59, .525)
    shaft(f"line{i}", "tape_rim", bottom + .59, bottom + .66, .525)
for i, y in enumerate((-3.47, 3.30)):
    shaft(f"collar{i}", "steel_forge", y, y + .17, .53)
shaft("worn", "steel_worn", 11.92, 12.43, .481)

# 갈고리 굽과 두 갈래의 노출된 강철 날
path = [(0, 12.26), (-.08, 13.02), (-.42, 13.66), (-1.02, 14.07),
        (-1.77, 14.18), (-2.48, 13.99), (-3.06, 13.48), (-3.45, 12.78)]
for i, (a, b) in enumerate(zip(path, path[1:])):
    link(f"bend{i}", "steel_red" if i < 5 else "steel_forge",
         a, b, .97 - .036 * i, .94 + .009 * i, shade=(4, 12, 21, 28, 12, 4, -8)[i], lap=.146)
link("heel", "steel_bare", path[-1], (-3.85, 12.02), .65, 1.12, lap=.09)
for side in (-1, 1):
    link(f"fork{side}", "steel_bare", (-3.85, 12.02), (-4.37, 11.22), .48, .50, side * .33)
    link(f"edge{side}", "steel_edge", (-4.37, 11.22), (-4.63, 10.86), .29, .46, side * .37)
link("ankle", "steel_worn", (0, -5.27), (.14, -5.95), .92, .95, lap=.11)
link("flat", "steel_forge", (.14, -5.95), (.58, -6.92), .69, 1.09, lap=.09)
link("bevel", "steel_bare", (.58, -6.92), (1.10, -7.84), .45, 1.32)
link("chisel", "steel_edge", (1.10, -7.84), (1.33, -8.21), .23, 1.43)

if __name__ == "__main__":
    name = "crowbar"
    def display(rotation, translation, scale):
        return dict(rotation=rotation, translation=translation, scale=[scale] * 3)
    transforms = {
        "gui": display([0, -20, -43], [2.25, 2.42, 0], .76),
        "fixed": display([0, 0, -43], [2.25, 2.42, 0], .76),
        "ground": display([0, 0, 90], [-2.4, 1.3, 0], .5),
    }
    for hand in ("righthand", "lefthand"):
        transforms["firstperson_" + hand] = display([0, 0, 0], [0, 4.8, 0], .6)
        transforms["thirdperson_" + hand] = display([-60, 0, 0], [0, 1.778, -3.079], .68)
    atlas, positions = g.build()
    atlas.save(os.path.join(g.RES, "textures", "item", name + ".png"))
    g.dump(g.model(positions, [0, 0, 0], transforms, name), "models", "item", name + ".json")
    g.dump({"model": {"type": "minecraft:model", "model": "ballistic:item/crowbar"}}, "items", name + ".json")
