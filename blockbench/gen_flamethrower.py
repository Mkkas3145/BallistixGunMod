"""화염 방사기 모델 생성기. 어깨에 대고 쏘는 휴대용: 그을린 분사구와 구멍 뚫린 방열통, 분사구 밑의 점화기(늘 켜져 있는 작은 불씨),
수지 앞덮개와 그 위의 가느다란 압축가스 통, 밸브 뭉치(압력계와 붉은 손바퀴), 그 밑에 가로로 매단 붉은 연료통, 관으로 된 개머리.

실행:  python gen_flamethrower.py   (그다음 python gui_fit.py 로 인벤토리 아이콘 배치를 다시 계산한다)
결과:  models/item/flamethrower.json           몸통
       models/item/flamethrower_magazine.json  연료통 (재장전 때 탄창처럼 갈아 끼운다)
       textures/item/flamethrower.png, items/flamethrower.json, gun/flamethrower.json
       textures/item/fuel_canister.png, models/item/fuel_canister.json, items/fuel_canister.json  연료통 아이템 (인벤토리 그림)

좌표계와 도구는 gen_shotgun.py 의 것을 그대로 쓴다 (불러와서 부품만 비우고 새로 쌓는다).
손잡이의 자리는 HK416 과 맞춰 두었다. 연료통은 전용 모션으로 간다: 돌려 풀어 빼고, 새 통을 끼워 돌려 잠근다 (ReloadAnim 의 TANK_*).
"""
import copy
import json
import os

import gen_shotgun as s

g = s.g
g.elements.clear()                 # 펌프 샷건의 부품을 비우고 새로 쌓는다
box, sym, octa, ring = g.box, g.sym, g.octa, g.ring
rod, bar, capped, both = s.rod, s.bar, s.capped, s.both
g.HC = 0.0
g.MATS.update({
    "steel":       ((58, 60, 66, 255), 10),      # 밸브 뭉치
    "steel_dark":  ((33, 35, 39, 255), 8),       # 분사관, 방열통, 개머리 관
    "steel_light": ((128, 131, 138, 255), 8),    # 닦인 쇠: 압축가스 통, 죔쇠
    "scorched":    ((74, 58, 50, 255), 12),      # 불에 그을린 분사구
    "scorched_hot":((104, 70, 46, 255), 10),     # 분사구 끝: 달궈졌다 식은 구릿빛
    "polymer":     ((27, 28, 31, 255), 6),       # 앞덮개, 손잡이, 어깨받이
    "polymer_dark":((16, 16, 18, 255), 4),
    "rubber":      ((15, 15, 17, 255), 5),
    "tank":        ((158, 40, 32, 255), 9),      # 연료통: 붉은 칠
    "tank_dark":   ((112, 28, 24, 255), 7),
    "hazard":      ((222, 178, 44, 255), 6),     # 경고 띠
    "brass":       ((188, 150, 70, 255), 7),     # 이음쇠, 압력계 테
    "copper":      ((170, 98, 58, 255), 6),      # 점화기로 가는 가는 관
    "valve_red":   ((190, 46, 38, 255), 5),      # 손바퀴
    "pilot":       ((96, 170, 255, 255), 0),     # 점화기의 불씨 (스스로 빛난다)
})
GROUPS = []


def group(name):
    GROUPS.append((name, len(g.elements)))


MUZZLE_L = -1.95                   # 분사구 끝. 모델 좌표의 한계(-16) 때문에 이보다 앞으로는 못 간다
RECV_F, RECV_R = 15.8, 31.3        # 밸브 뭉치. 뒤끝이 손잡이 위까지 온다 (손잡이가 뭉치 밑면에 붙는다)
RECV_TOP, RECV_BOTTOM, RECV_W = 0.9, -2.2, 1.6
FORE_F = 8.0                       # 앞손잡이의 앞끝
FORE_R = 1.0                       # 앞손잡이의 반지름
SIGHT_H = 2.3                      # 조준선의 높이 (앞손잡이 위의 가스통 너머로 본다)
MAG_L = 21.9                       # 연료통의 가운데 (재장전 모션의 기준)
TANK_H, TANK_R = -4.0, 1.5         # 연료통의 축 높이와 반지름
TANK_F, TANK_B = 17.7, 24.6

