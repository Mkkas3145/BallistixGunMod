"""레드도트 사이트 모델 생성기.

실행:  python gen_red_dot.py
결과:  (모드 리소스)
  models/item/red_dot.json    파츠 모델 하나. 아이템으로 들 때도, 총에 장착됐을 때도 이 모델을 쓴다
  part/red_dot.json           파츠 기준점: 레일에 얹히는 점(mount), 조준점 위치, 정조준 값
  textures/item/red_dot.png

총마다 모델을 따로 만들지 않는다. 총 쪽 데이터(gun/<총>.json 의 mounts.sight)가 레일 위의 장착 지점을 정하고,
게임 코드가 파츠의 mount 점을 그 자리에 맞춰 옮겨 그린다.

작성은 HK416 좌표계에서 한다 (gen_hk416.py 와 같다):
  L = 총구(0) -> 개머리판 방향,  H = 총열 축 기준 높이,  x = 좌(-)/우(+).  윗레일 톱니의 윗면은 H = 2.1.
내보낼 때는 모델 한가운데가 (8, 8, 8) 에 오도록 옮긴다.
"""
import json, math, os

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, "..", "src", "main", "resources", "assets", "ballistic")
PX = 8                     # 텍셀 밀도 (총과 같다)
TEX = 256

MATS = {  # name: (rgba, 모서리 밝기 차이)
    "body":   ((46, 48, 53, 255), 11),     # 아노다이징 하우징 / 마운트
    "tube":   ((48, 50, 55, 255), 0),      # 경통 (조각마다 밝기를 달리해 둥글게 보이게 한다)
    "pin":    ((30, 31, 35, 255), 9),      # 클램프 / 나사
    "knob":   ((36, 37, 41, 255), 0),      # 조절 손잡이
    "dark":   ((12, 12, 14, 255), 0),
    "white":  ((222, 222, 216, 255), 0),
    "red":    ((255, 60, 48, 255), 0),
}

HC = 4.28                  # 창 한가운데 높이 (조준선)
R = 0.7                    # 조준점이 보이는 창의 반지름 (창틀 안쪽에 들어가는 원)
WALL = 0.0
CL = 21.9                  # 길이 방향 중심
MOUNT = (0, 2.1, CL)       # 레일 윗면에 얹히는 점
FRONT_LENS = 21.26        # 조준점이 맺혀 보이는 면 (유리판은 그리지 않는다)
DOT_RADIUS = 0.028         # 조준점의 반지름 (모델 단위, 정조준 거리에서 보았을 때)
K = math.tan(math.radians(22.5))  # 팔각형 한 변 / 지름

elements = []


def P(x, H, L):
    return [round(8 + x, 4), round(10 + H, 4), round(-14 + L, 4)]


def box(name, mat, L0, L1, H0, H1, x0, x1, rot=None, shade=0, only=None, emission=0):
    """rot = (축 'x'|'y'|'z', 각도, (x, H, L) 중심).  shade = 이 상자 전체의 밝기 차이."""
    assert x1 > x0 and H1 > H0 and L1 > L0, name
    elements.append(dict(name=name, mat=mat, f=(x0, H0, L0), t=(x1, H1, L1), rot=rot, shade=round(shade),
                         only=only, emission=emission))


def sym(name, mat, L0, L1, H0, H1, w, **kw):
    box(name, mat, L0, L1, H0, H1, -w / 2, w / 2, **kw)


def ring(name, mat, L0, L1, r, wall, n=16):
    """속이 빈 원통 (길이 방향). n 조각을 중심 둘레로 돌려 놓는다. 위쪽 조각이 밝다.
    조각의 폭은 바깥 면을 기준으로 잡는다: 이웃한 조각의 바깥 면이 모서리에서 정확히 만나야 겉이 매끈한 n각형이 된다.
    (벽 가운데를 기준으로 잡으면 벽이 두꺼울 때 바깥 면이 모자라서 조각 사이마다 V자 홈이 파인다.)
    안쪽에서는 조각끼리 겹치지만 서로의 벽 속으로 들어갈 뿐이라, 구멍은 그대로 반지름 r - wall 의 n각형이다."""
    half = r * math.tan(math.pi / n) + 0.004
    for i in range(n):
        ang = i * 360 / n
        rot = ("z", ang, (0, HC, (L0 + L1) / 2))
        # 조각은 모두 같은 길이다 (길이를 조금씩 다르게 하면 고리 끝에 톱니 같은 미세한 단이 생긴다).
        # 그러면 이웃한 조각의 끝면이 같은 평면에서 겹치는데, 끝면만 따로 떼어 모두 같은 밋밋한 색으로 칠하면
        # 겹친 곳에서 어느 쪽이 그려져도 똑같아서 깜빡임이 보이지 않는다. 옆면만 조각마다 밝기를 달리한다
        box(f"{name}_{i}", mat, L0, L1, HC + r - wall, HC + r, -half, half,
            rot=rot, shade=7 * math.cos(math.radians(ang)), only=("east", "west", "up", "down"))
        box(f"{name}_{i}_end", mat + "|flat", L0, L1, HC + r - wall, HC + r, -half, half,
            rot=rot, only=("north", "south"))


