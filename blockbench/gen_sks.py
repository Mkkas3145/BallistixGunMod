"""SKS 모델 생성기. 7.62mm 반자동 소총 (DMR): 올리브색 긴 몸통에 총몸이 얹혀 있고, 총열 밑에 접힌 대검, 몸통 밑에 앞으로 굽은 20발 탄창.

실행:  python gen_sks.py   (그다음 python gui_fit.py 로 인벤토리 아이콘 배치를 다시 계산한다)
결과:  models/item/sks.json              몸통 (총열, 가스관, 몸통과 개머리판, 총몸, 덮개)
       models/item/sks_bolt.json         노리쇠뭉치와 장전손잡이 (쏠 때 뒤로 움직여 덮개 속으로 들어간다)
       models/item/sks_magazine.json     탄창 (재장전 때 움직인다)
       models/item/sks_iron_sights.json  기계식 조준기 (조준기 파츠를 달면 숨긴다)
       models/item/sks_rail.json         총몸 위를 건너지른 레일 (조준기 파츠를 달았을 때만 보인다)
       textures/item/sks.png, items/sks.json, gun/sks.json

좌표계와 도구는 gen_shotgun.py 의 것을 그대로 쓴다 (불러와서 부품만 비우고 새로 쌓는다). 권총손잡이의 자리는 HK416 과 같다.
탄창과 장전손잡이의 자리는 AKM 과 맞춰 두었다 (탄창이 도는 축 L 21.9, 손잡이 L 21.25): 재장전 모션을 AKM 과 같이 쓴다 ("rack").
파츠는 조준기, 총구, 손잡이, 탄창, 개머리판을 달 수 있다. 개머리판 파츠를 달면 기본 개머리판(sks_stock)이 숨겨지고 굵은 완충관이 보인다.
"""
import copy
import json
import math
import os

import gen_shotgun as s

g = s.g
g.elements.clear()                 # 펌프 샷건의 부품을 비우고 새로 쌓는다
box, sym, octa, ring = g.box, g.sym, g.octa, g.ring
rod, bar, capped, profile, both, arc = s.rod, s.bar, s.capped, s.profile, s.both, s.arc
g.HC = 0.0
g.MATS.update({
    "stock":       ((80, 78, 63, 255), 9),       # 몸통과 개머리판: 올리브색 (이름이 wood 로 시작하지 않아 나뭇결이 그려지지 않는다)
    "stock_dark":  ((57, 56, 45, 255), 6),
    "grip_black":  ((31, 32, 35, 255), 7),       # 권총손잡이와 개머리판: 검은 플라스틱
    "grip_dark":   ((20, 21, 23, 255), 5),
    "steel":       ((34, 35, 40, 255), 10),      # 총열, 총몸: 검은 쇠
    "steel_dark":  ((23, 24, 28, 255), 7),       # 덮개, 탄창
    "steel_light": ((72, 74, 80, 255), 8),       # 닳은 쇠: 노리쇠뭉치, 대검
})
GROUPS = []


def group(name):
    GROUPS.append((name, len(g.elements)))


SIGHT_H = 2.1                      # 조준선의 높이 (가늠쇠 끝 = 가늠자 홈)
STOCK_F = 8.8                      # 몸통의 앞끝
STOCK_LOW, STOCK_TOP = -2.0, 0.0   # 몸통의 밑면, 윗면 (총열이 반쯤 묻힌다)
STOCK_W = 1.9
RECV_F, RECV_R = 19.5, 29.0        # 총몸
RECV_TOP = 0.75
COVER_F = 24.5                     # 덮개의 앞끝 (그 앞은 노리쇠뭉치가 드러나 있다)
ACTION_R = 27.6                    # 몸통이 손목으로 넘어가는 곳 (펌프 샷건과 같다)
BOLT_TRAVEL = 4.6
MAG_L = 21.9                       # 탄창의 가운데 (재장전 모션의 기준, AKM 과 같다)
MAG_D, MAG_W = 3.4, 1.2

