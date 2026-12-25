"""더블배럴 샷건 모델 생성기. 총열 둘이 나란히 붙은 꺾는 산탄총: 총을 꺾어 열고 셸 두 발을 직접 약실에 넣는다. 2발.

실행:  python gen_double_barrel.py   (그다음 python gui_fit.py 로 인벤토리 아이콘 배치를 다시 계산한다)
결과:  models/item/double_barrel.json           몸통 (총몸, 방아쇠, 개머리판)
       models/item/double_barrel_barrels.json   총열 뭉치 (총열 둘, 윗대, 가늠쇠 구슬, 앞덮개). 재장전할 때 경첩을 축으로 총구가 아래로 꺾인다
       models/item/double_barrel_shell_r.json, _shell_l.json   약실에 든 셸 (오른쪽, 왼쪽). 꺾어 열면 밑동이 보인다
       textures/item/double_barrel.png, items/double_barrel.json, gun/double_barrel.json

좌표계, 도구, 재질은 gen_shotgun.py 의 것을 그대로 쓴다 (불러와서 부품만 비우고 새로 쌓는다). 개머리판과 오른손의 자리도 같다.
다른 총과 다른 점:
 - 탄창도 노리쇠도 없다. 쏠 때 탄피가 나오지 않고, 재장전할 때 꺾어 열면 쏜 셸만 튀어나온다 (ReloadAnim 의 꺾는 재장전; 기준점 데이터의 break)
 - 받치는 손은 총열 뭉치의 앞덮개를 쥐므로 총열이 꺾일 때 같이 내려간다
 - 파츠를 달 수 없다
"""
import copy
import json
import math
import os

import gen_shotgun as s

g = s.g
g.elements.clear()                 # 펌프 샷건의 부품을 비우고 새로 쌓는다
box, sym, octa, ring = g.box, g.sym, g.octa, g.ring
rod, bar, capped, profile, both = s.rod, s.bar, s.capped, s.profile, s.both
g.HC = 0.0
g.MATS.update({
    "steel_case":      ((92, 89, 86, 255), 11),  # 총몸: 열처리한 밝은 잿빛 쇠 (이름이 steel 로 시작해야 쇠의 결이 그려진다)
    "steel_case_dark": ((60, 59, 60, 255), 7),
    "steel_blue":      ((38, 40, 48, 255), 10),  # 총열: 푸른 기가 도는 검은 쇠
})
GROUPS = []


def group(name):
    GROUPS.append((name, len(g.elements)))


BR = 0.5                           # 총열의 반지름
BX = 0.54                          # 총열 축이 가운데에서 벗어난 거리 (둘이 살짝 맞물린다)
BREECH = 22.0                      # 총열의 뒤끝 (약실의 입)
ACTION_R = 27.6                    # 총몸의 뒤끝 (개머리판이 시작하는 곳. 펌프 샷건과 같다)
HINGE = (20.4, -1.0)               # 총열이 꺾이는 경첩 (길이, 높이)
OPEN = 38.0                        # 꺾이는 각도
FEND_F, FEND_R = 12.6, 20.1        # 앞덮개 (받치는 손이 쥔다)
SIGHT_H = 0.66                     # 조준선의 높이: 가늠쇠 구슬의 가운데
LOW = -1.9
WOOD, GRAIN = s.WOOD, s.GRAIN

# ================================================================ 몸통: 총몸, 방아쇠, 개머리판
group("double_barrel")
CASE, CASE_DARK = "steel_case", "steel_case_dark"
AW = 2.0                           # 총몸의 폭 (총열 둘의 폭과 같다)
# 총몸: 총열 뒤를 막는 덩어리. 아랫모서리는 둥글게 깎였고, 총열마다 그 뒤에 둥근 어깨가 있다
capped("action", CASE, BREECH + 0.03, ACTION_R, LOW, -0.1, AW, 0.36, bottom=True)
for _side, _tag in ((-1, "l"), (1, "r")):
    rod(f"fence_{_tag}", CASE, BREECH + 0.03, 23.9, _side * BX, -0.02, BR + 0.04, n=12)
    # 어깨의 뒤는 비스듬히 내려가 윗면으로 이어진다
    rod(f"fence_tail_{_tag}", CASE, 23.85, 24.5, _side * BX, -0.14, BR - 0.1, n=12)
