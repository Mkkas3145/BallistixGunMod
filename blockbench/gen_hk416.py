"""HK416 Blockbench 모델 생성기.

실행:  python gen_hk416.py
결과:  hk416.bbmodel (텍스처 내장), hk416.png, hk416_preview_*.png

좌표계 (작성용):  L = 총구(0) -> 개머리판(44) 방향 길이,  H = 총열 축 기준 높이,  x = 좌(-)/우(+)
블록벤치 좌표:   X = 8 + x,  Y = 10 + H,  Z = -14 + L   (총구가 북쪽(-Z)을 향함)
1 유닛 = 약 18mm.
"""
import base64, io, json, math, os, random, uuid

from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
rnd = random.Random(416)

# ---------------------------------------------------------------- materials / texture
PX = 8          # 텍셀 밀도: 모델 1 유닛당 픽셀 수
TEX = 512       # 아틀라스 크기 (build_atlas 에서 확정)
MATS = {  # name: base rgb
    "metal":   (50, 52, 57),     # 아노다이징 리시버 / 핸드가드
    "rail":    (58, 60, 66),     # 피카티니 레일 톱니
    "polymer": (39, 40, 44),     # 개머리판 / 탄창
    "steel":   (74, 77, 83),     # 총열 / 소염기
    "dark":    (12, 12, 14),     # 구멍 / 홈
    "rubber":  (26, 26, 28),     # 버트 패드
    "red":     (196, 36, 36),
    "white":   (222, 222, 216),
    "grip":    (44, 45, 49),     # 그립 스티플링
    "bolt":    (132, 135, 141),  # 노리쇠
    "pin":     (30, 31, 35),     # 핀 / 나사
    "brass":   (196, 156, 74),   # 탄피
    "ref":     (214, 170, 130),  # 손 기준 메시 (텍스처 없음, 내보내지 않음)
}
BEVEL = {"metal": 11, "rail": 10, "polymer": 9, "grip": 9, "pin": 9, "rubber": 6}
SHEEN = {"steel": 12, "bolt": 16, "brass": 18}          # 원통형 부품의 띠 하이라이트
FLAT_PREFIX = ("stock_web_", "upper_wall_R_above", "upper_wall_R_below", "engraving")

FONT = {  # 3x5 픽셀 글꼴
    "H": "101101111101101", "K": "101101110101101", "4": "101101111001001", "1": "010110010010111",
    "6": "111100111101111", "5": "111100111001111", "X": "101101010101101", ".": "00001",
}


