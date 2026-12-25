"""슈타이어 AUG (A3) 모델 생성기. 불펍: 탄창과 기관부가 손잡이 뒤, 개머리판 속에 있다.

실행:  python gen_aug.py   (그다음 python gui_fit.py 로 인벤토리 아이콘 배치를 다시 계산한다)
결과:  models/item/aug.json                  몸통 (총열, 검은 몸통과 위아래 레일, 모래색 플라스틱 개머리판)
       models/item/aug_bolt.json             구멍으로 보이는 노리쇠뭉치 (쏠 때 뒤로 움직인다)
       models/item/aug_charging_handle.json  왼쪽 앞의 장전손잡이 (둘러보기 때 당긴다)
       models/item/aug_magazine.json         탄창 (검은 플라스틱, 와플 무늬)
       models/item/aug_ext_magazine.json     대용량 탄창 (탄창 파츠를 달았을 때 기본 탄창 대신 보인다)
       models/item/aug_iron_sights.json      A자 날개가 달린 접이식 기계식 조준기 (조준기 파츠를 달면 숨긴다)
       textures/item/aug.png, items/aug.json, gun/aug.json

좌표계와 도구는 gen_red_dot.py 와 같다: (x, H, L) = (좌우, 높이, 길이). 총열 축이 H = 0, 뒤로 갈수록 L 이 커진다.
치수는 실물 옆모습 사진에서 쟀다 (1 단위 = 약 20mm, 총구 L 5 ~ 어깨받이 L 45.6).

HK416 과 손잡이의 자리가 다르다 (AUG 는 L 24.8~28.2, HK416 은 L 28.5~31). 모델이 놓일 수 있는 범위(뒤로 L 46 까지) 때문에
손잡이를 HK416 의 자리에 맞춰 그릴 수 없어서, 대신 총을 화면에 놓는 배치(display)를 그만큼 뒤로 옮긴다: 1인칭에서 손잡이를 쥔
손의 자리는 HK416 과 같다. 그 밖에 HK416 과 다른 것은 기준점 데이터(gun/aug.json)에 적는다:
 - 총구 끝: L = 5. 총구 화염이 이만큼 뒤에서 난다 (anim.muzzle)
 - 탄창: 손잡이 뒤. HK416 의 탄창 자리에서 벗어난 양이 reload_offset 이고, 재장전 모션이 그만큼 옮겨 간다
 - 두 손의 자리 (hands): 오른손은 손잡이, 받치는 손은 몸통 아래의 띠
파츠는 조준기, 총구, 손잡이, 탄창을 달 수 있다 (손잡이는 앞 뭉치 밑의 짧은 레일에). 개머리판은 총에 붙어 있다.
탄창은 규격이 달라 전용 모델을 쓴다.
"""
import copy
import json
import math
import os

import bevel_steps
import gen_red_dot as g

g.elements.clear()                 # 레드도트의 부품을 비우고 새로 쌓는다
box, sym, octa, ring = g.box, g.sym, g.octa, g.ring
g.HC = 0.0                         # ring 이 쓰는 중심 높이: 총열 축
g.MATS.update({
    "stock":       ((170, 148, 110, 255), 11),   # 모래색 플라스틱: 개머리판, 손잡이
    "stock_dark":  ((138, 118, 86, 255), 8),
    "steel":       ((44, 46, 51, 255), 9),       # 검은 쇠: 총열, 몸통, 레일
    "steel_dark":  ((30, 31, 35, 255), 7),       # 조작부, 단추
    "steel_light": ((88, 90, 96, 255), 8),       # 닳은 쇠: 노리쇠, 핀
    "rubber":      ((24, 24, 26, 255), 5),       # 어깨받이의 고무, 탄창 바닥
    # 탄창: 속이 비치지 않는 검은 플라스틱. 칸(도드라진 면), 칸 사이의 골, 빛 받는 윗변, 그늘진 아랫변, 두꺼운 등
    "mag":             ((60, 61, 60, 255), 7),
    "mag_groove":      ((38, 39, 39, 255), 5),
    "mag_light":       ((92, 93, 90, 255), 4),
    "mag_shade":       ((26, 27, 27, 255), 4),
    "mag_spine":       ((46, 47, 47, 255), 6),
    "brass":           ((196, 160, 74, 255), 6),     # 맨 위의 탄 (탄창을 뺐을 때 보인다)
    "copper":          ((176, 104, 62, 255), 5),
})

GROUPS = []                        # (이름, 그 묶음이 시작하는 요소 번호)


def group(name):
    GROUPS.append((name, len(g.elements)))


def arc(name, mat, L0, L1, r, wall, skip):
    """ring 과 같되 skip 에 든 조각(0 = 맨 위, 시계 방향으로 16조각)을 뺀다: 한쪽이 트인 고리."""
    ring(name, mat, L0, L1, r, wall)
    gone = {f"{name}_{i}" for i in skip} | {f"{name}_{i}_end" for i in skip}
    g.elements[:] = [e for e in g.elements if e["name"] not in gone]


def both(name, mat, L0, L1, H0, H1, x0, x1, **kw):
    """좌우 양쪽에 같은 상자를 하나씩 (x0 < x1, 오른쪽 기준)."""
    box(name + "_r", mat, L0, L1, H0, H1, x0, x1, **kw)
    box(name + "_l", mat, L0, L1, H0, H1, -x1, -x0, **kw)