# 윗면: 뒤로 갈수록 좁아지는 꼬리 (그 위에 여는 레버와 안전 단추)
capped("top_strap", CASE, 23.6, 25.6, -0.12, 0.4, 1.5, 0.28)
capped("top_tang", CASE, 25.55, ACTION_R + 1.5, -0.12, 0.34, 0.9, 0.2)
# 총열 밑으로 뻗은 받침: 여기에 경첩이 있다. 앞끝은 둥글다
capped("action_bar", CASE, HINGE[0] + 0.1, BREECH + 0.05, LOW, -1.52, AW - 0.1, 0.3, bottom=True)
octa("action_knuckle", CASE + "|flat", "x", (0, HINGE[1] - 0.25, HINGE[0] + 0.1), 1.25, -0.9, 0.9)
octa("hinge_pin", "steel_dark|flat", "x", (0, HINGE[1], HINGE[0]), 0.42, -1.0, 1.0)
# 여는 레버: 윗면 가운데의 축에서 뒤로 뻗어, 끝의 손잡이를 엄지로 오른쪽으로 민다
octa("lever_pivot", "steel_dark|flat", "H", (0, 0, 24.5), 0.62, 0.38, 0.6)
sym("lever", "steel_dark", 24.5, 26.5, 0.4, 0.54, 0.3)
sym("lever_thumb", "steel_dark", 26.2, 26.9, 0.4, 0.64, 0.56)
sym("safety", "steel_dark", 27.5, 28.2, 0.33, 0.47, 0.4)
# 옆판: 총몸 옆면에 덧댄 얇은 판. 테두리에 가는 홈, 나사 둘
for _side, _tag in ((1, "r"), (-1, "l")):
    _x0, _x1 = (AW / 2 - 0.01, AW / 2 + 0.05) if _side > 0 else (-AW / 2 - 0.05, -AW / 2 + 0.01)
    box(f"side_plate_{_tag}", CASE, 22.5, 27.3, -1.35, -0.3, _x0, _x1)
    _e0, _e1 = (AW / 2 + 0.045, AW / 2 + 0.062) if _side > 0 else (-AW / 2 - 0.062, -AW / 2 - 0.045)
    box(f"side_line_top_{_tag}", CASE_DARK, 22.7, 27.1, -0.5, -0.44, _e0, _e1)
    box(f"side_line_low_{_tag}", CASE_DARK, 22.7, 27.1, -1.22, -1.16, _e0, _e1)
    for _i, (_l, _h) in enumerate(((23.1, -0.83), (26.7, -0.83))):
        octa(f"side_screw_{_tag}_{_i}", "steel_dark|flat", "x", (0, _h, _l), 0.26, min(_e0, _e1) - 0.03, max(_e0, _e1) + 0.012)
# ---- 방아쇠울과 방아쇠 (하나)
sym("trigger_plate", CASE_DARK, 24.2, 28.5, LOW - 0.16, LOW + 0.02, 0.9)
GUARD = [(24.3, -2.0), (24.2, -3.0), (24.55, -3.6), (25.2, -3.82), (27.5, -3.82), (28.15, -3.5), (28.4, -2.0)]
for _i, (_a, _b) in enumerate(zip(GUARD, GUARD[1:])):
    bar(f"guard_{_i}", "steel_dark|flat", _a, _b, 0.2, -0.28, 0.28)
for _i, (_l, _h) in enumerate(GUARD[1:-1]):
    octa(f"guard_knee_{_i}", "steel_dark|flat", "x", (0, _h, _l), 0.22, -0.28, 0.28)
s.curved_trigger(26.5, -2.05)
# ---- 개머리판의 머리: 총몸의 폭에서 손목의 폭으로 두 단에 걸쳐 좁아진다 (그냥 붙이면 넓은 총몸 뒤에 좁은 나무가 턱지게 붙는다)
capped("stock_head", "wood", ACTION_R - 0.02, 28.35, -2.05, 0.08, AW - 0.08, 0.34, bottom=True)
capped("stock_neck", "wood", 28.3, 29.2, -2.2, -0.2, 1.68, 0.3, bottom=True)
# ---- 개머리판: 펌프 샷건과 같은 한 덩어리의 나무
STOCK = [
    (ACTION_R - 0.05, 0.14), (ACTION_R + 0.25, 0.44), (28.5, 0.15), (29.6, -0.55), (30.7, -0.8),
    (32.2, -0.62), (33.2, -0.4), (43.0, -1.3),
    (43.0, -5.85), (42.65, -6.13),
    (36.8, -4.95), (33.9, -4.6), (33.2, -4.25),
    (32.4, -3.5), (30.9, -2.95), (28.6, -2.45), (ACTION_R - 0.05, -2.1),
]
profile("stock", "wood", STOCK, -0.68, 0.68, t=0.5)
for _i, (_a, _b) in enumerate((((34.2, -0.95), (42.6, -1.75)), ((33.4, -1.5), (39.5, -2.2)), ((35.5, -2.3), (42.7, -3.2)),
                               ((33.6, -2.7), (41.0, -3.75)), ((36.0, -3.6), (42.7, -4.7)), ((34.2, -3.9), (38.6, -4.55)),
                               ((29.2, -1.3), (32.6, -1.9)), ((29.8, -2.1), (32.4, -2.7)))):
    for _side, _x0, _x1 in (("r", 0.675, 0.695), ("l", -0.695, -0.675)):
        bar(f"stock_grain_{_i}_{_side}", GRAIN, _a, _b, 0.06, _x0, _x1)