# ================================================================ 몸통
group("sks")
# ---- 총열: 앞은 가늘고, 몸통 속으로 들어가며 굵어진다
ring("muzzle", "steel", 0.0, 0.5, 0.42, 0.17)
ring("bore", "dark", 0.1, 0.3, 0.26, 0.26)
ring("barrel", "steel", 0.45, 10.6, 0.4, 0.4)
ring("barrel_rear", "steel", 10.4, RECV_F + 0.2, 0.5, 0.5)
# ---- 가늠쇠 뭉치: 총열을 감싼 띠와 그 위의 탑 (테와 기둥은 기계식 조준기 묶음에 있다). 밑에는 대검이 달린 턱
ring("fsb_band", "steel", 2.3, 3.4, 0.62, 0.24)
sym("fsb_tower", "steel", 2.45, 3.25, 0.5, 1.56, 0.7)
sym("fsb_tower_front", "steel_dark", 2.35, 2.47, 0.6, 1.3, 0.5)
octa("fsb_pin", "steel_light|flat", "x", (0, 0.0, 2.85), 0.2, -0.68, 0.68)
sym("bayonet_lug", "steel", 2.5, 3.3, -1.12, -0.55, 0.5)
octa("bayonet_pivot", "steel_light|flat", "x", (0, -0.86, 2.9), 0.34, -0.36, 0.36)
# 접힌 대검: 턱에서 뒤로 누워 몸통 밑의 홈으로 들어간다 (날은 얇고, 뿌리 쪽에 총열을 무는 고리가 있다)
sym("bayonet_neck", "steel", 3.2, 4.3, -1.06, -0.62, 0.34)
sym("bayonet_blade", "steel_light", 4.2, STOCK_F + 2.0, -0.98, -0.72, 0.16)
sym("bayonet_spine", "steel", 4.2, STOCK_F + 2.0, -0.74, -0.64, 0.24)
# ---- 가스 블록과 가스관 (가스관은 위 총열덮개 속에 있다)
capped("gas_block", "steel", 10.2, 11.1, -0.6, 1.5, 1.0, 0.22)
sym("gas_block_ramp", "steel", 9.5, 10.6, 0.5, 1.2, 0.96, rot=("x", -45, (0, 1.2, 10.6)))
octa("gas_block_pin", "steel_light|flat", "x", (0, -0.15, 10.65), 0.2, -0.53, 0.53)
g.HC = 1.0
ring("gas_tube", "steel", 11.0, 17.3, 0.4, 0.4)
g.HC = 0.0
sym("hg_cap_front", "steel", 11.05, 11.4, 0.42, 1.74, 1.56)
capped("hg_upper", "stock", 11.35, 17.0, 0.45, 1.7, 1.5, 0.4)
for _i in range(2):                # 위 덮개의 바람구멍
    both(f"hg_vent_{_i}", "dark", 12.2 + _i * 2.3, 13.7 + _i * 2.3, 0.82, 1.06, 0.74, 0.762)
