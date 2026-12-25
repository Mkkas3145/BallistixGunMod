"""대용량 탄창 모델 생성기.

실행:  python gen_ext_magazine.py
결과:  models/item/ext_magazine.json, part/ext_magazine.json, textures/item/ext_magazine.png, items/ext_magazine.json

만드는 방법과 좌표계는 gen_red_dot.py 와 같고, 그 스크립트의 도구를 그대로 쓴다.
어느 총에도 쓸 수 있는 탄창 파츠다. 특정 총의 탄창을 늘인 것이 아니라 제 모양과 제 텍스처를 가진 모델 하나이고,
총마다 탄창 자리(gun/<총>.json 의 mounts.magazine)와 그 기울기(mount_rotations.magazine)만 정해 주면 거기에 꽂힌다.
그래서 모델은 곧게 선 모습으로 만든다: 윗면 가운데(MOUNT)가 탄창 삽입구에 오고, 삽입구의 기울기만큼 통째로 돈다.

모양: 폴리머 40발 탄창. 윗부분은 곧고 아랫부분은 앞으로 살짝 굽는다. 앞뒤 모서리에 미끄럼 방지 줄,
뒤쪽에 남은 탄을 보는 창, 두 부분이 만나는 곳에 띠, 바닥에 넓은 고무 바닥판.
용량(40발)은 아이템 쪽에 있다 (ModItems.EXT_MAGAZINE).
"""
import gen_red_dot as g

g.elements.clear()                 # 레드도트의 부품을 비우고 새로 쌓는다
box, sym, octa = g.box, g.sym, g.octa
g.MATS["rubber"] = ((22, 22, 24, 255), 0)
g.MATS["brass"] = ((176, 138, 62, 255), 6)

CL = 20.0                          # 탄창의 길이 방향 중심 (값 자체는 뜻이 없다: 모델은 MOUNT 를 기준으로 옮겨진다)
MOUNT = (0, 0, CL)                 # 윗면 가운데: 총의 탄창 삽입구에 오는 점. 이 위는 총 속에 들어간다
W = 1.36                           # 폭
D = 4.1                            # 앞뒤 길이
F, B = CL - D / 2, CL + D / 2      # 앞면(총구 쪽), 뒷면
BEND_H = -4.6                      # 여기서부터 아래가 굽는다
BOTTOM = -9.9                      # 바닥판의 윗면 (기본 30발 탄창은 -7.2 쯤에서 끝난다)
BEND = ("x", 7, (0, BEND_H, CL))   # 아랫부분의 굽음: 바닥이 앞으로 간다

# ================================================================ 총 속에 들어가는 윗부분 (탄창을 뺐을 때만 보인다)
sym("top", "body", F + 0.2, B - 0.2, 0.0, 1.5, W - 0.1)
sym("lips", "pin", F + 0.5, B - 0.5, 1.5, 1.66, W - 0.4)
sym("round", "brass", F + 0.7, B - 0.9, 1.6, 1.86, 0.42)          # 맨 위에 물린 탄
# ================================================================ 몸통: 곧은 윗부분과 굽은 아랫부분
sym("upper", "body", F, B, BEND_H - 0.1, 0.12, W)
sym("lower", "body", F, B, BOTTOM, BEND_H + 0.35, W, rot=BEND)
# 두 부분이 만나는 곳의 띠 (굽는 자리의 틈을 가린다)
sym("joint", "pin", F - 0.06, B + 0.06, BEND_H - 0.2, BEND_H + 0.22, W + 0.1)
# 앞뒤 모서리의 미끄럼 방지 줄: 옆면 앞쪽에 가로로 놓인 도드라진 띠
for _i in range(7):
    _h = -0.75 - _i * 0.52
    sym(f"rib_upper_{_i}", "pin", F - 0.02, F + 1.25, _h - 0.09, _h + 0.09, W + 0.11)
for _i in range(8):
    _h = BEND_H - 0.7 - _i * 0.52
    sym(f"rib_lower_{_i}", "pin", F - 0.02, F + 1.25, _h - 0.09, _h + 0.09, W + 0.11, rot=BEND)
sym("rib_rail_upper", "pin", F + 1.25, F + 1.42, -4.1, -0.5, W + 0.11)
sym("rib_rail_lower", "pin", F + 1.25, F + 1.42, BOTTOM + 0.6, BEND_H - 0.45, W + 0.11, rot=BEND)
# 남은 탄을 보는 창: 뒤쪽의 세로로 긴 어두운 홈과 그 테, 안에 비치는 탄
sym("window_frame_upper", "tube", B - 1.2, B - 0.5, -4.2, -0.8, W + 0.03)
sym("window_upper", "dark", B - 1.05, B - 0.65, -4.05, -0.95, W + 0.05)
sym("window_frame_lower", "tube", B - 1.2, B - 0.5, BOTTOM + 0.9, BEND_H - 0.6, W + 0.03, rot=BEND)
sym("window_lower", "dark", B - 1.05, B - 0.65, BOTTOM + 1.05, BEND_H - 0.75, W + 0.05, rot=BEND)
for _i in range(4):
    _h = -1.5 - _i * 0.7
    sym(f"window_round_{_i}", "brass", B - 0.98, B - 0.72, _h - 0.12, _h + 0.12, W + 0.07)
# 용량 표시: 창 아래의 흰 줄 넷 (10발씩)
for _i in range(4):
    sym(f"mark_{_i}", "white", B - 1.55 - _i * 0.3, B - 1.43 - _i * 0.3, BOTTOM + 0.45, BOTTOM + 0.95, W + 0.02, rot=BEND)
# ================================================================ 바닥판: 몸통보다 넓은 고무판과 당기는 턱
sym("base_band", "pin", F - 0.05, B + 0.05, BOTTOM - 0.02, BOTTOM + 0.38, W + 0.08, rot=BEND)
sym("floorplate", "rubber", F - 0.22, B + 0.22, BOTTOM - 0.42, BOTTOM, W + 0.26, rot=BEND)
sym("floor_bottom", "body", F + 0.1, B - 0.1, BOTTOM - 0.55, BOTTOM - 0.42, W - 0.1, rot=BEND)
sym("pull_tab", "rubber", F - 0.5, F - 0.2, BOTTOM - 0.36, BOTTOM - 0.06, W - 0.2, rot=BEND)


if __name__ == "__main__":
    g.export("ext_magazine", MOUNT, None, None, 0.0, slot="magazine")
    # 손에 들었을 때: 파츠의 기본 배치는 작은 조준기에 맞춘 크기라, 길쭉한 탄창은 화면을 가린다. 작게, 조금 아래로 든다
    import json
    import os
    path = os.path.join(g.RES, "models", "item", "ext_magazine.json")
    with open(path, encoding="utf-8") as f:
        data = json.load(f)
    for hand in ("firstperson_righthand", "firstperson_lefthand"):
        data["display"][hand] = {"rotation": [0, 8, 0], "translation": [1, 1, 0], "scale": [0.6, 0.6, 0.6]}
    with open(path, "w", encoding="utf-8") as f:
        json.dump(data, f, indent="\t")
