"""AWM 모델 생성기. 볼트액션 저격총: 굵고 곧은 총열과 통 모양 제퇴기, 납작한 쇠 총몸과 그 위의 긴 레일,
총몸을 감싼 올리브색 수지 개머리 (엄지 구멍이 뚫린 손잡이, 볼받침, 고무 어깨받이), 작은 상자 탄창, 오른쪽의 큰 노리쇠 손잡이.

실행:  python gen_awm.py   (그다음 python gui_fit.py 로 인벤토리 아이콘 배치를 다시 계산한다)
결과:  models/item/awm.json              몸통
       models/item/awm_bolt.json         노리쇠와 손잡이 (쏜 뒤에, 그리고 빈 총을 재장전한 끝에 손잡이를 올려 뒤로 당겼다 민다)
       models/item/awm_magazine.json     탄창 (재장전 때 움직인다)
       models/item/awm_ext_magazine.json 대용량 탄창 (탄창 파츠를 달았을 때 기본 탄창 대신 보인다)
       models/item/ext_magazine_sr.json, items/..., part/...  대용량 탄창 (SR) 아이템의 모델
       models/item/awm_iron_sights.json  레일 위에 세워 쓰는 기계식 조준기 (조준기 파츠를 달면 숨긴다)
       models/item/awm_brake.json        제퇴기 (총구 파츠를 달면 숨긴다)
       textures/item/awm.png, items/awm.json, gun/awm.json

좌표계와 도구는 gen_shotgun.py 의 것을 그대로 쓴다 (불러와서 부품만 비우고 새로 쌓는다).
손잡이와 탄창의 자리는 HK416 과 맞춰 두었다: 탄창을 가는 모션을 SCAR 와 같이 쓴다 ("press").
노리쇠의 움직임은 Kar98k 와 같은 짜임이다 (기준점 데이터의 pump 에 bolt 를 적는다).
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
    "green":       ((92, 102, 66, 255), 9),      # 올리브색 수지 개머리
    "green_dark":  ((68, 77, 49, 255), 7),
    "steel":       ((50, 52, 57, 255), 10),      # 총몸
    "steel_dark":  ((31, 33, 37, 255), 8),       # 총열, 제퇴기, 탄창
    "steel_light": ((112, 115, 122, 255), 8),    # 닦인 쇠: 노리쇠
    "polymer":     ((24, 25, 28, 255), 6),       # 볼받침, 손잡이의 공
    "rubber":      ((16, 16, 18, 255), 5),       # 어깨받이
})
GROUPS = []


def group(name):
    GROUPS.append((name, len(g.elements)))


MUZZLE_L = -1.95                   # 총구 끝 (제퇴기의 앞끝). 모델 좌표의 한계(-16) 때문에 이보다 앞으로는 못 간다
RECV_F, RECV_R = 17.4, 28.4        # 총몸
RECV_TOP, RECV_W = 0.8, 1.5
RAIL_TOP = 1.12
SIGHT_H = 2.0                      # 조준선의 높이
SW = 0.95                          # 개머리 두께의 절반
BOLT_TRAVEL = 4.6
KNOB = (1.56, -0.74, 27.25)        # 노리쇠 손잡이의 공 (닫혀 있을 때)
MAG_L = 21.9                       # 탄창의 가운데 (재장전 모션의 기준, HK416 과 같다)
MAG_D, MAG_W = 3.2, 1.2

# ================================================================ 제퇴기: 통 모양, 옆으로 가스 구멍이 두 쌍. 총구 파츠를 달면 숨긴다
group("awm_brake")
ring("brake", "steel_dark", MUZZLE_L, -0.3, 0.62, 0.34)
ring("brake_bore", "dark", MUZZLE_L - 0.02, MUZZLE_L + 0.3, 0.24, 0.24)
ring("brake_lip", "steel", MUZZLE_L - 0.01, MUZZLE_L + 0.16, 0.66, 0.34)
for _i, _l in enumerate((-1.62, -1.0)):
    both(f"brake_port_{_i}", "dark", _l, _l + 0.4, -0.3, 0.3, 0.6, 0.64)
ring("brake_nut", "steel", -0.42, -0.1, 0.56, 0.1)

# ================================================================ 몸통
group("awm")
# ---- 총열: 굵고 곧다. 개머리 앞덮개 위에 떠 있다 (닿지 않는다). 길이 방향으로 얕은 홈이 있다
ring("barrel", "steel_dark", -0.8, RECV_F + 0.2, 0.47, 0.47)
for _i in range(6):
    box(f"flute_{_i}", "dark", 1.2, 15.4, 0.45, 0.48, -0.08, 0.08, rot=("z", 30 + _i * 60, (0, 0, 8.3)))
ring("barrel_root", "steel", 16.0, RECV_F + 0.1, 0.6, 0.16)
# ---- 총몸: 옆이 납작한 쇠 상자. 오른쪽에 탄피가 나오는 구멍, 왼쪽에 노리쇠 멈치
capped("receiver", "steel", RECV_F, RECV_R, -0.4, RECV_TOP, RECV_W, 0.26)
_X = RECV_W / 2
box("port", "dark", 20.5, 24.3, -0.05, 0.56, _X - 0.005, _X + 0.012)
box("port_lip", "steel_dark", 20.4, 24.4, -0.13, -0.05, _X - 0.005, _X + 0.04)
box("handle_slot", "dark", 26.7, 28.38, -0.12, 0.2, _X - 0.005, _X + 0.012)
both("recv_line", "steel_dark", RECV_F + 0.3, RECV_R - 0.3, 0.42, 0.47, _X - 0.005, _X + 0.012)
box("bolt_stop", "steel_dark", 25.6, 26.6, -0.1, 0.3, -_X - 0.1, -_X + 0.01)
for _i, _l in enumerate((18.4, 25.2)):                             # 총몸을 개머리에 죄는 나사
    octa(f"screw_{_i}", "steel_light|flat", "x", (0, -0.12, _l), 0.15, -_X - 0.02, _X + 0.02)
    octa(f"screw_slot_{_i}", "dark", "x", (0, -0.12, _l), 0.06, -_X - 0.03, _X + 0.03)
ring("recv_rear", "steel_dark", RECV_R - 0.02, RECV_R + 0.2, 0.5, 0.16)
# ---- 레일: 총몸 위에 붙박이
sym("rail_base", "steel_dark", RECV_F + 0.3, RECV_R - 0.3, RECV_TOP - 0.02, RECV_TOP + 0.1, 0.9)
for _i in range(16):
    _l = RECV_F + 0.4 + _i * 0.66
    sym(f"rail_{_i}", "steel", _l, _l + 0.38, RECV_TOP + 0.1, RAIL_TOP, 1.06)
# ---- 개머리: 앞덮개에서 어깨받이까지 한 덩어리의 수지. 총몸 밑은 탄창 자리로 배가 나오고, 손잡이 뒤로 엄지 구멍이 뚫려 있다
STOCK = [
    (5.2, -0.66), (17.5, -0.66), (17.7, -0.38), (28.6, -0.38), (28.9, -0.5), (34.2, -0.5), (34.6, 0.2), (42.6, 0.2),   # 윗면
    (42.6, -5.6),                                                                                               # 어깨받이의 아래끝
    (37.6, -5.6), (35.4, -4.0), (33.6, -2.1), (30.4, -1.8), (28.9, -2.2),                                       # 엄지 구멍의 뒷벽과 윗벽
    (24.9, -2.2), (23.9, -2.56), (19.9, -2.56), (19.5, -2.3), (6.6, -2.3), (5.2, -1.7),                       # 탄창 자리의 배, 앞덮개
]
profile("stock", "green", STOCK, -SW, SW, t=0.5)
sym("forend_channel", "dark", 5.3, 17.4, -0.7, -0.64, 1.1)
sym("forend_cap", "green_dark", 4.9, 5.26, -1.66, -0.7, 2 * SW - 0.24)
# 손잡이와 엄지 구멍의 아랫벽
_grip = ("x", -15, (0, -2.2, 29.6))
sym("grip", "green", 28.8, 30.8, -7.0, -1.9, 1.5, rot=_grip)
sym("grip_round", "green", 29.05, 30.55, -6.9, -2.2, 1.76, rot=_grip)
for _i in range(6):
    both(f"grip_groove_{_i}", "green_dark", 29.1, 30.5, -6.5 + _i * 0.66, -6.36 + _i * 0.66, 0.875, 0.9, rot=_grip)
bar("thumb_low", "green", (30.6, -6.55), (37.6, -5.5), 0.86, -0.78, 0.78)
bar("thumb_low_round", "green", (30.6, -6.55), (37.6, -5.5), 0.6, -SW + 0.05, SW - 0.05)
# 옆면의 선과 판: 앞덮개의 긴 홈, 총몸 밑의 이음매, 개머리의 패인 판
both("forend_groove", "green_dark", 7.0, 18.6, -1.6, -1.42, SW - 0.005, SW + 0.014)
both("stock_seam", "green_dark", 19.6, 28.8, -1.36, -1.3, SW - 0.005, SW + 0.012)
both("butt_panel", "green_dark", 36.6, 41.6, -4.6, -1.0, SW - 0.005, SW + 0.012)
both("butt_panel_in", "green", 36.9, 41.3, -4.3, -1.3, SW - 0.004, SW + 0.016)
for _i, _l in enumerate((6.4, 39.6)):                               # 멜빵 고리
    box(f"sling_{_i}", "steel_light", _l, _l + 0.9, -1.2 - _i * 1.6, -0.7 - _i * 1.6, -SW - 0.2, -SW + 0.01)
# 볼받침과 어깨받이 (사이에 길이 조절 판이 겹쳐 있다)
capped("cheek", "polymer", 35.0, 40.6, 0.18, 0.72, 1.5, 0.24)
both("cheek_screw", "steel_light", 37.6, 38.0, -0.5, -0.1, SW - 0.005, SW + 0.03)
for _i in range(2):
    sym(f"butt_spacer_{_i}", "steel_dark" if _i == 0 else "polymer", 42.6 + _i * 0.24, 42.86 + _i * 0.24, -5.64, 0.24, 2 * SW + 0.04)
capped("butt_pad", "rubber", 43.06, 43.9, -5.74, 0.34, 2 * SW + 0.1, 0.26)
for _i in range(8):
    sym(f"butt_groove_{_i}", "polymer", 43.89, 43.92, -5.3 + _i * 0.7, -5.12 + _i * 0.7, 1.2)
# ---- 탄창 자리의 테두리, 방아쇠울, 방아쇠
capped("magwell", "steel_dark", MAG_L - MAG_D / 2 - 0.2, MAG_L + MAG_D / 2 + 0.2, -2.72, -2.5, 1.5, 0.1, bottom=True)
sym("mag_catch", "steel_light", MAG_L + MAG_D / 2 + 0.2, MAG_L + MAG_D / 2 + 0.6, -3.0, -2.4, 0.4)
GUARD = [(25.1, -2.2), (25.05, -3.0), (25.4, -3.5), (26.0, -3.7), (27.9, -3.7), (28.5, -3.4), (28.8, -2.2)]
for _i, (_a, _b) in enumerate(zip(GUARD, GUARD[1:])):
    bar(f"guard_{_i}", "steel_dark|flat", _a, _b, 0.2, -0.28, 0.28)
for _i, (_l, _h) in enumerate(GUARD[1:-1]):
    octa(f"guard_knee_{_i}", "steel_dark|flat", "x", (0, _h, _l), 0.22, -0.28, 0.28)
s.curved_trigger(26.85, -2.2)
box("safety", "steel_light", 28.5, 29.3, 0.1, 0.34, _X - 0.02, _X + 0.2)

# ================================================================ 노리쇠: 구멍으로 보이는 몸통, 총몸 뒤로 나온 뭉치, 오른쪽으로 꺾여 내려간 손잡이와 큰 공
group("awm_bolt")
box("bolt_face", "steel_light", 20.6, 24.2, 0.0, 0.5, _X - 0.004, _X + 0.006)
box("bolt_flute", "steel", 21.0, 23.8, 0.2, 0.3, _X + 0.005, _X + 0.012)
rod("bolt_body", "steel_light", 24.4, RECV_R + 0.3, 0.0, 0.0, 0.34, n=12)
rod("bolt_shroud", "steel_dark", RECV_R + 0.2, RECV_R + 1.3, 0.0, 0.0, 0.44, n=12)
rod("cocking_piece", "steel_light", RECV_R + 1.25, RECV_R + 1.55, 0.0, 0.0, 0.2, n=8)
_stem = ("z", -35, (0.5, 0.0, 27.25))
box("handle_root", "steel_light", 27.0, 27.5, -0.16, 0.16, 0.3, 0.95)
box("handle_stem", "steel_light", 27.04, 27.46, -0.13, 0.13, 0.5, 1.62, rot=_stem)
rod("handle_knob", "polymer", 26.8, 27.7, KNOB[0], KNOB[1], 0.42, n=8)
rod("handle_knob_end", "polymer", 26.7, 27.8, KNOB[0], KNOB[1], 0.3, n=8)

# ================================================================ 탄창: 작은 쇠 상자. 밑이 개머리 밖으로 조금 나온다
def magazine(tag, bottom):
    """bottom = 몸통의 밑 (높이). 대용량은 같은 상자가 아래로 더 길고 리브가 하나 더 있다"""
    _f, _b = MAG_L - MAG_D / 2, MAG_L + MAG_D / 2
    sym(f"{tag}mag_top", "steel_dark", _f + 0.1, _b - 0.1, -2.5, -1.0, MAG_W - 0.1)
    sym(f"{tag}mag_body", "steel_dark", _f, _b, bottom, -2.4, MAG_W)
    for _i, _l in enumerate((-0.9, 0.5)):
        sym(f"{tag}mag_rib_{_i}", "steel", MAG_L + _l, MAG_L + _l + 0.3, bottom + 0.1, -2.74, MAG_W + 0.08)
    if bottom < -4.5:                                                  # 덧댄 부분의 경계를 두르는 띠
        sym(f"{tag}mag_band", "steel", _f - 0.06, _b + 0.06, -4.1, -3.9, MAG_W + 0.1)
    sym(f"{tag}mag_floor", "steel", _f - 0.12, _b + 0.12, bottom - 0.24, bottom + 0.02, MAG_W + 0.16)
    sym(f"{tag}mag_floor_lip", "steel_light", _f - 0.14, _f + 0.1, bottom - 0.2, bottom - 0.02, MAG_W - 0.3)


group("awm_magazine")
magazine("", -3.9)
# ================================================================ 대용량 탄창 (7발): 아래로 더 길다
group("awm_ext_magazine")
magazine("ext_", -5.2)

# ================================================================ 기계식 조준기: 레일 위에 세워 쓰는 앞뒤 한 쌍
group("awm_iron_sights")
_FS = 18.5                                                         # 가늠쇠의 가운데 (길이)
_B = RAIL_TOP
capped("front_base", "steel_dark", _FS - 0.6, _FS + 0.6, _B - 0.02, _B + 0.22, 1.2, 0.1)
both("front_clamp", "steel", _FS - 0.55, _FS + 0.55, _B - 0.24, _B + 0.04, 0.5, 0.64)
octa("front_hinge", "steel_light|flat", "x", (0, _B + 0.3, _FS), 0.15, -0.44, 0.44)
sym("front_body", "steel", _FS - 0.2, _FS + 0.2, _B + 0.2, _B + 0.5, 0.6)
for _side, _tag in ((1, "r"), (-1, "l")):
    _x0, _x1 = (0.22, 0.32) if _side > 0 else (-0.32, -0.22)
    box(f"front_ear_{_tag}", "steel", _FS - 0.22, _FS + 0.22, _B + 0.46, SIGHT_H + 0.12, _x0, _x1,
        rot=("z", -_side * 10, (_side * 0.27, _B + 0.48, _FS)))
sym("front_post", "steel_light", _FS - 0.06, _FS + 0.06, _B + 0.48, SIGHT_H, 0.09)
sym("front_post_tip", "white", _FS + 0.055, _FS + 0.075, SIGHT_H - 0.12, SIGHT_H - 0.01, 0.07)
sym("rear_base", "steel_dark", 26.6, 27.5, RAIL_TOP - 0.02, RAIL_TOP + 0.2, 1.1)
NOTCH_L0, NOTCH_L1 = 26.95, 27.15
both("rear_leaf", "steel_dark", NOTCH_L0, NOTCH_L1, RAIL_TOP + 0.18, SIGHT_H + 0.2, 0.09, 0.4)
sym("rear_leaf_floor", "steel_dark", NOTCH_L0 + 0.01, NOTCH_L1 - 0.01, RAIL_TOP + 0.18, SIGHT_H - 0.12, 0.2)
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
    tex.save(os.path.join(RES, "textures", "item", "awm.png"))
    bounds = GROUPS + [(None, len(every))]
    for (name, start), (_, end) in zip(bounds, bounds[1:]):
        g.elements[:] = every[start:end]
        dump(g.model(pos, [0, 0, 0], copy.deepcopy(display), "awm"), "models", "item", name + ".json", indent=None)
        print(name, end - start, "elements")
    g.elements[:] = every
    for name, _ in GROUPS:                         # 게임은 -16..32 를 벗어난 요소가 있으면 모델을 통째로 읽지 못한다
        with open(os.path.join(RES, "models", "item", name + ".json"), encoding="utf-8") as f:
            for e in json.load(f)["elements"]:
                assert all(-16 <= v <= 32 for v in e["from"] + e["to"]), (name, e["name"], e["from"], e["to"])
    import check_coplanar
    check_coplanar.fix([name for name, _ in GROUPS])

    # ---- 아이템 모델: 1인칭은 레이어 순서가 gun/awm.json 의 anim.layers 와 같아야 한다 (GunAnim 이 번호로 찾는다)
    def model(name):
        return {"type": "minecraft:model", "model": "ballistic:item/" + name}

    def irons(prefix):
        # 조준기 파츠를 달면 기계식 조준기를 숨긴다
        # 총구 파츠를 달면 제퇴기를 숨긴다
        return [{"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:sight",
                 "on_true": {"type": "minecraft:empty"}, "on_false": model(prefix + "iron_sights")},
                {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:muzzle",
                 "on_true": {"type": "minecraft:empty"}, "on_false": model(prefix + "brake")}]

    def parts(prefix):
        # 몸통, 노리쇠(레이어 "pump"), 탄창. 탄창 파츠를 달면 전용의 긴 탄창으로 바꿔 그린다
        return [model(prefix[:-1]), model(prefix + "bolt"),
                {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:magazine",
                 "on_true": model(prefix + "ext_magazine"), "on_false": model(prefix + "magazine")}]

    first_person = parts("awm_") + [model("hk416_casing")] * 4 + [model("hk416_muzzle_flash")] + irons("awm_")
    normal = {"type": "minecraft:select", "property": "minecraft:display_context",
              "cases": [{"when": ["firstperson_righthand", "firstperson_lefthand"],
                         "model": {"type": "minecraft:composite", "models": first_person}}],
              "fallback": {"type": "minecraft:composite", "models": parts("awm_") + irons("awm_")}}
    showcase = {"type": "minecraft:composite", "models": parts("awm_side_") + irons("awm_side_")}
    dump({"model": {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:showcase",
                    "on_true": showcase, "on_false": normal}}, "items", "awm.json")

    # ---- 기준점 데이터: HK416 의 것을 바탕으로 (손잡이와 탄창의 자리가 같다) 다른 것만 바꾼다
    P = g.P
    refs["aim"] = {"sight_point": P(0, SIGHT_H, SIGHT_L), "eye_distance": 0.5, "fov_scale": 0.8}
    refs["muzzle"] = P(0, 0, MUZZLE_L)
    refs["ejection_port"] = {"position": P(RECV_W / 2 + 0.02, 0.3, 22.4), "direction": [1.0, 0.5, 0.25]}
    refs.pop("selector", None)
    # 노리쇠: 쏘고 delay 뒤에 lift 동안 손잡이를 올리고, back 동안 당기고, hold 동안 머물렀다가, return 동안 밀고, lower 동안 내린다 (밀리초).
    # Kar98k 보다 조금 무겁고 느리다. 빈 탄피는 노리쇠를 다 당겼을 때 튀어나온다
    _delay, _lift, _back, _hold, _return, _lower = 320.0, 80.0, 130.0, 50.0, 130.0, 70.0
    refs["anim"] = {"layers": ["body", "pump", "magazine", "casing", "casing", "casing", "casing", "muzzle_flash"],
                    "bolt_travel": 0.0, "muzzle": P(0, 0, MUZZLE_L),
                    "casing_center": refs["anim"]["casing_center"],
                    "eject_position": P(RECV_W / 2 - 0.05, 0.3, 22.4), "casing_delay_ms": _delay + _lift + _back * 0.9}
    # bolt = 펌프가 아니라 노리쇠다 (Kar98k 의 설명 참고). 탄은 탄창으로 갈므로 탄을 넣는 손의 자리(port, shell, eject)는 쓰이지 않는다
    _unused = P(0, 0, 22.0)
    refs["pump"] = {"travel": BOLT_TRAVEL, "delay_ms": _delay, "back_ms": _back, "hold_ms": _hold, "return_ms": _return,
                    "bolt": True, "turn": 70.0, "lift": 0.3, "axis": P(0, 0, 0), "handle": P(*KNOB), "hand": [2.4, -4.7, -2.3], "hand_turn": [48, 38, 0],
                    "lift_ms": _lift, "lower_ms": _lower,
                    "port": _unused, "shell": _unused, "eject": _unused, "eject_shell": _unused}
    refs.pop("parts", None)
    # 재장전: 탄창은 SCAR 처럼 곧게 갈고, 빈 총이었으면 그 뒤에 노리쇠를 한 번 조작한다 (ReloadAnim 의 magBolt)
    refs["reload"] = "press"
    refs["kick"] = 2.1
    refs["muzzle_flip"] = 1.0
    refs["flip_slow"] = 100.0
    # 조준기는 총몸 위 레일, 총구 파츠는 제퇴기 자리 (총열 끝을 덮어씌운다)
    refs["mounts"] = {"sight": P(0, RAIL_TOP, 23.0), "muzzle": P(0, 0, -0.7)}
    refs.pop("mount_rotations", None)
    refs["own_magazine"] = True                    # 탄창 파츠를 달아도 파츠의 모델을 붙이지 않는다 (위의 parts 가 그린다)
    refs["_comment"] = "좌표는 모델 단위(1/16 블록). blockbench/gen_awm.py 가 만든다. 손잡이와 탄창의 자리는 HK416 과 같다."
    dump(refs, "gun", "awm.json")
    # ---- 대용량 탄창 (SR) 아이템: 인벤토리에서 보이는 모델. 이 총의 긴 탄창을 그대로 쓰되, 소총용 대용량 탄창(ext_magazine)의
    # 자리로 옮겨서 그 배치(display)를 같이 쓴다. 상자가 작으므로 인벤토리에서는 키워 보인다.
    # 총에 끼웠을 때의 모습은 위의 awm_ext_magazine 이 그린다 (own_magazine)
    def span(elements):
        return ([min(e["from"][i] for e in elements) for i in range(3)], [max(e["to"][i] for e in elements) for i in range(3)])

    with open(os.path.join(RES, "models", "item", "ext_magazine.json"), encoding="utf-8") as f:
        rifle = json.load(f)
    with open(os.path.join(RES, "models", "item", "awm_ext_magazine.json"), encoding="utf-8") as f:
        item = json.load(f)
    (a0, a1), (b0, b1) = span(rifle["elements"]), span(item["elements"])
    move = [(a0[i] + a1[i]) / 2 - (b0[i] + b1[i]) / 2 for i in range(3)]
    for e in item["elements"]:
        for key in ("from", "to"):
            e[key] = [round(v + d, 4) for v, d in zip(e[key], move)]
        if "rotation" in e:
            e["rotation"]["origin"] = [round(v + d, 4) for v, d in zip(e["rotation"]["origin"], move)]
    item["display"] = copy.deepcopy(rifle["display"])
    item["display"]["gui"]["scale"] = [round(v * 2.0, 4) for v in item["display"]["gui"]["scale"]]
    dump(item, "models", "item", "ext_magazine_sr.json", indent=None)
    dump({"model": model("ext_magazine_sr")}, "items", "ext_magazine_sr.json")
    dump({"_comment": "좌표는 파츠 모델(models/item/ext_magazine_sr.json) 기준, 모델 단위(1/16 블록). blockbench/gen_awm.py 가 만든다.",
          "slot": "magazine", "mount": [round(v + d, 3) for v, d in zip(P(0, -1.0, MAG_L), move)]}, "part", "ext_magazine_sr.json")
    print("texture", g.TEX, "sight", refs["aim"]["sight_point"], "mounts", refs["mounts"])
