"""15배율 가변 스코프 모델 생성기 (8~15배).

실행:  python gen_scope_15x.py
결과:  models/item/scope_15x.json, part/scope_15x.json, textures/item/scope_15x.png, items/scope_15x.json

만드는 방법과 좌표계는 gen_red_dot.py 와 같고, 그 스크립트의 도구를 그대로 쓴다. 렌즈를 다루는 방식은 gen_scope_2x.py 와 같다.
가장 크고 긴 초장거리 스코프다: 8배율보다 훨씬 큰 대물부가 길게 이어지고 햇빛 가리개도 길다.
조절 손잡이는 높고, 왼쪽에 큰 초점 조절 바퀴가 있다. 받침 하나가 앞으로 길게 뻗은 일체형 마운트.
조준선은 유리에 새긴 검은 가는 십자선이다: 가운데에 떠 있는 점, 촘촘한 눈금, 바깥쪽(좌·우·아래)의 굵은 기둥.
배율은 조준 중 마우스 휠로 최소(min_magnification)와 최대(magnification) 사이를 조절한다.
"""
import math

import gen_red_dot as g

g.elements.clear()                 # 레드도트의 부품을 비우고 새로 쌓는다
box, sym, octa, ring = g.box, g.sym, g.octa, g.ring
g.MATS["rubber"] = ((22, 22, 24, 255), 0)

HC = 4.8                           # 경통 중심 높이 (큰 대물부가 레일에 닿지 않게 높이 올린다)
g.HC = HC                          # ring 이 쓰는 중심 높이
CL = 21.6                          # 조절부의 길이 방향 중심
MOUNT = (0, 2.1, 21.9)             # 레일 윗면에 얹히는 점
TUBE_R, TUBE_WALL = 0.98, 0.1      # 굵은 경통
BELL_R, BELL_WALL = 1.92, 0.17     # 대물부 (아주 크다)
EYE_R, EYE_WALL = 1.16, 0.2        # 접안부
FRONT = 15.4                       # 햇빛 가리개의 맨 앞
REAR = 24.15                       # 접안부의 맨 뒤
LENS_R = EYE_R - EYE_WALL          # 렌즈 = 접안부의 구멍 (16각형의 변 가운데까지)
CORNER_R = LENS_R / math.cos(math.pi / 16)   # 그 구멍의 모서리까지
# 조준선: 초장거리용 눈금 십자선. 유리에 새긴 검은 선이다 (빛을 내지 않는다).
#  - 한가운데에 작은 점이 떠 있고, 그 둘레는 조금 비어 있다 (표적을 가리지 않게).
#  - 가로선에는 좌우로, 세로선에는 아래로 일정한 간격의 눈금이 촘촘히 달린다.
#  - 바깥쪽(좌·우·아래)은 굵은 기둥이다. 위쪽에는 기둥이 없고, 가는 선이 시야 끝까지 올라간다.
# (모델 단위, 정조준 거리에서 보았을 때. 항목의 뜻은 gen_scope_3x.py, gen_scope_4x.py 참고)
#   side_count / side_spacing / side_height = 가로선 위 좌우 눈금의 개수(한쪽), 간격, 높이
#   post_start / post_width = 굵은 기둥이 시작하는 거리와 굵기
#   drop_taper = 아래 눈금이 내려갈수록 좁아지는 비율 (0 이면 모두 같은 폭)
RETICLE = {"dot": 0.0055, "tick_in": 0.014, "tick_out": 0.86, "tick_width": 0.0046,
           "side_count": 8, "side_spacing": 0.036, "side_height": 0.024,
           "drop_start": 0.036, "drop_spacing": 0.036, "drop_width": 0.024, "drop_count": 8,
           "drop_thickness": 0.0046, "drop_taper": 0.0,
           "post_start": 0.36, "post_width": 0.02,
           "color": [0.02, 0.02, 0.02]}