# ================================================================ 몸통
group("flamethrower")
# ---- 분사구: 앞으로 갈수록 벌어지는 나팔 모양의 버너. 세 단으로 넓어지고, 끝은 불에 달궈져 구릿빛이다. 속은 검고 가운데에 분사 꼭지가 보인다
ring("burner_1", "scorched", -0.5, 0.6, 0.72, 0.34)
ring("burner_2", "scorched", -1.3, -0.44, 0.86, 0.3)
ring("burner_3", "scorched_hot", MUZZLE_L, -1.24, 1.0, 0.2)
ring("burner_step_1", "steel_dark", -0.56, -0.42, 0.9, 0.2)
ring("burner_step_2", "steel_dark", -1.36, -1.22, 1.04, 0.2)
ring("burner_throat", "dark", -1.7, -1.3, 0.82, 0.82)
rod("burner_jet", "steel_light", -1.86, -1.6, 0.0, 0.0, 0.2, n=8)
rod("burner_jet_hole", "dark", -1.88, -1.84, 0.0, 0.0, 0.09, n=6)
# ---- 분사관과 방열통: 굵은 연료관을 구멍 뚫린 통이 감싼다. 구멍 속으로 관이 비친다. 관 위로 가는 가스관이 나란히 간다
ring("barrel", "steel_dark", -0.6, RECV_F + 0.2, 0.46, 0.46)
ring("shroud", "steel_dark", 0.5, 7.4, 0.8, 0.1)
ring("shroud_front", "steel", 0.44, 0.8, 0.87, 0.2)
ring("shroud_mid", "steel", 3.8, 4.1, 0.85, 0.1)
ring("shroud_rear", "steel", 7.2, 7.62, 0.9, 0.5)
for _i in range(6):
    _l = 1.05 + _i * 1.02
    if 3.5 < _l + 0.3 < 4.3:
        continue
    both(f"vent_side_{_i}", "dark", _l, _l + 0.6, -0.17, 0.17, 0.79, 0.806)
    both(f"vent_low_{_i}", "dark", _l, _l + 0.6, -0.17, 0.17, 0.79, 0.806, rot=("z", 60, (0, 0, _l + 0.3)))
rod("gas_pipe", "copper", 0.2, FORE_F + 0.2, 0.0, 1.0, 0.11, n=6)
for _i, _l in enumerate((1.6, 5.4)):
    sym(f"pipe_clamp_{_i}", "steel_light", _l, _l + 0.3, 0.7, 1.18, 0.36)
# ---- 점화기: 버너 바로 밑에서 늘 타고 있는 작은 불씨. 방열통 밑의 점화 상자에서 가는 관으로 가스를 받는다
_PH = -1.3
rod("pilot_tube", "brass", -1.5, 1.9, 0.0, _PH, 0.15, n=8)
rod("pilot_tip", "scorched_hot", -1.84, -1.46, 0.0, _PH, 0.21, n=8)
rod("pilot_flame", "pilot", -1.93, -1.82, 0.0, _PH, 0.1, n=6)
for _e in g.elements[-12:]:
    _e["emission"] = 15
