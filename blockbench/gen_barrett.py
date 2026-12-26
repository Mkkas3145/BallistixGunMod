"""바렛 M82 모델 생성기. .50 구경 반자동 대물 저격총: 굵은 홈 파인 총열과 화살촉 모양의 큰 제퇴기, 길고 높은 상자 모양의 총몸과
그 위를 덮은 긴 레일, 접어 올린 양각대, 큰 상자 탄창, 총몸에서 그대로 이어진 개머리와 그 밑의 뒷손잡이.

실행:  python gen_barrett.py   (그다음 python gui_fit.py 로 인벤토리 아이콘 배치를 다시 계산한다)
결과:  models/item/barrett.json              몸통
       models/item/barrett_bolt.json         노리쇠뭉치와 장전손잡이 (쏠 때 뒤로 움직인다)
       models/item/barrett_magazine.json     탄창 (재장전 때 움직인다)
       models/item/barrett_iron_sights.json  세워 쓰는 기계식 조준기 (조준기 파츠를 달면 숨긴다)
       models/item/barrett_brake.json        제퇴기 (총구 파츠를 달면 숨긴다)
       textures/item/barrett.png, items/barrett.json, gun/barrett.json

좌표계와 도구는 gen_shotgun.py 의 것을 그대로 쓴다 (불러와서 부품만 비우고 새로 쌓는다).
손의 자리, 탄창의 자리, 장전손잡이의 자리는 AKM 과 맞춰 두었다: 재장전 모션을 AKM 과 같이 쓴다 ("rack").
레일은 총몸에 붙박이라 조준기 파츠를 달아도 따로 보일 것이 없다.
"""
import copy
import json
import math
import os

import gen_shotgun as s

g = s.g
g.elements.clear()                 # 펌프 샷건의 부품을 비우고 새로 쌓는다
box, sym, octa, ring = g.box, g.sym, g.octa, g.ring
rod, bar, capped, bevel, both = s.rod, s.bar, s.capped, s.bevel, s.both
g.HC = 0.0
g.MATS.update({
    "steel":       ((52, 55, 60, 255), 11),      # 총몸: 짙은 회색 쇠
    "steel_dark":  ((32, 34, 38, 255), 8),       # 총열, 제퇴기, 탄창
    "steel_light": ((98, 101, 108, 255), 8),     # 닳은 쇠: 노리쇠뭉치, 핀
    "steel_mid":   ((43, 45, 50, 255), 10),      # 아랫총몸: 조금 더 짙다
    "polymer":     ((24, 25, 28, 255), 6),       # 손잡이, 볼받침
    "rubber":      ((16, 16, 18, 255), 5),       # 어깨받이
})
GROUPS = []


def group(name):
    GROUPS.append((name, len(g.elements)))


MUZZLE_L = -1.95                   # 총구 끝 (제퇴기의 앞끝). 모델 좌표의 한계(-16) 때문에 이보다 앞으로는 못 간다
RECV_F, RECV_R = 12.6, 33.2        # 윗총몸 (앞쪽은 총열을 감싼 덮개)
RECV_TOP = 1.5
RECV_W = 1.7
LOW_F = 19.4                       # 아랫총몸의 앞끝
RAIL_TOP = 1.72
SIGHT_H = 2.62                     # 조준선의 높이
BOLT_TRAVEL = 5.0
MAG_L = 21.9                       # 탄창의 가운데 (재장전 모션의 기준, AKM 과 같다)
MAG_D, MAG_W = 3.9, 1.34

