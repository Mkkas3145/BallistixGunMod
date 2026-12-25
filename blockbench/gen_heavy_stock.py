"""중량형 개머리판 모델 생성기.

실행:  python gen_heavy_stock.py
결과:  models/item/heavy_stock.json, part/heavy_stock.json, textures/item/heavy_stock.png, items/heavy_stock.json

만드는 방법과 좌표계는 gen_red_dot.py 와 같고, 그 스크립트의 도구를 그대로 쓴다.
어느 총에도 쓸 수 있는 개머리판 파츠다: 앞면의 관 축(MOUNT)이 총의 개머리판 자리(gun/<총>.json 의 mounts.stock)에 온다.
총의 완충관을 감싸며 끼워지므로 앞부분은 관이 지나가는 통이다.

전술 개머리판과 반대로 속이 꽉 찬 크고 무거운 개머리판이다 (정밀 사격용):
높이를 조절하는 뺨받침이 위로 솟아 있고, 몸통은 아래로 깊으며, 아래 뒤쪽에 받치는 손을 거는 갈고리가 있다.
어깨받이는 두껍고, 길이를 조절하는 바퀴가 몸통과 어깨받이 사이에 있다.
효과(반동·정조준 시간)는 아이템 쪽에 있다 (ModItems.HEAVY_STOCK).
"""
import gen_red_dot as g

g.elements.clear()                 # 레드도트의 부품을 비우고 새로 쌓는다
box, sym, octa = g.box, g.sym, g.octa
g.MATS["rubber"] = ((22, 22, 24, 255), 0)

M0 = 20.0                          # 앞끝 (총 쪽). 값 자체는 뜻이 없다: 모델은 MOUNT 를 기준으로 옮겨진다
MOUNT = (0, 0, M0)                 # 앞면의 관 축: 총의 개머리판 자리에 오는 점
REAR = M0 + 13.0                   # 어깨받이의 뒷면
BODY0, BODY1 = M0 + 0.9, REAR - 2.0      # 몸통의 앞뒤
TOP, BELLY = 1.1, -3.6             # 몸통의 윗면과 아랫면 (완충관의 반지름은 0.85)
W = 2.1                            # 몸통의 폭

# ================================================================ 몸통: 완충관을 감싸는 깊고 꽉 찬 덩어리
sym("collar", "pin", BODY0 - 0.3, BODY0 + 0.45, -1.3, TOP - 0.05, W + 0.1)               # 앞끝의 테
sym("bore", "dark", BODY0 - 0.31, BODY0 - 0.25, -0.8, 0.8, 1.55)                         # 완충관이 들어오는 구멍
sym("body", "body", BODY0, BODY1, -1.25, TOP, W)
sym("body_top", "tube", BODY0 + 0.5, BODY1 - 0.2, TOP - 0.02, TOP + 0.1, W - 0.5)        # 윗면의 좁은 띠 (모서리가 두 단)
sym("body_rear", "pin", BODY1 - 0.06, BODY1 + 0.08, BELLY + 0.2, TOP - 0.15, W - 0.4)    # 뒷면의 판: 조절 축이 나오는 자리
# 아랫몸: 앞에서 비탈로 깊어진다.
# 비탈은 두꺼운 판을 45도 기울인 것이다: 그 아랫면이 몸통 밑에서 곧게 내려가는 비탈이 되고,
# 판의 나머지(비탈 위쪽)는 몸통과 아랫몸 속에 묻혀서 비탈과 몸통 사이에 틈이 남지 않는다.
# 비탈이 바닥과 만나는 모서리에는 가로로 누운 팔각 기둥을 둔다. 팔각 기둥의 비스듬한 면은 비탈에, 아랫면은 바닥에
# 딱 맞닿게 놓아서, 비탈 -> 모서리 -> 바닥이 꺾임 없이 이어진다 (판의 잘린 끝이 바닥 밑으로 튀어나오지 않는다)
_ramp = BODY0 + 0.4                # 비탈이 시작하는 곳
_knee_d = 1.2                      # 모서리 팔각 기둥의 지름
_knee_l = _ramp + (-1.2 - BELLY) + (2 ** -0.5 - 0.5) * _knee_d      # 그 중심: 두 면에 맞닿는 자리
_knee_h = BELLY + _knee_d / 2
_under = W - 0.2                   # 아랫몸의 폭
sym("belly_ramp", "body", _ramp, _ramp + 3.0, -1.2, 0.6, _under, rot=("x", 45, (0, -1.2, _ramp)))
octa("belly_knee", "body", "x", (0, _knee_h, _knee_l), _knee_d, -_under / 2, _under / 2)
sym("belly", "body", _knee_l - 0.05, BODY1, BELLY, -1.2, _under)
sym("belly_edge", "tube", _knee_l + 0.2, BODY1 - 0.3, BELLY - 0.12, BELLY + 0.02, W - 0.7)   # 아랫면의 좁은 띠 (모서리가 두 단)
# 옆면의 오목한 판과 가로 홈
for _side, _x in (("l", -1), ("r", 1)):
    _p0, _p1 = sorted((_x * (W / 2 - 0.005), _x * (W / 2 + 0.02)))
    box(f"panel_{_side}", "tube", BODY0 + 1.4, BODY1 - 0.7, -0.95, 0.75, _p0, _p1)
    _g0, _g1 = sorted((_x * (W / 2 + 0.015), _x * (W / 2 + 0.035)))
    for _i in range(3):
        box(f"panel_groove_{_side}_{_i}", "dark", BODY0 + 2.0, BODY1 - 1.3, -0.6 + _i * 0.5, -0.5 + _i * 0.5, _g0, _g1)
    # 멜빵 고리를 거는 구멍
    octa(f"qd_{_side}", "pin", "x", (0, -2.3, BODY1 - 1.3), 0.62, *sorted((_x * (W / 2 - 0.12), _x * (W / 2 - 0.04))))
    octa(f"qd_hole_{_side}", "dark", "x", (0, -2.3, BODY1 - 1.3), 0.34, *sorted((_x * (W / 2 - 0.05), _x * (W / 2 - 0.03))))