def bevel(name, mat, L0, L1, H, W, c, bottom=False):
    """길이 방향으로 뻗은 몸통의 윗모서리 둘(bottom 이면 아랫모서리 둘)을 45도로 깎은 면.
    H = 그 면의 높이(윗면 또는 아랫면), W = 몸통의 폭, c = 깎는 깊이.
    좁은 상자를 한 단 더 쌓아 모서리를 표현하면 단면이 계단처럼 보인다. 여기서는 기울인 상자를 모서리에 놓아
    실제로 비스듬한 면을 만든다. 상자의 나머지는 몸통 속에 묻힌다 (자리 계산은 bevel_steps.wedge).
    부르는 쪽은 몸통을 H 에서 c 만큼 못 미치게 쌓고, 그 위(아래)에 폭 W - 2c 의 띠를 H 까지 얹어야 한다 (capped 가 한다).
    모서리마다 상자는 하나뿐이어야 한다: 같은 면에 상자 둘이 겹치면 그 자리가 깜빡인다."""
    for side in (-1, 1):
        x0, y0, x1, y1, angle, ox, oh = bevel_steps.wedge(side * (W / 2 - c), H + c if bottom else H - c, c, c, side, bottom)
        box(f"{name}_{'l' if side < 0 else 'r'}", mat, L0, L1, y0, y1, x0, x1, rot=("z", angle, (ox, oh, (L0 + L1) / 2)))


def capped(name, mat, L0, L1, H0, H1, W, c, bottom=False):
    """윗모서리(bottom 이면 아랫모서리)를 45도로 깎은 몸통 하나: 몸통 + 좁은 띠 + 깎인 면."""
    if bottom:
        sym(name, mat, L0, L1, H0 + c, H1, W)
        sym(name + "_flat", mat, L0, L1, H0, H0 + c + 0.01, W - 2 * c)
        bevel(name + "_bevel", mat, L0, L1, H0, W, c, bottom=True)
    else:
        sym(name, mat, L0, L1, H0, H1 - c, W)
        sym(name + "_flat", mat, L0, L1, H1 - c - 0.01, H1, W - 2 * c)
        bevel(name + "_bevel", mat, L0, L1, H1, W, c)


RAIL_TOP = 1.8                     # 윗레일의 윗면
SIGHT_H = RAIL_TOP + 1.0           # 조준선의 높이 (세운 접이식 조준기)
MUZZLE_L = 5.0                     # 총구 끝
BODY_W, STOCK_W = 1.9, 2.4         # 검은 몸통과 개머리판의 폭
_SIDE, _SHELL = BODY_W / 2, STOCK_W / 2
# 두 손과 탄창의 자리 (기준점 데이터에 쓴다)
GRIP_L, GRIP_H = 26.4, -5.7        # 권총손잡이의 가운데
HAND_L, HAND_H = 18.6, -5.3        # 받치는 손의 가운데: 몸통 아래의 띠를 밑에서 받친다 (손잡이 파츠를 달면 그 파츠를 쥔다)
MAG_L, MAG_H = 32.6, -4.1          # 탄창이 도는 축 (삽입구의 아랫면 가운데)
# 재장전 자세와 동작은 다른 총(HK416)과 같다: 총을 따로 돌리거나 내밀지 않고, 탄창을 들고 앞을 지나가는 동작도 넣지 않는다.
# 탄창이 손잡이 뒤, 눈 옆에 있어서 갈아 끼우는 모습은 보이지 않는다. 왼손이 뒤로 갔다가 돌아오고, 그동안 총이 충격을 받는다.
# (탄창을 앞으로 들고 오가는 동작과 장전손잡이를 치는 동작을 만들어 봤지만, 이쪽이 더 낫다는 판단으로 되돌렸다)
RELOAD_TURN = [0.0, 0.0, 0.0]      # 재장전하는 동안 총을 더 돌리는 양 {피치, 요, 롤} (도)
RELOAD_SHIFT = [0.0, 0.0, 0.0]     # 옮겨 드는 양 {오른쪽, 위, 뒤} (블록)
RELOAD_PUSH = 0.0                  # 총의 길이 방향으로 내미는 양 (모델 단위)
HANDLE_L = 18.5                    # 장전손잡이의 자리


def plate(name, mat, L0, L1, H0, H1, x, depth=0.012, **kw):
    """양쪽 옆면에 붙는 얇은 판 (옆면 자리 x 에서 depth 만큼 도드라진다)."""
    both(name, mat, L0, L1, H0, H1, x - 0.01, x + depth, **kw)


def left_plate(name, mat, L0, L1, H0, H1, x, depth=0.012):
    """왼쪽 옆면에만 붙는 얇은 판."""
    box(name, mat, L0, L1, H0, H1, -x - depth, -x + 0.01)


# ================================================================ 몸통
group("aug")
# ---- 총구: 새장 모양 소염기 (긴 틈이 둘러 나 있다)
ring("fh", "steel_dark", MUZZLE_L, MUZZLE_L + 1.6, 0.48, 0.26)
ring("bore", "dark", MUZZLE_L + 0.02, MUZZLE_L + 0.2, 0.22, 0.22)
for _i, (_x0, _x1, _h0, _h1) in enumerate(((-0.07, 0.07, 0.28, 0.5), (0.28, 0.5, -0.07, 0.07), (-0.5, -0.28, -0.07, 0.07))):
    box(f"fh_slot_{_i}", "dark", MUZZLE_L + 0.25, MUZZLE_L + 1.2, _h0, _h1, _x0, _x1)