# ================================================================ 제퇴기: 화살촉 모양. 가운데 몸통에서 양옆으로 뒤로 젖혀진 날개가 두 쌍 나 있고
# 그 사이가 뚫려 있다. 붙박이다 (총구 파츠를 달 수 없다)
group("barrett_brake")
sym("brake_core", "steel_dark", MUZZLE_L, 1.0, -0.5, 0.5, 0.8)
sym("brake_nose", "steel", MUZZLE_L - 0.03, MUZZLE_L + 0.14, -0.4, 0.4, 0.62)
ring("brake_bore", "dark", MUZZLE_L - 0.04, MUZZLE_L + 0.3, 0.27, 0.27)
for _i, _l in enumerate((MUZZLE_L + 0.12, MUZZLE_L + 1.5)):
    box(f"brake_wing_{_i}_r", "steel_dark", _l, _l + 0.62, -0.56, 0.56, 0.22, 1.6, rot=("y", -30, (0.36, 0, _l + 0.31)))
    box(f"brake_wing_{_i}_l", "steel_dark", _l, _l + 0.62, -0.56, 0.56, -1.6, -0.22, rot=("y", 30, (-0.36, 0, _l + 0.31)))
    both(f"brake_port_{_i}", "dark", _l + 0.72, _l + 1.28, -0.36, 0.36, 0.38, 0.42)
    sym(f"brake_port_top_{_i}", "dark", _l + 0.78, _l + 1.22, 0.48, 0.52, 0.3)
ring("brake_nut", "steel", 0.85, 1.45, 0.64, 0.2)

# ================================================================ 몸통
group("barrett")
# ---- 총열: 굵고, 길이 방향으로 홈이 파여 있다. 총몸 가까이에서 한 단 굵어진다
ring("barrel", "steel_dark", 0.6, RECV_F + 0.3, 0.52, 0.52)
for _i in range(8):
    box(f"flute_{_i}", "dark", 2.4, 10.2, 0.49, 0.53, -0.075, 0.075, rot=("z", 22.5 + _i * 45, (0, 0, 6.3)))
ring("barrel_step", "steel_dark", 10.6, RECV_F + 0.2, 0.64, 0.64)
ring("barrel_ring", "steel", 10.5, 10.8, 0.7, 0.2)
# ---- 양각대: 총몸 앞끝 밑의 멍에에 달려 있고, 다리 둘을 앞으로 접어 총열 밑에 붙여 두었다. 다리는 두 마디, 끝에 쇠 발
capped("bipod_yoke", "steel", RECV_F + 0.15, RECV_F + 1.75, -1.85, -0.88, 1.7, 0.22, bottom=True)
octa("bipod_pin", "steel_light|flat", "x", (0, -1.42, RECV_F + 0.95), 0.27, -0.9, 0.9)
for _side, _tag in ((0.62, "r"), (-0.62, "l")):
    rod(f"bipod_leg_{_tag}", "steel", 7.6, RECV_F + 0.9, _side, -1.46, 0.2, n=8)
    rod(f"bipod_leg_low_{_tag}", "steel_dark", 4.3, 7.7, _side, -1.46, 0.15, n=8)
    rod(f"bipod_lock_{_tag}", "steel_light", 7.5, 7.95, _side, -1.46, 0.25, n=8)
    box(f"bipod_foot_{_tag}", "steel_dark", 3.7, 4.4, -1.72, -1.2, _side - 0.26, _side + 0.26)
    box(f"bipod_spike_{_tag}", "steel_light", 3.45, 3.75, -1.56, -1.36, _side - 0.1, _side + 0.1)
sym("bipod_brace", "steel", 9.6, 10.0, -1.6, -1.32, 1.44)
# ---- 윗총몸: 길고 높은 상자 (찍어 만든 철판). 앞쪽은 총열을 감싼 덮개이고 옆에 길쭉한 바람구멍이 두 줄로 나 있다.
# 옆면에는 길이 방향의 보강 골이 도드라져 있고, 판을 이은 자리마다 세로 이음매가 있다
capped("upper", "steel", RECV_F, RECV_R, -0.9, RECV_TOP, RECV_W, 0.32)
sym("upper_nose", "steel_dark", RECV_F - 0.3, RECV_F + 0.06, -0.78, 1.16, RECV_W - 0.36)
ring("upper_bushing", "steel_light", RECV_F - 0.42, RECV_F - 0.26, 0.74, 0.12)
_X = RECV_W / 2
for _i in range(4):
    _l = RECV_F + 0.9 + _i * 1.55
    both(f"vent_{_i}", "dark", _l, _l + 1.05, 0.1, 0.62, _X - 0.005, _X + 0.018)
    both(f"vent_low_{_i}", "dark", _l + 0.4, _l + 1.45, -0.62, -0.2, _X - 0.005, _X + 0.018)