# ================================================================ 뺨받침: 위로 솟은 판과 그것을 받치는 기둥, 옆의 조절 손잡이
sym("riser_post_0", "pin", BODY0 + 2.6, BODY0 + 3.1, TOP, TOP + 0.55, 0.7)
sym("riser_post_1", "pin", BODY1 - 2.3, BODY1 - 1.8, TOP, TOP + 0.55, 0.7)
sym("riser", "body", BODY0 + 1.6, BODY1 - 0.7, TOP + 0.5, TOP + 0.95, W - 0.3)
sym("riser_keel", "tube", BODY0 + 1.9, BODY1 - 1.0, TOP + 0.42, TOP + 0.52, W - 0.8)     # 아랫면의 좁은 띠
sym("riser_top", "rubber", BODY0 + 1.9, BODY1 - 1.0, TOP + 0.95, TOP + 1.1, W - 0.75)
octa("riser_knob", "knob", "x", (0, 0.35, BODY0 + 4.6), 0.9, W / 2, W / 2 + 0.4)
octa("riser_knob_cap", "pin", "x", (0, 0.35, BODY0 + 4.6), 0.5, W / 2 + 0.4, W / 2 + 0.47)
# ================================================================ 아래 뒤쪽의 갈고리: 받치는 손을 거는 자리
# 앞코는 둥글다 (가로로 누운 팔각 기둥). 각진 상자가 그대로 튀어나와 있지 않게 한다
_hook_w = W - 0.5
sym("hook", "body", BODY1 - 2.3, BODY1, BELLY - 1.5, BELLY + 0.05, _hook_w)
octa("hook_nose", "body", "x", (0, BELLY - 0.75, BODY1 - 2.3), 1.5, -_hook_w / 2 - 0.01, _hook_w / 2 + 0.01)
octa("hook_pin", "knob", "x", (0, BELLY - 0.75, BODY1 - 2.3), 0.45, -_hook_w / 2 - 0.05, _hook_w / 2 + 0.05)
sym("hook_pad", "rubber", BODY1 - 2.3, BODY1 - 0.2, BELLY - 1.62, BELLY - 1.48, _hook_w - 0.4)
# ================================================================ 어깨받이: 길이 조절 바퀴와 두꺼운 고무판
sym("butt_rod_0", "pin", BODY1 - 0.1, REAR - 1.0, 0.1, 0.6, 0.6)
sym("butt_rod_1", "pin", BODY1 - 0.1, REAR - 1.0, -3.1, -2.6, 0.6)
octa("butt_wheel", "knob", "x", (0, -1.25, BODY1 + 0.5), 1.5, -0.35, 0.35)
octa("butt_wheel_hub", "pin", "x", (0, -1.25, BODY1 + 0.5), 0.6, -0.45, 0.45)
# 고무판의 위아래 끝은 한 단 좁아져 둥글게 마감된다
sym("butt_plate", "body", REAR - 1.1, REAR - 0.75, BELLY - 1.3, TOP + 0.5, W)
sym("butt_pad", "rubber", REAR - 0.8, REAR, BELLY - 1.36, TOP + 0.56, W + 0.15)
sym("butt_pad_top", "rubber", REAR - 0.78, REAR - 0.08, TOP + 0.54, TOP + 0.7, W - 0.25)
sym("butt_pad_bottom", "rubber", REAR - 0.78, REAR - 0.08, BELLY - 1.5, BELLY - 1.34, W - 0.25)
_ribs = 14
for _i in range(_ribs):
    _h = BELLY - 1.2 + _i * (TOP + 0.7 - BELLY + 0.9) / (_ribs - 1)
    sym(f"butt_rib_{_i}", "dark", REAR - 0.02, REAR + 0.07, _h - 0.06, _h + 0.06, W - 0.1)


if __name__ == "__main__":
    g.export("heavy_stock", MOUNT, None, None, 0.0, slot="stock")
