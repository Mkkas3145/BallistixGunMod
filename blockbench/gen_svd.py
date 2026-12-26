"""SVD 드라구노프 모델 생성기. 7.62mm 반자동 저격소총 (DMR): 아주 긴 가는 총열과 긴 소염기, 바람구멍이 줄지은 나무 총열덮개,
속이 뚫린 뼈대형 나무 개머리판, 앞뒤로 깊은 10발 탄창.

실행:  python gen_svd.py   (그다음 python gui_fit.py 로 인벤토리 아이콘 배치를 다시 계산한다)
결과:  models/item/svd.json               몸통 (총열, 소염기, 가스관, 총열덮개, 총몸, 덮개, 손잡이와 개머리판)
       models/item/svd_bolt.json          노리쇠뭉치와 장전손잡이 (쏠 때 뒤로 움직인다)
       models/item/svd_magazine.json      탄창 (재장전 때 움직인다)
       models/item/svd_ext_magazine.json  대용량 탄창 (탄창 파츠를 달았을 때 기본 탄창 대신 보인다)
       models/item/svd_iron_sights.json   기계식 조준기 (조준기 파츠를 달면 숨긴다)
       models/item/svd_rail.json          덮개 위의 레일 (조준기 파츠를 달았을 때만 보인다)
       textures/item/svd.png, items/svd.json, gun/svd.json

좌표계와 도구, 나뭇결은 gen_shotgun.py 의 것을 그대로 쓴다 (불러와서 부품만 비우고 새로 쌓는다).
손의 자리, 탄창의 자리, 장전손잡이의 자리는 AKM 과 맞춰 두었다: 재장전 모션을 AKM 과 같이 쓴다 ("rack").
다른 총보다 총열이 길어서 총구 끝이 L = 0 보다 조금 앞에 있다 (MUZZLE_L; 기준점 데이터의 muzzle 이 그 자리를 알려 준다).
파츠는 조준기, 총구, 탄창을 달 수 있다 (손잡이·개머리판 자리는 없다: 개머리판이 손잡이와 한 덩어리다).
"""
import copy
import json
import math
import os

import gen_shotgun as s

g = s.g
g.elements.clear()                 # 펌프 샷건의 부품을 비우고 새로 쌓는다
box, sym, octa, ring = g.box, g.sym, g.octa, g.ring
rod, bar, capped, bevel, both, arc = s.rod, s.bar, s.capped, s.bevel, s.both, s.arc
g.HC = 0.0
g.MATS.update({
    "wood":        ((160, 88, 40, 255), 12),     # 주황빛 합판: 총열덮개, 손잡이, 개머리판
    "wood_dark":   ((108, 56, 26, 255), 8),
    "steel":       ((40, 42, 48, 255), 11),      # 총열, 총몸: 검은 쇠
    "steel_dark":  ((27, 28, 33, 255), 8),       # 덮개, 탄창
    "steel_light": ((90, 92, 98, 255), 8),       # 닳은 쇠: 노리쇠뭉치
    "leather":     ((58, 40, 28, 255), 7),       # 볼받침의 가죽
})
GROUPS = []


def group(name):
    GROUPS.append((name, len(g.elements)))


WOOD, GRAIN = s.WOOD, s.GRAIN
MUZZLE_L = -1.95                   # 총구 끝 (소염기의 앞끝). 모델 좌표의 한계(-16) 때문에 이보다 앞으로는 못 간다
SIGHT_H = 2.55                     # 조준선의 높이 (가늠쇠 끝 = 가늠자 홈)
HG_F, HG_R = 8.6, 17.2             # 나무 총열덮개
RECV_F, RECV_R = 17.2, 30.6        # 총몸
BOLT_TRAVEL = 5.0
MAG_L = 21.9                       # 탄창의 가운데 (재장전 모션의 기준, AKM 과 같다)
MAG_D, MAG_W = 3.9, 1.26           # 앞뒤로 깊다 (탄이 길다)