sym("pilot_arm", "steel", 1.2, 1.5, _PH + 0.1, -0.7, 0.3)
sym("igniter_box", "steel", 1.8, 3.2, -1.76, -0.84, 0.6)
sym("igniter_button", "valve_red", 2.2, 2.8, -1.9, -1.74, 0.26)
rod("pilot_line", "copper", 3.2, FORE_F + 0.3, 0.0, -1.34, 0.075, n=6)
# ---- 앞손잡이: 연료관을 감싼 둥근 수지 통. 불길의 열을 막는 앞뒤의 쇠 테, 미끄럼을 막는 고리 모양의 골
ring("forend", "polymer", FORE_F, RECV_F + 0.02, FORE_R, 0.6)
for _i in range(8):
    _l = FORE_F + 0.75 + _i * 0.84
    ring(f"forend_rib_{_i}", "polymer_dark", _l, _l + 0.3, FORE_R + 0.045, 0.2)
ring("forend_guard_f", "steel", FORE_F - 0.3, FORE_F + 0.1, FORE_R + 0.2, 0.5)
ring("forend_guard_r", "steel", RECV_F - 0.36, RECV_F + 0.04, FORE_R + 0.12, 0.4)
# ---- 압축가스 통: 앞손잡이 위에 얹은 가는 통. 앞끝의 꼭지에서 가스관이 버너로 가고, 뒤끝의 꼭지가 밸브 뭉치로 들어간다
_GH = FORE_R + 0.44
rod("gas_bottle", "steel_light", 9.4, 14.4, 0.0, _GH, 0.42, n=12)
rod("gas_bottle_nose", "steel_light", 9.05, 9.45, 0.0, _GH, 0.3, n=12)
rod("gas_bottle_tail", "steel_light", 14.35, 14.7, 0.0, _GH, 0.3, n=12)
rod("gas_bottle_band", "hazard", 11.2, 11.7, 0.0, _GH, 0.44, n=12)
rod("gas_bottle_neck", "brass", 14.7, RECV_F + 0.1, 0.0, _GH, 0.19, n=8)
rod("gas_bottle_valve", "brass", 8.5, 9.1, 0.0, _GH, 0.17, n=8)
sym("gas_valve_drop", "brass", 8.3, 8.6, 1.0, _GH + 0.16, 0.3)
for _i, _l in enumerate((10.0, 13.5)):
    sym(f"gas_clamp_{_i}", "steel", _l, _l + 0.34, FORE_R - 0.05, _GH + 0.48, 0.96)
# ---- 밸브 뭉치: 옆이 납작한 쇠 상자. 앞쪽 위는 가스통의 꼭지를 받는 턱으로 한 단 높다. 옆에 덧댄 판과 나사, 왼쪽에 경고 띠
capped("receiver", "steel", RECV_F, RECV_R, RECV_BOTTOM, RECV_TOP, RECV_W, 0.26)
capped("regulator", "steel_dark", RECV_F, 19.4, RECV_TOP - 0.02, 1.9, 1.2, 0.2)
octa("regulator_knob", "brass|flat", "H", (0, 1.9, 17.6), 0.7, 1.88, 2.14)
octa("regulator_knob_top", "steel_dark|flat", "H", (0, 2.1, 17.6), 0.36, 2.12, 2.2)
_X = RECV_W / 2
both("side_plate", "steel_dark", 20.4, 28.4, -1.7, 0.42, _X - 0.005, _X + 0.05)
both("side_plate_in", "steel", 20.7, 28.1, -1.42, 0.14, _X + 0.04, _X + 0.064)
for _i, (_l, _h) in enumerate(((20.9, 0.0), (27.9, 0.0), (20.9, -1.28), (27.9, -1.28))):
    octa(f"plate_screw_{_i}", "steel_light|flat", "x", (0, _h, _l), 0.17, -_X - 0.08, _X + 0.08)
both("recv_line", "steel_dark", RECV_F + 0.4, 20.0, -0.92, -0.86, _X - 0.005, _X + 0.012)
box("warn_plate", "hazard", 22.3, 25.9, -0.92, -0.34, -_X - 0.078, -_X - 0.05)
for _i in range(4):
    box(f"warn_stripe_{_i}", "dark", 22.6 + _i * 0.86, 22.95 + _i * 0.86, -0.92, -0.34, -_X - 0.086, -_X - 0.06,
        rot=("x", 0, (0, 0, 0)) if False else None)
