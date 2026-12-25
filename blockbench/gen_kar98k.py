"""Kar98k 모델 생성기. 볼트액션 소총: 총구 가까이까지 뻗은 긴 나무 총몸, 그 위에 얹힌 가는 총열, 오른쪽으로 꺾여 내려간
노리쇠 손잡이, 위가 트인 총몸 (여기로 다섯 발 묶음을 눌러 넣는다).

실행:  python gen_kar98k.py   (그다음 python gui_fit.py 로 인벤토리 아이콘 배치를 다시 계산한다)
결과:  models/item/kar98k.json              몸통 (총열, 나무 총몸과 개머리판, 총몸의 쇠, 방아쇠울)
       models/item/kar98k_bolt.json         노리쇠와 손잡이 (쏜 뒤에, 그리고 재장전할 때 손잡이를 올려 뒤로 당겼다 민다)
       models/item/kar98k_clip.json         다섯 발 묶음 (빈 총을 재장전할 때만 보인다)
       models/item/kar98k_round.json        탄 하나 (탄이 남은 총에 한 발씩 넣을 때만 보인다)
       models/item/kar98k_iron_sights.json  기계식 조준기 (조준기 파츠를 달면 숨긴다)
       models/item/kar98k_rail.json         총몸 앞쪽 위의 레일 (조준기 파츠를 달았을 때만 보인다)
       textures/item/kar98k.png, items/kar98k.json, gun/kar98k.json

좌표계와 도구, 나뭇결은 gen_shotgun.py 의 것을 그대로 쓴다 (불러와서 부품만 비우고 새로 쌓는다).
움직임은 펌프 샷건의 짜임을 쓴다 (기준점 데이터의 pump 에 bolt 를 적는다): 레이어 "pump" 가 노리쇠, "shell" 이 탄 묶음이다.
"""
import copy
import json
import math
import os

import gen_shotgun as s

g = s.g
g.elements.clear()                 # 펌프 샷건의 부품을 비우고 새로 쌓는다
box, sym, octa, ring = g.box, g.sym, g.octa, g.ring
rod, bar, capped, bevel, both, profile = s.rod, s.bar, s.capped, s.bevel, s.both, s.profile
g.HC = 0.0
g.MATS.update({
    "wood":        ((128, 80, 44, 255), 12),     # 호두나무 빛 총몸
    "wood_dark":   ((90, 54, 30, 255), 8),
    "steel":       ((44, 46, 52, 255), 11),      # 총열, 총몸의 쇠
    "steel_dark":  ((29, 30, 35, 255), 8),
    "steel_light": ((104, 106, 112, 255), 8),    # 닦인 쇠: 노리쇠
    "brass":       ((196, 160, 74, 255), 6),
    "copper":      ((168, 104, 62, 255), 6),     # 탄두
})
GROUPS = []


def group(name):
    GROUPS.append((name, len(g.elements)))


WOOD, GRAIN = s.WOOD, s.GRAIN
MUZZLE_L = -1.95                   # 총구 끝. 모델 좌표의 한계(-16) 때문에 이보다 앞으로는 못 간다
SIGHT_H = 1.28                     # 조준선의 높이
SW = 0.74                          # 나무 총몸 두께의 절반
PORT_F, PORT_R = 20.0, 24.6        # 총몸의 트인 윗면 (탄을 넣는 곳)
BOLT_TRAVEL = 4.3
KNOB = (1.41, -0.75, 26.2)         # 노리쇠 손잡이의 공 (닫혀 있을 때)