# ================================================================ 몸통
group("svd")
# ---- 소염기: 긴 원통에 길쭉한 틈이 줄지어 있고 앞끝이 조금 오므라든다
ring("hider_tip", "steel", MUZZLE_L, MUZZLE_L + 0.5, 0.44, 0.18)
ring("hider", "steel", MUZZLE_L + 0.45, MUZZLE_L + 2.6, 0.52, 0.26)
ring("bore", "dark", MUZZLE_L + 0.1, MUZZLE_L + 0.4, 0.27, 0.27)
for _i, _rot in enumerate((0, 72, 144, 216, 288)):         # 다섯 줄의 틈
    box(f"hider_slot_{_i}", "dark", MUZZLE_L + 0.75, MUZZLE_L + 2.2, 0.49, 0.532, -0.09, 0.09,
        rot=("z", _rot, (0, 0, MUZZLE_L + 1.5)))
FSB = MUZZLE_L + 2.6               # 가늠쇠 뭉치의 앞끝
# ---- 가늠쇠 뭉치와 그 밑의 대검 턱
ring("fsb_band", "steel", FSB, FSB + 1.3, 0.62, 0.24)
sym("fsb_tower", "steel", FSB + 0.2, FSB + 1.1, 0.5, 2.0, 0.7)
sym("fsb_tower_front", "steel_dark", FSB + 0.1, FSB + 0.22, 0.6, 1.7, 0.5)
sym("fsb_lug", "steel_dark", FSB + 0.3, FSB + 1.0, -1.1, -0.58, 0.42)
octa("fsb_pin", "steel_light|flat", "x", (0, 0.0, FSB + 0.65), 0.2, -0.68, 0.68)
# ---- 총열: 가늘고 길다. 총열덮개 속에서 굵어진다
ring("barrel", "steel", FSB + 1.25, HG_F + 0.4, 0.38, 0.38)
ring("barrel_rear", "steel", HG_F + 0.2, RECV_F + 0.2, 0.48, 0.48)
# ---- 가스 블록과 가스관: 총열덮개 앞에 드러나 있다
capped("gas_block", "steel", 5.2, 6.3, -0.6, 1.62, 1.0, 0.22)
sym("gas_block_ramp", "steel", 4.5, 5.6, 0.6, 1.32, 0.96, rot=("x", -45, (0, 1.32, 5.6)))
octa("gas_regulator", "steel_light|flat", "x", (0, 1.05, 5.75), 0.4, -0.55, 0.55)
octa("gas_block_pin", "steel_light|flat", "x", (0, -0.15, 5.75), 0.2, -0.53, 0.53)
g.HC = 1.05
ring("gas_tube", "steel", 6.2, HG_F + 0.3, 0.42, 0.42)
g.HC = 0.0
# ---- 총열덮개: 나무 두 쪽. 앞은 쇠 고리가 물고, 옆면에 길쭉한 바람구멍이 줄지어 있다
sym("hg_cap_front", "steel", HG_F - 0.3, HG_F + 0.12, -1.6, 1.72, 1.66)
capped("hg_lower", "wood", HG_F + 0.1, HG_R - 0.25, -1.9, 0.12, 1.84, 0.5, bottom=True)
capped("hg_upper", "wood", HG_F + 0.1, HG_R - 0.25, 0.1, 1.84, 1.84, 0.5)
both("hg_seam", "wood_dark", HG_F + 0.3, HG_R - 0.4, 0.06, 0.16, 0.915, 0.935)
for _i in range(6):                # 바람구멍: 위 세 쌍, 아래 세 쌍이 엇갈린다
    _l = HG_F + 0.75 + _i * 1.28
    both(f"hg_vent_top_{_i}", "dark", _l, _l + 0.85, 0.5, 0.82, 0.915, 0.94)
    both(f"hg_vent_low_{_i}", "dark", _l, _l + 0.85, -0.72, -0.4, 0.915, 0.94)
