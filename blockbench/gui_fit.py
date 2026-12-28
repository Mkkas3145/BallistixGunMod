"""인벤토리 칸(GUI)에 아이템 모델이 꽉 차게 보이도록 display.gui 의 배율과 위치를 계산한다.

모델의 모든 상자 꼭짓점을 GUI 에서 보는 방향으로 돌린 뒤 화면에 비친 범위(가로·세로)를 재서,
긴 쪽이 칸(16픽셀 = 모델 단위 16)에 FILL 만큼 차도록 배율을 정하고 가운데로 옮긴다.
게임의 변환 순서(ItemTransform.apply)와 같다: 모델 중심 (8, 8, 8) 기준으로 배율 -> 회전(x·y·z 순으로 곱한다) -> 이동.

실행:  python gui_fit.py        총 모델들(hk416, akm)의 display.gui 를 다시 계산해 써 넣는다
파츠 모델은 gen_red_dot.export 가 이 모듈을 불러 쓴다.
"""
import json
import math
import os
import re

FILL = 0.97     # 칸에서 차지하는 비율 (가장자리에 딱 붙지 않게 조금 남긴다)


def _rot(axis, deg):
    c, s = math.cos(math.radians(deg)), math.sin(math.radians(deg))
    return {"x": [[1, 0, 0], [0, c, -s], [0, s, c]],
            "y": [[c, 0, s], [0, 1, 0], [-s, 0, c]],
            "z": [[c, -s, 0], [s, c, 0], [0, 0, 1]]}[axis]


def _mul(a, b):
    return [[sum(a[i][k] * b[k][j] for k in range(3)) for j in range(3)] for i in range(3)]


def _apply(m, v):
    return [sum(m[i][k] * v[k] for k in range(3)) for i in range(3)]


def corners(elements):
    """모델 요소들의 모든 꼭짓점 (요소 자체의 회전까지 적용한 모델 좌표)."""
    out = []
    for e in elements:
        f, t = e["from"], e["to"]
        r = e.get("rotation")
        m = _rot(r["axis"], r["angle"]) if r else None
        for x in (f[0], t[0]):
            for y in (f[1], t[1]):
                for z in (f[2], t[2]):
                    v = [x, y, z]
                    if m:
                        o = r["origin"]
                        v = [a + b for a, b in zip(_apply(m, [v[i] - o[i] for i in range(3)]), o)]
                    out.append(v)
    return out


def matrix(rotation):
    """display 의 rotation [x, y, z] (도) 가 만드는 회전."""
    return _mul(_mul(_rot("x", rotation[0]), _rot("y", rotation[1])), _rot("z", rotation[2]))


def euler(m):
    """회전 행렬 -> display 의 rotation [x, y, z] (도)."""
    y = math.asin(max(-1.0, min(1.0, m[0][2])))
    x = math.atan2(-m[1][2], m[2][2])
    z = math.atan2(-m[0][1], m[0][0])
    return [round(math.degrees(a), 3) for a in (x, y, z)]


MAX_SCALE = 4.0


def fit(points, rotation, tilt=0.0, size=16 * FILL, wide_only=False):
    """points 를 rotation 방향에서 보고, 화면 안에서 tilt 도 기울였을 때 칸에 꽉 차는 display.gui.
    size 는 긴 쪽이 차지할 길이 (픽셀). wide_only 면 가로만 size 에 맞춘다."""
    m = _mul(_rot("z", tilt), matrix(rotation))
    seen = [_apply(m, [p[i] - 8 for i in range(3)]) for p in points]
    lo = [min(p[i] for p in seen) for i in range(2)]
    hi = [max(p[i] for p in seen) for i in range(2)]
    scale = size / (hi[0] - lo[0] if wide_only else max(hi[0] - lo[0], hi[1] - lo[1]))
    # 게임은 display 의 배율을 4 까지만 받는다 (그보다 크면 4 로 깎는다). 깎이기 전의 배율로 옮길 양을 계산하면
    # 작은 총(권총)이 화면 구석으로 밀려난다. 여기서 먼저 깎고 그 배율로 가운데를 맞춘다
    scale = min(scale, MAX_SCALE)
    move = [-(lo[i] + hi[i]) / 2 * scale for i in range(2)]
    return {"rotation": euler(m) if tilt else list(rotation),
            "translation": [round(move[0], 3), round(move[1], 3), 0],
            "scale": [round(scale, 4)] * 3}


def best_tilt(points, rotation, toward):
    """화면 안에서 기울여 가장 크게 보이는 각도 (toward 방향으로 0~45도). 긴 물건은 대각선으로 놓아야 칸을 가장 많이 채운다."""
    return max((toward * a for a in range(0, 46)), key=lambda a: fit(points, rotation, a)["scale"][0])


MODELS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources", "assets", "ballistic",
                      "models", "item")