# 오른쪽의 손바퀴: 연료를 여닫는 밸브
octa("valve_hub", "brass|flat", "x", (0, -0.1, 18.3), 0.44, _X - 0.01, _X + 0.5)
octa("valve_wheel", "valve_red|flat", "x", (0, -0.1, 18.3), 1.5, _X + 0.2, _X + 0.38)
octa("valve_wheel_in", "dark", "x", (0, -0.1, 18.3), 0.96, _X + 0.19, _X + 0.39)
for _i in range(2):
    box(f"valve_spoke_{_i}", "valve_red|flat", 17.6, 19.0, -0.19, -0.01, _X + 0.22, _X + 0.36,
        rot=("x", _i * 90 + 20, (0, -0.1, 18.3)))
# 왼쪽 뒤의 압력계: 쏘는 사람을 향한 둥근 계기. 흰 판에 붉은 바늘
_GX, _GA = -_X - 0.5, 0.2
rod("gauge_body", "brass", 28.6, 29.6, _GX, _GA, 0.62, n=12)
rod("gauge_face", "white", 29.56, 29.64, _GX, _GA, 0.5, n=12)
box("gauge_needle", "valve_red|flat", 29.63, 29.66, _GA, _GA + 0.42, _GX - 0.045, _GX + 0.045, rot=("z", -40, (_GX, _GA, 29.64)))
rod("gauge_pin", "dark", 29.63, 29.67, _GX, _GA, 0.08, n=6)
box("gauge_stem", "brass", 28.8, 29.3, _GA - 0.2, _GA + 0.2, -_X - 0.02, -_X + 0.08)
# 윗면의 조준기: 낮은 등줄기, 뒤의 가늠자, 앞손잡이 앞끝의 가늠쇠
sym("top_rib", "steel_dark", 19.6, RECV_R - 0.5, RECV_TOP - 0.02, RECV_TOP + 0.16, 0.7)
NOTCH_L0, NOTCH_L1 = 29.4, 29.6
sym("rear_base", "steel_dark", 29.0, 30.0, RECV_TOP + 0.14, RECV_TOP + 0.34, 1.0)
both("rear_leaf", "steel_dark", NOTCH_L0, NOTCH_L1, RECV_TOP + 0.3, SIGHT_H + 0.2, 0.09, 0.42)
sym("rear_leaf_floor", "steel_dark", NOTCH_L0 + 0.01, NOTCH_L1 - 0.01, RECV_TOP + 0.3, SIGHT_H - 0.12, 0.2)
SIGHT_L = (NOTCH_L0 + NOTCH_L1) / 2
# 가늠쇠: 앞손잡이 앞끝의 쇠 테에 죄어 붙인 받침, 그 위의 몸통, 바깥으로 벌어진 두 날개 사이에 선 가는 기둥 (끝에 흰 점)
_FS = 7.9
_B = FORE_R + 0.2
capped("front_base", "steel_dark", _FS - 0.62, _FS + 0.62, _B - 0.04, _B + 0.26, 1.16, 0.1)
both("front_clamp", "steel", _FS - 0.5, _FS + 0.5, _B - 0.34, _B + 0.02, 0.5, 0.66)
for _i, _l in enumerate((_FS - 0.3, _FS + 0.3)):
    octa(f"front_clamp_screw_{_i}", "steel_light|flat", "x", (0, _B - 0.16, _l), 0.13, -0.69, 0.69)