sym("hg_cap_rear", "steel", 16.95, 17.3, 0.42, 1.74, 1.56)
# ---- 몸통: 앞끝에서 손목 앞까지 한 덩어리. 아랫모서리는 둥글게 깎였다
capped("stock_fore", "stock", STOCK_F, ACTION_R, STOCK_LOW, STOCK_TOP, STOCK_W, 0.5, bottom=True)
sym("stock_ferrule", "steel", STOCK_F - 0.3, STOCK_F + 0.04, STOCK_LOW + 0.3, 0.08, STOCK_W - 0.5)
both("stock_line", "stock_dark", STOCK_F + 0.6, 19.2, -0.62, -0.54, 0.945, 0.965)          # 손가락이 걸리는 긴 홈
box("sling_front", "steel_light", STOCK_F + 0.5, STOCK_F + 1.3, -1.3, -0.5, -1.12, -0.94)
box("sling_front_gap", "dark", STOCK_F + 0.68, STOCK_F + 1.12, -1.12, -0.68, -1.13, -1.11)
# ---- 가늠자 뭉치 (가늠자 자체는 기계식 조준기 묶음에 있다)
capped("rsb", "steel", 17.25, RECV_F + 0.05, -0.05, 1.6, 1.3, 0.25)
# ---- 총몸: 몸통 위로 드러난 윗부분. 앞쪽 절반은 위가 트여 있고 그 위를 노리쇠뭉치가 오간다
sym("receiver", "steel", RECV_F, RECV_R, -0.3, RECV_TOP, 1.5)
both("receiver_rail", "steel", RECV_F + 0.1, COVER_F, RECV_TOP - 0.02, RECV_TOP + 0.2, 0.56, 0.75)       # 노리쇠뭉치가 타는 양옆의 턱
sym("action_open", "dark", RECV_F + 0.5, COVER_F - 0.1, RECV_TOP - 0.01, RECV_TOP + 0.012, 1.0)           # 트인 속 (노리쇠가 뒤로 가면 보인다)
sym("feed_lips", "steel_light", 20.6, 23.2, RECV_TOP - 0.005, RECV_TOP + 0.03, 0.36)                     # 속에 보이는 탄의 등
for _i, (_l, _h) in enumerate(((20.3, 0.2), (26.2, 0.25))):
    octa(f"recv_pin_r_{_i}", "steel_light|flat", "x", (0, _h, _l), 0.22, 0.75, 0.78)
    octa(f"recv_pin_l_{_i}", "steel_light|flat", "x", (0, _h, _l), 0.22, -0.78, -0.75)
# 덮개: 총몸 뒤쪽 절반의 둥근 뚜껑 (노리쇠뭉치가 이 속으로 들어온다). 조준선보다 충분히 낮다
capped("cover", "steel_dark", COVER_F, RECV_R, RECV_TOP - 0.05, 1.3, 1.42, 0.36)
sym("cover_lip", "steel", COVER_F - 0.06, COVER_F + 0.2, RECV_TOP, 1.34, 1.3)
box("cover_latch", "steel_light", 28.1, 28.7, 0.2, 0.55, 0.75, 0.95)                     # 덮개를 푸는 레버 (오른쪽 뒤)
octa("cover_latch_pin", "steel_light|flat", "x", (0, 0.38, 28.4), 0.3, 0.74, 0.99)
# ---- 탄창 자리의 쇠 테, 탄창 멈치
sym("magwell", "steel_dark", MAG_L - MAG_D / 2 - 0.25, MAG_L + MAG_D / 2 + 0.2, STOCK_LOW - 0.07, STOCK_LOW + 0.02, 1.5)
sym("mag_catch", "steel_light", MAG_L + MAG_D / 2 + 0.1, MAG_L + MAG_D / 2 + 0.55, -2.75, -1.95, 0.44)
# ---- 방아쇠울과 방아쇠
sym("trigger_plate", "steel_dark", 24.0, 28.5, STOCK_LOW - 0.16, STOCK_LOW + 0.02, 0.9)
GUARD = [(24.3, -2.1), (24.2, -3.0), (24.55, -3.6), (25.2, -3.82), (27.5, -3.82), (28.15, -3.5), (28.4, -2.1)]
for _i, (_a, _b) in enumerate(zip(GUARD, GUARD[1:])):
    bar(f"guard_{_i}", "steel_dark|flat", _a, _b, 0.2, -0.28, 0.28)
for _i, (_l, _h) in enumerate(GUARD[1:-1]):
    octa(f"guard_knee_{_i}", "steel_dark|flat", "x", (0, _h, _l), 0.22, -0.28, 0.28)
