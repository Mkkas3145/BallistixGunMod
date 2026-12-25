"""FN SCAR-L 모델 생성기.

실행:  python gen_scar.py   (그다음 python gui_fit.py 로 인벤토리 아이콘 배치를 다시 계산한다)
결과:  models/item/scar.json              몸통 (총열, 통짜 윗몸과 레일, 아랫몸, 손잡이, 접이식 개머리판)
       models/item/scar_bolt.json         노리쇠뭉치와 왼쪽의 장전손잡이 (쏠 때 같이 뒤로 움직인다)
       models/item/scar_selector.json     조정간 (발사 모드에 따라 돈다)
       models/item/scar_magazine.json     탄창 (FN 의 강철 탄창. 자리와 축은 HK416 의 탄창과 같다)
       models/item/scar_iron_sights.json  접이식 기계식 조준기 (조준기 파츠를 달면 숨긴다)
       textures/item/scar.png, items/scar.json, gun/scar.json

좌표계와 도구는 gen_red_dot.py 와 같다: (x, H, L) = (좌우, 높이, 길이). 총열 축이 H = 0, 총구 끝이 L = 0, 뒤로 갈수록 L 이 커진다.
HK416 과 같은 좌표계라서 손의 자리, 탄창 삽입구, 조준선의 높이, 레일의 높이를 HK416 과 맞춰 두었다. 그래서 재장전·둘러보기 모션과
탄피·총구 화염을 그대로 같이 쓴다 (모션의 수치가 HK416 기준이다):
 - 총구 끝: L = 0,  윗레일의 윗면: H 2.1,  조준선: H 3.6
 - 탄창 삽입구: L 19.5~24.2, 아랫면 H -4.4.  탄창이 도는 축: (H -4.4, L 21.9)
 - 권총손잡이: L 28.5~31 부근, 받치는 손: 아랫레일 L 11.5 부근 (아랫면 H -1.95)
파츠는 조준기, 총구, 손잡이, 탄창, 개머리판을 달 수 있다. 개머리판 파츠를 달면 기본 접이식 개머리판(scar_stock)이 숨겨진다.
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
    "fde":         ((172, 148, 110, 255), 10),   # 모래색 알루미늄: 윗몸, 레일
    "fde_dark":    ((142, 120, 88, 255), 8),
    "poly":        ((156, 133, 98, 255), 12),    # 모래색 플라스틱: 아랫몸, 손잡이, 개머리판
    "poly_dark":   ((124, 104, 76, 255), 9),
    "steel":       ((46, 48, 53, 255), 9),       # 검은 쇠: 총열, 가스 블록, 조준기
    "steel_dark":  ((32, 33, 37, 255), 7),       # 조작부
    "steel_light": ((88, 90, 96, 255), 8),       # 닳은 쇠: 노리쇠
    "rubber":      ((26, 26, 28, 255), 5),       # 어깨받이의 고무
    "mag":         ((66, 68, 73, 255), 9),       # 탄창의 회색 강철
    "mag_dark":    ((44, 46, 50, 255), 7),
    "brass":       ((196, 160, 74, 255), 6),     # 탄피
    "copper":      ((176, 104, 62, 255), 5),     # 탄두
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


SIGHT_H = 3.6                      # 조준선의 높이 (HK416 과 같다)
RAIL_TOP = 2.1                     # 윗레일의 윗면 (HK416 과 같다)
UPPER_W, LOWER_W = 2.1, 2.2        # 윗몸과 아랫몸의 폭
_SIDE = UPPER_W / 2                # 윗몸 옆면의 자리
_LOW = LOWER_W / 2                 # 아랫몸 옆면의 자리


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
group("scar")
# ---- 총구: 세 갈래 소염기. 앞끝이 조금 가늘고, 밑동에는 조이는 너트가 있다
ring("fh_tip", "steel_dark", -0.3, 0.06, 0.44, 0.22)
ring("fh", "steel_dark", 0.0, 1.5, 0.5, 0.27)
ring("bore", "dark", -0.28, -0.1, 0.22, 0.22)
for _i, (_x0, _x1, _h0, _h1) in enumerate(((-0.07, 0.07, 0.3, 0.52), (0.3, 0.52, -0.07, 0.07), (-0.52, -0.3, -0.07, 0.07))):
    box(f"fh_slot_{_i}", "dark", 0.2, 1.1, _h0, _h1, _x0, _x1)                 # 위와 양옆의 긴 틈
ring("fh_ring", "steel", 1.2, 1.36, 0.53, 0.08)
ring("fh_base", "steel", 1.45, 1.95, 0.57, 0.2)
ring("fh_washer", "steel_light", 1.93, 2.03, 0.5, 0.12)
# ---- 총열: 앞은 가늘고 가스 블록 뒤는 굵다
ring("barrel", "steel", 1.95, 5.7, 0.4, 0.4)
ring("barrel_step", "steel", 4.5, 5.7, 0.46, 0.12)
ring("barrel_rear", "steel", 7.4, 8.3, 0.5, 0.5)
# ---- 가스 블록: 총열을 감싸고 위로 솟아 있다. 앞에는 가스 조절 손잡이, 아래에는 대검을 거는 턱. 위에 접이식 가늠쇠가 선다
capped("gas_block", "steel", 5.6, 7.5, -0.62, 1.55, 1.02, 0.24)
capped("gas_block_belly", "steel", 5.75, 7.35, -0.76, -0.5, 0.8, 0.14, bottom=True)
sym("gas_block_lug", "steel_dark", 6.0, 6.9, -1.12, -0.74, 0.36)
sym("gas_block_top", "steel", 5.85, 7.25, 1.55, 1.92, 0.8)                     # 가늠쇠가 서는 받침
sym("gas_block_bridge", "steel", 7.45, 8.1, 0.5, 1.5, 0.7)                     # 가스 블록에서 윗몸으로 이어지는 관
g.HC = 0.98
ring("gas_regulator", "steel_dark", 5.1, 5.65, 0.36, 0.36)                     # 가스 조절 손잡이
for _i in range(3):
    ring(f"gas_regulator_groove_{_i}", "dark", 5.18 + _i * 0.14, 5.23 + _i * 0.14, 0.364, 0.04)
ring("gas_regulator_tip", "steel_light", 4.95, 5.12, 0.22, 0.22)
g.HC = 0.0
octa("gas_block_pin_0", "steel_light", "x", (0, -0.25, 6.2), 0.16, -0.54, 0.54)
octa("gas_block_pin_1", "steel_light", "x", (0, -0.25, 6.95), 0.16, -0.54, 0.54)
# ---- 윗몸: 앞에서 뒤까지 한 덩어리인 알루미늄 압출재. 윗모서리가 크게 깎여 있고, 앞쪽(총열덮개 부분)은 아랫모서리도 깎여 있다
capped("upper", "fde", 8.2, 31.2, -0.9, 1.76, UPPER_W, 0.4)
capped("upper_belly", "fde", 8.2, 19.45, -1.2, -0.88, UPPER_W, 0.22, bottom=True)
sym("upper_floor", "fde", 19.4, 31.2, -1.2, -0.88, UPPER_W)
sym("upper_nose", "fde_dark", 7.9, 8.25, -0.85, 1.3, UPPER_W - 0.44)            # 앞끝의 테
sym("upper_nose_top", "fde_dark", 8.0, 8.25, 1.25, 1.7, 1.0)
ring("barrel_nut", "steel", 7.95, 8.5, 0.62, 0.2)
# 윗레일: 앞끝에서 뒤끝까지 이어진다
sym("rail_top_base", "fde_dark", 8.3, 31.0, 1.74, 1.9, 1.1)
for _i in range(41):
    sym(f"rail_top_{_i}", "fde", 8.45 + _i * 0.55, 8.77 + _i * 0.55, 1.9, RAIL_TOP, 1.2)
# 옆레일과 아랫레일: 앞쪽에만 있다
both("rail_side_base", "fde_dark", 8.6, 14.5, 0.05, 0.65, _SIDE - 0.01, _SIDE + 0.1)
for _i in range(10):
    both(f"rail_side_{_i}", "fde", 8.75 + _i * 0.58, 9.07 + _i * 0.58, -0.02, 0.72, _SIDE + 0.1, _SIDE + 0.24)
sym("rail_bottom_base", "fde_dark", 8.5, 16.4, -1.72, -1.18, 1.1)
for _i in range(14):
    sym(f"rail_bottom_{_i}", "fde", 8.65 + _i * 0.55, 8.97 + _i * 0.55, -1.95, -1.72, 1.2)
# 옆면의 생김새: 앞쪽 위의 바람구멍, 장전손잡이가 다니는 긴 홈(양쪽), 총열을 무는 나사 여섯,
# 뒤쪽의 얕게 파인 넓은 판과 그 테두리
for _i in range(3):
    plate(f"vent_{_i}", "dark", 9.3 + _i * 1.8, 10.5 + _i * 1.8, 1.0, 1.26, _SIDE)
plate("handle_slot", "dark", 14.9, 21.3, 0.72, 1.04, _SIDE)
plate("handle_slot_lip", "fde_dark", 14.8, 21.4, 0.62, 0.72, _SIDE, 0.03)
for _i in range(3):
    for _j, _h in enumerate((-0.45, 0.25)):
        octa(f"screw_r_{_i}_{_j}", "steel", "x", (0, _h, 15.6 + _i * 1.3), 0.17, _SIDE, _SIDE + 0.035)
        octa(f"screw_l_{_i}_{_j}", "steel", "x", (0, _h, 15.6 + _i * 1.3), 0.17, -_SIDE - 0.035, -_SIDE)
box("panel_l", "fde_dark", 22.2, 30.4, -0.55, 0.45, -_SIDE - 0.012, -_SIDE + 0.01)          # 왼쪽: 글자가 새겨진 판
for _i, (_l0, _l1) in enumerate(((23.0, 23.5), (23.7, 24.9), (25.2, 26.0))):
    box(f"marking_{_i}", "white", _l0, _l1, 0.1, 0.2, -_SIDE - 0.02, -_SIDE - 0.01)
box("marking_small", "white", 23.0, 25.4, -0.25, -0.18, -_SIDE - 0.02, -_SIDE - 0.01)
box("panel_r", "fde_dark", 24.6, 30.4, -0.55, 0.45, _SIDE - 0.01, _SIDE + 0.012)
plate("upper_seam", "fde_dark", 19.5, 31.0, -0.92, -0.86, _SIDE)                # 윗몸과 아랫몸이 만나는 선
# 오른쪽: 탄피가 나오는 구멍과 그 뒤의 탄피 받이 (비스듬히 튀어나온 턱)
box("port", "dark", 19.6, 23.25, -0.4, 0.55, _SIDE - 0.01, _SIDE + 0.014)
box("port_lip", "fde_dark", 19.5, 23.3, 0.55, 0.64, _SIDE - 0.01, _SIDE + 0.03)
box("deflector", "fde_dark", 23.3, 24.25, -0.4, 0.6, _SIDE - 0.01, _SIDE + 0.24)
box("deflector_step", "fde_dark", 22.95, 23.32, -0.3, 0.5, _SIDE - 0.01, _SIDE + 0.12)
# 윗몸과 아랫몸을 묶는 핀, 뒤끝의 마개
for _i, _l in enumerate((19.95, 30.3)):
    octa(f"pin_r_{_i}", "steel", "x", (0, -1.05, _l), 0.2, _LOW, _LOW + 0.04)
    octa(f"pin_l_{_i}", "steel", "x", (0, -1.05, _l), 0.2, -_LOW - 0.04, -_LOW)
sym("rear_plate", "fde_dark", 31.15, 31.6, -1.2, 1.7, UPPER_W - 0.1)
g.HC = 0.2
ring("rear_plate_plug", "steel", 31.58, 31.67, 0.4, 0.4)
g.HC = 0.0
# ---- 아랫몸: 플라스틱. 앞은 탄창 삽입구, 뒤는 방아쇠 뭉치
capped("lower", "poly", 24.1, 31.0, -3.0, -1.18, LOWER_W, 0.24, bottom=True)
sym("magwell", "poly", 19.5, 24.2, -4.4, -1.19, LOWER_W + 0.1)
sym("magwell_flare", "poly_dark", 19.4, 24.3, -4.45, -4.02, LOWER_W + 0.3)
sym("magwell_inner", "dark", 19.8, 23.95, -4.47, -4.3, 1.6)
sym("magwell_front", "poly", 18.95, 19.9, -4.3, -1.3, LOWER_W - 0.3, rot=("x", 9, (0, -1.3, 19.5)))       # 앞면이 앞으로 기울어 있다
for _i in range(3):                # 삽입구 옆면의 세로 홈
    plate(f"magwell_groove_{_i}", "poly_dark", 20.5 + _i * 1.0, 20.75 + _i * 1.0, -3.8, -2.0, _LOW + 0.05)
plate("lower_panel", "poly_dark", 25.6, 30.6, -2.7, -2.1, _LOW)                # 방아쇠 뭉치 옆의 얕은 홈
box("mag_release", "steel_dark", 24.55, 25.4, -2.4, -1.6, _LOW - 0.01, _LOW + 0.16)         # 오른쪽: 탄창 멈치 단추
box("mag_release_fence", "poly_dark", 24.4, 25.55, -2.6, -2.42, _LOW - 0.01, _LOW + 0.2)
box("bolt_catch", "steel_dark", 24.35, 25.0, -2.0, -1.2, -_LOW - 0.16, -_LOW + 0.01)        # 왼쪽: 노리쇠 멈치
box("bolt_catch_paddle", "steel_dark", 24.3, 25.05, -1.4, -1.0, -_LOW - 0.26, -_LOW - 0.1)
for _i, (_l, _h) in enumerate(((28.2, -1.24), (29.2, -1.7))):                  # 조정간 눈금: 단발(위), 연발(뒤)
    plate(f"selector_mark_{_i}", "white", _l - 0.08, _l + 0.08, _h - 0.05, _h + 0.05, _LOW)
# ---- 방아쇠울과 방아쇠: 방아쇠울은 앞이 비스듬히 올라간다
# 방아쇠울: 삽입구 뒤 아랫모서리에서 비스듬히 내려오는 앞대와, 손잡이 앞면까지 가는 밑대. 둘이 만나는 모서리는 둥근 마디로 덮는다
# (기울인 대의 잘린 끝과 곧은 대를 그냥 맞대면 모서리가 어긋나 계단처럼 보인다)
_guard_a, _guard_k = (24.15, -4.25), (25.2, -4.97)        # 앞대가 시작하는 곳, 모서리(마디의 가운데)
_guard_angle = math.degrees(math.atan2(_guard_a[1] - _guard_k[1], _guard_k[0] - _guard_a[0]))
_guard_length = math.hypot(_guard_k[0] - _guard_a[0], _guard_k[1] - _guard_a[1])
sym("guard_front", "poly", _guard_a[0] - 0.3, _guard_a[0] + _guard_length, _guard_a[1] - 0.15, _guard_a[1] + 0.15, 0.7,
    rot=("x", _guard_angle, (0, _guard_a[1], _guard_a[0])))
sym("guard_bottom", "poly", _guard_k[0], 28.95, _guard_k[1] - 0.15, _guard_k[1] + 0.15, 0.7)
octa("guard_knee", "poly", "x", (0, _guard_k[1], _guard_k[0]), 0.36, -0.35, 0.35)
curved_trigger(26.7, -2.95)
# ---- 권총손잡이: 뒤로 기울어 있다. 몸통 하나에, 같은 기울기의 도톰한 옆면만 덧댄다.
# (등을 몸통과 다른 각도로 눕혀 덧대면 옆에서 판 두 장이 어긋나 겹친 것처럼 보이고, 손가락 턱이나 얇은 띠를 따로 붙이면
#  그 끝이 턱으로 남는다)
_grip = ("x", -15, (0, -3.3, 29.7))
sym("grip_neck", "poly", 28.3, 31.0, -3.7, -3.0, 1.56)
sym("grip", "poly", 28.4, 30.9, -9.3, -3.2, 1.5, rot=_grip)
sym("grip_swell", "poly", 28.65, 30.65, -8.7, -4.5, 1.62, rot=_grip)                # 손바닥이 닿는 옆면
for _i in range(6):
    both(f"grip_line_{_i}", "poly_dark", 28.9, 30.4, -8.4 + _i * 0.7, -8.27 + _i * 0.7, 0.8, 0.825, rot=_grip)
sym("grip_cap", "poly_dark", 28.24, 31.06, -9.58, -9.28, 1.64, rot=_grip)
box("sling_front", "steel", 15.3, 16.0, -1.05, -0.6, -_SIDE - 0.2, -_SIDE + 0.01)

# ================================================================ 기본 개머리판: 따로 떼어 낸 모델. 개머리판 파츠를 달면 숨긴다
# 접이식: 경첩 뭉치, 위의 굵은 대, 그 위에 떠 있는 뺨받침, 고무 어깨받이, 아래로 내려가는 빗대
group("scar_stock")
sym("hinge", "poly_dark", 31.55, 32.5, -1.3, 1.62, 1.9)
octa("hinge_pin", "steel", "H", (0.7, 0, 32.0), 0.26, -1.36, 1.68)
sym("hinge_latch", "steel_dark", 31.75, 32.35, -1.52, -1.28, 0.8)
plate("hinge_groove", "dark", 32.48, 32.56, -1.2, 1.5, 0.95 - 0.14)
capped("stock_tube", "poly", 32.4, 40.6, -0.35, 1.0, 1.6, 0.26, bottom=True)
for _i in range(5):                # 대 옆면의 가로 골
    plate(f"stock_rib_{_i}", "poly_dark", 33.0 + _i * 0.55, 33.2 + _i * 0.55, -0.15, 0.8, 0.8)
plate("stock_button", "steel_dark", 36.4, 37.1, 0.1, 0.6, 0.8, 0.07)           # 길이를 조절하는 단추
for _i in range(4):                # 길이 조절 구멍
    plate(f"stock_hole_{_i}", "dark", 37.6 + _i * 0.65, 37.88 + _i * 0.65, 0.22, 0.5, 0.8)
# 뺨받침: 두 기둥 위에 올라앉아 있다 (높이를 바꿀 수 있다)
for _i, _l in enumerate((34.2, 38.0)):
    sym(f"cheek_post_{_i}", "poly_dark", _l, _l + 0.7, 0.98, 1.2, 1.1)
capped("stock_cheek", "poly", 33.3, 39.3, 1.16, 1.9, 1.6, 0.34)
plate("stock_cheek_line", "poly_dark", 33.6, 39.0, 1.2, 1.27, 0.8)
plate("cheek_button", "steel_dark", 35.8, 36.3, 1.35, 1.6, 0.8, 0.05)
# 빗대: 가운데에 긴 구멍이 뚫린 것처럼 어두운 홈
_strut = ("x", 20, (0, -0.9, 32.5))
sym("stock_strut", "poly", 32.5, 41.0, -1.5, -0.7, 1.3, rot=_strut)
both("strut_slot", "dark", 34.0, 39.2, -1.25, -0.95, 0.64, 0.662, rot=_strut)
# 어깨받이: 위는 조금 앞으로, 아래 끝은 앞으로 휘어 있다. 뒷면은 줄무늬 고무
sym("butt", "poly_dark", 39.9, 41.2, -3.6, 1.0, 1.7)
sym("butt_top", "poly_dark", 39.8, 41.0, 0.7, 1.55, 1.66, rot=("x", -14, (0, 0.8, 40.8)))
sym("butt_toe", "poly_dark", 39.5, 40.8, -4.5, -3.4, 1.66, rot=("x", 16, (0, -3.5, 40.8)))
plate("butt_line", "dark", 40.0, 40.08, -3.4, 0.9, 0.85)
sym("butt_pad", "rubber", 41.15, 41.42, -3.5, 0.9, 1.6)
for _i in range(9):
    sym(f"butt_rib_{_i}", "dark", 41.4, 41.47, -3.3 + _i * 0.48, -3.12 + _i * 0.48, 1.5)
box("sling_rear", "steel", 39.0, 39.8, 0.2, 0.8, -0.98, -0.78)
box("sling_rear_gap", "dark", 39.15, 39.65, 0.32, 0.68, -0.99, -0.97)

# ================================================================ 개머리판 파츠를 끼우는 완충관: 개머리판 파츠를 달았을 때만 보인다
# 개머리판 파츠는 AR 의 완충관에 끼우는 모양이라, 앞끝이 장착점보다 조금 뒤에서 시작하고 가운데가 관이 들어갈 구멍으로 비어 있다.
# 이 총에는 완충관이 없으므로, 몸통 뒤끝에 어댑터(받침판, 조임 너트, 관)를 달아 그 사이를 메운다. 없으면 개머리판이 떠 보인다
group("scar_stock_adapter")
STOCK_REAR = 31.6                                 # 몸통의 뒤끝
STOCK_MOUNT = STOCK_REAR + 0.75                     # 개머리판 파츠의 장착점 (HK416 의 조임 너트 뒤끝에 해당한다)
sym("adapter_plate", "steel_dark", STOCK_REAR - 0.02, STOCK_REAR + 0.16, -1.3, 1.1, 1.9)
ring("adapter_nut", "steel_dark", STOCK_REAR + 0.14, STOCK_MOUNT, 1.03, 1.03)
ring("adapter_tube", "steel", STOCK_REAR + 0.1, STOCK_REAR + 5.1, 0.85, 0.85)

# ================================================================ 노리쇠뭉치: 구멍으로 보이는 뭉치와, 왼쪽 홈으로 나온 장전손잡이
# 장전손잡이가 노리쇠에 바로 꽂혀 있어서 쏠 때 같이 앞뒤로 움직인다
group("scar_bolt")
BOLT_TRAVEL = 3.0
box("carrier", "steel_light", 19.8, 21.3, -0.2, 0.4, _SIDE - 0.3, _SIDE + 0.02)
box("carrier_cut", "steel_dark", 20.2, 20.9, 0.0, 0.2, _SIDE + 0.02, _SIDE + 0.03)
box("handle_stem", "steel_dark", 15.2, 15.9, 0.76, 1.0, -_SIDE - 0.3, -_SIDE + 0.05)
octa("handle", "steel_dark", "x", (0, 0.88, 15.55), 0.36, -_SIDE - 0.95, -_SIDE - 0.3)
for _i in range(3):
    octa(f"handle_groove_{_i}", "dark", "x", (0, 0.88, 15.55), 0.365, -_SIDE - 0.85 + _i * 0.2, -_SIDE - 0.79 + _i * 0.2)
octa("handle_tip", "steel", "x", (0, 0.88, 15.55), 0.28, -_SIDE - 1.02, -_SIDE - 0.95)

# ================================================================ 조정간: 양쪽에 같은 레버. 모델에는 앞을 향한(안전) 자리로 그리고,
# 발사 모드에 따라 GunAnim 이 돌린다 (gun/scar.json 의 selector: 위가 단발, 뒤가 연발)
group("scar_selector")
SELECTOR_H, SELECTOR_L = -1.7, 28.2
octa("selector_axis_r", "steel", "x", (0, SELECTOR_H, SELECTOR_L), 0.3, _LOW, _LOW + 0.16)
octa("selector_axis_l", "steel", "x", (0, SELECTOR_H, SELECTOR_L), 0.3, -_LOW - 0.16, -_LOW)
box("selector_lever_r", "steel_dark", SELECTOR_L - 1.05, SELECTOR_L + 0.15, SELECTOR_H - 0.15, SELECTOR_H + 0.15, _LOW + 0.1, _LOW + 0.32)
box("selector_lever_l", "steel_dark", SELECTOR_L - 1.05, SELECTOR_L + 0.15, SELECTOR_H - 0.15, SELECTOR_H + 0.15, -_LOW - 0.32, -_LOW - 0.1)

# ================================================================ 탄창: FN 의 강철 30발 탄창. 위쪽은 곧고 아래로 갈수록 앞으로 굽는다
# 삽입구에 들어가는 자리와 도는 축은 HK416 의 탄창과 같다 (재장전 모션이 같은 기준을 쓴다)
group("scar_magazine")
MAG_L, MAG_H = 21.9, -4.4          # 탄창이 도는 축 (재장전 모션의 기준)
MAG_D, MAG_W = 3.5, 1.5            # 앞뒤 길이, 폭
_f, _b = MAG_L - MAG_D / 2, MAG_L + MAG_D / 2


def mag_part(tag, L, top, bottom, rot=None):
    """탄창의 한 마디: 몸통, 앞뒤 등의 접힌 솔기, 옆면의 길게 눌린 골 둘."""
    sym(f"mag_{tag}", "mag", L - MAG_D / 2, L + MAG_D / 2, bottom, top, MAG_W, rot=rot)
    sym(f"mag_{tag}_front", "mag_dark", L - MAG_D / 2 - 0.05, L - MAG_D / 2 + 0.18, bottom + 0.02, top - 0.02, 0.6, rot=rot)
    sym(f"mag_{tag}_back", "mag_dark", L + MAG_D / 2 - 0.18, L + MAG_D / 2 + 0.05, bottom + 0.02, top - 0.02, 0.6, rot=rot)
    for i, l in enumerate((-0.85, 0.45)):
        both(f"mag_{tag}_rib_{i}", "mag_dark", L + l, L + l + 0.4, bottom + 0.12, top - 0.12, MAG_W / 2 - 0.01, MAG_W / 2 + 0.035, rot=rot)


# 삽입구 속에 들어가는 윗부분: 입술과 맨 위의 탄 (탄창을 뺐을 때 보인다)
sym("mag_top", "mag", _f + 0.1, _b - 0.1, MAG_H - 0.1, -1.95, MAG_W - 0.08)
both("mag_lip", "mag_dark", _f + 0.5, _b - 0.2, -1.97, -1.78, 0.34, MAG_W / 2 - 0.04)
sym("mag_round", "brass", _f + 0.35, _b - 0.5, -2.05, -1.84, 0.5)
sym("mag_round_tip", "copper", _f + 0.05, _f + 0.4, -2.02, -1.87, 0.36)
box("mag_catch_slot", "dark", MAG_L + 0.2, MAG_L + 0.9, -3.3, -2.8, MAG_W / 2 - 0.05, MAG_W / 2 - 0.02)
# 곧은 마디, 그리고 조금씩 더 굽는 두 마디
mag_part("0", MAG_L, MAG_H + 0.2, -7.0)
_joint = (0, -7.0, MAG_L)
SEG = 2.35
for _k, _angle in enumerate((7, 15)):
    _rot = ("x", _angle, _joint)
    _jh, _jl = _joint[1], _joint[2]
    mag_part(str(_k + 1), _jl, _jh + 0.3, _jh - SEG - 0.04, rot=_rot)
    if _k == 1:                                                                # 바닥판: 조금 넓고, 뒤에 빼는 턱
        sym("mag_floor", "mag_dark", _jl - MAG_D / 2 - 0.12, _jl + MAG_D / 2 + 0.12, _jh - SEG - 0.3, _jh - SEG, MAG_W + 0.16, rot=_rot)
        sym("mag_floor_tab", "steel_light", _jl - 0.3, _jl + 0.3, _jh - SEG - 0.36, _jh - SEG - 0.28, 0.5, rot=_rot)
    _joint = (0, _jh - SEG * math.cos(math.radians(_angle)), _jl - SEG * math.sin(math.radians(_angle)))

# ================================================================ 기계식 조준기: 둘 다 접이식. 가늠쇠는 가스 블록 위, 가늠자는 윗레일 뒤쪽
group("scar_iron_sights")
# ---- 가늠쇠: 경첩 달린 받침 위에 넓적한 판이 서 있고, 판의 윗변 가운데가 U자로 파여 그 안에 가는 기둥이 선다.
# 파인 자리의 양쪽이 곧게 선 두 보호 귀가 된다 (귀는 기둥보다 조금 높고, 윗끝 바깥 모서리가 깎여 있다)
FRONT_L = 6.55
_F0, _F1 = FRONT_L - 0.24, FRONT_L + 0.24
EAR_IN, EAR_OUT, EAR_TOP = 0.27, 0.47, 3.9
capped("front_base", "steel", 6.0, 7.1, 1.9, 2.42, 0.94, 0.13)
octa("front_hinge", "steel_dark", "x", (0, 2.14, 6.2), 0.2, -0.56, 0.56)
sym("front_plate", "steel", _F0, _F1, 2.4, 3.12, EAR_OUT * 2)
both("front_ear", "steel", _F0, _F1, 3.1, EAR_TOP - 0.14, EAR_IN, EAR_OUT)
both("front_ear_tip", "steel", _F0, _F1, EAR_TOP - 0.15, EAR_TOP, EAR_IN, EAR_OUT - 0.1)
box("front_ear_cut_r", "steel", _F0, _F1, EAR_TOP - 0.2, EAR_TOP - 0.06, EAR_OUT - 0.2, EAR_OUT - 0.005,
    rot=("z", -45, (EAR_OUT - 0.1, EAR_TOP - 0.14, FRONT_L)))
box("front_ear_cut_l", "steel", _F0, _F1, EAR_TOP - 0.2, EAR_TOP - 0.06, -EAR_OUT + 0.005, -EAR_OUT + 0.2,
    rot=("z", 45, (-EAR_OUT + 0.1, EAR_TOP - 0.14, FRONT_L)))
sym("front_post_seat", "steel_dark", FRONT_L - 0.12, FRONT_L + 0.12, 3.1, 3.2, 0.24)
sym("front_post", "steel_light", FRONT_L - 0.05, FRONT_L + 0.05, 3.18, SIGHT_H, 0.09)
# ---- 가늠자: 레일을 무는 받침, 오른쪽의 좌우 조절 손잡이와 왼쪽의 높이 조절 손잡이, 그 위에 가는 기둥과 얇은 고리.
# 눈 바로 앞에 있으므로 구멍은 넉넉하게, 테는 가늘게 (판이 넓으면 시야를 다 가린다)
SIGHT_L = 27.57
PEEP_R = 0.36
# (받침은 낮고 좁게: 정조준하면 눈 바로 앞이라, 조금만 커도 화면 아래를 크게 덮는다)
both("rear_jaw", "steel_dark", 27.05, 28.1, 1.82, 2.14, 0.6, 0.68)               # 레일을 무는 턱
capped("rear_base", "steel", 26.9, 28.25, RAIL_TOP, 2.4, 0.96, 0.12)
octa("rear_clamp_bolt", "steel_light", "x", (0, 2.0, 27.57), 0.13, 0.68, 0.74)
octa("rear_windage", "steel_dark", "x", (0, 2.25, SIGHT_L + 0.35), 0.15, 0.48, 0.7)
octa("rear_elevation", "steel_dark", "x", (0, 2.25, SIGHT_L - 0.35), 0.13, -0.64, -0.48)
octa("rear_hinge", "steel_dark", "x", (0, 2.46, SIGHT_L), 0.11, -0.26, 0.26)
sym("rear_shoulder", "steel", SIGHT_L - 0.07, SIGHT_L + 0.07, 2.4, 2.8, 0.36)
sym("rear_stem", "steel", SIGHT_L - 0.07, SIGHT_L + 0.07, 2.75, SIGHT_H - PEEP_R + 0.03, 0.18)
g.HC = SIGHT_H
ring("rear_peep", "steel", SIGHT_L - 0.07, SIGHT_L + 0.07, PEEP_R, 0.09)
g.HC = 0.0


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
    tex.save(os.path.join(RES, "textures", "item", "scar.png"))
    bounds = GROUPS + [(None, len(every))]
    for (name, start), (_, end) in zip(bounds, bounds[1:]):
        g.elements[:] = every[start:end]
        dump(g.model(pos, [0, 0, 0], copy.deepcopy(display), "scar"), "models", "item", name + ".json", indent=None)
        print(name, end - start, "elements")
    g.elements[:] = every
    # 같은 평면에 겹친 면(깜빡임의 원인)을 찾아 살짝 물린다. 한 총을 이루는 모델들을 함께 본다
    import check_coplanar
    check_coplanar.fix([name for name, _ in GROUPS])

    # ---- 아이템 모델: 1인칭은 레이어 순서가 gun/scar.json 의 anim.layers 와 같아야 한다 (GunAnim 이 번호로 찾는다)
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

    def magazine(name):                            # 탄창 파츠를 달면 기본 탄창을 숨긴다 (1인칭은 GunAnim 이 숨긴다)
        return {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:magazine",
                "on_true": {"type": "minecraft:empty"}, "on_false": model(name)}

    first_person = [model("scar"), model("scar_bolt"), model("scar_magazine"), model("scar_selector")] + [model("hk416_casing")] * 4 \
        + [model("hk416_muzzle_flash"), sights("scar_iron_sights"), stock("scar_stock"), adapter("scar_stock_adapter")]
    normal = {"type": "minecraft:select", "property": "minecraft:display_context",
              "cases": [{"when": ["firstperson_righthand", "firstperson_lefthand"],
                         "model": {"type": "minecraft:composite", "models": first_person}}],
              "fallback": {"type": "minecraft:composite",
                           "models": [model("scar"), model("scar_bolt"), magazine("scar_magazine"), model("scar_selector"),
                                      sights("scar_iron_sights"), stock("scar_stock"), adapter("scar_stock_adapter")]}}
    showcase = {"type": "minecraft:composite",
                "models": [model("scar_side"), model("scar_side_bolt"), magazine("scar_side_magazine"), model("scar_side_selector"),
                           sights("scar_side_iron_sights"), stock("scar_side_stock"), adapter("scar_side_stock_adapter")]}
    dump({"model": {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:showcase",
                    "on_true": showcase, "on_false": normal}}, "items", "scar.json")

    # ---- 기준점 데이터: HK416 의 것을 바탕으로 (배치와 손의 자리가 같다) 다른 것만 바꾼다
    P = g.P
    refs["aim"] = {"sight_point": P(0, SIGHT_H, SIGHT_L), "eye_distance": refs["aim"]["eye_distance"], "fov_scale": 0.8}
    refs["muzzle"] = P(0, 0, 0)
    refs["ejection_port"] = {"position": P(_SIDE + 0.1, 0.1, 21.4), "direction": [1.0, 0.35, 0.25]}
    # 조정간: 모델에는 앞을 향해 그려져 있다. 위로 90도가 단발, 뒤로 180도가 연발. 엄지로 돌린다
    refs["selector"] = {"pivot": P(0, SELECTOR_H, SELECTOR_L), "auto": 180, "semi": 90}
    refs["anim"] = {"layers": ["body", "bolt", "magazine", "selector", "casing", "casing", "casing", "casing", "muzzle_flash"],
                    "bolt_travel": BOLT_TRAVEL, "muzzle": P(0, 0, 0),
                    "casing_center": refs["anim"]["casing_center"],        # 탄피 모델(hk416_casing)이 놓인 자리
                    "eject_position": P(_SIDE, 0.1, 21.4)}
    refs.pop("parts", None)
    # 재장전 방식: 노리쇠 멈치가 있되 치지 않는다. 탄창을 꽂은 손이 그대로 올라가 엄지로 누른다 (ReloadAnim 의 "press")
    refs["reload"] = "press"
    # 파츠 자리는 HK416 과 같되 개머리판 자리는 없다
    # 개머리판 파츠는 몸통 뒤끝에 다는 완충관 어댑터에 끼운다 (기본 개머리판의 경첩이 물려 있던 곳)
    refs["mounts"]["stock"] = P(0, 0, STOCK_MOUNT)
    refs["_comment"] = "좌표는 모델 단위(1/16 블록). blockbench/gen_scar.py 가 만든다. 배치와 손의 자리는 HK416 과 같다."
    dump(refs, "gun", "scar.json")
    print("texture", g.TEX, "sight", refs["aim"]["sight_point"], "mounts", refs["mounts"])
