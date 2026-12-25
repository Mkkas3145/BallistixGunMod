"""홀로그램 사이트 모델 생성기.

실행:  python gen_holo_sight.py
결과:  models/item/holo_sight.json, part/holo_sight.json, textures/item/holo_sight.png

만드는 방법과 좌표계는 gen_red_dot.py 와 같고, 그 스크립트의 도구(상자·팔각 기둥·테, 텍스처, 내보내기)를 그대로 쓴다.
레드도트가 얇은 테 하나인 것과 달리, 홀로그램은 네모지고 두꺼운 보호 덮개가 창을 감싸고 그 안에 창틀이 한 겹 더 있다.
몸통은 낮고 넓은 상자이고 밝기 버튼은 왼쪽 옆면에 있다.
조준선은 작은 원 + 가운데 점 + 네 방향 눈금이다.
"""
import math

import gen_red_dot as g

g.elements.clear()                 # 레드도트의 부품을 비우고 새로 쌓는다
box, sym, octa, hoop = g.box, g.sym, g.octa, g.hoop

CL = 21.9                          # 길이 방향 중심
MOUNT = (0, 2.1, CL)               # 레일 윗면에 얹히는 점
DECK = 3.3                         # 몸통 윗면
HOOD_TOP = 4.88                    # 덮개 바깥 윗면
HOOD_HALF = 1.14                   # 덮개 바깥 반폭
HOOD_TH = 0.12
HOOD_L0, HOOD_L1 = 21.0, 22.75
BEZEL = 0.08                       # 창틀(덮개 안쪽에 한 겹 더 두른 테)의 두께
WIN_X = HOOD_HALF - HOOD_TH - BEZEL                 # 창의 반폭
WIN_H0, WIN_H1 = DECK + 0.14, HOOD_TOP - HOOD_TH - BEZEL
WINDOW_C = (WIN_H0 + WIN_H1) / 2                    # 창 한가운데 높이 (조준선)
WINDOW_R = (WIN_H1 - WIN_H0) / 2                    # 조준선이 보이는 창의 반지름
SIGHT_L = 21.85                    # 조준선이 맺혀 보이는 면
REAR = 23.2                        # 몸통 뒷면
g.FRAME_C = WINDOW_C               # 테의 밝기 기준 (위쪽 면이 밝다)

# ================================================================ 마운트: 빠르게 떼는 레버가 달린 받침
sym("base", "body", 20.7, 23.1, 1.74, 2.28, 1.6)
box("clamp_fixed", "pin", 20.85, 22.95, 1.55, 2.05, -0.94, -0.8)
box("clamp_jaw", "pin", 21.1, 22.7, 1.55, 2.1, 0.8, 0.95)
box("lever", "pin", 21.0, 22.5, 1.72, 2.0, 0.95, 1.1)
box("lever_tab", "pin", 20.75, 21.05, 1.68, 2.04, 0.95, 1.22)
octa("lever_pivot", "knob", "x", (1.1, 1.86, 22.35), 0.34, 1.1, 1.2)
# ================================================================ 몸통: 전자부가 든 낮고 넓은 상자
sym("housing", "body", 20.6, REAR, 2.28, 3.08, 2.3)
sym("housing_top", "body", 20.7, REAR - 0.1, 3.08, DECK, 2.1)
# 배터리: 앞쪽 아래를 가로지르는 통과 오른쪽 덮개
octa("battery_tube", "knob", "x", (0, 2.72, 20.6), 0.62, -1.16, 1.16)
octa("battery_cap", "pin", "x", (0, 2.72, 20.6), 0.74, 1.16, 1.3)
box("battery_cap_slot", "dark", 20.56, 20.64, 2.44, 3.0, 1.3, 1.312)
# 밝기 버튼: 왼쪽 옆면에 둘, 그 사이 야간 버튼
box("button_up", "pin", 21.35, 21.75, 2.46, 2.86, -1.21, -1.15)
box("button_nv", "pin", 21.85, 22.15, 2.52, 2.8, -1.2, -1.15)
box("button_down", "pin", 22.25, 22.65, 2.46, 2.86, -1.21, -1.15)
box("button_up_mark", "white", 21.52, 21.58, 2.56, 2.76, -1.222, -1.21)
box("button_up_mark2", "white", 21.45, 21.65, 2.63, 2.69, -1.223, -1.21)
box("button_down_mark", "white", 22.35, 22.55, 2.63, 2.69, -1.222, -1.21)
# 뒷면: 조절 나사와 표시
octa("adjust_elev", "knob", "x", (0, 2.66, 22.9), 0.3, 1.15, 1.22)
box("rear_screw_l", "pin", REAR, REAR + 0.015, 2.5, 2.7, -0.75, -0.55)
box("rear_screw_r", "pin", REAR, REAR + 0.015, 2.5, 2.7, 0.55, 0.75)
box("rear_mark", "white", REAR, REAR + 0.012, 2.86, 2.92, -0.3, 0.3)
# ================================================================ 보호 덮개: 네모진 테. 위 모서리는 두 번 꺾어(22.5도, 67.5도) 넘긴다
_m, _top, _r = HOOD_HALF - HOOD_TH / 2, HOOD_TOP - HOOD_TH / 2, 0.36
_k = math.sqrt(0.5)
hoop("hood", "tube", HOOD_L0, HOOD_L1, [
    (-_m, DECK - 0.05), (-_m, _top - _r), (-_m + _r - _r * _k, _top - _r + _r * _k), (-_m + _r, _top),
    (_m - _r, _top), (_m - _r + _r * _k, _top - _r + _r * _k), (_m, _top - _r), (_m, DECK - 0.05)], HOOD_TH)