def octa(name, mat, axis, c, d, a0, a1):
    """팔각 기둥. axis = 'x'(옆으로) 또는 'H'(위로), c = 중심 (x, H, L), a0..a1 = 축 방향 범위."""
    x, H, L = c
    for i, (w, t, ang) in enumerate(((d, d * K, 0), (d * K, d, 0), (d, d * K, 45), (d * K, d, 45))):
        j = 0.003 * i
        if axis == "x":
            box(f"{name}_{i}", mat, L - t / 2, L + t / 2, H - w / 2, H + w / 2, a0 + j, a1 - j,
                rot=("x", ang, c) if ang else None)
        else:
            box(f"{name}_{i}", mat, L - t / 2, L + t / 2, a0 + j, a1 - j, x - w / 2, x + w / 2,
                rot=("y", ang, c) if ang else None)


def hoop(name, mat, L0, L1, pts, th):
    """얇은 테: (x, H) 점들을 차례로 잇는 가는 막대들. 바깥을 향한 면이 위쪽일수록 밝다."""
    for i in range(len(pts) - 1):
        (xa, ha), (xb, hb) = pts[i], pts[i + 1]
        length = math.hypot(xb - xa, hb - ha) + th * 0.6          # 꺾이는 곳이 벌어지지 않게 조금 겹친다
        mx, mh = (xa + xb) / 2, (ha + hb) / 2
        ang = math.degrees(math.atan2(hb - ha, xb - xa))
        j = 0.004 * (i % 3)
        normal_up = abs(math.cos(math.radians(ang))) * (1 if mh > FRAME_C else -1)
        box(f"{name}_{i}", mat, L0 + j, L1 - j, mh - th / 2, mh + th / 2, mx - length / 2, mx + length / 2,
            rot=("z", ang, (mx, mh, (L0 + L1) / 2)), shade=6 * normal_up)


