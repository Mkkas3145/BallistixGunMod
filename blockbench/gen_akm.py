"""AKM 모델 생성기.

실행:  python gen_akm.py   (그다음 python gui_fit.py 로 인벤토리 아이콘 배치를 다시 계산한다)
결과:  models/item/akm.json              몸통 (총열, 가스관, 나무 총열덮개, 총몸, 덮개, 손잡이, 나무 개머리판)
       models/item/akm_bolt.json         노리쇠뭉치와 장전손잡이 (쏠 때 뒤로 움직인다)
       models/item/akm_magazine.json     탄창 (재장전 때 움직인다)
       models/item/akm_iron_sights.json  기계식 조준기 (조준기 파츠를 달면 숨긴다)
       models/item/akm_rail.json         덮개 위의 레일 (조준기 파츠를 달았을 때만 보인다)
       textures/item/akm.png, items/akm.json, gun/akm.json

좌표계와 도구는 gen_red_dot.py 와 같다: (x, H, L) = (좌우, 높이, 길이). 총열 축이 H = 0, 총구 끝이 L = 0, 뒤로 갈수록 L 이 커진다.
HK416 과 같은 좌표계라서 손의 자리, 탄창의 자리, 총구의 자리를 HK416 과 맞춰 두었다. 그래서 재장전·둘러보기 모션과
탄피·총구 화염을 그대로 같이 쓴다 (모션의 수치가 HK416 기준이다):
 - 총구 끝: L = 0
 - 탄창이 도는 축: (H -4.4, L 21.9)
 - 권총손잡이: L 28.5~31 부근, 받치는 손: 아래 총열덮개 L 11.5 부근
파츠는 조준기, 총구, 탄창을 달 수 있다 (덮개 위의 짧은 레일, 총구, 탄창 삽입구). 손잡이·개머리판 자리는 없다.
"""
import copy
import json
import math
import os

import bevel_steps
import gen_red_dot as g

g.elements.clear()                 # 레드도트의 부품을 비우고 새로 쌓는다
box, sym, octa, ring = g.box, g.sym, g.octa, g.ring
g.HC = 0.0                         # ring 이 쓰는 중심 높이: 총열 축
g.MATS.update({
    "wood":        ((146, 84, 44, 255), 12),     # 합판 총열덮개·개머리판·손잡이
    "wood_dark":   ((112, 62, 32, 255), 8),
    "steel":       ((50, 52, 58, 255), 10),      # 총몸, 가스 블록
    "steel_dark":  ((36, 38, 42, 255), 7),       # 덮개, 탄창
    "steel_light": ((84, 86, 92, 255), 8),       # 닳은 쇠: 노리쇠, 조절 레버
})

GROUPS = []                        # (이름, 그 묶음이 시작하는 요소 번호)


def group(name):
    GROUPS.append((name, len(g.elements)))


def arc(name, mat, L0, L1, r, wall, skip):
    """ring 과 같되 skip 에 든 조각(0 = 맨 위, 시계 방향으로 16조각)을 뺀다: 한쪽이 트인 고리."""
    ring(name, mat, L0, L1, r, wall)
    gone = {f"{name}_{i}" for i in skip} | {f"{name}_{i}_end" for i in skip}
    g.elements[:] = [e for e in g.elements if e["name"] not in gone]


def both(name, mat, L0, L1, H0, H1, x0, x1, **kw):
    """좌우 양쪽에 같은 상자를 하나씩 (x0 < x1, 오른쪽 기준)."""
    box(name + "_r", mat, L0, L1, H0, H1, x0, x1, **kw)
    box(name + "_l", mat, L0, L1, H0, H1, -x1, -x0, **kw)


