"""보정기 모델 생성기.

실행:  python gen_compensator.py
결과:  models/item/compensator.json, part/compensator.json, textures/item/compensator.png, items/compensator.json

만드는 방법과 좌표계는 gen_red_dot.py 와 같고, 그 스크립트의 도구를 그대로 쓴다.
어느 총에도 쓸 수 있는 총구 파츠다: 뒷면 가운데(MOUNT)가 총의 총구 자리(gun/<총>.json 의 mounts.muzzle)에 온다.
총의 소염기를 덮어씌우는 방식이라 속이 비어 있고, 소염기보다 조금만 길어서 총구 화염이 앞에서 그대로 나온다.

모양: 짧고 굵은 원통. 양옆에 가스가 빠지는 긴 구멍 셋, 위에 둥근 구멍 둘(위로 뿜어 총구가 들리는 것을 누른다),
아래는 막혀 있다. 뒤끝에 조임 고리, 앞끝에 한 단 가는 테와 탄이 나가는 구멍.
효과(반동 감소)는 아이템 쪽에 있다 (ModItems.COMPENSATOR).
"""
import gen_red_dot as g

g.elements.clear()                 # 레드도트의 부품을 비우고 새로 쌓는다
box, sym, octa, ring = g.box, g.sym, g.octa, g.ring
g.HC = 0.0                         # ring 이 쓰는 중심 높이: 총열 축

REAR = 27.0                        # 뒤끝 (총 쪽)
FRONT = 24.85                      # 앞끝 (탄이 나가는 쪽). 총의 소염기 끝(뒤끝에서 1.6)보다 조금 앞이다
MOUNT = (0, 0, REAR)               # 뒷면 가운데: 총의 총구 자리에 오는 점
R = 0.8                            # 몸통의 반지름 (총의 소염기는 0.6)
WALL = 0.2

# ================================================================ 몸통과 뒤끝의 조임 고리
ring("body", "tube", FRONT + 0.3, REAR - 0.5, R, WALL)
ring("nut", "pin", REAR - 0.55, REAR, R + 0.06, 0.26)
for _i in range(2):
    ring(f"nut_groove_{_i}", "dark", REAR - 0.42 + _i * 0.2, REAR - 0.36 + _i * 0.2, R + 0.064, 0.04)
# 조임 고리의 평평하게 깎은 면 (공구를 거는 자리): 양옆
for _side, _x in (("l", -1), ("r", 1)):
    box(f"nut_flat_{_side}", "knob", REAR - 0.5, REAR - 0.05, -0.2, 0.2, _x * (R + 0.06) - 0.012, _x * (R + 0.06) + 0.012)
# ================================================================ 가스 구멍
# 양옆의 긴 구멍 셋: 몸통 옆면(16각 기둥의 평평한 면)에 얹은 어두운 판. 둘레에 밝은 테를 둘러 파인 것처럼 보이게 한다
for _side, _x in (("l", -1), ("r", 1)):
    for _i in range(3):
        _l = FRONT + 0.5 + _i * 0.44
        box(f"port_{_side}_{_i}_rim", "pin", _l - 0.04, _l + 0.3, -0.15, 0.15, _x * R - 0.008, _x * R + 0.008)
        box(f"port_{_side}_{_i}", "dark", _l, _l + 0.26, -0.11, 0.11, _x * R - 0.014, _x * R + 0.014)
# 위의 구멍 둘: 위로 뿜는 가스가 총구를 눌러 준다
for _i in range(2):
    _l = FRONT + 0.62 + _i * 0.56
    box(f"port_top_{_i}_rim", "pin", _l - 0.04, _l + 0.34, R - 0.008, R + 0.008, -0.15, 0.15)
    box(f"port_top_{_i}", "dark", _l, _l + 0.3, R - 0.014, R + 0.014, -0.11, 0.11)
# ================================================================ 앞끝: 한 단 가는 테와 탄이 나가는 구멍
ring("crown_step", "tube", FRONT + 0.12, FRONT + 0.36, R - 0.06, 0.24)
ring("crown", "pin", FRONT, FRONT + 0.18, R - 0.14, R - 0.14 - 0.3)       # 구멍 반지름 0.3 (화염이 지나간다)
ring("crown_ring", "dark", FRONT + 0.01, FRONT + 0.15, R - 0.34, 0.08)    # 구멍 둘레의 어두운 테


if __name__ == "__main__":
    g.export("compensator", MOUNT, None, None, 0.0, slot="muzzle")
