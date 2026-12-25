"""권총용 도트 사이트 모델 생성기. 슬라이드 위에 올리는 열린 창형 도트 사이트.

실행:  python gen_pistol_red_dot.py
결과:  models/item/pistol_red_dot.json, part/pistol_red_dot.json, textures/item/pistol_red_dot.png

만드는 방법과 좌표계는 gen_red_dot.py 와 같고, 그 스크립트의 도구를 그대로 쓴다.
소총용 레드도트는 레일에 물리는 것이라 권총 위에는 맞지 않는다. 이것은 권총의 슬라이드에 맞춘 것이다:
 - 폭이 슬라이드와 거의 같고, 창이 조준할 때 넉넉히 들여다보일 만큼 크다 (슬라이드보다 훨씬 좁은 작은 테로 만들면 장난감처럼 보인다)
 - 슬라이드 윗면을 파고 앉는 받침판 위에 몸통, 그 뒤쪽에 발광부가 든 낮은 뭉치
 - 앞쪽에 선 두꺼운 창틀: 반듯한 테이고 윗모서리만 둥글다 (윗변의 양 끝을 귀처럼 세우고 가운데를 내려 앉히면 조준할 때
   M자로 튀어 보인다). 창틀의 양옆에서 뒤로 비스듬히 내려오는 벽이 몸통으로 이어진다
 - 양옆의 밝기 버튼, 뒤쪽 위와 오른쪽의 영점 조절 나사
받침의 밑면 가운데(MOUNT)가 슬라이드 윗면에 얹힌다.
따로 아이템이 있는 것이 아니다. 레드도트 아이템을 권총에 달았을 때 보이는 모델이다:
권총의 기준점 데이터(gun/<총>.json 의 part_alias)가 레드도트를 이 파츠로 바꿔 읽게 하고, 레드도트의 아이템 모델
(items/red_dot.json)이 그리는 순간에 붙는 표시(ballistic:compact)를 보고 이 모델을 고른다.
"""
import math

import gen_red_dot as g

g.elements.clear()                 # 레드도트의 부품을 비우고 새로 쌓는다
box, sym, octa = g.box, g.sym, g.octa

CL = 21.9                          # 길이 방향 중심 (값 자체는 뜻이 없다: 모델은 MOUNT 를 기준으로 옮겨진다)
BASE_H = 2.1                       # 받침의 밑면 (슬라이드 윗면에 얹힌다)
MOUNT = (0, BASE_H, CL)
W = 2.0                            # 폭 (슬라이드보다 조금만 좁다)
F, B = CL - 1.5, CL + 1.5          # 앞끝, 뒤끝
DECK = BASE_H + 0.62               # 몸통의 윗면
POST = 0.2                         # 창틀의 굵기
FRAME_L0, FRAME_L1 = F + 0.06, F + 0.56             # 창틀이 선 자리
FRAME_L = (FRAME_L0 + FRAME_L1) / 2                 # 조준점이 맺히는 면
WIN_X = W / 2 - POST - 0.06        # 창의 반폭
WIN_LOW = DECK + 0.1               # 창의 아랫변
FRAME_TOP = BASE_H + 2.0           # 창틀 바깥의 윗변
ROUND = 0.42                       # 윗모서리의 둥글기 (반지름)
WIN_TOP = FRAME_TOP - POST         # 창의 윗변
WINDOW_C = (WIN_LOW + WIN_TOP) / 2 # 창의 가운데 높이 (조준선)

# ---- 받침판: 슬라이드 윗면을 파고 앉는다. 슬라이드의 윗모서리가 둥글어서, 밑으로 내려 묻어야 양옆이 뜨지 않는다
sym("plate", "pin", F - 0.08, B + 0.08, BASE_H - 0.42, BASE_H + 0.14, W + 0.08)
# ---- 몸통
sym("body", "body", F, B, BASE_H + 0.14, DECK, W)
for _i, _l in enumerate((F + 0.95, B - 0.5)):               # 받침판에 조이는 나사 (윗면에 머리가 보인다)
    for _side in (-1, 1):
        octa(f"screw_{_i}_{'l' if _side < 0 else 'r'}", "pin", "H", (_side * (W / 2 - 0.3), 0, _l), 0.26, DECK - 0.02, DECK + 0.04)
