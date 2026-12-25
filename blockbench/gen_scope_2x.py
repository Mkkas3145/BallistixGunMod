"""2배율 스코프 모델 생성기.

실행:  python gen_scope_2x.py
결과:  models/item/scope_2x.json, part/scope_2x.json, textures/item/scope_2x.png

만드는 방법과 좌표계는 gen_red_dot.py 와 같고, 그 스크립트의 도구를 그대로 쓴다.
짧고 곧은 경통에 조금 굵은 접안부가 달린 모양이다. 접안부 끝에는 렌즈가 있어서(part 의 lens),
게임이 그 원 안에 2배로 확대된 장면을 그린다. 정조준하면 화면 전체의 시야각이 배율만큼 좁혀지므로
렌즈는 화면을 늘리지 않고 그대로 보여 준다 (렌즈 안이 흐려지지 않는다). 배율 스코프는 fov_scale 을 쓰지 않는다.
"""
import math

import gen_red_dot as g

g.elements.clear()                 # 레드도트의 부품을 비우고 새로 쌓는다
box, sym, octa, ring = g.box, g.sym, g.octa, g.ring

HC = 3.95                          # 경통 중심 높이
g.HC = HC                          # ring 이 쓰는 중심 높이
CL = 21.9                          # 길이 방향 중심
MOUNT = (0, 2.1, CL)               # 레일 윗면에 얹히는 점
TUBE_R, TUBE_WALL = 0.95, 0.1
EYE_R, EYE_WALL = 1.08, 0.2        # 접안부
REAR = 23.98                       # 접안부의 맨 뒤
LENS_R = EYE_R - EYE_WALL          # 렌즈 = 접안부의 구멍
# 조준선: 저배율 프리즘 스코프에 흔한 말굽형. 아래가 트인 원(말굽) + 가운데 점 + 그 아래로 내려가는 거리 보정 눈금.
# (모델 단위, 정조준 거리에서 보았을 때)  ring_gap = 원의 아래쪽 트인 각도 (도),
# drop_* = 눈금의 간격·맨 위 눈금의 폭·개수·굵기 (아래로 갈수록 폭이 줄어든다)
RETICLE = {"dot": 0.008, "ring": 0.075, "ring_width": 0.009, "ring_gap": 70,
           "drop_spacing": 0.034, "drop_width": 0.04, "drop_count": 3, "drop_thickness": 0.008}