both("rib_top", "steel", RECV_F + 0.4, RECV_R - 0.3, 0.98, 1.1, _X - 0.005, _X + 0.04)
both("rib_low", "steel", LOW_F + 5.6, RECV_R - 0.3, -0.34, -0.22, _X - 0.005, _X + 0.04)
both("wear_top", "steel_light", RECV_F + 0.3, RECV_R - 0.25, RECV_TOP - 0.36, RECV_TOP - 0.33, _X - 0.005, _X + 0.012)
for _i, _l in enumerate((LOW_F - 0.1, 26.3, 30.2)):                # 판을 이은 세로 이음매
    both(f"seam_{_i}", "steel_dark", _l, _l + 0.07, -0.86, 0.96, _X - 0.005, _X + 0.014)
both("upper_seam", "steel_dark", LOW_F, RECV_R - 0.2, -0.94, -0.86, _X - 0.005, _X + 0.016)
for _i, _l in enumerate((19.9, 24.6, 28.4, 32.6)):                 # 윗총몸과 아랫총몸을 잇는 핀
    octa(f"pin_{_i}", "steel_light|flat", "x", (0, -0.6, _l), 0.22, -_X - 0.03, _X + 0.03)
    octa(f"pin_core_{_i}", "steel_dark|flat", "x", (0, -0.6, _l), 0.1, -_X - 0.04, _X + 0.04)
for _i in range(7):                                                # 윗모서리를 따라 박힌 작은 못
    octa(f"rivet_{_i}", "steel_light|flat", "x", (0, 0.72, 20.4 + _i * 2.0), 0.09, -_X - 0.02, _X + 0.02) if not 20.2 < 20.4 + _i * 2.0 < 24.8 else \
        octa(f"rivet_{_i}", "steel_light|flat", "x", (0, 0.72, 20.4 + _i * 2.0), 0.09, -_X - 0.02, -_X + 0.02)
# 오른쪽: 탄피가 나오는 구멍(테두리를 두른다)과 그 뒤의 튐막이
box("port", "dark", 20.4, 24.6, 0.0, 0.92, _X - 0.005, _X + 0.018)
box("port_lip_low", "steel_dark", 20.3, 24.7, -0.1, 0.0, _X - 0.005, _X + 0.05)
box("port_lip_front", "steel_dark", 20.28, 20.4, -0.1, 0.92, _X - 0.005, _X + 0.05)
box("deflector", "steel", 24.62, 25.5, -0.05, 0.92, _X - 0.01, _X + 0.3)
box("deflector_face", "steel_dark", 24.6, 24.75, -0.05, 0.92, _X + 0.05, _X + 0.34)
# ---- 레일: 윗총몸 위를 거의 끝까지 덮는다
sym("rail_base", "steel_dark", RECV_F + 0.5, RECV_R - 0.6, RECV_TOP - 0.02, RECV_TOP + 0.1, 1.0)
for _i in range(30):
    _l = RECV_F + 0.6 + _i * 0.66
    sym(f"rail_{_i}", "steel", _l, _l + 0.38, RECV_TOP + 0.1, RAIL_TOP, 1.16)
# ---- 아랫총몸: 탄창 자리, 방아쇠 뭉치, 손잡이
capped("lower", "steel_mid", LOW_F, RECV_R, -2.4, -0.88, 1.5, 0.22, bottom=True)
sym("lower_nose", "steel_mid", LOW_F - 0.5, LOW_F + 0.1, -1.6, -0.88, 1.3, rot=("x", 0, (0, 0, 0)))
capped("magwell", "steel_mid", MAG_L - MAG_D / 2 - 0.32, MAG_L + MAG_D / 2 + 0.32, -3.05, -2.3, 1.62, 0.16, bottom=True)
sym("mag_catch", "steel_light", MAG_L + MAG_D / 2 + 0.32, MAG_L + MAG_D / 2 + 0.78, -3.4, -2.4, 0.5)
both("lower_panel", "steel_dark", 24.6, 32.4, -2.0, -1.2, 0.745, 0.765)
octa("trigger_pin", "steel_light|flat", "x", (0, -1.9, 26.9), 0.14, -0.79, 0.79)
octa("hammer_pin", "steel_light|flat", "x", (0, -1.5, 25.6), 0.14, -0.79, 0.79)
GUARD = [(25.1, -2.4), (25.05, -3.2), (25.4, -3.7), (26.0, -3.9), (27.9, -3.9), (28.5, -3.6), (28.8, -2.4)]
for _i, (_a, _b) in enumerate(zip(GUARD, GUARD[1:])):
    bar(f"guard_{_i}", "steel_dark|flat", _a, _b, 0.2, -0.28, 0.28)