def fit_gun(gun, shown, hidden=(), side_only=()):
    """총 하나의 display.gui 를 다시 계산해 써 넣는다.
    shown 은 인벤토리에서 그 총을 이루는 모델들 (items/<총>.json 의 fallback), hidden 은 인벤토리에서는 안 보이지만
    같은 배치를 써야 하는 모델들 (탄피, 총구 화염)."""
    points = []
    for name in shown:
        with open(os.path.join(MODELS, name + ".json"), encoding="utf-8") as f:
            points += corners(json.load(f)["elements"])
    view = [20, 110, 0]                      # 비스듬히 본 옆모습 (총구가 왼쪽)
    tilt = best_tilt(points, view, -1)       # 총구가 왼쪽 위로 가게 기울인다
    gui = fit(points, view, tilt)
    print(gun, "tilt", tilt, gui, "(기울이지 않으면", fit(points, view)["scale"][0], ")")
    # 파츠 화면에 크게 보여 주는 옆모습 (총구가 왼쪽). 모델은 그대로 물려받고 GUI 배치만 다르다: 가로 SHOWCASE 픽셀
    SHOWCASE = 132
    side = fit(points, [0, 90, 0], size=SHOWCASE, wide_only=True)
    print(gun, "side", side)
    for name in list(shown) + list(side_only):      # side_only: 크기를 잴 때는 빼지만 옆모습 모델은 필요한 것
        with open(os.path.join(MODELS, name.replace(gun, gun + "_side", 1) + ".json"), "w", encoding="utf-8") as f:
            json.dump({"parent": "ballistic:item/" + name, "display": {"gui": side}}, f, indent="\t")
    for name in list(shown) + list(hidden):  # 모든 레이어가 같은 변환을 써야 서로 맞물린다
        path = os.path.join(MODELS, name + ".json")
        with open(path, encoding="utf-8") as f:
            text = f.read()
        new, n = re.subn(r'"gui"\s*:\s*\{[^{}]*\}', '"gui": ' + json.dumps(gui), text)
        assert n == 1, name
        with open(path, "w", encoding="utf-8") as f:
            f.write(new)


MELEE = ("wooden_bat", "iron_bat", "crowbar", "machete", "combat_knife", "katana", "sledgehammer", "fire_axe",
         "field_shovel", "steel_pipe")


def fit_melee(name):
    """근접무기 하나의 display.gui 를 다시 계산해 써 넣는다. 보는 방향(대각선으로 눕힌 각도)은 모델에 적힌 그대로 두고,
    그 방향에서 칸에 꽉 차도록 배율과 위치만 맞춘다."""
    path = os.path.join(MODELS, name + ".json")
    with open(path, encoding="utf-8") as f:
        text = f.read()
    model = json.loads(text)
    before = model["display"]["gui"]
    gui = fit(corners(model["elements"]), before["rotation"])
    print(name, before["scale"][0], "->", gui["scale"][0], gui["translation"])
    new, n = re.subn(r'"gui"\s*:\s*\{[^{}]*\}', '"gui":' + json.dumps(gui, separators=(",", ":")), text)
    assert n == 1, name
    with open(path, "w", encoding="utf-8") as f:
        f.write(new)


