"""6배율 가변 스코프 모델 생성기 (3~6배).

실행:  python gen_scope_6x.py
결과:  models/item/scope_6x.json, part/scope_6x.json, textures/item/scope_6x.png, items/scope_6x.json

만드는 방법과 좌표계는 gen_red_dot.py 와 같고, 그 스크립트의 도구를 그대로 쓴다. 렌즈를 다루는 방식은 gen_scope_2x.py 와 같다.
길고 가는 경통에 큰 대물부와 긴 햇빛 가리개, 높은 조절 손잡이 셋, 접안부 앞의 배율 조절 고리(돌리는 손잡이 포함)가 있는
저격용 가변 배율 스코프다. 높은 고리 둘로 올린다. 조준선은 가는 십자선에 거리 보정 눈금이 달린 형태다.
배율은 part 의 lens 에 최소(min_magnification)와 최대(magnification)를 적고, 조준 중 마우스 휠로 그 사이를 조절한다.
"""
import math

import gen_red_dot as g

g.elements.clear()                 # 레드도트의 부품을 비우고 새로 쌓는다
box, sym, octa, ring = g.box, g.sym, g.octa, g.ring
g.MATS["rubber"] = ((22, 22, 24, 255), 0)

HC = 4.3                           # 경통 중심 높이 (큰 대물부가 레일에 닿지 않게 높이 올린다)
g.HC = HC                          # ring 이 쓰는 중심 높이
CL = 21.7                          # 조절부의 길이 방향 중심
MOUNT = (0, 2.1, 21.9)             # 레일 윗면에 얹히는 점
TUBE_R, TUBE_WALL = 0.9, 0.1
BELL_R, BELL_WALL = 1.46, 0.15     # 대물부
EYE_R, EYE_WALL = 1.12, 0.2        # 접안부
FRONT = 17.9                       # 햇빛 가리개의 맨 앞
REAR = 24.1                        # 접안부의 맨 뒤
LENS_R = EYE_R - EYE_WALL          # 렌즈 = 접안부의 구멍 (16각형의 변 가운데까지)
CORNER_R = LENS_R / math.cos(math.pi / 16)   # 그 구멍의 모서리까지
# 조준선: 가는 십자선. 가로선과 위쪽 세로선은 길고, 아래쪽 세로선에는 거리 보정 눈금이 촘촘히 달린다.
# 가운데에는 아주 작은 점. (모델 단위, 정조준 거리에서 보았을 때. 항목의 뜻은 gen_scope_3x.py, gen_scope_4x.py 참고)
RETICLE = {"dot": 0.006, "tick_in": 0.02, "tick_out": 0.7, "tick_up": 0.7, "tick_width": 0.005,
           "drop_start": 0.045, "drop_spacing": 0.036, "drop_growth": 0.008, "drop_width": 0.06, "drop_count": 7,
           "drop_thickness": 0.005, "stem_width": 0.005, "stem_start": 0.02,
           # 색: 유리에 새긴 검은 조준선이고, 한가운데의 점만 빨갛게 불이 들어온다 (실물 저배율 가변 스코프의 방식)
           "color": [0.02, 0.02, 0.02], "lit_color": [1.0, 0.17, 0.14], "lit_radius": 0.012}

def turret_marks(name, d, h0, h_short, h_long, half_width=0.011, step=15, reach=60):
    """위쪽 손잡이(팔각 기둥, 지름 d)의 둘레를 따라 눈금을 두른다. 쏘는 사람 쪽(뒤)을 가운데로 좌우 reach 도까지.
    눈금마다 가장 가까운 면 위에 놓고 그 면의 방향으로 돌려서, 기둥의 둥근 둘레를 따라 붙는다. 가운데 눈금은 길다."""
    for i, ang in enumerate(range(-reach, reach + 1, step)):
        face = 45 * round(ang / 45)                       # 이 눈금이 놓이는 면의 방향
        along = d / 2 * math.tan(math.radians(ang - face))   # 그 면 위에서 가운데로부터의 거리
        box(f"{name}_{i}", "white", CL + d / 2, CL + d / 2 + 0.012, h0, h_long if ang == 0 else h_short,
            along - half_width, along + half_width, rot=("y", face, (0, h0, CL)) if face else None)


