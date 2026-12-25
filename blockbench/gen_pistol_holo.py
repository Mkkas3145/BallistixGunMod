"""권총용 홀로그램 사이트 모델 생성기. 슬라이드 위에 올리는 짧은 홀로그램 사이트.

실행:  python gen_pistol_holo.py
결과:  models/item/pistol_holo.json, part/pistol_holo.json, textures/item/pistol_holo.png

만드는 방법과 좌표계는 gen_red_dot.py 와 같고, 그 스크립트의 도구를 그대로 쓴다.
소총용 홀로그램 사이트(gen_holo_sight.py)를 권총에 맞게 줄인 것이다: 레일에 무는 받침 대신 슬라이드를 파고 앉는 받침판,
낮은 몸통, 그 위에 네모지고 두꺼운 보호 덮개가 창을 감싼다 (덮개 안쪽에 창틀이 한 겹 더 있다).
권총용 도트 사이트(gen_pistol_red_dot.py)가 앞쪽에 선 테 하나인 것과 달리 창이 지붕과 벽으로 둘러싸인 상자다.
밝기 버튼은 뒷면에 있다 (쏘는 사람 쪽을 본다). 조준선은 소총용과 같다: 작은 원 + 가운데 점 + 네 방향 눈금.
따로 아이템이 있는 것이 아니다. 홀로그램 사이트 아이템을 권총에 달았을 때 보이는 모델이다 (gen_pistol_red_dot.py 와 같은 방식).
"""
import math

import gen_red_dot as g
import gen_holo_sight

g.elements.clear()                 # 앞서 쌓인 부품을 비우고 새로 쌓는다
box, sym, octa, hoop = g.box, g.sym, g.octa, g.hoop

CL = 21.9                          # 길이 방향 중심 (값 자체는 뜻이 없다: 모델은 MOUNT 를 기준으로 옮겨진다)
BASE_H = 2.1                       # 받침의 밑면 (슬라이드 윗면에 얹힌다)
MOUNT = (0, BASE_H, CL)
W = 2.2                            # 몸통의 폭 (슬라이드와 거의 같다)
F, B = CL - 1.6, CL + 1.6          # 몸통의 앞끝, 뒤끝
DECK = BASE_H + 0.84               # 몸통의 윗면
HOOD_TOP = BASE_H + 2.3            # 덮개 바깥 윗면
HOOD_HALF = 1.04                   # 덮개 바깥 반폭
HOOD_TH = 0.13
HOOD_L0, HOOD_L1 = CL - 1.05, CL + 0.85
BEZEL = 0.08                       # 창틀(덮개 안쪽에 한 겹 더 두른 테)의 두께
WIN_X = HOOD_HALF - HOOD_TH - BEZEL
WIN_H0, WIN_H1 = DECK + 0.1, HOOD_TOP - HOOD_TH - BEZEL
WINDOW_C = (WIN_H0 + WIN_H1) / 2   # 창 한가운데 높이 (조준선)
WINDOW_R = (WIN_H1 - WIN_H0) / 2
SIGHT_L = CL - 0.1                 # 조준선이 맺혀 보이는 면
g.FRAME_C = WINDOW_C

