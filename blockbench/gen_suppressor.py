"""소음기 모델 생성기.

실행:  python gen_suppressor.py
결과:  models/item/suppressor.json, part/suppressor.json, textures/item/suppressor.png, items/suppressor.json

만드는 방법과 좌표계는 gen_red_dot.py 와 같고, 그 스크립트의 도구를 그대로 쓴다.
어느 총에도 쓸 수 있는 총구 파츠다: 뒷면 가운데(MOUNT)가 총의 총구 자리(gun/<총>.json 의 mounts.muzzle)에 온다.
총의 소염기를 덮어씌우는 방식이라 뒤쪽은 비어 있고, 총구 자리는 소염기 밑동으로 잡는다.

모양: 굵은 원통. 뒤끝에 돌려 잠그는 굵은 고리(홈이 팬), 몸통에 얕은 홈 몇 줄, 앞끝에 한 단 가는 마개와 탄이 나가는 구멍.
효과(총성·화염)는 아이템 쪽에 있다 (ModItems.SUPPRESSOR).
"""
import gen_red_dot as g

g.elements.clear()                 # 레드도트의 부품을 비우고 새로 쌓는다
box, sym, octa, ring = g.box, g.sym, g.octa, g.ring
g.HC = 0.0                         # ring 이 쓰는 중심 높이: 총열 축

REAR = 27.0                        # 뒤끝 (총 쪽)
FRONT = 19.6                       # 앞끝 (탄이 나가는 쪽)
MOUNT = (0, 0, REAR)               # 뒷면 가운데: 총의 총구 자리에 오는 점
R = 0.9                            # 몸통의 반지름 (총의 소염기는 0.6)
WALL = 0.22

# ================================================================ 몸통
ring("tube", "tube", FRONT + 0.7, REAR - 0.75, R, WALL)
# 몸통의 얕은 홈: 일정한 간격의 어두운 띠
for _i in range(5):
    _l = FRONT + 1.5 + _i * 0.95
    ring(f"groove_{_i}", "dark", _l, _l + 0.07, R + 0.004, 0.04)
# 평평하게 깎은 면 (공구를 거는 자리): 앞쪽의 조금 가는 띠
ring("flats", "pin", FRONT + 0.7, FRONT + 1.15, R + 0.03, 0.1)
# ================================================================ 뒤끝: 돌려 잠그는 고리
ring("collar", "pin", REAR - 0.8, REAR - 0.1, R + 0.1, 0.3)
for _i in range(4):
    ring(f"collar_groove_{_i}", "dark", REAR - 0.72 + _i * 0.16, REAR - 0.66 + _i * 0.16, R + 0.104, 0.04)
ring("collar_lip", "tube", REAR - 0.14, REAR, R - 0.04, 0.26)
# 잠금 표시: 고리 위의 흰 점과 몸통 위의 흰 줄
box("lock_dot", "white", REAR - 0.5, REAR - 0.38, R + 0.1, R + 0.112, -0.06, 0.06)
box("lock_line", "white", REAR - 1.2, REAR - 0.9, R, R + 0.012, -0.04, 0.04)
# ================================================================ 앞끝: 한 단 가는 마개와 탄이 나가는 구멍
ring("cap_step", "tube", FRONT + 0.3, FRONT + 0.76, R - 0.06, 0.3)
ring("cap", "pin", FRONT, FRONT + 0.36, R - 0.18, R - 0.18 - 0.2)          # 구멍 반지름 0.2
ring("cap_ring", "dark", FRONT + 0.02, FRONT + 0.3, R - 0.5, 0.1)          # 구멍 둘레의 어두운 테 (앞면에서만 보인다)
sym("bore", "dark", FRONT + 0.25, FRONT + 0.4, -0.24, 0.24, 0.48)          # 구멍 속 (안이 들여다보이지 않게 막는다)


if __name__ == "__main__":
    g.export("suppressor", MOUNT, None, None, 0.0, slot="muzzle")