sym("butt_plate", "steel_dark", 42.95, 43.3, -6.22, -1.26, 1.42)
for _i in range(8):
    sym(f"butt_rib_{_i}", "dark", 43.29, 43.35, -5.9 + _i * 0.58, -5.72 + _i * 0.58, 1.2)
# 반권총손잡이 끝의 쇠 마개
bar("grip_cap", "steel_dark|flat", (33.25, -4.3), (33.95, -4.66), 0.14, -0.6, 0.6)

# ================================================================ 총열 뭉치: 경첩을 축으로 총구가 아래로 꺾인다
group("double_barrel_barrels")
for _side, _tag in ((-1, "l"), (1, "r")):
    rod(f"barrel_{_tag}", "steel_blue", 0.0, BREECH, _side * BX, 0.0, BR, n=12)
    rod(f"muzzle_ring_{_tag}", "steel_dark", -0.04, 0.35, _side * BX, 0.0, BR + 0.03, n=12)
    rod(f"bore_{_tag}", "dark", -0.012, 0.05, _side * BX, 0.0, BR - 0.13, n=8)
    rod(f"chamber_{_tag}", "dark", BREECH - 0.05, BREECH + 0.012, _side * BX, 0.0, 0.4, n=8)      # 약실의 입 (셸이 들면 밑동에 가려진다)
# 총열 사이의 대: 위와 아래. 윗대 앞끝에 가늠쇠 구슬
sym("rib", "steel_dark", 0.15, BREECH - 0.06, 0.34, 0.5, 0.36)
sym("rib_under", "steel_dark", 0.15, FEND_F + 0.2, -0.5, -0.34, 0.36)
rod("bead", "brass", 0.3, 0.72, 0.0, SIGHT_H, 0.14, n=8)
sym("breech_web", "steel_blue", BREECH - 0.6, BREECH - 0.005, -0.45, 0.45, 0.7)
# 셸을 밀어내는 갈퀴: 약실 사이의 얇은 쇠
sym("extractor", "steel_light", BREECH - 0.02, BREECH + 0.03, -0.3, 0.3, 0.2)
# 앞덮개: 총열 밑을 받치는 나무. 그 뒤로 경첩에 걸리는 쇠 턱
capped("forend", "wood", FEND_F, FEND_R, -1.6, -0.28, 2.06, 0.55, bottom=True)
for _i in range(7):
    both(f"forend_groove_{_i}", "wood_dark", FEND_F + 0.9 + _i * 0.8, FEND_F + 1.05 + _i * 0.8, -1.05, -0.4, 1.025, 1.045)
capped("forend_tip", "steel_dark", FEND_F - 0.2, FEND_F + 0.06, -1.42, -0.32, 1.7, 0.4, bottom=True)
sym("forend_latch", "steel_light", FEND_F + 2.4, FEND_F + 3.4, -1.66, -1.58, 0.34)
sym("barrel_lug", "steel_blue", FEND_R - 0.4, BREECH - 0.05, -1.5, -0.4, 1.3)

# ================================================================ 약실에 든 셸: 오른쪽(먼저 쏜다)과 왼쪽
def shell(tag, cx):
    L0 = BREECH - 1.55                                  # 밑동의 테가 약실의 입에 걸린다
    rod(f"{tag}hull", "hull", L0 + 0.1, L0 + 1.12, cx, 0.0, 0.36, n=8)
    rod(f"{tag}crimp", "hull_dark", L0, L0 + 0.12, cx, 0.0, 0.3, n=8)
    rod(f"{tag}base", "brass", L0 + 1.1, L0 + 1.55, cx, 0.0, 0.375, n=8)
    rod(f"{tag}rim", "brass", L0 + 1.52, L0 + 1.62, cx, 0.0, 0.43, n=8)
    rod(f"{tag}primer", "steel_light", L0 + 1.6, L0 + 1.635, cx, 0.0, 0.13, n=8)


group("double_barrel_shell_r")
shell("shell_r_", BX)
group("double_barrel_shell_l")
shell("shell_l_", -BX)
SIGHT_L = ACTION_R - 0.6

# ================================================================ 내보내기
RES = g.RES


def dump(data, *path, indent="\t"):
    with open(os.path.join(RES, *path), "w", encoding="utf-8") as f:
        json.dump(data, f, indent=indent, ensure_ascii=False)