for _i, (_l, _h) in enumerate(GUARD[1:-1]):
    octa(f"guard_knee_{_i}", "steel_dark|flat", "x", (0, _h, _l), 0.22, -0.28, 0.28)
s.curved_trigger(26.85, -2.4)
octa("safety", "steel_light|flat", "x", (0, -1.6, 28.6), 0.3, -0.8, 0.8)
box("safety_lever", "steel_light", 27.8, 28.7, -1.72, -1.5, -0.88, -0.78)
_grip = ("x", -15, (0, -2.4, 29.6))
sym("grip", "polymer", 28.7, 30.6, -7.3, -2.3, 1.2, rot=_grip)
sym("grip_round", "polymer", 28.95, 30.35, -7.2, -2.4, 1.44, rot=_grip)
sym("grip_back", "polymer", 30.5, 30.85, -6.9, -3.0, 0.9, rot=_grip)
sym("grip_cap", "steel_dark", 28.65, 30.9, -7.44, -7.28, 1.3, rot=_grip)
for _i in range(6):
    both(f"grip_groove_{_i}", "steel_dark", 29.0, 30.3, -6.8 + _i * 0.7, -6.66 + _i * 0.7, 0.715, 0.738, rot=_grip)
# ---- 개머리: 윗총몸이 그대로 뒤로 이어지고, 그 밑은 속이 뚫린 뼈대다 (밑대와 세로 살 셋). 밑대의 뒤쪽이 뒷손으로 쥐는 자리.
# 위에 볼받침, 뒤에 두꺼운 고무 어깨받이
capped("stock", "steel", RECV_R - 0.05, 42.4, -1.15, 1.3, 1.5, 0.3)
sym("stock_step", "steel_dark", RECV_R - 0.15, RECV_R + 0.22, -2.46, 1.52, RECV_W + 0.06)
both("stock_rib", "steel", RECV_R + 0.5, 42.0, 0.3, 0.42, 0.745, 0.785)
both("stock_wear", "steel_light", RECV_R + 0.3, 42.2, 0.95, 0.98, 0.745, 0.76)
_low = lambda l: -2.05 - (l - RECV_R) * 0.15                       # 밑대의 가운데 높이
bar("stock_low", "steel", (RECV_R, _low(RECV_R)), (42.3, _low(42.3)), 0.62, -0.5, 0.5)
for _i, _l in enumerate((35.4, 38.0, 40.6)):
    sym(f"stock_web_{_i}", "steel_dark", _l, _l + 0.45, _low(_l) + 0.1, -1.1, 0.7)
sym("stock_rear", "steel", 41.7, 42.4, _low(42.3) - 0.3, -1.1, 1.3)
bar("rear_grip_pad", "polymer", (36.6, _low(36.6) - 0.36), (40.4, _low(40.4) - 0.36), 0.36, -0.62, 0.62)
for _i in range(5):
    bar(f"rear_grip_groove_{_i}", "steel_dark", (37.0 + _i * 0.7, _low(37.0 + _i * 0.7) - 0.57), (37.25 + _i * 0.7, _low(37.25 + _i * 0.7) - 0.57), 0.06, -0.64, 0.64)
capped("cheek", "polymer", 34.6, 40.6, 1.28, 1.74, 1.34, 0.22)
both("cheek_strap", "steel_dark", 35.6, 36.0, 0.5, 1.5, 0.745, 0.79)
both("cheek_strap_rear", "steel_dark", 39.2, 39.6, 0.5, 1.5, 0.745, 0.79)
sym("butt_plate", "steel_dark", 42.35, 42.72, _low(42.3) - 0.5, 1.5, 1.6)
capped("butt_pad", "rubber", 42.7, 43.7, _low(42.3) - 0.6, 1.6, 1.68, 0.28)
for _i in range(7):
    sym(f"butt_groove_{_i}", "polymer", 43.69, 43.72, _low(42.3) - 0.2 + _i * 0.66, _low(42.3) - 0.02 + _i * 0.66, 1.0)
