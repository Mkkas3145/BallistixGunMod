"""3배율 스코프 모델 생성기.

실행:  python gen_scope_3x.py
결과:  models/item/scope_3x.json, part/scope_3x.json, textures/item/scope_3x.png, items/scope_3x.json

만드는 방법과 좌표계는 gen_red_dot.py 와 같고, 그 스크립트의 도구를 그대로 쓴다. 렌즈를 다루는 방식은 gen_scope_2x.py 와 같다.
2배율보다 길고, 앞쪽에 굵은 대물부가 있으며, 조절 손잡이가 높다. 조준선은 ACOG 식 셰브론에 거리 보정 눈금이 달린 형태다.
"""
import math

import gen_red_dot as g

g.elements.clear()                 # 레드도트의 부품을 비우고 새로 쌓는다
box, sym, octa, ring = g.box, g.sym, g.octa, g.ring

HC = 4.05                          # 경통 중심 높이 (굵은 대물부가 레일에 닿지 않게 2배율보다 조금 높다)
g.HC = HC                          # ring 이 쓰는 중심 높이
CL = 22.0                          # 조절부의 길이 방향 중심
MOUNT = (0, 2.1, 21.9)             # 레일 윗면에 얹히는 점
TUBE_R, TUBE_WALL = 0.92, 0.1
BELL_R, BELL_WALL = 1.22, 0.14     # 대물부
EYE_R, EYE_WALL = 1.08, 0.2        # 접안부
FRONT = 19.6                       # 대물부의 맨 앞
REAR = 24.0                        # 접안부의 맨 뒤
LENS_R = EYE_R - EYE_WALL          # 렌즈 = 접안부의 구멍 (16각형의 변 가운데까지)
CORNER_R = LENS_R / math.cos(math.pi / 16)   # 그 구멍의 모서리까지
# 조준선: ACOG 식 셰브론. 붉은 ∧ 모양의 꼭짓점이 조준점이고, 그 아래로 가는 세로선과 거리 보정 가로 눈금이 내려간다.
# 눈금은 아래로 갈수록 간격이 벌어지고(먼 거리일수록 탄이 더 떨어진다) 폭이 줄어든다.
# (모델 단위, 정조준 거리에서 보았을 때)
#   chevron_height / chevron_width / chevron_thickness = 셰브론의 높이, 아래쪽 벌어진 반폭, 선 굵기
#   drop_start = 첫 눈금까지의 거리,  drop_spacing = 눈금 간격,  drop_growth = 눈금마다 간격이 늘어나는 양
#   stem_width = 눈금들을 잇는 세로선의 굵기
RETICLE = {"chevron_height": 0.05, "chevron_width": 0.034, "chevron_thickness": 0.013,
           "drop_start": 0.085, "drop_spacing": 0.045, "drop_growth": 0.014, "drop_width": 0.075, "drop_count": 4,
           "drop_thickness": 0.006, "stem_width": 0.005}

# ================================================================ 마운트: 받침 하나에 고리 둘
sym("base", "body", 20.9, 23.1, 1.74, 2.28, 1.56)
box("clamp_fixed", "pin", 21.0, 23.0, 1.55, 2.05, -0.92, -0.78)
box("clamp_jaw", "pin", 21.2, 22.8, 1.55, 2.1, 0.78, 0.93)
for _i, _l in enumerate((21.35, 22.65)):
    octa(f"clamp_bolt_{_i}", "knob", "x", (1.05, 1.86, _l), 0.42, 0.93, 1.16)
    box(f"clamp_bolt_{_i}_slot", "dark", _l - 0.04, _l + 0.04, 1.72, 2.0, 1.16, 1.172)
    # 고리 받침과 경통을 감싸는 고리, 위쪽의 조임 나사
    sym(f"ring_post_{_i}", "body", _l - 0.2, _l + 0.2, 2.28, HC - TUBE_R + 0.02, 0.9)
    ring(f"ring_{_i}", "body", _l - 0.19, _l + 0.19, TUBE_R + 0.1, 0.15)
    sym(f"ring_cap_{_i}", "pin", _l - 0.12, _l + 0.12, HC + TUBE_R + 0.08, HC + TUBE_R + 0.16, 0.5)
