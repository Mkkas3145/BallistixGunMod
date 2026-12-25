"""앵글 손잡이 모델 생성기.

실행:  python gen_angled_grip.py
결과:  models/item/angled_grip.json, part/angled_grip.json, textures/item/angled_grip.png, items/angled_grip.json

만드는 방법과 좌표계는 gen_red_dot.py 와 같고, 그 스크립트의 도구를 그대로 쓴다.
핸드가드 아랫레일에 길게 물리는 쐐기 모양 손잡이다: 앞에서 뒤로 내려가는 비스듬한 판의 아랫면을 손바닥으로 받친다.
옆에서 보면 곧은 비스듬한 선으로 떨어지고, 앞코와 뒤꿈치는 둥글다. 옆면에는 홈이 팬 오목한 판, 아랫면에는 미끄럼 방지 줄이 있다.
수직 손잡이처럼 쥐는 것이 아니라 총을 몸 쪽으로 당겨 붙이는 자세가 된다.
받치는 손의 자리는 left_hand 에 있고, 효과(반동 감소)는 아이템 쪽에 있다 (ModItems.ANGLED_GRIP).
"""
import math

import gen_red_dot as g

g.elements.clear()                 # 레드도트의 부품을 비우고 새로 쌓는다
box, sym, octa = g.box, g.sym, g.octa
g.MATS["rubber"] = ((22, 22, 24, 255), 0)

CL = 10.5                          # 손잡이의 길이 방향 중심
RAIL = -1.95                       # 아랫레일의 아랫면 (총의 작성 좌표: 총열 축이 0)
MOUNT = (0, RAIL, CL)              # 레일 아랫면에 맞닿는 점
FRONT = 7.9                        # 손잡이의 앞끝 (앞 = 총구 쪽)
TOP = RAIL - 0.36                  # 받침의 아랫면
SLOPE = 22.5                       # 비스듬한 면의 기울기 (도). 뒤로 갈수록 내려간다
LENGTH = 4.3                       # 쐐기의 길이 (비스듬한 방향으로)
THICK = 0.85                       # 쐐기의 두께
W = 1.5                            # 폭
_sin, _cos = math.sin(math.radians(SLOPE)), math.cos(math.radians(SLOPE))
DROP = LENGTH * _sin               # 쐐기 뒤끝이 내려간 높이
REACH = LENGTH * _cos              # 쐐기가 길이 방향으로 차지하는 거리
L0 = FRONT + 0.3                   # 쐐기가 시작하는 곳 (기울이는 축)
PIVOT = (0, TOP, L0)
TILT = ("x", SLOPE, PIVOT)


def along(d, below=0.0):
    """쐐기를 따라 d 만큼 가고 윗면에서 below 만큼 내려간 점의 (H, L)."""
    return TOP - d * _sin - below * _cos, L0 + d * _cos - below * _sin


# 뒤끝의 둥근 뒤꿈치: 쐐기가 끝나는 곳의 가로로 누운 팔각 기둥. 손바닥 아랫부분이 여기에 걸린다
HEEL_H, HEEL_L = along(LENGTH, THICK * 0.5)
HEEL_D = THICK * 1.3
REAR = HEEL_L + HEEL_D * 0.5 + 0.25

# ================================================================ 받침: 레일을 길게 무는 죔쇠
sym("base", "body", FRONT, REAR, TOP, RAIL + 0.02, W)
sym("base_bevel", "pin", FRONT + 0.15, REAR - 0.15, TOP - 0.07, TOP + 0.02, W - 0.22)      # 받침과 쐐기 사이의 얕은 단
box("clamp_fixed", "pin", FRONT + 0.2, REAR - 0.2, RAIL - 0.1, RAIL + 0.26, -0.9, -0.74)
box("clamp_jaw", "pin", FRONT + 0.5, REAR - 0.5, RAIL - 0.1, RAIL + 0.26, 0.74, 0.92)
for _i, _l in enumerate((FRONT + 1.0, (FRONT + REAR) / 2, REAR - 1.0)):
    octa(f"clamp_bolt_{_i}", "knob", "x", (0.9, RAIL - 0.04, _l), 0.34, 0.92, 1.1)
    box(f"clamp_bolt_{_i}_slot", "dark", _l - 0.035, _l + 0.035, RAIL - 0.16, RAIL + 0.08, 1.1, 1.112)
