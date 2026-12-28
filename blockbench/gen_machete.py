"""마체테. 손 중심 (8, 0, 8), 날은 -X, 등은 +X 방향."""
import os
from gen_shotgun import g

g.elements.clear()
g.MATS.update({
    "forged": ((60, 70, 77, 255), 3),
    "flat": ((99, 112, 121, 255), 2),
    "grind": ((171, 183, 191, 255), 2),
    "edge": ((230, 237, 237, 255), 1),
    "walnut": ((101, 49, 28, 255), 5),
    "brass": ((210, 151, 71, 255), 2),
    "liner": ((33, 31, 30, 255), 2),
})


def part(name, mat, x0, x1, y0, y1, thickness, shade=0):
    g.box(name, mat, 22 - thickness / 2, 22 + thickness / 2,
          y0 - 10, y1 - 10, x0, x1, shade=shade)


# 통쇠 심재, 양쪽 호두나무 덧대와 황동 핀
part("tang", "forged", -.63, .63, -3.38, 3.2, .32)
part("liner", "liner", -.61, .61, -3.25, 2.76, .85)
part("scales", "walnut", -.56, .56, -3.18, 2.74, 1.06)
part("heel", "walnut", -.54, .94, -3.32, -2.74, 1.09)
part("butt", "liner", -.51, .9, -3.46, -3.32, 1.02)
for i, y in enumerate((-2.88, -.15, 2.31)):
    part(f"pin{i}", "brass", -.145, .145, y-.145, y+.145, 1.1)
    part(f"core{i}", "liner", -.062, .062, y-.062, y+.062, 1.116)
part("ferrule", "brass", -.66, .66, 2.74, 2.96, 1.09)
part("guard", "liner", -1.09, .78, 2.96, 3.33, 1.14)
part("ricasso", "forged", -.75, .73, 3.33, 4, .35)

# 위쪽이 넓어지다가 등 쪽으로 휘어지는 날. 단면마다 연마면과 날끝을 따로 낸다.
sections = [(4, 7, -.97, .73), (7, 10, -1.12, .73), (10, 12, -1.29, .73),
            (12, 13, -1.4, .73), (13, 14, -1.47, .76), (14, 14.6, -1.5, .8),
            (14.6, 15.1, -1.43, .85), (15.1, 15.55, -1.25, .91),
            (15.55, 15.95, -1.01, .97), (15.95, 16.3, -.68, 1.02),
            (16.3, 16.6, -.29, 1.07), (16.6, 16.84, .16, 1.1),
            (16.84, 17.04, .65, 1.13)]
for i, (a, b, x, back) in enumerate(sections):
    k = min(1, (back-x)/1.8)
    part(f"edge{i}", "edge", x, x+.14*k, a, b, .09)
    part(f"grind{i}", "grind", x+.14*k, x+.51*k, a, b, .165)
    part(f"flat{i}", "flat", x+.51*k, back-.38*k, a, b, .26)
    part(f"spine{i}", "forged", back-.38*k, back, a, b, .31)
part("stamp", "brass", .09, .24, 4.28, 4.86, .276)
part("stamp_short", "brass", -.14, .01, 4.28, 4.63, .276)


def display(rotation, translation, scale):
    return dict(rotation=rotation, translation=translation, scale=[scale]*3)


if __name__ == "__main__":
    transforms = {
        "gui": display([0, -15, -42], [.69, .78, 0], .94),
        "fixed": display([0, 0, -42], [.69, .78, 0], .94),
        "ground": display([0, 0, 90], [-.58, 1.3, 0], .5),
    }
    for hand in ("righthand", "lefthand"):
        transforms["firstperson_" + hand] = display([0, 0, 0], [0, 4.8, 0], .6)
        transforms["thirdperson_" + hand] = display([0, 0, 0], [0, 5.6, 0], .7)
    atlas, positions = g.build()
    atlas.save(os.path.join(g.RES, "textures", "item", "machete.png"))
    g.dump(g.model(positions, [0, 0, 0], transforms, "machete"), "models", "item", "machete.json")
    g.dump({"model": {"type": "minecraft:model", "model": "ballistic:item/machete"}}, "items", "machete.json")