def turret_marks(name, d, h0, h_short, h_long, half_width=0.011, step=15, reach=60):
    """위쪽 손잡이(팔각 기둥, 지름 d)의 둘레를 따라 눈금을 두른다. 쏘는 사람 쪽(뒤)을 가운데로 좌우 reach 도까지.
    눈금마다 가장 가까운 면 위에 놓고 그 면의 방향으로 돌려서, 기둥의 둥근 둘레를 따라 붙는다. 가운데 눈금은 길다."""
    for i, ang in enumerate(range(-reach, reach + 1, step)):
        face = 45 * round(ang / 45)                       # 이 눈금이 놓이는 면의 방향
        along = d / 2 * math.tan(math.radians(ang - face))   # 그 면 위에서 가운데로부터의 거리
        box(f"{name}_{i}", "white", CL + d / 2, CL + d / 2 + 0.012, h0, h_long if ang == 0 else h_short,
            along - half_width, along + half_width, rot=("y", face, (0, h0, CL)) if face else None)


# ================================================================ 마운트: 받침 하나가 앞으로 길게 뻗고, 그 위에 고리 둘
sym("base", "body", 20.7, 23.2, 1.74, 2.28, 1.56)
box("clamp_fixed", "pin", 20.8, 23.1, 1.55, 2.05, -0.92, -0.78)
box("clamp_jaw", "pin", 21.0, 22.9, 1.55, 2.1, 0.78, 0.93)
for _i, _l in enumerate((21.1, 22.0, 22.85)):
    octa(f"clamp_bolt_{_i}", "knob", "x", (1.05, 1.86, _l), 0.4, 0.93, 1.16)
    box(f"clamp_bolt_{_i}_slot", "dark", _l - 0.04, _l + 0.04, 1.73, 1.99, 1.16, 1.172)
# 받침 위의 긴 팔: 앞쪽 고리를 받치려고 레일보다 앞으로 뻗는다
sym("arm", "body", 19.9, 23.0, 2.28, 2.62, 1.1)
sym("arm_rib", "pin", 20.2, 22.8, 2.62, 2.7, 0.5)
for _i, _l in enumerate((20.3, 22.45)):
    sym(f"ring_post_{_i}", "body", _l - 0.22, _l + 0.22, 2.62, HC - TUBE_R + 0.02, 0.86)
    ring(f"ring_{_i}", "body", _l - 0.22, _l + 0.22, TUBE_R + 0.12, 0.17)
    for _j, _x in enumerate((-0.32, 0.32)):
        box(f"ring_screw_{_i}_{_j}", "dark", _l - 0.07, _l + 0.07, HC + TUBE_R + 0.11, HC + TUBE_R + 0.128, _x - 0.07, _x + 0.07)
# ================================================================ 경통
# 굵기가 다른 통이 만나는 곳은 두 통의 벽이 반지름 방향으로 겹쳐야 한다 (안 겹치면 그 사이로 뒤가 비친다)
ring("tube", "tube", 19.6, 23.3, TUBE_R, TUBE_WALL)
# 대물부: 경통에서 두 단으로 굵어진 뒤 길게 이어지고, 앞에 긴 햇빛 가리개와 고무 테가 달린다
_mid_r = 1.3
_wide_r = 1.62
ring("bell_step_0", "tube", 19.4, 19.7, _mid_r, _mid_r - TUBE_R + 0.1)
ring("bell_step_1", "tube", 19.1, 19.46, _wide_r, _wide_r - _mid_r + 0.12)
ring("bell_step_2", "tube", 18.8, 19.16, BELL_R - 0.06, BELL_R - 0.06 - _wide_r + 0.12)
ring("bell", "tube", 17.0, 18.9, BELL_R, BELL_WALL)
ring("bell_band_0", "pin", 18.6, 18.72, BELL_R + 0.03, 0.08)
ring("bell_band_1", "pin", 17.1, 17.22, BELL_R + 0.03, 0.08)
ring("shade", "tube", FRONT + 0.1, 17.06, BELL_R - 0.03, BELL_WALL - 0.03)
for _i in range(4):
    ring(f"shade_groove_{_i}", "dark", 15.9 + _i * 0.25, 15.96 + _i * 0.25, BELL_R - 0.026, 0.03)
ring("shade_lip", "rubber", FRONT, FRONT + 0.2, BELL_R + 0.02, BELL_WALL + 0.04)
# 조절부 몸통: 경통 가운데의 굵은 마디
ring("saddle", "tube", CL - 0.5, CL + 0.5, TUBE_R + 0.12, 0.18)
# 배율 조절 고리: 접안부 앞의 굵은 띠와 홈, 돌리는 손잡이(위로 솟은 지느러미)
ring("zoom_ring", "pin", 22.84, 23.28, TUBE_R + 0.11, 0.14)
for _i in range(4):
    ring(f"zoom_groove_{_i}", "dark", 22.9 + _i * 0.1, 22.93 + _i * 0.1, TUBE_R + 0.114, 0.03)
