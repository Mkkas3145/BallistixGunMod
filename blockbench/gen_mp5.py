"""HK MP5 모델 생성기. 9mm 기관단총: 찍어 만든 쇠 몸통, 총열 위의 장전손잡이 관, 플라스틱 총열덮개와 고정식 개머리판.

실행:  python gen_mp5.py   (그다음 python gui_fit.py 로 인벤토리 아이콘 배치를 다시 계산한다)
결과:  models/item/mp5.json                  몸통 (총열, 장전손잡이 관, 총열덮개, 몸통, 방아쇠 뭉치, 손잡이)
       models/item/mp5_stock.json            기본 개머리판 (개머리판 파츠를 달면 숨긴다)
       models/item/mp5_stock_adapter.json    개머리판 파츠를 끼우는 완충관 (개머리판 파츠를 달았을 때만 보인다)
       models/item/mp5_bolt.json             탄피 구멍으로 보이는 노리쇠
       models/item/mp5_charging_handle.json  관의 왼쪽에 난 장전손잡이 (빈 총 재장전 때 당겨 홈에 걸었다가 쳐서 내린다)
       models/item/mp5_selector.json         조정간
       models/item/mp5_magazine.json         탄창 (앞으로 굽은 가는 쇠 탄창)
       models/item/mp5_ext_magazine.json     대용량 탄창 (탄창 파츠를 달았을 때 기본 탄창 대신 보인다)
       models/item/mp5_iron_sights.json      기계식 조준기 (조준기 파츠를 달면 숨긴다)
       models/item/mp5_rail.json             몸통 위의 레일 (조준기 파츠를 달았을 때만 보인다)
       textures/item/mp5.png, items/mp5.json, gun/mp5.json
       models/item/ext_magazine_smg.json, items/ext_magazine_smg.json, part/ext_magazine_smg.json
                                             대용량 탄창 (SMG) 아이템의 모델 (이 총의 긴 탄창을 인벤토리용 자리로 옮긴 것)

좌표계와 도구는 gen_red_dot.py 와 같다: (x, H, L) = (좌우, 높이, 길이). 총열 축이 H = 0, 뒤로 갈수록 L 이 커진다.
HK416 과 같은 좌표계라서 손잡이의 자리(L 28.5~31)와 방아쇠의 자리를 HK416 과 맞춰 두었다 (오른손의 자리가 같다).
HK416 과 다른 것은 기준점 데이터(gun/mp5.json)에 적는다:
 - 총구 끝: L = 11 (아주 짧다)
 - 탄창: 방아쇠울 바로 앞, HK416 보다 뒤이고 삽입구가 얕다 (reload_offset)
 - 받치는 손: 총열덮개 아래 (hands.left)
 - 재장전: 빈 총이면 장전손잡이를 당겨 홈에 걸고, 탄창을 갈고, 손잡이를 쳐서 내린다 (slap; ReloadAnim)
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
    "poly":        ((40, 41, 44, 255), 9),       # 검은 플라스틱: 총열덮개, 방아쇠 뭉치, 손잡이, 개머리판
    "poly_dark":   ((28, 29, 32, 255), 6),       # 골, 그늘
    "poly_light":  ((58, 59, 63, 255), 7),       # 도드라진 줄
    "body":        ((50, 52, 57, 255), 8),       # 찍어 만든 쇠 몸통 (검게 입힌 쇠)
    "body_light":  ((68, 70, 76, 255), 7),       # 몸통의 도드라진 보강 줄
    "steel":       ((52, 54, 60, 255), 9),       # 쇠: 총열, 관
    "steel_dark":  ((34, 35, 39, 255), 7),       # 조작부
    "steel_light": ((92, 94, 100, 255), 8),      # 닳은 쇠: 노리쇠, 핀
    "rubber":      ((22, 22, 24, 255), 5),       # 어깨받이의 고무
    # 탄창: 검게 입힌 쇠. 몸통, 길게 눌러 찍은 보강 줄(밝은 변과 그늘진 변), 앞뒤의 등
    "mag":         ((46, 47, 52, 255), 8),
    "mag_rib":     ((60, 61, 67, 255), 6),
    "mag_light":   ((84, 86, 92, 255), 5),
    "mag_shade":   ((30, 31, 35, 255), 5),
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


MUZZLE_L = 11.0                    # 총구 끝
TUBE_H = 1.3                       # 장전손잡이 관의 축 높이 (총열 위)
TUBE_R = 0.55
BODY_TOP = 1.9                     # 몸통의 윗면 (관의 윗면과 이어진다)
RAIL_TOP = 2.3                     # 조준기 파츠를 달 때 올리는 레일의 윗면
SIGHT_H = 2.75                     # 조준선의 높이
BODY_W = 1.9
_SIDE = BODY_W / 2
HAND_L = 17.8                      # 받치는 손의 가운데 (총열덮개 아래)
HANDLE_L = 14.85                   # 장전손잡이의 자리 (앞에 있을 때)
HANDLE_TRAVEL = 4.4                # 장전손잡이를 당기는 거리. 끝에서 위로 돌려 홈에 건다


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
group("mp5")
# ---- 총열: 총구 가까이에 소음기를 거는 돌기 셋이 있다
ring("barrel", "steel", MUZZLE_L, 15.2, 0.36, 0.36)
ring("bore", "dark", MUZZLE_L - 0.02, MUZZLE_L + 0.2, 0.2, 0.2)
ring("barrel_lug", "steel_dark", MUZZLE_L + 0.7, MUZZLE_L + 1.1, 0.48, 0.14)
ring("barrel_step", "steel_dark", 13.0, 13.6, 0.46, 0.12)
# ---- 가늠쇠 받침: 총열과 그 위의 관을 한데 문다
capped("tower", "body", 13.5, 14.5, -0.6, BODY_TOP, 1.2, 0.3)
sym("tower_foot", "body", 13.5, 14.5, -0.62, -0.3, 1.0)
# ---- 장전손잡이 관: 총열 위로 몸통까지 간다. 왼쪽에 손잡이가 다니는 홈이 길게 나 있고, 뒤끝에 위로 꺾인 걸림 홈이 있다
g.HC = TUBE_H
ring("tube", "body", 14.4, 21.4, TUBE_R, TUBE_R)
ring("tube_cap", "steel_dark", 13.2, 13.55, TUBE_R - 0.08, TUBE_R - 0.08)
g.HC = 0.0
box("tube_slot", "dark", HANDLE_L - 0.35, HANDLE_L + HANDLE_TRAVEL + 0.4, TUBE_H - 0.13, TUBE_H + 0.13, -TUBE_R - 0.022, -TUBE_R + 0.02)
box("tube_notch", "dark", HANDLE_L + HANDLE_TRAVEL - 0.3, HANDLE_L + HANDLE_TRAVEL + 0.4, TUBE_H + 0.1, TUBE_H + 0.42,
    -TUBE_R - 0.022, -TUBE_R + 0.02, rot=("z", 28, (-TUBE_R, TUBE_H + 0.26, HANDLE_L + HANDLE_TRAVEL)))
# ---- 총열덮개: 가는 플라스틱 통. 관의 아래를 감싼다. 옆에 미끄럼 방지 골이 세 줄
capped("hg", "poly", 15.0, 21.4, -0.6, 0.9, BODY_W, 0.3)
capped("hg_belly", "poly", 15.0, 21.4, -1.6, -0.58, BODY_W, 0.36, bottom=True)
sym("hg_nose", "poly_dark", 14.75, 15.05, -1.25, 0.6, BODY_W - 0.5)
for _i in range(3):
    plate(f"hg_groove_{_i}", "poly_dark", 15.6, 20.8, -0.95 + _i * 0.5, -0.82 + _i * 0.5, _SIDE)
sym("hg_pin", "steel_light", 20.6, 21.0, -1.25, -0.85, BODY_W + 0.08)               # 총열덮개를 무는 핀
# 아랫레일: 손잡이 파츠를 여기에 단다
sym("rail_bottom_base", "steel_dark", 15.8, 20.2, -1.66, -1.57, 1.1)
for _i in range(8):
    sym(f"rail_bottom_{_i}", "steel", 15.9 + _i * 0.55, 16.22 + _i * 0.55, -1.86, -1.65, 1.2)
# ---- 몸통: 찍어 만든 쇠 통. 윗모서리가 둥글게 깎여 있고, 옆면에 길게 보강 줄이 눌려 있다
capped("receiver", "body", 21.2, 32.5, -1.2, BODY_TOP, BODY_W, 0.45)
plate("receiver_rib", "body_light", 25.8, 32.1, 0.45, 0.6, _SIDE, 0.03)
plate("receiver_rib_low", "body_light", 21.6, 32.1, -0.55, -0.43, _SIDE, 0.03)
plate("receiver_weld", "steel_dark", 21.5, 21.75, -1.0, 1.2, _SIDE)                  # 관이 몸통에 붙는 자리
for _i, (_l, _h) in enumerate(((24.9, -0.9), (31.9, -0.85))):
    octa(f"receiver_pin_r_{_i}", "steel_light", "x", (0, _h, _l), 0.24, _SIDE, _SIDE + 0.04)
    octa(f"receiver_pin_l_{_i}", "steel_light", "x", (0, _h, _l), 0.24, -_SIDE - 0.04, -_SIDE)
sym("rear_cap", "steel_dark", 32.4, 32.55, -1.1, 1.75, BODY_W - 0.2)                 # 몸통 뒤끝의 마개 (개머리판이 물리는 자리)
# 오른쪽: 탄피가 나오는 구멍
box("port", "dark", 22.3, 25.3, 0.45, 1.35, _SIDE - 0.01, _SIDE + 0.024)
box("port_lip", "body_light", 25.3, 25.5, 0.4, 1.4, _SIDE - 0.01, _SIDE + 0.05)
# ---- 탄창 삽입구: 얕은 쇠 틀. 뒤에 탄창 멈치(아래로 내민 판)
sym("magwell", "body", 21.9, 24.3, -2.7, -1.19, 1.7)
sym("magwell_lip", "steel_dark", 21.8, 24.4, -2.75, -2.5, 1.8)
sym("magwell_inner", "dark", 22.15, 24.05, -2.77, -2.6, 1.3)
sym("mag_catch", "steel_dark", 24.38, 24.62, -3.5, -2.6, 0.7)
# ---- 방아쇠 뭉치: 몸통 아래에 물린 플라스틱 틀. 방아쇠울, 방아쇠
capped("lower", "poly", 24.3, 31.6, -3.0, -1.18, BODY_W + 0.1, 0.24, bottom=True)
# 방아쇠울: 삽입구 뒤에서 곧게 내려오는 앞대와, 손잡이 앞면까지 가는 밑대. 둘이 만나는 모서리는 둥근 마디로 덮는다
_guard_k = (24.75, -4.97)                                   # 모서리(마디의 가운데)
sym("guard_front", "poly", _guard_k[0] - 0.15, _guard_k[0] + 0.15, _guard_k[1], -2.95, 0.7)
sym("guard_bottom", "poly", _guard_k[0], 28.95, _guard_k[1] - 0.15, _guard_k[1] + 0.15, 0.7)
octa("guard_knee", "poly", "x", (0, _guard_k[1], _guard_k[0]), 0.36, -0.35, 0.35)
curved_trigger(26.7, -2.95)
# 조정간 눈금: 안전(흰색), 단발·연발(붉은색)
_MARK = (BODY_W + 0.1) / 2
plate("selector_mark_0", "white", 27.2, 27.36, -1.8, -1.64, _MARK)
plate("selector_mark_1", "red", 28.32, 28.48, -1.42, -1.26, _MARK)
plate("selector_mark_2", "red", 29.3, 29.46, -1.8, -1.64, _MARK)
# ---- 손잡이: 뒤로 기울어 있다. 몸통 하나에, 같은 기울기의 도톰한 옆면만 덧댄다
_grip = ("x", -15, (0, -3.3, 29.7))
sym("grip_neck", "poly", 28.3, 31.0, -3.7, -3.0, 1.56)
sym("grip", "poly", 28.4, 30.9, -9.3, -3.2, 1.5, rot=_grip)
sym("grip_swell", "poly", 28.65, 30.65, -8.7, -4.5, 1.62, rot=_grip)                # 손바닥이 닿는 옆면
for _i in range(6):
    both(f"grip_line_{_i}", "poly_dark", 28.9, 30.4, -8.4 + _i * 0.7, -8.27 + _i * 0.7, 0.8, 0.825, rot=_grip)
sym("grip_cap", "poly_dark", 28.24, 31.06, -9.58, -9.28, 1.64, rot=_grip)
box("sling_front", "steel", 14.0, 14.5, 0.1, 0.6, -0.8, -0.59)

# ================================================================ 기본 개머리판: 따로 떼어 낸 모델. 개머리판 파츠를 달면 숨긴다
# 고정식: 몸통 뒤끝을 감싸는 목, 곧은 윗대, 뒤로 갈수록 내려가는 아랫대, 그 사이를 메운 판, 고무 어깨받이
group("mp5_stock")
capped("stock_collar", "poly", 32.45, 33.6, -1.3, BODY_TOP + 0.05, BODY_W + 0.1, 0.45)
octa("stock_pin_r", "steel_light", "x", (0, -0.75, 33.0), 0.24, (BODY_W + 0.1) / 2, (BODY_W + 0.1) / 2 + 0.04)
octa("stock_pin_l", "steel_light", "x", (0, -0.75, 33.0), 0.24, -(BODY_W + 0.1) / 2 - 0.04, -(BODY_W + 0.1) / 2)
capped("stock_top", "poly", 33.5, 42.0, 0.3, 1.6, 1.5, 0.3)
_low = ("x", 11, (0, -0.85, 33.5))
sym("stock_low", "poly", 33.5, 42.2, -1.2, -0.5, 1.4, rot=_low)
sym("stock_web", "poly_dark", 33.55, 41.95, -1.05, 0.35, 1.2)
sym("stock_web_low", "poly_dark", 38.2, 41.95, -2.05, -1.0, 1.2)
sym("butt", "poly_dark", 41.8, 42.3, -3.3, 1.7, 1.6)
sym("butt_pad", "rubber", 42.25, 42.6, -3.4, 1.75, 1.7)
for _i in range(8):
    sym(f"butt_rib_{_i}", "dark", 42.58, 42.65, -3.1 + _i * 0.58, -2.92 + _i * 0.58, 1.5)
box("sling_rear", "steel", 40.4, 41.1, 0.7, 1.2, -0.95, -0.74)

# ================================================================ 개머리판 파츠를 끼우는 완충관: 개머리판 파츠를 달았을 때만 보인다
# 개머리판 파츠는 AR 의 완충관에 끼우는 모양이라, 앞끝이 장착점보다 조금 뒤에서 시작하고 가운데가 관이 들어갈 구멍으로 비어 있다.
# 이 총에는 완충관이 없으므로, 몸통 뒤끝에 어댑터(받침판, 조임 너트, 관)를 달아 그 사이를 메운다. 없으면 개머리판이 떠 보인다
group("mp5_stock_adapter")
STOCK_REAR = 32.55                                 # 몸통의 뒤끝
STOCK_MOUNT = STOCK_REAR + 0.75                     # 개머리판 파츠의 장착점 (HK416 의 조임 너트 뒤끝에 해당한다)
sym("adapter_plate", "steel_dark", STOCK_REAR - 0.02, STOCK_REAR + 0.16, -1.3, 1.6, 1.8)
ring("adapter_nut", "steel_dark", STOCK_REAR + 0.14, STOCK_MOUNT, 1.03, 1.03)
ring("adapter_tube", "steel", STOCK_REAR + 0.1, STOCK_REAR + 5.1, 0.85, 0.85)

# ================================================================ 노리쇠: 탄피 구멍으로 보인다
group("mp5_bolt")
BOLT_TRAVEL = 3.0
box("carrier", "steel_light", 22.5, 24.0, 0.55, 1.25, _SIDE - 0.25, _SIDE - 0.01)
box("carrier_cut", "steel_dark", 22.9, 23.5, 0.75, 1.0, _SIDE - 0.012, _SIDE + 0.012)

# ================================================================ 장전손잡이: 관의 왼쪽으로 나와 있다. 쏠 때는 움직이지 않는다.
# 빈 총 재장전에서 뒤로 당겨 위로 돌려 홈에 걸어 두었다가, 탄창을 갈고 나서 쳐서 내린다 (gun/mp5.json 의 slap)
group("mp5_charging_handle")
box("handle_stem", "steel_dark", HANDLE_L - 0.2, HANDLE_L + 0.2, TUBE_H - 0.12, TUBE_H + 0.12, -1.1, -TUBE_R + 0.05)
box("handle", "steel_dark", HANDLE_L - 0.36, HANDLE_L + 0.36, TUBE_H - 0.27, TUBE_H + 0.27, -1.62, -1.05)
box("handle_end", "steel", HANDLE_L - 0.3, HANDLE_L + 0.3, TUBE_H - 0.21, TUBE_H + 0.21, -1.68, -1.6)

# ================================================================ 조정간: 양쪽에 같은 레버. 모델에는 앞을 향한(안전) 자리로 그리고,
# 발사 모드에 따라 GunAnim 이 돌린다 (gun/mp5.json 의 selector: 위가 단발, 뒤가 연발)
group("mp5_selector")
SELECTOR_H, SELECTOR_L = -1.7, 28.4
_X = (BODY_W + 0.1) / 2
octa("selector_axis_r", "steel", "x", (0, SELECTOR_H, SELECTOR_L), 0.3, _X, _X + 0.16)
octa("selector_axis_l", "steel", "x", (0, SELECTOR_H, SELECTOR_L), 0.3, -_X - 0.16, -_X)
box("selector_lever_r", "steel_dark", SELECTOR_L - 1.05, SELECTOR_L + 0.15, SELECTOR_H - 0.15, SELECTOR_H + 0.15, _X + 0.1, _X + 0.32)
box("selector_lever_l", "steel_dark", SELECTOR_L - 1.05, SELECTOR_L + 0.15, SELECTOR_H - 0.15, SELECTOR_H + 0.15, -_X - 0.32, -_X - 0.1)

# ================================================================ 탄창: 가는 쇠 탄창 30발. 아래로 갈수록 앞으로 굽고,
# 옆면에 보강 줄이 길게 눌려 있다. 삽입구가 얕아서 거의 다 드러난다
MAG_L, MAG_H = 23.1, -2.7          # 탄창의 가운데, 삽입구의 아랫면
MAG_D, MAG_W = 2.0, 1.2
_f, _b = MAG_L - MAG_D / 2, MAG_L + MAG_D / 2


def mag_part(tag, L, top, bottom, rot=None):
    """탄창의 한 마디: 몸통, 옆면에 길게 눌린 보강 줄(앞변은 밝고 뒷변은 그늘진다), 앞뒤의 등."""
    half = MAG_W / 2
    sym(f"mag_{tag}", "mag", L - MAG_D / 2, L + MAG_D / 2, bottom, top, MAG_W, rot=rot)
    sym(f"mag_{tag}_front", "mag_shade", L - MAG_D / 2 - 0.05, L - MAG_D / 2 + 0.2, bottom + 0.02, top - 0.02, MAG_W * 0.6, rot=rot)
    sym(f"mag_{tag}_back", "mag_shade", L + MAG_D / 2 - 0.2, L + MAG_D / 2 + 0.05, bottom + 0.02, top - 0.02, MAG_W * 0.6, rot=rot)
    both(f"mag_{tag}_rib", "mag_rib", L - 0.4, L + 0.4, bottom + 0.02, top - 0.02, half - 0.01, half + 0.04, rot=rot)
    both(f"mag_{tag}_rib_hi", "mag_light", L - 0.4, L - 0.3, bottom + 0.02, top - 0.02, half + 0.03, half + 0.052, rot=rot)
    both(f"mag_{tag}_rib_lo", "mag_shade", L + 0.3, L + 0.4, bottom + 0.02, top - 0.02, half + 0.03, half + 0.052, rot=rot)


def magazine(tag, segments):
    """탄창 하나. segments = 삽입구 아래로 이어지는 마디들 (길이, 그 마디까지 앞으로 기운 각도)."""
    sym(f"{tag}top", "mag", _f + 0.08, _b - 0.08, MAG_H - 0.1, -1.5, MAG_W - 0.1)
    both(f"{tag}lip", "mag_shade", _f + 0.3, _b - 0.2, -1.52, -1.36, 0.26, MAG_W / 2 - 0.05)
    sym(f"{tag}round", "brass", _f + 0.55, _b - 0.3, -1.6, -1.42, 0.42)
    sym(f"{tag}round_tip", "copper", _f + 0.2, _f + 0.6, -1.58, -1.44, 0.34)
    joint = (0, MAG_H + 0.2, MAG_L)
    for k, (length, angle) in enumerate(segments):
        rot = ("x", angle, joint)
        mag_part(f"{tag}{k}", joint[2], joint[1] + (0.25 if k else 0.0), joint[1] - length, rot=rot)
        if k == len(segments) - 1:
            base = joint[1] - length
            sym(f"mag_{tag}floor", "steel_dark", joint[2] - MAG_D / 2 - 0.12, joint[2] + MAG_D / 2 + 0.12, base - 0.3, base + 0.04,
                MAG_W + 0.16, rot=rot)
        joint = (0, joint[1] - length * math.cos(math.radians(angle)), joint[2] - length * math.sin(math.radians(angle)))


group("mp5_magazine")
magazine("", ((2.5, 0), (2.3, 7), (2.3, 14)))

# ================================================================ 대용량 탄창: 한 마디 더 길고 더 굽는다
# 탄창 파츠(대용량 탄창 (SMG))를 달면 기본 탄창 대신 이것이 보인다. 소총용 대용량 탄창은 이 총에 맞지 않는다 (MagazineItem.fits)
group("mp5_ext_magazine")
magazine("ext_", ((2.5, 0), (2.3, 6), (2.3, 12), (2.6, 19)))

# ================================================================ 기계식 조준기: 앞은 둥근 테 안의 기둥 (가늠쇠 받침 위),
# 뒤는 몸통 뒤쪽의 돌림식 가늠자 (양옆의 귀 사이에 구멍 난 원통)
group("mp5_iron_sights")
FRONT_L = 14.0
sym("front_base", "body", FRONT_L - 0.4, FRONT_L + 0.4, BODY_TOP - 0.02, BODY_TOP + 0.3, 0.9)
sym("front_post", "steel_light", FRONT_L - 0.05, FRONT_L + 0.05, BODY_TOP + 0.25, SIGHT_H, 0.09)
g.HC = SIGHT_H
ring("front_hood", "body", FRONT_L - 0.4, FRONT_L + 0.4, 0.56, 0.1)                  # 가늠쇠를 감싼 둥근 테
g.HC = 0.0
SIGHT_L = 31.0
PEEP_R = 0.3
sym("rear_base", "body", SIGHT_L - 0.7, SIGHT_L + 0.7, BODY_TOP - 0.02, BODY_TOP + 0.28, 1.3)
both("rear_ear", "body", SIGHT_L - 0.55, SIGHT_L + 0.55, BODY_TOP + 0.25, SIGHT_H + 0.25, 0.5, 0.66)
octa("rear_drum", "steel_dark", "H", (0, 0, SIGHT_L), 0.8, BODY_TOP + 0.26, SIGHT_H - PEEP_R + 0.04)
g.HC = SIGHT_H
ring("rear_peep", "steel_dark", SIGHT_L - 0.08, SIGHT_L + 0.08, PEEP_R, 0.09)
g.HC = 0.0

# ================================================================ 레일: 조준기 파츠를 달았을 때만 보인다 (몸통 윗면을 무는 받침 위의 레일)
group("mp5_rail")
sym("rail_claw_front", "steel_dark", 22.3, 23.0, 1.3, BODY_TOP + 0.1, BODY_W + 0.12)
sym("rail_claw_rear", "steel_dark", 28.4, 29.1, 1.3, BODY_TOP + 0.1, BODY_W + 0.12)
sym("rail_base", "steel", 22.2, 29.2, BODY_TOP - 0.02, BODY_TOP + 0.2, 1.1)
for _i in range(12):
    sym(f"rail_{_i}", "steel_light", 22.35 + _i * 0.58, 22.69 + _i * 0.58, BODY_TOP + 0.18, RAIL_TOP, 1.2)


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
    tex.save(os.path.join(RES, "textures", "item", "mp5.png"))
    bounds = GROUPS + [(None, len(every))]
    for (name, start), (_, end) in zip(bounds, bounds[1:]):
        g.elements[:] = every[start:end]
        dump(g.model(pos, [0, 0, 0], copy.deepcopy(display), "mp5"), "models", "item", name + ".json", indent=None)
        print(name, end - start, "elements")
    g.elements[:] = every
    # 같은 평면에 겹친 면(깜빡임의 원인)을 찾아 살짝 물린다. 한 총을 이루는 모델들을 함께 본다
    import check_coplanar
    check_coplanar.fix([name for name, _ in GROUPS])

    # ---- 아이템 모델: 1인칭은 레이어 순서가 gun/mp5.json 의 anim.layers 와 같아야 한다 (GunAnim 이 번호로 찾는다)
    def model(name):
        return {"type": "minecraft:model", "model": "ballistic:item/" + name}

    def has(component, on_true, on_false):
        return {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:" + component,
                "on_true": on_true, "on_false": on_false}

    EMPTY = {"type": "minecraft:empty"}

    def extras(side=""):
        """조준기 파츠를 달면 기계식 조준기를 숨기고 레일을 보인다. 개머리판 파츠를 달면 기본 개머리판을 숨기고 완충관을 보인다."""
        return [has("sight", EMPTY, model(f"mp5{side}_iron_sights")), has("sight", model(f"mp5{side}_rail"), EMPTY),
                has("stock", EMPTY, model(f"mp5{side}_stock")), has("stock", model(f"mp5{side}_stock_adapter"), EMPTY)]

    def parts(side=""):                            # 탄창 파츠를 달면 전용의 긴 탄창으로 바꿔 그린다
        return [model(f"mp5{side}"), model(f"mp5{side}_bolt"), model(f"mp5{side}_charging_handle"),
                has("magazine", model(f"mp5{side}_ext_magazine"), model(f"mp5{side}_magazine")), model(f"mp5{side}_selector")]

    first_person = parts() + [model("hk416_casing")] * 4 + [model("hk416_muzzle_flash")] + extras()
    normal = {"type": "minecraft:select", "property": "minecraft:display_context",
              "cases": [{"when": ["firstperson_righthand", "firstperson_lefthand"],
                         "model": {"type": "minecraft:composite", "models": first_person}}],
              "fallback": {"type": "minecraft:composite", "models": parts() + extras()}}
    showcase = {"type": "minecraft:composite", "models": parts("_side") + extras("_side")}
    dump({"model": has("showcase", showcase, normal)}, "items", "mp5.json")

    # ---- 기준점 데이터: HK416 의 것을 바탕으로 (배치와 오른손의 자리가 같다) 다른 것만 바꾼다
    P = g.P
    refs["aim"] = {"sight_point": P(0, SIGHT_H, SIGHT_L), "eye_distance": refs["aim"]["eye_distance"], "fov_scale": 0.8}
    refs["muzzle"] = P(0, 0, MUZZLE_L)
    refs["ejection_port"] = {"position": P(_SIDE + 0.15, 0.9, 23.8), "direction": [1.0, 0.35, 0.25]}
    # 조정간: 모델에는 앞을 향해 그려져 있다. 위로 90도가 단발, 뒤로 180도가 연발. 엄지로 돌린다
    refs["selector"] = {"pivot": P(0, SELECTOR_H, SELECTOR_L), "auto": 180, "semi": 90}
    refs["anim"] = {"layers": ["body", "bolt", "charging_handle", "magazine", "selector", "casing", "casing", "casing", "casing",
                               "muzzle_flash"],
                    "bolt_travel": BOLT_TRAVEL, "muzzle": P(0, 0, MUZZLE_L),
                    "casing_center": refs["anim"]["casing_center"],        # 탄피 모델(hk416_casing)이 놓인 자리
                    "eject_position": P(_SIDE + 0.05, 0.9, 23.8)}
    refs.pop("parts", None)
    refs.pop("reload", None)
    # 재장전: 탄이 남았으면 HK416 처럼 탄창만 간다. 빈 총이면 장전손잡이를 당겨 홈에 걸고, 탄창을 갈고, 손잡이를 쳐서 내린다.
    # travel = 손잡이를 당기는 거리, axis = 손잡이가 도는 축(관의 축; x, y), lift = 홈에 걸 때 위로 도는 각도,
    # hand = 손잡이가 앞에 있을 때 그것을 쥔 왼손의 자리
    refs["slap"] = {"travel": HANDLE_TRAVEL, "axis": P(0, TUBE_H, 0)[:2], "lift": 38,
                    "hand": [round(v, 3) for v in (P(-1.3, TUBE_H, HANDLE_L)[0] - 1.4, P(0, TUBE_H, 0)[1] - 1.7,
                                                   P(0, 0, HANDLE_L)[2] - 0.3)]}
    # 탄창의 자리가 HK416 과 다르다 (HK416: 삽입구의 아랫면 H -4.4, 가운데 L 21.9)
    refs["reload_offset"] = [0.0, round(MAG_H + 4.4, 3), round(MAG_L - 21.9, 3)]
    refs["own_magazine"] = True                    # 탄창 파츠를 달아도 파츠의 모델을 붙이지 않는다 (위의 parts 가 그린다)
    # 받치는 손: 총열덮개 아래 (HK416 은 L 11.5)
    _left = refs["hands"]["left"]
    _shift = (0.0, 0.0, HAND_L - 11.5)
    _left["hand_center"] = [round(v + d, 3) for v, d in zip(_left["hand_center"], _shift)]
    if "box" in _left:
        for _key in ("from", "to"):
            _left["box"][_key] = [round(v + d, 3) for v, d in zip(_left["box"][_key], _shift)]
    # 조준기는 몸통 위의 레일에, 총구 파츠는 총열 끝의 돌기에, 손잡이는 총열덮개 아랫레일에, 개머리판은 완충관 어댑터에 단다
    refs["mounts"] = {"sight": P(0, RAIL_TOP, 25.7), "muzzle": P(0, 0, MUZZLE_L + 1.1), "grip": P(0, -1.86, 18.0),
                      "stock": P(0, 0, STOCK_MOUNT)}
    refs.pop("mount_rotations", None)
    refs["_comment"] = "좌표는 모델 단위(1/16 블록). blockbench/gen_mp5.py 가 만든다. 배치와 오른손의 자리는 HK416 과 같다."
    dump(refs, "gun", "mp5.json")

    # ---- 대용량 탄창 (SMG) 아이템: 인벤토리에서 보이는 모델. 이 총의 긴 탄창을 그대로 쓰되, 소총용 대용량 탄창(ext_magazine)의
    # 자리로 옮겨서 그 배치(display)를 같이 쓴다. 총에 끼웠을 때의 모습은 위의 mp5_ext_magazine 이 그린다 (own_magazine)
    def span(elements):
        return ([min(e["from"][i] for e in elements) for i in range(3)], [max(e["to"][i] for e in elements) for i in range(3)])

    with open(os.path.join(RES, "models", "item", "ext_magazine.json"), encoding="utf-8") as f:
        rifle = json.load(f)
    with open(os.path.join(RES, "models", "item", "mp5_ext_magazine.json"), encoding="utf-8") as f:
        item = json.load(f)
    (a0, a1), (b0, b1) = span(rifle["elements"]), span(item["elements"])
    move = [(a0[i] + a1[i]) / 2 - (b0[i] + b1[i]) / 2 for i in range(3)]
    for e in item["elements"]:
        for key in ("from", "to"):
            e[key] = [round(v + d, 4) for v, d in zip(e[key], move)]
        if "rotation" in e:
            e["rotation"]["origin"] = [round(v + d, 4) for v, d in zip(e["rotation"]["origin"], move)]
    item["display"] = copy.deepcopy(rifle["display"])
    dump(item, "models", "item", "ext_magazine_smg.json", indent=None)
    dump({"model": model("ext_magazine_smg")}, "items", "ext_magazine_smg.json")
    top = P(0, MAG_H, MAG_L)
    dump({"_comment": "좌표는 파츠 모델(models/item/ext_magazine_smg.json) 기준, 모델 단위(1/16 블록). blockbench/gen_mp5.py 가 만든다.",
          "slot": "magazine", "mount": [round(v + d, 3) for v, d in zip(top, move)]}, "part", "ext_magazine_smg.json")
    print("texture", g.TEX, "sight", refs["aim"]["sight_point"], "mounts", refs["mounts"], "slap", refs["slap"])
