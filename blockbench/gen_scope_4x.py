"""4배율 스코프 모델 생성기.

실행:  python gen_scope_4x.py
결과:  models/item/scope_4x.json, part/scope_4x.json, textures/item/scope_4x.png, items/scope_4x.json

만드는 방법과 좌표계는 gen_red_dot.py 와 같고, 그 스크립트의 도구를 그대로 쓴다. 렌즈를 다루는 방식은 gen_scope_2x.py 와 같다.
전투용 프리즘 스코프의 모양이다: 고리로 잡는 가는 경통이 아니라 받침과 한 덩어리인 굵은 몸통, 크게 벌어진 대물부,
윗면을 따라 앞으로 뻗은 붉은 집광 띠, 몸통 위의 낮은 덮개. 조절 손잡이는 덮개를 씌운 낮은 형태다.
조준선은 붉은 십자선에 거리 보정 눈금이 달린 형태다.
"""
import math

import gen_red_dot as g

g.elements.clear()                 # 레드도트의 부품을 비우고 새로 쌓는다
box, sym, octa, ring = g.box, g.sym, g.octa, g.ring

HC = 4.15                          # 경통 중심 높이 (굵은 대물부가 레일에 닿지 않게)
g.HC = HC                          # ring 이 쓰는 중심 높이
CL = 22.05                         # 몸통의 길이 방향 중심
MOUNT = (0, 2.1, 21.9)             # 레일 윗면에 얹히는 점
BODY_R, BODY_WALL = 1.06, 0.2      # 몸통 (프리즘이 든 굵은 부분)
NECK_R, NECK_WALL = 0.96, 0.12     # 몸통과 대물부 사이의 가는 목
BELL_R, BELL_WALL = 1.34, 0.15     # 대물부
EYE_R, EYE_WALL = 1.08, 0.2        # 접안부
FRONT = 19.3                       # 대물부의 맨 앞
REAR = 24.0                        # 접안부의 맨 뒤
LENS_R = EYE_R - EYE_WALL          # 렌즈 = 접안부의 구멍 (16각형의 변 가운데까지)
CORNER_R = LENS_R / math.cos(math.pi / 16)   # 그 구멍의 모서리까지
# 조준선: 실물 4배율 전투용 스코프의 십자선 형태. 가는 가로선과 세로선이 가운데에서 만나고(틈이 없다),
# 위쪽 세로선은 짧고 아래쪽 세로선은 길게 내려가며 거리 보정 눈금이 달린다.
# 눈금은 아래로 갈수록 간격이 벌어지고(먼 거리일수록 탄이 더 떨어진다) 폭이 줄어든다(같은 표적이 멀수록 작게 보인다).
# (모델 단위, 정조준 거리에서 보았을 때. 항목의 뜻은 gen_scope_3x.py 참고)
#   tick_up = 위쪽 세로선의 길이 (가로선보다 짧다),  stem_start = 아래쪽 세로선이 시작하는 곳 (0 = 가운데부터)
RETICLE = {"tick_in": 0.0, "tick_out": 0.3, "tick_up": 0.15, "tick_width": 0.006,
           "drop_start": 0.05, "drop_spacing": 0.04, "drop_growth": 0.012, "drop_width": 0.07, "drop_count": 5,
           "drop_thickness": 0.006, "stem_width": 0.006, "stem_start": 0.0}

g.MATS["rubber"] = ((22, 22, 24, 255), 0)        # 대물부·접안부 끝의 고무
HOUSE0, HOUSE1 = 21.3, 22.75       # 프리즘 집의 앞·뒤

# ================================================================ 받침: 몸통과 한 덩어리. 고리 없이 넓은 기둥으로 받친다
sym("base", "body", 20.75, 23.25, 1.74, 2.3, 1.62)
sym("base_lug_front", "body", 20.62, 20.75, 1.9, 2.24, 1.3)
sym("base_lug_rear", "body", 23.25, 23.38, 1.9, 2.24, 1.3)
box("clamp_fixed", "pin", 20.85, 23.15, 1.55, 2.05, -0.95, -0.81)
box("clamp_jaw", "pin", 21.05, 22.95, 1.55, 2.1, 0.81, 0.96)
for _i, _l in enumerate((21.25, 22.75)):     # 손으로 돌리는 큰 조임 나사 둘 (받침 단 + 손잡이 + 홈)
    octa(f"thumbscrew_{_i}_seat", "pin", "x", (1.0, 1.9, _l), 0.44, 0.96, 1.06)
    octa(f"thumbscrew_{_i}", "knob", "x", (1.0, 1.9, _l), 0.66, 1.06, 1.36)
    box(f"thumbscrew_{_i}_slot", "dark", _l - 0.05, _l + 0.05, 1.64, 2.16, 1.36, 1.372)
    octa(f"thumbscrew_{_i}_nut", "pin", "x", (-1.0, 1.9, _l), 0.34, -1.05, -0.95)