# 창틀: 덮개 안쪽에 한 겹 더 두른 테 (창이 덮개보다 작게 보인다). 덮개와 같은 중심으로 위 모서리를 두 번 꺾는다
_i = HOOD_HALF - HOOD_TH
_bm, _bt = _i - BEZEL / 2, HOOD_TOP - HOOD_TH - BEZEL / 2
_br = _r - (HOOD_TH + BEZEL) / 2
hoop("bezel", "tube", 21.25, 22.6, [
    (-_bm, DECK - 0.05), (-_bm, _bt - _br), (-_bm + _br - _br * _k, _bt - _br + _br * _k), (-_bm + _br, _bt),
    (_bm - _br, _bt), (_bm - _br + _br * _k, _bt - _br + _br * _k), (_bm, _bt - _br), (_bm, DECK - 0.05)], BEZEL)
sym("bezel_sill", "body", 21.25, 22.6, DECK, WIN_H0, 2 * (_i - BEZEL))
# 창 아래 가운데의 작은 턱: 레이저가 나오는 자리
sym("emitter", "pin", 22.3, 22.6, WIN_H0, WIN_H0 + 0.07, 0.34)
# 덮개 왼쪽의 작은 손잡이 나사
octa("hood_knob", "knob", "x", (0, DECK + 0.55, 22.2), 0.3, -HOOD_HALF - 0.12, -HOOD_HALF)


# 조준선: 작은 원 + 가운데 점 + 원 바깥 네 방향의 짧은 눈금 (모델 단위, 정조준 거리에서 보았을 때)
RETICLE = {"dot": 0.016, "ring": 0.108, "ring_width": 0.018, "tick_in": 0.117, "tick_out": 0.15, "tick_width": 0.018}


if __name__ == "__main__":
    g.export("holo_sight", MOUNT, (0, WINDOW_C, SIGHT_L), RETICLE, WINDOW_R,
             # 창틀(덮개 안쪽의 테) 안쪽. 아래 모서리는 각지다
             window={"half_width": WIN_X, "y_min": WIN_H0 - WINDOW_C, "y_max": WIN_H1 - WINDOW_C, "corner": max(_br - BEZEL / 2, 0.05), "corner_bottom": 0.03})
    # 권총에 달면 권총용의 짧은 모델(gen_pistol_holo.py)로 보인다. 그리는 순간의 임시 아이템에 붙는 표시를 보고 고른다
    import json
    import os
    with open(os.path.join(g.RES, "items", "holo_sight.json"), "w", encoding="utf-8") as f:
        json.dump({"model": {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:compact",
                             "on_true": {"type": "minecraft:model", "model": "ballistic:item/pistol_holo"},
                             "on_false": {"type": "minecraft:model", "model": "ballistic:item/holo_sight"}}}, f, indent="\t")