s.curved_trigger(26.5, -2.15)
sym("safety", "steel_light", 27.55, 27.75, -3.3, -2.2, 0.22, rot=("x", -18, (0, -2.2, 27.65)))       # 방아쇠울 안 뒤쪽의 안전 레버
# ---- 몸통의 뒤끝과 권총손잡이: 몸통이 방아쇠울 뒤까지 이어지고, 그 밑에 뒤로 기운 검은 손잡이가 달린다
capped("stock_rear", "stock", ACTION_R - 0.02, 30.4, STOCK_LOW, STOCK_TOP, STOCK_W - 0.06, 0.5, bottom=True)
sym("stock_rear_slope", "stock", 28.9, 30.4, -0.3, 0.42, 1.3, rot=("x", 14, (0, 0.42, 28.9)))       # 총몸 뒤에서 완충관으로 내려가는 등
# 손잡이: 가늘고 짧다. 앞등과 뒷등에 좁은 띠를 덧대 단면이 둥글어 보이고, 위쪽 뒤로 손아귀를 받치는 꼬리가 나온다
_grip = ("x", -17, (0, -1.9, 29.6))
sym("grip", "grip_black", 28.8, 30.45, -6.6, -1.8, 1.16, rot=_grip)
sym("grip_back", "grip_black", 30.4, 30.72, -6.2, -2.7, 0.8, rot=_grip)
sym("grip_front", "grip_black", 28.56, 28.85, -6.3, -3.1, 0.76, rot=_grip)
for _i in range(2):                # 앞등의 손가락 골
    sym(f"grip_finger_{_i}", "grip_dark", 28.53, 28.6, -4.3 - _i * 1.0, -4.15 - _i * 1.0, 0.78, rot=_grip)
both("grip_panel", "grip_dark", 29.05, 30.2, -6.0, -3.3, 0.565, 0.6, rot=_grip)           # 옆면의 거친 판
sym("grip_cap", "grip_dark", 28.62, 30.66, -6.84, -6.58, 1.26, rot=_grip)
sym("grip_tail", "grip_black", 30.2, 31.35, -2.5, -1.95, 0.96, rot=("x", 8, (0, -1.95, 30.2)))
# ---- 완충관과 뼈대형 개머리판: 검은 플라스틱. 관을 감싼 윗대, 세로로 선 어깨받이, 그 아래끝에서 앞으로 비스듬히 올라오는 아랫대.
# 셋 사이는 세모꼴로 뚫려 있다
TUBE_H = -0.35
sym("adapter", "steel_dark", 30.3, 30.95, -1.2, 0.3, 1.4)

# ================================================================ 조준기를 올리는 레일: 조준기 파츠를 달았을 때만 보인다
# 가늠자 뭉치에서 덮개까지 총몸 위를 건너지른다 (그 밑으로 노리쇠뭉치가 오가고 탄피가 나온다)
group("sks_rail")
RAIL_TOP = 2.04
RAIL_F, RAIL_R = 18.6, 26.6
sym("rail_base", "steel", RAIL_F, RAIL_R, 1.74, 1.88, 1.04)
sym("rail_foot_front", "steel_dark", RAIL_F - 0.03, 19.5, 1.55, 1.75, 1.36)
sym("rail_foot_rear", "steel_dark", 25.7, RAIL_R + 0.03, 1.25, 1.75, 1.36)
for _i in range(11):
    sym(f"rail_{_i}", "steel_light", RAIL_F + 0.2 + _i * 0.7, RAIL_F + 0.56 + _i * 0.7, 1.88, RAIL_TOP, 1.2)

