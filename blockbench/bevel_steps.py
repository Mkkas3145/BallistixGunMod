"""계단처럼 쌓은 모서리를 비스듬히 깎은 면으로 바꾼다.

모서리를 표현하려고 몸통 위(아래)에 좁은 상자를 한 단 더 쌓으면 단면이 계단처럼 보인다.
이 모듈은 그 턱마다 기울인 상자를 하나씩 채워 넣어서, 몸통의 옆면에서 좁은 상자의 윗면(아랫면)까지를 곧은 비탈로 잇는다.
몸통과 좁은 상자는 그대로 두고 턱만 메우므로 치수는 바뀌지 않는다.

 - 파츠: 생성 스크립트(gen_red_dot.export)가 모델을 쓴 직후에 apply(이름) 을 부른다. 어느 턱을 메울지는 아래 STEPS 에 있다.
 - HK416: 모델 파일이 손으로 다듬은 것이라 생성기를 거치지 않는다.  python bevel_steps.py  로 직접 적용한다
   (이미 적용된 턱은 건너뛰므로 여러 번 실행해도 된다).

회전의 방향: 모델의 z 축 회전은 x-y 평면에서 반시계 방향이다 (x' = x cos a - y sin a). gen_red_dot.hoop 이 이 규칙으로
창틀을 만들고 있고, 게임 화면에서 맞게 나오는 것을 확인했다.
"""
import copy
import json
import math
import os

MODELS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources", "assets", "ballistic",
                      "models", "item")

# 모델 -> 메울 턱들 (몸통 요소, 그 위나 아래에 얹힌 좁은 요소). 위인지 아래인지는 놓인 자리로 안다
STEPS = {
    "red_dot": [("body_lower", "base"), ("body_lower", "body_upper"), ("body_upper", "body_deck")],
    "holo_sight": [("housing", "base"), ("housing", "housing_top")],
    "scope_2x": [("base", "riser_foot"), ("riser_foot", "riser")],
    "scope_3x": [("base", "base_bridge")],
    "scope_4x": [("base", "pedestal_foot"), ("house_top", "top_rail_base")],
    "scope_6x": [("base", "ring_foot_0"), ("base", "ring_foot_1"), ("base", "base_bridge")],
    "scope_8x": [("base", "arm"), ("arm", "arm_rib")],
    "scope_15x": [("base", "arm"), ("arm", "arm_rib")],
    "angled_grip": [("base", "base_bevel")],
    "tactical_stock": [("body", "body_keel"), ("body", "cheek"), ("cheek", "cheek_top"), ("butt_pad", "butt_pad_top"),
                       ("butt_pad", "butt_pad_bottom")],
    "heavy_stock": [("body", "body_top"), ("belly", "belly_edge"), ("riser", "riser_keel"), ("riser", "riser_top"),
                    ("butt_pad", "butt_pad_top"), ("butt_pad", "butt_pad_bottom")],
    "hk416": [("buffer_tower", "buffer_tower_top"), ("upper_shoulder", "upper_rail_base")],
    "hk416_iron_sights": [("fs_tower", "fs_tower_top")],
    "hk416_stock": [("stock_body", "stock_cheek"), ("stock_cheek", "stock_cheek_top"), ("butt_pad", "butt_pad_toe")],
}