ring("fh_base", "steel", MUZZLE_L + 1.55, MUZZLE_L + 1.95, 0.52, 0.18)
# ---- 총열: 앞은 가늘고, 가운데쯤에 나사산 마디가 있고, 뒤쪽은 굵다
ring("barrel", "steel", MUZZLE_L + 1.9, 12.0, 0.36, 0.36)
for _i in range(4):
    ring(f"barrel_thread_{_i}", "steel_dark", 8.5 + _i * 0.22, 8.6 + _i * 0.22, 0.4, 0.08)
ring("barrel_rear", "steel", 11.9, 15.4, 0.5, 0.5)
ring("barrel_collar", "steel_dark", 11.8, 12.3, 0.56, 0.2)
# ---- 총열을 무는 앞 뭉치: 검은 몸통의 앞끝
capped("front_block", "steel", 15.3, 17.1, -2.0, 1.5, BODY_W + 0.1, 0.3)
sym("front_block_nose", "steel_dark", 14.9, 15.35, -1.2, 0.9, 1.3)
octa("front_lock", "steel_dark", "x", (0, 0.2, 16.2), 0.7, -_SIDE - 0.14, _SIDE + 0.14)        # 총열을 푸는 단추
octa("front_lock_cap", "steel_light", "x", (0, 0.2, 16.2), 0.34, -_SIDE - 0.18, _SIDE + 0.18)
# ---- 아랫레일: 앞 뭉치 밑의 짧은 레일. 손잡이 파츠를 여기에 단다 (기본으로 달린 앞손잡이는 없다)
GRIP_RAIL_L0, GRIP_RAIL_L1, GRIP_RAIL_BOTTOM = 14.3, 17.7, -2.45
sym("rail_bottom_mount", "steel", 14.3, 15.4, -2.05, -0.9, 1.1)                         # 총열 밑동에서 레일을 내려 받치는 뭉치
sym("rail_bottom_base", "steel_dark", GRIP_RAIL_L0, GRIP_RAIL_L1, -2.24, -2.0, 1.1)
for _i in range(6):
    sym(f"rail_bottom_{_i}", "steel", GRIP_RAIL_L0 + 0.12 + _i * 0.55, GRIP_RAIL_L0 + 0.44 + _i * 0.55, GRIP_RAIL_BOTTOM, -2.24, 1.2)
# ---- 검은 몸통(알루미늄): 앞 뭉치에서 개머리판 속까지 이어진 긴 상자. 개머리판 앞으로 드러난 부분이 보인다
capped("receiver", "steel", 16.9, 40.5, -1.75, 1.22, BODY_W, 0.3)
sym("receiver_belly", "steel", 16.9, 24.2, -2.0, -1.7, BODY_W - 0.3)
# 옆면: 장전손잡이가 다니는 긴 홈 둘 (가운데가 막혀 있다), 그 아래의 골
for _i, (_l0, _l1) in enumerate(((18.0, 20.1), (20.5, 22.9))):
    plate(f"receiver_slot_{_i}", "dark", _l0, _l1, -0.14, 0.16, _SIDE)
plate("receiver_slot_lip", "steel_dark", 17.8, 23.1, 0.16, 0.26, _SIDE, 0.03)
plate("receiver_line", "steel_dark", 17.3, 24.0, -1.0, -0.92, _SIDE)
box("receiver_arrow", "white", 22.2, 22.7, -0.55, -0.45, -_SIDE - 0.02, -_SIDE - 0.01)
# 윗레일: 앞 뭉치 뒤에서 탄창 위까지. 개머리판 위로도 이어진다
sym("rail_riser", "steel", 17.0, 32.1, 1.2, 1.5, 1.2)
sym("rail_base", "steel_dark", 17.0, 32.1, 1.48, 1.62, 1.1)
for _i in range(27):
    sym(f"rail_top_{_i}", "steel", 17.15 + _i * 0.55, 17.47 + _i * 0.55, 1.62, RAIL_TOP, 1.2)
sym("rail_end", "steel_dark", 31.9, 32.3, 0.7, 1.5, 1.0)
# ---- 개머리판(한 덩어리 플라스틱). 앞에서부터:
# 몸통 아래의 얇은 띠 -> 손 전체를 감싸는 비스듬한 방아쇠울과 손잡이 -> 탄창 삽입구 -> 뒤로 깊어지는 발
STOCK_TOP, STOCK_TOP_REAR = 0.66, 0.86
sym("shell_strip", "stock", 17.75, 24.3, -2.28, -1.72, STOCK_W - 0.5)                    # 검은 몸통 아래의 띠 (아랫레일 뒤에서 시작한다)
# 방아쇠울: 띠에서 비스듬히 내려와 손잡이의 아래 앞모서리로 들어가는 굵은 대 하나.
#  - 위끝은 띠와 방아쇠 뭉치 속에 묻힌다 (뭉치의 앞끝을 대 속까지 내밀어서, 둘이 만나는 자리에 턱이 생기지 않는다).
#  - 아래끝은 손잡이 앞면에 놓인 둥근 마디(팔각 기둥) 속에서 끝난다. 대의 잘린 끝과 손잡이의 기울기가 서로 달라서
#    그냥 꽂으면 모서리가 삐져나오는데, 마디가 그 자리를 덮어 둥글게 돌아 들어가는 모서리가 된다.
_guard_top = (20.2, -2.5)                                                    # 대의 가운데 선이 시작하는 곳 (띠 속)
_guard_knee = (24.0 + (8.1 - 3.0) * math.tan(math.radians(17)) - 0.15, -8.1)      # 마디의 가운데 (손잡이 앞면, 밑동 가까이)
_guard_angle = math.degrees(math.atan2(_guard_top[1] - _guard_knee[1], _guard_knee[0] - _guard_top[0]))
_guard_length = math.hypot(_guard_knee[0] - _guard_top[0], _guard_knee[1] - _guard_top[1])
sym("guard", "stock", _guard_top[0] - 0.6, _guard_top[0] + _guard_length, _guard_top[1] - 0.35, _guard_top[1] + 0.35, 0.86,
    rot=("x", _guard_angle, (0, _guard_top[1], _guard_top[0])))