# 열린 창형 도트 사이트: 넓적한 몸통 위에 모서리가 둥근 얇은 창틀 하나가 서 있다.
# 정조준하면 아래에 몸통, 그 위로 얇은 테와 점만 보인다.
BODY_TOP = 3.5
FRAME_C = 4.2              # 창 가운데 높이
FRAME_A, FRAME_B = 1.15, 0.86  # 창틀의 반폭, 반높이 (가로가 세로보다 조금만 길다)
FRAME_TH = 0.085
# ================================================================ 마운트
sym("base", "body", 20.95, 22.85, 1.74, 2.28, 1.56)
box("clamp_fixed", "pin", 21.05, 22.75, 1.55, 2.05, -0.92, -0.78)
box("clamp_jaw", "pin", 21.25, 22.55, 1.55, 2.1, 0.78, 0.93)
octa("clamp_bolt", "knob", "x", (1.05, 1.86, 21.9), 0.46, 0.93, 1.18)
box("clamp_bolt_slot", "dark", 21.855, 21.945, 1.7, 2.02, 1.18, 1.192)
# ================================================================ 몸통: 창틀과 거의 같은 폭. 아래가 조금 넓고 위로 갈수록 좁아지는 층
BODY_W = 2 * FRAME_A - 0.1
_face = BODY_W / 2                          # 옆면의 x
sym("body_lower", "body", 20.9, 22.9, 2.28, 3.02, BODY_W)
sym("body_upper", "body", 20.98, 22.82, 3.02, 3.32, BODY_W - 0.2)
sym("body_deck", "body", 21.06, 22.74, 3.32, BODY_TOP, BODY_W - 0.46)
sym("frame_foot", "body", 21.02, 21.5, 3.3, BODY_TOP + 0.07, 2 * (FRAME_A - 0.3) - 0.06)
# 발광부: 뒤쪽 가운데의 낮은 턱에서 창으로 빛을 쏜다
sym("emitter", "pin", 22.3, 22.74, BODY_TOP, BODY_TOP + 0.14, 0.6)
sym("emitter_led", "red", 22.285, 22.3, BODY_TOP + 0.03, BODY_TOP + 0.11, 0.12, emission=15)
# 옆면: 배터리 덮개(오른쪽), 밝기 버튼(왼쪽), 뒷면의 고정 나사
octa("battery_cap", "knob", "x", (0, 2.66, 21.95), 0.56, _face, _face + 0.12)
box("battery_slot", "dark", 21.91, 21.99, 2.46, 2.86, _face + 0.12, _face + 0.132)
box("button_up", "pin", 21.3, 21.75, 2.48, 2.84, -_face - 0.06, -_face)
box("button_down", "pin", 22.05, 22.5, 2.48, 2.84, -_face - 0.06, -_face)
box("button_up_mark", "white", 21.49, 21.56, 2.56, 2.76, -_face - 0.072, -_face - 0.06)
box("button_up_mark2", "white", 21.43, 21.62, 2.63, 2.69, -_face - 0.073, -_face - 0.06)
box("button_down_mark", "white", 22.18, 22.37, 2.63, 2.69, -_face - 0.072, -_face - 0.06)
box("screw_rear_l", "pin", 22.9, 22.915, 2.5, 2.66, -0.62, -0.46)
box("screw_rear_r", "pin", 22.9, 22.915, 2.5, 2.66, 0.46, 0.62)
# ================================================================ 창틀
# 반듯한 테: 네 변을 잇고, 모서리마다 두 번 꺾어(22.5도, 67.5도) 둥글게 넘긴다.
# 위쪽 모서리는 크게, 아래 모서리는 작게 돌려서 테가 몸통으로 좁아지며 내려앉는다
_side, _top, _bottom = FRAME_A - FRAME_TH / 2, FRAME_C + FRAME_B, BODY_TOP + 0.1
_cut_top, _cut = 0.46, 0.32
_k = math.sqrt(0.5)                         # 모서리 호의 가운데 점 (45도)


def _corner(cx, ch, r, sx, sh, from_side):
    """중심 (cx, ch), 반지름 r 인 모서리 호의 세 점. sx, sh 는 호가 향하는 쪽(±1). 옆변에서 시작하면 from_side."""
    pts = [(cx + sx * r, ch), (cx + sx * r * _k, ch + sh * r * _k), (cx, ch + sh * r)]
    return pts if from_side else pts[::-1]


_path = (_corner(-_side + _cut, _bottom + _cut, _cut, -1, -1, False)              # 왼쪽 아래: 아랫변 -> 왼쪽 변
         + _corner(-_side + _cut_top, _top - _cut_top, _cut_top, -1, 1, True)     # 왼쪽 위
         + _corner(_side - _cut_top, _top - _cut_top, _cut_top, 1, 1, False)      # 오른쪽 위
         + _corner(_side - _cut, _bottom + _cut, _cut, 1, -1, True))              # 오른쪽 아래
hoop("frame", "tube", 21.1, 21.42, _path + [_path[0]], FRAME_TH)


# ---------------------------------------------------------------- texture
def paint(mat, w, h, shade):
    flat = mat.endswith("|flat")        # 밋밋한 색: 음영도 모서리 강조도 없다 (고리의 끝면)
    mat = mat.split("|")[0]
    (r, g, b, a), bevel = MATS[mat]
    img = Image.new("RGBA", (w, h))
    px = img.load()
    for y in range(h):
        for x in range(w):
            d = float(shade)
            if a == 255 and not flat and mat not in ("tube", "knob"):
                if h >= 8:
                    d += 3 - 6 * y / (h - 1)
                if bevel and min(w, h) >= 4:
                    if y == 0 or x == 0:
                        d += bevel
                    elif y == h - 1 or x == w - 1:
                        d -= bevel
            px[x, y] = tuple(max(0, min(255, int(round(c + d)))) for c in (r, g, b)) + (a,)
    return img