# 기둥: 아래가 넓고 위로 좁아지며, 가운데를 가로로 뚫어 무게를 줄인 모양
sym("pedestal_foot", "body", 20.95, 23.05, 2.3, 2.52, 1.42)
sym("pedestal", "body", 21.15, 22.9, 2.52, HC - BODY_R + 0.14, 1.14)
for _sgn, _n in ((-1, "l"), (1, "r")):
    _xa, _xb = sorted((_sgn * 0.57, _sgn * 0.582))
    box(f"pedestal_slot_{_n}", "dark", 21.5, 22.55, 2.66, 2.92, _xa, _xb)
    box(f"pedestal_slot_rim_{_n}", "pin", 21.44, 22.61, 2.6, 2.98, *sorted((_sgn * 0.57, _sgn * 0.576)))
sym("pedestal_front", "pin", 21.1, 21.15, 2.56, HC - BODY_R, 0.9)
# ================================================================ 몸통과 목
# 굵기가 다른 통이 만나는 곳은 두 통의 벽이 반지름 방향으로 겹쳐야 한다 (안 겹치면 그 사이로 뒤가 비친다)
ring("body", "tube", 21.3, 23.24, BODY_R, BODY_WALL)
ring("neck", "tube", 20.6, 21.36, NECK_R, NECK_WALL)
ring("neck_band_0", "pin", 20.82, 20.9, NECK_R + 0.04, 0.09)
ring("neck_band_1", "pin", 21.02, 21.1, NECK_R + 0.04, 0.09)
# 프리즘 집: 둥근 몸통을 감싼 각진 덩어리. 통 속을 가로지르지 않게 바깥쪽에만 판을 댄다 (위, 양옆, 비스듬한 모서리 넷)
_flat = BODY_R + 0.1                # 판의 바깥면까지의 거리
_inner = BODY_R - 0.16              # 판이 통에 묻히는 깊이
sym("house_top", "body", HOUSE0, HOUSE1, HC + _inner, HC + _flat, 1.0)
box("house_left", "body", HOUSE0, HOUSE1, HC - 0.5, HC + 0.5, -_flat, -_inner)
box("house_right", "body", HOUSE0, HOUSE1, HC - 0.5, HC + 0.5, _inner, _flat)
_d = (_flat + _inner) / 2 * math.sqrt(0.5)          # 모서리 판의 중심 (45도 방향)
for _sx, _sh, _n in ((-1, 1, "ul"), (1, 1, "ur"), (-1, -1, "ll"), (1, -1, "lr")):
    box(f"house_corner_{_n}", "body", HOUSE0 + 0.004, HOUSE1 - 0.004, HC + _sh * _d - (_flat - _inner) / 2,
        HC + _sh * _d + (_flat - _inner) / 2, _sx * _d - 0.36, _sx * _d + 0.36,
        rot=("z", -45 * _sx * _sh, (_sx * _d, HC + _sh * _d, (HOUSE0 + HOUSE1) / 2)))
sym("house_front_band", "pin", HOUSE0 - 0.02, HOUSE0 + 0.08, HC + _flat, HC + _flat + 0.03, 1.02)
sym("house_rear_band", "pin", HOUSE1 - 0.08, HOUSE1 + 0.02, HC + _flat, HC + _flat + 0.03, 1.02)
# ================================================================ 대물부: 크게 벌어지는 단과 긴 햇빛 가리개, 끝의 고무 테
_step_r = BELL_R - BELL_WALL + 0.07
ring("bell_step", "tube", 20.5, 20.72, _step_r, _step_r - NECK_R + 0.1)
ring("bell", "tube", FRONT + 0.16, 20.6, BELL_R, BELL_WALL)
ring("bell_rubber", "rubber", FRONT, FRONT + 0.3, BELL_R + 0.05, BELL_WALL + 0.07)
ring("bell_band", "pin", 20.3, 20.42, BELL_R + 0.03, 0.08)
ring("bell_groove_0", "dark", 19.8, 19.86, BELL_R + 0.004, 0.03)
ring("bell_groove_1", "dark", 20.0, 20.06, BELL_R + 0.004, 0.03)
# ================================================================ 윗면: 집광 띠와 작은 레일
# 붉은 집광 띠: 프리즘 집 위에서 대물부 위까지 앞으로 뻗는다 (낮에 조준선을 밝히는 부분).
# 받침은 가는 목 위도 지나가므로, 아래쪽을 목의 윗면보다 깊이 내려서 뜨지 않게 한다
sym("fiber_bed", "pin", 20.3, 21.72, HC + NECK_R - 0.1, HC + BELL_R + 0.03, 0.36)
sym("fiber", "red", 20.36, 21.66, HC + BELL_R + 0.03, HC + BELL_R + 0.08, 0.2, emission=12)
for _i, _l in enumerate((20.28, 20.78, 21.24, 21.66)):     # 띠를 잡는 가로 걸쇠
    sym(f"fiber_clip_{_i}", "pin", _l, _l + 0.07, HC + BELL_R + 0.0, HC + BELL_R + 0.1, 0.4)