def bevel(name, mat, L0, L1, H, W, c, bottom=False):
    """길이 방향으로 뻗은 몸통의 윗모서리 둘(bottom 이면 아랫모서리 둘)을 45도로 깎은 면.
    H = 그 면의 높이(윗면 또는 아랫면), W = 몸통의 폭, c = 깎는 깊이.
    좁은 상자를 한 단 더 쌓아 모서리를 표현하면 단면이 계단처럼 보인다. 여기서는 기울인 상자를 모서리에 놓아
    실제로 비스듬한 면을 만든다. 상자의 나머지는 몸통 속에 묻힌다 (자리 계산은 bevel_steps.wedge).
    부르는 쪽은 몸통을 H 에서 c 만큼 못 미치게 쌓고, 그 위(아래)에 폭 W - 2c 의 띠를 H 까지 얹어야 한다 (capped 가 한다).
    모서리마다 상자는 하나뿐이어야 한다: 같은 면에 상자 둘이 겹치면 그 자리가 깜빡인다."""
    for side in (-1, 1):
        x0, y0, x1, y1, angle, ox, oh = bevel_steps.wedge(side * (W / 2 - c), H + c if bottom else H - c, c, c, side, bottom)
        box(f"{name}_{'l' if side < 0 else 'r'}", mat, L0, L1, y0, y1, x0, x1, rot=("z", angle, (ox, oh, (L0 + L1) / 2)))


def capped(name, mat, L0, L1, H0, H1, W, c, bottom=False):
    """윗모서리(bottom 이면 아랫모서리)를 45도로 깎은 몸통 하나: 몸통 + 좁은 띠 + 깎인 면."""
    if bottom:
        sym(name, mat, L0, L1, H0 + c, H1, W)
        sym(name + "_flat", mat, L0, L1, H0, H0 + c + 0.01, W - 2 * c)
        bevel(name + "_bevel", mat, L0, L1, H0, W, c, bottom=True)
    else:
        sym(name, mat, L0, L1, H0, H1 - c, W)
        sym(name + "_flat", mat, L0, L1, H1 - c - 0.01, H1, W - 2 * c)
        bevel(name + "_bevel", mat, L0, L1, H1, W, c)


SIGHT_H = 2.62                     # 조준선의 높이 (가늠쇠 끝 = 가늠자 홈)
WOOD, GRAIN = "wood|flat", "wood_dark|flat"     # 비스듬히 겹쳐 쌓는 나무 부품은 음영 없는 재질로 (겹친 자리에 줄이 생기지 않게)

# ================================================================ 몸통
group("akm")
# ---- 총구: 비스듬히 깎인 소염기 (아래쪽이 숟가락처럼 앞으로 나와 가스를 위로 보낸다)
ring("brake", "steel", 0.0, 1.0, 0.54, 0.3)
arc("brake_spoon", "steel", -0.45, 0.04, 0.54, 0.16, skip=(13, 14, 15, 0, 1, 2, 3))       # 아래 절반만 앞으로
arc("brake_spoon_tip", "steel_dark", -0.7, -0.42, 0.5, 0.14, skip=(11, 12, 13, 14, 15, 0, 1, 2, 3, 4, 5))
ring("bore", "dark", 0.02, 0.2, 0.25, 0.25)
ring("muzzle_nut", "steel_dark", 0.95, 1.45, 0.6, 0.2)
for _i in range(2):
    ring(f"muzzle_nut_groove_{_i}", "dark", 1.08 + _i * 0.18, 1.13 + _i * 0.18, 0.604, 0.04)