octa("guard_knee", "stock", "x", (0, _guard_knee[1], _guard_knee[0] + 0.15), 1.0, -0.44, 0.44)
# 방아쇠 뭉치와 방아쇠
sym("trigger_housing", "stock", 20.3, 24.4, -3.0, -2.2, STOCK_W - 0.7)
# 방아쇠: 방아쇠울 안쪽의 위 뒤 구석을 꽉 채운 두툼한 덩어리 하나 (가는 날이 아니다).
# 위는 개머리판 밑면에, 뒤는 손잡이 앞면에 통째로 붙어 있다. 크기는 손잡이 폭의 3분의 1쯤 되는 네모에 가깝고,
# 앞면만 조금 기울어 있다: 윗모서리가 앞으로 나오고 아래로 갈수록 뒤로 물러난다.
# (뒤쪽 덩어리는 손잡이 속까지 들어가 있어서 손잡이와 사이가 뜨지 않는다. 앞쪽은 기울인 상자 하나로 앞면을 만든다)
TRIGGER_TOP, TRIGGER_BOTTOM, TRIGGER_FRONT = -2.95, -4.05, 23.05
sym("trigger", "steel_dark", 23.4, 24.5, TRIGGER_BOTTOM, TRIGGER_TOP, 0.6)
sym("trigger_face", "steel_dark", TRIGGER_FRONT, 23.9, TRIGGER_BOTTOM - 0.02, TRIGGER_TOP, 0.6,
    rot=("x", -9, (0, TRIGGER_TOP, TRIGGER_FRONT)))
# 손잡이: 뒤로 기울어 있다 (아래로 갈수록 뒤로 간다)
_grip = ("x", -17, (0, -3.0, 25.4))
# (기울어진 손잡이의 윗끝은 개머리판 속으로 넉넉히 묻고, 만나는 자리는 곧은 목으로 감싼다: 기울어진 모서리가 밖으로 드러나지 않게)
sym("grip", "stock", 24.0, 26.9, -8.7, -2.3, 1.56, rot=_grip)
sym("grip_neck", "stock", 23.98, 27.1, -3.4, -3.0, 1.58)
sym("grip_back", "stock_dark", 26.88, 27.04, -8.2, -3.6, 1.0, rot=_grip)
sym("grip_cap", "stock_dark", 23.85, 27.05, -8.95, -8.66, 1.66, rot=_grip)
# 안전 단추: 손잡이 위의 네모난 검은 단추 (가로질러 꿰어 있다)
plate("safety", "steel_dark", 24.2, 25.0, -2.36, -1.9, _SHELL - 0.06, 0.1)
# 앞몸: 손잡이 위에서 탄창까지. 밑면이 뒤로 갈수록 조금 내려간다
capped("stock_front", "stock", 24.0, 31.0, -3.1, STOCK_TOP, STOCK_W, 0.3)
# (기울인 판은 아랫면의 앞끝을 축으로 돌린다. 그래야 축 아래로 삐져나오는 모서리가 없다)
sym("stock_front_slope", "stock", 27.3, 30.5, -3.1, -2.3, STOCK_W - 0.1, rot=("x", 11, (0, -3.1, 27.3)))
plate("stock_front_edge", "stock_dark", 24.0, 24.12, -1.7, STOCK_TOP - 0.3, _SHELL)
# 가운데: 탄창 삽입구. 입술이 조금 내려와 있다
capped("stock_mid", "stock", 30.0, 37.0, -3.95, STOCK_TOP, STOCK_W, 0.3)
sym("magwell_lip", "stock_dark", 30.1, 35.3, -4.3, -3.9, STOCK_W - 0.2)
sym("magwell_inner", "dark", 30.4, 35.0, -4.32, -4.15, 1.8)
sym("mag_catch", "steel_dark", 35.3, 36.0, -4.62, -4.25, 0.8)                           # 탄창 뒤의 멈치
# 뒤: 윗면이 조금 높아지고, 아래로 깊은 발이 내려간다. 탄창 뒤에서 발까지는 오목하게 파여 올라가 있다
capped("stock_rear", "stock", 36.0, 44.9, -4.5, STOCK_TOP_REAR, STOCK_W, 0.36)
sym("stock_rise", "stock", 34.2, 36.6, 0.3, STOCK_TOP_REAR - 0.02, STOCK_W - 0.62, rot=("x", -5, (0, STOCK_TOP, 34.3)))
capped("stock_foot", "stock", 40.0, 44.9, -8.2, -4.4, STOCK_W, 0.36, bottom=True)
# 오목한 자리를 따라 내려가는 비탈 둘 (위는 완만하고 아래는 가파르다). 두꺼운 판을 기울여 놓고 나머지는 몸 속에 묻는다
sym("stock_arch_upper", "stock", 36.4, 36.4 + 2.6, -4.5, -2.3, STOCK_W - 0.04, rot=("x", 40, (0, -4.5, 36.4)))
sym("stock_arch_lower", "stock", 38.0, 38.0 + 2.95, -5.85, -3.5, STOCK_W - 0.02, rot=("x", 52, (0, -5.85, 38.0)))   # 끝이 발의 밑면에서 멎는다
sym("stock_toe", "stock_dark", 39.7, 40.4, -8.2, -7.9, STOCK_W - 0.5)
# 옆면의 생김새 (사진의 왼쪽 면): 탄피 구멍을 막은 검은 덮개, 분해 단추, 노리쇠 멈치, 멜빵 고리, 핀
left_plate("port_cover", "steel_dark", 31.5, 36.2, -0.55, 0.3, _SHELL, 0.03)
left_plate("takedown", "steel_dark", 30.0, 31.0, -2.3, -1.72, _SHELL, 0.07)
left_plate("bolt_release", "steel_dark", 35.25, 36.1, -3.4, -1.8, _SHELL, 0.12)
box("sling_rear", "steel_dark", 42.0, 44.4, -3.9, -3.0, -_SHELL - 0.2, -_SHELL + 0.01)
box("sling_rear_gap", "stock", 42.25, 44.15, -3.7, -3.2, -_SHELL - 0.21, -_SHELL - 0.19)
for _i, (_l, _h) in enumerate(((43.6, 0.3), (42.0, -7.85), (35.6, -3.75))):
    octa(f"stock_pin_r_{_i}", "steel_dark", "x", (0, _h, _l), 0.22, _SHELL, _SHELL + 0.03)
    octa(f"stock_pin_l_{_i}", "steel_dark", "x", (0, _h, _l), 0.22, -_SHELL - 0.03, -_SHELL)