def build():
    faces = []
    for e in elements:
        sx, sy, sz = (e["t"][i] - e["f"][i] for i in range(3))
        dims = {"north": (sx, sy), "south": (sx, sy), "east": (sz, sy), "west": (sz, sy), "up": (sx, sz), "down": (sx, sz)}
        e["faces"] = {}
        for d, (du, dv) in dims.items():
            if e["only"] and d not in e["only"]:
                continue
            key = (e["mat"], max(1, round(du * PX)), max(1, round(dv * PX)), e["shade"])
            e["faces"][d] = key
            faces.append(key)
    order = sorted(set(faces), key=lambda k: (-k[2], -k[1], k[0], k[3]))
    pos, x, y, row = {}, 0, 0, 0
    for k in order:
        w, h = k[1] + 2, k[2] + 2
        if x + w > TEX:
            x, y, row = 0, y + row, 0
        pos[k] = (x + 1, y + 1)
        x, row = x + w, max(row, h)
    assert y + row <= TEX, "atlas too small"
    img = Image.new("RGBA", (TEX, TEX), (0, 0, 0, 0))
    for k in order:
        tile = paint(*k)
        for dx in (-1, 0, 1):
            for dy in (-1, 0, 1):
                img.paste(tile, (pos[k][0] + dx, pos[k][1] + dy))
        img.paste(tile, pos[k])
    return img, pos


def model(pos, shift, display, name):
    k = 16 / TEX
    els = []
    for e in elements:
        f, t = P(*e["f"]), P(*e["t"])
        je = {"name": e["name"],
              "from": [round(f[i] + shift[i], 4) for i in range(3)],
              "to": [round(t[i] + shift[i], 4) for i in range(3)]}
        if e["rot"]:
            axis, ang, piv = e["rot"]
            o = P(*piv)
            je["rotation"] = {"angle": round(ang, 4), "axis": axis, "origin": [round(o[i] + shift[i], 4) for i in range(3)]}
        if e["emission"]:
            je["light_emission"] = e["emission"]
        je["faces"] = {}
        for d, key in e["faces"].items():
            u, v = pos[key]
            je["faces"][d] = {"uv": [round(c * k, 4) for c in (u, v, u + key[1], v + key[2])], "texture": "#0"}
        els.append(je)
    return {"textures": {"0": f"ballistic:item/{name}", "particle": f"ballistic:item/{name}"},
            "elements": els, "display": display}


def dump(obj, *path):
    with open(os.path.join(RES, *path), "w", encoding="utf-8") as f:
        json.dump(obj, f, separators=(",", ":"))