# ---- 총열과 꽂을대
ring("barrel", "steel", 1.0, 9.8, 0.42, 0.42)
ring("barrel_rear", "steel", 9.6, 17.4, 0.5, 0.5)                  # 총열덮개 속의 굵은 부분
sym("cleaning_rod", "steel_light", 0.55, 9.26, -0.94, -0.7, 0.22)
sym("cleaning_rod_head", "steel_light", 0.3, 0.6, -0.98, -0.66, 0.3)
# ---- 가늠쇠 뭉치: 총열을 감싼 띠, 그 위로 솟은 탑, 탑 위의 귀 달린 테 (테와 가늠쇠 기둥은 기계식 조준기 묶음에 있다)
ring("fsb_band", "steel", 2.25, 3.35, 0.64, 0.24)
sym("fsb_tower", "steel", 2.4, 3.2, 0.5, 2.06, 0.7)
sym("fsb_tower_front", "steel_dark", 2.3, 2.42, 0.6, 1.7, 0.5)
sym("fsb_lug", "steel_dark", 2.5, 3.1, -1.05, -0.6, 0.42)          # 꽂을대를 무는 턱
octa("fsb_pin", "steel_light", "x", (0, 0.0, 2.8), 0.2, -0.7, 0.7)
# ---- 가스 블록: 앞이 비스듬하다. 아래에 대검을 거는 턱
capped("gas_block", "steel", 8.5, 9.5, -0.66, 1.8, 1.0, 0.22)
sym("gas_block_ramp", "steel", 7.75, 8.9, 0.75, 1.5, 0.96, rot=("x", -45, (0, 1.5, 8.9)))       # 앞면의 비탈
sym("gas_block_lug", "steel_dark", 8.55, 9.3, -1.2, -0.64, 0.46)
octa("gas_block_pin", "steel_light", "x", (0, -0.2, 9.0), 0.2, -0.53, 0.53)
box("sling_front", "steel_light", 8.6, 9.3, -0.55, 0.45, -0.82, -0.5)
box("sling_front_gap", "dark", 8.75, 9.15, -0.35, 0.25, -0.83, -0.81)
# ---- 가스관
g.HC = 1.3
ring("gas_tube", "steel", 9.4, 17.1, 0.44, 0.44)
ring("gas_tube_collar", "steel_dark", 9.4, 9.9, 0.52, 0.2)
g.HC = 0.0
# ---- 나무 총열덮개: 아래(손으로 받치는 곳, 가운데가 볼록하다)와 위(가스관을 감싼다)
sym("hg_cap_front", "steel", 9.5, 9.95, -1.74, 0.34, 2.0)
sym("hg_cap_front_top", "steel", 9.9, 10.3, 0.55, 2.0, 1.62)
# (모서리는 좁은 상자를 한 단 더 쌓지 않고 45도로 깎는다. 쌓으면 단면이 계단처럼 보인다)
capped("hg_lower", "wood", 9.9, 17.0, -1.7, 0.22, 1.9, 0.42, bottom=True)
capped("hg_swell", "wood", 11.4, 15.6, -1.92, -0.7, 2.2, 0.5, bottom=True)        # 손바닥이 닿는 볼록한 곳
both("hg_lower_line", "wood_dark", 10.3, 16.8, 0.0, 0.1, 0.94, 0.965)            # 위아래 덮개가 만나는 선
capped("hg_upper", "wood", 10.3, 16.8, 0.62, 2.12, 1.6, 0.4)
for _i in range(3):                # 위 덮개의 바람구멍
    both(f"hg_vent_{_i}", "dark", 11.2 + _i * 1.75, 12.3 + _i * 1.75, 1.05, 1.32, 0.79, 0.812)
sym("hg_cap_rear", "steel", 16.95, 17.4, -1.74, 2.04, 2.0)
octa("hg_lever", "steel_light", "x", (0, 1.3, 17.23), 0.5, 0.98, 1.16)           # 가스관을 푸는 레버 (오른쪽)
box("hg_lever_arm", "steel_light", 16.2, 17.2, 1.2, 1.4, 1.02, 1.1)
# ---- 가늠자 뭉치 (가늠자 자체는 기계식 조준기 묶음에 있다)
capped("rsb", "steel", 17.3, 19.3, -0.95, 1.9, 1.56, 0.26)                   # 총몸보다 조금 넓고 조금 앞에서 시작한다 (면이 겹치지 않게)
sym("rsb_step", "steel", 17.35, 18.2, 1.9, 2.0, 1.1)
# ---- 총몸: 찍어 만든 얇은 강판 상자
sym("receiver", "steel", 17.35, 31.7, -1.76, 1.05, 1.5)
sym("receiver_floor", "steel", 17.35, 31.7, -1.9, -1.75, 1.5 - 2 * 0.14)
sym("receiver_rail", "steel_dark", 19.34, 31.0, 0.92, 1.08, 1.58)                # 윗변의 접힌 테
bevel("receiver_edge", "steel", 17.35, 31.7, -1.9, 1.5, 0.14, bottom=True)        # 총몸 아랫모서리의 둥근 접힘
both("dimple", "steel_dark", 20.1, 22.7, -1.55, -0.85, 0.745, 0.764)            # 탄창 위의 오목한 자리
both("dimple_edge", "steel_light", 20.1, 22.7, -0.85, -0.79, 0.745, 0.77)
for _i, (_l, _h) in enumerate(((17.9, -0.2), (18.9, -1.4), (24.9, -1.45), (26.6, -0.9), (27.3, -0.1), (27.9, -1.35),
                               (30.7, -1.3), (30.7, 0.4), (31.3, -0.45))):
    octa(f"rivet_r_{_i}", "steel_light", "x", (0, _h, _l), 0.2, 0.75, 0.79)
    octa(f"rivet_l_{_i}", "steel_light", "x", (0, _h, _l), 0.2, -0.79, -0.75)
