"""양손 소방 도끼. (8,0,8)이 양손 중심이고 날은 -X 방향."""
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


g.MATS.update({
    "enamel": ((186, 35, 27, 255), 5),
    "red_edge": ((221, 51, 33, 255), 3),
    "safety": ((253, 199, 54, 255), 3),
    "hickory": ((179, 101, 46, 255), 6),
})

# 고무 그립, 원목 자루, 충격 방지 덧대
box("handle", "hickory", 1.29, -6.55, 14.65, 1.08)
box("grip", "grip", 1.52, -6.8, 4.35, 1.28)
for i in range(14):
    y = -6.48 + .75*i
    box(f"ridge{i}", "rubber", 1.56, y, y+.56, 1.33, -8)
box("heel", "enamel", 1.77, -7.16, -6.65, 1.5)
box("stop", "enamel", 1.64, 4.14, 4.54, 1.39)
box("band", "safety", 1.42, 4.54, 4.76, 1.19)
box("sleeve", "cheek", 1.55, 10.74, 14.68, 1.32)
for i in range(4):
    box(f"rib{i}", "grip", 1.63, 10.93+i*.41, 11.17+i*.41, 1.41)
box("reflector", "safety", 1.61, 12.59, 13.51, 1.38)
box("stripe", "enamel", 1.63, 12.91, 13.15, 1.4)
box("collar", "forged", 1.94, 13.98, 14.65, 1.78)
box("plug", "hickory", 1.37, 17.48, 17.67, 1.13)
box("key", "steel", .21, 17.66, 17.73, .96)

# BatMesh.axe가 양면의 단면을 공유해 날의 곡률과 뒤쪽 갈고리를 만든다.
sections = [-5.4, -5.15, -4.53, -4.43, -3.6, -2.45, -1.23, 1.18, 1.53, 2.55, 3.54, 4.58]
materials = ["polish", "steel", "forged", "red_edge", "enamel", "enamel",
             "enamel", "red_edge", "enamel", "enamel", "steel"]
for i, mat in enumerate(materials):
    for j in range(6):
        faces = ["north", "south"]
        if j == 0:
            faces.append("down")
        if j == 5:
            faces.append("up")
        if i == 0:
            faces.append("west")
        if i == len(materials)-1:
            faces.append("east")
        g.box(f"head{i}_{j}", mat, 20.75, 23.25, 4.5+j*.5, 5+j*.5,
              sections[i], sections[i+1], only=faces, shade=(-19,-7,-2,0,3,11)[j])
box("badge", "cheek", 1.45, 15.35, 16.65, 2.53)
box("mark_h", "safety", 1.02, 15.85, 16.15, 2.55)
box("mark_v", "safety", .30, 15.5, 16.5, 2.56)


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
    atlas.save(os.path.join(g.RES, "textures", "item", "fire_axe.png"))
    g.dump(g.model(positions, [0, 0, 0], transforms, "fire_axe"), "models", "item", "fire_axe.json")
    g.dump({"model": {"type": "minecraft:model", "model": "ballistic:item/fire_axe"}}, "items", "fire_axe.json")