# ================================================================ 몸통
group("kar98k")
# ---- 총열: 가늘고 길다. 총몸 가까이에서 굵어진다
ring("barrel", "steel", MUZZLE_L, 15.2, 0.36, 0.36)
ring("barrel_rear", "steel", 15.0, 17.9, 0.5, 0.5)
ring("bore", "dark", MUZZLE_L - 0.01, MUZZLE_L + 0.3, 0.2, 0.2)
ring("muzzle_crown", "steel_dark", MUZZLE_L + 0.02, MUZZLE_L + 0.2, 0.37, 0.14)
# ---- 가늠쇠 받침: 총구 바로 뒤의 고리와 그 위의 경사진 받침
ring("fs_band", "steel", -1.35, -0.25, 0.46, 0.14)
sym("fs_ramp", "steel", -1.3, -0.3, 0.38, 0.78, 0.5)
sym("fs_ramp_rear", "steel", -0.5, 0.25, 0.3, 0.62, 0.42, rot=("x", 22, (0, 0.62, -0.5)))
# ---- 꽂을대와 대검 턱: 총열 밑, 나무 총몸 앞으로 나와 있다
rod("cleaning_rod", "steel_light", -0.7, 2.5, 0.0, -1.0, 0.12, n=8)
rod("cleaning_rod_head", "steel_light", -0.9, -0.62, 0.0, -1.0, 0.17, n=8)
sym("bayonet_lug", "steel_dark", 0.7, 2.5, -1.32, -0.7, 0.46)
# ---- 나무 총몸: 앞덮개에서 개머리판까지 한 덩어리. 총몸 밑은 탄창 때문에 배가 조금 나오고, 손목은 가늘게 내려갔다가 어깨받이로 깊어진다
STOCK = [
    (2.4, -0.2), (27.8, -0.2), (28.8, -0.45), (30.7, -0.8),                      # 윗면: 총열과 총몸이 얹히는 자리, 손목
    (32.2, -0.62), (33.2, -0.4), (43.0, -1.3),                                   # 윗등
    (43.0, -5.85), (42.65, -6.13),                                               # 어깨받이의 아래끝
    (36.8, -4.95), (33.9, -4.6), (33.2, -4.25),                                  # 밑변, 반권총손잡이의 불룩한 끝
    (32.4, -3.5), (30.9, -2.95), (28.6, -2.45), (27.6, -2.3),                    # 손목 밑
    (20.6, -2.3), (18.6, -1.8), (9.2, -1.62), (2.4, -1.45),                      # 탄창 자리의 배, 앞덮개
]
profile("stock", "wood", STOCK, -SW, SW, t=0.5)
for _i, (_a, _b) in enumerate((((34.2, -0.95), (42.6, -1.75)), ((33.4, -1.5), (39.5, -2.2)), ((35.5, -2.3), (42.7, -3.2)),
                               ((33.6, -2.7), (41.0, -3.75)), ((36.0, -3.6), (42.7, -4.7)), ((34.2, -3.9), (38.6, -4.55)),
                               ((29.2, -1.3), (32.6, -1.9)), ((29.8, -2.1), (32.4, -2.7)),
                               ((3.6, -0.65), (8.4, -0.7)), ((9.8, -0.6), (17.6, -0.7)), ((4.2, -1.1), (8.5, -1.2)),
                               ((10.2, -1.15), (19.0, -1.35)), ((19.6, -1.0), (27.4, -0.95)), ((21.0, -1.7), (27.0, -1.75)))):
    for _side, _x0, _x1 in (("r", SW - 0.005, SW + 0.015), ("l", -SW - 0.015, -SW + 0.005)):
        bar(f"stock_grain_{_i}_{_side}", GRAIN, _a, _b, 0.06, _x0, _x1)