# 덮개 (먼지덮개): 총몸 위의 둥근 뚜껑. 조준선보다 충분히 낮아야 한다 (눈에 가까워서, 높으면 기계식 조준기의 시야를 가린다)
capped("cover", "steel_dark", 19.3, 30.75, 1.05, 1.8, 1.42, 0.36)
for _i in range(6):                # 덮개를 가로지르는 보강 골 (덮개와 같은 단면으로 조금 도드라진다)
    capped(f"cover_rib_{_i}", "steel", 21.6 + _i * 1.5, 21.76 + _i * 1.5, 1.07, 1.84, 1.5, 0.38)
sym("cover_latch", "steel_light", 30.7, 31.05, 1.1, 1.55, 0.5)                  # 덮개를 여는 단추
# 오른쪽: 탄피가 나오는 구멍, 조정간(긴 레버)과 그 눈금
SELECTOR_H, SELECTOR_PIVOT_L, SELECTOR_TIP_L = -0.55, 28.35, 23.46      # 레버의 높이, 축과 앞끝(눈금이 있는 곳)의 자리
SELECTOR_MARKS = (-1.39, -1.85)                                          # 눈금의 높이: 연발, 단발 (위에서부터)
box("port", "dark", 20.5, 24.5, 0.15, 1.0, 0.745, 0.764)
# 레버 자신은 따로 도는 모델(akm_selector)이다. 여기는 축과 눈금만
octa("selector_pivot", "steel", "x", (0, -0.55, 28.35), 0.66, 0.75, 0.92)
for _i in range(2):
    box(f"selector_mark_{_i}", "white", 23.4, 23.52, SELECTOR_MARKS[_i] - 0.06, SELECTOR_MARKS[_i] + 0.06, 0.75, 0.762)
# ---- 방아쇠울, 방아쇠, 탄창 멈치
sym("guard_bottom", "steel", 25.27, 28.78, -3.8, -3.64, 0.56)
sym("guard_front", "steel", 25.3, 25.48, -3.72, -1.9, 0.52)
sym("guard_rear", "steel", 28.55, 28.75, -3.72, -1.9, 0.52)
sym("mag_catch", "steel_light", 24.7, 25.3, -3.1, -1.9, 0.44)
sym("mag_catch_tab", "steel_light", 24.75, 25.4, -3.45, -3.05, 0.6, rot=("x", 20, (0, -3.05, 25.0)))
sym("trigger", "steel_light", 26.7, 26.98, -3.1, -1.85, 0.3, rot=("x", 14, (0, -1.9, 26.85)))
# ---- 권총손잡이: 뒤로 기운 나무 손잡이. 아래로 갈수록 조금 굵다
_grip = ("x", -15, (0, -1.9, 29.6))
sym("grip", "wood", 28.5, 30.7, -7.9, -1.8, 1.36, rot=_grip)
sym("grip_swell", "wood", 28.4, 30.8, -7.7, -4.6, 1.5, rot=_grip)
sym("grip_back", "wood_dark", 30.72, 30.92, -7.5, -2.4, 1.0, rot=_grip)         # 등 쪽의 좁은 띠
sym("grip_front", "wood_dark", 28.28, 28.48, -7.5, -3.0, 1.0, rot=_grip)
both("grip_line", "wood_dark", 28.9, 30.3, -6.9, -6.8, 0.74, 0.76, rot=_grip)
sym("grip_cap", "steel", 28.35, 30.85, -8.12, -7.88, 1.54, rot=_grip)
octa("grip_screw", "steel_light", "H", (0, 0, 30.9), 0.45, -8.3, -8.05)
# ---- 뒤 뭉치와 나무 개머리판
sym("trunnion", "steel", 30.9, 32.1, -1.94, 1.09, 1.56)
both("trunnion_tang", "steel_dark", 32.0, 33.4, 0.2, 0.5, 0.78, 0.8)             # 개머리판을 무는 쇠 판
# 개머리판: 윗변은 4도, 아랫변은 10도로 내려가서 뒤로 갈수록 깊어진다. 기울기가 다른 두꺼운 판 둘을 겹쳐서 만든다
# (겹친 부분이 서로의 속에 묻혀서, 옆에서 보면 위아래 변이 곧은 사다리꼴 하나로 보인다)
_top, _bottom = ("x", 4, (0, 0.85, 31.9)), ("x", 10, (0, -1.95, 31.9))
# (뒤 뭉치보다 조금 좁다: 폭이 같으면 옆면이 같은 평면에 겹쳐서 깜빡인다)
sym("stock_upper", WOOD, 31.9, 43.3, -1.35, 0.85, 1.52, rot=_top)
sym("stock_lower", WOOD, 31.9, 43.3, -1.95, 0.25, 1.52, rot=_bottom)
sym("stock_comb", GRAIN, 32.6, 42.9, 0.83, 0.95, 1.0, rot=_top)                  # 윗면의 좁은 띠 (모서리가 두 단)
sym("stock_keel", GRAIN, 32.6, 42.9, -2.05, -1.93, 1.0, rot=_bottom)
for _i, _h in enumerate((0.25, -0.35)):       # 합판의 결: 옆면의 가는 줄
    both(f"stock_grain_top_{_i}", GRAIN, 33.0, 43.0, _h, _h + 0.07, 0.755, 0.772, rot=_top)
