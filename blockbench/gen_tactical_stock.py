"""전술 개머리판 모델 생성기.

실행:  python gen_tactical_stock.py
결과:  models/item/tactical_stock.json, part/tactical_stock.json, textures/item/tactical_stock.png, items/tactical_stock.json

만드는 방법과 좌표계는 gen_red_dot.py 와 같고, 그 스크립트의 도구를 그대로 쓴다.
어느 총에도 쓸 수 있는 개머리판 파츠다: 앞면의 관 축(MOUNT)이 총의 개머리판 자리(gun/<총>.json 의 mounts.stock)에 온다.
총의 완충관을 감싸며 끼워지므로 앞부분은 관이 지나가는 통이다.

모양: 뺨을 대는 넓은 윗몸(양옆에 보관함이 달려 볼록하다), 그 아래로 비스듬히 내려가는 받침대와 뒤의 세로 기둥이
세모난 뼈대를 이루고(가운데가 뚫려 있다), 뒤끝에 넓은 고무 어깨받이가 있다. 아래 앞쪽에 길이 조절 손잡이.
효과(탄퍼짐·반동)는 아이템 쪽에 있다 (ModItems.TACTICAL_STOCK).
"""
import math

import gen_red_dot as g

g.elements.clear()                 # 레드도트의 부품을 비우고 새로 쌓는다
box, sym, octa = g.box, g.sym, g.octa
g.MATS["rubber"] = ((22, 22, 24, 255), 0)

M0 = 20.0                          # 앞끝 (총 쪽). 값 자체는 뜻이 없다: 모델은 MOUNT 를 기준으로 옮겨진다
MOUNT = (0, 0, M0)                 # 앞면의 관 축: 총의 개머리판 자리에 오는 점
REAR = M0 + 12.0                   # 어깨받이의 뒷면
BODY0, BODY1 = M0 + 0.9, REAR - 0.8      # 윗몸의 앞뒤
TOP, BELLY = 1.15, -1.2            # 윗몸의 윗면과 아랫면 (완충관의 반지름은 0.85)
W = 2.0                            # 윗몸의 폭
SLOPE = 22.5                       # 받침대의 기울기 (도). 뒤로 갈수록 내려간다
_sin, _cos = math.sin(math.radians(SLOPE)), math.cos(math.radians(SLOPE))
STRUT0 = BODY0 + 2.2               # 받침대가 윗몸에서 갈라져 나오는 곳
STRUT_T = 0.78                     # 받침대의 두께
POST_L = BODY1 - 0.55              # 뒤 기둥의 가운데
# 받침대의 뒤끝(두께의 가운데)이 뒤 기둥의 가운데에 오도록 길이를 정한다. 거기에 둥근 뒤꿈치를 둔다
STRUT_LEN = (POST_L - STRUT0 + STRUT_T / 2 * _sin) / _cos
HEEL_H = BELLY - STRUT_LEN * _sin - STRUT_T / 2 * _cos
HEEL_D = STRUT_T * 1.45            # 뒤꿈치의 지름
TOE = HEEL_H - HEEL_D / 2          # 맨 아래
FRAME_W = W - 0.5                  # 뼈대의 폭 (윗몸보다 좁다)

# ================================================================ 윗몸: 완충관을 감싸는 통과 뺨받침
sym("collar", "pin", BODY0 - 0.25, BODY0 + 0.4, BELLY - 0.1, TOP - 0.05, W + 0.1)        # 앞끝의 테
sym("body", "body", BODY0, BODY1, BELLY, TOP, W)
sym("body_keel", "tube", BODY0 + 0.5, BODY1 - 0.1, BELLY - 0.1, BELLY + 0.02, W - 0.45)  # 아랫면의 좁은 띠 (모서리가 두 단)
sym("cheek", "tube", BODY0 + 0.4, BODY1 - 0.2, TOP, TOP + 0.2, W - 0.5)                  # 뺨이 닿는 윗면 (한 단 좁다)
sym("cheek_top", "body", BODY0 + 0.7, BODY1 - 0.4, TOP + 0.2, TOP + 0.3, W - 0.95)
# 양옆의 보관함: 윗몸 옆으로 볼록 나온 긴 통과 그 앞뒤의 마개
for _side, _x in (("l", -1), ("r", 1)):
    _x0, _x1 = sorted((_x * W / 2, _x * (W / 2 + 0.34)))
    box(f"tube_{_side}", "body", BODY0 + 1.3, BODY1 - 0.7, 0.0, 0.95, _x0, _x1)
    _e0, _e1 = sorted((_x * W / 2, _x * (W / 2 + 0.2)))                                  # 통의 위아래 모서리를 한 단 깎는다
    box(f"tube_edge_{_side}", "tube", BODY0 + 1.35, BODY1 - 0.75, -0.1, 1.05, _e0, _e1)
    _c0, _c1 = sorted((_x * (W / 2 - 0.02), _x * (W / 2 + 0.4)))
    box(f"tube_cap_{_side}", "rubber", BODY0 + 0.95, BODY0 + 1.34, -0.06, 1.01, _c0, _c1)
    _r0, _r1 = sorted((_x * (W / 2 - 0.02), _x * (W / 2 + 0.3)))
    box(f"tube_end_{_side}", "pin", BODY1 - 0.72, BODY1 - 0.5, 0.04, 0.91, _r0, _r1)
    _g0, _g1 = sorted((_x * (W / 2 + 0.33), _x * (W / 2 + 0.352)))
    for _i in range(3):
        box(f"tube_groove_{_side}_{_i}", "dark", BODY0 + 2.6 + _i * 2.2, BODY0 + 2.68 + _i * 2.2, 0.08, 0.87, _g0, _g1)
    # 멜빵 고리를 거는 구멍: 옆면 뒤쪽의 둥근 자리
    octa(f"qd_{_side}", "pin", "x", (0, -0.55, BODY1 - 1.5), 0.6, *sorted((_x * (W / 2 - 0.02), _x * (W / 2 + 0.06))))
    octa(f"qd_hole_{_side}", "dark", "x", (0, -0.55, BODY1 - 1.5), 0.32, *sorted((_x * (W / 2 + 0.05), _x * (W / 2 + 0.07))))