# ================================================================ 쐐기
# 몸통: 기울인 두꺼운 판 하나. 옆에서 보면 윗변과 아랫변이 모두 곧은 비스듬한 선이다
sym("wedge", "body", L0, L0 + LENGTH, TOP - THICK, TOP, W, rot=TILT)
# 손바닥이 닿는 아랫면: 몸통보다 좁은 띠가 한 단 더 내려와서 모서리가 두 단으로 깎여 보인다
sym("palm", "tube", L0 + 0.12, L0 + LENGTH - 0.05, TOP - THICK - 0.14, TOP - THICK + 0.03, W - 0.4, rot=TILT)
# 그 위의 미끄럼 방지 줄: 가로로 놓인 도드라진 띠
for _i in range(7):
    _d = 0.55 + _i * 0.52
    sym(f"palm_rib_{_i}", "pin", L0 + _d - 0.08, L0 + _d + 0.08, TOP - THICK - 0.2, TOP - THICK - 0.13, W - 0.62, rot=TILT)
# 받침과 쐐기 윗면 사이의 세모난 틈을 채운다. 계단 모양의 상자들인데, 아랫부분은 쐐기 속에 묻혀서
# 겉으로는 쐐기 윗변을 따라 곧게 잘린 세모로 보인다 (계단이 드러나지 않는다)
_steps = 8
for _i in range(_steps):
    # (음영이 없는 재질을 쓴다. 상자마다 음영이 따로 들어가면 세모 안에 세로줄이 생긴다)
    sym(f"fill_{_i}", "tube", L0 + REACH * _i / _steps, L0 + REACH + 0.02, TOP - DROP * (_i + 1) / _steps, TOP + 0.01, W - 0.02)
# 옆면의 오목한 판: 양옆에 얇게 덧댄 어두운 판과 그 위의 비스듬한 홈
for _side, _x in (("l", -W / 2), ("r", W / 2)):
    _x0, _x1 = (_x - 0.015, _x + 0.005) if _x < 0 else (_x - 0.005, _x + 0.015)
    box(f"panel_{_side}", "tube", L0 + 0.5, L0 + LENGTH - 0.45, TOP - THICK + 0.16, TOP - 0.14, _x0, _x1, rot=TILT)
    _g0, _g1 = (_x - 0.03, _x + 0.005) if _x < 0 else (_x - 0.005, _x + 0.03)
    for _i in range(5):
        _d = 0.95 + _i * 0.62
        box(f"panel_{_side}_groove_{_i}", "dark", L0 + _d - 0.05, L0 + _d + 0.05, TOP - THICK + 0.24, TOP - 0.22, _g0, _g1, rot=TILT)
# 앞코: 쐐기 앞끝을 감싸는 둥근 마구리와, 검지가 걸리는 낮은 턱
_nose_h, _nose_l = along(0.0, THICK * 0.5)
octa("nose", "body", "x", (0, _nose_h, _nose_l), THICK * 1.08, -W / 2 + 0.01, W / 2 - 0.01)
sym("shelf", "pin", FRONT - 0.1, FRONT + 0.34, TOP - 0.3, RAIL - 0.02, W - 0.1)
# 뒤꿈치: 둥근 끝과, 그것을 받침에 잇는 기둥, 고무 덧판
octa("heel", "body", "x", (0, HEEL_H, HEEL_L), HEEL_D, -W / 2, W / 2)
sym("heel_post", "body", HEEL_L - 0.2, REAR - 0.12, HEEL_H, TOP + 0.01, W - 0.02)
octa("heel_pad", "rubber", "x", (0, HEEL_H, HEEL_L), HEEL_D * 0.62, -W / 2 - 0.03, W / 2 + 0.03)
octa("heel_pin", "knob", "x", (0, HEEL_H, HEEL_L), HEEL_D * 0.24, -W / 2 - 0.06, W / 2 + 0.06)


if __name__ == "__main__":
    g.export("angled_grip", MOUNT, None, None, 0.0, slot="grip", extra={
        # 받치는 손의 자리 (작성 좌표). 손바닥으로 비스듬한 아랫면을 받치므로 핸드가드를 받칠 때와 같은 방향이고,
        # 손잡이의 두께만큼 아래, 조금 뒤에 온다. rotation 은 팔의 방향 (총의 hands.left 와 같은 뜻)
        "left_hand": {"hand_center": (-1.5, -6.7, CL + 0.8), "rotation": [24, -50, 0]},
    })