for _i, _h in enumerate((-1.3, -0.7)):
    both(f"stock_grain_bottom_{_i}", GRAIN, 34.5, 43.0, _h, _h + 0.07, 0.755, 0.772, rot=_bottom)
# 어깨받이: 쇠 판. 개머리판의 뒤끝을 위에서 아래까지 덮는다
_drop_top = (43.3 - 31.9) * math.sin(math.radians(4))
_drop_bottom = (43.3 - 31.9) * math.sin(math.radians(10))
sym("butt_plate", "steel", 43.15, 43.6, -1.95 - _drop_bottom - 0.2, 0.85 - _drop_top + 0.12, 1.64, rot=("x", 6, (0, -1.0, 43.3)))
for _i in range(9):
    sym(f"butt_rib_{_i}", "steel_dark", 43.58, 43.66, -3.85 + _i * 0.48, -3.73 + _i * 0.48, 1.5, rot=("x", 6, (0, -1.0, 43.3)))
octa("butt_trap", "steel_light", "x", (0, -1.9, 43.62), 0.9, -0.05, 0.05)        # 손질 도구함의 뚜껑
# 멜빵 고리: 개머리판 왼쪽
box("sling_rear", "steel_light", 39.2, 40.3, -2.6, -1.9, -0.95, -0.78)
box("sling_rear_gap", "dark", 39.4, 40.1, -2.45, -2.05, -0.96, -0.94)

# ================================================================ 조준기를 올리는 레일: 조준기 파츠를 달았을 때만 보인다 (덮개 위)
group("akm_rail")
RAIL_TOP = 2.06
sym("rail_base", "steel", 20.6, 27.5, 1.78, 1.9, 1.04)
sym("rail_foot_front", "steel_dark", 20.57, 21.3, 1.5, 1.77, 1.5)
sym("rail_foot_rear", "steel_dark", 26.8, 27.53, 1.5, 1.77, 1.5)
for _i in range(10):
    sym(f"rail_{_i}", "steel_light", 20.72 + _i * 0.68, 21.08 + _i * 0.68, 1.9, RAIL_TOP, 1.2)

# ================================================================ 조정간: 오른쪽 면의 긴 레버. 뒤끝의 축을 중심으로 앞끝이 오르내린다
# 모델에는 맨 위(안전) 자리로 그리고, 발사 모드에 따라 GunAnim 이 눈금 자리로 돌린다 (gun/akm.json 의 selector)
group("akm_selector")
box("selector", "steel_light", 23.2, 28.7, SELECTOR_H - 0.25, SELECTOR_H + 0.25, 0.752, 0.85)
box("selector_tab", "steel_light", 22.9, 23.6, SELECTOR_H - 0.45, SELECTOR_H + 0.25, 0.85, 1.06)