sym("hg_cap_rear", "steel", HG_R - 0.3, HG_R + 0.05, -1.94, 1.88, 1.9)
box("sling_front", "steel_light", HG_F - 0.28, HG_F + 0.1, -1.2, -0.3, -1.02, -0.82)
# ---- 가늠자 뭉치 (가늠자 자체는 기계식 조준기 묶음에 있다)
capped("rsb", "steel", RECV_F + 0.05, 19.3, -0.95, 1.86, 1.56, 0.26)
# ---- 총몸: 깎아 만든 쇳덩이. 옆면에 가볍게 파낸 긴 홈이 있다
sym("receiver", "steel", RECV_F + 0.1, RECV_R, -1.76, 1.05, 1.5)
sym("receiver_floor", "steel", RECV_F + 0.1, RECV_R, -1.9, -1.75, 1.5 - 2 * 0.14)
bevel("receiver_edge", "steel", RECV_F + 0.1, RECV_R, -1.9, 1.5, 0.14, bottom=True)
sym("receiver_rail", "steel_dark", 19.34, 30.0, 0.92, 1.08, 1.58)
both("lightening_cut", "steel_dark", 24.9, 29.6, -0.75, -0.05, 0.745, 0.764)
for _i, (_l, _h) in enumerate(((18.0, -0.3), (19.0, -1.35), (30.0, -1.3), (30.0, 0.4))):
    octa(f"recv_pin_r_{_i}", "steel_light|flat", "x", (0, _h, _l), 0.2, 0.75, 0.78)
    octa(f"recv_pin_l_{_i}", "steel_light|flat", "x", (0, _h, _l), 0.2, -0.78, -0.75)
# 덮개: 조준선보다 충분히 낮아야 한다
capped("cover", "steel_dark", 19.3, 30.2, 1.05, 1.78, 1.42, 0.36)
for _i in range(2):                # 덮개를 가로지르는 보강 골
    capped(f"cover_rib_{_i}", "steel", 25.0 + _i * 3.0, 25.18 + _i * 3.0, 1.07, 1.82, 1.5, 0.38)
sym("cover_latch", "steel_light", 30.15, 30.5, 1.1, 1.5, 0.5)
# 오른쪽: 탄피가 나오는 구멍, 안전 레버 (긴 레버가 앞으로 뻗어 있다)
box("port", "dark", 20.5, 24.5, 0.15, 1.0, 0.745, 0.764)
octa("safety_pivot", "steel", "x", (0, -0.55, 28.35), 0.6, 0.75, 0.9)
box("safety", "steel_light", 24.0, 28.6, -0.78, -0.36, 0.752, 0.84)
box("safety_tab", "steel_light", 23.8, 24.4, -0.98, -0.36, 0.84, 1.02)
# ---- 방아쇠울, 방아쇠, 탄창 멈치
sym("guard_bottom", "steel", 25.27, 28.78, -3.8, -3.64, 0.56)
sym("guard_front", "steel", 25.3, 25.48, -3.72, -1.9, 0.52)
sym("guard_rear", "steel", 28.55, 28.75, -3.72, -1.9, 0.52)
sym("mag_catch", "steel_light", 24.4, 25.3, -3.1, -1.9, 0.44)
sym("mag_catch_tab", "steel_light", 24.45, 25.4, -3.45, -3.05, 0.6, rot=("x", 20, (0, -3.05, 25.0)))
s.curved_trigger(26.85, -1.9)
# ---- 손잡이와 개머리판: 한 덩어리의 나무에서 가운데를 크게 뚫어 낸 뼈대형.
# 윗대는 총몸 뒤에서 어깨받이 위끝으로, 아랫대는 손잡이 아래끝에서 어깨받이 아래끝으로 가고, 그 사이가 뚫려 있다
sym("trunnion", "steel", 30.4, 31.3, -1.94, 1.09, 1.56)
SW = 0.6                           # 개머리판 두께의 절반
SR = 0.14                          # 모서리를 죽이는 만큼 (가운데 띠가 이만큼 더 두껍다)


def limb(name, a, b, thick):
    """개머리판의 나무 대 하나: 얇은 판 위에 조금 좁고 더 두꺼운 띠를 겹쳐 모서리가 둥글어 보이게 한다."""
    bar(name, WOOD, a, b, thick, -SW, SW)
    bar(name + "_round", WOOD, a, b, thick - 0.42, -SW - SR, SW + SR)