def wedge(x_edge, y_edge, inset, height, side, bottom):
    """턱 하나를 메우는 기울인 상자의 자리: (from x, from y, to x, to y, 각도, 회전 중심 x, y).
    (x_edge, y_edge) = 턱의 안쪽 모서리 (좁은 상자의 옆면이 몸통의 윗면과 만나는 점),
    inset = 몸통이 옆으로 더 나온 폭, height = 좁은 상자의 높이, side = 오른쪽 +1 / 왼쪽 -1, bottom = 아래쪽 턱인가."""
    length = math.hypot(inset, height)            # 비탈의 길이
    depth = inset * height / length               # 안쪽 모서리에서 비탈까지의 거리 (상자의 두께)
    alpha = math.degrees(math.atan2(height, inset))
    shift = (inset * inset - height * height) / (2 * length)     # 비탈의 가운데가 수선의 발에서 벗어난 거리
    # 위쪽 오른쪽 턱을 기준으로: 각도 -alpha, 가운데는 +shift. 좌우·위아래로 뒤집으면 부호가 바뀐다
    if not bottom:
        angle, centre = (-alpha, shift) if side > 0 else (alpha, -shift)
        y0, y1 = y_edge, y_edge + depth
    else:
        angle, centre = (alpha - 180, -shift) if side > 0 else (180 - alpha, shift)
        y0, y1 = y_edge, y_edge + depth           # 돌리기 전에는 위에 있고, 180도 가까이 돌아 아래로 간다
    return x_edge + centre - length / 2, y0, x_edge + centre + length / 2, y1, angle, x_edge, y_edge


def fill(model, body_name, cap_name):
    """model 의 요소 body 와 그 위(아래)의 좁은 요소 cap 사이의 턱 둘을 메운다. 넣은 요소의 수."""
    by_name = {}
    for e in model["elements"]:
        by_name.setdefault(e["name"], e)
    if body_name not in by_name or cap_name not in by_name or (cap_name + "_slope_r") in by_name:
        return 0
    body, cap = by_name[body_name], by_name[cap_name]
    if body.get("rotation") or cap.get("rotation"):
        return 0
    bottom = cap["to"][1] <= body["from"][1] + 0.05
    height = cap["to"][1] - cap["from"][1]
    y_edge = body["from"][1] if bottom else body["to"][1]
    z0, z1 = max(body["from"][2], cap["from"][2]), min(body["to"][2], cap["to"][2])
    added = 0
    for side, tag in ((1, "r"), (-1, "l")):
        x_edge = cap["to"][0] if side > 0 else cap["from"][0]
        inset = (body["to"][0] - cap["to"][0]) if side > 0 else (cap["from"][0] - body["from"][0])
        if inset < 0.03 or height < 0.03 or z1 - z0 < 0.05:
            continue
        x0, y0, x1, y1, angle, ox, oy = wedge(x_edge, y_edge, inset, height, side, bottom)
        slope = copy.deepcopy(cap)                # 색과 텍스처는 좁은 상자의 것을 그대로 쓴다
        slope["name"] = f"{cap_name}_slope_{tag}"
        slope["from"] = [round(x0, 4), round(y0, 4), round(z0, 4)]
        slope["to"] = [round(x1, 4), round(y1, 4), round(z1, 4)]
        slope["rotation"] = {"angle": round(angle, 4), "axis": "z", "origin": [round(ox, 4), round(oy, 4), round((z0 + z1) / 2, 4)]}
        model["elements"].append(slope)
        added += 1
    return added


def apply(name, quiet=False):
    """모델 하나에 STEPS 의 턱들을 메워서 파일에 다시 쓴다."""
    if name not in STEPS:
        return 0
    path = os.path.join(MODELS, name + ".json")
    with open(path, encoding="utf-8") as f:
        text = f.read()
    model = json.loads(text)
    added = sum(fill(model, body, cap) for body, cap in STEPS[name])
    if added:
        with open(path, "w", encoding="utf-8") as f:
            json.dump(model, f, indent=None if "\n" not in text.strip() else "\t")
    if not quiet:
        print("bevel:", name, "-", added, "곳을 메움")
    return added


if __name__ == "__main__":
    import check_coplanar
    for gun in (("hk416", "hk416_bolt", "hk416_dust_cover", "hk416_charging_handle", "hk416_magazine", "hk416_trigger",
                 "hk416_selector", "hk416_iron_sights", "hk416_stock"),):
        for name in gun:
            apply(name)
        check_coplanar.fix(list(gun))