# ================================================================ 노리쇠뭉치: 구멍 안의 뭉치와 오른쪽으로 튀어나온 장전손잡이
group("akm_bolt")
box("carrier", "steel_light", 19.8, 24.9, 0.22, 0.95, 0.5, 0.737)
box("carrier_cut", "steel_dark", 22.6, 24.0, 0.3, 0.6, 0.737, 0.756)
box("handle_stem", "steel_light", 20.9, 21.6, 0.38, 0.78, 0.737, 1.2)
octa("handle", "steel_light", "x", (0, 0.58, 21.25), 0.66, 1.2, 1.8)
octa("handle_tip", "steel", "x", (0, 0.58, 21.25), 0.5, 1.8, 1.88)

# ================================================================ 탄창: 앞으로 크게 굽은 강철 탄창 (네 마디)
group("akm_magazine")
MAG_L, MAG_H = 21.9, -4.4          # 탄창이 도는 축 (재장전 모션의 기준, HK416 과 같다)
MAG_D, MAG_W = 3.5, 1.25           # 앞뒤 길이, 폭
SEG = 2.35                         # 한 마디의 길이
_f, _b = MAG_L - MAG_D / 2, MAG_L + MAG_D / 2
sym("mag_top", "steel_dark", _f + 0.15, _b - 0.15, -2.6, -1.2, MAG_W - 0.1)     # 총몸 속에 들어가는 부분
sym("mag_0", "steel_dark", _f, _b, MAG_H - 0.2, -1.85, MAG_W)
sym("mag_0_spine", "steel", _f - 0.06, _f + 0.2, MAG_H, -1.95, 0.5)             # 앞등의 접힌 솔기
sym("mag_0_back", "steel", _b - 0.2, _b + 0.06, MAG_H, -1.95, 0.5)
for _i, _l in enumerate((-0.95, 0.2)):
    sym(f"mag_0_rib_{_i}", "steel", MAG_L + _l, MAG_L + _l + 0.3, MAG_H + 0.1, -2.1, MAG_W + 0.1)
_joint = (0, MAG_H, MAG_L)
_bends = (9, 19, 29)
for _k, _angle in enumerate(_bends):
    _rot = ("x", _angle, _joint)
    _jh, _jl = _joint[1], _joint[2]
    sym(f"mag_{_k + 1}", "steel_dark", _jl - MAG_D / 2, _jl + MAG_D / 2, _jh - SEG - 0.05, _jh + 0.35, MAG_W, rot=_rot)
    sym(f"mag_{_k + 1}_spine", "steel", _jl - MAG_D / 2 - 0.06, _jl - MAG_D / 2 + 0.2, _jh - SEG, _jh + 0.3, 0.5, rot=_rot)
    sym(f"mag_{_k + 1}_back", "steel", _jl + MAG_D / 2 - 0.2, _jl + MAG_D / 2 + 0.06, _jh - SEG, _jh + 0.3, 0.5, rot=_rot)
    for _i, _l in enumerate((-0.95, 0.2)):                                     # 옆면의 세로 보강 골
        sym(f"mag_rib_{_k}_{_i}", "steel", _jl + _l, _jl + _l + 0.3, _jh - SEG + 0.1, _jh + 0.1, MAG_W + 0.1, rot=_rot)
    if _k == len(_bends) - 1:                                                  # 바닥판
        sym("mag_floor", "steel", _jl - MAG_D / 2 - 0.14, _jl + MAG_D / 2 + 0.14, _jh - SEG - 0.3, _jh - SEG + 0.02, MAG_W + 0.16, rot=_rot)
        sym("mag_floor_tab", "steel_light", _jl + MAG_D / 2 - 0.2, _jl + MAG_D / 2 + 0.34, _jh - SEG - 0.22, _jh - SEG - 0.06, 0.5, rot=_rot)
    # 다음 마디가 이어지는 점: 이 마디의 아랫끝 가운데
    _joint = (0, _jh - SEG * math.cos(math.radians(_angle)), _jl - SEG * math.sin(math.radians(_angle)))
sym("mag_front_lug", "steel_light", _f - 0.14, _f + 0.16, -2.3, -1.98, 0.6)      # 앞쪽의 걸이