# 손잡이: 방아쇠울 바로 뒤에서 비스듬히 내려가고, 그 뒤가 바로 엄지 구멍이다 (손잡이가 구멍의 앞 테두리)
_grip = ("x", -17, (0, -1.9, 29.6))
sym("grip", WOOD, 28.75, 30.45, -6.9, -1.8, 2 * SW, rot=_grip)
sym("grip_round", WOOD, 28.98, 30.22, -6.8, -1.9, 2 * (SW + SR), rot=_grip)
sym("grip_swell", WOOD, 28.6, 30.55, -7.35, -5.6, 2 * SW, rot=_grip)                    # 아래로 갈수록 도톰해진다
sym("grip_swell_round", WOOD, 28.85, 30.3, -7.25, -5.7, 2 * (SW + SR), rot=_grip)
sym("grip_cap", "wood_dark", 28.55, 30.6, -7.5, -7.33, 2 * SW + 0.06, rot=_grip)
sym("grip_neck", WOOD, 30.2, 31.6, -1.6, 0.6, 2 * SW)                                   # 손잡이 위끝이 윗대로 이어지는 목
bar("grip_fillet", WOOD, (30.5, -2.3), (32.2, -0.6), 0.9, -SW, SW)                      # 구멍 앞 위 모서리를 둥글린다
# 윗대와 아랫대, 그 사이가 엄지 구멍. 뒤 3분의 1 은 속이 찬 어깨받이
limb("stock_top", (31.1, 0.3), (42.6, -0.5), 1.45)
limb("stock_low", (31.3, -6.75), (42.4, -5.3), 1.2)
sym("stock_butt", WOOD, 39.4, 43.0, -5.85, 0.2, 2 * SW)
sym("stock_butt_round", WOOD, 39.6, 43.0, -5.6, -0.05, 2 * (SW + SR))
bar("stock_butt_slope", WOOD, (38.5, -0.9), (40.0, -5.2), 1.5, -SW, SW)                 # 구멍의 뒤 테두리는 비스듬하다
for _i, (_a, _b) in enumerate((((32.6, 0.3), (41.4, -0.3)), ((40.2, -1.6), (42.6, -1.9)), ((40.6, -3.3), (42.6, -3.5)), ((32.8, -6.5), (41.2, -5.4)))):
    for _side, _x0, _x1 in (("r", SW + SR - 0.006, SW + SR + 0.014), ("l", -SW - SR - 0.014, -SW - SR + 0.006)):
        bar(f"stock_grain_{_i}_{_side}", GRAIN, _a, _b, 0.06, _x0, _x1)
# 볼받침: 윗대 위에 얹어 끈 두 줄로 묶은 가죽 덩이
bar("cheek", "leather", (34.4, 0.72), (38.8, 0.42), 1.0, -SW - 0.2, SW + 0.2)
bar("cheek_top", "leather", (34.6, 1.2), (38.6, 0.9), 0.3, -SW, SW)
for _i, _l in enumerate((35.2, 37.7)):
    bar(f"cheek_strap_{_i}", "steel_dark", (_l, 0.3 - (_l - 34.4) * 0.07), (_l + 0.4, 0.27 - (_l - 34.4) * 0.07), 1.95, -SW - 0.24, SW + 0.24)
sym("butt_plate", "steel", 42.95, 43.35, -6.0, 0.35, 2 * (SW + SR) + 0.08)
for _i in range(9):
    sym(f"butt_rib_{_i}", "steel_dark", 43.34, 43.4, -5.6 + _i * 0.62, -5.4 + _i * 0.62, 2 * SW - 0.1)
box("sling_rear", "steel_light", 40.6, 41.7, -4.9, -4.2, -SW - SR - 0.2, -SW - SR + 0.01)

# ================================================================ 조준기를 올리는 레일: 조준기 파츠를 달았을 때만 보인다 (덮개 위)
group("svd_rail")
RAIL_TOP = 2.06
sym("rail_base", "steel", 20.6, 27.5, 1.78, 1.9, 1.04)
sym("rail_foot_front", "steel_dark", 20.57, 21.3, 1.5, 1.77, 1.5)
sym("rail_foot_rear", "steel_dark", 26.8, 27.53, 1.5, 1.77, 1.5)
box("rail_side_plate", "steel_dark", 20.8, 27.3, -0.6, 1.6, -0.86, -0.74)                # 총몸 왼쪽 면에 물리는 받침판
for _i in range(10):
    sym(f"rail_{_i}", "steel_light", 20.72 + _i * 0.68, 21.08 + _i * 0.68, 1.9, RAIL_TOP, 1.2)

