"""전투 단검. 손잡이 중심 (8, 0, 8), 양날 끝 (8, 10.4, 8)."""
import os
from gen_shotgun import g

g.elements.clear()
g.MATS.update({
    "oxide": ((40, 46, 51, 255), 2),
    "ridge": ((76, 90, 99, 255), 2),
    "bevel": ((133, 148, 161, 255), 2),
    "honed": ((225, 234, 239, 255), 1),
    "olive": ((82, 88, 58, 255), 4),
    "rubber": ((33, 36, 32, 255), 2),
    "bronze": ((190, 132, 61, 255), 2),
})


def part(name, mat, x0, x1, y0, y1, thickness, shade=0):
    g.box(name, mat, 22 - thickness / 2, 22 + thickness / 2,
          y0 - 10, y1 - 10, x0, x1, shade=shade)


# 모서리를 깎은 올리브색 손잡이와 금속 심재
part("tang", "oxide", -.59, .59, -3.01, 2.73, .54)
part("grip", "rubber", -.55, .55, -2.82, 2.5, .95)
for i in range(6):
    y = -2.73 + i * .85
    r = .565 + .037 * min(i, 5-i)
    part(f"scale{i}", "olive", -r, r, y, y+.785, .98)
    part(f"panel{i}", "olive", -r+.13, r-.13, y+.03, y+.755, 1.062, 8)
for i, y in enumerate((-2.33, 1.92)):
    part(f"pin{i}", "bronze", -.14, .14, y-.14, y+.14, 1.08)
    part(f"socket{i}", "oxide", -.065, .065, y-.065, y+.065, 1.10)
part("pommel", "oxide", -.71, .71, -3.14, -2.77, 1.11)
part("pommel_cap", "ridge", -.59, .59, -3.26, -3.14, .89)
part("ferrule", "bronze", -.64, .64, 2.36, 2.49, 1.04)
part("bolster", "oxide", -.71, .71, 2.49, 2.7, 1.09)
part("guard", "oxide", -1.17, 1.17, 2.7, 2.98, .89)
part("guard_top", "ridge", -1.03, 1.03, 2.98, 3.065, .69)
for side in (-1, 1):
    x = side * 1.11
    g.box(f"quillon{side}", "oxide", 21.63, 22.37, -7.12, -6.64, x-.135, x+.135,
          rot=("z", -side*62, (x, -7.12, 22)))
part("heel", "oxide", -.77, .77, 3.065, 3.599, .395)
part("mark", "bronze", -.16, .16, 3.21, 3.31, .405)
part("mark_top", "bronze", -.08, .08, 3.36, 3.46, .405)

# BatMesh.knife가 단면의 각 경계를 공유하도록 폭과 두께를 계산한다.
# 내부 칸막이를 만들지 않아 칼끝까지 하나의 연마면으로 이어진다.
levels = [3.6, 4.05, 5.8, 7, 7.75, 8.4, 9, 9.65, 10.4]
bands = [(-1, -.86, "honed", 1), (-.86, -.46, "bevel", 2),
         (-.46, -.07, "ridge", 9), (-.07, .07, "ridge", 30),
         (.07, .46, "ridge", -13), (.46, .86, "bevel", -39), (.86, 1, "honed", -9)]
for i, (lo, hi) in enumerate(zip(levels, levels[1:])):
    for j, (left, right, mat, shade) in enumerate(bands):
        faces = ["north", "south"]
        if j == 0:
            faces.append("west")
        if j == len(bands)-1:
            faces.append("east")
        if i == 0:
            faces.append("down")
        g.box(f"blade{i}_{j}", mat, 21.8, 22.2, lo-10, hi-10, left, right,
              shade=shade, only=faces)


def display(rotation, translation, scale):
    return dict(rotation=rotation, translation=translation, scale=[scale]*3)


if __name__ == "__main__":
    transforms = {
        "gui": display([0, -15, -42], [3.06, 3.4, 0], 1.08),
        "fixed": display([0, 0, -42], [3.06, 3.4, 0], 1.08),
        "ground": display([0, 0, 90], [-2.18, 1.3, 0], .5),
    }
    for hand in ("righthand", "lefthand"):
        transforms["firstperson_" + hand] = display([0, 0, 0], [0, 4.8, 0], .6)
        transforms["thirdperson_" + hand] = display([0, 0, 0], [0, 5.6, 0], .7)
    atlas, positions = g.build()
    atlas.save(os.path.join(g.RES, "textures", "item", "combat_knife.png"))
    g.dump(g.model(positions, [0, 0, 0], transforms, "combat_knife"), "models", "item", "combat_knife.json")
    g.dump({"model": {"type": "minecraft:model", "model": "ballistic:item/combat_knife"}}, "items", "combat_knife.json")