# ---- 발광부: 뒤쪽의 아주 낮은 턱. 앞면의 작은 구멍에서 빛이 나와 창에 점으로 맺힌다.
# 이 턱과 그 위의 나사는 눈과 창 사이에 있다: 눈에 더 가까워서 조금만 솟아도 조준할 때 창의 아래쪽을 크게 가린다.
# 눈(창 가운데 높이, 창에서 7.4 뒤)에서 창의 아랫변을 잇는 선보다 낮아야 한다: 몸통 뒤끝에서 윗면 위로 0.3, 턱의 앞끝에서 0.22
EMIT_F = B - 1.05
EMIT_TOP = DECK + 0.14
assert EMIT_TOP + 0.05 < WINDOW_C - (WINDOW_C - WIN_LOW) * (7.36 - (EMIT_F - FRAME_L)) / 7.36, "발광부가 창을 가린다"
sym("emitter", "body", EMIT_F, B, DECK - 0.02, EMIT_TOP, W - 0.5)
sym("emitter_eye", "dark", EMIT_F - 0.02, EMIT_F + 0.02, DECK + 0.02, EMIT_TOP - 0.03, 0.42)
sym("emitter_led", "red", EMIT_F - 0.03, EMIT_F - 0.015, DECK + 0.05, DECK + 0.1, 0.1, emission=15)
# 영점 조절 나사: 위(상하), 오른쪽(좌우). 일자 홈. 위의 것은 턱에 거의 묻혀 있다
octa("adjust_elev", "knob", "H", (0, 0, B - 0.45), 0.42, EMIT_TOP - 0.02, EMIT_TOP + 0.03)
box("adjust_elev_slot", "dark", B - 0.47, B - 0.43, EMIT_TOP + 0.03, EMIT_TOP + 0.042, -0.16, 0.16)
octa("adjust_wind", "knob", "x", (0, DECK - 0.22, B - 0.5), 0.42, W / 2 - 0.02, W / 2 + 0.07)
box("adjust_wind_slot", "dark", B - 0.66, B - 0.34, DECK - 0.24, DECK - 0.2, W / 2 + 0.07, W / 2 + 0.082)
# 밝기 버튼: 양옆의 고무 단추. 왼쪽이 +, 오른쪽이 -
for _side, _tag in ((-1, "l"), (1, "r")):
    _x = sorted((_side * (W / 2 - 0.02), _side * (W / 2 + 0.07)))
    box(f"button_{_tag}", "pin", CL - 0.75, CL + 0.05, BASE_H + 0.2, DECK - 0.06, *_x)
    _m = sorted((_side * (W / 2 + 0.07), _side * (W / 2 + 0.082)))
    box(f"button_{_tag}_mark", "white", CL - 0.5, CL - 0.2, BASE_H + 0.36, BASE_H + 0.42, *_m)
box("button_l_mark2", "white", CL - 0.38, CL - 0.32, BASE_H + 0.24, BASE_H + 0.54, -W / 2 - 0.083, -W / 2 - 0.07)
# ---- 창틀: 앞쪽에 선 두꺼운 테. 양옆의 기둥이 위에서 둥글게 휘어 곧은 윗변으로 이어진다
g.FRAME_C = WINDOW_C               # hoop 이 면의 밝기를 정할 때 쓰는 테의 가운데 높이
_a, _top = WIN_X + POST / 2, FRAME_TOP - POST / 2
_right = [(_a, DECK - 0.05)] + [(_a - ROUND + ROUND * math.cos(math.radians(t)), _top - ROUND + ROUND * math.sin(math.radians(t)))
                                for t in (0, 30, 60, 90)]
g.hoop("frame", "body", FRAME_L0, FRAME_L1, _right + [(-x, h) for x, h in reversed(_right)], POST)
sym("frame_sill", "body", FRAME_L0 - 0.02, FRAME_L1 + 0.02, DECK - 0.02, WIN_LOW, (WIN_X + POST) * 2)
# 창틀을 뒤에서 받치는 짧은 버팀벽: 기둥의 뒤에서 비스듬히 내려와 몸통에 닿는다.
# 눈에 더 가까운 것은 더 크게 보인다: 창틀보다 뒤(눈 쪽)로 길게 뻗거나 기둥만큼 넓으면 조준할 때 창틀의 양옆으로 삐져나와
# 덧붙인 혹처럼 보인다. 그래서 짧게, 기둥보다 좁게 만들어 조준할 때 기둥 뒤에 다 가려지게 한다
_wall_l = 0.55                                              # 버팀벽이 뻗는 길이
_wall_h = _top - 0.35 - DECK                                # 버팀벽이 내려가는 높이
_slope = math.degrees(math.atan2(_wall_h, _wall_l))
assert (WIN_X + POST - 0.08) * 7.36 / (7.36 - (FRAME_L1 - FRAME_L) - _wall_l) < (WIN_X + POST) * 7.36 / (7.36 - (FRAME_L1 - FRAME_L)), "버팀벽이 창틀 밖으로 보인다"
for _side, _x0, _x1 in (("r", WIN_X - 0.02, WIN_X + POST - 0.08), ("l", -WIN_X - POST + 0.08, -WIN_X + 0.02)):
    box(f"wall_{_side}", "body", FRAME_L1 - 0.1, FRAME_L1 - 0.1 + math.hypot(_wall_l, _wall_h), _top - 0.35 - 0.22, _top - 0.35, _x0, _x1,
        rot=("x", _slope, (0, _top - 0.35, FRAME_L1 - 0.1)))
    for _k in range(4):                                     # 버팀벽 밑을 메우는 켜: 뒤로 갈수록 낮다
        _l0, _l1 = FRAME_L1 + _wall_l * _k / 4 - 0.05, FRAME_L1 + _wall_l * (_k + 1) / 4
        _h = _top - 0.35 - _wall_h * (_k + 1) / 4 - 0.12
        if _h > DECK + 0.05:
            box(f"wall_{_side}_fill_{_k}", "body|flat", _l0, _l1, DECK - 0.02, _h, _x0 + 0.02, _x1 - 0.02)

if __name__ == "__main__":
    g.export("pistol_red_dot", MOUNT, (0, WINDOW_C, FRAME_L), {"dot": 0.034}, WIN_X - 0.04, eye_distance=0.46, fov_scale=0.85,
             window={"half_width": WIN_X, "y_min": WIN_LOW - WINDOW_C, "y_max": WIN_TOP - WINDOW_C, "corner": ROUND - POST / 2,
                     "corner_bottom": 0.03})     # 창틀의 아래 모서리는 각지다: 유리도 거기에 맞춘다
    import os
    os.remove(os.path.join(g.RES, "items", "pistol_red_dot.json"))     # 아이템이 아니므로 아이템 모델은 두지 않는다