# 오른쪽 면: 탄피가 나오는 구멍
box("port", "dark", 31.5, 36.2, -0.55, 0.3, _SHELL - 0.01, _SHELL + 0.014)
box("port_lip", "stock_dark", 31.4, 36.3, 0.3, 0.38, _SHELL - 0.01, _SHELL + 0.03)
# 어깨받이: 검은 고무. 위에서 발끝까지 덮는다
sym("butt", "rubber", 44.8, 45.5, -8.25, STOCK_TOP_REAR - 0.12, STOCK_W - 0.04)
for _i in range(14):
    sym(f"butt_rib_{_i}", "dark", 45.48, 45.55, -8.0 + _i * 0.58, -7.82 + _i * 0.58, STOCK_W - 0.5)

# ================================================================ 노리쇠뭉치: 오른쪽의 탄피 구멍으로 보인다
group("aug_bolt")
BOLT_TRAVEL = 2.6
box("carrier", "steel_light", 31.8, 33.4, -0.4, 0.14, _SHELL - 0.3, _SHELL + 0.02)
box("carrier_cut", "steel_dark", 32.2, 32.9, -0.24, -0.06, _SHELL + 0.02, _SHELL + 0.03)

# ================================================================ 장전손잡이: 왼쪽 앞, 긴 홈의 앞끝. 쏠 때는 움직이지 않는다
group("aug_charging_handle")
box("handle_stem", "steel_dark", HANDLE_L - 0.35, HANDLE_L + 0.35, -0.12, 0.14, -_SIDE - 0.3, -_SIDE + 0.05)
box("handle", "steel_dark", HANDLE_L - 0.5, HANDLE_L + 0.5, -0.4, 0.42, -_SIDE - 0.95, -_SIDE - 0.3)
box("handle_face", "steel", HANDLE_L - 0.35, HANDLE_L + 0.35, -0.28, 0.3, -_SIDE - 1.0, -_SIDE - 0.94)

# ================================================================ 탄창: 검은 플라스틱 30발. 옆면이 와플처럼 격자로 도드라져 있고,
# 아래로 갈수록 앞으로 조금 휜다. 바닥은 검다
group("aug_magazine")
MAG_D, MAG_W = 4.4, 1.7
_f, _b = MAG_L - MAG_D / 2, MAG_L + MAG_D / 2


def mag_part(tag, L, top, bottom, rot=None):
    """탄창의 한 마디. 옆면이 와플처럼 네모난 칸으로 도드라져 있다:
    몸통(칸 사이의 골이 된다) 위에 칸마다 도드라진 판을 올리고, 판의 윗변에는 빛 받는 밝은 줄, 아랫변에는 그늘진 줄을 넣는다.
    앞뒤 등은 두껍고 어둡다."""
    half = MAG_W / 2
    sym(f"mag_{tag}", "mag_groove", L - MAG_D / 2, L + MAG_D / 2, bottom, top, MAG_W, rot=rot)
    sym(f"mag_{tag}_front", "mag_spine", L - MAG_D / 2 - 0.06, L - MAG_D / 2 + 0.3, bottom + 0.02, top - 0.02, MAG_W * 0.62, rot=rot)
    sym(f"mag_{tag}_back", "mag_spine", L + MAG_D / 2 - 0.3, L + MAG_D / 2 + 0.06, bottom + 0.02, top - 0.02, MAG_W * 0.62, rot=rot)
    columns = ((-1.72, -0.66), (-0.52, 0.52), (0.66, 1.72))          # 칸의 앞뒤 범위 (가운데 줄이 조금 넓다)
    rows = max(1, round((top - bottom - 0.2) / 0.82))
    pitch = (top - bottom - 0.2) / rows
    for r in range(rows):
        h1 = top - 0.1 - r * pitch - 0.07
        h0 = h1 - pitch + 0.14
        for c, (l0, l1) in enumerate(columns):
            name = f"mag_{tag}_cell_{r}_{c}"
            both(name, "mag", L + l0, L + l1, h0, h1, half - 0.01, half + 0.04, rot=rot)
            both(name + "_hi", "mag_light", L + l0, L + l1, h1 - 0.09, h1, half + 0.03, half + 0.05, rot=rot)
            both(name + "_lo", "mag_shade", L + l0, L + l1, h0, h0 + 0.08, half + 0.03, half + 0.05, rot=rot)


