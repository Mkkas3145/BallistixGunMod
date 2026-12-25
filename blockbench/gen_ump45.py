"""HK UMP45 모델 생성기. .45 ACP 기관단총: 네모난 플라스틱 몸통, 곧은 탄창, 옆으로 접는 뼈대 개머리판.

실행:  python gen_ump45.py   (그다음 python gui_fit.py 로 인벤토리 아이콘 배치를 다시 계산한다)
결과:  models/item/ump45.json                  몸통 (총열, 총열덮개와 몸통, 윗레일, 탄창 삽입구, 방아쇠 뭉치, 손잡이)
       models/item/ump45_stock.json            기본 접이식 개머리판 (개머리판 파츠를 달면 숨긴다)
       models/item/ump45_stock_adapter.json    개머리판 파츠를 끼우는 완충관 (개머리판 파츠를 달았을 때만 보인다)
       models/item/ump45_bolt.json             탄피 구멍으로 보이는 노리쇠
       models/item/ump45_charging_handle.json  왼쪽 앞의 장전손잡이 (둘러보기 때 당긴다)
       models/item/ump45_selector.json         조정간
       models/item/ump45_magazine.json         탄창 (곧은 플라스틱 탄창 25발, 옆에 남은 탄을 보는 창)
       models/item/ump45_ext_magazine.json     대용량 탄창 (탄창 파츠를 달았을 때 기본 탄창 대신 보인다)
       models/item/ump45_iron_sights.json      기계식 조준기 (조준기 파츠를 달면 숨긴다)
       textures/item/ump45.png, items/ump45.json, gun/ump45.json

좌표계와 도구는 gen_red_dot.py 와 같다: (x, H, L) = (좌우, 높이, 길이). 총열 축이 H = 0, 뒤로 갈수록 L 이 커진다.
HK416 과 같은 좌표계라서 손잡이의 자리(L 28.5~31), 탄창 삽입구와 노리쇠 멈치의 자리를 HK416 과 거의 맞춰 두었다.
그래서 재장전·둘러보기 모션을 그대로 같이 쓴다. HK416 과 다른 것은 기준점 데이터(gun/ump45.json)에 적는다.
파츠는 조준기, 총구, 손잡이, 탄창, 개머리판을 달 수 있다. 탄창은 규격이 달라 전용 모델을 쓴다.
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
    "poly":        ((45, 46, 49, 255), 9),       # 검은 플라스틱: 몸통, 손잡이, 개머리판
    "poly_dark":   ((30, 31, 34, 255), 6),       # 골, 그늘
    "poly_light":  ((63, 64, 68, 255), 7),       # 도드라진 줄
    "steel":       ((52, 54, 60, 255), 9),       # 쇠: 총열, 레일
    "steel_dark":  ((34, 35, 39, 255), 7),       # 조작부
    "steel_light": ((92, 94, 100, 255), 8),      # 닳은 쇠: 노리쇠, 핀
    "rubber":      ((22, 22, 24, 255), 5),       # 어깨받이의 고무
    # 탄창: 검은 플라스틱. 몸통, 도드라진 옆면(밝은 변과 그늘진 변), 앞뒤의 등, 남은 탄을 보는 창
    "mag":         ((38, 39, 42, 255), 8),
    "mag_rib":     ((50, 51, 55, 255), 6),
    "mag_light":   ((72, 73, 78, 255), 5),
    "mag_shade":   ((25, 26, 29, 255), 5),
    "mag_window":  ((96, 90, 76, 255), 4),
    "brass":       ((196, 160, 74, 255), 6),
    "copper":      ((176, 104, 62, 255), 5),
    "red":         ((176, 44, 40, 255), 4),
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


MUZZLE_L = 10.0                    # 총구 끝
BODY_TOP = 1.7                     # 몸통의 윗면
RAIL_TOP = 2.05                    # 윗레일의 윗면
SIGHT_H = 3.0                      # 조준선의 높이
BODY_W = 2.0
_SIDE = BODY_W / 2
HAND_L = 16.0                      # 받치는 손의 가운데 (총열덮개 아래)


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
group("ump45")
# ---- 총열: 총열덮개 앞으로 짧게 나온다
ring("barrel", "steel", MUZZLE_L, 12.2, 0.4, 0.4)
ring("muzzle_collar", "steel_dark", MUZZLE_L, MUZZLE_L + 0.8, 0.52, 0.14)
ring("bore", "dark", MUZZLE_L - 0.02, MUZZLE_L + 0.2, 0.22, 0.22)
# ---- 총열덮개: 몸통과 한 덩어리인 네모난 플라스틱 통. 앞 아래 모서리가 비스듬히 깎여 있다
capped("hg", "poly", 12.0, 21.0, -0.8, BODY_TOP, BODY_W, 0.34)
capped("hg_belly", "poly", 13.2, 21.0, -1.7, -0.78, BODY_W, 0.3, bottom=True)
_cut_angle = math.degrees(math.atan2(0.9, 1.2))
sym("hg_cut", "poly", 12.0, 12.0 + math.hypot(1.2, 0.9), -0.8, 0.1, BODY_W - 0.04, rot=("x", _cut_angle, (0, -0.8, 12.0)))
sym("hg_nose", "poly_dark", 11.85, 12.05, -0.6, 1.3, BODY_W - 0.6)
for _i in range(3):                                         # 옆면의 길쭉한 바람구멍
    plate(f"hg_slot_{_i}", "dark", 13.9 + _i * 2.0, 15.3 + _i * 2.0, -0.25, 0.1, _SIDE)
plate("hg_line", "poly_dark", 12.4, 20.6, 0.75, 0.85, _SIDE)
# 아랫레일: 손잡이 파츠를 여기에 단다
sym("rail_bottom_base", "steel_dark", 13.6, 18.6, -1.76, -1.67, 1.1)
for _i in range(9):
    sym(f"rail_bottom_{_i}", "steel", 13.7 + _i * 0.55, 14.02 + _i * 0.55, -1.94, -1.74, 1.2)
# 가늠쇠 받침: 윗면 앞끝에 솟은 턱. 뒤쪽은 레일 앞까지 비스듬히 내려간다 (가늠쇠의 둥근 테가 이 위에 바로 얹힌다)
TOWER_TOP = 2.46
sym("front_tower", "poly", 12.2, 13.5, BODY_TOP - 0.02, TOWER_TOP, 1.0)
_ramp = (14.15 - 13.5, TOWER_TOP - BODY_TOP)
sym("front_ramp", "poly", 13.5, 13.5 + math.hypot(*_ramp), TOWER_TOP - 0.5, TOWER_TOP, 0.98,
    rot=("x", math.degrees(math.atan2(_ramp[1], _ramp[0])), (0, TOWER_TOP, 13.5)))
# ---- 몸통: 네모난 플라스틱 상자. 옆면에 길게 보강 줄
capped("receiver", "poly", 20.8, 32.5, -1.2, BODY_TOP, BODY_W, 0.34)
plate("receiver_rib", "poly_light", 24.6, 32.1, 0.45, 0.58, _SIDE, 0.03)
plate("receiver_line", "poly_dark", 21.2, 32.1, -0.55, -0.45, _SIDE)
for _i, (_l, _h) in enumerate(((21.4, -0.85), (27.0, -0.85), (31.9, -0.85), (31.9, 0.95))):
    octa(f"receiver_pin_r_{_i}", "steel_light", "x", (0, _h, _l), 0.24, _SIDE, _SIDE + 0.04)
    octa(f"receiver_pin_l_{_i}", "steel_light", "x", (0, _h, _l), 0.24, -_SIDE - 0.04, -_SIDE)
sym("rear_cap", "poly_dark", 32.4, 32.55, -1.1, 1.55, BODY_W - 0.2)                 # 몸통 뒤끝의 마개 (개머리판이 물리는 자리)
# 오른쪽: 탄피가 나오는 구멍.  왼쪽: 장전손잡이가 다니는 홈, 노리쇠 멈치
box("port", "dark", 20.6, 23.6, 0.05, 0.95, _SIDE - 0.01, _SIDE + 0.024)
box("handle_slot", "dark", 14.2, 19.4, 0.95, 1.2, -_SIDE - 0.022, -_SIDE + 0.01)
box("bolt_catch", "steel_dark", 24.7, 25.4, -0.9, -0.2, -_SIDE - 0.14, -_SIDE + 0.01)
# ---- 윗레일
sym("rail_base", "steel_dark", 14.2, 29.8, BODY_TOP - 0.02, BODY_TOP + 0.12, 1.1)
for _i in range(28):
    sym(f"rail_top_{_i}", "steel", 14.35 + _i * 0.55, 14.67 + _i * 0.55, BODY_TOP + 0.1, RAIL_TOP, 1.2)
# ---- 탄창 삽입구: 길게 내려온 네모난 입. 밑이 벌어져 있다
sym("magwell", "poly", 20.4, 24.2, -4.3, -1.19, BODY_W + 0.2)
sym("magwell_flare", "poly_dark", 20.25, 24.35, -4.36, -3.98, BODY_W + 0.4)
sym("magwell_inner", "dark", 20.75, 23.85, -4.38, -4.2, 1.6)
for _i in range(3):
    plate(f"magwell_groove_{_i}", "poly_dark", 21.1 + _i * 1.0, 21.38 + _i * 1.0, -3.8, -1.9, _SIDE + 0.1)
# ---- 방아쇠 뭉치, 방아쇠울, 방아쇠
capped("lower", "poly", 24.1, 31.6, -3.0, -1.18, BODY_W + 0.1, 0.24, bottom=True)
# 방아쇠울: 삽입구 뒷면에 바로 붙어 곧게 내려오는 앞대와, 손잡이 앞면까지 가는 밑대. 둘이 만나는 모서리는 둥근 마디로 덮는다
_guard_k = (24.38, -4.97)                                   # 모서리(마디의 가운데)
sym("guard_front", "poly", 24.2, _guard_k[0] + 0.15, _guard_k[1], -2.95, 0.7)
sym("guard_bottom", "poly", _guard_k[0], 28.95, _guard_k[1] - 0.15, _guard_k[1] + 0.15, 0.7)
octa("guard_knee", "poly", "x", (0, _guard_k[1], _guard_k[0]), 0.36, -0.35, 0.35)
sym("mag_catch", "steel_dark", _guard_k[0] + 0.14, _guard_k[0] + 0.36, -4.5, -3.5, 0.5)
curved_trigger(26.7, -2.95)
_MARK = (BODY_W + 0.1) / 2
plate("selector_mark_0", "white", 27.2, 27.36, -1.78, -1.62, _MARK)
plate("selector_mark_1", "red", 28.32, 28.48, -1.4, -1.24, _MARK)
plate("selector_mark_2", "red", 29.3, 29.46, -1.78, -1.62, _MARK)
# ---- 손잡이: 뒤로 기울어 있다. 몸통 하나에, 같은 기울기의 도톰한 옆면만 덧댄다
_grip = ("x", -15, (0, -3.3, 29.7))
sym("grip_neck", "poly", 28.3, 31.0, -3.7, -3.0, 1.56)
sym("grip", "poly", 28.4, 30.9, -9.3, -3.2, 1.5, rot=_grip)
sym("grip_swell", "poly", 28.65, 30.65, -8.7, -4.5, 1.62, rot=_grip)                # 손바닥이 닿는 옆면
for _i in range(6):
    both(f"grip_line_{_i}", "poly_dark", 28.9, 30.4, -8.4 + _i * 0.7, -8.27 + _i * 0.7, 0.8, 0.825, rot=_grip)
sym("grip_cap", "poly_dark", 28.24, 31.06, -9.58, -9.28, 1.64, rot=_grip)

# ================================================================ 기본 개머리판: 따로 떼어 낸 모델. 개머리판 파츠를 달면 숨긴다
# 옆으로 접는 뼈대: 경첩 뭉치, 곧은 윗대, 뒤로 갈수록 내려가는 아랫대, 고무 어깨받이.
# 대가 만나는 곳에는 둥근 마디를 놓는다 (기울인 대의 잘린 끝을 그냥 맞대면 모서리가 삐져나온다)
group("ump45_stock")
sym("hinge", "poly", 32.45, 33.5, -1.25, 1.6, BODY_W - 0.1)
octa("hinge_pin", "steel", "H", (0.7, 0, 33.0), 0.26, -1.31, 1.66)
capped("stock_top", "poly", 33.4, 41.3, 0.55, 1.5, 1.2, 0.2)
plate("stock_top_slot", "poly_dark", 35.0, 39.4, 0.9, 1.1, 0.6)
_J0, _J1 = (33.05, -0.62), (41.3, -2.95)                    # 아랫대: 경첩 뭉치 속에서 나와 어깨받이 아래로 (앞끝은 뭉치에 묻힌다)
_THICK = 0.8


def _bar(name, a, b, width):
    """a 에서 b 로 가는 대 (가운데 선 기준). 세워 만들어 눕힌다: 길이 방향으로 눕혀 만들면 돌리기 전의 상자가 모델 범위를 벗어난다."""
    length = math.hypot(b[0] - a[0], b[1] - a[1])
    sym(name, "poly", a[0] - _THICK / 2, a[0] + _THICK / 2, a[1] - length, a[1], width,
        rot=("x", -math.degrees(math.atan2(b[0] - a[0], a[1] - b[1])), (0, a[1], a[0])))


_bar("stock_low", _J0, _J1, 1.1)
octa("stock_knee", "poly_dark", "x", (0, _J1[1], _J1[0]), 1.05, -0.6, 0.6)
sym("butt", "poly", 40.9, 41.7, _J1[1], 1.55, 1.2)
sym("butt_pad", "rubber", 41.65, 42.0, _J1[1] - 0.4, 1.7, 1.4)
for _i in range(8):
    sym(f"butt_rib_{_i}", "dark", 41.98, 42.05, _J1[1] - 0.1 + _i * 0.58, _J1[1] + 0.08 + _i * 0.58, 1.2)

# ================================================================ 개머리판 파츠를 끼우는 완충관: 개머리판 파츠를 달았을 때만 보인다
# 개머리판 파츠는 AR 의 완충관에 끼우는 모양이라, 앞끝이 장착점보다 조금 뒤에서 시작하고 가운데가 관이 들어갈 구멍으로 비어 있다.
# 이 총에는 완충관이 없으므로, 몸통 뒤끝에 어댑터(받침판, 조임 너트, 관)를 달아 그 사이를 메운다. 없으면 개머리판이 떠 보인다
group("ump45_stock_adapter")
STOCK_REAR = 32.55                                 # 몸통의 뒤끝
STOCK_MOUNT = STOCK_REAR + 0.75                     # 개머리판 파츠의 장착점 (HK416 의 조임 너트 뒤끝에 해당한다)
sym("adapter_plate", "steel_dark", STOCK_REAR - 0.02, STOCK_REAR + 0.16, -1.3, 1.5, 1.9)
ring("adapter_nut", "steel_dark", STOCK_REAR + 0.14, STOCK_MOUNT, 1.03, 1.03)
ring("adapter_tube", "steel", STOCK_REAR + 0.1, STOCK_REAR + 5.1, 0.85, 0.85)

# ================================================================ 노리쇠: 탄피 구멍으로 보인다
group("ump45_bolt")
BOLT_TRAVEL = 3.0
box("carrier", "steel_light", 20.8, 22.3, 0.15, 0.85, _SIDE - 0.25, _SIDE - 0.01)
box("carrier_cut", "steel_dark", 21.2, 21.8, 0.35, 0.6, _SIDE - 0.012, _SIDE + 0.012)

# ================================================================ 장전손잡이: 왼쪽 앞으로 나와 있다. 쏠 때는 움직이지 않는다
group("ump45_charging_handle")
box("handle_stem", "steel_dark", 14.55, 15.05, 0.96, 1.19, -_SIDE - 0.3, -_SIDE + 0.02)
box("handle", "steel_dark", 14.4, 15.2, 0.8, 1.35, -_SIDE - 0.8, -_SIDE - 0.25)

# ================================================================ 조정간: 양쪽에 같은 레버. 모델에는 앞을 향한(안전) 자리로 그리고,
# 발사 모드에 따라 GunAnim 이 돌린다 (gun/ump45.json 의 selector: 위가 단발, 뒤가 연발)
group("ump45_selector")
SELECTOR_H, SELECTOR_L = -1.7, 28.4
_X = (BODY_W + 0.1) / 2
octa("selector_axis_r", "steel", "x", (0, SELECTOR_H, SELECTOR_L), 0.3, _X, _X + 0.16)
octa("selector_axis_l", "steel", "x", (0, SELECTOR_H, SELECTOR_L), 0.3, -_X - 0.16, -_X)
box("selector_lever_r", "steel_dark", SELECTOR_L - 1.05, SELECTOR_L + 0.15, SELECTOR_H - 0.15, SELECTOR_H + 0.15, _X + 0.1, _X + 0.32)
box("selector_lever_l", "steel_dark", SELECTOR_L - 1.05, SELECTOR_L + 0.15, SELECTOR_H - 0.15, SELECTOR_H + 0.15, -_X - 0.32, -_X - 0.1)

# ================================================================ 탄창: 곧은 플라스틱 탄창 25발. 굽지 않고 곧게 내려온다.
# 옆면 뒤쪽에 남은 탄을 보는 길쭉한 창이 있다
MAG_L, MAG_H = 22.3, -4.3          # 탄창의 가운데, 삽입구의 아랫면
MAG_D, MAG_W = 2.8, 1.4
_f, _b = MAG_L - MAG_D / 2, MAG_L + MAG_D / 2


def magazine(tag, length):
    """탄창 하나. length = 삽입구 아래로 드러난 길이."""
    half = MAG_W / 2
    top = -1.6                                               # 몸통 속에 들어가 있는 위끝 (뽑았을 때 보인다)
    bottom = MAG_H - length
    sym(f"{tag}body", "mag", _f, _b, bottom, top, MAG_W)
    sym(f"{tag}front", "mag_shade", _f - 0.05, _f + 0.24, bottom + 0.02, top - 0.02, MAG_W * 0.6)
    sym(f"{tag}back", "mag_shade", _b - 0.24, _b + 0.05, bottom + 0.02, top - 0.02, MAG_W * 0.6)
    both(f"{tag}side", "mag_rib", _f + 0.4, _b - 0.4, bottom + 0.3, MAG_H + 0.3, half - 0.01, half + 0.04)
    both(f"{tag}side_hi", "mag_light", _f + 0.4, _f + 0.5, bottom + 0.3, MAG_H + 0.3, half + 0.03, half + 0.052)
    both(f"{tag}side_lo", "mag_shade", _b - 0.5, _b - 0.4, bottom + 0.3, MAG_H + 0.3, half + 0.03, half + 0.052)
    both(f"{tag}window", "mag_window", _b - 1.05, _b - 0.7, bottom + 0.7, MAG_H - 0.3, half + 0.035, half + 0.058)
    both(f"{tag}lip", "mag_shade", _f + 0.4, _b - 0.2, top - 0.02, top + 0.14, 0.32, half - 0.05)
    sym(f"{tag}round", "brass", _f + 0.7, _b - 0.3, top - 0.1, top + 0.1, 0.56)
    sym(f"{tag}round_tip", "copper", _f + 0.25, _f + 0.75, top - 0.07, top + 0.07, 0.46)
    sym(f"{tag}floor", "poly_dark", _f - 0.18, _b + 0.18, bottom - 0.36, bottom + 0.04, MAG_W + 0.22)


group("ump45_magazine")
magazine("mag_", 5.6)

# ================================================================ 대용량 탄창: 더 길다
# 탄창 파츠(대용량 탄창 (SMG))를 달면 기본 탄창 대신 이것이 보인다
group("ump45_ext_magazine")
magazine("ext_", 8.2)

# ================================================================ 기계식 조준기.
# 앞: 받침 위에 바로 얹힌 굵은 둥근 테, 그 안의 기둥.
# 뒤: 낮은 받침 위에 두 보호 귀가 서 있고, 그 사이에 세워진 가늠자 판 (좁은 목 위의 둥근 구멍 테). 귀를 가로지르는 축 핀
group("ump45_iron_sights")
FRONT_SIGHT_L = 12.85
HOOD_R = SIGHT_H - TOWER_TOP + 0.02                         # 테의 바깥 반지름: 밑이 받침의 윗면에 닿는다
sym("front_seat", "poly", FRONT_SIGHT_L - 0.45, FRONT_SIGHT_L + 0.45, TOWER_TOP - 0.02, TOWER_TOP + 0.16, 0.66)
sym("front_post", "steel_light", FRONT_SIGHT_L - 0.05, FRONT_SIGHT_L + 0.05, TOWER_TOP + 0.1, SIGHT_H, 0.09)
g.HC = SIGHT_H
ring("front_hood", "poly", FRONT_SIGHT_L - 0.45, FRONT_SIGHT_L + 0.45, HOOD_R, 0.13)
g.HC = 0.0
SIGHT_L = 30.9
PEEP_R = 0.2
capped("rear_base", "poly", SIGHT_L - 0.75, SIGHT_L + 0.7, BODY_TOP - 0.02, BODY_TOP + 0.46, 1.5, 0.12)
_EAR_TOP = SIGHT_H + PEEP_R + 0.16
both("rear_ear", "poly", SIGHT_L - 0.36, SIGHT_L + 0.36, BODY_TOP + 0.44, _EAR_TOP - 0.14, 0.5, 0.69)
both("rear_ear_tip", "poly", SIGHT_L - 0.24, SIGHT_L + 0.24, _EAR_TOP - 0.16, _EAR_TOP, 0.52, 0.69)
octa("rear_pin", "steel", "x", (0, BODY_TOP + 0.78, SIGHT_L), 0.3, -0.74, 0.74)
sym("rear_leaf", "steel_dark", SIGHT_L - 0.09, SIGHT_L + 0.09, BODY_TOP + 0.44, SIGHT_H - PEEP_R - 0.06, 0.5)
g.HC = SIGHT_H
ring("rear_peep", "steel_dark", SIGHT_L - 0.1, SIGHT_L + 0.1, PEEP_R + 0.12, 0.12)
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
    tex.save(os.path.join(RES, "textures", "item", "ump45.png"))
    bounds = GROUPS + [(None, len(every))]
    for (name, start), (_, end) in zip(bounds, bounds[1:]):
        g.elements[:] = every[start:end]
        dump(g.model(pos, [0, 0, 0], copy.deepcopy(display), "ump45"), "models", "item", name + ".json", indent=None)
        print(name, end - start, "elements")
    g.elements[:] = every
    # 같은 평면에 겹친 면(깜빡임의 원인)을 찾아 살짝 물린다. 한 총을 이루는 모델들을 함께 본다
    import check_coplanar
    check_coplanar.fix([name for name, _ in GROUPS])

    # ---- 아이템 모델: 1인칭은 레이어 순서가 gun/ump45.json 의 anim.layers 와 같아야 한다 (GunAnim 이 번호로 찾는다)
    def model(name):
        return {"type": "minecraft:model", "model": "ballistic:item/" + name}

    def has(component, on_true, on_false):
        return {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:" + component,
                "on_true": on_true, "on_false": on_false}

    EMPTY = {"type": "minecraft:empty"}

    def extras(side=""):
        """조준기 파츠를 달면 기계식 조준기를 숨긴다. 개머리판 파츠를 달면 기본 개머리판을 숨기고 완충관을 보인다."""
        return [has("sight", EMPTY, model(f"ump45{side}_iron_sights")),
                has("stock", EMPTY, model(f"ump45{side}_stock")), has("stock", model(f"ump45{side}_stock_adapter"), EMPTY)]

    def parts(side=""):                            # 탄창 파츠를 달면 전용의 긴 탄창으로 바꿔 그린다
        return [model(f"ump45{side}"), model(f"ump45{side}_bolt"), model(f"ump45{side}_charging_handle"),
                has("magazine", model(f"ump45{side}_ext_magazine"), model(f"ump45{side}_magazine")), model(f"ump45{side}_selector")]

    first_person = parts() + [model("hk416_casing")] * 4 + [model("hk416_muzzle_flash")] + extras()
    normal = {"type": "minecraft:select", "property": "minecraft:display_context",
              "cases": [{"when": ["firstperson_righthand", "firstperson_lefthand"],
                         "model": {"type": "minecraft:composite", "models": first_person}}],
              "fallback": {"type": "minecraft:composite", "models": parts() + extras()}}
    showcase = {"type": "minecraft:composite", "models": parts("_side") + extras("_side")}
    dump({"model": has("showcase", showcase, normal)}, "items", "ump45.json")

    # ---- 기준점 데이터: HK416 의 것을 바탕으로 (배치와 오른손의 자리가 같다) 다른 것만 바꾼다
    P = g.P
    refs["aim"] = {"sight_point": P(0, SIGHT_H, SIGHT_L), "eye_distance": refs["aim"]["eye_distance"], "fov_scale": 0.8}
    refs["muzzle"] = P(0, 0, MUZZLE_L)
    refs["ejection_port"] = {"position": P(_SIDE + 0.15, 0.5, 22.4), "direction": [1.0, 0.35, 0.25]}
    # 조정간: 모델에는 앞을 향해 그려져 있다. 위로 90도가 단발, 뒤로 180도가 연발. 엄지로 돌린다
    refs["selector"] = {"pivot": P(0, SELECTOR_H, SELECTOR_L), "auto": 180, "semi": 90}
    refs["anim"] = {"layers": ["body", "bolt", "charging_handle", "magazine", "selector", "casing", "casing", "casing", "casing",
                               "muzzle_flash"],
                    "bolt_travel": BOLT_TRAVEL, "muzzle": P(0, 0, MUZZLE_L),
                    "casing_center": refs["anim"]["casing_center"],        # 탄피 모델(hk416_casing)이 놓인 자리
                    "eject_position": P(_SIDE + 0.05, 0.5, 22.4)}
    refs.pop("parts", None)
    refs.pop("reload", None)                       # 재장전은 HK416 방식 (탄창 바닥을 치고, 빈 총이면 노리쇠 멈치를 친다)
    # 탄창의 자리가 HK416 과 조금 다르다 (HK416: 삽입구의 아랫면 H -4.4, 가운데 L 21.9). 노리쇠 멈치는 같은 자리다
    refs["reload_offset"] = [0.0, round(MAG_H + 4.4, 3), round(MAG_L - 21.9, 3)]
    refs["reload_catch_offset"] = [0.0, 0.0, 0.0]
    refs["own_magazine"] = True                    # 탄창 파츠를 달아도 파츠의 모델을 붙이지 않는다 (위의 parts 가 그린다)
    # 받치는 손: 총열덮개 아래 (HK416 은 L 11.5)
    _left = refs["hands"]["left"]
    _shift = (0.0, -0.4, HAND_L - 11.5)
    _left["hand_center"] = [round(v + d, 3) for v, d in zip(_left["hand_center"], _shift)]
    if "box" in _left:
        for _key in ("from", "to"):
            _left["box"][_key] = [round(v + d, 3) for v, d in zip(_left["box"][_key], _shift)]
    refs["mounts"] = {"sight": P(0, RAIL_TOP, 23.0), "muzzle": P(0, 0, MUZZLE_L + 0.8), "grip": P(0, -1.94, 16.1),
                      "stock": P(0, 0, STOCK_MOUNT)}
    refs.pop("mount_rotations", None)
    refs["_comment"] = "좌표는 모델 단위(1/16 블록). blockbench/gen_ump45.py 가 만든다. 배치와 오른손의 자리는 HK416 과 같다."
    dump(refs, "gun", "ump45.json")
    print("texture", g.TEX, "sight", refs["aim"]["sight_point"], "mounts", refs["mounts"])