def export(name, mount, sight_point, reticle, window_radius, eye_distance=0.4, fov_scale=0.8, lens=None,
           slot="sight", extra=None, window=None):
    """지금까지 쌓은 elements 를 파츠 하나로 내보낸다: 모델, 텍스처, 기준점 데이터.
    mount / sight_point 는 작성 좌표 (x, H, L).
    reticle 은 조준선의 모양 (모델 단위, 정조준 거리에서 보았을 때의 크기). 게임이 그림 없이 도형으로 직접 그리므로
    해상도가 아무리 높아도 선명하다:  dot = 가운데 점의 반지름,  ring / ring_width = 원의 반지름과 선 굵기,
    tick_in / tick_out / tick_width = 원 바깥 네 방향 눈금의 시작·끝 거리와 굵기.
    lens 는 배율 스코프의 렌즈 (radius = 반지름, magnification = 배율). 조준면 바로 앞에 놓이고,
    게임이 그 원 안에만 확대된 장면을 그린다."""
    tex, pos = build()
    tex.save(os.path.join(RES, "textures", "item", f"{name}.png"))

    lo = [min(P(*e["f"])[i] for e in elements) for i in range(3)]
    hi = [max(P(*e["t"])[i] for e in elements) for i in range(3)]
    shift = [8 - (lo[i] + hi[i]) / 2 for i in range(3)]
    display = {
        "gui": {"rotation": [18, 128, 0], "translation": [0, 0, 0], "scale": [2.5, 2.5, 2.5]},
        "ground": {"translation": [0, 2, 0], "scale": [1.1, 1.1, 1.1]},
        "fixed": {"rotation": [0, 90, 0], "scale": [2.4, 2.4, 2.4]},
        "thirdperson_righthand": {"translation": [0, 2.5, 0.5], "scale": [1.1, 1.1, 1.1]},
        "thirdperson_lefthand": {"translation": [0, 2.5, 0.5], "scale": [1.1, 1.1, 1.1]},
        "firstperson_righthand": {"rotation": [0, 8, 0], "translation": [1, 3, 0], "scale": [1.5, 1.5, 1.5]},
        "firstperson_lefthand": {"rotation": [0, 8, 0], "translation": [1, 3, 0], "scale": [1.5, 1.5, 1.5]},
    }
    data = model(pos, shift, display, name)
    # 인벤토리 칸에 꽉 차게: 보는 방향은 그대로 두고 배율과 위치를 모델 크기에서 계산한다
    import gui_fit
    data["display"]["gui"] = gui_fit.fit(gui_fit.corners(data["elements"]), display["gui"]["rotation"])
    dump(data, "models", "item", f"{name}.json")
    with open(os.path.join(RES, "items", f"{name}.json"), "w", encoding="utf-8") as f:
        json.dump({"model": {"type": "minecraft:model", "model": f"ballistic:item/{name}"}}, f, indent="\t")

    def local(x, H, L):
        return [round(P(x, H, L)[i] + shift[i], 4) for i in range(3)]

    os.makedirs(os.path.join(RES, "part"), exist_ok=True)
    with open(os.path.join(RES, "part", f"{name}.json"), "w", encoding="utf-8") as f:
        data = {
            "_comment": f"좌표는 파츠 모델(models/item/{name}.json) 기준, 모델 단위(1/16 블록).",
            "slot": "sight",
            "mount": local(*mount),
            # 정조준: sight_point 가 화면 정중앙, 눈앞 eye_distance(블록)에 온다. 조준선도 이 면에 맺혀 보인다
            "sight_point": local(*sight_point) if sight_point else None,
            "eye_distance": eye_distance,
            "fov_scale": fov_scale,
            "reticle": reticle,
            # 조준선이 보이는 창의 반지름. 눈이 조준축에서 이보다 벗어나면 조준선이 사라진다
            "window_radius": round(window_radius, 4),
        }
        if lens:
            data["lens"] = lens
        if window:
            # 배율이 없는 조준기의 창 (조준선 기준, 모델 단위): 반폭, 아랫변·윗변의 높이, 모서리의 둥글기.
            # 게임이 이 모양 안에 유리의 느낌(가장자리 어두워짐, 옅은 색)을 그린다
            data["window"] = {k: round(v, 4) for k, v in window.items()}
        if slot != "sight":
            # 조준기가 아닌 파츠: 조준 기준은 없고, 파츠마다 다른 항목(extra)이 붙는다. 좌표 항목은 작성 좌표로 받아 옮긴다
            data = {"_comment": data["_comment"], "slot": slot, "mount": data["mount"]}
            for key, value in (extra or {}).items():
                data[key] = {k: (local(*v) if k == "hand_center" else v) for k, v in value.items()} if isinstance(value, dict) else value
        json.dump(data, f, indent="\t", ensure_ascii=False)
    # 계단처럼 쌓은 모서리의 턱을 메워 비스듬한 면으로 만든다 (어느 턱인지는 bevel_steps.STEPS)
    import bevel_steps
    bevel_steps.apply(name)
    # 같은 평면에 겹친 면(깜빡임의 원인)을 찾아 살짝 물린다
    import check_coplanar
    check_coplanar.fix([name])
    print(name, "elements", len(elements), "mount", local(*mount))


if __name__ == "__main__":
    export("red_dot", MOUNT, (0, HC, FRONT_LENS + 0.03), {"dot": DOT_RADIUS}, R - WALL,
           # 창틀 안쪽: 틀의 두께 절반만큼 안으로. 모서리는 위아래 둥글기의 중간쯤
           window={"half_width": _side - FRAME_TH / 2, "y_min": _bottom + FRAME_TH / 2 - HC, "y_max": _top - FRAME_TH / 2 - HC,
                   "corner": (_cut + _cut_top) / 2 - FRAME_TH / 2})
    # 레드도트는 권총에 달면 권총용의 작은 모델(gen_pistol_red_dot.py)로 보인다. 그리는 순간의 임시 아이템에 붙는 표시를 보고 고른다
    with open(os.path.join(RES, "items", "red_dot.json"), "w", encoding="utf-8") as f:
        json.dump({"model": {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:compact",
                             "on_true": {"type": "minecraft:model", "model": "ballistic:item/pistol_red_dot"},
                             "on_false": {"type": "minecraft:model", "model": "ballistic:item/red_dot"}}}, f, indent="\t")