box("sling_rear", "steel_light", 40.2, 41.2, -0.6, 0.1, -0.98, -0.74)
box("sling_front", "steel_light", RECV_F + 0.6, RECV_F + 1.5, -0.6, 0.0, -_X - 0.2, -_X + 0.01)

# ================================================================ 노리쇠뭉치: 구멍 안의 뭉치와 오른쪽으로 튀어나온 장전손잡이
group("barrett_bolt")
box("carrier", "steel_light", 19.8, 24.9, 0.08, 0.9, 0.55, RECV_W / 2 - 0.02)
box("carrier_cut", "steel_dark", 22.6, 24.0, 0.2, 0.5, RECV_W / 2 - 0.02, RECV_W / 2 + 0.002)
box("handle_stem", "steel_light", 20.9, 21.6, 0.3, 0.7, RECV_W / 2 - 0.02, 1.35)
octa("handle", "steel_dark|flat", "x", (0, 0.5, 21.25), 0.6, 1.35, 2.0)

# ================================================================ 탄창: 크고 깊은 상자. 앞으로 조금 기울어 있다
MAG_H = -4.4                       # 첫 마디가 끝나는 높이
SEG = 1.5                          # 한 마디의 길이
_f, _b = MAG_L - MAG_D / 2, MAG_L + MAG_D / 2


def magazine(tag, bends):
    """탄창 하나: 곧은 첫 마디 밑으로 bends 의 각도만큼 차례로 더 굽은 마디들이 이어진다."""
    sym(f"{tag}mag_top", "steel_dark", _f + 0.15, _b - 0.15, -2.6, -1.2, MAG_W - 0.1)       # 총몸 속에 들어가는 부분
    sym(f"{tag}mag_0", "steel_dark", _f, _b, MAG_H - 0.2, -1.85, MAG_W)
    sym(f"{tag}mag_0_spine", "steel", _f - 0.06, _f + 0.2, MAG_H, -1.95, 0.5)
    sym(f"{tag}mag_0_back", "steel", _b - 0.2, _b + 0.06, MAG_H, -1.95, 0.5)
    for i, l in enumerate((-1.25, -0.15, 0.95)):
        sym(f"{tag}mag_0_rib_{i}", "steel", MAG_L + l, MAG_L + l + 0.26, MAG_H + 0.1, -2.1, MAG_W + 0.1)
    sym(f"{tag}mag_0_band", "steel", _f + 0.25, _b - 0.25, -3.2, -3.06, MAG_W + 0.08)
    joint = (0, MAG_H, MAG_L)
    for k, angle in enumerate(bends):
        rot = ("x", angle, joint)
        jh, jl = joint[1], joint[2]
        sym(f"{tag}mag_{k + 1}", "steel_dark", jl - MAG_D / 2, jl + MAG_D / 2, jh - SEG - 0.05, jh + 0.35, MAG_W, rot=rot)
        sym(f"{tag}mag_{k + 1}_spine", "steel", jl - MAG_D / 2 - 0.06, jl - MAG_D / 2 + 0.2, jh - SEG, jh + 0.3, 0.5, rot=rot)
        sym(f"{tag}mag_{k + 1}_back", "steel", jl + MAG_D / 2 - 0.2, jl + MAG_D / 2 + 0.06, jh - SEG, jh + 0.3, 0.5, rot=rot)
        for i, l in enumerate((-1.25, -0.15, 0.95)):
            sym(f"{tag}mag_rib_{k}_{i}", "steel", jl + l, jl + l + 0.26, jh - SEG + 0.1, jh + 0.1, MAG_W + 0.1, rot=rot)
        sym(f"{tag}mag_band_{k}", "steel", jl - MAG_D / 2 + 0.25, jl + MAG_D / 2 - 0.25, jh - 0.08, jh + 0.06, MAG_W + 0.08, rot=rot)
        if k == len(bends) - 1:                                                    # 바닥판
            sym(f"{tag}mag_floor", "steel", jl - MAG_D / 2 - 0.14, jl + MAG_D / 2 + 0.14, jh - SEG - 0.3, jh - SEG + 0.02, MAG_W + 0.16, rot=rot)
        joint = (0, jh - SEG * math.cos(math.radians(angle)), jl - SEG * math.sin(math.radians(angle)))