def magazine(tag, segments):
    """탄창 하나. segments = 삽입구 아래로 이어지는 마디들 (길이, 그 마디까지 앞으로 기운 각도)."""
    # 개머리판 속에 들어가는 윗부분: 칸이 없는 매끈한 목, 입술, 맨 위의 탄 (탄창을 뺐을 때 보인다)
    sym(f"{tag}top", "mag", _f + 0.12, _b - 0.12, MAG_H - 0.1, -1.6, MAG_W - 0.1)
    both(f"{tag}top_line", "mag_shade", _f + 0.3, _b - 0.3, MAG_H + 1.0, MAG_H + 1.08, MAG_W / 2 - 0.06, MAG_W / 2 - 0.035)
    both(f"{tag}lip", "mag_spine", _f + 0.6, _b - 0.3, -1.62, -1.42, 0.38, MAG_W / 2 - 0.05)
    sym(f"{tag}round", "brass", _f + 0.9, _b - 0.7, -1.7, -1.48, 0.5)
    sym(f"{tag}round_tip", "copper", _f + 0.4, _f + 0.95, -1.67, -1.51, 0.34)
    box(f"{tag}catch_notch", "dark", _b - 0.02, _b + 0.012, MAG_H + 0.5, MAG_H + 1.0, -0.3, 0.3)       # 뒤의 멈치 홈
    joint = (0, MAG_H + 0.2, MAG_L)
    for k, (length, angle) in enumerate(segments):
        rot = ("x", angle, joint)
        mag_part(f"{tag}{k}", joint[2], joint[1] + (0.3 if k else 0.0), joint[1] - length, rot=rot)
        if k == len(segments) - 1:
            # 바닥판: 검은 플라스틱. 조금 넓고 두껍고, 옆에 미끄럼 방지 골이 있다
            base = joint[1] - length
            sym(f"mag_{tag}floor", "rubber", joint[2] - MAG_D / 2 - 0.16, joint[2] + MAG_D / 2 + 0.16, base - 0.42, base + 0.04,
                MAG_W + 0.22, rot=rot)
            sym(f"mag_{tag}floor_lip", "steel_dark", joint[2] - MAG_D / 2 - 0.08, joint[2] + MAG_D / 2 + 0.08, base + 0.02, base + 0.16,
                MAG_W + 0.1, rot=rot)
            for i in range(5):
                both(f"mag_{tag}floor_groove_{i}", "dark", joint[2] - 1.4 + i * 0.62, joint[2] - 1.26 + i * 0.62, base - 0.34, base - 0.06,
                     MAG_W / 2 + 0.1, MAG_W / 2 + 0.122, rot=rot)
        joint = (0, joint[1] - length * math.cos(math.radians(angle)), joint[2] - length * math.sin(math.radians(angle)))


magazine("", ((3.5, 4), (3.2, 11)))

# ================================================================ 대용량 탄창 (42발): 같은 탄창을 한 마디 더 길게, 더 휘게
# 탄창 파츠(대용량 탄창)를 달면 기본 탄창 대신 이것이 보인다. 파츠 아이템은 다른 총과 같은 것을 쓰지만 규격이 달라 모델은 전용이다
group("aug_ext_magazine")
magazine("ext_", ((3.5, 4), (3.0, 10), (3.4, 17)))

# ================================================================ 기계식 조준기: 레일에 물린 접이식 한 쌍 (세운 모습)
# 앞뒤 모두 보호 날개가 달려 있다. 날개는 옆에서 보면 A자다: 앞다리와 뒷다리가 비스듬히 올라가 꼭대기에서 만난다.
# 가늠쇠는 두 날개 사이에 선 가는 기둥, 가늠자는 두 날개 사이의 고리(구멍)다.
group("aug_iron_sights")
_R = RAIL_TOP


def a_frame(name, L, x0, x1, top, spread, leg=0.3):
    """양쪽의 A자 날개. L = 가운데, x0..x1 = 날개의 좌우 범위(오른쪽 기준), top = 꼭대기 높이, spread = 밑동에서 앞뒤로 벌어진 거리.
    밑변(2 x spread)이 높이와 비슷해야 납작하고 묵직한 세모로 보인다. 높고 좁으면 기둥처럼 보인다."""
    bottom = _R + 0.3
    height = top - bottom
    angle = math.degrees(math.atan2(spread, height))
    length = math.hypot(spread, height)
    for tag, side in (("front", -1), ("rear", 1)):
        # 다리 하나: 밑동(L + side * spread)에서 꼭대기(L)로 기울어 올라간다. 바깥쪽 변이 날개의 윤곽이 된다
        foot = L + side * spread
        inner = (foot - leg, foot) if side > 0 else (foot, foot + leg)
        both(f"{name}_{tag}", "steel", inner[0], inner[1], bottom, bottom + length, x0, x1, rot=("x", -side * angle, (0, bottom, foot)))
    both(f"{name}_top", "steel", L - leg * 0.55, L + leg * 0.55, top - 0.2, top, x0, x1)             # 꼭대기를 덮는 마디
    both(f"{name}_foot", "steel", L - spread, L + spread, bottom, bottom + 0.2, x0, x1)             # 밑변을 잇는 대
    # 안쪽의 세모 구멍: 어두운 얇은 판을 안에 넣어 뚫린 것처럼 보이게 하지 않고, 실제로 비워 둔다 (다리 셋이 테두리가 된다)