# ================================================================ 마운트: 받침 하나에 높은 고리 둘
sym("base", "body", 20.6, 23.2, 1.74, 2.28, 1.56)
box("clamp_fixed", "pin", 20.7, 23.1, 1.55, 2.05, -0.92, -0.78)
box("clamp_jaw", "pin", 20.9, 22.9, 1.55, 2.1, 0.78, 0.93)
for _i, _l in enumerate((20.95, 22.5)):     # 뒤쪽 고리는 배율 조절 고리와 겹치지 않게 앞으로 둔다
    octa(f"clamp_bolt_{_i}", "knob", "x", (1.05, 1.86, _l), 0.42, 0.93, 1.16)
    box(f"clamp_bolt_{_i}_slot", "dark", _l - 0.04, _l + 0.04, 1.72, 2.0, 1.16, 1.172)
    # 고리 받침(아래가 넓다)과 경통을 감싸는 고리, 위쪽의 조임 나사 둘
    sym(f"ring_foot_{_i}", "body", _l - 0.24, _l + 0.24, 2.28, 2.6, 1.2)
    sym(f"ring_post_{_i}", "body", _l - 0.2, _l + 0.2, 2.6, HC - TUBE_R + 0.02, 0.8)
    ring(f"ring_{_i}", "body", _l - 0.2, _l + 0.2, TUBE_R + 0.11, 0.16)
    for _j, _x in enumerate((-0.3, 0.3)):
        box(f"ring_screw_{_i}_{_j}", "dark", _l - 0.07, _l + 0.07, HC + TUBE_R + 0.1, HC + TUBE_R + 0.118, _x - 0.07, _x + 0.07)
sym("base_bridge", "body", 21.2, 22.5, 2.28, 2.44, 1.0)
# ================================================================ 경통
# 굵기가 다른 통이 만나는 곳은 두 통의 벽이 반지름 방향으로 겹쳐야 한다 (안 겹치면 그 사이로 뒤가 비친다)
ring("tube", "tube", 20.2, 23.3, TUBE_R, TUBE_WALL)
# 대물부: 경통에서 두 단으로 굵어진 뒤 길게 이어지고, 앞에 햇빛 가리개와 고무 테가 달린다
_mid_r = 1.16
ring("bell_step_0", "tube", 20.0, 20.3, _mid_r, _mid_r - TUBE_R + 0.1)
ring("bell_step_1", "tube", 19.72, 20.06, BELL_R - 0.06, BELL_R - 0.06 - _mid_r + 0.12)
ring("bell", "tube", 18.8, 19.8, BELL_R, BELL_WALL)
ring("bell_band", "pin", 19.5, 19.62, BELL_R + 0.03, 0.08)
ring("shade", "tube", FRONT + 0.1, 18.86, BELL_R - 0.03, BELL_WALL - 0.03)
ring("shade_groove", "dark", 18.3, 18.36, BELL_R - 0.026, 0.03)
ring("shade_lip", "rubber", FRONT, FRONT + 0.2, BELL_R + 0.02, BELL_WALL + 0.04)
# 조절부 몸통: 경통 가운데의 굵은 마디
ring("saddle", "tube", CL - 0.46, CL + 0.46, TUBE_R + 0.12, 0.18)
# 배율 조절 고리: 접안부 앞의 굵은 띠와 홈, 돌리는 손잡이(위로 솟은 지느러미)
ring("zoom_ring", "pin", 22.86, 23.26, TUBE_R + 0.11, 0.14)
for _i in range(4):
    ring(f"zoom_groove_{_i}", "dark", 22.91 + _i * 0.09, 22.94 + _i * 0.09, TUBE_R + 0.114, 0.03)