if __name__ == "__main__":
    for _name in MELEE:
        if os.path.exists(os.path.join(MODELS, _name + ".json")):
            fit_melee(_name)
    fit_gun("hk416", ["hk416", "hk416_bolt", "hk416_dust_cover", "hk416_charging_handle", "hk416_magazine", "hk416_trigger",
                      "hk416_selector", "hk416_iron_sights", "hk416_stock"], ["hk416_casing", "hk416_muzzle_flash"])
    if os.path.exists(os.path.join(MODELS, "akm.json")):
        # 레일은 조준기를 달았을 때만 보이므로 크기를 잴 때는 빼고, 배치만 같이 맞춘다
        fit_gun("akm", ["akm", "akm_bolt", "akm_magazine", "akm_selector", "akm_iron_sights"], ["akm_rail"], side_only=["akm_rail"])
    if os.path.exists(os.path.join(MODELS, "scar.json")):
        # 완충관 어댑터는 개머리판 파츠를 달았을 때만 보이므로 크기를 잴 때는 빼고, 배치만 같이 맞춘다
        fit_gun("scar", ["scar", "scar_bolt", "scar_magazine", "scar_selector", "scar_iron_sights", "scar_stock"],
                ["scar_stock_adapter"], side_only=["scar_stock_adapter"])
    if os.path.exists(os.path.join(MODELS, "aug.json")):
        # 대용량 탄창은 탄창 파츠를 달았을 때만 보이므로 크기를 잴 때는 빼고, 배치만 같이 맞춘다
        fit_gun("aug", ["aug", "aug_bolt", "aug_charging_handle", "aug_magazine", "aug_iron_sights"], ["aug_ext_magazine"],
                side_only=["aug_ext_magazine"])
    if os.path.exists(os.path.join(MODELS, "g36c.json")):
        fit_gun("g36c", ["g36c", "g36c_bolt", "g36c_charging_handle", "g36c_magazine", "g36c_selector", "g36c_iron_sights", "g36c_stock"],
                ["g36c_ext_magazine", "g36c_stock_adapter"], side_only=["g36c_ext_magazine", "g36c_stock_adapter"])
    if os.path.exists(os.path.join(MODELS, "mp5.json")):
        # 레일·완충관·대용량 탄창은 파츠를 달았을 때만 보이므로 크기를 잴 때는 빼고, 배치만 같이 맞춘다
        _hidden = ["mp5_ext_magazine", "mp5_stock_adapter", "mp5_rail"]
        fit_gun("mp5", ["mp5", "mp5_bolt", "mp5_charging_handle", "mp5_magazine", "mp5_selector", "mp5_iron_sights", "mp5_stock"],
                _hidden, side_only=_hidden)
    if os.path.exists(os.path.join(MODELS, "vector.json")):
        _hidden = ["vector_ext_magazine", "vector_stock_adapter"]
        fit_gun("vector", ["vector", "vector_bolt", "vector_charging_handle", "vector_magazine", "vector_selector", "vector_iron_sights",
                           "vector_stock"], _hidden, side_only=_hidden)
    if os.path.exists(os.path.join(MODELS, "ump45.json")):
        _hidden = ["ump45_ext_magazine", "ump45_stock_adapter"]
        fit_gun("ump45", ["ump45", "ump45_bolt", "ump45_charging_handle", "ump45_magazine", "ump45_selector", "ump45_iron_sights",
                          "ump45_stock"], _hidden, side_only=_hidden)
    if os.path.exists(os.path.join(MODELS, "sks.json")):
        _hidden = ["sks_rail", "sks_stock_adapter", "sks_grip_rail", "sks_ext_magazine"]
        fit_gun("sks", ["sks", "sks_bolt", "sks_magazine", "sks_iron_sights", "sks_stock"], _hidden, side_only=_hidden)
    if os.path.exists(os.path.join(MODELS, "svd.json")):
        _hidden = ["svd_rail", "svd_ext_magazine"]
        fit_gun("svd", ["svd", "svd_bolt", "svd_magazine", "svd_iron_sights"], _hidden, side_only=_hidden)
    if os.path.exists(os.path.join(MODELS, "barrett.json")):
        fit_gun("barrett", ["barrett", "barrett_bolt", "barrett_magazine", "barrett_iron_sights", "barrett_brake"])
    if os.path.exists(os.path.join(MODELS, "awm.json")):
        fit_gun("awm", ["awm", "awm_bolt", "awm_magazine", "awm_iron_sights", "awm_brake"], ["awm_ext_magazine"],
                side_only=["awm_ext_magazine"])
    if os.path.exists(os.path.join(MODELS, "flamethrower.json")):
        fit_gun("flamethrower", ["flamethrower", "flamethrower_magazine"])
    if os.path.exists(os.path.join(MODELS, "kar98k.json")):
        fit_gun("kar98k", ["kar98k", "kar98k_bolt", "kar98k_iron_sights"], ["kar98k_rail"], side_only=["kar98k_rail"])
    if os.path.exists(os.path.join(MODELS, "double_barrel.json")):
        fit_gun("double_barrel", ["double_barrel", "double_barrel_barrels"], ["double_barrel_shell_r", "double_barrel_shell_l"])
    if os.path.exists(os.path.join(MODELS, "shotgun.json")):
        fit_gun("shotgun", ["shotgun", "shotgun_pump", "shotgun_iron_sights"], ["shotgun_shell", "shotgun_casing"])
    if os.path.exists(os.path.join(MODELS, "revolver.json")):
        fit_gun("revolver", ["revolver", "revolver_cylinder", "revolver_rounds", "revolver_iron_sights"], ["revolver_round", "revolver_spent", "revolver_loader"])
    if os.path.exists(os.path.join(MODELS, "deagle.json")):
        fit_gun("deagle", ["deagle", "deagle_slide", "deagle_magazine", "deagle_iron_sights", "deagle_front_sight"], ["deagle_ext_magazine"],
                side_only=["deagle_ext_magazine"])
    if os.path.exists(os.path.join(MODELS, "m1911.json")):
        fit_gun("m1911", ["m1911", "m1911_slide", "m1911_magazine", "m1911_iron_sights"], ["m1911_ext_magazine"],
                side_only=["m1911_ext_magazine"])
    if os.path.exists(os.path.join(MODELS, "glock17.json")):
        fit_gun("glock17", ["glock17", "glock17_slide", "glock17_magazine", "glock17_iron_sights"], ["glock17_ext_magazine"],
                side_only=["glock17_ext_magazine"])
    if os.path.exists(os.path.join(MODELS, "beretta.json")):
        fit_gun("beretta", ["beretta", "beretta_slide", "beretta_magazine", "beretta_iron_sights"], ["beretta_ext_magazine"],
                side_only=["beretta_ext_magazine"])
