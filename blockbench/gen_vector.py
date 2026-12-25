"""KRISS 벡터 모델 생성기. .45 ACP 기관단총: 납작한 윗몸통과 긴 윗레일, 방아쇠보다 낮은 총열, 뒤로 기울어 내려온 큰 아랫몸통.

실행:  python gen_vector.py   (그다음 python gui_fit.py 로 인벤토리 아이콘 배치를 다시 계산한다)
결과:  models/item/vector.json                  몸통 (총열, 윗몸통과 레일, 앞 아래의 뭉치와 탄창 삽입구, 방아쇠 뭉치, 손잡이)
       models/item/vector_stock.json            기본 접이식 개머리판 (개머리판 파츠를 달면 숨긴다)
       models/item/vector_stock_adapter.json    개머리판 파츠를 끼우는 완충관 (개머리판 파츠를 달았을 때만 보인다)
       models/item/vector_bolt.json             탄피 구멍으로 보이는 노리쇠
       models/item/vector_charging_handle.json  왼쪽의 장전손잡이 (둘러보기 때 당긴다)
       models/item/vector_selector.json         조정간
       models/item/vector_magazine.json         탄창 (아랫몸통과 같은 각도로 뒤로 기운 곧은 플라스틱 탄창, 25발)
       models/item/vector_ext_magazine.json     대용량 탄창 (탄창 파츠를 달았을 때 기본 탄창 대신 보인다)
       models/item/vector_iron_sights.json      레일에 붙은 기계식 조준기 (조준기 파츠를 달면 숨긴다)
       textures/item/vector.png, items/vector.json, gun/vector.json

좌표계와 도구는 gen_red_dot.py 와 같다: (x, H, L) = (좌우, 높이, 길이). 뒤로 갈수록 L 이 커진다.
HK416 과 같은 좌표계라서 손잡이의 자리(L 28.5~31)와 방아쇠의 자리를 HK416 과 맞춰 두었다 (오른손의 자리가 같다).
이 총은 총열이 아주 낮다 (방아쇠보다 낮다). 그래서 다른 총과 달리 총열 축이 H = 0 이 아니라 H = BORE_H 다.
HK416 과 다른 것은 기준점 데이터(gun/vector.json)에 적는다: 총구의 자리, 탄창의 자리(reload_offset), 노리쇠 멈치의 자리
(reload_catch_offset), 받치는 손(앞 아래 뭉치의 밑).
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
g.HC = 0.0
g.MATS.update({
    "poly":        ((42, 43, 46, 255), 9),       # 검은 플라스틱: 몸통, 손잡이, 개머리판
    "poly_dark":   ((29, 30, 33, 255), 6),       # 골, 그늘
    "poly_light":  ((60, 61, 65, 255), 7),       # 도드라진 줄
    "steel":       ((52, 54, 60, 255), 9),       # 쇠: 총열, 레일
    "steel_dark":  ((34, 35, 39, 255), 7),       # 조작부
    "steel_light": ((92, 94, 100, 255), 8),      # 닳은 쇠: 노리쇠, 핀
    "rubber":      ((22, 22, 24, 255), 5),       # 어깨받이의 고무
    # 탄창: 검은 플라스틱. 몸통, 도드라진 옆면(밝은 변과 그늘진 변), 앞뒤의 등
    "mag":         ((36, 37, 40, 255), 8),
    "mag_rib":     ((48, 49, 53, 255), 6),
    "mag_light":   ((70, 71, 76, 255), 5),
    "mag_shade":   ((24, 25, 28, 255), 5),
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


# 치수는 실물 옆모습 사진에서 읽었다 (방아쇠와 손잡이를 기준으로 맞춤). 이 총은 아주 납작하다: 윗레일이 방아쇠에서
# 두 칸 남짓 위에 있고, 총열은 방아쇠보다도 낮다. 대신 앞 아래로 큰 뭉치(탄창 삽입구)가 손잡이 밑까지 비스듬히 내려온다
BORE_H = -3.6                      # 총열 축의 높이 (방아쇠보다 낮다)
MUZZLE_L = 11.1                    # 총구 끝
FRONT_L = 12.6                     # 몸통의 앞면
BODY_TOP = -1.05                   # 윗몸통의 윗면
RAIL_TOP = -0.75                   # 윗레일의 윗면
SIGHT_H = RAIL_TOP + 0.9           # 조준선의 높이
SPLIT_H = -2.8                     # 윗몸통의 밑면
NOSE_H = -4.7                      # 총열을 감싼 앞 뭉치의 밑면
WELL_H = -10.4                     # 아랫몸통(탄창 삽입구)의 밑면
SLANT = 24                         # 아랫몸통이 뒤로 기운 각도 (밑으로 갈수록 뒤로 간다). 탄창도 같은 각도로 꽂힌다
_TAN, _COS, _SIN = math.tan(math.radians(SLANT)), math.cos(math.radians(SLANT)), math.sin(math.radians(SLANT))
LOWER_FRONT = 17.35                # 아랫몸통의 앞변이 윗몸통의 밑면과 만나는 곳
LOWER_REAR = 24.0                  # 아랫몸통의 뒷변이 윗몸통의 밑면과 만나는 곳
BODY_W = 1.9
LOWER_W = 1.86                     # 아랫몸통은 윗몸통보다 아주 조금 좁다 (기울인 판의 위끝이 윗몸통 속에 숨는다)
_SIDE = BODY_W / 2
HAND_L = 15.6                      # 받치는 손의 가운데 (앞 뭉치의 밑)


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
group("vector")
# ---- 총열: 앞 뭉치에서 짧게 나온다. 끝에 나사산 덮개
g.HC = BORE_H
ring("barrel", "steel", MUZZLE_L, FRONT_L + 0.1, 0.4, 0.4)
ring("barrel_cap", "steel_dark", MUZZLE_L, MUZZLE_L + 0.7, 0.52, 0.14)
ring("bore", "dark", MUZZLE_L - 0.02, MUZZLE_L + 0.2, 0.22, 0.22)
g.HC = 0.0
# ---- 윗몸통: 앞에서 뒤끝까지 곧게 뻗은 납작한 상자. 그 위에 레일이 끝에서 끝까지 깔려 있다
capped("upper", "poly", FRONT_L, 31.6, SPLIT_H, BODY_TOP, BODY_W, 0.22)
sym("rail_base", "steel_dark", FRONT_L + 0.1, 31.4, BODY_TOP - 0.02, BODY_TOP + 0.1, 1.1)
for _i in range(34):
    sym(f"rail_top_{_i}", "steel", FRONT_L + 0.2 + _i * 0.55, FRONT_L + 0.52 + _i * 0.55, BODY_TOP + 0.08, RAIL_TOP, 1.2)
for _i, _l in enumerate((16.5, 20.5, 24.0, 27.6)):                                  # 윗몸통을 무는 큰 핀
    octa(f"upper_pin_r_{_i}", "steel_dark", "x", (0, -1.95, _l), 0.5, _SIDE, _SIDE + 0.05)
    octa(f"upper_pin_l_{_i}", "steel_dark", "x", (0, -1.95, _l), 0.5, -_SIDE - 0.05, -_SIDE)
plate("upper_tab", "poly_dark", 18.0, 19.2, -1.55, -1.3, _SIDE)
# ---- 앞 뭉치: 총열을 감싼다. 옆에 길쭉한 구멍
sym("nose", "poly", FRONT_L, LOWER_FRONT + 2.5, NOSE_H, SPLIT_H + 0.02, BODY_W)
plate("nose_slot", "dark", 13.2, 15.2, -3.55, -3.3, _SIDE)
for _i, _l in enumerate((13.0, 17.2)):
    octa(f"nose_pin_r_{_i}", "steel_dark", "x", (0, -4.2, _l), 0.3, _SIDE, _SIDE + 0.04)
    octa(f"nose_pin_l_{_i}", "steel_dark", "x", (0, -4.2, _l), 0.3, -_SIDE - 0.04, -_SIDE)
# 아랫레일: 손잡이 파츠를 여기에 단다
sym("rail_bottom_base", "steel_dark", 13.1, 17.6, NOSE_H - 0.07, NOSE_H + 0.02, 1.1)
for _i in range(8):
    sym(f"rail_bottom_{_i}", "steel", 13.2 + _i * 0.55, 13.52 + _i * 0.55, NOSE_H - 0.27, NOSE_H - 0.05, 1.2)
# 오른쪽: 탄피가 나오는 구멍.  왼쪽: 노리쇠 멈치
box("port", "dark", 18.4, 20.9, -3.95, -3.05, _SIDE - 0.01, _SIDE + 0.024)
box("bolt_catch", "steel_dark", 18.9, 19.6, -4.3, -3.6, -_SIDE - 0.14, -_SIDE + 0.01)
# ---- 아랫몸통: 뒤로 기운 평행사변형 (앞변과 뒷변이 같은 각도로 기울고, 밑은 평평하다). 탄창이 이 속으로 비스듬히 꽂힌다.
# 상자는 한 축으로만 돌릴 수 있어서 평행사변형을 바로 만들 수 없다. 그래서:
#  - 가운데는 곧은 상자 (앞변의 아래끝 ~ 뒷변의 위끝 사이)
#  - 앞변은 두꺼운 기운 판 (바깥면이 앞변이 된다. 위끝은 윗몸통 속에 숨는다)
#  - 뒷변은 얇은 기운 판 + 그 안쪽을 메우는 계단 상자들 (계단의 턱은 판이 덮는다. 두꺼운 판을 쓰면 아래끝이 밑면 아래로 삐져나온다)
# 이 조각들은 옆면이 한 평면에 나란히 놓인다. 조각마다 모서리 강조와 음영이 들어가면 이음매가 비쳐 보이므로 밋밋한 한 색으로 칠한다
_FLAT = "poly|flat"
_DROP = SPLIT_H - WELL_H                                    # 아랫몸통의 높이
_EDGE = _DROP / _COS                                        # 기운 변의 길이
_front_low = LOWER_FRONT + _DROP * _TAN                     # 앞변의 아래끝
_rear_low = LOWER_REAR + _DROP * _TAN                       # 뒷변의 아래끝
sym("lower_core", _FLAT, _front_low, LOWER_REAR, WELL_H, SPLIT_H + 0.02, LOWER_W)
sym("lower_front", _FLAT, LOWER_FRONT, LOWER_FRONT + 3.2, SPLIT_H - _EDGE, SPLIT_H, LOWER_W, rot=("x", -SLANT, (0, SPLIT_H, LOWER_FRONT)))
_T = 0.8                                                    # 뒷변의 판 두께
_rear_edge = (_DROP - _T * _SIN) / _COS                     # 판의 앞 아래 모서리가 밑면에 닿는 길이
sym("lower_rear", _FLAT, LOWER_REAR - _T, LOWER_REAR, SPLIT_H - _rear_edge, SPLIT_H, LOWER_W, rot=("x", -SLANT, (0, SPLIT_H, LOWER_REAR)))
_STEPS = 6
for _i in range(1, _STEPS):
    _h1 = SPLIT_H - _DROP * _i / _STEPS
    sym(f"lower_fill_{_i}", _FLAT, LOWER_REAR - 0.02, LOWER_REAR + _DROP * _i / _STEPS * _TAN, _h1 - _DROP / _STEPS, _h1 + 0.01, LOWER_W - 0.01)
sym("lower_floor", "poly_dark", _front_low - 0.1, _rear_low - 0.12, WELL_H - 0.14, WELL_H + 0.12, LOWER_W + 0.1)
sym("well_inner", "dark", _front_low + 0.3, _front_low + 2.7, WELL_H - 0.16, WELL_H - 0.1, 1.3)
# 옆면: 도드라진 큰 판, 앞변의 미끄럼 방지 골, 뒤쪽의 비스듬한 홈, 핀
_tilt = ("x", -SLANT, (0, SPLIT_H, LOWER_FRONT))
plate("lower_panel", "poly_light", LOWER_FRONT + 1.5, LOWER_FRONT + 5.2, SPLIT_H - 6.9, SPLIT_H - 2.6, LOWER_W / 2, 0.035, rot=_tilt)
plate("lower_panel_in", "poly", LOWER_FRONT + 1.68, LOWER_FRONT + 5.02, SPLIT_H - 6.72, SPLIT_H - 2.78, LOWER_W / 2 + 0.03, 0.02, rot=_tilt)
for _i in range(5):
    plate(f"lower_rib_{_i}", "poly_dark", LOWER_FRONT + 0.02, LOWER_FRONT + 0.7, SPLIT_H - 3.2 - _i * 0.42, SPLIT_H - 3.02 - _i * 0.42,
          LOWER_W / 2, rot=_tilt)
plate("lower_slot", "poly_dark", LOWER_FRONT + 5.5, LOWER_FRONT + 5.8, SPLIT_H - 7.2, SPLIT_H - 5.0, LOWER_W / 2, rot=_tilt)
for _i, (_l, _h) in enumerate(((21.3, -5.9), (22.3, -9.3), (23.4, -10.0), (26.6, -9.95))):
    octa(f"lower_pin_r_{_i}", "steel_dark", "x", (0, _h, _l), 0.4, LOWER_W / 2, LOWER_W / 2 + 0.06)
    octa(f"lower_pin_l_{_i}", "steel_dark", "x", (0, _h, _l), 0.4, -LOWER_W / 2 - 0.06, -LOWER_W / 2)
octa("mag_button_r", "steel_dark", "x", (0, -5.6, 19.4), 0.5, _SIDE, _SIDE + 0.12)
octa("mag_button_l", "steel_dark", "x", (0, -5.6, 19.4), 0.5, -_SIDE - 0.12, -_SIDE)
# ---- 방아쇠 자리: 윗몸통 밑의 얇은 턱. 방아쇠울은 따로 없다: 아랫몸통의 뒷변과 손잡이, 그 둘의 아래끝을 잇는 가는 대가 울이 된다
capped("trigger_housing", "poly", LOWER_REAR - 0.2, 31.6, -3.35, SPLIT_H + 0.02, BODY_W, 0.18, bottom=True)
curved_trigger(26.7, -2.95)
# 대는 아랫몸통의 뒤 아래 모서리에 놓은 둥근 마디에서 나온다 (대의 잘린 끝과 밑판의 끝을 그냥 맞대면 모서리가 어긋나 보인다)
_strut_to = (30.0, -9.45)                                   # 손잡이의 앞 아래 모서리
_strut_from = (_rear_low - 0.3, WELL_H + 0.06)
_strut_angle = math.degrees(math.atan2(_strut_to[1] - _strut_from[1], _strut_to[0] - _strut_from[0]))
sym("guard_strut", "poly", _strut_from[0], _strut_from[0] + math.hypot(_strut_to[0] - _strut_from[0], _strut_to[1] - _strut_from[1]),
    _strut_from[1] - 0.14, _strut_from[1] + 0.14, 0.6, rot=("x", -_strut_angle, (0, _strut_from[1], _strut_from[0])))
octa("guard_knee", "poly_dark", "x", (0, _strut_from[1], _strut_from[0]), 0.62, -LOWER_W / 2 - 0.06, LOWER_W / 2 + 0.06)
for _i, (_l, _h) in enumerate(((28.0, -1.4), (29.0, -2.0))):                  # 조정간 눈금: 단발(위), 연발(뒤)
    plate(f"selector_mark_{_i}", "white" if _i == 0 else "red", _l - 0.07, _l + 0.07, _h - 0.05, _h + 0.05, _SIDE)
# ---- 손잡이: 뒤로 기울어 있다. 몸통 하나에, 같은 기울기의 도톰한 옆면만 덧댄다
_grip = ("x", -15, (0, -3.3, 29.7))
sym("grip_neck", "poly", 28.3, 31.0, -3.7, -3.0, 1.56)
sym("grip", "poly", 28.4, 30.9, -9.3, -3.2, 1.5, rot=_grip)
sym("grip_swell", "poly", 28.65, 30.65, -8.7, -4.5, 1.62, rot=_grip)                # 손바닥이 닿는 옆면
for _i in range(6):
    both(f"grip_line_{_i}", "poly_dark", 28.9, 30.4, -8.4 + _i * 0.7, -8.27 + _i * 0.7, 0.8, 0.825, rot=_grip)
sym("grip_cap", "poly_dark", 28.24, 31.06, -9.58, -9.28, 1.64, rot=_grip)
sym("rear_cap", "poly_dark", 31.5, 31.65, SPLIT_H + 0.1, BODY_TOP - 0.15, BODY_W - 0.2)   # 몸통 뒤끝의 마개 (개머리판이 물리는 자리)

# ================================================================ 기본 개머리판: 따로 떼어 낸 모델. 개머리판 파츠를 달면 숨긴다
# 접이식: 윗몸통 뒤끝의 경첩 뭉치, 레일과 한 줄로 뻗은 대, 그 뒤로 내려가는 세모꼴 뼈대 (윗변, 아랫변, 어깨받이)
group("vector_stock")
sym("hinge", "poly", 31.55, 33.6, -2.25, RAIL_TOP, BODY_W - 0.2)
octa("hinge_pin", "steel_dark", "x", (0, -1.5, 32.5), 0.6, -(BODY_W - 0.2) / 2 - 0.05, (BODY_W - 0.2) / 2 + 0.05)
capped("stock_bar", "poly", 33.5, 39.2, -2.1, -0.95, 1.2, 0.2)
plate("stock_bar_slot", "poly_dark", 34.6, 37.6, -1.9, -1.7, 0.6)
# 세모꼴 뼈대: 세 꼭짓점에 둥근 마디를 놓고, 대는 마디의 가운데에서 가운데로 잇는다.
# (기울인 대의 잘린 끝을 곧은 대에 그냥 맞대면 모서리가 삐져나오거나 틈이 생긴다. 마디가 그 끝을 덮는다)
_J1 = (39.2, -1.52)                                         # 대의 뒤끝
_J2 = (42.9, -3.5)                                          # 어깨받이의 위끝
_J3 = (42.9, -8.8)                                          # 어깨받이의 아래끝
_J0 = (37.7, -1.52)                                         # 아랫변이 대 속으로 들어가는 곳 (대 속에 묻힌다)
_THICK = 0.9


def _bar(name, a, b, width):
    """a 에서 b 로 가는 대 (가운데 선 기준). 세워 만들어 눕힌다: 길이 방향으로 눕혀 만들면 돌리기 전의 상자가 모델 범위를 벗어난다."""
    length = math.hypot(b[0] - a[0], b[1] - a[1])
    sym(name, "poly", a[0] - _THICK / 2, a[0] + _THICK / 2, a[1] - length, a[1], width,
        rot=("x", -math.degrees(math.atan2(b[0] - a[0], a[1] - b[1])), (0, a[1], a[0])))


_bar("stock_upper", _J1, _J2, 1.1)
_bar("stock_lower", _J0, _J3, 1.1)
sym("butt", "poly", _J2[0] - _THICK / 2, _J2[0] + _THICK / 2, _J3[1], _J2[1], 1.1)
for _i, _j in enumerate((_J1, _J2, _J3)):
    octa(f"stock_knee_{_i}", "poly_dark", "x", (0, _j[1], _j[0]), 1.18, -0.62, 0.62)
sym("butt_pad", "rubber", _J2[0] + _THICK / 2 - 0.05, _J2[0] + _THICK / 2 + 0.3, _J3[1] - 0.35, _J2[1] + 0.35, 1.3)
for _i in range(9):
    sym(f"butt_rib_{_i}", "dark", _J2[0] + _THICK / 2 + 0.28, _J2[0] + _THICK / 2 + 0.35, _J3[1] + _i * 0.62, _J3[1] + 0.18 + _i * 0.62, 1.1)

# ================================================================ 개머리판 파츠를 끼우는 완충관: 개머리판 파츠를 달았을 때만 보인다
# 개머리판 파츠는 AR 의 완충관에 끼우는 모양이라, 앞끝이 장착점보다 조금 뒤에서 시작하고 가운데가 관이 들어갈 구멍으로 비어 있다.
# 이 총에는 완충관이 없으므로, 몸통 뒤끝에 어댑터(받침판, 조임 너트, 관)를 달아 그 사이를 메운다. 없으면 개머리판이 떠 보인다
group("vector_stock_adapter")
STOCK_REAR = 31.65                                 # 몸통의 뒤끝
STOCK_MOUNT = STOCK_REAR + 0.75                     # 개머리판 파츠의 장착점 (HK416 의 조임 너트 뒤끝에 해당한다)
STOCK_H = -1.9                                      # 완충관의 높이 (윗몸통 뒷면의 가운데)
sym("adapter_plate", "steel_dark", STOCK_REAR - 0.02, STOCK_REAR + 0.16, -3.2, BODY_TOP - 0.05, 1.8)
g.HC = STOCK_H
ring("adapter_nut", "steel_dark", STOCK_REAR + 0.14, STOCK_MOUNT, 1.03, 1.03)
ring("adapter_tube", "steel", STOCK_REAR + 0.1, STOCK_REAR + 5.1, 0.85, 0.85)
g.HC = 0.0

# ================================================================ 노리쇠: 탄피 구멍으로 보인다
group("vector_bolt")
BOLT_TRAVEL = 2.2
box("carrier", "steel_light", 18.6, 20.0, -3.85, -3.15, _SIDE - 0.25, _SIDE - 0.01)
box("carrier_cut", "steel_dark", 19.0, 19.6, -3.65, -3.4, _SIDE - 0.012, _SIDE + 0.012)

# ================================================================ 장전손잡이: 왼쪽 앞, 윗몸통 밑에 붙은 긴 레버. 쏠 때는 움직이지 않는다
group("vector_charging_handle")
box("handle_bar", "steel_dark", 15.4, 18.2, -3.15, -2.85, -_SIDE - 0.16, -_SIDE + 0.01)
box("handle", "steel_dark", 15.2, 15.9, -3.3, -2.7, -_SIDE - 0.6, -_SIDE - 0.12)

# ================================================================ 조정간: 양쪽에 같은 레버. 모델에는 앞을 향한(안전) 자리로 그리고,
# 발사 모드에 따라 GunAnim 이 돌린다 (gun/vector.json 의 selector: 위가 단발, 뒤가 연발)
group("vector_selector")
SELECTOR_H, SELECTOR_L = -2.0, 28.0
_X = _SIDE
octa("selector_axis_r", "steel", "x", (0, SELECTOR_H, SELECTOR_L), 0.3, _X, _X + 0.16)
octa("selector_axis_l", "steel", "x", (0, SELECTOR_H, SELECTOR_L), 0.3, -_X - 0.16, -_X)
box("selector_lever_r", "steel_dark", SELECTOR_L - 0.95, SELECTOR_L + 0.15, SELECTOR_H - 0.14, SELECTOR_H + 0.14, _X + 0.1, _X + 0.3)
box("selector_lever_l", "steel_dark", SELECTOR_L - 0.95, SELECTOR_L + 0.15, SELECTOR_H - 0.14, SELECTOR_H + 0.14, -_X - 0.3, -_X - 0.1)

# ================================================================ 탄창: 권총 탄창을 늘인 곧은 플라스틱 탄창 25발.
# 아랫몸통과 같은 각도로 뒤로 기울어 꽂힌다 (밑이 뒤로 간다). 대부분 아랫몸통 속에 있고 아래로 조금 나온다.
# 뒤쪽에 남은 탄을 보는 구멍이 줄지어 있다
MAG_H = WELL_H                     # 삽입구의 아랫면
MAG_D, MAG_W = 2.3, 1.3
MAG_L = _front_low + 0.45 + MAG_D / 2 / _COS       # 삽입구의 아랫면에서 탄창의 가운데 (앞변 바로 뒤)
MAG_IN = 6.2                       # 아랫몸통 속에 들어가 있는 길이
_f, _b = MAG_L - MAG_D / 2, MAG_L + MAG_D / 2


def magazine(tag, length):
    """탄창 하나. length = 삽입구 아래로 드러난 길이."""
    half = MAG_W / 2
    top = MAG_H + MAG_IN                                     # 몸통 속에 들어가 있는 위끝 (뽑았을 때 보인다)
    rot = ("x", -SLANT, (0, MAG_H, MAG_L))
    bottom = MAG_H - length
    sym(f"{tag}body", "mag", _f, _b, bottom, top, MAG_W, rot=rot)
    sym(f"{tag}front", "mag_shade", _f - 0.05, _f + 0.22, bottom + 0.02, top - 0.02, MAG_W * 0.6, rot=rot)
    sym(f"{tag}back", "mag_shade", _b - 0.22, _b + 0.05, bottom + 0.02, top - 0.02, MAG_W * 0.6, rot=rot)
    both(f"{tag}side", "mag_rib", _f + 0.4, _b - 0.4, bottom + 0.3, top - 0.6, half - 0.01, half + 0.04, rot=rot)
    both(f"{tag}side_hi", "mag_light", _f + 0.4, _f + 0.5, bottom + 0.3, top - 0.6, half + 0.03, half + 0.052, rot=rot)
    both(f"{tag}side_lo", "mag_shade", _b - 0.5, _b - 0.4, bottom + 0.3, top - 0.6, half + 0.03, half + 0.052, rot=rot)
    for i in range(int((length + MAG_IN - 1.6) / 0.8)):      # 남은 탄을 보는 구멍
        sym(f"{tag}hole_{i}", "dark", _b + 0.03, _b + 0.07, bottom + 0.6 + i * 0.8, bottom + 0.9 + i * 0.8, 0.3, rot=rot)
    both(f"{tag}lip", "mag_shade", _f + 0.4, _b - 0.2, top - 0.02, top + 0.14, 0.3, half - 0.05, rot=rot)
    sym(f"{tag}round", "brass", _f + 0.7, _b - 0.3, top - 0.1, top + 0.1, 0.5, rot=rot)
    sym(f"{tag}round_tip", "copper", _f + 0.25, _f + 0.75, top - 0.07, top + 0.07, 0.42, rot=rot)
    sym(f"{tag}floor", "poly_dark", _f - 0.14, _b + 0.2, bottom - 0.34, bottom + 0.04, MAG_W + 0.2, rot=rot)


MAG_OUT = 3.0                      # 기본 탄창이 삽입구 아래로 드러난 길이
group("vector_magazine")
magazine("mag_", MAG_OUT)

# ================================================================ 대용량 탄창: 더 길다
# 탄창 파츠(대용량 탄창 (SMG))를 달면 기본 탄창 대신 이것이 보인다
group("vector_ext_magazine")
magazine("ext_", 5.4)

# ================================================================ 기계식 조준기: 레일에 붙은 낮은 접이식 조준기를 세운 모습.
# 앞뒤 모두 레일을 따라 길게 누운 낮은 받침이 있고, 그 한쪽 끝의 경첩에서 조준기가 일어선다 (앞은 앞끝에서, 뒤는 뒤끝에서).
# 앞: 두 귀 사이의 가는 기둥.  뒤: 두 귀 사이, 좁은 목 위의 둥근 구멍 테. 귀 바깥에 좌우 조절 손잡이
group("vector_iron_sights")
_R = RAIL_TOP
FRONT_SIGHT_L = 13.5
sym("front_base", "steel_dark", FRONT_SIGHT_L - 0.35, FRONT_SIGHT_L + 2.2, _R, _R + 0.26, 1.0)
sym("front_base_step", "steel", FRONT_SIGHT_L + 0.5, FRONT_SIGHT_L + 2.0, _R + 0.24, _R + 0.36, 0.7)       # 접었을 때 조준기가 눕는 자리
octa("front_hinge", "steel", "x", (0, _R + 0.3, FRONT_SIGHT_L), 0.5, -0.56, 0.56)
# 일어선 부분은 옆에서 봐도 두께가 있다 (얇은 판으로 만들면 옆모습이 바늘처럼 보인다). 위로 갈수록 조금 가늘어진다
sym("front_foot", "steel_dark", FRONT_SIGHT_L - 0.24, FRONT_SIGHT_L + 0.24, _R + 0.3, _R + 0.62, 0.86)
both("front_ear", "steel_dark", FRONT_SIGHT_L - 0.2, FRONT_SIGHT_L + 0.2, _R + 0.6, SIGHT_H + 0.12, 0.3, 0.43)
both("front_ear_tip", "steel_dark", FRONT_SIGHT_L - 0.14, FRONT_SIGHT_L + 0.14, SIGHT_H + 0.1, SIGHT_H + 0.26, 0.32, 0.43)
sym("front_post", "steel_light", FRONT_SIGHT_L - 0.05, FRONT_SIGHT_L + 0.05, _R + 0.6, SIGHT_H, 0.09)
SIGHT_L = 30.2
PEEP_R = 0.2                                                # 구멍의 반지름
sym("rear_base", "steel_dark", SIGHT_L - 2.2, SIGHT_L + 0.35, _R, _R + 0.26, 1.0)
sym("rear_base_step", "steel", SIGHT_L - 2.0, SIGHT_L - 0.5, _R + 0.24, _R + 0.36, 0.7)
octa("rear_hinge", "steel", "x", (0, _R + 0.3, SIGHT_L), 0.5, -0.56, 0.56)
# 뒤: 좁은 목 위에 둥근 구멍 테 하나. 네모난 판으로 둘러싸지 않는다 (정조준하면 판이 눈앞을 크게 가린다)
sym("rear_foot", "steel_dark", SIGHT_L - 0.22, SIGHT_L + 0.22, _R + 0.3, _R + 0.52, 0.8)
sym("rear_neck", "steel_dark", SIGHT_L - 0.16, SIGHT_L + 0.16, _R + 0.5, SIGHT_H - PEEP_R - 0.06, 0.42)
g.HC = SIGHT_H
ring("rear_peep", "steel_dark", SIGHT_L - 0.16, SIGHT_L + 0.16, PEEP_R + 0.13, 0.13)
g.HC = 0.0
# 구멍 테의 양옆에 선 보호 귀: 받침에서 테의 윗변 높이까지 올라온다 (테만 덩그러니 서 있지 않게, 앞의 가늠쇠처럼 귀가 감싼다)
sym("rear_ear_foot", "steel_dark", SIGHT_L - 0.2, SIGHT_L + 0.2, _R + 0.24, _R + 0.5, 1.3)
both("rear_ear", "steel_dark", SIGHT_L - 0.18, SIGHT_L + 0.18, _R + 0.48, SIGHT_H + PEEP_R + 0.02, 0.52, 0.65)
both("rear_ear_tip", "steel_dark", SIGHT_L - 0.13, SIGHT_L + 0.13, SIGHT_H + PEEP_R, SIGHT_H + PEEP_R + 0.14, 0.54, 0.65)
octa("rear_knob", "steel", "x", (0, _R + 0.42, SIGHT_L), 0.3, 0.65, 0.78)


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
    tex.save(os.path.join(RES, "textures", "item", "vector.png"))
    bounds = GROUPS + [(None, len(every))]
    for (name, start), (_, end) in zip(bounds, bounds[1:]):
        g.elements[:] = every[start:end]
        dump(g.model(pos, [0, 0, 0], copy.deepcopy(display), "vector"), "models", "item", name + ".json", indent=None)
        print(name, end - start, "elements")
    g.elements[:] = every
    # 같은 평면에 겹친 면(깜빡임의 원인)을 찾아 살짝 물린다. 한 총을 이루는 모델들을 함께 본다
    import check_coplanar
    check_coplanar.fix([name for name, _ in GROUPS])

    # ---- 아이템 모델: 1인칭은 레이어 순서가 gun/vector.json 의 anim.layers 와 같아야 한다 (GunAnim 이 번호로 찾는다)
    def model(name):
        return {"type": "minecraft:model", "model": "ballistic:item/" + name}

    def has(component, on_true, on_false):
        return {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:" + component,
                "on_true": on_true, "on_false": on_false}

    EMPTY = {"type": "minecraft:empty"}

    def extras(side=""):
        """조준기 파츠를 달면 기계식 조준기를 숨긴다. 개머리판 파츠를 달면 기본 개머리판을 숨기고 완충관을 보인다."""
        return [has("sight", EMPTY, model(f"vector{side}_iron_sights")),
                has("stock", EMPTY, model(f"vector{side}_stock")), has("stock", model(f"vector{side}_stock_adapter"), EMPTY)]

    def parts(side=""):                            # 탄창 파츠를 달면 전용의 긴 탄창으로 바꿔 그린다
        return [model(f"vector{side}"), model(f"vector{side}_bolt"), model(f"vector{side}_charging_handle"),
                has("magazine", model(f"vector{side}_ext_magazine"), model(f"vector{side}_magazine")), model(f"vector{side}_selector")]

    first_person = parts() + [model("hk416_casing")] * 4 + [model("hk416_muzzle_flash")] + extras()
    normal = {"type": "minecraft:select", "property": "minecraft:display_context",
              "cases": [{"when": ["firstperson_righthand", "firstperson_lefthand"],
                         "model": {"type": "minecraft:composite", "models": first_person}}],
              "fallback": {"type": "minecraft:composite", "models": parts() + extras()}}
    showcase = {"type": "minecraft:composite", "models": parts("_side") + extras("_side")}
    dump({"model": has("showcase", showcase, normal)}, "items", "vector.json")

    # ---- 기준점 데이터: HK416 의 것을 바탕으로 (배치와 오른손의 자리가 같다) 다른 것만 바꾼다
    P = g.P
    refs["aim"] = {"sight_point": P(0, SIGHT_H, SIGHT_L), "eye_distance": refs["aim"]["eye_distance"], "fov_scale": 0.8}
    refs["muzzle"] = P(0, BORE_H, MUZZLE_L)
    refs["ejection_port"] = {"position": P(_SIDE + 0.15, -3.5, 19.9), "direction": [1.0, 0.35, 0.25]}
    # 조정간: 모델에는 앞을 향해 그려져 있다. 위로 90도가 단발, 뒤로 180도가 연발. 엄지로 돌린다
    refs["selector"] = {"pivot": P(0, SELECTOR_H, SELECTOR_L), "auto": 180, "semi": 90}
    refs["anim"] = {"layers": ["body", "bolt", "charging_handle", "magazine", "selector", "casing", "casing", "casing", "casing",
                               "muzzle_flash"],
                    "bolt_travel": BOLT_TRAVEL, "muzzle": P(0, BORE_H, MUZZLE_L),
                    "casing_center": refs["anim"]["casing_center"],        # 탄피 모델(hk416_casing)이 놓인 자리
                    "eject_position": P(_SIDE + 0.05, -3.5, 19.9)}
    refs.pop("parts", None)
    # 재장전은 SCAR 와 같은 방식 ("press"): 꽂은 뒤 바닥을 치지 않고 당겨 보고, 빈 총이면 탄창을 꽂은 손이 그대로 올라가
    # 엄지로 노리쇠 멈치를 누른다. 이 총의 멈치는 탄창 삽입구 바로 위 왼쪽에 있어서 손을 벌려 칠 까닭이 없다
    refs["reload"] = "press"
    # 탄창과 노리쇠 멈치의 자리가 HK416 과 다르다 (HK416: 삽입구의 아랫면 H -4.4, 가운데 L 21.9; 노리쇠 멈치 H 0, L 25).
    # 탄창을 쥐는 손이 드러난 탄창의 아래쪽에 오도록 맞춘다 (HK416 의 탄창은 삽입구 아래로 7 쯤 나와 있고 손은 그 아래에서 2 위를 쥔다)
    _mag_low = (MAG_H - MAG_OUT, MAG_L + MAG_OUT * _TAN)    # 드러난 탄창의 아래끝 (높이, 길이)
    refs["reload_offset"] = [0.0, round(_mag_low[0] + 2.1 + 9.4, 3), round(_mag_low[1] - 21.9, 3)]
    # 탄창이 뒤로 기운 채 꽂혀 있으므로, 뽑고 꽂는 방향도 그만큼 기운다 (ReloadAnim 이 탄창과 손이 움직이는 방향을 돌린다)
    refs["reload_tilt"] = SLANT
    refs["reload_catch_offset"] = [0.0, -3.9, round(19.25 - 25.0, 3)]
    refs["own_magazine"] = True                    # 탄창 파츠를 달아도 파츠의 모델을 붙이지 않는다 (위의 parts 가 그린다)
    # 받치는 손: 총열을 감싼 앞 뭉치의 밑 (HK416 은 L 11.5, 총열덮개의 밑면이 H -1.3 쯤)
    _left = refs["hands"]["left"]
    _shift = (0.0, NOSE_H + 1.3, HAND_L - 11.5)
    _left["hand_center"] = [round(v + d, 3) for v, d in zip(_left["hand_center"], _shift)]
    if "box" in _left:
        for _key in ("from", "to"):
            _left["box"][_key] = [round(v + d, 3) for v, d in zip(_left["box"][_key], _shift)]
    # 조준기는 윗레일에, 총구 파츠는 총열 끝에, 손잡이는 앞 아래의 레일에, 개머리판은 완충관 어댑터에 단다
    refs["mounts"] = {"sight": P(0, RAIL_TOP, 22.5), "muzzle": P(0, BORE_H, MUZZLE_L + 0.7), "grip": P(0, NOSE_H - 0.27, 15.4),
                      "stock": P(0, STOCK_H, STOCK_MOUNT)}
    refs.pop("mount_rotations", None)
    refs["_comment"] = "좌표는 모델 단위(1/16 블록). blockbench/gen_vector.py 가 만든다. 배치와 오른손의 자리는 HK416 과 같다."
    dump(refs, "gun", "vector.json")
    print("texture", g.TEX, "sight", refs["aim"]["sight_point"], "mounts", refs["mounts"])