def draw_text(px, x, y, text, col):
    for ch in text:
        g = FONT[ch]
        w = len(g) // 5
        for i, bit in enumerate(g):
            if bit == "1":
                px[x + i % w, y + i // w] = col
        x += w + 1


def decal_magwell(px, w, h):
    ink = (205, 205, 200, 255)
    draw_text(px, 8, 3, "HK", (196, 36, 36, 255))   # HK 로고 (빨강) + 밑줄
    for x in range(8, 15):
        px[x, 9] = (196, 36, 36, 255)
    draw_text(px, 8, 11, "HK416", ink)
    draw_text(px, 8, 17, "5.56X45", (150, 150, 148, 255))


DECALS = {("magwell", "west"): decal_magwell}


def paint_face(mat, w, h, flat, plain=False):
    base = MATS[mat]
    img = Image.new("RGBA", (w, h))
    px = img.load()
    if plain:
        img.paste(base + (255,), (0, 0, w, h))
        return img
    bev = 0 if flat or min(w, h) < 4 else BEVEL.get(mat, 0)
    sheen = SHEEN.get(mat, 0)
    for y in range(h):
        for x in range(w):
            d = 0.0
            if h >= 8 and not sheen:                     # 위가 살짝 밝은 완만한 그라데이션
                d += 3 - 6 * y / (h - 1)
            if sheen:                                    # 짧은 변 방향으로 가운데가 밝은 띠
                n, i = (h, y) if h <= w else (w, x)
                t = (i + 0.5) / n
                d += sheen * (1 - abs(2 * t - 1)) - sheen * 0.4
            if mat == "grip" and min(w, h) >= 4 and x % 2 == 0 and y % 2 == 0:
                d -= 13                                  # 규칙적인 스티플 점
            if bev:
                if y == 0 or x == 0:
                    d += bev
                elif y == h - 1 or x == w - 1:
                    d -= bev
            px[x, y] = tuple(max(0, min(255, int(round(c + d)))) for c in base) + (255,)
    return img


def build_atlas():
    """같은 (재질, 크기) 면은 한 조각을 공유. 선반(shelf) 방식으로 배치하고 UV 를 채움."""
    global TEX
    keys = {}
    for e in elements:
        if e["_mat"] == "ref":
            continue
        flat = e["name"].startswith(FLAT_PREFIX)
        for d, fc in e["faces"].items():
            dec = DECALS.get((e["name"], d))
            fc["_key"] = (e["_mat"], fc["_w"], fc["_h"], flat, (e["name"], d) if dec else None, d in e["_plain"])
            keys[fc["_key"]] = dec
    order = sorted(keys, key=lambda k: (-k[2], -k[1], k[0]))
    for size in (256, 512, 1024, 2048):
        pos, x, y, row = {}, 0, 0, 0
        for k in order:
            w, h = k[1] + 2, k[2] + 2          # 1px 여백 (밉맵 / 필터링 번짐 방지)
            if x + w > size:
                x, y, row = 0, y + row, 0
            pos[k] = (x + 1, y + 1)
            x, row = x + w, max(row, h)
        if y + row <= size:
            break
    TEX = size
    img = Image.new("RGBA", (TEX, TEX), (0, 0, 0, 0))
    for k in order:
        tile = paint_face(k[0], k[1], k[2], k[3], k[5])
        if keys[k]:
            keys[k](tile.load(), k[1], k[2])
        for dx in (-1, 0, 1):              # 가장자리 색을 여백으로 늘려 채움
            for dy in (-1, 0, 1):
                img.paste(tile, (pos[k][0] + dx, pos[k][1] + dy))
        img.paste(tile, pos[k])
    for e in elements:
        if e["_mat"] == "ref":
            continue
        for fc in e["faces"].values():
            x, y = pos[fc["_key"]]
            fc["uv"] = [x, y, x + fc["_w"], y + fc["_h"]]
    return img


# ---------------------------------------------------------------- model building
elements = []
groups = {}        # name -> list of uuids
group_order = []
group_pivot = {}


def P(x, H, L):
    return [round(8 + x, 4), round(10 + H, 4), round(-14 + L, 4)]


def _uid():
    return str(uuid.UUID(int=rnd.getrandbits(128), version=4))


def _face(du, dv):
    return {"uv": [0, 0, 1, 1], "texture": 0, "_w": max(1, round(du * PX)), "_h": max(1, round(dv * PX))}


def group(name, pivot=(0, 0, 0)):
    if name not in groups:
        groups[name] = []
        group_order.append(name)
        group_pivot[name] = P(*pivot)


def box(g, name, mat, L0, L1, H0, H1, x0, x1, rot=None, plain=()):
    """rot = (axis, angle_deg, (x, H, L) pivot)"""
    group(g)
    f, t = P(x0, H0, L0), P(x1, H1, L1)
    sx, sy, sz = (t[0] - f[0], t[1] - f[1], t[2] - f[2])
    assert sx > 0 and sy > 0 and sz > 0, name
    e = {
        "name": name, "box_uv": False, "rescale": False, "locked": False,
        "light_emission": 0, "render_order": "default", "allow_mirror_modeling": True,
        "from": f, "to": t, "autouv": 0, "color": list(MATS).index(mat) % 8,
        "origin": [8, 10, 8], "rotation": [0, 0, 0],
        "faces": {
            "north": _face(sx, sy), "south": _face(sx, sy),
            "east": _face(sz, sy), "west": _face(sz, sy),
            "up": _face(sx, sz), "down": _face(sx, sz),
        },
        "type": "cube", "uuid": _uid(), "_mat": mat, "_group": g, "_plain": plain,
    }
    if mat == "ref":
        e["export"] = False
        for fc in e["faces"].values():
            fc["uv"], fc["texture"] = [0, 0, 1, 1], None
    if rot:
        axis, ang, piv = rot
        e["origin"] = P(*piv)
        e["rotation"] = list(ang) if axis == "xyz" else [ang if axis == a else 0 for a in "xyz"]
    elements.append(e)
    groups[g].append(e["uuid"])


def bw(g, name, mat, L0, L1, H0, H1, w, rot=None):
    box(g, name, mat, L0, L1, H0, H1, -w / 2, w / 2, rot)


K = math.tan(math.radians(22.5))  # 팔각형 한 변 / 지름


def cyl(g, name, mat, L0, L1, H, d, x=0.0):
    """길이(L) 방향 팔각 원통. 끝면이 겹쳐 깜빡이지 않도록 조각마다 길이를 아주 조금씩 다르게 함."""
    a, b = d / 2, d * K / 2
    e = min(0.006, (L1 - L0) / 12)
    ends = ("north", "south")
    box(g, name, mat, L0, L1, H - b, H + b, x - a, x + a, plain=ends)
    box(g, name, mat, L0 + e, L1 - e, H - a, H + a, x - b, x + b, plain=ends)
    for i, ang in enumerate((45, -45)):
        box(g, name, mat, L0 + e * (i + 2), L1 - e * (i + 2), H - b, H + b, x - a, x + a,
            ("z", ang, (x, H, L0)), plain=ends)


def pin(g, name, mat, L, H, d, x0, x1):
    """좌우(x) 방향 팔각 핀"""
    a, b = d / 2, d * K / 2
    e = min(0.004, (x1 - x0) / 12)
    ends = ("east", "west")
    box(g, name, mat, L - a, L + a, H - b, H + b, x0, x1, plain=ends)
    box(g, name, mat, L - b, L + b, H - a, H + a, x0 + e, x1 - e, plain=ends)
    for i, ang in enumerate((45, -45)):
        box(g, name, mat, L - a, L + a, H - b, H + b, x0 + e * (i + 2), x1 - e * (i + 2),
            ("x", ang, (x0, H, L)), plain=ends)


def segs(L0, L1, gaps):
    """[L0, L1] 에서 gaps 를 뺀 구간들"""
    out, cur = [], L0
    for a, b in sorted(gaps):
        if a > cur:
            out.append((cur, min(a, L1)))
        cur = max(cur, b)
    if cur < L1:
        out.append((cur, L1))
    return [(a, b) for a, b in out if b - a > 0.01]


def teeth(g, name, L0, L1, H0, H1, w, pitch=0.55, tooth=0.32):
    L, i = L0, 0
    while L + tooth <= L1 + 1e-6:
        bw(g, f"{name}_{i}", "rail", L, L + tooth, H0, H1, w)
        L += pitch
        i += 1


# ================================================================ BARREL
G = "barrel"
group(G, (0, 0, 19))
cyl(G, "barrel", "steel", 2.0, 15.0, 0, 0.8)
cyl(G, "barrel_chamber", "steel", 15.0, 19.4, 0, 1.0)
cyl(G, "muzzle_nut", "steel", 2.05, 2.75, 0, 1.02)
box(G, "gas_block", "steel", 8.6, 9.9, -0.52, 1.1, -0.5, 0.5)
cyl(G, "gas_piston", "bolt", 9.9, 19.3, 0.85, 0.42)
# 소염기 (버드케이지)
G = "flash_hider"
group(G, (0, 0, 2))
cyl(G, "fh_core", "dark", 0.2, 1.6, 0, 0.74)
cyl(G, "fh_bore", "dark", -0.035, 0.2, 0, 0.46)
cyl(G, "fh_crown", "steel", 0.0, 0.28, 0, 1.2)
cyl(G, "fh_base", "steel", 1.5, 2.1, 0, 1.22)
for i, ang in enumerate((0, 45, 90, 135, 180, 225, 270, 315)):
    box(G, f"fh_prong_{i}", "steel", 0.28, 1.5, 0.36, 0.6, -0.15, 0.15, ("z", ang, (0, 0, 0.28)))

# ================================================================ HANDGUARD
G = "handguard"
group(G, (0, 0, 19))
R, S, TH = 1.55, 1.55 * K, 0.3            # 팔각 반지름, 반변 길이, 벽 두께
HG0, HG1 = 4.0, 19.1
up_slots = [(4.6, 5.4), (5.9, 7.1), (8.0, 9.6), (10.1, 11.75), (12.3, 13.8), (14.4, 15.9)]
lo_slots = [(6.1, 6.65), (8.0, 9.6), (10.1, 11.75), (12.3, 13.8), (14.4, 15.9)]
holes = [(5.45 + 1.24 * i - 0.27, 5.45 + 1.24 * i + 0.27) for i in range(9)]

# 상/하판
box(G, "hg_top", "metal", HG0, HG1, R - TH, R, -S, S)
box(G, "hg_bottom", "metal", HG0, HG1, -R, -R + TH, -S, S)
bw(G, "hg_top_rail_base", "metal", HG0 + 0.05, HG1, R, 1.8, 1.2)
bw(G, "hg_bottom_rail_base", "metal", 5.3, 16.6, -1.72, -R, 1.1)
teeth(G, "hg_bottom_rail", 5.4, 16.5, -1.95, -1.72, 1.2)
# 측면판 (키홀 구멍)
for sgn, side in ((-1, "L"), (1, "R")):
    xa, xb = (R - TH, R) if sgn > 0 else (-R, -R + TH)
    box(G, f"hg_side_{side}_up", "metal", HG0, HG1, 0.24, S, xa, xb)
    box(G, f"hg_side_{side}_lo", "metal", HG0, HG1, -S, -0.24, xa, xb)
    for i, (a, b) in enumerate(segs(HG0, HG1, holes)):
        box(G, f"hg_side_{side}_mid_{i}", "metal", a, b, -0.24, 0.24, xa, xb)
    # 뒤쪽 고정 나사
    pin(G, f"hg_screw_{side}", "pin", 17.4, -0.9, 0.42, min(sgn * R, sgn * (R + 0.05)), max(sgn * R, sgn * (R + 0.05)))
# 대각판 (긴 슬롯)
for ang, tag, slots, start in ((45, "UL", up_slots, HG0 + 0.01), (-45, "UR", up_slots, HG0 + 0.01),
                               (135, "LL", lo_slots, HG0 + 0.01), (-135, "LR", lo_slots, HG0 + 0.01)):
    r = ("z", ang, (0, 0, start))
    box(G, f"hg_diag_{tag}_a", "metal", start, HG1 - 0.01, R - TH, R, -S, -0.2, r)
    box(G, f"hg_diag_{tag}_b", "metal", start, HG1 - 0.01, R - TH, R, 0.2, S, r)
    for i, (a, b) in enumerate(segs(start, HG1 - 0.01, slots)):
        box(G, f"hg_diag_{tag}_mid_{i}", "metal", a, b, R - TH, R, -0.2, 0.2, r)
# 배럴 너트 (핸드가드 뒤쪽 안쪽)
cyl(G, "barrel_nut", "pin", 17.9, 19.1, 0, 2.3)
# 앞마개: 총열만 지나가는 막힌 링 + 안쪽 단
cyl(G, "hg_front_cap", "pin", 4.12, 4.45, 0, 2.56)
cyl(G, "hg_front_collar", "metal", 4.02, 4.2, 0, 1.5)

# ================================================================ UPPER RECEIVER
G = "upper_receiver"
group(G, (0, 0, 25))
# 속이 빈 구조: 우측 벽에 배출구가 실제로 뚫려 있고 안쪽에 노리쇠가 들어 있음
PORT = (22.4, 26.0, -0.35, 0.55)          # L0, L1, H0, H1
box(G, "upper_wall_L", "metal", 19.1, 30.2, -1.2, 1.0, -1.15, -0.85)
box(G, "upper_wall_R_front", "metal", 19.1, PORT[0], -1.2, 1.0, 0.85, 1.15)
box(G, "upper_wall_R_rear", "metal", PORT[1], 30.2, -1.2, 1.0, 0.85, 1.15)
box(G, "upper_wall_R_above", "metal", PORT[0], PORT[1], PORT[3], 1.0, 0.85, 1.15)
box(G, "upper_wall_R_below", "metal", PORT[0], PORT[1], -1.2, PORT[2], 0.85, 1.15)
box(G, "upper_roof", "metal", 19.1, 30.2, 0.7, 1.0, -0.85, 0.85)
box(G, "upper_front_block", "metal", 19.1, 20.8, -1.2, 0.7, -0.85, 0.85)
box(G, "upper_inner_floor", "dark", 20.8, 30.2, -1.2, -1.1, -0.85, 0.85)
bw(G, "upper_shoulder", "metal", 19.1, 29.9, 1.0, 1.45, 1.9)
bw(G, "upper_rail_base", "metal", 19.1, 29.9, 1.45, 1.8, 1.3)
teeth("rail", "top_rail", 4.1, 29.85, 1.8, 2.1, 1.25)
box(G, "dust_cover_hinge", "pin", 22.2, 26.2, -0.55, -0.38, 1.15, 1.33)
# 노리쇠 뭉치 (뒤로 BOLT_TRAVEL 만큼 후퇴. 후퇴 시 완충관 안으로 들어가 가려짐)
BOLT_TRAVEL = 5.2
group("bolt", (0, 0, 21.4))
box("bolt", "bolt_carrier", "bolt", 21.4, 29.4, -0.55, 0.55, -0.62, 0.62)
cyl("bolt", "bolt_head", "bolt", 20.8, 21.4, 0, 0.72)
box("bolt", "bolt_gas_key", "bolt", 23.5, 26.5, 0.55, 0.66, -0.2, 0.2)
for i, L in enumerate((22.9, 23.25, 23.6)):   # 전진 보조 톱니
    box("bolt", f"bolt_serration_{i}", "dark", L, L + 0.15, -0.3, 0.3, 0.62, 0.64)
box("bolt", "bolt_cam_slot", "dark", 24.6, 25.5, 0.1, 0.4, 0.62, 0.64)
# 더스트 커버 (열린 상태로 모델링. 힌지(z축) 기준 180도 돌리면 배출구를 덮음)
group("dust_cover", (1.2, -0.45, 24.2))
box("dust_cover", "dust_cover_panel", "metal", 22.3, 26.1, -1.55, -0.45, 1.16, 1.25)
box("dust_cover", "dust_cover_latch", "pin", 23.9, 24.5, -1.5, -1.3, 1.25, 1.32)
box("dust_cover", "dust_cover_rib", "metal", 22.6, 25.8, -1.2, -0.75, 1.25, 1.29)
# 약실 안의 탄피 (평소에는 가려져 있음. 배출 애니메이션 / 파티클용 별도 부품)
group("casing", (0, 0, 20.8))
cyl("casing", "casing_body", "brass", 18.9, 20.72, 0, 0.5)
cyl("casing", "casing_neck", "brass", 18.3, 18.9, 0, 0.36)
cyl("casing", "casing_rim", "brass", 20.66, 20.77, 0, 0.53)
box(G, "brass_deflector", "metal", 26.25, 27.05, -0.4, 0.75, 1.15, 1.6)
box(G, "brass_deflector_ramp", "metal", 26.3, 26.9, -0.2, 0.55, 1.5, 1.72)
cyl(G, "forward_assist_tube", "metal", 27.2, 28.3, 0.45, 0.8, 1.35)
cyl(G, "forward_assist_btn", "pin", 28.3, 28.75, 0.45, 0.6, 1.35)
# 좌측 디테일
box(G, "upper_boss_L", "metal", 21.1, 21.95, 0.35, 1.1, -1.32, -1.15)
box(G, "upper_rib_L", "metal", 22.6, 29.0, 0.15, 0.3, -1.2, -1.15)
# 장전 손잡이
G = "charging_handle"
group(G, (0, 1.25, 30.3))
bw(G, "ch_stem", "pin", 29.9, 30.6, 1.0, 1.42, 1.0)
bw(G, "ch_bar", "pin", 30.1, 30.7, 0.98, 1.45, 2.7)
box(G, "ch_wing_L", "pin", 29.75, 30.72, 0.97, 1.46, -1.62, -1.3)
box(G, "ch_wing_R", "pin", 29.75, 30.72, 0.97, 1.46, 1.3, 1.62)
box(G, "ch_latch", "metal", 29.3, 30.15, 0.9, 1.3, -1.72, -1.5)

# ================================================================ LOWER RECEIVER
G = "lower_receiver"
group(G, (0, -2, 25))
bw(G, "lower_main", "metal", 19.4, 30.9, -3.0, -1.2, 2.2)
bw(G, "lower_rear_slope", "metal", 28.0, 30.9, -3.3, -3.0, 2.0)
bw(G, "buffer_tower", "metal", 30.2, 31.0, -1.2, 1.2, 2.2)
bw(G, "buffer_tower_top", "metal", 30.25, 31.0, 1.2, 1.4, 1.5)
bw(G, "magwell", "metal", 19.5, 24.2, -4.4, -1.22, 2.3)
bw(G, "magwell_flare", "metal", 19.4, 24.3, -4.45, -4.0, 2.5)
bw(G, "magwell_front_rib", "metal", 19.3, 19.55, -4.2, -1.4, 1.2)
bw(G, "magwell_inner", "dark", 19.8, 23.95, -4.47, -4.3, 1.6)
for sgn, side in ((-1, "L"), (1, "R")):
    lo, hi = sorted((sgn * 1.1, sgn * 1.17))
    pin(G, f"pivot_pin_{side}", "pin", 19.95, -1.65, 0.45, lo, hi)
    pin(G, f"takedown_pin_{side}", "pin", 29.5, -1.65, 0.45, lo, hi)
    pin(G, f"trigger_pin_{side}", "pin", 26.3, -2.35, 0.22, lo, sgn * 1.13 if sgn > 0 else hi)
    pin(G, f"hammer_pin_{side}", "pin", 27.2, -1.9, 0.22, lo, sgn * 1.13 if sgn > 0 else hi)
    # 조정간 (양손잡이)
    lo2, hi2 = sorted((sgn * 1.1, sgn * 1.3))
    pin("selector", f"selector_axis_{side}", "pin", 28.3, -2.15, 0.62, lo2, hi2)
    lo3, hi3 = sorted((sgn * 1.2, sgn * 1.42))
    box("selector", f"selector_lever_{side}", "pin", 27.25, 28.45, -2.3, -2.0, lo3, hi3)
    # 조정간 표시 (안전=흰색, 단발/연발=빨강)
    lo4, hi4 = sorted((sgn * 1.1, sgn * 1.125))
    box(G, f"mark_safe_{side}", "white", 27.0, 27.3, -2.3, -2.0, lo4, hi4)
    box(G, f"mark_semi_{side}", "red", 28.15, 28.45, -1.55, -1.3, lo4, hi4)
    box(G, f"mark_auto_{side}", "red", 29.0, 29.3, -2.3, -2.0, lo4, hi4)
group("selector", (0, -2.15, 28.3))
# 노리쇠 멈치 (좌)
box(G, "bolt_catch_body", "pin", 23.75, 24.5, -2.5, -0.9, -1.3, -1.1)
box(G, "bolt_catch_paddle", "pin", 23.6, 24.65, -1.5, -0.55, -1.45, -1.25)
box(G, "bolt_catch_lower", "pin", 23.7, 24.55, -2.9, -2.3, -1.4, -1.25)
# 탄창 멈치 (우)
box(G, "mag_release", "pin", 24.6, 25.4, -2.6, -1.9, 1.1, 1.36)
box(G, "mag_release_fence", "metal", 24.4, 25.6, -2.8, -2.6, 1.1, 1.3)
# HK 로고 / 각인 자리 (좌측 매그웰)
# 방아쇠울
bw(G, "trigger_guard_bar", "metal", 24.2, 28.4, -5.3, -5.05, 0.8)
bw(G, "trigger_guard_front", "metal", 24.22, 24.5, -5.28, -4.4, 0.78)
bw(G, "trigger_guard_rear", "metal", 28.1, 28.38, -5.28, -3.1, 0.78)
G = "trigger"
group(G, (0, -3.0, 26.6))
bw(G, "trigger_upper", "pin", 26.4, 26.75, -4.2, -2.95, 0.34, ("x", 12, (0, -3.0, 26.6)))
bw(G, "trigger_tip", "pin", 26.4, 26.72, -4.75, -4.1, 0.3, ("x", 32, (0, -4.15, 26.55)))

# ================================================================ PISTOL GRIP
G = "grip"
group(G, (0, -3.2, 29.6))
bw(G, "grip_collar", "polymer", 28.2, 30.85, -3.75, -3.2, 1.7)
bw(G, "grip_beavertail", "polymer", 30.5, 31.5, -3.6, -3.1, 1.3)
rb = ("x", -15, (0, -3.3, 29.7))
rk = ("x", -19, (0, -3.3, 30.9))
bw(G, "grip_main", "polymer", 28.4, 30.9, -9.3, -3.3, 1.5, rb)
bw(G, "grip_backstrap", "polymer", 29.9, 30.95, -9.25, -3.4, 1.4, rk)
bw(G, "grip_stipple", "grip", 28.9, 30.6, -8.7, -4.5, 1.64, rb)
bw(G, "grip_stipple_back", "grip", 30.3, 31.0, -8.6, -4.8, 1.2, rk)
for i in range(3):   # 손가락 홈
    bw(G, f"grip_finger_{i}", "polymer", 28.22, 28.6, -6.3 - i * 1.05, -5.6 - i * 1.05, 1.3, rb)
bw(G, "grip_cap", "polymer", 28.3, 31.3, -9.6, -9.25, 1.66, rb)

# ================================================================ MAGAZINE
G = "magazine"
group(G, (0, -4.4, 21.9))
bw(G, "mag_top", "polymer", 19.9, 23.9, -4.6, -1.9, 1.3)
bw(G, "mag_follower", "bolt", 20.3, 23.5, -1.9, -1.75, 0.9)
rm = ("x", 10, (0, -4.4, 21.9))
bw(G, "mag_body", "polymer", 19.8, 23.95, -11.6, -4.3, 1.35, rm)
for i in range(7):   # 전면 미끄럼 방지 리브 (앞면과 같은 선에서 끝남)
    bw(G, f"mag_rib_{i}", "polymer", 19.78, 21.0, -6.0 - i * 0.55, -5.82 - i * 0.55, 1.47, rm)
bw(G, "mag_rib_rail", "polymer", 21.0, 21.18, -9.6, -5.7, 1.47, rm)
bw(G, "mag_window", "dark", 22.9, 23.3, -9.2, -5.6, 1.39, rm)          # 잔탄 확인창
bw(G, "mag_window_frame", "polymer", 22.75, 23.45, -9.35, -5.45, 1.37, rm)
bw(G, "mag_mark_white", "white", 21.9, 23.3, -10.55, -10.3, 1.38, rm)
bw(G, "mag_mark_white2", "white", 21.9, 22.15, -10.3, -9.75, 1.38, rm)
bw(G, "mag_mark_red", "red", 22.45, 22.95, -10.15, -9.95, 1.38, rm)
bw(G, "mag_base_band", "polymer", 19.75, 24.0, -11.58, -11.15, 1.45, rm)
bw(G, "mag_floorplate", "polymer", 19.6, 24.15, -11.95, -11.55, 1.6, rm)
bw(G, "mag_floor_bottom", "polymer", 19.9, 23.85, -12.08, -11.95, 1.3, rm)

# ================================================================ BUFFER TUBE
G = "buffer_tube"
group(G, (0, 0, 31))
cyl(G, "buffer_tube", "metal", 30.9, 36.0, 0, 1.7)
cyl(G, "castle_nut", "pin", 31.15, 31.75, 0, 2.05)
bw(G, "end_plate", "pin", 31.0, 31.15, -1.5, 1.05, 2.3)

# ================================================================ STOCK
G = "stock"
group(G, (0, 0, 33))
bw(G, "stock_body", "polymer", 32.8, 43.2, -1.5, 1.0, 2.2)
bw(G, "stock_cheek", "polymer", 32.8, 43.2, 1.0, 1.22, 1.8)
bw(G, "stock_cheek_top", "polymer", 33.0, 43.2, 1.22, 1.36, 1.2)
bw(G, "stock_front_collar", "polymer", 32.6, 33.2, -1.3, 1.1, 2.4)
bw(G, "stock_latch_housing", "polymer", 33.0, 35.6, -2.2, -1.5, 1.6)
bw(G, "stock_lever", "pin", 33.3, 35.0, -2.55, -2.2, 1.0)
bw(G, "stock_groove", "dark", 34.0, 42.6, -0.25, -0.12, 2.23)
# 대각 스트럿 + 리브
ang = math.degrees(math.atan2(4.2, 7.7))
rs = ("x", ang, (0, -2.2, 35.5))
bw(G, "stock_strut", "polymer", 35.5, 44.27, -2.2, -1.2, 1.9, rs)
for i in range(9):
    bw(G, f"stock_strut_rib_{i}", "polymer", 36.0 + i * 0.48, 36.22 + i * 0.48, -2.12, -1.3, 2.06, rs)
# 오목한 삼각 패널 (계단식 채움)
slope = 4.2 / 7.7
c = 35.6
i = 0
while c < 43.25:
    c1 = min(c + 0.8, 43.25)
    bw(G, f"stock_web_{i}", "polymer", c, c1, -2.2 - (c1 - 35.5) * slope + 0.25, -1.5, 1.3)
    c, i = c1, i + 1
bw(G, "stock_sling_slot", "dark", 39.2, 41.5, -2.0, -1.68, 1.34)
bw(G, "stock_rear_post", "polymer", 42.3, 43.3, -6.0, -1.4, 1.86)
for sgn, side in ((-1, "L"), (1, "R")):
    lo, hi = sorted((sgn * 1.1, sgn * 1.13))
    pin(G, f"stock_qd_{side}", "dark", 34.3, -0.85, 0.55, lo, hi)
# 버트 패드
bw(G, "butt_pad", "rubber", 43.2, 44.0, -6.45, 1.3, 2.3)
bw(G, "butt_pad_toe", "rubber", 43.0, 43.9, -6.65, -6.45, 2.0)
for i in range(15):
    bw(G, f"butt_rib_{i}", "rubber", 44.0, 44.1, -6.2 + i * 0.5, -5.95 + i * 0.5, 1.9)

# ================================================================ SIGHTS
G = "front_sight"
group(G, (0, 2.9, 5.25))
bw(G, "fs_base", "pin", 4.15, 6.4, 2.1, 2.62, 1.35)
bw(G, "fs_clamp", "pin", 4.6, 5.9, 1.75, 2.13, 1.5)
pin(G, "fs_clamp_screw", "metal", 5.25, 1.95, 0.3, -0.9, -0.75)
# HK 식 가늠쇠: 위가 트인 뿔 모양 고리(보호 귀) + 가운데 가는 기둥. 고리 중심 = 조준점.
SIGHT_H = 3.6                       # 조준선 높이 (가늠자 구멍 중심과 같음)
bw(G, "fs_tower", "pin", 4.85, 5.65, 2.62, 2.86, 1.3)
bw(G, "fs_tower_top", "pin", 4.95, 5.55, 2.86, 3.0, 0.8)
cyl(G, "fs_screw", "metal", 6.36, 6.46, 2.38, 0.34)
RING_R = 0.9
for i, a_deg in enumerate((45, 75, 105, 135, 165, -165, -135, -105, -75, -45)):   # 위쪽 60도는 비움
    th = 0.15 + 0.19 * (abs(a_deg) - 45) / 120          # 끝은 얇고 아래로 갈수록 두껍게
    half = (RING_R - th / 2) * math.tan(math.radians(15)) + 0.03
    box(G, f"fs_ring_{i}", "pin", 5.0 + 0.004 * (i % 3), 5.5 - 0.004 * (i % 3), SIGHT_H + RING_R - th, SIGHT_H + RING_R,
        -half, half, ("z", a_deg, (0, SIGHT_H, 5.25)))
bw(G, "fs_post_base", "pin", 5.14, 5.36, 2.7, 3.15, 0.24)
bw(G, "fs_post", "pin", 5.19, 5.31, 3.15, SIGHT_H, 0.12)
G = "rear_sight"
group(G, (0, 2.9, 27.55))
bw(G, "rs_base", "pin", 26.4, 29.5, 2.1, 2.7, 1.4)
bw(G, "rs_clamp", "pin", 27.0, 28.9, 1.75, 2.13, 1.55)
bw(G, "rs_lever", "pin", 28.2, 29.4, 2.7, 2.9, 1.0)
bw(G, "rs_lever_mark", "white", 28.5, 29.1, 2.9, 2.92, 0.2)
# 가늠자 모양. HK416_REAR 환경변수로 다른 후보를 골라 미리보기를 만들 수 있다 (preview_sights.py).
REAR_SIGHT = os.environ.get("HK416_REAR", "u_notch")
DRUM_H, DRUM_D = 3.25, 1.1          # 드럼 축 높이, 지름 (윗면 = 3.8)
NOTCH_H = SIGHT_H - 0.18            # 홈 바닥. 가늠쇠 기둥 끝(조준선)이 홈 바닥 바로 위에 온다
NOTCH_W = 0.2                       # 홈 반폭
RS0, RS1 = 27.4, 27.7               # 가늠자 판의 앞뒤 위치


def _v_notch(length, top):
    """가운데에서 양옆으로 올라가는 V 경사면 두 장"""
    ang = math.degrees(math.atan2(top - NOTCH_H, NOTCH_W))
    for sgn, side in ((-1, "L"), (1, "R")):
        xa, xb = sorted((sgn * 0.0, sgn * length))
        e = 0.004 if sgn > 0 else 0.0
        box(G, f"rs_notch_{side}", "pin", RS0 - 0.1 + e, RS1 + 0.1 - e, NOTCH_H - 0.3, NOTCH_H, xa, xb,
            ("z", sgn * ang, (0, NOTCH_H, 27.55)))


if REAR_SIGHT == "drum":            # HK 드럼식: 가로로 누운 드럼 가운데에 V 홈, 양옆에 보호 날개
    pin(G, "rs_drum_L", "pin", 27.55, DRUM_H, DRUM_D, -0.5, -NOTCH_W)
    pin(G, "rs_drum_R", "pin", 27.55, DRUM_H, DRUM_D, NOTCH_W, 0.5)
    bw(G, "rs_drum_core", "pin", 27.2, 27.9, 2.75, NOTCH_H - 0.04, 2 * NOTCH_W + 0.02)
    pin(G, "rs_windage_knob", "pin", 27.55, DRUM_H, 0.4, 0.66, 0.8)
    _v_notch(0.36, DRUM_H + DRUM_D / 2)
    for sgn, side in ((-1, "L"), (1, "R")):
        xa, xb = sorted((sgn * 0.54, sgn * 0.66))
        box(G, f"rs_guard_{side}", "pin", 27.05, 28.05, 2.7, 3.85, xa, xb)
        xa, xb = sorted((sgn * 0.55, sgn * 0.65))
        box(G, f"rs_guard_top_{side}", "pin", 27.2, 27.9, 3.85, 4.0, xa, xb)
elif REAR_SIGHT == "u_notch":       # 낮은 판에 바닥이 둥근 U 홈
    u_r = 0.24                                  # 홈 반폭 = 바닥 둥근 부분의 반지름
    u_top = SIGHT_H + 0.25                      # 판 윗면
    u_cy = NOTCH_H + u_r                        # 둥근 바닥의 중심 높이
    for sgn, side in ((-1, "L"), (1, "R")):
        xa, xb = sorted((sgn * u_r, sgn * 0.62))
        box(G, f"rs_blade_{side}", "pin", RS0, RS1, 2.7, u_top - 0.12, xa, xb)
        xa, xb = sorted((sgn * u_r, sgn * 0.5))  # 바깥 위 모서리를 한 단 깎음
        box(G, f"rs_blade_top_{side}", "pin", RS0 + 0.004, RS1 - 0.004, u_top - 0.12, u_top, xa, xb)
        # 홈 바닥 모서리를 45도 면으로 채워 둥글게
        half = u_r * K + 0.02
        box(G, f"rs_u_fillet_{side}", "pin", RS0 + 0.012, RS1 - 0.012, u_cy - u_r - 0.25, u_cy - u_r, -half, half,
            ("z", sgn * 45, (0, u_cy, 27.55)))
    bw(G, "rs_blade_mid", "pin", RS0 + 0.008, RS1 - 0.008, 2.7, NOTCH_H, 2 * u_r + 0.02)
elif REAR_SIGHT == "window":        # 얇은 테두리의 큰 네모 창
    for sgn, side in ((-1, "L"), (1, "R")):
        xa, xb = sorted((sgn * 0.56, sgn * 0.65))
        box(G, f"rs_post_{side}", "pin", RS0 + 0.05, RS1 - 0.05, 2.7, 4.5, xa, xb)
    bw(G, "rs_window_top", "pin", RS0 + 0.06, RS1 - 0.06, 4.4, 4.49, 1.28)
    bw(G, "rs_window_bottom", "pin", RS0 + 0.06, RS1 - 0.06, 2.71, 2.95, 1.28)
elif REAR_SIGHT == "ring":          # 가는 기둥 위의 작은 고리
    RR, RT = 0.62, 0.09
    for i in range(16):
        half = (RR - RT / 2) * math.tan(math.radians(11.25)) + 0.012
        box(G, f"rs_ring_{i}", "pin", 27.47 + 0.004 * (i % 3), 27.63 - 0.004 * (i % 3), SIGHT_H + RR - RT,
            SIGHT_H + RR, -half, half, ("z", i * 22.5, (0, SIGHT_H, 27.55)))
    bw(G, "rs_ring_stem", "pin", 27.45, 27.65, 2.7, SIGHT_H - RR + 0.03, 0.3)
elif REAR_SIGHT == "nubs":          # 조준선 아래의 낮은 돌기 두 개
    box(G, "rs_nub_L", "pin", 27.45, 27.65, 2.7, SIGHT_H - 0.2, -0.42, -0.3)
    box(G, "rs_nub_R", "pin", 27.45, 27.65, 2.7, SIGHT_H - 0.2, 0.3, 0.42)
elif REAR_SIGHT == "ears":          # 양쪽 귀 + 가운데 V 홈 (위가 트임)
    bw(G, "rs_body", "pin", RS0 - 0.05, RS1 + 0.05, 2.7, NOTCH_H - 0.05, 1.3)
    _v_notch(0.5, NOTCH_H + 0.2)
    for sgn, side in ((-1, "L"), (1, "R")):
        xa, xb = sorted((sgn * 0.48, sgn * 0.67))
        box(G, f"rs_ear_{side}", "pin", RS0 - 0.04, RS1 + 0.04, NOTCH_H - 0.1, 4.25, xa, xb)
        xa, xb = sorted((sgn * 0.51, sgn * 0.64))
        box(G, f"rs_ear_top_{side}", "pin", RS0, RS1, 4.25, 4.38, xa, xb)
else:
    raise SystemExit(f"unknown HK416_REAR: {REAR_SIGHT}")

# ================================================================ HAND REFERENCES
# 텍스처 없는 팔 메시. 플레이어 팔(4x12x4 px)을 비율 그대로 ARM_PX 배율로 놓은 것. 손끝이 낮은 L 쪽.
# 회전은 [x, y, z] 도 단위이고 x -> y -> z 순서로 적용된다 (블록벤치와 동일).
# 회전이 0 이면 팔은 손에서 개머리판 쪽(+L)으로 수평하게 뻗는다.
#   x +: 어깨 쪽이 아래로,  y -: 어깨 쪽이 왼쪽으로,  y +: 오른쪽으로
# 어깨 쪽 끝이 1인칭 화면 밖으로 나가도록 카메라 아래쪽을 향하게 기울여 둔다.
ARM_PX = 2.0
AW, AL = 4 * ARM_PX, 12 * ARM_PX
HANDS = {
    # name: (손 중심 (x, H, L), 회전 [x, y, z])
    "ref_hand_right": ((0.3, -7.0, 30.3), (25, 10, 0)),     # 권총 손잡이
    "ref_hand_left":  ((-1.5, -5.0, 11.5), (24, -50, 0)),   # 핸드가드 아래
}
# 1인칭에서 모델 display 한계(±5)를 넘어 추가로 옮기는 양 (블록 단위, 오른손 기준. -x = 왼쪽)
FIRSTPERSON_OFFSET = [-0.1, 0.0, 0.0]
for hname, ((hx, hH, hL), hrot) in HANDS.items():
    group(hname, (hx, hH, hL))
    box(hname, hname + "_arm", "ref", hL - AW / 2, hL - AW / 2 + AL, hH - AW / 2, hH + AW / 2,
        hx - AW / 2, hx + AW / 2, ("xyz", hrot, (hx, hH, hL)))

# 모델 본체와 분리해서 내보내는 움직이는 부품
PARTS = ["bolt", "dust_cover", "charging_handle", "magazine", "trigger", "selector", "casing"]
HIDDEN_PARTS = {"casing"}                   # 1인칭에서만 그리고, 평소에는 게임 코드가 숨긴다
FLASH_SIZE = 16.0                           # 총구 화염 평면의 한 변 (모델 단위)
FLASH_TEX = 16
CASING_SLOTS = 4                            # 동시에 날아가는 탄피 수
# 1인칭 합성 모델의 레이어 순서 (게임 코드가 이 순서로 부품을 찾는다)
FP_LAYERS = (["body"] + [p for p in PARTS if p not in HIDDEN_PARTS]
             + ["casing"] * CASING_SLOTS + ["muzzle_flash"])


# ---------------------------------------------------------------- output
def write_bbmodel(tex_img):
    buf = io.BytesIO()
    tex_img.save(buf, "PNG")
    b64 = base64.b64encode(buf.getvalue()).decode()
    order = ["barrel", "flash_hider", "handguard", "rail", "upper_receiver", "bolt", "dust_cover", "casing",
             "charging_handle", "lower_receiver", "selector", "trigger", "grip", "magazine", "buffer_tube",
             "stock", "front_sight", "rear_sight", "ref_hand_right", "ref_hand_left"]
    assert set(order) == set(groups), set(groups) ^ set(order)
    children = [{
        "name": n, "origin": group_pivot[n], "color": i % 8, "uuid": _uid(), "export": not n.startswith("ref_"),
        "mirror_uv": False, "isOpen": False, "locked": False, "visibility": True, "autouv": 0,
        "children": groups[n],
    } for i, n in enumerate(order)]
    outliner = [{
        "name": "hk416", "origin": [8, 10, 8], "color": 0, "uuid": _uid(), "export": True,
        "mirror_uv": False, "isOpen": True, "locked": False, "visibility": True, "autouv": 0,
        "children": children,
    }]
    model = {
        "meta": {"format_version": "4.10", "model_format": "java_block", "box_uv": False},
        "name": "hk416", "parent": "", "ambientocclusion": True, "front_gui_light": False,
        "visible_box": [1, 1, 0], "variable_placeholders": "", "variable_placeholder_buttons": [],
        "unhandled_root_fields": {},
        "resolution": {"width": TEX, "height": TEX},
        "elements": [{k: ({d: {a: b for a, b in fc.items() if not a.startswith("_")} for d, fc in v.items()}
                           if k == "faces" else v)
                      for k, v in e.items() if not k.startswith("_")} for e in elements],
        "outliner": outliner,
        "textures": [{
            "path": "", "name": "hk416.png", "folder": "item", "namespace": "ballistic", "id": "0",
            "width": TEX, "height": TEX, "uv_width": TEX, "uv_height": TEX, "particle": True,
            "use_as_default": False, "layers_enabled": False, "sync_to_project": "",
            "render_mode": "default", "render_sides": "auto", "frame_time": 1,
            "frame_order_type": "loop", "frame_order": "", "frame_interpolate": False,
            "visible": True, "internal": True, "saved": False, "uuid": _uid(),
            "relative_path": "hk416.png", "source": "data:image/png;base64," + b64,
        }],
        "display": {
            "thirdperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 0, -2.5], "scale": [0.6, 0.6, 0.6]},
            "thirdperson_lefthand": {"rotation": [0, 0, 0], "translation": [0, 0, -2.5], "scale": [0.6, 0.6, 0.6]},
            "firstperson_righthand": {"rotation": [0, 0, 0], "translation": [-4.1, 3.25, -2], "scale": [0.7, 0.7, 0.7]},
            "firstperson_lefthand": {"rotation": [0, 0, 0], "translation": [-4.1, 3.25, -2], "scale": [0.7, 0.7, 0.7]},
            "ground": {"rotation": [0, 0, 90], "translation": [0, 2, 0], "scale": [0.45, 0.45, 0.45]},
            # 인벤토리 칸에 꽉 차게 대각선으로 놓는다. 값은 gui_fit.py 가 모델 크기에서 계산한 것 (모델을 바꾸면 python gui_fit.py 로 다시 계산)
            "gui": {"rotation": [118.919, 48.347, -91.257], "translation": [-0.714, 0.377, 0], "scale": [0.4544, 0.4544, 0.4544]},
            "head": {"translation": [0, 8, 0], "scale": [0.6, 0.6, 0.6]},
            "fixed": {"rotation": [0, 90, 0], "translation": [0, 1, 0], "scale": [0.5, 0.5, 0.5]},
        },
    }
    with open(os.path.join(HERE, "hk416.bbmodel"), "w", encoding="utf-8") as f:
        json.dump(model, f, separators=(",", ":"))
    tex_img.save(os.path.join(HERE, "hk416.png"))
    write_java_model(model["display"], tex_img)


def flash_texture():
    """총구 화염: 네 갈래 긴 불꽃 + 대각선 짧은 불꽃의 별 모양. 가운데는 희고 바깥으로 노랑, 주황."""
    n = FLASH_TEX
    img = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    px = img.load()
    for y in range(n):
        for x in range(n):
            dx, dy = (x + 0.5) / n * 2 - 1, (y + 0.5) / n * 2 - 1
            r, a = math.hypot(dx, dy), math.atan2(dy, dx)
            edge = 0.26 + max(0.72 * abs(math.cos(2 * a)) ** 7, 0.34 * abs(math.sin(2 * a)) ** 7)
            t = r / edge
            if t >= 1:
                continue
            px[x, y] = ((255, 252, 232, 255) if t < 0.36 else (255, 222, 104, 255) if t < 0.7
                        else (255, 150, 42, 255))
    return img


def write_java_model(display, tex_img):
    """모드 리소스로 내보내기. 본체 + 움직이는 부품별 모델 + 합성 아이템 정의 + 기준점 데이터."""
    res = os.path.join(HERE, "..", "src", "main", "resources", "assets", "ballistic")
    if not os.path.isdir(res):
        return
    k = 16 / TEX

    def model_of(pred):
        els = []
        for e in elements:
            if e["_mat"] == "ref" or not pred(e["_group"]):
                continue
            je = {"name": e["name"], "from": e["from"], "to": e["to"]}
            for i, axis in enumerate("xyz"):
                if e["rotation"][i]:
                    je["rotation"] = {"angle": round(e["rotation"][i], 4), "axis": axis, "origin": e["origin"]}
            if e["light_emission"]:
                je["light_emission"] = e["light_emission"]
            je["faces"] = {d: {"uv": [round(v * k, 4) for v in fc["uv"]], "texture": "#0"}
                           for d, fc in e["faces"].items()}
            els.append(je)
        return {"textures": {"0": "ballistic:item/hk416", "particle": "ballistic:item/hk416"},
                "elements": els, "display": display}

    def dump(obj, *path, indent=None):
        full = os.path.join(res, *path)
        os.makedirs(os.path.dirname(full), exist_ok=True)
        with open(full, "w", encoding="utf-8") as f:
            json.dump(obj, f, indent=indent, separators=None if indent else (",", ":"))

    # 기계식 조준기는 따로 내보낸다: 조준기 파츠를 달면 숨긴다
    irons = ("front_sight", "rear_sight")
    dump(model_of(lambda g: g not in PARTS and g not in irons), "models", "item", "hk416.json")
    dump(model_of(lambda g: g in irons), "models", "item", "hk416_iron_sights.json")
    for part in PARTS:
        dump(model_of(lambda g, part=part: g == part), "models", "item", f"hk416_{part}.json")
    def composite(names):
        # 맨 뒤의 기계식 조준기 레이어는 조준기 파츠(ballistic:sight)가 없을 때만 그린다.
        # 게임 코드가 앞쪽 레이어를 순서로 찾으므로, 있다가 없어지는 레이어는 반드시 맨 뒤에 둔다
        return {"type": "minecraft:composite", "models": [
            {"type": "minecraft:model", "model": "ballistic:item/hk416" + ("" if n == "body" else "_" + n)}
            for n in names] + [{
                "type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:sight",
                "on_true": {"type": "minecraft:empty"},
                "on_false": {"type": "minecraft:model", "model": "ballistic:item/hk416_iron_sights"}}]}

    # 총구 화염: 총구 바로 앞에 총열과 수직으로 세운 2D 텍스처 한 장 (자체 발광, 양면)
    flash_texture().save(os.path.join(res, "textures", "item", "hk416_flash.png"))
    flash_texture().save(os.path.join(HERE, "hk416_flash.png"))
    c, hs = P(0, 0, -0.15), FLASH_SIZE / 2
    dump({"textures": {"0": "ballistic:item/hk416_flash", "particle": "ballistic:item/hk416_flash"},
          "elements": [{"name": "flash", "from": [c[0] - hs, c[1] - hs, c[2]], "to": [c[0] + hs, c[1] + hs, c[2]],
                        "light_emission": 15,
                        "faces": {"north": {"uv": [0, 0, 16, 16], "texture": "#0"},
                                  "south": {"uv": [16, 0, 0, 16], "texture": "#0"}}}],
          "display": display}, "models", "item", "hk416_muzzle_flash.json")

    # 1인칭에서만 탄피·총구 화염 레이어를 넣는다 (다른 화면에서는 숨길 코드가 없으므로)
    dump({"model": {
        "type": "minecraft:select", "property": "minecraft:display_context",
        "cases": [{"when": ["firstperson_righthand", "firstperson_lefthand"], "model": composite(FP_LAYERS)}],
        "fallback": composite(["body"] + [p for p in PARTS if p not in HIDDEN_PARTS])}},
        "items", "hk416.json", indent="\t")
    tex_img.save(os.path.join(res, "textures", "item", "hk416.png"))

    refs = {
        "_comment": "좌표는 모델 단위(1/16 블록), 블록벤치 좌표계. 총구는 -Z, 오른쪽은 +X.",
        "display": {k: display[k] for k in ("firstperson_righthand", "firstperson_lefthand")},
        "firstperson_offset": FIRSTPERSON_OFFSET,
        # 정조준: sight_point(가늠자 구멍 중심)가 화면 정중앙, 눈앞 eye_distance(블록) 거리에 오도록 총을 옮긴다
        "aim": {"sight_point": P(0, SIGHT_H, 27.55), "eye_distance": 0.3, "fov_scale": 0.8},
        # 파츠 장착 지점: 자리 이름 -> 파츠의 mount 점이 놓이는 곳 (조준기는 윗레일 윗면)
        # 손잡이는 핸드가드 아랫레일 아랫면, 탄창은 탄창 삽입구 (탄창 모델의 윗면 가운데가 오는 곳)
        "mounts": {"sight": P(0, 2.1, 21.8), "grip": P(0, -1.95, 10.5), "magazine": [8, 5.6, 7.9],
                   "muzzle": [8, 10, -12.4],       # 총구 파츠는 소염기 밑동에서 시작해 소염기를 덮는다
                   "stock": [8, 10, 17.75]},       # 개머리판 파츠는 완충관의 고정 너트 바로 뒤, 관의 축에서 시작한다
        # 장착 지점의 기울기 (도, x·y·z). 탄창 삽입구는 10도 기울어 있어서 곧게 만든 탄창 파츠가 그만큼 돌아서 꽂힌다
        "mount_rotations": {"magazine": [10, 0, 0]},
        "muzzle": P(0, 0, 0),
        "ejection_port": {"position": P(1.15, 0.1, 24.2), "direction": [1.0, 0.35, 0.25]},
        # 사격 애니메이션: 1인칭 레이어 순서, 노리쇠 후퇴 거리, 탄피가 튀어나오는 위치
        "anim": {"layers": FP_LAYERS, "bolt_travel": BOLT_TRAVEL, "muzzle": P(0, 0, 0),
                 "casing_center": P(0, 0, 19.5), "eject_position": P(0.7, 0.1, 24.2)},
        "parts": {
            "bolt": {"model": "ballistic:item/hk416_bolt", "pivot": group_pivot["bolt"],
                     "slide_axis": [0, 0, 1], "travel": BOLT_TRAVEL},
            "charging_handle": {"model": "ballistic:item/hk416_charging_handle",
                                "pivot": group_pivot["charging_handle"], "slide_axis": [0, 0, 1], "travel": 4.0},
            "dust_cover": {"model": "ballistic:item/hk416_dust_cover", "pivot": group_pivot["dust_cover"],
                           "hinge_axis": [0, 0, 1], "open_angle": 0, "closed_angle": 180},
            "magazine": {"model": "ballistic:item/hk416_magazine", "pivot": group_pivot["magazine"]},
            "trigger": {"model": "ballistic:item/hk416_trigger", "pivot": group_pivot["trigger"],
                        "hinge_axis": [1, 0, 0], "pull_angle": -12},
            "selector": {"model": "ballistic:item/hk416_selector", "pivot": group_pivot["selector"],
                         "hinge_axis": [1, 0, 0]},
            "casing": {"model": "ballistic:item/hk416_casing", "pivot": group_pivot["casing"]},
        },
        "hands": {
            n.replace("ref_hand_", ""): {
                "arm_pixel_scale": ARM_PX,
                "hand_center": P(*c),
                "rotation": list(rot),
                "box": next({"from": e["from"], "to": e["to"]} for e in elements if e["_group"] == n),
            } for n, (c, rot) in HANDS.items()
        },
    }
    dump(refs, "gun", "hk416.json", indent="\t")
    with open(os.path.join(HERE, "hk416_refs.json"), "w", encoding="utf-8") as f:
        json.dump(refs, f, indent="\t", ensure_ascii=False)


# ---------------------------------------------------------------- preview renderer (검증용)
def _rot(p, axis, deg, o):
    a = math.radians(deg)
    c, s = math.cos(a), math.sin(a)
    x, y, z = (p[i] - o[i] for i in range(3))
    if axis == 0:
        y, z = y * c - z * s, y * s + z * c
    elif axis == 1:
        x, z = x * c + z * s, -x * s + z * c
    else:
        x, y = x * c - y * s, x * s + y * c
    return (x + o[0], y + o[1], z + o[2])


# 면별 모서리 (바깥에서 봤을 때 TL, TR, BR, BL). 꼭짓점 번호 = x*4 + y*2 + z
FACE_CORNERS = {
    "north": (6, 2, 0, 4), "south": (3, 7, 5, 1), "west": (2, 3, 1, 0),
    "east": (7, 6, 4, 5), "up": (2, 6, 7, 3), "down": (1, 5, 4, 0),
}


def render(path, yaw, pitch, scale=30, hide=(), shift=None, tex=None):
    polys = []
    for e in elements:
        if e["_group"] in hide or e["_group"] == "muzzle_flash":
            continue
        f, t = e["from"], e["to"]
        cs = [(x, y, z) for x in (f[0], t[0]) for y in (f[1], t[1]) for z in (f[2], t[2])]
        for ax in range(3):
            if e["rotation"][ax]:
                cs = [_rot(p, ax, e["rotation"][ax], e["origin"]) for p in cs]
        if shift and e["_group"] in shift:
            cs = [(p[0], p[1], p[2] + shift[e["_group"]]) for p in cs]
        cs = [_rot(p, 1, yaw, (8, 8, 8)) for p in cs]
        cs = [_rot(p, 2, pitch, (8, 8, 8)) for p in cs]   # 카메라는 -X 에서 +X 를 봄
        cen = [sum(p[i] for p in cs) / 8 for i in range(3)]
        for d, idx in FACE_CORNERS.items():
            q = [cs[i] for i in idx]
            fc = [sum(p[i] for p in q) / 4 for i in range(3)]
            n = [fc[i] - cen[i] for i in range(3)]
            ln = math.sqrt(sum(v * v for v in n)) or 1
            n = [v / ln for v in n]
            if n[0] >= -1e-6:
                continue
            sh = 0.8 + 0.75 * max(0, -n[0] * 0.5 + n[1] * 0.8 - n[2] * 0.3)
            uv = e["faces"][d]["uv"] if e["_mat"] != "ref" else None
            polys.append((fc[0], [(p[2], p[1]) for p in q], sh, uv, MATS[e["_mat"]]))
    polys.sort(key=lambda p: -p[0])
    us = [u for _, q, *_ in polys for u, _ in q]
    vs = [v for _, q, *_ in polys for _, v in q]
    u0, v1 = min(us) - 1, max(vs) + 1
    W, Hh = int((max(us) - u0 + 1) * scale), int((v1 - min(vs) + 1) * scale)
    img = Image.new("RGB", (W, Hh), (235, 236, 240))
    d = ImageDraw.Draw(img)
    for _, q, sh, uv, col in polys:
        pts = [((u - u0) * scale, (v1 - v) * scale) for u, v in q]
        if tex is None or uv is None:
            d.polygon(pts, fill=tuple(min(255, int(c * sh)) for c in col))
            continue
        bx0, by0 = int(min(p[0] for p in pts)), int(min(p[1] for p in pts))
        bx1, by1 = int(max(p[0] for p in pts)) + 1, int(max(p[1] for p in pts)) + 1
        (ax, ay), (bx, by), _, (cx, cy) = pts          # TL, TR, BR, BL
        e1, e2 = (bx - ax, by - ay), (cx - ax, cy - ay)
        det = e1[0] * e2[1] - e1[1] * e2[0]
        if abs(det) < 1e-6:
            continue
        w, h = uv[2] - uv[0], uv[3] - uv[1]
        # 출력 픽셀 -> 텍스처 좌표 (아핀 역변환)
        a, b = e2[1] / det * w, -e2[0] / det * w
        c_, d_ = -e1[1] / det * h, e1[0] / det * h
        ox, oy = bx0 - ax, by0 - ay
        coeff = (a, b, a * ox + b * oy + uv[0], c_, d_, c_ * ox + d_ * oy + uv[1])
        patch = tex.transform((bx1 - bx0, by1 - by0), Image.AFFINE, coeff, Image.NEAREST).convert("RGB")
        patch = patch.point(lambda v, sh=sh: min(255, int(v * sh)))
        mask = Image.new("L", patch.size, 0)
        ImageDraw.Draw(mask).polygon([(x - bx0, y - by0) for x, y in pts], fill=255)
        img.paste(patch, (bx0, by0), mask)
    img.save(path)


if __name__ == "__main__":
    tex = build_atlas()
    print("atlas", TEX)
    write_bbmodel(tex)
    refs_g = tuple(HANDS)
    render(os.path.join(HERE, "hk416_preview_side.png"), 0, 0, hide=refs_g, tex=tex)
    render(os.path.join(HERE, "hk416_preview_iso.png"), -35, -22, hide=refs_g, tex=tex)
    render(os.path.join(HERE, "hk416_preview_right.png"), 180 + 30, 18, hide=refs_g, tex=tex)
    render(os.path.join(HERE, "hk416_preview_right_bolt_back.png"), 180 + 30, 18, hide=refs_g, tex=tex,
           shift={"bolt": BOLT_TRAVEL, "casing": 4.5})
    render(os.path.join(HERE, "hk416_preview_hands.png"), -35, -22)
    lo = [min(min(e["from"][i], e["to"][i]) for e in elements) for i in range(3)]
    hi = [max(max(e["from"][i], e["to"][i]) for e in elements) for i in range(3)]
    print(f"cubes: {len(elements)}  groups: {len(groups)}  bounds: {lo} .. {hi}")