# 윗덮개: 가늠자 앞에서 뒤 고리까지 총열 위를 덮는 나무
capped("handguard", "wood", 9.3, 15.0, -0.22, 0.74, 1.24, 0.34)
# ---- 쇠 고리 둘과 앞끝의 마개
capped("band_front", "steel", 2.5, 3.5, -1.56, 0.56, 2 * SW + 0.1, 0.3)
sym("nose_cap", "steel", 2.2, 2.55, -1.5, 0.1, 2 * SW + 0.04)
capped("band_rear", "steel", 8.7, 9.4, -1.72, 0.82, 2 * SW + 0.1, 0.36)
box("sling_front", "steel_light", 8.8, 9.3, -1.5, -0.6, -SW - 0.24, -SW - 0.04)
both("band_spring", "steel_dark", 3.5, 8.7, -0.75, -0.6, SW - 0.005, SW + 0.02)
# ---- 개머리판의 멜빵 구멍과 분해용 쇠 원판, 어깨받이의 쇠 컵
both("sling_slot", "dark", 37.4, 39.4, -3.5, -2.95, SW - 0.005, SW + 0.016)
octa("stock_disc", "steel_light|flat", "x", (0, -3.3, 40.8), 0.42, -SW - 0.03, SW + 0.03)
octa("stock_disc_hole", "dark", "x", (0, -3.3, 40.8), 0.16, -SW - 0.04, SW + 0.04)
sym("butt_plate", "steel", 42.9, 43.26, -6.22, -1.2, 2 * SW + 0.1)
sym("butt_plate_lip", "steel", 42.3, 42.92, -1.42, -1.2, 2 * SW + 0.1)
# ---- 총몸의 쇠: 앞의 굵은 고리, 위가 트인 가운데 (왼쪽 벽이 높고 오른쪽 벽이 낮다), 뒤의 다리 (탄 묶음을 꽂는 홈이 있다)
ring("recv_ring", "steel", 17.8, PORT_F, 0.72, 0.72)
box("recv_wall_left", "steel", PORT_F - 0.02, PORT_R + 0.02, -0.25, 0.46, -0.72, -0.44)
box("recv_wall_right", "steel", PORT_F - 0.02, PORT_R + 0.02, -0.25, 0.06, 0.44, 0.72)
box("thumb_cut", "steel_dark", 22.6, 23.9, 0.2, 0.47, -0.73, -0.43)
box("recv_floor", "dark", PORT_F, PORT_R, -0.3, -0.24, -0.45, 0.45)
box("follower", "steel_light", PORT_F + 0.5, PORT_R - 0.3, -0.25, -0.2, -0.3, 0.3)
ring("recv_bridge", "steel", PORT_R, 25.9, 0.74, 0.3)
both("clip_guide", "steel_dark", PORT_R - 0.02, PORT_R + 0.5, 0.6, 0.9, 0.22, 0.44)
sym("recv_tang", "steel", 25.9, 28.4, -0.3, -0.16, 0.7)
octa("bolt_stop", "steel_dark|flat", "x", (0, 0.1, 25.2), 0.34, -0.98, -0.7)
# ---- 탄창 바닥판과 방아쇠울, 방아쇠
sym("floor_plate", "steel", 20.9, 25.1, -2.44, -2.28, 0.86)
GUARD = [(25.0, -2.3), (24.95, -3.1), (25.3, -3.66), (25.9, -3.86), (27.3, -3.86), (27.9, -3.5), (28.1, -2.35)]
for _i, (_a, _b) in enumerate(zip(GUARD, GUARD[1:])):
    bar(f"guard_{_i}", "steel_dark|flat", _a, _b, 0.2, -0.28, 0.28)
for _i, (_l, _h) in enumerate(GUARD[1:-1]):
    octa(f"guard_knee_{_i}", "steel_dark|flat", "x", (0, _h, _l), 0.22, -0.28, 0.28)
s.curved_trigger(26.7, -2.3)

# ================================================================ 조준기를 올리는 레일: 조준기 파츠를 달았을 때만 보인다.
# 탄을 넣는 트인 윗면을 가리지 않게 그 앞에 (가늠자 자리와 앞 고리 위에) 놓는다
group("kar98k_rail")
RAIL_TOP = 1.16
RAIL_F, RAIL_R = 13.8, 19.8
sym("rail_base", "steel", RAIL_F, RAIL_R, 0.86, 1.0, 1.04)
sym("rail_foot_front", "steel_dark", RAIL_F + 0.2, RAIL_F + 1.0, 0.3, 0.88, 1.3)
sym("rail_foot_rear", "steel_dark", RAIL_R - 1.4, RAIL_R - 0.4, 0.5, 0.88, 1.5)
for _i in range(9):
    sym(f"rail_{_i}", "steel_light", RAIL_F + 0.1 + _i * 0.66, RAIL_F + 0.46 + _i * 0.66, 1.0, RAIL_TOP, 1.2)

# ================================================================ 노리쇠: 몸통, 뒤의 뭉치, 오른쪽으로 꺾여 내려간 손잡이와 공
group("kar98k_bolt")
rod("bolt_body", "steel_light", 19.9, 26.0, 0.0, 0.0, 0.4, n=12)
box("bolt_extractor", "steel", 20.0, 24.4, -0.1, 0.16, 0.36, 0.43)
rod("bolt_shroud", "steel", 25.95, 27.5, 0.0, 0.0, 0.52, n=12)
rod("cocking_piece", "steel_dark", 27.45, 27.95, 0.0, 0.0, 0.3, n=8)
_stem = ("z", -35, (0.3, 0.0, 26.2))
box("handle_root", "steel_light", 25.97, 26.43, -0.2, 0.2, 0.25, 0.7)
box("handle_stem", "steel_light", 25.99, 26.41, -0.15, 0.15, 0.3, 1.5, rot=_stem)
rod("handle_knob", "steel_light", 25.83, 26.57, KNOB[0], KNOB[1], 0.37, n=8)