# ================================================================ 노리쇠뭉치: 총몸 위에 드러난 덩어리와 오른쪽으로 나온 장전손잡이
group("sks_bolt")
capped("carrier", "steel_light", RECV_F + 0.4, 24.2, RECV_TOP + 0.01, 1.16, 1.06, 0.26)
sym("carrier_groove", "steel", 20.3, 20.5, 1.1, 1.17, 0.5)                                # 삽탄자를 꽂는 홈 (앞머리)
sym("carrier_cut", "steel", 22.6, 23.9, 1.155, 1.17, 0.4)
box("handle_stem", "steel_light", 20.9, 21.6, 0.8, 1.1, 0.5, 1.2)
octa("handle", "steel_light|flat", "x", (0, 0.95, 21.25), 0.6, 1.2, 1.78)
octa("handle_tip", "steel|flat", "x", (0, 0.95, 21.25), 0.46, 1.78, 1.86)

# ================================================================ 탄창: 앞으로 굽은 20발 탄창 (세 마디)
group("sks_magazine")
MAG_H = -4.4                       # 첫 마디가 끝나는 높이 (탄창이 도는 축, AKM 과 같다)
SEG = 2.35                         # 한 마디의 길이
_f, _b = MAG_L - MAG_D / 2, MAG_L + MAG_D / 2


def magazine(tag, _bends):
    """굽은 탄창 하나: 곧은 첫 마디 밑으로 _bends 의 각도만큼 차례로 더 굽은 마디들이 이어진다."""
    sym(f"{tag}mag_top", "steel_dark", _f + 0.15, _b - 0.15, -2.3, -1.0, MAG_W - 0.1)              # 몸통 속에 들어가는 부분
    sym(f"{tag}mag_0", "steel_dark", _f, _b, MAG_H - 0.2, -1.9, MAG_W)
    sym(f"{tag}mag_0_spine", "steel", _f - 0.06, _f + 0.2, MAG_H, -2.0, 0.5)
    sym(f"{tag}mag_0_back", "steel", _b - 0.2, _b + 0.06, MAG_H, -2.0, 0.5)
    for _i, _l in enumerate((-0.95, 0.2)):
        sym(f"{tag}mag_0_rib_{_i}", "steel", MAG_L + _l, MAG_L + _l + 0.3, MAG_H + 0.1, -2.15, MAG_W + 0.1)
    _joint = (0, MAG_H, MAG_L)
    for _k, _angle in enumerate(_bends):
        _rot = ("x", _angle, _joint)
        _jh, _jl = _joint[1], _joint[2]
        sym(f"{tag}mag_{_k + 1}", "steel_dark", _jl - MAG_D / 2, _jl + MAG_D / 2, _jh - SEG - 0.05, _jh + 0.35, MAG_W, rot=_rot)
        sym(f"{tag}mag_{_k + 1}_spine", "steel", _jl - MAG_D / 2 - 0.06, _jl - MAG_D / 2 + 0.2, _jh - SEG, _jh + 0.3, 0.5, rot=_rot)
        sym(f"{tag}mag_{_k + 1}_back", "steel", _jl + MAG_D / 2 - 0.2, _jl + MAG_D / 2 + 0.06, _jh - SEG, _jh + 0.3, 0.5, rot=_rot)
        for _i, _l in enumerate((-0.95, 0.2)):                                     # 옆면의 세로 보강 골
            sym(f"{tag}mag_rib_{_k}_{_i}", "steel", _jl + _l, _jl + _l + 0.3, _jh - SEG + 0.1, _jh + 0.1, MAG_W + 0.1, rot=_rot)
        sym(f"{tag}mag_band_{_k}", "steel", _jl - MAG_D / 2 + 0.25, _jl + MAG_D / 2 - 0.25, _jh - 0.08, _jh + 0.06, MAG_W + 0.08, rot=_rot)   # 가로 골
        if _k == len(_bends) - 1:                                                  # 바닥판
            sym(f"{tag}mag_floor", "steel", _jl - MAG_D / 2 - 0.14, _jl + MAG_D / 2 + 0.14, _jh - SEG - 0.3, _jh - SEG + 0.02, MAG_W + 0.16, rot=_rot)
        _joint = (0, _jh - SEG * math.cos(math.radians(_angle)), _jl - SEG * math.sin(math.radians(_angle)))


