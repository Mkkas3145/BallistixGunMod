"""모델에서 같은 평면에 같은 방향으로 겹친 면을 찾는다 (게임에서 깜빡이는 원인).

실행:  python check_coplanar.py akm akm_bolt akm_magazine akm_iron_sights akm_rail      한 총을 이루는 모델들을 함께 준다
       python check_coplanar.py scope_4x
       python check_coplanar.py --fix scope_4x       찾은 곳을 고쳐서 모델 파일에 쓴다 (생성 스크립트가 모델을 만든 뒤 알아서 부른다)

같은 쪽을 보는 두 면이 같은 평면에 있고 넓이가 겹치면, 그 자리에서 어느 면이 그려질지가 프레임마다 달라져 깜빡인다.
돌린 상자도 본다: 회전까지 적용한 실제 평면으로 견주므로, 서로 다르게 기울어진 상자의 면이 겹친 것도 찾는다.
두 면이 같은 한 가지 색이면 어느 쪽이 그려져도 똑같아서 눈에 보이지 않으므로 세지 않는다.
"""
import json
import math
import os
import sys

from PIL import Image

MODELS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources", "assets", "ballistic",
                      "models", "item")
FACES = {0: ("west", "east"), 1: ("down", "up"), 2: ("north", "south")}
MIN_AREA = 0.002


def spin(e):
    r = e.get("rotation")
    return None if not r else (r["axis"], round(r["angle"], 4), tuple(round(v, 4) for v in r["origin"]))


def turn(point, r):
    """요소의 회전을 점 하나에 적용한다 (모델 좌표). 회전 방향은 오른손 법칙이다."""
    if not r or not r["angle"]:
        return list(point)
    axis = "xyz".index(r["axis"])
    u, v = [(axis + 1) % 3, (axis + 2) % 3]
    c, s_ = math.cos(math.radians(r["angle"])), math.sin(math.radians(r["angle"]))
    o = r["origin"]
    du, dv = point[u] - o[u], point[v] - o[v]
    out = list(point)
    out[u] = o[u] + du * c - dv * s_
    out[v] = o[v] + du * s_ + dv * c
    return out


def plane(e, axis, side):
    """요소의 한 면: (바깥을 보는 법선, 원점에서 평면까지의 거리, 네 꼭짓점). 회전까지 적용한 모델 좌표."""
    u, v = [i for i in range(3) if i != axis]
    f, t = e["from"], e["to"]
    at = t[axis] if side else f[axis]
    r = e.get("rotation")
    corners = []
    for pu, pv in ((f[u], f[v]), (t[u], f[v]), (t[u], t[v]), (f[u], t[v])):
        p = [0.0, 0.0, 0.0]
        p[axis], p[u], p[v] = at, pu, pv
        corners.append(turn(p, r))
    inner = [0.0, 0.0, 0.0]
    inner[axis] = at + (-1.0 if side else 1.0)
    inner[u], inner[v] = f[u], f[v]
    inner = turn(inner, r)
    normal = [corners[0][i] - inner[i] for i in range(3)]
    return normal, sum(normal[i] * corners[0][i] for i in range(3)), corners


def flat(corners, normal):
    """평면 위의 꼭짓점들을 그 평면의 2차원 좌표로."""
    k = min(range(3), key=lambda i: abs(normal[i]))
    ref = [0.0, 0.0, 0.0]
    ref[k] = 1.0
    ax = [normal[1] * ref[2] - normal[2] * ref[1], normal[2] * ref[0] - normal[0] * ref[2], normal[0] * ref[1] - normal[1] * ref[0]]
    size = math.sqrt(sum(c * c for c in ax))
    ax = [c / size for c in ax]
    ay = [normal[1] * ax[2] - normal[2] * ax[1], normal[2] * ax[0] - normal[0] * ax[2], normal[0] * ax[1] - normal[1] * ax[0]]
    return [(sum(p[i] * ax[i] for i in range(3)), sum(p[i] * ay[i] for i in range(3))) for p in corners]


def overlap(a, b):
    """볼록 다각형 둘이 겹친 넓이."""
    def area(p):
        return sum(p[i][0] * p[(i + 1) % len(p)][1] - p[(i + 1) % len(p)][0] * p[i][1] for i in range(len(p))) / 2
    if area(b) < 0:
        b = b[::-1]
    out = a
    for i in range(len(b)):
        p0, p1 = b[i], b[(i + 1) % len(b)]
        side = lambda q: (p1[0] - p0[0]) * (q[1] - p0[1]) - (p1[1] - p0[1]) * (q[0] - p0[0])
        kept = []
        for j in range(len(out)):
            q0, q1 = out[j], out[(j + 1) % len(out)]
            d0, d1 = side(q0), side(q1)
            if d0 >= 0:
                kept.append(q0)
            if (d0 >= 0) != (d1 >= 0):
                k = d0 / (d0 - d1)
                kept.append((q0[0] + k * (q1[0] - q0[0]), q0[1] + k * (q1[1] - q0[1])))
        out = kept
        if not out:
            return 0.0
    return abs(area(out))


TEXTURES = {}


