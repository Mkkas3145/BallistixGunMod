"""카타나. 손잡이 중심 (8, 0, 8), 칼날 -X. 곡률은 BatMesh.katana에서 적용."""
import os
from gen_shotgun import g

g.elements.clear()
g.MATS.update({
    "oxide": ((40, 46, 51, 255), 2),
    "ridge": ((76, 90, 99, 255), 2),
    "bevel": ((133, 148, 161, 255), 2),
    "honed": ((225, 234, 239, 255), 1),
    "silk": ((28, 33, 50, 255), 3),
    "same": ((221, 205, 169, 255), 2),
    "silver": ((184, 205, 223, 255), 2),
    "rubber": ((33, 36, 32, 255), 2),
    "bronze": ((190, 132, 61, 255), 2),
})


def part(name, mat, x0, x1, y0, y1, thickness, shade=0):
    g.box(name, mat, 22 - thickness / 2, 22 + thickness / 2,
          y0 - 10, y1 - 10, x0, x1, shade=shade)



part("tsuka", "silk", -.50, .50, -4.65, 4.45, .78)
part("kashira", "oxide", -.56, .56, -4.96, -4.61, .87)
part("rim", "bronze", -.545, .545, -4.66, -4.53, .89)
for i in range(10):
    h = -4.09 + i*.88
    g.box(f"same{i}", "bronze" if i in (2, 7) else "same", 21.6, 22.4,
          h-10-.206, h-10+.206, -.206, .206, rot=("z", 45, (0, h-10, 22)))
    for j in (-1, 1):
        g.box(f"ito{i}_{j}", "silk", 21.58, 22.42, h-10-.049, h-10+.049,
              j*.26-.278, j*.26+.278, rot=("z", -j*36, (j*.26, h-10, 22)), shade=10)
part("fuchi", "bronze", -.57, .57, 4.24, 4.48, .92)
for name, h, height, radius, mat in [
        ("base", 4.48, .075, 1.5, "bronze"), ("tsuba", 4.555, .23, 1.55, "oxide"),
        ("ring", 4.785, .065, 1.5, "bronze")]:
    part(name, mat, -radius, radius, h, h+height, radius*1.12)
    for side in (-1, 1):
        g.box(name+str(side), mat, 22+side*radius*.74-radius*.18,
              22+side*radius*.74+radius*.18, h-10, h+height-10, -radius*.72, radius*.72)
part("habaki", "bronze", -.67, .67, 4.85, 5.57, .45)
part("collar", "oxide", -.73, .73, 4.86, 5.01, .53)
levels = [5.57, 7, 9, 11, 13, 15, 17, 18.5, 20, 21.5, 23, 24.3, 24.9, 25.5, 26, 26.5]
bands = [(-1, -.81, "honed"), (-.81, -.54, "silver"), (-.54, .28, "bevel"),
         (.28, .37, "silver"), (.37, .88, "ridge"), (.88, 1, "silver")]
for i, (lo, hi) in enumerate(zip(levels, levels[1:])):
    for j, (left, right, mat) in enumerate(bands):
        faces = ["north", "south"]
        if j == 0:
            faces.append("west")
        if j == len(bands)-1:
            faces.append("east")
        g.box(f"blade{i}_{j}", mat, 21.82, 22.18, lo-10, hi-10, left, right,
              only=faces, shade=18 if lo >= 24.3 else 0)


def display(rotation, translation, scale):
    return dict(rotation=rotation, translation=translation, scale=[scale]*3)


if __name__ == "__main__":
    transforms = {
        "gui": display([0, -15, -42], [-1.37, -1.22, 0], .595),
        "fixed": display([0, 0, -42], [-1.37, -1.22, 0], .595),
        "ground": display([0, 0, 90], [1.25, 1.3, 0], .42),
    }
    for hand in ("righthand", "lefthand"):
        transforms["firstperson_" + hand] = display([0, 0, 0], [0, 4.8, 0], .6)
        transforms["thirdperson_" + hand] = display([0, 0, 0], [0, 3.315, 0], .65)
    atlas, positions = g.build()
    atlas.save(os.path.join(g.RES, "textures", "item", "katana.png"))
    g.dump(g.model(positions, [0, 0, 0], transforms, "katana"), "models", "item", "katana.json")
    g.dump({"model": {"type": "minecraft:model", "model": "ballistic:item/katana"}}, "items", "katana.json")