# ================================================================ 기계식 조준기
group("akm_iron_sights")
# ---- 가늠쇠: 탑 위의 테(위가 트여 양쪽 귀가 된다)와 그 가운데의 가는 기둥
HOOD_R = 0.56
g.HC = SIGHT_H - 0.04
arc("front_hood", "steel", 2.45, 3.15, HOOD_R, 0.13, skip=(15, 0, 1))
g.HC = 0.0
sym("front_post_base", "steel_dark", 2.66, 2.94, 2.02, 2.22, 0.3)
sym("front_post", "steel_light", 2.74, 2.86, 2.2, SIGHT_H, 0.1)
# ---- 가늠자: 앞을 축으로 뒤가 조금 들린 긴 판(탄젠트식), 그 위를 미끄러지는 조절 쇠, 뒤끝에 세운 홈 판
_leaf = ("x", -3, (0, 1.9, 17.5))
sym("rear_leaf", "steel", 17.5, 19.1, 1.9, 2.08, 0.72, rot=_leaf)
sym("rear_leaf_pivot", "steel_dark", 17.42, 17.8, 1.86, 2.16, 0.9)
for _i in range(5):                # 거리 눈금
    box(f"rear_mark_{_i}", "white", 17.95 + _i * 0.2, 18.0 + _i * 0.2, 2.078, 2.09, -0.3, -0.08, rot=_leaf)
sym("rear_slider", "steel_light", 18.3, 18.65, 1.88, 2.24, 0.86, rot=_leaf)
octa("rear_slider_knob", "steel_dark", "x", (0, 2.08, 18.52), 0.34, -0.58, 0.58)
# 홈 판: 윗변이 평평한 넓은 판에 네모난 홈. 양쪽 어깨는 한 단 낮다 (바깥이 둥글게 보인다)
NOTCH_L0, NOTCH_L1 = 19.0, 19.22
NOTCH_TOP = SIGHT_H + 0.15
both("rear_notch", "steel", NOTCH_L0, NOTCH_L1, 2.0, NOTCH_TOP, 0.1, 0.52)
both("rear_notch_shoulder", "steel", NOTCH_L0, NOTCH_L1, 2.0, NOTCH_TOP - 0.16, 0.52, 0.68)
sym("rear_notch_floor", "steel", NOTCH_L0 + 0.01, NOTCH_L1 - 0.01, 2.01, SIGHT_H - 0.16, 0.22)
sym("rear_notch_foot", "steel_dark", 18.85, 19.3, 1.9, 2.04, 1.1)
SIGHT_L = (NOTCH_L0 + NOTCH_L1) / 2


# ================================================================ 내보내기
RES = g.RES


def dump(data, *path, indent="\t"):
    with open(os.path.join(RES, *path), "w", encoding="utf-8") as f:
        json.dump(data, f, indent=indent, ensure_ascii=False)