# ================================================================ 노리쇠뭉치: 구멍 안의 뭉치와 오른쪽으로 튀어나온 장전손잡이
group("svd_bolt")
box("carrier", "steel_light", 19.8, 24.9, 0.22, 0.95, 0.5, 0.737)
box("carrier_cut", "steel_dark", 22.6, 24.0, 0.3, 0.6, 0.737, 0.756)
box("handle_stem", "steel_light", 20.9, 21.6, 0.38, 0.78, 0.737, 1.2)
octa("handle", "steel_light|flat", "x", (0, 0.58, 21.25), 0.62, 1.2, 1.8)
octa("handle_tip", "steel|flat", "x", (0, 0.58, 21.25), 0.48, 1.8, 1.88)

# ================================================================ 탄창: 앞뒤로 깊고 거의 곧다. 옆면에 격자 무늬의 보강 골
MAG_H = -4.2                       # 첫 마디가 끝나는 높이
SEG = 1.9                          # 한 마디의 길이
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


group("svd_magazine")
magazine("", (7,))
# ================================================================ 대용량 탄창 (20발): 두 마디 더 길다
group("svd_ext_magazine")
magazine("ext_", (7, 14, 21))

# ================================================================ 기계식 조준기
group("svd_iron_sights")
# ---- 가늠쇠: 탑 위의 둥근 테와 그 가운데의 가는 기둥
g.HC = SIGHT_H - 0.04
ring("front_hood", "steel", FSB + 0.3, FSB + 1.0, 0.56, 0.13)
g.HC = 0.0
sym("front_post_base", "steel_dark", FSB + 0.5, FSB + 0.8, 1.96, 2.2, 0.3)
sym("front_post", "steel_light", FSB + 0.59, FSB + 0.71, 2.18, SIGHT_H, 0.1)
# ---- 가늠자: 앞을 축으로 뒤가 조금 들린 긴 판(탄젠트식), 그 위의 조절 쇠, 뒤끝에 세운 홈 판
_leaf = ("x", -3, (0, 1.86, 17.5))
sym("rear_leaf", "steel", 17.5, 19.1, 1.86, 2.04, 0.72, rot=_leaf)
sym("rear_leaf_pivot", "steel_dark", 17.42, 17.8, 1.82, 2.12, 0.9)
for _i in range(5):                # 거리 눈금
    box(f"rear_mark_{_i}", "white", 17.95 + _i * 0.2, 18.0 + _i * 0.2, 2.038, 2.05, -0.3, -0.08, rot=_leaf)