def colours(model, e, face):
    """그 면에 칠해진 색들 (텍스처에서 그 면이 쓰는 네모 안의 색)."""
    path = os.path.join(MODELS, "..", "..", "textures", model["textures"]["0"].split(":")[1] + ".png")
    if path not in TEXTURES:
        TEXTURES[path] = Image.open(path).convert("RGBA")
    image = TEXTURES[path]
    k = image.size[0] / 16
    u0, v0, u1, v1 = (c * k for c in e["faces"][face]["uv"])
    box = (int(round(min(u0, u1))), int(round(min(v0, v1))), max(int(round(max(u0, u1))), int(round(min(u0, u1))) + 1),
           max(int(round(max(v0, v1))), int(round(min(v0, v1))) + 1))
    region = image.crop(box)
    return frozenset(region.getpixel((x, y)) for x in range(region.size[0]) for y in range(region.size[1]))


def load(names):
    models = {}
    for name in names:
        with open(os.path.join(MODELS, name + ".json"), encoding="utf-8") as f:
            model = json.load(f)
        if "elements" in model:
            models[name] = model
    return models


def find(models):
    """겹친 면의 목록: (넓이, 면, 요소 a, 요소 b, 같은 색인가, 축, 어느 쪽 면인가).
    회전까지 적용한 실제 평면으로 견준다: 서로 다르게 기울어진 상자의 면이 같은 평면에 놓인 경우도 찾는다
    (예: 45도로 돌린 상자의 옆면과 -45도로 돌린 상자의 윗면)."""
    faces = {}
    for name, model in models.items():
        for e in model["elements"]:
            for axis in range(3):
                for side in (0, 1):
                    face = FACES[axis][side]
                    if face not in e["faces"]:
                        continue
                    normal, at, corners = plane(e, axis, side)
                    # 같은 평면이면 같은 칸에 들어가게 반올림한다 (법선은 0.002, 거리는 0.002 단위)
                    key = tuple(round(c * 500) for c in normal) + (round(at * 500),)
                    faces.setdefault(key, []).append((name, model, e, face, axis, side, normal, corners))
    found = []
    for group in faces.values():
        for i in range(len(group)):
            for j in range(i + 1, len(group)):
                na, ma, a, fa, axis, side, normal, ca = group[i]
                nb, mb, b, fb, _, _, _, cb = group[j]
                if a is b:
                    continue
                shared = overlap(flat(ca, normal), flat(cb, normal))
                if shared > MIN_AREA:
                    colour_a, colour_b = colours(ma, a, fa), colours(mb, b, fb)
                    same = colour_a == colour_b and len(colour_a) == 1
                    found.append((round(shared, 3), fa + "/" + fb, (na, a), (nb, b), same, axis, side, fb))
    return sorted(found, key=lambda h: -h[0])


STEP = 0.004        # 한 번에 물리는 깊이 (모델 단위). 눈에 띄지 않을 만큼 작다


def fix(names, quiet=False):
    """겹친 면을 없앤다: 겹친 둘 중 작은 쪽의 그 면을 STEP 만큼 안으로 물린다. 모델 파일을 고쳐 쓴다.
    모델을 만든 직후에 부른다 (생성 스크립트가 부른다). 한 총을 이루는 모델들은 함께 준다."""
    models = load(names)
    moved = 0
    shifted = {}        # (요소, 축, 쪽) -> 물린 횟수
    for _ in range(40):
        hits = [h for h in find(models) if not h[4]]
        if not hits:
            break
        done = set()
        for _, _, (na, a), (nb, b), _, axis, side, other in hits:
            if id(a) in done or id(b) in done:
                continue
            # 요소마다 그 평면에 닿은 면이 다를 수 있다 (기울기가 다른 상자끼리는 윗면과 옆면이 만나기도 한다)
            other_axis = next(k for k, pair in FACES.items() if other in pair)
            where = {id(a): (axis, side), id(b): (other_axis, FACES[other_axis].index(other))}

            def size(e):
                k = where[id(e)][0]
                u, v = [i for i in range(3) if i != k]
                return (e["to"][u] - e["from"][u]) * (e["to"][v] - e["from"][v])
            small = a if size(a) <= size(b) else b
            k, s_ = where[id(small)]
            if small["to"][k] - small["from"][k] <= STEP * 3:            # 이미 아주 얇으면 다른 쪽을 물린다
                small = b if small is a else a
                k, s_ = where[id(small)]
            if s_:
                small["to"][k] = round(small["to"][k] - STEP, 4)
            else:
                small["from"][k] = round(small["from"][k] + STEP, 4)
            done.add(id(small))
            shifted[(id(small), k, s_)] = shifted.get((id(small), k, s_), 0) + 1
            moved += 1
    for name, model in models.items():
        with open(os.path.join(MODELS, name + ".json"), encoding="utf-8") as f:
            text = f.read()
        with open(os.path.join(MODELS, name + ".json"), "w", encoding="utf-8") as f:
            json.dump(model, f, indent=None if "\n" not in text.strip() else "\t")
    left = len([h for h in find(load(names)) if not h[4]])
    if not quiet:
        deepest = max(shifted.values(), default=0) * STEP
        print("coplanar:", ", ".join(names), "-", moved, "면을 물림 (가장 깊은 곳 %.3f)," % deepest, left, "곳 남음")
    return left


if __name__ == "__main__":
    args = [a for a in sys.argv[1:] if a != "--fix"]
    if "--fix" in sys.argv:
        fix(args)
    else:
        hits = find(load(args))
        visible = [h for h in hits if not h[4]]
        for area, face, (na, a), (nb, b), *_ in visible:
            print(f"{area:8.3f}  {face:5}  {na}:{a['name']}  <->  {nb}:{b['name']}")
        print(len(visible), "곳이 깜빡일 수 있음;", len(hits) - len(visible), "곳은 같은 색이라 보이지 않음")
