"""나무 방망이. 산탄총의 나뭇결과 부품 모델의 아틀라스 생성기를 공유한다.
python blockbench/gen_wooden_bat.py. 손잡이 중심은 모델 좌표 (8, 0, 8).
"""
import math
import os

import gen_shotgun as shotgun

g = shotgun.g
g.elements.clear()
g.MATS.update({
    "wood_ash": ((193, 133, 73, 255), 0),
    "wood_end": ((218, 164, 99, 255), 0),
    "wood_walnut": ((113, 60, 33, 255), 0),
    "wrap": ((49, 39, 35, 255), 0),
    "seam": ((81, 60, 45, 255), 0),
    "lacquer": ((152, 42, 27, 255), 0),
    "ivory": ((246, 217, 165, 255), 0),
})
NAME = "wooden_bat"
SIDES = 12
# 아래부터 손잡이 끝, 감은 가죽, 목, 타격부, 둥근 끝. 높이와 반경은 모델 픽셀.
profile = [(-6.55, .76, "wood_walnut"), (-6.41, .91, "wood_ash"),
           (-6.05, .78, "wood_ash"), (-5.91, .58, "wood_walnut")]
# 두 손을 손잡이 중심에서 각각 2.9px 떨어뜨려 잡는다.
for i in range(16):
    y = -5.76 + .72 * i
    profile.extend([(y, .52, "wrap"), (y + .635, .514, "seam")])
profile += [(5.76, .55, "lacquer"), (6.08, .53, "ivory")]
# BatMesh가 이 구간의 반지름을 보간한다.
for i in range(10):
    profile.append((6.22 + i * .588, 1.14, "wood_ash"))
profile += [(12.1, 1.14, "wood_walnut"), (12.26, 1.14, "ivory"),
            (12.42, 1.14, "lacquer"), (13.05, 1.14, "ivory"),
            (13.21, 1.14, "wood_walnut"), (13.37, 1.14, "wood_ash"),
            (20.88, 1.115, "wood_ash"), (21.1, 1.02, "wood_end"),
            (21.26, .84, "wood_end"), (21.36, .61, "wood_end")]

def mesh(profile, metallic=False):
    g.elements.clear()
    # 원기둥 옆면과 단차가 보이는 끝면만 내보낸다. 같은 평면의 끝면은 무늬 없는 한 색이다.
    for j, (y, radius, mat) in enumerate(profile):
        end = profile[j + 1][0] if j + 1 < len(profile) else 21.42
        half = radius * math.tan(math.pi / SIDES) + .001
        tag = f"{mat}_{j}"
        for k in range(SIDES):
            angle = 360 * k / SIDES
            shade = 11 * math.cos(math.radians(angle + 35))
            if metallic and mat.startswith("steel"):
                # 세로로 긴 반사광과 반대편의 약한 테두리 빛
                shade = (18, -4, -31, -14, 37, 10, -9, -30, -12, 20, 54, 4)[k]
            g.box(f"{tag}_{k}", mat, 22, 22 + radius, y - 10, end - 10, -half, half,
                  rot=("y", angle, (0, -10, 22)), only=("south",),
                  shade=shade)
        caps = []
        if j == 0 or (radius > profile[j - 1][1] and y != 6.22):
            caps.append("down")
        if j == len(profile) - 1 or radius > profile[j + 1][1]:
            caps.append("up")
        if caps:
            for k in range(SIDES // 2):
                g.box(f"{tag}_cap_{k}", mat + "|flat", 22 - radius, 22 + radius,
                      y - 10, end - 10, -half, half, rot=("y", 360 * k / SIDES, (0, -10, 22)), only=caps)


def display(rotation, translation, scale):
    return dict(rotation=rotation, translation=translation, scale=[scale] * 3)


def export(name, profile, metallic=False):
    mesh(profile, metallic)
    transforms = {
        "gui": display([0, 0, -43], [.27, .28, 0], .70),
        "ground": display([0, 0, 86], [0, 1.3, 0], .48),
        "fixed": display([0, 0, -42], [0, 0, 0], .73),
        "head": display([0, 0, 90], [0, 7, 0], .6),
    }
    for hand in ("righthand", "lefthand"):
        transforms["thirdperson_" + hand] = display([-30, 0, 0], [0, 0.875, -1.655], .65)
        transforms["firstperson_" + hand] = display([0, 0, 0], [0, 4.8, 0], .6)
    atlas, positions = g.build()
    atlas.save(os.path.join(g.RES, "textures", "item", name + ".png"))
    g.dump(g.model(positions, [0, 0, 0], transforms, name), "models", "item", name + ".json")
    g.dump({"model": {"type": "minecraft:model", "model": "ballistic:item/" + name}}, "items", name + ".json")


if __name__ == "__main__":
    export(NAME, profile)