sym("zoom_fin", "knob", 22.96, 23.18, HC + TUBE_R + 0.05, HC + TUBE_R + 0.56, 0.18)
sym("zoom_fin_tip", "pin", 22.94, 23.2, HC + TUBE_R + 0.56, HC + TUBE_R + 0.62, 0.22)
box("zoom_mark", "white", 22.76, 22.82, HC + TUBE_R - 0.002, HC + TUBE_R + 0.012, -0.03, 0.03)
# 접안부: 굵고, 끝에 고무 눈받침
ring("eyepiece_step", "tube", 23.24, 23.42, EYE_R - 0.06, EYE_R - 0.06 - TUBE_R + 0.1)
ring("eyepiece", "tube", 23.36, REAR - 0.08, EYE_R, EYE_WALL)
ring("eyepiece_band", "pin", 23.5, 23.6, EYE_R + 0.03, 0.08)
ring("eyepiece_groove_0", "dark", 23.72, 23.78, EYE_R + 0.004, 0.03)
ring("eyepiece_groove_1", "dark", 23.84, 23.9, EYE_R + 0.004, 0.03)
ring("eyepiece_lip", "rubber", REAR - 0.16, REAR, EYE_R + 0.05, 0.17)
# ================================================================ 조절 손잡이: 위(상하)와 오른쪽(좌우)은 높고 눈금이 있다
_s = TUBE_R + 0.12                  # 조절부 몸통의 바깥 반지름
octa("turret_top_base", "pin", "H", (0, 0, CL), 0.84, HC + _s - 0.06, HC + _s + 0.14)
octa("turret_top", "knob", "H", (0, 0, CL), 0.72, HC + _s + 0.14, HC + _s + 0.9)
octa("turret_top_cap", "pin", "H", (0, 0, CL), 0.56, HC + _s + 0.9, HC + _s + 0.98)
sym("turret_top_slot", "dark", CL - 0.04, CL + 0.04, HC + _s + 0.98, HC + _s + 0.992, 0.4)
# 손잡이 둘레의 눈금: 뒷면만이 아니라 팔각 기둥의 둘레를 따라 두른다
turret_marks("turret_top_mark", 0.72, HC + _s + 0.22, HC + _s + 0.36, HC + _s + 0.48)
octa("turret_right_base", "pin", "x", (0, HC, CL), 0.84, _s - 0.06, _s + 0.14)
octa("turret_right", "knob", "x", (0, HC, CL), 0.72, _s + 0.14, _s + 0.7)
octa("turret_right_cap", "pin", "x", (0, HC, CL), 0.56, _s + 0.7, _s + 0.78)
box("turret_right_slot", "dark", CL - 0.04, CL + 0.04, HC - 0.2, HC + 0.2, _s + 0.78, _s + 0.792)
# 왼쪽의 큰 초점 조절 바퀴: 굵은 축 위에 넓고 납작한 바퀴, 가장자리에 눈금
octa("focus_hub", "pin", "x", (0, HC, CL), 0.7, -_s - 0.2, -_s + 0.06)
octa("focus_wheel", "knob", "x", (0, HC, CL), 1.5, -_s - 0.38, -_s - 0.2)
octa("focus_cap", "pin", "x", (0, HC, CL), 0.6, -_s - 0.46, -_s - 0.38)
box("focus_mark", "white", CL - 0.03, CL + 0.03, HC + 0.75, HC + 0.762, -_s - 0.36, -_s - 0.22)


if __name__ == "__main__":
    g.export("scope_15x", MOUNT, (0, HC, REAR + 0.04), RETICLE, LENS_R, eye_distance=0.16, fov_scale=1.0,
             # 렌즈·입구·왜곡의 뜻은 gen_scope_2x.py 와 같다.
             # 가변 배율: magnification 이 최대, min_magnification 이 최소. 조준 중 마우스 휠로 그 사이를 조절한다
             lens={"radius": round(CORNER_R + 0.06, 4), "magnification": 15.0, "min_magnification": 8.0, "depth": 0.45,
                   "aperture_radius": round(CORNER_R + 0.012, 4), "aperture_depth": 0.12,
                   "distortion": -0.24})