sym("rear_slider", "steel_light", 18.3, 18.65, 1.84, 2.2, 0.86, rot=_leaf)
NOTCH_L0, NOTCH_L1 = 19.0, 19.22
NOTCH_TOP = SIGHT_H + 0.15
both("rear_notch", "steel", NOTCH_L0, NOTCH_L1, 1.96, NOTCH_TOP, 0.1, 0.52)
both("rear_notch_shoulder", "steel", NOTCH_L0, NOTCH_L1, 1.96, NOTCH_TOP - 0.16, 0.52, 0.68)
sym("rear_notch_floor", "steel", NOTCH_L0 + 0.01, NOTCH_L1 - 0.01, 1.97, SIGHT_H - 0.16, 0.22)
sym("rear_notch_foot", "steel_dark", 18.85, 19.3, 1.86, 2.0, 1.1)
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
    tex.save(os.path.join(RES, "textures", "item", "svd.png"))
    bounds = GROUPS + [(None, len(every))]
    for (name, start), (_, end) in zip(bounds, bounds[1:]):
        g.elements[:] = every[start:end]
        dump(g.model(pos, [0, 0, 0], copy.deepcopy(display), "svd"), "models", "item", name + ".json", indent=None)
        print(name, end - start, "elements")
    g.elements[:] = every
    for name, _ in GROUPS:                         # 게임은 -16..32 를 벗어난 요소가 있으면 모델을 통째로 읽지 못한다
        with open(os.path.join(RES, "models", "item", name + ".json"), encoding="utf-8") as f:
            for e in json.load(f)["elements"]:
                assert all(-16 <= v <= 32 for v in e["from"] + e["to"]), (name, e["name"], e["from"], e["to"])
    import check_coplanar
    check_coplanar.fix([name for name, _ in GROUPS])

    # ---- 아이템 모델: 1인칭은 레이어 순서가 gun/svd.json 의 anim.layers 와 같아야 한다 (GunAnim 이 번호로 찾는다)
    def model(name):
        return {"type": "minecraft:model", "model": "ballistic:item/" + name}

    def has(component, on, off):
        return {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:" + component,
                "on_true": model(on) if on else {"type": "minecraft:empty"}, "on_false": model(off) if off else {"type": "minecraft:empty"}}

    def parts(prefix):
        # 탄창 파츠를 달면 전용의 긴 탄창으로 바꿔 그린다
        return [model(prefix[:-1]), model(prefix + "bolt"), has("magazine", prefix + "ext_magazine", prefix + "magazine")]

    def extras(prefix):
        # 조준기 파츠를 달면 기계식 조준기를 숨기고 레일을 보인다
        return [has("sight", None, prefix + "iron_sights"), has("sight", prefix + "rail", None)]

    first_person = parts("svd_") + [model("hk416_casing")] * 4 + [model("hk416_muzzle_flash")] + extras("svd_")
    normal = {"type": "minecraft:select", "property": "minecraft:display_context",
              "cases": [{"when": ["firstperson_righthand", "firstperson_lefthand"],
                         "model": {"type": "minecraft:composite", "models": first_person}}],
              "fallback": {"type": "minecraft:composite", "models": parts("svd_") + extras("svd_")}}
    showcase = {"type": "minecraft:composite", "models": parts("svd_side_") + extras("svd_side_")}
    dump({"model": {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:showcase",
                    "on_true": showcase, "on_false": normal}}, "items", "svd.json")

    # ---- 기준점 데이터: HK416 의 것을 바탕으로 (배치와 손의 자리가 같다) 다른 것만 바꾼다
    P = g.P
    refs["aim"] = {"sight_point": P(0, SIGHT_H, SIGHT_L), "eye_distance": 0.5, "fov_scale": 0.8}
    refs["muzzle"] = P(0, 0, MUZZLE_L)
    refs["ejection_port"] = {"position": P(0.76, 0.58, 22.5), "direction": [1.0, 0.35, 0.25]}
    refs.pop("selector", None)                     # 조정간이 없다 (한 발씩만 쏜다)
    refs["anim"] = {"layers": ["body", "bolt", "magazine", "casing", "casing", "casing", "casing", "muzzle_flash"],
                    "bolt_travel": BOLT_TRAVEL, "muzzle": P(0, 0, MUZZLE_L),
                    "casing_center": refs["anim"]["casing_center"],
                    "eject_position": P(0.7, 0.58, 22.5)}
    refs.pop("parts", None)
    # 재장전: AKM 과 같다. 탄창을 걸어 돌려 끼우고, 빈 총이었으면 장전손잡이를 당긴다 (ReloadAnim)
    refs["reload"] = "rack_press"          # 탄창은 SCAR 처럼 곧게 갈고, 빈 총이면 장전손잡이를 당긴다
    # 한 발이 가장 묵직한 소총: 뒤로 밀리는 거리는 가장 크게 (FireControl 이 2.1 에서 묶는다), 총구도 SKS 보다 조금 더 들린다
    refs["kick"] = 2.1
    refs["muzzle_flip"] = round(1.8 / 2.1, 2)
    # 조준기는 덮개 위 레일의 윗면, 총구 파츠는 소염기 밑동 (소염기를 덮어씌운다)
    refs["mounts"] = {"sight": P(0, RAIL_TOP, 24.0), "muzzle": P(0, 0, FSB + 0.1)}
    refs.pop("mount_rotations", None)
    refs["own_magazine"] = True                    # 탄창 파츠를 달아도 파츠의 모델을 붙이지 않는다 (위의 parts 가 그린다)
    refs["_comment"] = "좌표는 모델 단위(1/16 블록). blockbench/gen_svd.py 가 만든다. 배치와 손의 자리는 HK416 과 같다."
    dump(refs, "gun", "svd.json")
    print("texture", g.TEX, "sight", refs["aim"]["sight_point"], "mounts", refs["mounts"])