magazine("", (10, 21))
# ================================================================ 대용량 탄창 (30발): 탄창 파츠를 달았을 때 기본 탄창 대신 보인다. 한 마디 더 길다
group("sks_ext_magazine")
magazine("ext_", (9, 19, 29))

# ================================================================ 기계식 조준기
group("sks_iron_sights")
# ---- 가늠쇠: 탑 위의 둥근 테와 그 가운데의 가는 기둥
g.HC = SIGHT_H - 0.04
ring("front_hood", "steel", 2.5, 3.2, 0.52, 0.12)
g.HC = 0.0
sym("front_post_base", "steel_dark", 2.7, 3.0, 1.52, 1.72, 0.3)
sym("front_post", "steel_light", 2.79, 2.91, 1.7, SIGHT_H, 0.1)
# ---- 가늠자: 앞을 축으로 뒤가 조금 들린 긴 판(탄젠트식), 그 위의 조절 쇠, 뒤끝에 세운 홈 판
_leaf = ("x", -3, (0, 1.6, 17.5))
sym("rear_leaf", "steel", 17.5, 19.1, 1.6, 1.76, 0.7, rot=_leaf)
sym("rear_leaf_pivot", "steel_dark", 17.42, 17.8, 1.56, 1.84, 0.9)
for _i in range(5):                # 거리 눈금
    box(f"rear_mark_{_i}", "white", 17.95 + _i * 0.2, 18.0 + _i * 0.2, 1.758, 1.77, -0.3, -0.08, rot=_leaf)
sym("rear_slider", "steel_light", 18.3, 18.65, 1.58, 1.92, 0.84, rot=_leaf)
NOTCH_L0, NOTCH_L1 = 19.0, 19.22
NOTCH_TOP = SIGHT_H + 0.15
both("rear_notch", "steel", NOTCH_L0, NOTCH_L1, 1.66, NOTCH_TOP, 0.1, 0.5)
both("rear_notch_shoulder", "steel", NOTCH_L0, NOTCH_L1, 1.66, NOTCH_TOP - 0.16, 0.5, 0.64)
sym("rear_notch_floor", "steel", NOTCH_L0 + 0.01, NOTCH_L1 - 0.01, 1.67, SIGHT_H - 0.16, 0.22)
sym("rear_notch_foot", "steel_dark", 18.85, 19.3, 1.58, 1.7, 1.0)
SIGHT_L = (NOTCH_L0 + NOTCH_L1) / 2

# ================================================================ 기본 개머리판: 개머리판 파츠를 달면 숨긴다
group("sks_stock")
rod("buffer_tube", "steel_dark", 30.9, 36.0, 0.0, TUBE_H, 0.55, n=12)
rod("tube_nut", "steel", 30.9, 31.4, 0.0, TUBE_H, 0.68, n=12)
capped("butt_top", "grip_black", 34.2, 42.4, -1.05, 0.42, 1.36, 0.3)
sym("butt_top_under", "grip_black", 34.2, 42.4, -1.2, -1.0, 0.9)
both("butt_slot", "dark", 36.4, 39.4, -0.55, -0.28, 0.67, 0.695)
sym("butt_latch_block", "grip_black", 34.5, 36.5, -1.75, -1.1, 0.9)
sym("butt_latch", "grip_dark", 34.9, 36.3, -1.95, -1.7, 0.5, rot=("x", -8, (0, -1.7, 34.9)))      # 길이 조절 레버
sym("butt_rear", "grip_black", 41.9, 43.0, -4.75, 0.42, 1.36)
bar("butt_strut", "grip_black|flat", (36.1, -1.45), (42.2, -4.6), 0.6, -0.5, 0.5)
sym("butt_toe", "grip_black", 41.7, 43.0, -5.0, -4.3, 1.2)
both("butt_sling", "dark", 40.6, 41.5, -0.7, -0.3, 0.67, 0.695)                           # 멜빵 구멍
sym("butt_pad", "rubber", 42.95, 43.45, -5.05, 0.46, 1.42)
for _i in range(8):
    sym(f"butt_rib_{_i}", "dark", 43.44, 43.5, -4.6 + _i * 0.6, -4.42 + _i * 0.6, 1.2)

