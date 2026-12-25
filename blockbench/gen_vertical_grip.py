"""수직 손잡이 모델 생성기.

실행:  python gen_vertical_grip.py
결과:  models/item/vertical_grip.json, part/vertical_grip.json, textures/item/vertical_grip.png, items/vertical_grip.json

만드는 방법과 좌표계는 gen_red_dot.py 와 같고, 그 스크립트의 도구를 그대로 쓴다.
핸드가드 아랫레일에 물리는 받침과, 그 아래로 곧게 내려가는 팔각 기둥 손잡이다.
받치는 손은 핸드가드 대신 이 손잡이를 쥔다 (left_hand). 효과(반동 감소)는 아이템 쪽에 있다 (ModItems.VERTICAL_GRIP).
"""
import gen_red_dot as g

g.elements.clear()                 # 레드도트의 부품을 비우고 새로 쌓는다
box, sym, octa = g.box, g.sym, g.octa
g.MATS["rubber"] = ((22, 22, 24, 255), 0)

CL = 10.5                          # 손잡이의 길이 방향 중심
RAIL = -1.95                       # 아랫레일의 아랫면 (총의 작성 좌표: 총열 축이 0)
MOUNT = (0, RAIL, CL)              # 레일 아랫면에 맞닿는 점
TOP = RAIL - 0.42                  # 받침의 아랫면 = 손잡이 기둥이 시작하는 곳
BOTTOM = -7.1                      # 손잡이의 맨 아래

# ================================================================ 받침: 레일을 양옆에서 무는 죔쇠
sym("base", "body", CL - 0.95, CL + 0.95, TOP, RAIL + 0.02, 1.5)
box("clamp_fixed", "pin", CL - 0.9, CL + 0.9, RAIL - 0.12, RAIL + 0.26, -0.9, -0.74)
box("clamp_jaw", "pin", CL - 0.75, CL + 0.75, RAIL - 0.12, RAIL + 0.26, 0.74, 0.92)
octa("clamp_bolt", "knob", "x", (0.9, RAIL - 0.06, CL), 0.36, 0.92, 1.12)
box("clamp_bolt_slot", "dark", CL - 0.035, CL + 0.035, RAIL - 0.18, RAIL + 0.06, 1.12, 1.132)
# ================================================================ 손잡이: 팔각 기둥. 목은 가늘고 아래로 갈수록 조금 굵다
octa("neck", "pin", "H", (0, 0, CL), 1.15, TOP - 0.3, TOP + 0.02)
octa("shaft_upper", "body", "H", (0, 0, CL), 1.36, -4.6, TOP - 0.28)
octa("shaft_lower", "body", "H", (0, 0, CL), 1.46, BOTTOM + 0.34, -4.56)
# 미끄럼 방지 홈: 기둥보다 살짝 가는 어두운 띠가 아니라, 기둥 겉에 얇게 도드라진 띠 (가는 띠는 기둥 속에 묻혀 안 보인다)
for _i, _h in enumerate((-3.25, -3.85, -4.45, -5.15, -5.75)):
    octa(f"rib_{_i}", "pin", "H", (0, 0, CL), 1.5 if _h > -4.6 else 1.6, _h - 0.07, _h + 0.07)
# 바닥: 넓은 고무 마개와 가운데의 나사 (속이 빈 보관함의 뚜껑)
octa("cap", "rubber", "H", (0, 0, CL), 1.7, BOTTOM, BOTTOM + 0.36)
octa("cap_screw", "knob", "H", (0, 0, CL), 0.6, BOTTOM - 0.05, BOTTOM + 0.01)


if __name__ == "__main__":
    g.export("vertical_grip", MOUNT, None, None, 0.0, slot="grip", extra={
        # 받치는 손이 쥐는 자리 (작성 좌표). 손은 팔 굵기만 한 상자라 손잡이를 감싸면 손잡이가 통째로 가려진다.
        # 그래서 손잡이가 손의 오른쪽 가장자리에 걸치도록 손을 왼쪽으로, 목이 드러나도록 아래로 둔다.
        # rotation 은 팔의 방향 (총의 hands.left 와 같은 뜻): 핸드가드를 받칠 때와 같은 방향에서 조금 더 치켜든다
        "left_hand": {"hand_center": (-2.3, -6.2, CL + 0.5), "rotation": [32, -46, 0]},
    })