# 프리즘 집 뒤쪽 위의 짧은 레일 (작은 보조 조준기를 올리는 자리): 받침과 톱니
sym("top_rail_base", "body", 21.78, HOUSE1 - 0.02, HC + _flat, HC + _flat + 0.1, 0.72)
for _i in range(4):
    _l = 21.84 + _i * 0.22
    sym(f"top_rail_tooth_{_i}", "pin", _l, _l + 0.12, HC + _flat + 0.1, HC + _flat + 0.19, 0.76)
# ================================================================ 조절부: 덮개를 씌운 낮은 손잡이 (위 앞쪽, 오른쪽)와 분실 방지 줄
octa("turret_top_seat", "pin", "H", (0, 0, 21.55), 0.66, HC + _flat, HC + _flat + 0.06)
octa("turret_top", "knob", "H", (0, 0, 21.55), 0.54, HC + _flat + 0.06, HC + _flat + 0.3)
sym("turret_top_slot", "dark", 21.51, 21.59, HC + _flat + 0.3, HC + _flat + 0.312, 0.36)
octa("turret_right_seat", "pin", "x", (0, HC, 22.0), 0.66, _flat, _flat + 0.06)
octa("turret_right", "knob", "x", (0, HC, 22.0), 0.54, _flat + 0.06, _flat + 0.3)
box("turret_right_slot", "dark", 21.96, 22.04, HC - 0.18, HC + 0.18, _flat + 0.3, _flat + 0.312)
box("lanyard", "pin", 21.6, 21.95, HC + 0.3, HC + 0.34, _flat, _flat + 0.03)
box("lanyard_post", "pin", 21.58, 21.64, HC + 0.3, HC + _flat, _flat - 0.02, _flat + 0.03)
# 왼쪽 옆면: 제원 표시판과 고정 나사
box("plate_left", "pin", 21.6, 22.5, HC - 0.26, HC + 0.26, -_flat - 0.02, -_flat + 0.02)
box("plate_left_line_0", "white", 21.72, 22.38, HC + 0.08, HC + 0.13, -_flat - 0.032, -_flat - 0.02)
box("plate_left_line_1", "white", 21.72, 22.14, HC - 0.04, HC + 0.0, -_flat - 0.032, -_flat - 0.02)
box("plate_left_line_2", "white", 21.72, 22.26, HC - 0.15, HC - 0.11, -_flat - 0.032, -_flat - 0.02)
for _i, _l in enumerate((21.42, 22.64)):
    box(f"house_screw_{_i}", "dark", _l - 0.05, _l + 0.05, HC - 0.4, HC - 0.3, -_flat - 0.008, -_flat)
# ================================================================ 접안부: 조금 굵고, 끝에 고무 눈받침
ring("eyepiece", "tube", 23.2, REAR - 0.08, EYE_R, EYE_WALL)
ring("eyepiece_band", "pin", 23.3, 23.4, EYE_R + 0.03, 0.08)
ring("eyepiece_groove", "dark", 23.56, 23.62, EYE_R + 0.004, 0.03)
ring("eyepiece_lip", "rubber", REAR - 0.16, REAR, EYE_R + 0.05, 0.17)


if __name__ == "__main__":
    g.export("scope_4x", MOUNT, (0, HC, REAR + 0.04), RETICLE, LENS_R, eye_distance=0.16, fov_scale=1.0,
             # 렌즈·입구·왜곡의 뜻은 gen_scope_2x.py 와 같다. 배율이 높은 만큼 가장자리 왜곡을 조금 더 준다
             lens={"radius": round(CORNER_R + 0.06, 4), "magnification": 4.0, "depth": 0.45,
                   "aperture_radius": round(CORNER_R + 0.012, 4), "aperture_depth": 0.12,
                   "distortion": -0.18})