sym("front_body", "steel", _FS - 0.26, _FS + 0.26, _B + 0.22, _B + 0.56, 0.66)
bar("front_ramp", "steel|flat", (_FS + 0.6, _B + 0.2), (_FS + 0.2, _B + 0.52), 0.14, -0.3, 0.3)
for _side, _tag in ((1, "r"), (-1, "l")):
    _x0, _x1 = (0.24, 0.35) if _side > 0 else (-0.35, -0.24)
    box(f"front_ear_{_tag}", "steel_dark", _FS - 0.24, _FS + 0.24, _B + 0.5, SIGHT_H + 0.16, _x0, _x1,
        rot=("z", -_side * 11, (_side * 0.3, _B + 0.52, _FS)))
    box(f"front_ear_tip_{_tag}", "steel", _FS - 0.24, _FS + 0.24, SIGHT_H + 0.1, SIGHT_H + 0.2, _x0 - 0.01, _x1 + 0.01,
        rot=("z", -_side * 11, (_side * 0.3, _B + 0.52, _FS)))
sym("front_post", "steel_light", _FS - 0.07, _FS + 0.07, _B + 0.54, SIGHT_H, 0.1)
sym("front_post_tip", "white", _FS + 0.065, _FS + 0.085, SIGHT_H - 0.14, SIGHT_H - 0.01, 0.08)
# ---- 연료통을 받는 자리: 앞의 받침판, 등받이, 그리고 뒤의 이음쇠 (통의 꼭지가 여기에 물려 돌아 잠긴다. 굵은 관으로 뭉치에 이어진다)
sym("cradle_front", "steel_dark", TANK_F - 0.9, TANK_F - 0.5, TANK_H - 0.5, RECV_BOTTOM + 0.02, 1.4)
sym("cradle_seat", "steel_dark", TANK_F - 0.5, TANK_B + 0.3, RECV_BOTTOM - 0.3, RECV_BOTTOM + 0.02, 1.2)
rod("coupling", "brass", TANK_B + 0.3, TANK_B + 0.92, 0.0, TANK_H, 0.62, n=12)
rod("coupling_ring", "steel_light", TANK_B + 0.24, TANK_B + 0.42, 0.0, TANK_H, 0.74, n=12)
sym("coupling_pipe", "brass", TANK_B + 0.42, TANK_B + 0.86, TANK_H + 0.3, RECV_BOTTOM + 0.02, 0.5)
# ---- 손잡이 (밸브 뭉치의 밑면에 붙는다), 방아쇠울, 방아쇠
_grip = ("x", -15, (0, -2.2, 29.6))
sym("grip_root", "steel_dark", 28.5, 31.1, -2.5, RECV_BOTTOM + 0.02, 1.5)
sym("grip", "polymer", 28.8, 30.8, -7.0, -1.9, 1.5, rot=_grip)
sym("grip_round", "polymer", 29.05, 30.55, -6.9, -2.2, 1.76, rot=_grip)
for _i in range(6):
    both(f"grip_groove_{_i}", "polymer_dark", 29.1, 30.5, -6.5 + _i * 0.66, -6.36 + _i * 0.66, 0.875, 0.9, rot=_grip)
sym("grip_cap", "steel_dark", 28.7, 30.9, -7.2, -6.9, 1.6, rot=_grip)
GUARD = [(25.75, -2.2), (25.7, -3.0), (26.0, -3.5), (26.5, -3.7), (27.9, -3.7), (28.5, -3.4), (28.8, -2.2)]
for _i, (_a, _b) in enumerate(zip(GUARD, GUARD[1:])):
    bar(f"guard_{_i}", "steel_dark|flat", _a, _b, 0.2, -0.28, 0.28)
for _i, (_l, _h) in enumerate(GUARD[1:-1]):
    octa(f"guard_knee_{_i}", "steel_dark|flat", "x", (0, _h, _l), 0.22, -0.28, 0.28)