group("barrett_magazine")
magazine("", (5,))

# ================================================================ 기계식 조준기: 레일 위에 세워 쓰는 앞뒤 한 쌍
group("barrett_iron_sights")
# ---- 가늠쇠: 레일을 무는 받침(옆에 조임 나사), 그 위에 경첩으로 세운 몸통, 가운데의 가는 기둥과 그것을 지키는 두 귀.
# 귀는 위로 갈수록 바깥으로 벌어지고 끝이 안으로 살짝 굽는다 (뒤에서 보면 기둥을 감싼 U 자)
_FS = 14.5                                                         # 가늠쇠의 가운데 (길이)
_B = RAIL_TOP                                                       # 받침이 앉는 레일의 윗면
capped("front_base", "steel_dark", _FS - 0.75, _FS + 0.75, _B - 0.02, _B + 0.26, 1.36, 0.1)
both("front_clamp", "steel", _FS - 0.7, _FS + 0.7, _B - 0.26, _B + 0.06, 0.58, 0.72)
octa("front_screw", "steel_light|flat", "x", (0, _B - 0.08, _FS + 0.3), 0.16, 0.7, 0.86)
octa("front_screw_slot", "dark", "x", (0, _B - 0.08, _FS + 0.3), 0.06, 0.85, 0.875)
octa("front_hinge", "steel_light|flat", "x", (0, _B + 0.36, _FS), 0.17, -0.5, 0.5)
sym("front_body", "steel", _FS - 0.24, _FS + 0.24, _B + 0.24, _B + 0.62, 0.7)
bar("front_brace", "steel_dark", (_FS + 0.2, _B + 0.56), (_FS + 0.7, _B + 0.26), 0.16, -0.22, 0.22)
for _side, _tag in ((1, "r"), (-1, "l")):
    _x0, _x1 = (0.25, 0.36) if _side > 0 else (-0.36, -0.25)
    _piv = (_side * 0.3, _B + 0.58, _FS)
    box(f"front_ear_{_tag}", "steel", _FS - 0.26, _FS + 0.26, _B + 0.56, SIGHT_H + 0.02, _x0, _x1, rot=("z", -_side * 12, _piv))
    # 귀의 끝: 안으로 굽은 짧은 마디
    _tip = (_side * (0.3 + (SIGHT_H - _B - 0.56) * 0.208), SIGHT_H, _FS)
    box(f"front_ear_tip_{_tag}", "steel", _FS - 0.22, _FS + 0.22, SIGHT_H - 0.04, SIGHT_H + 0.22, _tip[0] - 0.055, _tip[0] + 0.055,
        rot=("z", _side * 22, (_tip[0], SIGHT_H - 0.02, _FS)))