# ---- 받침판: 슬라이드 윗면을 파고 앉는다 (슬라이드의 윗모서리가 둥글어서, 밑으로 내려 묻어야 양옆이 뜨지 않는다)
sym("plate", "pin", F - 0.08, B + 0.08, BASE_H - 0.42, BASE_H + 0.14, W + 0.08)
# ---- 몸통: 전자부가 든 낮고 넓은 상자
sym("housing", "body", F, B, BASE_H + 0.14, BASE_H + 0.66, W)
sym("housing_top", "body", F + 0.1, B - 0.1, BASE_H + 0.66, DECK, W - 0.2)
# 배터리: 앞쪽을 가로지르는 통과 오른쪽 덮개
octa("battery_tube", "knob", "x", (0, BASE_H + 0.52, F), 0.58, -W / 2 - 0.02, W / 2 + 0.02)
octa("battery_cap", "pin", "x", (0, BASE_H + 0.52, F), 0.68, W / 2 + 0.02, W / 2 + 0.14)
box("battery_cap_slot", "dark", F - 0.04, F + 0.04, BASE_H + 0.28, BASE_H + 0.76, W / 2 + 0.14, W / 2 + 0.152)
# 뒷면: 밝기 버튼 둘과 표시, 그 사이의 조절 나사
box("button_up", "pin", B, B + 0.06, BASE_H + 0.24, BASE_H + 0.6, -0.85, -0.4)
box("button_down", "pin", B, B + 0.06, BASE_H + 0.24, BASE_H + 0.6, 0.4, 0.85)
box("button_up_mark", "white", B + 0.06, B + 0.072, BASE_H + 0.39, BASE_H + 0.45, -0.74, -0.51)
box("button_up_mark2", "white", B + 0.06, B + 0.073, BASE_H + 0.31, BASE_H + 0.53, -0.655, -0.595)
box("button_down_mark", "white", B + 0.06, B + 0.072, BASE_H + 0.39, BASE_H + 0.45, 0.51, 0.74)
box("rear_screw", "pin", B, B + 0.02, BASE_H + 0.32, BASE_H + 0.52, -0.1, 0.1)
octa("adjust_wind", "knob", "x", (0, BASE_H + 0.42, B - 0.5), 0.34, W / 2 - 0.02, W / 2 + 0.06)
# ---- 보호 덮개: 네모진 테. 위 모서리는 두 번 꺾어 넘긴다
_m, _top, _r = HOOD_HALF - HOOD_TH / 2, HOOD_TOP - HOOD_TH / 2, 0.32
_k = math.sqrt(0.5)
hoop("hood", "tube", HOOD_L0, HOOD_L1, [
    (-_m, DECK - 0.05), (-_m, _top - _r), (-_m + _r - _r * _k, _top - _r + _r * _k), (-_m + _r, _top),
    (_m - _r, _top), (_m - _r + _r * _k, _top - _r + _r * _k), (_m, _top - _r), (_m, DECK - 0.05)], HOOD_TH)
# 창틀: 덮개 안쪽에 한 겹 더 두른 테
_i = HOOD_HALF - HOOD_TH
_bm, _bt = _i - BEZEL / 2, HOOD_TOP - HOOD_TH - BEZEL / 2
_br = _r - (HOOD_TH + BEZEL) / 2
hoop("bezel", "tube", HOOD_L0 + 0.22, HOOD_L1 - 0.15, [
    (-_bm, DECK - 0.05), (-_bm, _bt - _br), (-_bm + _br - _br * _k, _bt - _br + _br * _k), (-_bm + _br, _bt),
    (_bm - _br, _bt), (_bm - _br + _br * _k, _bt - _br + _br * _k), (_bm, _bt - _br), (_bm, DECK - 0.05)], BEZEL)
sym("bezel_sill", "body", HOOD_L0 + 0.22, HOOD_L1 - 0.15, DECK, WIN_H0, 2 * (_i - BEZEL))
sym("emitter", "pin", HOOD_L1 - 0.45, HOOD_L1 - 0.15, WIN_H0, WIN_H0 + 0.07, 0.34)
octa("hood_knob", "knob", "x", (0, DECK + 0.5, CL + 0.3), 0.3, -HOOD_HALF - 0.1, -HOOD_HALF)

if __name__ == "__main__":
    g.export("pistol_holo", MOUNT, (0, WINDOW_C, SIGHT_L), gen_holo_sight.RETICLE, WINDOW_R, eye_distance=0.46, fov_scale=0.85,
             window={"half_width": WIN_X, "y_min": WIN_H0 - WINDOW_C, "y_max": WIN_H1 - WINDOW_C, "corner": max(_br - BEZEL / 2, 0.05), "corner_bottom": 0.03})
    import os
    os.remove(os.path.join(g.RES, "items", "pistol_holo.json"))        # 아이템이 아니므로 아이템 모델은 두지 않는다