sym("zoom_fin", "knob", 22.96, 23.16, HC + TUBE_R + 0.05, HC + TUBE_R + 0.5, 0.16)
sym("zoom_fin_tip", "pin", 22.94, 23.18, HC + TUBE_R + 0.5, HC + TUBE_R + 0.56, 0.2)
box("zoom_mark", "white", 22.78, 22.84, HC + TUBE_R - 0.002, HC + TUBE_R + 0.012, -0.03, 0.03)
# 접안부: 굵고, 끝에 고무 눈받침
ring("eyepiece_step", "tube", 23.22, 23.4, EYE_R - 0.06, EYE_R - 0.06 - TUBE_R + 0.1)
ring("eyepiece", "tube", 23.34, REAR - 0.08, EYE_R, EYE_WALL)
ring("eyepiece_band", "pin", 23.46, 23.56, EYE_R + 0.03, 0.08)
ring("eyepiece_groove", "dark", 23.7, 23.76, EYE_R + 0.004, 0.03)
ring("eyepiece_lip", "rubber", REAR - 0.16, REAR, EYE_R + 0.05, 0.17)
# ================================================================ 조절 손잡이: 위(상하), 오른쪽(좌우), 왼쪽(초점). 높고 눈금이 있다
_s = TUBE_R + 0.12                  # 조절부 몸통의 바깥 반지름
octa("turret_top_base", "pin", "H", (0, 0, CL), 0.76, HC + _s - 0.06, HC + _s + 0.12)
octa("turret_top", "knob", "H", (0, 0, CL), 0.64, HC + _s + 0.12, HC + _s + 0.62)
octa("turret_top_cap", "pin", "H", (0, 0, CL), 0.5, HC + _s + 0.62, HC + _s + 0.7)
sym("turret_top_slot", "dark", CL - 0.04, CL + 0.04, HC + _s + 0.7, HC + _s + 0.712, 0.36)
# 손잡이 둘레의 눈금: 뒷면만이 아니라 팔각 기둥의 둘레를 따라 두른다
turret_marks("turret_top_mark", 0.64, HC + _s + 0.2, HC + _s + 0.32, HC + _s + 0.42)
octa("turret_right_base", "pin", "x", (0, HC, CL), 0.76, _s - 0.06, _s + 0.12)
octa("turret_right", "knob", "x", (0, HC, CL), 0.64, _s + 0.12, _s + 0.62)
octa("turret_right_cap", "pin", "x", (0, HC, CL), 0.5, _s + 0.62, _s + 0.7)
box("turret_right_slot", "dark", CL - 0.04, CL + 0.04, HC - 0.18, HC + 0.18, _s + 0.7, _s + 0.712)
octa("turret_left_base", "pin", "x", (0, HC, CL), 0.7, -_s - 0.1, -_s + 0.06)
octa("turret_left", "knob", "x", (0, HC, CL), 0.6, -_s - 0.5, -_s - 0.1)
octa("turret_left_cap", "pin", "x", (0, HC, CL), 0.44, -_s - 0.58, -_s - 0.5)
box("turret_left_mark", "white", CL - 0.03, CL + 0.03, HC + 0.3, HC + 0.312, -_s - 0.44, -_s - 0.16)


if __name__ == "__main__":
    g.export("scope_6x", MOUNT, (0, HC, REAR + 0.04), RETICLE, LENS_R, eye_distance=0.16, fov_scale=1.0,
             # 렌즈·입구·왜곡의 뜻은 gen_scope_2x.py 와 같다.
             # 가변 배율: magnification 이 최대, min_magnification 이 최소. 조준 중 마우스 휠로 그 사이를 조절한다
             lens={"radius": round(CORNER_R + 0.06, 4), "magnification": 6.0, "min_magnification": 3.0, "depth": 0.45,
                   "aperture_radius": round(CORNER_R + 0.012, 4), "aperture_depth": 0.12,
                   "distortion": -0.2})