# ================================================================ 마운트
sym("base", "body", 20.95, 23.05, 1.74, 2.28, 1.56)
box("clamp_fixed", "pin", 21.05, 22.95, 1.55, 2.05, -0.92, -0.78)
box("clamp_jaw", "pin", 21.25, 22.75, 1.55, 2.1, 0.78, 0.93)
octa("clamp_bolt_front", "knob", "x", (1.05, 1.86, 21.5), 0.42, 0.93, 1.16)
octa("clamp_bolt_rear", "knob", "x", (1.05, 1.86, 22.5), 0.42, 0.93, 1.16)
box("clamp_bolt_front_slot", "dark", 21.46, 21.54, 1.72, 2.0, 1.16, 1.172)
box("clamp_bolt_rear_slot", "dark", 22.46, 22.54, 1.72, 2.0, 1.16, 1.172)
# 받침 기둥과 경통을 감싸는 고리 둘
sym("riser_foot", "body", 21.1, 22.9, 2.28, 2.5, 1.26)
sym("riser", "body", 21.25, 22.75, 2.5, HC - TUBE_R + 0.02, 0.9)
ring("clamp_ring_front", "body", 21.28, 21.62, TUBE_R + 0.09, 0.14)
ring("clamp_ring_rear", "body", 22.38, 22.72, TUBE_R + 0.09, 0.14)
# ================================================================ 경통
ring("tube", "tube", 20.6, 23.24, TUBE_R, TUBE_WALL)
ring("lip_front", "pin", 20.5, 20.74, TUBE_R + 0.07, TUBE_WALL + 0.07)
ring("rib_0", "pin", 20.9, 20.98, TUBE_R + 0.035, 0.09)
ring("rib_1", "pin", 21.08, 21.16, TUBE_R + 0.035, 0.09)
# 접안부: 조금 굵고, 끝에 도톰한 테
ring("eyepiece", "tube", 23.2, REAR - 0.08, EYE_R, EYE_WALL)
ring("eyepiece_lip", "pin", REAR - 0.12, REAR, EYE_R + 0.045, 0.16)
ring("eyepiece_groove", "dark", 23.5, 23.56, EYE_R + 0.004, 0.03)
# ================================================================ 조절부
# 받침은 납작한 상자이고 경통은 둥글어서, 상자의 가장자리에서는 경통이 안쪽으로 물러나 있다. 그만큼 깊이 묻는다
sym("pad_top", "body", CL - 0.34, CL + 0.34, HC + TUBE_R - 0.2, HC + TUBE_R + 0.1, 0.68)
octa("turret_top", "knob", "H", (0, 0, CL), 0.62, HC + TUBE_R + 0.1, HC + TUBE_R + 0.36)
sym("turret_top_slot", "dark", CL - 0.04, CL + 0.04, HC + TUBE_R + 0.36, HC + TUBE_R + 0.372, 0.44)
box("pad_right", "body", CL - 0.34, CL + 0.34, HC - 0.34, HC + 0.34, TUBE_R - 0.2, TUBE_R + 0.1)
octa("turret_right", "knob", "x", (0, HC, CL), 0.62, TUBE_R + 0.1, TUBE_R + 0.36)
box("turret_right_slot", "dark", CL - 0.04, CL + 0.04, HC - 0.22, HC + 0.22, TUBE_R + 0.36, TUBE_R + 0.372)
# 밝기 조절 다이얼: 왼쪽
box("pad_left", "body", CL - 0.3, CL + 0.3, HC - 0.3, HC + 0.3, -TUBE_R - 0.08, -TUBE_R + 0.2)
octa("dial_left", "knob", "x", (0, HC, CL), 0.52, -TUBE_R - 0.24, -TUBE_R - 0.08)
box("dial_left_mark", "white", CL - 0.03, CL + 0.03, HC + 0.26, HC + 0.272, -TUBE_R - 0.22, -TUBE_R - 0.1)


if __name__ == "__main__":
    g.export("scope_2x", MOUNT, (0, HC, REAR + 0.04), RETICLE, LENS_R, eye_distance=0.16, fov_scale=1.0,
             # 렌즈는 접안부의 구멍 안쪽 깊숙이 둔다 (depth = 조준면에서 총구 쪽으로 들어간 거리).
             # 구멍 입구에 두면 비스듬히 볼 때 렌즈 가장자리와 테 사이로 경통 속이 들여다보인다.
             # 반지름은 구멍보다 조금 크게 잡아 벽에 묻히게 한다. 구멍은 16각형이라 모서리 쪽이 더 넓으므로 그만큼은 넘겨야 한다
             # aperture: 렌즈를 들여다보는 구멍의 입구 (접안부 구멍의 뒤쪽 끝). 렌즈는 이 입구를 통해 보이는 부분만 그려진다.
             # 총을 그린 깊이로 가려 줄 수 없는 환경(셰이더팩)에서도 렌즈가 구멍의 벽을 덮어 그리지 않게 하는 값이다
             lens={"radius": round(LENS_R / math.cos(math.pi / 16) + 0.06, 4), "magnification": 2.0, "depth": 0.45,
                   # 구멍은 원이 아니라 16각형이다. 변의 가운데까지가 LENS_R 이고 모서리는 그보다 멀다.
                   # 입구를 변에 맞춘 원으로 잡으면 모서리 쪽에 렌즈가 안 그려지는 가는 틈이 남아, 비스듬히 볼 때 경통 속이 비친다.
                   # 그래서 모서리까지 덮는 원으로 잡는다 (벽 위로 아주 조금 넘어가지만 둘 다 어두워서 보이지 않는다)
                   "aperture_radius": round(LENS_R / math.cos(math.pi / 16) + 0.012, 4), "aperture_depth": 0.12,
                   # 렌즈 왜곡: 가장자리로 갈수록 상이 늘어난다 (가장자리에서 14%)
                   "distortion": -0.14})