# ================================================================ 탄 묶음: 다섯 발이 쇠 클립에 물려 세로로 쌓여 있다.
# 트인 윗면 위, 뒤 다리의 홈에 꽂힌 자리에 그린다 (ReloadAnim 이 손을 따라 옮기고, 눌러 넣을 때 아래로 내린다)
group("kar98k_clip")
CLIP_LOW, ROUND_PITCH = 0.42, 0.37
for _i in range(5):
    _h = CLIP_LOW + _i * ROUND_PITCH
    rod(f"round_{_i}_case", "brass", 21.75, 24.4, 0.0, _h, 0.17, n=8)
    rod(f"round_{_i}_neck", "brass", 21.3, 21.77, 0.0, _h, 0.12, n=8)
    rod(f"round_{_i}_bullet", "copper", 20.7, 21.32, 0.0, _h, 0.11, n=8)
    rod(f"round_{_i}_tip", "copper", 20.4, 20.72, 0.0, _h, 0.07, n=8)
sym("clip_back", "steel_light", 24.38, 24.5, CLIP_LOW - 0.22, CLIP_LOW + 4 * ROUND_PITCH + 0.22, 0.2)
both("clip_lip", "steel_light", 24.2, 24.5, CLIP_LOW - 0.22, CLIP_LOW + 4 * ROUND_PITCH + 0.22, 0.17, 0.23)
CLIP_CENTER = (0, CLIP_LOW + 2 * ROUND_PITCH, 22.6)

# ================================================================ 탄 하나: 탄이 남은 총에 한 발씩 넣을 때 보인다. 묶음의 가운데 탄과 같은 자리에 그린다
# (ReloadAnim 이 손을 따라 옮기고, 눌러 넣을 때 아래로 내린다)
group("kar98k_round")
rod("single_case", "brass", 21.75, 24.4, 0.0, CLIP_CENTER[1], 0.17, n=8)
rod("single_rim", "brass", 24.38, 24.5, 0.0, CLIP_CENTER[1], 0.19, n=8)
rod("single_neck", "brass", 21.3, 21.77, 0.0, CLIP_CENTER[1], 0.12, n=8)
rod("single_bullet", "copper", 20.7, 21.32, 0.0, CLIP_CENTER[1], 0.11, n=8)
rod("single_tip", "copper", 20.4, 20.72, 0.0, CLIP_CENTER[1], 0.07, n=8)

# ================================================================ 기계식 조준기
group("kar98k_iron_sights")
# ---- 가늠쇠: 받침 위의 세모 날과 그것을 덮는 둥근 덮개
sym("front_blade", "steel_light", -1.0, -0.6, 0.76, SIGHT_H, 0.1)
sym("front_blade_foot", "steel_dark", -1.15, -0.45, 0.74, 0.9, 0.3)
g.HC = SIGHT_H - 0.2
s.arc("front_hood", "steel", -1.3, -0.3, 0.5, 0.07, (7, 8, 9))
g.HC = 0.0
# ---- 가늠자: 총열 위의 받침, 뒤가 조금 들린 긴 판(탄젠트식), 그 위의 조절 쇠, 뒤끝에 세운 V 홈 판
sym("rear_base", "steel", 15.1, 17.7, 0.3, 0.84, 0.9)
_leaf = ("x", -3, (0, 0.84, 15.3))
sym("rear_leaf", "steel", 15.3, 17.4, 0.84, 1.0, 0.6, rot=_leaf)
sym("rear_leaf_pivot", "steel_dark", 15.2, 15.6, 0.8, 1.06, 0.8)
for _i in range(5):
    box(f"rear_mark_{_i}", "white", 15.9 + _i * 0.22, 15.95 + _i * 0.22, 0.998, 1.01, -0.25, -0.06, rot=_leaf)
sym("rear_slider", "steel_light", 16.5, 16.85, 0.82, 1.14, 0.78, rot=_leaf)
NOTCH_L0, NOTCH_L1 = 17.3, 17.5
NOTCH_TOP = SIGHT_H + 0.13
both("rear_notch", "steel", NOTCH_L0, NOTCH_L1, 0.9, NOTCH_TOP, 0.07, 0.4)
sym("rear_notch_floor", "steel", NOTCH_L0 + 0.01, NOTCH_L1 - 0.01, 0.9, SIGHT_H - 0.14, 0.16)
SIGHT_L = (NOTCH_L0 + NOTCH_L1) / 2

