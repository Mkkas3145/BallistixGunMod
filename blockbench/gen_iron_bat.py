"""철 방망이. 나무 방망이와 손잡이 기준점 및 목의 단면을 공유한다."""
from gen_wooden_bat import export, g

g.MATS.update({
    "steel_brushed": ((159, 172, 185, 255), 0),
    "steel_lip": ((192, 203, 211, 255), 0),
    "steel_dark": ((53, 63, 74, 255), 0),
    "rubber_grip": ((32, 36, 42, 255), 3),
    "rubber_groove": ((12, 16, 21, 255), 0),
    "amber_band": ((233, 165, 37, 255), 1),
})

profile = [(-6.55, .78, "steel_dark"), (-6.45, .92, "steel_brushed"),
           (-6.19, .92, "steel_lip"), (-6.09, .79, "steel_dark"), (-5.94, .56, "amber_band")]
for i in range(16):
    y = -5.76 + .72 * i
    profile.extend([(y, .52, "rubber_grip"), (y + .62, .512, "rubber_groove")])
profile += [(5.76, .57, "steel_dark"), (5.91, .57, "amber_band"), (6.12, .53, "steel_lip")]
for i in range(10):
    profile.append((6.22 + i * .588, 1.14, "steel_brushed"))
profile += [(12.1, 1.14, "steel_dark"), (12.26, 1.14, "amber_band"),
            (12.47, 1.14, "steel_dark"), (12.67, 1.14, "amber_band"),
            (13.34, 1.14, "steel_dark"), (13.51, 1.14, "steel_brushed"),
            (20.33, 1.14, "steel_lip"), (20.49, 1.14, "steel_dark"),
            (20.68, 1.15, "steel_brushed"), (21.03, 1.15, "steel_lip"),
            (21.18, 1.09, "steel_dark"), (21.31, .92, "rubber_grip"),
            (21.38, .62, "steel_dark")]

if __name__ == "__main__":
    export("iron_bat", profile, metallic=True)