# ================================================================ 개머리판 파츠를 끼우는 완충관: 개머리판 파츠를 달았을 때만 보인다
# (파츠는 AR 의 굵은 완충관에 끼우는 모양이라, 받침판·조임 너트·관을 몸통 뒤끝에 단다)
group("sks_stock_adapter")
STOCK_REAR = 30.95
STOCK_MOUNT = STOCK_REAR + 0.75
STOCK_AXIS = -0.2
sym("part_plate", "steel_dark", STOCK_REAR - 0.02, STOCK_REAR + 0.16, -1.35, 0.9, 1.6)
g.HC = STOCK_AXIS
ring("part_nut", "steel_dark", STOCK_REAR + 0.14, STOCK_MOUNT, 1.03, 1.03)
ring("part_tube", "steel", STOCK_REAR + 0.1, STOCK_REAR + 5.1, 0.85, 0.85)
g.HC = 0.0

# ================================================================ 손잡이 파츠를 다는 아랫레일: 손잡이 파츠를 달았을 때만 보인다 (몸통 앞쪽 밑면)
group("sks_grip_rail")
GRIP_RAIL_LOW = -2.3
sym("grip_rail_base", "steel_dark", 9.0, 13.6, -2.12, -1.98, 1.1)
for _i in range(8):
    sym(f"grip_rail_{_i}", "steel", 9.12 + _i * 0.56, 9.44 + _i * 0.56, GRIP_RAIL_LOW, -2.12, 1.2)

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
    tex.save(os.path.join(RES, "textures", "item", "sks.png"))
    bounds = GROUPS + [(None, len(every))]
    for (name, start), (_, end) in zip(bounds, bounds[1:]):
        g.elements[:] = every[start:end]
        dump(g.model(pos, [0, 0, 0], copy.deepcopy(display), "sks"), "models", "item", name + ".json", indent=None)
        print(name, end - start, "elements")
    g.elements[:] = every
    import check_coplanar
    check_coplanar.fix([name for name, _ in GROUPS])

    # ---- 아이템 모델: 1인칭은 레이어 순서가 gun/sks.json 의 anim.layers 와 같아야 한다 (GunAnim 이 번호로 찾는다)
    def model(name):
        return {"type": "minecraft:model", "model": "ballistic:item/" + name}

    def sights(name):                              # 조준기 파츠를 달면 기계식 조준기를 숨긴다
        return {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:sight",
                "on_true": {"type": "minecraft:empty"}, "on_false": model(name)}

    def rail(name):                                # 조준기 파츠를 달았을 때만 레일이 보인다
        return {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:sight",
                "on_true": model(name), "on_false": {"type": "minecraft:empty"}}

    def has(component, name, shown=True):          # 그 파츠를 달았을 때만 보이는(shown) / 달면 숨는 모델
        on, off = (model(name), {"type": "minecraft:empty"}) if shown else ({"type": "minecraft:empty"}, model(name))
        return {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:" + component,
                "on_true": on, "on_false": off}

    def extras(prefix):
        return [sights(prefix + "iron_sights"), rail(prefix + "rail"), has("stock", prefix + "stock", False),
                has("stock", prefix + "stock_adapter"), has("grip", prefix + "grip_rail")]

    def magazine_model(prefix):                    # 탄창 파츠를 달면 전용의 긴 탄창으로 바꿔 그린다
        return {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:magazine",
                "on_true": model(prefix + "ext_magazine"), "on_false": model(prefix + "magazine")}

    first_person = [model("sks"), model("sks_bolt"), magazine_model("sks_")] + [model("hk416_casing")] * 4 \
        + [model("hk416_muzzle_flash")] + extras("sks_")
    normal = {"type": "minecraft:select", "property": "minecraft:display_context",
              "cases": [{"when": ["firstperson_righthand", "firstperson_lefthand"],
                         "model": {"type": "minecraft:composite", "models": first_person}}],
              "fallback": {"type": "minecraft:composite",
                           "models": [model("sks"), model("sks_bolt"), magazine_model("sks_")] + extras("sks_")}}
    showcase = {"type": "minecraft:composite",
                "models": [model("sks_side"), model("sks_side_bolt"), magazine_model("sks_side_")] + extras("sks_side_")}
    dump({"model": {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:showcase",
                    "on_true": showcase, "on_false": normal}}, "items", "sks.json")

    # ---- 기준점 데이터: HK416 의 것을 바탕으로 다른 것만 바꾼다
    P = g.P
    refs["aim"] = {"sight_point": P(0, SIGHT_H, SIGHT_L), "eye_distance": 0.5, "fov_scale": 0.8}
    refs["muzzle"] = P(0, 0, 0)
    # 탄피는 트인 윗면에서 오른쪽 위로 튀어나온다
    refs["ejection_port"] = {"position": P(0.6, 1.0, 22.3), "direction": [1.0, 0.6, 0.25]}
    refs.pop("selector", None)                     # 조정간이 없다 (한 발씩만 쏜다)
    refs["anim"] = {"layers": ["body", "bolt", "magazine", "casing", "casing", "casing", "casing", "muzzle_flash"],
                    "bolt_travel": BOLT_TRAVEL, "muzzle": P(0, 0, 0),
                    "casing_center": refs["anim"]["casing_center"],
                    "eject_position": P(0.5, 0.95, 22.3)}
    refs.pop("parts", None)
    # 재장전: AKM 과 같다. 탄창을 걸어 돌려 끼우고, 빈 총이었으면 장전손잡이를 당긴다 (ReloadAnim)
    refs["reload"] = "rack_press"          # 탄창은 SCAR 처럼 곧게 갈고, 빈 총이면 장전손잡이를 당긴다
    # 한 발이 소총탄 가운데 가장 묵직하다: 총이 조금 더 세게 밀리고 화면이 더 크게 차인다
    # 뒤로 밀리는 거리는 kick 2.1 에서 가장 크다 (FireControl 이 거기서 묶는다; 데저트 이글은 1.7). 화면도 그만큼 더 크게 차인다.
    # 총구가 들리는 양은 그대로 둔다: kick 이 들림에도 곱해지므로 그만큼 나눠 둔다
    refs["kick"] = 2.1
    refs["muzzle_flip"] = round(1.5 / 2.1, 2)
    # 손잡이는 아랫레일의 밑면, 개머리판은 완충관의 조임 너트 뒤
    refs["mounts"] = {"sight": P(0, RAIL_TOP, 23.6), "muzzle": P(0, 0, 1.1),
                      "grip": P(0, GRIP_RAIL_LOW, 10.5), "stock": P(0, STOCK_AXIS, STOCK_MOUNT)}
    refs.pop("mount_rotations", None)
    refs["own_magazine"] = True                    # 탄창 파츠를 달아도 파츠의 모델을 붙이지 않는다 (위의 magazine_model 이 그린다)
    # 오른손은 권총손잡이를 쥔다: 자리가 HK416 과 같아서 그대로 쓴다
    refs["_comment"] = "좌표는 모델 단위(1/16 블록). blockbench/gen_sks.py 가 만든다. 배치와 받치는 손의 자리는 HK416 과 같다."
    dump(refs, "gun", "sks.json")
    print("texture", g.TEX, "sight", refs["aim"]["sight_point"], "mounts", refs["mounts"])