# ================================================================ 내보내기
RES = g.RES


def dump(data, *path, indent="\t"):
    with open(os.path.join(RES, *path), "w", encoding="utf-8") as f:
        json.dump(data, f, indent=indent, ensure_ascii=False)


if __name__ == "__main__":
    with open(os.path.join(RES, "models", "item", "hk416.json"), encoding="utf-8") as f:
        display = json.load(f)["display"]
    with open(os.path.join(RES, "gun", "hk416.json"), encoding="utf-8") as f:
        refs = json.load(f)

    every = list(g.elements)
    while True:
        try:
            tex, pos = g.build()
            break
        except AssertionError:
            g.TEX *= 2
    tex.save(os.path.join(RES, "textures", "item", "kar98k.png"))
    bounds = GROUPS + [(None, len(every))]
    for (name, start), (_, end) in zip(bounds, bounds[1:]):
        g.elements[:] = every[start:end]
        dump(g.model(pos, [0, 0, 0], copy.deepcopy(display), "kar98k"), "models", "item", name + ".json", indent=None)
        print(name, end - start, "elements")
    g.elements[:] = every
    for name, _ in GROUPS:                         # 게임은 -16..32 를 벗어난 요소가 있으면 모델을 통째로 읽지 못한다
        with open(os.path.join(RES, "models", "item", name + ".json"), encoding="utf-8") as f:
            for e in json.load(f)["elements"]:
                assert all(-16 <= v <= 32 for v in e["from"] + e["to"]), (name, e["name"], e["from"], e["to"])
    import check_coplanar
    check_coplanar.fix([name for name, _ in GROUPS])

    # ---- 아이템 모델: 1인칭은 레이어 순서가 gun/kar98k.json 의 anim.layers 와 같아야 한다 (GunAnim 이 번호로 찾는다)
    def model(name):
        return {"type": "minecraft:model", "model": "ballistic:item/" + name}

    def has(component, on, off):
        return {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:" + component,
                "on_true": model(on) if on else {"type": "minecraft:empty"}, "on_false": model(off) if off else {"type": "minecraft:empty"}}

    def extras(prefix):
        # 조준기 파츠를 달면 기계식 조준기를 숨기고 레일을 보인다
        return [has("sight", None, prefix + "iron_sights"), has("sight", prefix + "rail", None)]

    first_person = [model("kar98k"), model("kar98k_bolt"), model("kar98k_clip"), model("kar98k_round")] + [model("hk416_casing")] * 4 \
        + [model("hk416_muzzle_flash")] + extras("kar98k_")
    normal = {"type": "minecraft:select", "property": "minecraft:display_context",
              "cases": [{"when": ["firstperson_righthand", "firstperson_lefthand"],
                         "model": {"type": "minecraft:composite", "models": first_person}}],
              "fallback": {"type": "minecraft:composite", "models": [model("kar98k"), model("kar98k_bolt")] + extras("kar98k_")}}
    showcase = {"type": "minecraft:composite", "models": [model("kar98k_side"), model("kar98k_side_bolt")] + extras("kar98k_side_")}
    dump({"model": {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:showcase",
                    "on_true": showcase, "on_false": normal}}, "items", "kar98k.json")

    # ---- 기준점 데이터: HK416 의 것을 바탕으로 다른 것만 바꾼다
    P = g.P
    # 가늠자가 총몸보다 한참 앞에 있다: 눈을 노리쇠 뒤끝보다 뒤에 둔다 (가까이 두면 눈이 총몸 속에 들어가 쇠가 화면을 덮는다)
    refs["aim"] = {"sight_point": P(0, SIGHT_H, SIGHT_L), "eye_distance": 0.76, "fov_scale": 0.8}
    refs["muzzle"] = P(0, 0, MUZZLE_L)
    refs["ejection_port"] = {"position": P(0.5, 0.4, 22.3), "direction": [1.0, 0.8, 0.2]}
    refs.pop("selector", None)
    # 노리쇠: 쏘고 delay 뒤에 lift 동안 손잡이를 올리고, back 동안 당기고, hold 동안 머물렀다가, return 동안 밀고, lower 동안 내린다 (밀리초).
    # 겨눈 채로 빠르게 한다: 조작 전체가 0.4초가 안 된다
    # 빈 탄피는 쏠 때가 아니라 노리쇠를 다 당겼을 때 튀어나온다
    _delay, _lift, _back, _hold, _return, _lower = 300.0, 70.0, 110.0, 40.0, 110.0, 60.0
    refs["anim"] = {"layers": ["body", "pump", "shell", "single", "casing", "casing", "casing", "casing", "muzzle_flash"],
                    "bolt_travel": 0.0, "muzzle": P(0, 0, MUZZLE_L),
                    "casing_center": refs["anim"]["casing_center"],
                    "eject_position": P(0.45, 0.4, 22.3), "casing_delay_ms": _delay + _lift + _back * 0.9}
    _clip = P(*CLIP_CENTER)
    _hand = [round(_clip[0] - 2.6, 3), round(_clip[1] - 3.2, 3), round(_clip[2] + 2.6, 3)]
    # bolt = 펌프가 아니라 노리쇠다: 받치는 손은 가만히 있고 오른손이 손잡이(handle)를 쥐고 움직인다.
    # turn = 손잡이를 올리는 각도 (총열 축 둘레), lift = 당겨진 정도 가운데 손잡이를 올리는 데 쓰는 앞부분의 비율,
    # hand = 손잡이의 공에서 오른손의 중심까지, hand_turn = 그때 손의 방향. 팔은 굵기 8, 길이 24 의 덩어리이고 hand_turn 으로 돌리면
    # 손끝에서 오른쪽 아래 뒤로 뻗는다. 손끝의 안쪽 위 모서리(엄지와 검지 자리)가 공을 무는 자리다: 그 모서리가 중심에서
    # (-2.4, 4.7, 2.3) 떨어져 있다. 손을 공 바로 밑에 두면(손바닥으로 받치면) 팔이 눈과 총 사이에 들어와 총을 통째로 가린다. shell = 탄 묶음의 가운데 (그려진 자리), eject = 묶음을 꽂는 순간의 왼손 자리
    refs["pump"] = {"travel": BOLT_TRAVEL, "delay_ms": _delay, "back_ms": _back, "hold_ms": _hold, "return_ms": _return,
                    "bolt": True, "turn": 80.0, "lift": 0.3, "axis": P(0, 0, 0), "handle": P(*KNOB), "hand": [2.4, -4.7, -2.3], "hand_turn": [48, 38, 0],
                    "lift_ms": _lift, "lower_ms": _lower,
                    "port": _hand, "shell": _clip, "eject": _hand, "eject_shell": _clip}
    refs["kick"] = 2.1
    refs["muzzle_flip"] = 0.95
    refs["flip_slow"] = 80.0
    refs.pop("parts", None)
    refs.pop("reload", None)
    # 조준기는 총몸 앞쪽 레일의 윗면, 총구 파츠는 가늠쇠 고리 바로 앞 (총열 끝을 덮어씌운다)
    refs["mounts"] = {"sight": P(0, RAIL_TOP, 17.0), "muzzle": P(0, 0, -1.4)}
    refs.pop("mount_rotations", None)
    # 오른손: 권총손잡이가 없다. 손목 밑의 휘어 내려간 자리를 밑에서 감아쥔다 (펌프 샷건과 같은 개머리판 모양, 같은 자리)
    _right = refs["hands"]["right"]
    _rc = P(0.3, -6.3, 30.7)
    _right["rotation"] = [40, 10, 0]
    _right["hand_center"] = [round(v, 3) for v in _rc]
    if "box" in _right:
        _right["box"] = {"from": [round(_rc[0] - 4, 3), round(_rc[1] - 4, 3), round(_rc[2] - 4, 3)],
                         "to": [round(_rc[0] + 4, 3), round(_rc[1] + 4, 3), round(_rc[2] + 20, 3)]}
    # 받치는 손: 나무 앞덮개를 밑에서 쥔다
    _left = refs["hands"]["left"]
    _center = P(-1.5, -5.0, 12.0)
    _left["hand_center"] = [round(v, 3) for v in _center]
    if "box" in _left:
        _left["box"] = {"from": [round(_center[0] - 4, 3), round(_center[1] - 4, 3), round(_center[2] - 4, 3)],
                        "to": [round(_center[0] + 4, 3), round(_center[1] + 4, 3), round(_center[2] + 20, 3)]}
    refs["_comment"] = "좌표는 모델 단위(1/16 블록). blockbench/gen_kar98k.py 가 만든다."
    dump(refs, "gun", "kar98k.json")
    print("texture", g.TEX, "sight", refs["aim"]["sight_point"], "pump", refs["pump"])