s.curved_trigger(27.1, -2.2)
# ---- 개머리: 위아래 두 줄의 관이 어깨받이에서 만나는 틀. 위 관에는 볼받침을 씌웠다
ring("stock_tube", "steel_dark", RECV_R - 0.1, 40.9, 0.4, 0.4)
ring("stock_collar", "steel", RECV_R - 0.02, RECV_R + 0.5, 0.58, 0.2)
bar("stock_strut", "steel_dark|flat", (31.0, -1.6), (40.6, -3.7), 0.5, -0.25, 0.25)
sym("stock_strut_root", "steel", RECV_R - 0.3, RECV_R + 0.3, -2.0, -1.0, 0.9)
capped("cheek", "polymer", 33.4, 38.6, 0.36, 0.9, 1.3, 0.22)
sym("stock_brace", "steel_dark", 36.4, 36.8, -2.6, -0.36, 0.44)
capped("butt", "polymer", 40.6, 41.6, -4.5, 0.9, 1.5, 0.25)
sym("butt_pad", "rubber", 41.6, 42.1, -4.6, 1.0, 1.62)
for _i in range(6):
    sym(f"butt_groove_{_i}", "polymer", 42.09, 42.12, -4.2 + _i * 0.84, -4.0 + _i * 0.84, 1.2)

# ================================================================ 연료통: 밸브 뭉치 밑에 가로로 물린 붉은 통. 재장전 때 통째로 간다.
# 양 끝이 둥글게 좁아지고, 가운데에 경고 띠와 흰 표식 판, 용접 이음매가 있다. 뒤끝의 꼭지가 이음쇠에 물린다
group("flamethrower_magazine")
rod("tank", "tank", TANK_F, TANK_B - 0.5, 0.0, TANK_H, TANK_R, n=16)
for _tag, _l0, _l1 in (("f", TANK_F - 0.3, TANK_F + 0.02), ("b", TANK_B - 0.52, TANK_B - 0.2)):
    rod(f"tank_dome_{_tag}", "tank", _l0, _l1, 0.0, TANK_H, TANK_R - 0.3, n=16)
rod("tank_dome_f2", "tank_dark", TANK_F - 0.52, TANK_F - 0.28, 0.0, TANK_H, TANK_R - 0.72, n=12)
rod("tank_plug", "steel_light", TANK_F - 0.7, TANK_F - 0.5, 0.0, TANK_H, 0.3, n=8)
rod("tank_neck", "brass", TANK_B - 0.22, TANK_B + 0.3, 0.0, TANK_H, 0.5, n=12)
rod("tank_band", "hazard", 20.2, 21.0, 0.0, TANK_H, TANK_R + 0.03, n=16)
rod("tank_seam", "tank_dark", 22.6, 22.74, 0.0, TANK_H, TANK_R + 0.02, n=16)
for _i, _l in enumerate((18.5, 23.3)):
    rod(f"tank_strap_{_i}", "steel_light", _l, _l + 0.28, 0.0, TANK_H, TANK_R + 0.05, n=16)
both("tank_label", "white", 21.3, 22.4, TANK_H - 0.24, TANK_H + 0.24, TANK_R - 0.02, TANK_R + 0.012)


# ================================================================ 내보내기
RES = g.RES


def dump(data, *path, indent="\t"):
    with open(os.path.join(RES, *path), "w", encoding="utf-8") as f:
        json.dump(data, f, indent=indent, ensure_ascii=False)