def sight_base(name, L, half):
    """레일을 무는 받침: 양쪽 턱, 낮은 몸통, 조임 나사."""
    both(f"{name}_jaw", "steel_dark", L - half + 0.1, L + half - 0.1, _R - 0.28, _R + 0.04, 0.6, 0.68)
    capped(f"{name}_base", "steel", L - half, L + half, _R, _R + 0.34, 1.12, 0.12)
    octa(f"{name}_bolt", "steel_light", "x", (0, _R - 0.1, L), 0.13, 0.68, 0.75)
    octa(f"{name}_hinge", "steel_dark", "x", (0, _R + 0.36, L - half + 0.25), 0.14, -0.58, 0.58)


# ---- 가늠쇠: 레일 앞쪽
FRONT_L = 17.9
sight_base("front", FRONT_L, 0.8)
a_frame("front_wing", FRONT_L, 0.3, 0.5, SIGHT_H + 0.3, spread=0.62)
sym("front_post_seat", "steel_dark", FRONT_L - 0.16, FRONT_L + 0.16, _R + 0.3, _R + 0.62, 0.6)
sym("front_post", "steel_light", FRONT_L - 0.05, FRONT_L + 0.05, _R + 0.6, SIGHT_H, 0.09)
# ---- 가늠자: 손잡이 위쯤. 날개 사이에 고리가 서 있다 (눈 바로 앞이라 테는 가늘게, 날개는 고리에 바싹 붙인다)
SIGHT_L = 24.3
PEEP_R = 0.25
sight_base("rear", SIGHT_L, 0.8)
a_frame("rear_wing", SIGHT_L, PEEP_R + 0.11, PEEP_R + 0.29, SIGHT_H + 0.42, spread=0.72)
# 고리와 날개를 잇는 살: 고리의 벽 속에서 시작해 날개 속에서 끝난다 (양끝이 묻혀야 중간에 잘린 것처럼 보이지 않는다)
both("rear_bridge", "steel", SIGHT_L - 0.06, SIGHT_L + 0.06, SIGHT_H - 0.07, SIGHT_H + 0.07, PEEP_R - 0.05, PEEP_R + 0.15)
octa("rear_windage", "steel_dark", "x", (0, _R + 0.62, SIGHT_L), 0.34, PEEP_R + 0.29, PEEP_R + 0.46)          # 오른쪽의 좌우 조절 손잡이
sym("rear_stem", "steel", SIGHT_L - 0.06, SIGHT_L + 0.06, _R + 0.3, SIGHT_H - PEEP_R + 0.03, 0.2)
g.HC = SIGHT_H
ring("rear_peep", "steel", SIGHT_L - 0.06, SIGHT_L + 0.06, PEEP_R, 0.08)
g.HC = 0.0


# ================================================================ 내보내기
RES = g.RES


def dump(data, *path, indent="\t"):
    with open(os.path.join(RES, *path), "w", encoding="utf-8") as f:
        json.dump(data, f, indent=indent, ensure_ascii=False)