sym("front_post_base", "steel_dark", _FS - 0.13, _FS + 0.13, _B + 0.6, _B + 0.76, 0.26)
sym("front_post", "steel_light", _FS - 0.06, _FS + 0.06, _B + 0.74, SIGHT_H, 0.09)
sym("front_post_tip", "white", _FS + 0.055, _FS + 0.075, SIGHT_H - 0.12, SIGHT_H - 0.01, 0.07)
sym("rear_base", "steel_dark", 30.6, 31.5, RAIL_TOP - 0.02, RAIL_TOP + 0.2, 1.2)
NOTCH_L0, NOTCH_L1 = 30.95, 31.15
both("rear_leaf", "steel_dark", NOTCH_L0, NOTCH_L1, RAIL_TOP + 0.18, SIGHT_H + 0.22, 0.09, 0.42)
sym("rear_leaf_top", "steel_dark", NOTCH_L0, NOTCH_L1, SIGHT_H + 0.1, SIGHT_H + 0.22, 0.2)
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
    tex.save(os.path.join(RES, "textures", "item", "barrett.png"))
    bounds = GROUPS + [(None, len(every))]
    for (name, start), (_, end) in zip(bounds, bounds[1:]):
        g.elements[:] = every[start:end]
        dump(g.model(pos, [0, 0, 0], copy.deepcopy(display), "barrett"), "models", "item", name + ".json", indent=None)
        print(name, end - start, "elements")
    g.elements[:] = every
    for name, _ in GROUPS:                         # 게임은 -16..32 를 벗어난 요소가 있으면 모델을 통째로 읽지 못한다
        with open(os.path.join(RES, "models", "item", name + ".json"), encoding="utf-8") as f:
            for e in json.load(f)["elements"]:
                assert all(-16 <= v <= 32 for v in e["from"] + e["to"]), (name, e["name"], e["from"], e["to"])
    import check_coplanar
    check_coplanar.fix([name for name, _ in GROUPS])

    # ---- 아이템 모델: 1인칭은 레이어 순서가 gun/barrett.json 의 anim.layers 와 같아야 한다 (GunAnim 이 번호로 찾는다)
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
        return [model(prefix[:-1]), model(prefix + "bolt"), model(prefix + "magazine")]

    first_person = parts("barrett_") + [model("hk416_casing")] * 4 + [model("hk416_muzzle_flash")] + irons("barrett_")
    normal = {"type": "minecraft:select", "property": "minecraft:display_context",
              "cases": [{"when": ["firstperson_righthand", "firstperson_lefthand"],
                         "model": {"type": "minecraft:composite", "models": first_person}}],
              "fallback": {"type": "minecraft:composite", "models": parts("barrett_") + irons("barrett_")}}
    showcase = {"type": "minecraft:composite", "models": parts("barrett_side_") + irons("barrett_side_")}
    dump({"model": {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:showcase",
                    "on_true": showcase, "on_false": normal}}, "items", "barrett.json")

    # ---- 기준점 데이터: HK416 의 것을 바탕으로 (배치와 손의 자리가 같다) 다른 것만 바꾼다
    P = g.P
    refs["aim"] = {"sight_point": P(0, SIGHT_H, SIGHT_L), "eye_distance": 0.42, "fov_scale": 0.8}
    refs["muzzle"] = P(0, 0, MUZZLE_L)
    refs["ejection_port"] = {"position": P(RECV_W / 2 + 0.02, 0.5, 22.5), "direction": [1.0, 0.35, 0.25]}
    refs.pop("selector", None)                     # 조정간이 없다 (한 발씩만 쏜다)
    refs["anim"] = {"layers": ["body", "bolt", "magazine", "casing", "casing", "casing", "casing", "muzzle_flash"],
                    "bolt_travel": BOLT_TRAVEL, "muzzle": P(0, 0, MUZZLE_L),
                    "casing_center": refs["anim"]["casing_center"],
                    "eject_position": P(RECV_W / 2 - 0.05, 0.5, 22.5)}
    refs.pop("parts", None)
    # 재장전: AKM 과 같다. 탄창을 걸어 돌려 끼우고, 빈 총이었으면 장전손잡이를 당긴다 (ReloadAnim)
    refs["reload"] = "rack_press"          # 탄창은 SCAR 처럼 곧게 갈고, 빈 총이면 장전손잡이를 당긴다
    # 가장 센 한 발: 뒤로 밀리는 거리는 가장 크게 (FireControl 이 2.1 에서 묶는다), 무겁게 천천히 들렸다 내려온다
    refs["kick"] = 2.1
    refs["muzzle_flip"] = 1.0
    refs["flip_slow"] = 130.0
    # 총구 파츠 자리는 없다 (제퇴기가 붙박이다)
    refs["mounts"] = {"sight": P(0, RAIL_TOP, 24.0)}
    refs.pop("mount_rotations", None)
    refs["_comment"] = "좌표는 모델 단위(1/16 블록). blockbench/gen_barrett.py 가 만든다. 배치와 손의 자리는 HK416 과 같다."
    dump(refs, "gun", "barrett.json")
    print("texture", g.TEX, "sight", refs["aim"]["sight_point"], "mounts", refs["mounts"])