if __name__ == "__main__":
    with open(os.path.join(RES, "models", "item", "hk416.json"), encoding="utf-8") as f:
        display = json.load(f)["display"]
    with open(os.path.join(RES, "gun", "hk416.json"), encoding="utf-8") as f:
        refs = json.load(f)

    every = list(g.elements)
    while True:
        try:
            tex, pos = g.build()
            break
        except AssertionError:
            g.TEX *= 2
    tex.save(os.path.join(RES, "textures", "item", "double_barrel.png"))
    bounds = GROUPS + [(None, len(every))]
    for (name, start), (_, end) in zip(bounds, bounds[1:]):
        g.elements[:] = every[start:end]
        dump(g.model(pos, [0, 0, 0], copy.deepcopy(display), "double_barrel"), "models", "item", name + ".json", indent=None)
        print(name, end - start, "elements")
    g.elements[:] = every
    import check_coplanar
    check_coplanar.fix([name for name, _ in GROUPS])

    def model(name):
        return {"type": "minecraft:model", "model": "ballistic:item/" + name}

    first_person = [model("double_barrel"), model("double_barrel_barrels"), model("double_barrel_shell_r"), model("double_barrel_shell_l"),
                    model("hk416_muzzle_flash")]
    normal = {"type": "minecraft:select", "property": "minecraft:display_context",
              "cases": [{"when": ["firstperson_righthand", "firstperson_lefthand"],
                         "model": {"type": "minecraft:composite", "models": first_person}}],
              "fallback": {"type": "minecraft:composite", "models": [model("double_barrel"), model("double_barrel_barrels")]}}
    showcase = {"type": "minecraft:composite", "models": [model("double_barrel_side"), model("double_barrel_side_barrels")]}
    dump({"model": {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:showcase",
                    "on_true": showcase, "on_false": normal}}, "items", "double_barrel.json")

    P = g.P
    refs["aim"] = {"sight_point": P(0, SIGHT_H, SIGHT_L), "eye_distance": 0.36, "fov_scale": 0.8}
    refs["muzzle"] = P(0, 0, 0)
    refs.pop("ejection_port", None)
    refs.pop("selector", None)
    # 레이어: 몸통, 총열 뭉치, 약실의 셸 둘 (오른쪽이 먼저). 탄피 레이어는 없다 (쏠 때 탄피가 나오지 않는다)
    refs["anim"] = {"layers": ["body", "barrels", "chamber", "chamber", "muzzle_flash"],
                    "bolt_travel": 0.0, "muzzle": P(0, 0, 0),
                    "casing_center": refs["anim"]["casing_center"], "eject_position": P(0, 0, BREECH)}
    # 꺾는 재장전: hinge = 총열이 꺾이는 축, open = 꺾이는 각도, breech = 약실의 입 (셸이 튀어나오고 들어가는 자리),
    # hand = 셸을 약실에 밀어 넣는 순간의 왼손 자리 (총의 좌표 그대로: 총열을 따라 꺾이지 않는다. 열린 약실의 왼쪽 아래다), turn = 그때 손의 방향
    refs["break"] = {"hinge": P(0, HINGE[1], HINGE[0]), "open": OPEN, "breech": P(0, 0, BREECH),
                     # (손은 총몸의 왼쪽 옆을 타고 밑에서 올라온다. 뒤나 옆에서 들어오게 하면 팔이 눈앞을 지나 화면을 덮는다)
                     "hand": P(-3.4, -4.6, BREECH + 1.0), "turn": [64, -30, 0]}
    refs["muzzle_flip"] = 1.5
    refs["kick"] = 3.0
    refs["flip_slow"] = 140.0
    refs["flip_pivot"] = [0.0, -0.1, 0.28]
    refs.pop("parts", None)
    refs.pop("reload", None)
    refs["mounts"] = {}
    refs.pop("mount_rotations", None)
    _right = refs["hands"]["right"]
    _rc = P(0.3, -6.3, 30.7)
    _right["hand_center"] = [round(v, 3) for v in _rc]
    _right["rotation"] = [40, 10, 0]
    _left = refs["hands"]["left"]
    _lc = P(-1.5, -1.6 - 3.5, (FEND_F + FEND_R) / 2)
    _left["hand_center"] = [round(v, 3) for v in _lc]
    for _hand, _c in ((_right, _rc), (_left, _lc)):
        if "box" in _hand:
            _hand["box"] = {"from": [round(_c[0] - 4, 3), round(_c[1] - 4, 3), round(_c[2] - 4, 3)],
                            "to": [round(_c[0] + 4, 3), round(_c[1] + 4, 3), round(_c[2] + 20, 3)]}
    refs["_comment"] = "좌표는 모델 단위(1/16 블록). blockbench/gen_double_barrel.py 가 만든다."
    dump(refs, "gun", "double_barrel.json")
    print("texture", g.TEX, "sight", refs["aim"]["sight_point"], "break", refs["break"])