if __name__ == "__main__":
    with open(os.path.join(RES, "models", "item", "hk416.json"), encoding="utf-8") as f:
        display = json.load(f)["display"]          # 배치는 HK416 과 같다 (손의 자리를 맞춰 두었으므로). gui 는 gui_fit.py 가 다시 계산한다
    with open(os.path.join(RES, "gun", "hk416.json"), encoding="utf-8") as f:
        refs = json.load(f)

    every = list(g.elements)
    while True:                                    # 텍스처가 모자라면 키운다
        try:
            tex, pos = g.build()
            break
        except AssertionError:
            g.TEX *= 2
    tex.save(os.path.join(RES, "textures", "item", "akm.png"))
    bounds = GROUPS + [(None, len(every))]
    for (name, start), (_, end) in zip(bounds, bounds[1:]):
        g.elements[:] = every[start:end]
        dump(g.model(pos, [0, 0, 0], copy.deepcopy(display), "akm"), "models", "item", name + ".json", indent=None)
        print(name, end - start, "elements")
    g.elements[:] = every
    # 같은 평면에 겹친 면(깜빡임의 원인)을 찾아 살짝 물린다. 한 총을 이루는 모델들을 함께 본다
    import check_coplanar
    check_coplanar.fix([name for name, _ in GROUPS])

    # ---- 아이템 모델: 1인칭은 레이어 순서가 gun/akm.json 의 anim.layers 와 같아야 한다 (GunAnim 이 번호로 찾는다)
    def model(name):
        return {"type": "minecraft:model", "model": "ballistic:item/" + name}

    def sights(name):                              # 조준기 파츠를 달면 기계식 조준기를 숨긴다
        return {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:sight",
                "on_true": {"type": "minecraft:empty"}, "on_false": model(name)}

    def magazine(name):                            # 탄창 파츠를 달면 기본 탄창을 숨긴다 (1인칭은 GunAnim 이 숨긴다)
        return {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:magazine",
                "on_true": {"type": "minecraft:empty"}, "on_false": model(name)}

    def rail(name):                                # 조준기 파츠를 달았을 때만 레일이 보인다
        return {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:sight",
                "on_true": model(name), "on_false": {"type": "minecraft:empty"}}

    first_person = [model("akm"), model("akm_bolt"), model("akm_magazine"), model("akm_selector")] + [model("hk416_casing")] * 4 \
        + [model("hk416_muzzle_flash"), sights("akm_iron_sights"), rail("akm_rail")]
    normal = {"type": "minecraft:select", "property": "minecraft:display_context",
              "cases": [{"when": ["firstperson_righthand", "firstperson_lefthand"],
                         "model": {"type": "minecraft:composite", "models": first_person}}],
              "fallback": {"type": "minecraft:composite",
                           "models": [model("akm"), model("akm_bolt"), magazine("akm_magazine"), model("akm_selector"),
                                      sights("akm_iron_sights"), rail("akm_rail")]}}
    showcase = {"type": "minecraft:composite",
                "models": [model("akm_side"), model("akm_side_bolt"), magazine("akm_side_magazine"), model("akm_side_selector"),
                           sights("akm_side_iron_sights"), rail("akm_side_rail")]}
    dump({"model": {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:showcase",
                    "on_true": showcase, "on_false": normal}}, "items", "akm.json")

    # ---- 기준점 데이터: HK416 의 것을 바탕으로 (배치와 손의 자리가 같다) 다른 것만 바꾼다
    P = g.P
    refs["aim"] = {"sight_point": P(0, SIGHT_H, SIGHT_L), "eye_distance": 0.5, "fov_scale": 0.8}
    refs["muzzle"] = P(0, 0, 0)
    refs["ejection_port"] = {"position": P(0.76, 0.58, 22.5), "direction": [1.0, 0.35, 0.25]}
    # 조정간: 앞끝이 눈금에 오는 각도 (앞끝이 내려가는 쪽이 -)
    _reach = SELECTOR_PIVOT_L - SELECTOR_TIP_L
    refs["selector"] = {"pivot": P(0.8, SELECTOR_H, SELECTOR_PIVOT_L), "style": "sweep",
                        "auto": round(-math.degrees(math.asin((SELECTOR_H - SELECTOR_MARKS[0]) / _reach)), 2),
                        "semi": round(-math.degrees(math.asin((SELECTOR_H - SELECTOR_MARKS[1]) / _reach)), 2)}
    refs["anim"] = {"layers": ["body", "bolt", "magazine", "selector", "casing", "casing", "casing", "casing", "muzzle_flash"],
                    "bolt_travel": 5.0, "muzzle": P(0, 0, 0),
                    "casing_center": refs["anim"]["casing_center"],        # 탄피 모델(hk416_casing)이 놓인 자리
                    "eject_position": P(0.7, 0.58, 22.5)}
    refs.pop("parts", None)
    # 재장전 방식: 노리쇠 멈치가 없다. 탄창을 걸어 돌려 끼우고, 빈 총이었으면 장전손잡이를 당긴다 (ReloadAnim)
    refs["reload"] = "rack"
    # 파츠 자리: 조준기는 덮개 위 레일의 윗면, 총구 파츠는 소염기 밑동 (소염기를 덮어씌운다)
    # 탄창 파츠는 총몸 밑면보다 조금 위에 꽂힌다 (파츠의 윗부분이 총몸 속에 들어가 보이지 않게).
    # AKM 의 총몸은 HK416 보다 얕아서, HK416 과 같은 높이에 두면 탄창과 총몸 사이가 벌어진다
    refs["mounts"] = {"sight": P(0, RAIL_TOP, 24.0), "muzzle": P(0, 0, 1.1), "magazine": P(0, -2.75, MAG_L)}
    refs["mount_rotations"] = {"magazine": [10, 0, 0]}
    refs["_comment"] = "좌표는 모델 단위(1/16 블록). blockbench/gen_akm.py 가 만든다. 배치와 손의 자리는 HK416 과 같다."
    dump(refs, "gun", "akm.json")
    print("texture", g.TEX, "sight", refs["aim"]["sight_point"], "mounts", refs["mounts"])