# 완충관이 들어오는 구멍: 앞면의 어두운 둥근 자리
sym("bore", "dark", BODY0 - 0.26, BODY0 - 0.2, -0.8, 0.8, 1.55)
# ================================================================ 아래의 뼈대: 비스듬한 받침대 + 뒤의 세로 기둥 (가운데는 뚫려 있다)
# 받침대의 앞끝은 윗몸 속에, 뒤끝은 뒤꿈치 속에 묻힌다. 잘린 끝이 겉으로 드러나지 않는다
_pivot = (0, BELLY, STRUT0)
_tilt = ("x", SLOPE, _pivot)
sym("strut", "body", STRUT0 - 0.9, STRUT0 + STRUT_LEN, BELLY - STRUT_T, BELLY, FRAME_W, rot=_tilt)
sym("strut_keel", "tube", STRUT0 + 0.5, STRUT0 + STRUT_LEN - 0.3, BELLY - STRUT_T - 0.1, BELLY - STRUT_T + 0.02, FRAME_W - 0.45, rot=_tilt)
for _i in range(5):                # 받침대 옆의 얕은 홈
    _d = 1.3 + _i * 1.3
    sym(f"strut_groove_{_i}", "dark", STRUT0 + _d, STRUT0 + _d + 0.09, BELLY - STRUT_T + 0.14, BELLY - 0.14, FRAME_W + 0.03, rot=_tilt)
# 뒤꿈치: 받침대와 기둥이 만나는 둥근 모서리 (가로로 누운 팔각 기둥)와 그 가운데의 핀
octa("heel", "body", "x", (0, HEEL_H, POST_L), HEEL_D, -FRAME_W / 2 - 0.01, FRAME_W / 2 + 0.01)
octa("heel_pin", "knob", "x", (0, HEEL_H, POST_L), HEEL_D * 0.3, -FRAME_W / 2 - 0.05, FRAME_W / 2 + 0.05)
# 뒤의 세로 기둥: 뒤꿈치에서 윗몸까지
sym("post", "body", POST_L - 0.5, BODY1, HEEL_H, BELLY + 0.05, FRAME_W)
sym("post_keel", "tube", POST_L - 0.58, POST_L - 0.48, HEEL_H + 0.4, BELLY - 0.3, FRAME_W - 0.45)       # 기둥 앞면의 좁은 띠
# 길이 조절 손잡이: 윗몸 아래 앞쪽의 집과 당기는 판. 받침대가 이 집의 뒤에서 나온다
sym("latch_housing", "body", BODY0 + 0.3, BODY0 + 2.5, BELLY - 0.62, BELLY + 0.02, W - 0.7)
sym("latch_lever", "pin", BODY0 + 0.5, BODY0 + 1.9, BELLY - 0.9, BELLY - 0.6, W - 1.0)
sym("latch_pin", "knob", BODY0 + 1.0, BODY0 + 1.3, BELLY - 0.35, BELLY - 0.1, W - 0.6)
# ================================================================ 어깨받이: 넓은 고무판. 위아래 끝은 한 단 좁아져 둥글게 마감된다
_pad_top, _pad_bottom = TOP + 0.3, TOE + 0.02
sym("butt_plate", "body", BODY1 - 0.1, BODY1 + 0.25, _pad_bottom + 0.12, _pad_top - 0.1, W + 0.05)
sym("butt_pad", "rubber", BODY1 + 0.2, REAR, _pad_bottom + 0.14, _pad_top - 0.12, W + 0.15)
sym("butt_pad_top", "rubber", BODY1 + 0.22, REAR - 0.08, _pad_top - 0.14, _pad_top, W - 0.25)
sym("butt_pad_bottom", "rubber", BODY1 + 0.22, REAR - 0.08, _pad_bottom, _pad_bottom + 0.16, W - 0.25)
_ribs = 12
for _i in range(_ribs):
    _h = _pad_bottom + 0.45 + _i * (_pad_top - _pad_bottom - 0.9) / (_ribs - 1)
    sym(f"butt_rib_{_i}", "dark", REAR - 0.02, REAR + 0.07, _h - 0.06, _h + 0.06, W - 0.1)


if __name__ == "__main__":
    g.export("tactical_stock", MOUNT, None, None, 0.0, slot="stock")