if __name__ == "__main__":
    with open(os.path.join(RES, "models", "item", "hk416.json"), encoding="utf-8") as f:
        display = json.load(f)["display"]          # 배치는 HK416 과 같다 (손의 자리를 맞춰 두었으므로). gui 는 gui_fit.py 가 다시 계산한다
    with open(os.path.join(RES, "gun", "hk416.json"), encoding="utf-8") as f:
        refs = json.load(f)
    # 손잡이가 HK416 의 자리에서 벗어난 양 (모델 단위). 총을 손에 놓는 배치를 이만큼 되돌려서 손의 자리를 맞춘다
    GRIP_SHIFT = (0.0, round(GRIP_H - (-6.3), 3), round(GRIP_L - 29.7, 3))
    for _key in ("firstperson_righthand", "firstperson_lefthand", "thirdperson_righthand", "thirdperson_lefthand"):
        _view = display[_key]
        _view["translation"] = [round(t - d * sc, 4) for t, d, sc in zip(_view["translation"], GRIP_SHIFT, _view["scale"])]

    every = list(g.elements)
    while True:                                    # 텍스처가 모자라면 키운다
        try:
            tex, pos = g.build()
            break
        except AssertionError:
            g.TEX *= 2
    tex.save(os.path.join(RES, "textures", "item", "aug.png"))
    bounds = GROUPS + [(None, len(every))]
    for (name, start), (_, end) in zip(bounds, bounds[1:]):
        g.elements[:] = every[start:end]
        dump(g.model(pos, [0, 0, 0], copy.deepcopy(display), "aug"), "models", "item", name + ".json", indent=None)
        print(name, end - start, "elements")
    g.elements[:] = every
    # 같은 평면에 겹친 면(깜빡임의 원인)을 찾아 살짝 물린다. 한 총을 이루는 모델들을 함께 본다
    import check_coplanar
    check_coplanar.fix([name for name, _ in GROUPS])

    # ---- 아이템 모델: 1인칭은 레이어 순서가 gun/aug.json 의 anim.layers 와 같아야 한다 (GunAnim 이 번호로 찾는다)
    def model(name):
        return {"type": "minecraft:model", "model": "ballistic:item/" + name}

    def sights(name):                              # 조준기 파츠를 달면 기계식 조준기를 숨긴다
        return {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:sight",
                "on_true": {"type": "minecraft:empty"}, "on_false": model(name)}

    def magazine_model(side=""):                   # 탄창 파츠를 달면 전용의 긴 탄창으로 바꿔 그린다
        return {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:magazine",
                "on_true": model(f"aug{side}_ext_magazine"), "on_false": model(f"aug{side}_magazine")}

    first_person = [model("aug"), model("aug_bolt"), model("aug_charging_handle"), magazine_model()] \
        + [model("hk416_casing")] * 4 + [model("hk416_muzzle_flash"), sights("aug_iron_sights")]
    normal = {"type": "minecraft:select", "property": "minecraft:display_context",
              "cases": [{"when": ["firstperson_righthand", "firstperson_lefthand"],
                         "model": {"type": "minecraft:composite", "models": first_person}}],
              "fallback": {"type": "minecraft:composite",
                           "models": [model("aug"), model("aug_bolt"), model("aug_charging_handle"), magazine_model(),
                                      sights("aug_iron_sights")]}}
    showcase = {"type": "minecraft:composite",
                "models": [model("aug_side"), model("aug_side_bolt"), model("aug_side_charging_handle"), magazine_model("_side"),
                           sights("aug_side_iron_sights")]}
    dump({"model": {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:showcase",
                    "on_true": showcase, "on_false": normal}}, "items", "aug.json")

    # ---- 기준점 데이터: HK416 의 것을 바탕으로 (배치와 오른손의 자리가 같다) 다른 것만 바꾼다
    P = g.P
    refs["aim"] = {"sight_point": P(0, SIGHT_H, SIGHT_L), "eye_distance": 0.34, "fov_scale": 0.8}
    refs["muzzle"] = P(0, 0, MUZZLE_L)
    refs["ejection_port"] = {"position": P(_SHELL + 0.1, -0.1, 33.4), "direction": [1.0, 0.35, 0.25]}
    refs.pop("selector", None)                     # 조정간이 없다 (실물은 방아쇠를 당기는 깊이로 단발·연발을 가른다)
    refs["anim"] = {"layers": ["body", "bolt", "charging_handle", "magazine", "casing", "casing", "casing", "casing", "muzzle_flash"],
                    "bolt_travel": BOLT_TRAVEL, "muzzle": P(0, 0, MUZZLE_L),
                    "casing_center": refs["anim"]["casing_center"],        # 탄피 모델(hk416_casing)이 놓인 자리
                    "eject_position": P(_SHELL, -0.1, 33.4)}
    refs.pop("parts", None)
    refs.pop("reload", None)                       # 재장전은 HK416 방식 (탄창 바닥을 치고, 빈 총이면 노리쇠 멈치를 친다)
    # 탄창이 손잡이 뒤에 있다: 재장전 모션(HK416 의 탄창 자리 기준)이 이만큼 옮겨 간다. 노리쇠 멈치도 탄창 바로 뒤라 같이 옮겨 간다.
    # 그대로는 탄창이 화면 밖(눈 옆)에 있으므로, 다루는 동안 총을 앞으로 내민다 (reload_push, 모델 단위)
    refs["reload_offset"] = [0, round(MAG_H - (-4.4), 3), round(MAG_L - 21.9, 3)]
    refs["reload_push"] = RELOAD_PUSH
    refs["reload_turn"] = RELOAD_TURN
    refs["reload_shift"] = RELOAD_SHIFT
    refs["own_magazine"] = True                    # 탄창 파츠를 달아도 파츠의 모델을 붙이지 않는다 (위의 magazine_model 이 그린다)
    # 두 손의 자리: 오른손은 손잡이, 받치는 손은 몸통 아래의 띠 (HK416 은 손잡이 L 29.7 / H -6.3, 받치는 손 L 11.5 / H -5.0)
    for _hand, _shift in (("right", GRIP_SHIFT), ("left", (0.0, HAND_H - (-5.0), HAND_L - 11.5))):
        _data = refs["hands"][_hand]
        _data["hand_center"] = [round(v + d, 3) for v, d in zip(_data["hand_center"], _shift)]
        if "box" in _data:
            for _key in ("from", "to"):
                _data["box"][_key] = [round(v + d, 3) for v, d in zip(_data["box"][_key], _shift)]
    # 손잡이가 HK416 보다 앞에 있는 만큼 총을 뒤로 옮겨 놓는다: 손잡이를 쥔 손이 화면의 같은 자리에 온다
    for _key, _view in refs["display"].items():
        _view["translation"] = [round(t - d * sc, 4) for t, d, sc in zip(_view["translation"], GRIP_SHIFT, _view["scale"])]
    refs["mounts"] = {"sight": P(0, RAIL_TOP, 22.0), "muzzle": P(0, 0, MUZZLE_L + 1.6),
                      "grip": P(0, GRIP_RAIL_BOTTOM, (GRIP_RAIL_L0 + GRIP_RAIL_L1) / 2)}
    refs.pop("mount_rotations", None)
    refs["_comment"] = "좌표는 모델 단위(1/16 블록). blockbench/gen_aug.py 가 만든다. 배치와 오른손의 자리는 HK416 과 같다."
    dump(refs, "gun", "aug.json")
    print("texture", g.TEX, "sight", refs["aim"]["sight_point"], "mounts", refs["mounts"])