def canister_icon():
    """연료통 아이템의 인벤토리 그림 (16x16): 붉은 말통. 손잡이, 주둥이, 가운데의 불꽃 표식."""
    from PIL import Image
    rows = [
        "................",
        "..oooo....ooo...",
        ".oRRRRo..oyyyo..",
        ".oRooRooooyyo...",
        ".oRo.oRRRRRRo...",
        "oRRRRRRRRRRRRo..",
        "oRrRRRRyRRRRRo..",
        "oRrRRRyyRRRRdo..",
        "oRrRRRyYyRRRdo..",
        "oRrRRyYYyRRRdo..",
        "oRrRRyYYYyRRdo..",
        "oRrRRRyYyRRRdo..",
        "oRrRRRRRRRRRdo..",
        "oRRRRRRRRRRddo..",
        "oddddddddddddo..",
        ".oooooooooooo...",
    ]
    colors = {".": (0, 0, 0, 0), "o": (52, 14, 12, 255), "R": (176, 44, 34, 255), "r": (214, 84, 66, 255),
              "d": (122, 28, 24, 255), "y": (236, 178, 48, 255), "Y": (255, 236, 150, 255)}
    image = Image.new("RGBA", (16, 16))
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            image.putpixel((x + 1 if x < 15 else x, y), colors[c])
    return image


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
    tex.save(os.path.join(RES, "textures", "item", "flamethrower.png"))
    bounds = GROUPS + [(None, len(every))]
    for (name, start), (_, end) in zip(bounds, bounds[1:]):
        g.elements[:] = every[start:end]
        dump(g.model(pos, [0, 0, 0], copy.deepcopy(display), "flamethrower"), "models", "item", name + ".json", indent=None)
        print(name, end - start, "elements")
    g.elements[:] = every
    for name, _ in GROUPS:                         # 게임은 -16..32 를 벗어난 요소가 있으면 모델을 통째로 읽지 못한다
        with open(os.path.join(RES, "models", "item", name + ".json"), encoding="utf-8") as f:
            for e in json.load(f)["elements"]:
                assert all(-16 <= v <= 32 for v in e["from"] + e["to"]), (name, e["name"], e["from"], e["to"])
    import check_coplanar
    check_coplanar.fix([name for name, _ in GROUPS])

    def model(name):
        return {"type": "minecraft:model", "model": "ballistic:item/" + name}

    def parts(prefix):
        return [model(prefix[:-1]), model(prefix + "magazine")]

    # 레이어 순서는 gun/flamethrower.json 의 anim.layers 와 같아야 한다 (GunAnim 이 번호로 찾는다). 탄피도 총구 화염도 없다
    normal = {"type": "minecraft:composite", "models": parts("flamethrower_")}
    showcase = {"type": "minecraft:composite", "models": parts("flamethrower_side_")}
    dump({"model": {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:showcase",
                    "on_true": showcase, "on_false": normal}}, "items", "flamethrower.json")

    # ---- 기준점 데이터: HK416 의 것을 바탕으로 (손잡이와 탄창의 자리가 같다) 다른 것만 바꾼다
    P = g.P
    refs["aim"] = {"sight_point": P(0, SIGHT_H, SIGHT_L), "eye_distance": 0.5, "fov_scale": 0.9}
    refs["muzzle"] = P(0, 0, MUZZLE_L)
    refs.pop("selector", None)
    refs.pop("parts", None)
    refs["anim"] = {"layers": ["body", "magazine"], "bolt_travel": 0.0, "muzzle": P(0, 0, MUZZLE_L),
                    "casing_center": refs["anim"]["casing_center"], "eject_position": refs["anim"]["eject_position"]}
    refs["reload"] = "tank"                        # 전용 모션: 연료통을 돌려 풀고 돌려 잠근다 (ReloadAnim 의 TANK_*)
    refs["mounts"] = {}
    refs.pop("mount_rotations", None)
    refs["_comment"] = "좌표는 모델 단위(1/16 블록). blockbench/gen_flamethrower.py 가 만든다. 손잡이와 연료통의 자리는 HK416 의 손잡이·탄창과 같다."
    dump(refs, "gun", "flamethrower.json")

    # ---- 연료통 아이템
    canister_icon().save(os.path.join(RES, "textures", "item", "fuel_canister.png"))
    dump({"parent": "minecraft:item/generated", "textures": {"layer0": "ballistic:item/fuel_canister"}}, "models", "item", "fuel_canister.json")
    dump({"model": model("fuel_canister")}, "items", "fuel_canister.json")
    print("texture", g.TEX, "sight", refs["aim"]["sight_point"])
