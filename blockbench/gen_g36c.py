"""HK G36C 모델 생성기. 짧은 총열의 5.56mm 돌격소총: 플라스틱 몸통, 위로 떠 있는 레일, 뼈대만 있는 접이식 개머리판.

실행:  python gen_g36c.py   (그다음 python gui_fit.py 로 인벤토리 아이콘 배치를 다시 계산한다)
결과:  models/item/g36c.json                  몸통 (총열, 총열덮개, 몸통과 레일, 손잡이, 접이식 개머리판)
       models/item/g36c_bolt.json             탄피 구멍으로 보이는 노리쇠뭉치 (쏠 때 뒤로 움직인다)
       models/item/g36c_charging_handle.json  레일 아래 앞쪽의 장전손잡이 (둘러보기 때 당긴다)
       models/item/g36c_selector.json         조정간 (발사 모드에 따라 돈다)
       models/item/g36c_magazine.json         탄창 (속이 비치는 플라스틱, 옆에 탄창끼리 잇는 돌기)
       models/item/g36c_ext_magazine.json     대용량 탄창 (탄창 파츠를 달았을 때 기본 탄창 대신 보인다)
       models/item/g36c_iron_sights.json      레일에 붙은 기계식 조준기 (조준기 파츠를 달면 숨긴다)
       textures/item/g36c.png, items/g36c.json, gun/g36c.json

좌표계와 도구는 gen_red_dot.py 와 같다: (x, H, L) = (좌우, 높이, 길이). 총열 축이 H = 0, 뒤로 갈수록 L 이 커진다.
HK416 과 같은 좌표계라서 손잡이의 자리(L 28.5~31), 탄창 삽입구(L 19.5~24.2, 아랫면 H -4.4)와 탄창이 도는 축(H -4.4, L 21.9)을
HK416 과 맞춰 두었다. 그래서 재장전·둘러보기 모션을 그대로 같이 쓴다. HK416 과 다른 것은 기준점 데이터(gun/g36c.json)에 적는다:
 - 총구 끝: L = 6 (총열이 짧다). 총구 화염이 이만큼 뒤에서 난다 (anim.muzzle)
 - 받치는 손: 짧은 총열덮개 아래 (hands.left)
파츠는 조준기, 총구, 손잡이, 탄창, 개머리판을 달 수 있다. 개머리판 파츠를 달면 기본 접이식 개머리판(g36c_stock)이 숨겨진다.
탄창은 규격이 달라 전용 모델을 쓴다.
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
    "poly":        ((44, 45, 48, 255), 9),       # 검은 플라스틱: 몸통, 총열덮개, 손잡이, 개머리판
    "poly_dark":   ((30, 31, 34, 255), 6),       # 골, 그늘
    "poly_light":  ((62, 63, 67, 255), 7),       # 도드라진 보강 줄
    "steel":       ((52, 54, 60, 255), 9),       # 쇠: 총열, 레일
    "steel_dark":  ((34, 35, 39, 255), 7),       # 조작부
    "steel_light": ((92, 94, 100, 255), 8),      # 닳은 쇠: 노리쇠, 핀
    "rubber":      ((22, 22, 24, 255), 5),       # 어깨받이의 고무
    # 탄창: 속이 비치는 연기색 플라스틱. 칸(도드라진 면), 골, 빛 받는 윗변, 그늘진 아랫변
    "mag":         ((98, 92, 80, 255), 8),
    "mag_groove":  ((70, 65, 56, 255), 6),
    "mag_light":   ((132, 125, 110, 255), 5),
    "mag_shade":   ((54, 50, 43, 255), 5),
    "brass":       ((196, 160, 74, 255), 6),
    "copper":      ((176, 104, 62, 255), 5),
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


MUZZLE_L = 6.0                     # 총구 끝
RAIL_TOP = 2.4                     # 윗레일의 윗면 (몸통 위로 떠 있다)
SIGHT_H = RAIL_TOP + 0.9           # 조준선의 높이
BODY_W = 2.0
_SIDE = BODY_W / 2
HAND_L = 14.2                      # 받치는 손의 가운데 (총열덮개 아래)


def plate(name, mat, L0, L1, H0, H1, x, depth=0.012, **kw):
    """양쪽 옆면에 붙는 얇은 판 (옆면 자리 x 에서 depth 만큼 도드라진다)."""
    both(name, mat, L0, L1, H0, H1, x - 0.01, x + depth, **kw)


def curved_trigger(L, top):
    """방아쇠: 아래로 갈수록 앞으로 휘는 날. 짧은 마디 셋을 끝과 끝이 이어지게 놓고 조금씩 더 기울인다.
    (마디를 어긋나게 쌓으면 옆에서 계단처럼 보인다. 앞 마디가 끝나는 점에서 다음 마디가 시작해야 한 줄로 휜다)"""
    joint = (0, top, L)
    for k, (length, angle, thick) in enumerate(((0.62, 5, 0.48), (0.56, 14, 0.44), (0.52, 26, 0.38))):
        sym(f"trigger_{k}", "steel_dark", joint[2] - thick / 2, joint[2] + thick / 2, joint[1] - length - 0.04, joint[1] + 0.06, 0.4,
            rot=("x", angle, joint))
        joint = (0, joint[1] - length * math.cos(math.radians(angle)), joint[2] - length * math.sin(math.radians(angle)))


# ================================================================ 몸통
group("g36c")
# ---- 총구: 네 갈래로 트인 소염기
ring("fh", "steel_dark", MUZZLE_L, MUZZLE_L + 1.7, 0.5, 0.26)
ring("bore", "dark", MUZZLE_L + 0.02, MUZZLE_L + 0.2, 0.23, 0.23)
for _i, (_x0, _x1, _h0, _h1) in enumerate(((-0.08, 0.08, 0.28, 0.52), (-0.08, 0.08, -0.52, -0.28), (0.28, 0.52, -0.08, 0.08),
                                           (-0.52, -0.28, -0.08, 0.08))):
    box(f"fh_slot_{_i}", "dark", MUZZLE_L - 0.01, MUZZLE_L + 1.2, _h0, _h1, _x0, _x1)      # 앞끝까지 트여 있다
ring("fh_base", "steel", MUZZLE_L + 1.65, MUZZLE_L + 2.1, 0.56, 0.2)
# ---- 총열: 아주 짧게만 드러난다
ring("barrel", "steel", MUZZLE_L + 2.05, 11.0, 0.42, 0.42)
ring("barrel_collar", "steel_dark", 10.2, 10.8, 0.6, 0.22)
# ---- 총열덮개: 짧은 플라스틱 통. 윗모서리와 아랫모서리가 깎여 있고, 옆에 바람구멍이 두 줄로 나 있다
capped("hg", "poly", 10.6, 19.2, -0.9, 1.3, BODY_W, 0.34)
capped("hg_belly", "poly", 10.6, 19.2, -1.7, -0.88, BODY_W, 0.3, bottom=True)
sym("hg_nose", "poly_dark", 10.35, 10.65, -1.3, 0.95, BODY_W - 0.5)
for _i in range(5):
    plate(f"hg_vent_top_{_i}", "dark", 11.3 + _i * 1.5, 12.2 + _i * 1.5, 0.35, 0.72, _SIDE)
    plate(f"hg_vent_low_{_i}", "dark", 11.3 + _i * 1.5, 12.2 + _i * 1.5, -0.75, -0.38, _SIDE)
plate("hg_rib", "poly_light", 11.0, 18.8, -0.12, 0.08, _SIDE, 0.03)                 # 두 줄 사이의 보강 줄
sym("hg_pin", "steel_light", 18.3, 18.7, -1.2, -0.8, BODY_W + 0.08)                 # 총열덮개를 무는 핀
# 아랫레일: 손잡이 파츠를 여기에 단다
sym("rail_bottom_base", "steel_dark", 11.4, 17.6, -1.75, -1.66, 1.1)
for _i in range(11):
    sym(f"rail_bottom_{_i}", "steel", 11.55 + _i * 0.55, 11.87 + _i * 0.55, -1.95, -1.74, 1.2)
# ---- 몸통: 플라스틱 상자. 옆면에 길게 보강 줄이 지나간다
capped("receiver", "poly", 19.0, 31.0, -1.2, 1.45, BODY_W + 0.1, 0.3)
plate("receiver_rib_top", "poly_light", 19.4, 30.6, 0.9, 1.02, _SIDE + 0.05, 0.03)
plate("receiver_rib_low", "poly_light", 24.4, 30.6, -0.75, -0.63, _SIDE + 0.05, 0.03)
plate("receiver_panel", "poly_dark", 24.6, 30.4, -0.5, 0.75, _SIDE + 0.05)
for _i, _l in enumerate((19.6, 24.9, 30.4)):
    octa(f"receiver_pin_r_{_i}", "steel_light", "x", (0, -0.95, _l), 0.22, _SIDE + 0.05, _SIDE + 0.09)
    octa(f"receiver_pin_l_{_i}", "steel_light", "x", (0, -0.95, _l), 0.22, -_SIDE - 0.09, -_SIDE - 0.05)
# 오른쪽: 탄피가 나오는 구멍과 그 뒤의 탄피 받이
box("port", "dark", 20.1, 23.5, 0.0, 0.85, _SIDE + 0.04, _SIDE + 0.064)
box("deflector", "poly", 23.55, 24.4, -0.05, 0.9, _SIDE + 0.04, _SIDE + 0.3)
# ---- 윗레일: 앞뒤 두 기둥 위에 떠 있다 (그 사이가 뚫려 있어 손잡이처럼 보인다). 기계식 조준기가 여기 붙어 있다
for _i, (_l0, _l1) in enumerate(((19.2, 20.5), (28.5, 29.9))):
    capped(f"rail_post_{_i}", "poly", _l0, _l1, 1.42, 2.0, 1.3, 0.16)
sym("rail_body", "poly", 18.6, 30.5, 1.95, 2.2, 1.2)
sym("rail_base", "steel_dark", 18.8, 30.3, 2.18, 2.26, 1.1)
for _i in range(21):
    sym(f"rail_top_{_i}", "steel", 18.95 + _i * 0.55, 19.27 + _i * 0.55, 2.26, RAIL_TOP, 1.2)
# ---- 탄창 삽입구: 넓게 벌어진 입. 뒤에 탄창 멈치
sym("magwell", "poly", 19.5, 24.2, -4.4, -1.19, BODY_W + 0.4)
sym("magwell_flare", "poly_dark", 19.35, 24.35, -4.45, -4.05, BODY_W + 0.6)
sym("magwell_inner", "dark", 19.8, 23.95, -4.47, -4.3, 1.7)
sym("magwell_front", "poly", 18.95, 19.9, -4.3, -1.3, BODY_W, rot=("x", 8, (0, -1.3, 19.5)))
for _i in range(3):
    plate(f"magwell_groove_{_i}", "poly_dark", 20.4 + _i * 1.1, 20.7 + _i * 1.1, -3.9, -1.9, _SIDE + 0.2)
# ---- 방아쇠 뭉치, 방아쇠울, 방아쇠
capped("lower", "poly", 24.1, 31.0, -3.0, -1.18, BODY_W + 0.1, 0.24, bottom=True)
# 방아쇠울: 삽입구 뒷면에 바로 붙어 곧게 내려오는 앞대와, 손잡이 앞면까지 가는 밑대. 둘이 만나는 모서리는 둥근 마디로 덮는다.
# 앞대는 삽입구에 닿아 있어야 한다: 떨어뜨리고 그 사이에 탄창 멈치를 기울여 끼우면 조각 셋이 어긋나 겹쳐 보인다.
# 탄창 멈치는 앞대의 뒷면에 붙은 작은 턱으로 둔다
_guard_k = (24.38, -4.97)                                   # 모서리(마디의 가운데)
sym("guard_front", "poly", 24.2, _guard_k[0] + 0.15, _guard_k[1], -2.95, 0.7)
sym("guard_bottom", "poly", _guard_k[0], 28.95, _guard_k[1] - 0.15, _guard_k[1] + 0.15, 0.7)
octa("guard_knee", "poly", "x", (0, _guard_k[1], _guard_k[0]), 0.36, -0.35, 0.35)
sym("mag_catch", "steel_dark", _guard_k[0] + 0.14, _guard_k[0] + 0.36, -4.5, -3.5, 0.5)
curved_trigger(26.7, -2.95)
for _i, (_l, _h) in enumerate(((28.2, -1.24), (29.2, -1.7))):                  # 조정간 눈금: 단발(위), 연발(뒤)
    plate(f"selector_mark_{_i}", "white", _l - 0.08, _l + 0.08, _h - 0.05, _h + 0.05, _SIDE + 0.05)
# ---- 손잡이: 뒤로 기울어 있다. 몸통 하나에, 같은 기울기의 도톰한 옆면만 덧댄다.
# (등을 몸통과 다른 각도로 눕혀 덧대면 옆에서 판 두 장이 어긋나 겹친 것처럼 보이고, 앞뒤에 얇은 띠를 덧대면 띠의 끝이 턱으로 남는다)
_grip = ("x", -15, (0, -3.3, 29.7))
sym("grip_neck", "poly", 28.3, 31.0, -3.7, -3.0, 1.56)
sym("grip", "poly", 28.4, 30.9, -9.3, -3.2, 1.5, rot=_grip)
sym("grip_swell", "poly", 28.65, 30.65, -8.7, -4.5, 1.62, rot=_grip)                # 손바닥이 닿는 옆면
for _i in range(6):
    both(f"grip_line_{_i}", "poly_dark", 28.9, 30.4, -8.4 + _i * 0.7, -8.27 + _i * 0.7, 0.8, 0.825, rot=_grip)
sym("grip_cap", "poly_dark", 28.24, 31.06, -9.58, -9.28, 1.64, rot=_grip)
box("sling_front", "steel", 18.4, 19.0, 0.2, 0.7, -_SIDE - 0.2, -_SIDE + 0.01)
sym("rear_cap", "poly_dark", 30.9, 31.05, -1.1, 1.3, BODY_W - 0.2)                 # 몸통 뒤끝의 마개 (개머리판이 물리는 자리)

# ================================================================ 기본 개머리판: 따로 떼어 낸 모델. 개머리판 파츠를 달면 숨긴다
# 접이식: 뼈대만 있다. 위의 대, 뒤로 갈수록 내려가는 아랫대, 가운데의 버팀대, 고무 어깨받이
group("g36c_stock")
sym("hinge", "poly_dark", 30.95, 31.9, -1.3, 1.4, BODY_W)
octa("hinge_pin", "steel", "H", (0.75, 0, 31.4), 0.26, -1.36, 1.46)
capped("stock_top", "poly", 31.8, 40.6, 0.45, 1.3, 1.3, 0.2)
sym("stock_cheek", "poly_dark", 33.0, 39.0, 1.28, 1.42, 0.9)
_low = ("x", 11, (0, -0.7, 31.8))
sym("stock_low", "poly", 31.8, 40.9, -1.2, -0.5, 1.2, rot=_low)
sym("stock_brace", "poly", 35.6, 36.4, -2.0, 0.5, 1.1, rot=("x", -8, (0, 0.5, 36.0)))
sym("butt", "poly_dark", 40.4, 41.0, -3.3, 1.45, 1.5)
sym("butt_pad", "rubber", 40.95, 41.35, -3.4, 1.5, 1.6)
for _i in range(8):
    sym(f"butt_rib_{_i}", "dark", 41.33, 41.4, -3.1 + _i * 0.56, -2.92 + _i * 0.56, 1.4)
box("sling_rear", "steel", 39.2, 39.9, 0.6, 1.1, -0.85, -0.65)

# ================================================================ 개머리판 파츠를 끼우는 완충관: 개머리판 파츠를 달았을 때만 보인다
# 개머리판 파츠는 AR 의 완충관에 끼우는 모양이라, 앞끝이 장착점보다 조금 뒤에서 시작하고 가운데가 관이 들어갈 구멍으로 비어 있다.
# 이 총에는 완충관이 없으므로, 몸통 뒤끝에 어댑터(받침판, 조임 너트, 관)를 달아 그 사이를 메운다. 없으면 개머리판이 떠 보인다
group("g36c_stock_adapter")
STOCK_REAR = 31.05                                 # 몸통의 뒤끝
STOCK_MOUNT = STOCK_REAR + 0.75                     # 개머리판 파츠의 장착점 (HK416 의 조임 너트 뒤끝에 해당한다)
sym("adapter_plate", "steel_dark", STOCK_REAR - 0.02, STOCK_REAR + 0.16, -1.3, 1.1, 1.9)
ring("adapter_nut", "steel_dark", STOCK_REAR + 0.14, STOCK_MOUNT, 1.03, 1.03)
ring("adapter_tube", "steel", STOCK_REAR + 0.1, STOCK_REAR + 5.1, 0.85, 0.85)

# ================================================================ 노리쇠뭉치: 탄피 구멍으로 보인다
group("g36c_bolt")
BOLT_TRAVEL = 3.0
box("carrier", "steel_light", 20.3, 21.8, 0.15, 0.7, _SIDE - 0.2, _SIDE + 0.07)
box("carrier_cut", "steel_dark", 20.7, 21.3, 0.32, 0.52, _SIDE + 0.07, _SIDE + 0.08)

# ================================================================ 장전손잡이: 레일 아래 앞쪽, 몸통 윗면에 얹혀 있다 (양쪽으로 접어 쓴다)
group("g36c_charging_handle")
sym("handle_stem", "steel_dark", 20.7, 21.6, 1.45, 1.72, 0.6)
sym("handle", "steel_dark", 20.6, 21.1, 1.47, 1.8, 1.7)
both("handle_end", "steel", 20.55, 21.15, 1.5, 1.78, 0.85, 0.95)

# ================================================================ 조정간: 양쪽에 같은 레버. 모델에는 앞을 향한(안전) 자리로 그리고,
# 발사 모드에 따라 GunAnim 이 돌린다 (gun/g36c.json 의 selector: 위가 단발, 뒤가 연발)
group("g36c_selector")
SELECTOR_H, SELECTOR_L = -1.7, 28.2
_X = _SIDE + 0.05
octa("selector_axis_r", "steel", "x", (0, SELECTOR_H, SELECTOR_L), 0.3, _X, _X + 0.16)
octa("selector_axis_l", "steel", "x", (0, SELECTOR_H, SELECTOR_L), 0.3, -_X - 0.16, -_X)
box("selector_lever_r", "steel_dark", SELECTOR_L - 1.05, SELECTOR_L + 0.15, SELECTOR_H - 0.15, SELECTOR_H + 0.15, _X + 0.1, _X + 0.32)
box("selector_lever_l", "steel_dark", SELECTOR_L - 1.05, SELECTOR_L + 0.15, SELECTOR_H - 0.15, SELECTOR_H + 0.15, -_X - 0.32, -_X - 0.1)

# ================================================================ 탄창: 속이 비치는 연기색 플라스틱 30발. 옆면이 칸칸이 도드라져 있고,
# 위쪽 옆에 탄창끼리 나란히 잇는 돌기가 있다. 아래로 갈수록 앞으로 굽는다. 자리와 도는 축은 HK416 의 탄창과 같다
MAG_L, MAG_H = 21.9, -4.4
MAG_D, MAG_W = 3.9, 1.6
_f, _b = MAG_L - MAG_D / 2, MAG_L + MAG_D / 2


def mag_part(tag, L, top, bottom, rot=None):
    """탄창의 한 마디: 몸통(칸 사이의 골), 칸마다 도드라진 판과 그 윗변의 밝은 줄·아랫변의 그늘, 앞뒤의 두꺼운 등."""
    half = MAG_W / 2
    sym(f"mag_{tag}", "mag_groove", L - MAG_D / 2, L + MAG_D / 2, bottom, top, MAG_W, rot=rot)
    sym(f"mag_{tag}_front", "mag_shade", L - MAG_D / 2 - 0.06, L - MAG_D / 2 + 0.3, bottom + 0.02, top - 0.02, MAG_W * 0.62, rot=rot)
    sym(f"mag_{tag}_back", "mag_shade", L + MAG_D / 2 - 0.3, L + MAG_D / 2 + 0.06, bottom + 0.02, top - 0.02, MAG_W * 0.62, rot=rot)
    rows = max(1, round((top - bottom - 0.2) / 1.1))
    pitch = (top - bottom - 0.2) / rows
    for r in range(rows):
        h1 = top - 0.1 - r * pitch - 0.08
        h0 = h1 - pitch + 0.16
        name = f"mag_{tag}_cell_{r}"
        both(name, "mag", L - 1.45, L + 1.45, h0, h1, half - 0.01, half + 0.04, rot=rot)
        both(name + "_hi", "mag_light", L - 1.45, L + 1.45, h1 - 0.09, h1, half + 0.03, half + 0.05, rot=rot)
        both(name + "_lo", "mag_shade", L - 1.45, L + 1.45, h0, h0 + 0.08, half + 0.03, half + 0.05, rot=rot)


def magazine(tag, segments):
    """탄창 하나. segments = 삽입구 아래로 이어지는 마디들 (길이, 그 마디까지 앞으로 기운 각도)."""
    sym(f"{tag}top", "mag", _f + 0.12, _b - 0.12, MAG_H - 0.1, -1.9, MAG_W - 0.1)
    both(f"{tag}lip", "mag_shade", _f + 0.6, _b - 0.3, -1.92, -1.74, 0.36, MAG_W / 2 - 0.05)
    sym(f"{tag}round", "brass", _f + 0.9, _b - 0.6, -2.0, -1.8, 0.5)
    sym(f"{tag}round_tip", "copper", _f + 0.4, _f + 0.95, -1.97, -1.83, 0.34)
    joint = (0, MAG_H + 0.2, MAG_L)
    for k, (length, angle) in enumerate(segments):
        rot = ("x", angle, joint)
        mag_part(f"{tag}{k}", joint[2], joint[1] + (0.3 if k else 0.0), joint[1] - length, rot=rot)
        if k == 0:                              # 탄창끼리 잇는 돌기: 삽입구 바로 아래, 양쪽에 둘씩
            for i, l in enumerate((-1.05, 0.75)):
                both(f"mag_{tag}stud_{i}", "mag_light", joint[2] + l, joint[2] + l + 0.5, joint[1] - 1.5, joint[1] - 0.9,
                     MAG_W / 2 + 0.03, MAG_W / 2 + 0.26, rot=rot)
        if k == len(segments) - 1:
            base = joint[1] - length
            sym(f"mag_{tag}floor", "poly_dark", joint[2] - MAG_D / 2 - 0.14, joint[2] + MAG_D / 2 + 0.14, base - 0.36, base + 0.04,
                MAG_W + 0.2, rot=rot)
        joint = (0, joint[1] - length * math.cos(math.radians(angle)), joint[2] - length * math.sin(math.radians(angle)))


group("g36c_magazine")
magazine("", ((2.6, 0), (2.4, 9), (2.4, 19)))

# ================================================================ 대용량 탄창: 한 마디 더 길고 더 굽는다
# 탄창 파츠(대용량 탄창)를 달면 기본 탄창 대신 이것이 보인다. 파츠 아이템은 다른 총과 같은 것을 쓰지만 규격이 달라 모델은 전용이다
group("g36c_ext_magazine")
magazine("ext_", ((2.6, 0), (2.4, 8), (2.4, 17), (2.6, 27)))

# ================================================================ 기계식 조준기: 레일에 붙어 있다. 앞은 둥근 테 안의 기둥, 뒤는 작은 구멍
group("g36c_iron_sights")
_R = RAIL_TOP
FRONT_L = 19.6
sym("front_base", "steel", FRONT_L - 0.45, FRONT_L + 0.45, _R, _R + 0.35, 0.9)
sym("front_post", "steel_light", FRONT_L - 0.05, FRONT_L + 0.05, _R + 0.3, SIGHT_H, 0.09)
g.HC = SIGHT_H
ring("front_hood", "steel", FRONT_L - 0.3, FRONT_L + 0.3, 0.52, 0.09)             # 가늠쇠를 감싼 둥근 테
g.HC = 0.0
both("front_leg", "steel", FRONT_L - 0.3, FRONT_L + 0.3, _R + 0.3, SIGHT_H - 0.3, 0.32, 0.44)
SIGHT_L = 29.3
PEEP_R = 0.3
sym("rear_base", "steel", SIGHT_L - 0.55, SIGHT_L + 0.5, _R, _R + 0.3, 0.9)
octa("rear_knob", "steel_dark", "x", (0, _R + 0.15, SIGHT_L), 0.2, 0.45, 0.52)       # 좌우 조절 손잡이: 받침 옆에 붙은 납작한 원판
sym("rear_stem", "steel", SIGHT_L - 0.06, SIGHT_L + 0.06, _R + 0.28, SIGHT_H - PEEP_R + 0.03, 0.2)
g.HC = SIGHT_H
ring("rear_peep", "steel", SIGHT_L - 0.06, SIGHT_L + 0.06, PEEP_R, 0.08)
g.HC = 0.0


# ================================================================ 내보내기
RES = g.RES


def dump(data, *path, indent="\t"):
    with open(os.path.join(RES, *path), "w", encoding="utf-8") as f:
        json.dump(data, f, indent=indent, ensure_ascii=False)


if __name__ == "__main__":
    with open(os.path.join(RES, "models", "item", "hk416.json"), encoding="utf-8") as f:
        display = json.load(f)["display"]          # 배치는 HK416 과 같다 (손잡이의 자리를 맞춰 두었으므로). gui 는 gui_fit.py 가 다시 계산한다
    with open(os.path.join(RES, "gun", "hk416.json"), encoding="utf-8") as f:
        refs = json.load(f)

    every = list(g.elements)
    while True:                                    # 텍스처가 모자라면 키운다
        try:
            tex, pos = g.build()
            break
        except AssertionError:
            g.TEX *= 2
    tex.save(os.path.join(RES, "textures", "item", "g36c.png"))
    bounds = GROUPS + [(None, len(every))]
    for (name, start), (_, end) in zip(bounds, bounds[1:]):
        g.elements[:] = every[start:end]
        dump(g.model(pos, [0, 0, 0], copy.deepcopy(display), "g36c"), "models", "item", name + ".json", indent=None)
        print(name, end - start, "elements")
    g.elements[:] = every
    # 같은 평면에 겹친 면(깜빡임의 원인)을 찾아 살짝 물린다. 한 총을 이루는 모델들을 함께 본다
    import check_coplanar
    check_coplanar.fix([name for name, _ in GROUPS])

    # ---- 아이템 모델: 1인칭은 레이어 순서가 gun/g36c.json 의 anim.layers 와 같아야 한다 (GunAnim 이 번호로 찾는다)
    def model(name):
        return {"type": "minecraft:model", "model": "ballistic:item/" + name}

    def sights(name):                              # 조준기 파츠를 달면 기계식 조준기를 숨긴다
        return {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:sight",
                "on_true": {"type": "minecraft:empty"}, "on_false": model(name)}

    def adapter(name):                             # 개머리판 파츠를 달았을 때만 그 파츠를 끼울 완충관이 보인다
        return {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:stock",
                "on_true": model(name), "on_false": {"type": "minecraft:empty"}}

    def stock(name):                               # 개머리판 파츠를 달면 기본 개머리판을 숨긴다
        return {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:stock",
                "on_true": {"type": "minecraft:empty"}, "on_false": model(name)}

    def magazine_model(side=""):                   # 탄창 파츠를 달면 전용의 긴 탄창으로 바꿔 그린다
        return {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:magazine",
                "on_true": model(f"g36c{side}_ext_magazine"), "on_false": model(f"g36c{side}_magazine")}

    first_person = [model("g36c"), model("g36c_bolt"), model("g36c_charging_handle"), magazine_model(), model("g36c_selector")] \
        + [model("hk416_casing")] * 4 + [model("hk416_muzzle_flash"), sights("g36c_iron_sights"), stock("g36c_stock"),
                         adapter("g36c_stock_adapter")]
    normal = {"type": "minecraft:select", "property": "minecraft:display_context",
              "cases": [{"when": ["firstperson_righthand", "firstperson_lefthand"],
                         "model": {"type": "minecraft:composite", "models": first_person}}],
              "fallback": {"type": "minecraft:composite",
                           "models": [model("g36c"), model("g36c_bolt"), model("g36c_charging_handle"), magazine_model(),
                                      model("g36c_selector"), sights("g36c_iron_sights"), stock("g36c_stock"),
                                      adapter("g36c_stock_adapter")]}}
    showcase = {"type": "minecraft:composite",
                "models": [model("g36c_side"), model("g36c_side_bolt"), model("g36c_side_charging_handle"), magazine_model("_side"),
                           model("g36c_side_selector"), sights("g36c_side_iron_sights"), stock("g36c_side_stock"),
                           adapter("g36c_side_stock_adapter")]}
    dump({"model": {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:showcase",
                    "on_true": showcase, "on_false": normal}}, "items", "g36c.json")

    # ---- 기준점 데이터: HK416 의 것을 바탕으로 (배치와 오른손의 자리가 같다) 다른 것만 바꾼다
    P = g.P
    refs["aim"] = {"sight_point": P(0, SIGHT_H, SIGHT_L), "eye_distance": refs["aim"]["eye_distance"], "fov_scale": 0.8}
    refs["muzzle"] = P(0, 0, MUZZLE_L)
    refs["ejection_port"] = {"position": P(_SIDE + 0.15, 0.4, 21.8), "direction": [1.0, 0.35, 0.25]}
    # 조정간: 모델에는 앞을 향해 그려져 있다. 위로 90도가 단발, 뒤로 180도가 연발. 엄지로 돌린다
    refs["selector"] = {"pivot": P(0, SELECTOR_H, SELECTOR_L), "auto": 180, "semi": 90}
    refs["anim"] = {"layers": ["body", "bolt", "charging_handle", "magazine", "selector", "casing", "casing", "casing", "casing",
                               "muzzle_flash"],
                    "bolt_travel": BOLT_TRAVEL, "muzzle": P(0, 0, MUZZLE_L),
                    "casing_center": refs["anim"]["casing_center"],        # 탄피 모델(hk416_casing)이 놓인 자리
                    "eject_position": P(_SIDE + 0.05, 0.4, 21.8)}
    refs.pop("parts", None)
    refs.pop("reload", None)                       # 재장전은 HK416 방식 (탄창 바닥을 치고, 빈 총이면 노리쇠 멈치를 친다)
    refs["own_magazine"] = True                    # 탄창 파츠를 달아도 파츠의 모델을 붙이지 않는다 (위의 magazine_model 이 그린다)
    # 받치는 손: 짧은 총열덮개 아래 (HK416 은 L 11.5)
    _left = refs["hands"]["left"]
    _shift = (0.0, 0.0, HAND_L - 11.5)
    _left["hand_center"] = [round(v + d, 3) for v, d in zip(_left["hand_center"], _shift)]
    if "box" in _left:
        for _key in ("from", "to"):
            _left["box"][_key] = [round(v + d, 3) for v, d in zip(_left["box"][_key], _shift)]
    # 개머리판 파츠는 몸통 뒤끝에 다는 완충관 어댑터에 끼운다 (기본 개머리판의 경첩이 물려 있던 곳)
    refs["mounts"] = {"sight": P(0, RAIL_TOP, 24.4), "muzzle": P(0, 0, MUZZLE_L + 1.7), "grip": P(0, -1.95, 14.4),
                      "stock": P(0, 0, STOCK_MOUNT)}
    refs.pop("mount_rotations", None)
    refs["_comment"] = "좌표는 모델 단위(1/16 블록). blockbench/gen_g36c.py 가 만든다. 배치와 오른손의 자리는 HK416 과 같다."
    dump(refs, "gun", "g36c.json")
    print("texture", g.TEX, "sight", refs["aim"]["sight_point"], "mounts", refs["mounts"])