sym("base_bridge", "body", 21.55, 22.45, 2.28, 2.46, 1.1)
# ================================================================ 경통
ring("tube", "tube", 20.9, 23.24, TUBE_R, TUBE_WALL)
# 대물부: 앞으로 갈수록 굵어지는 두 단과 맨 앞의 테.
# 굵기가 다른 통이 만나는 곳은 두 통의 벽이 반지름 방향으로 겹쳐야 한다. 안 겹치면 그 사이로 뒤가 비친다.
# 이음 단은 경통의 바깥(TUBE_R)부터 대물부의 벽 안쪽(BELL_R - BELL_WALL 보다 바깥)까지를 한 번에 덮는다
_step_r = BELL_R - BELL_WALL + 0.07
ring("bell_step", "tube", 20.8, 21.02, _step_r, _step_r - TUBE_R + 0.08)
ring("bell", "tube", FRONT + 0.14, 20.9, BELL_R, BELL_WALL)
ring("bell_lip", "pin", FRONT, FRONT + 0.2, BELL_R + 0.05, BELL_WALL + 0.06)
ring("bell_groove", "dark", 20.1, 20.16, BELL_R + 0.004, 0.03)
# 배율 조절 고리: 접안부 앞의 굵은 띠와 홈
ring("zoom_ring", "pin", 22.86, 23.2, TUBE_R + 0.09, 0.12)
for _i in range(3):
    ring(f"zoom_groove_{_i}", "dark", 22.92 + _i * 0.09, 22.95 + _i * 0.09, TUBE_R + 0.094, 0.03)
box("zoom_mark", "white", 22.99, 23.05, HC + TUBE_R + 0.09, HC + TUBE_R + 0.102, -0.03, 0.03)
# 접안부: 조금 굵고, 끝에 도톰한 테
ring("eyepiece", "tube", 23.2, REAR - 0.08, EYE_R, EYE_WALL)
ring("eyepiece_lip", "pin", REAR - 0.12, REAR, EYE_R + 0.045, 0.16)
ring("eyepiece_groove", "dark", 23.52, 23.58, EYE_R + 0.004, 0.03)
# ================================================================ 조절부: 2배율보다 높은 손잡이
sym("pad_top", "body", CL - 0.36, CL + 0.36, HC + TUBE_R - 0.2, HC + TUBE_R + 0.12, 0.72)
octa("turret_top_base", "pin", "H", (0, 0, CL), 0.7, HC + TUBE_R + 0.12, HC + TUBE_R + 0.24)
octa("turret_top", "knob", "H", (0, 0, CL), 0.6, HC + TUBE_R + 0.24, HC + TUBE_R + 0.6)
sym("turret_top_slot", "dark", CL - 0.04, CL + 0.04, HC + TUBE_R + 0.6, HC + TUBE_R + 0.612, 0.42)
box("turret_top_mark", "white", CL + 0.3, CL + 0.36, HC + TUBE_R + 0.14, HC + TUBE_R + 0.22, -0.03, 0.03)
# 받침은 납작한 상자이고 경통은 둥글어서, 상자의 위아래 가장자리에서는 경통이 안쪽으로 물러나 있다. 그만큼 깊이 묻는다
box("pad_right", "body", CL - 0.36, CL + 0.36, HC - 0.36, HC + 0.36, TUBE_R - 0.2, TUBE_R + 0.12)
octa("turret_right_base", "pin", "x", (0, HC, CL), 0.7, TUBE_R + 0.12, TUBE_R + 0.24)
octa("turret_right", "knob", "x", (0, HC, CL), 0.6, TUBE_R + 0.24, TUBE_R + 0.6)
box("turret_right_slot", "dark", CL - 0.04, CL + 0.04, HC - 0.21, HC + 0.21, TUBE_R + 0.6, TUBE_R + 0.612)
# 밝기 조절 다이얼: 왼쪽
box("pad_left", "body", CL - 0.32, CL + 0.32, HC - 0.32, HC + 0.32, -TUBE_R - 0.1, -TUBE_R + 0.2)
octa("dial_left", "knob", "x", (0, HC, CL), 0.6, -TUBE_R - 0.34, -TUBE_R - 0.1)
octa("dial_left_cap", "pin", "x", (0, HC, CL), 0.42, -TUBE_R - 0.4, -TUBE_R - 0.34)
box("dial_left_mark", "white", CL - 0.03, CL + 0.03, HC + 0.3, HC + 0.312, -TUBE_R - 0.3, -TUBE_R - 0.14)


if __name__ == "__main__":
    g.export("scope_3x", MOUNT, (0, HC, REAR + 0.04), RETICLE, LENS_R, eye_distance=0.16, fov_scale=1.0,
             # 렌즈·입구·왜곡의 뜻은 gen_scope_2x.py 와 같다. 배율이 높은 만큼 가장자리 왜곡을 조금 더 준다
             lens={"radius": round(CORNER_R + 0.06, 4), "magnification": 3.0, "depth": 0.45,
                   "aperture_radius": round(CORNER_R + 0.012, 4), "aperture_depth": 0.12,
                   "distortion": -0.16})
