"""손 기준점 검산.  python check_hands.py
1) 게임의 팔 변환(GunHandRenderer)이 블록벤치 기준 메시와 일치하는지
2) 1인칭 화면(손 FOV 70도, 가만히 서 있을 때)에서 팔이 어디에 보이는지
"""
import json, math, os
import numpy as np
import gen_hk416 as g

def T(x, y, z): m = np.eye(4); m[:3, 3] = [x, y, z]; return m
def S(s): m = np.eye(4); m[0, 0] = m[1, 1] = m[2, 2] = s; return m
def R(ax, deg):
    a = math.radians(deg); c, s = math.cos(a), math.sin(a); m = np.eye(4)
    i, j = [(1, 2), (2, 0), (0, 1)]["xyz".index(ax)]
    m[i, i] = c; m[i, j] = -s; m[j, i] = s; m[j, j] = c; return m

PX = 1 / 16
refs = json.load(open(os.path.join(g.HERE, "hk416_refs.json"), encoding="utf-8"))
d = refs["display"]["firstperson_righthand"]; off = refs["firstperson_offset"]
item = np.array([0.56, -0.52, -0.72]) + np.array(d["translation"]) / 16 + np.array(off)
cam = 8 - item * 16 / d["scale"][0]
print("camera (model units):", cam.round(2))
TAN = math.tan(math.radians(35))

def ndc(p, asp):
    dz = cam[2] - p[2]
    if dz <= 0.01: return None
    return ((p[0] - cam[0]) / (TAN * asp * dz), (p[1] - cam[1]) / (TAN * dz))

for name in ("right", "left"):
    h = refs["hands"][name]; right = name == "right"; side = -1 if right else 1; z = 0.1 if right else -0.1
    rx, ry, rz = h["rotation"]
    M = (T(*[v * PX for v in h["hand_center"]]) @ R("z", rz) @ R("y", ry) @ R("x", rx) @ S(h["arm_pixel_scale"])
         @ R("x", -90) @ T(-side * PX, -8 * PX, 0) @ R("z", math.degrees(-z)) @ T((5 if right else -5) * PX, -2 * PX, 0))
    part = T((-5 if right else 5) * PX, 2 * PX, 0) @ R("z", math.degrees(z)); x0 = -3 if right else -1
    keys = [(x, y, zz) for x in (x0, x0 + 4) for y in (-2, 10) for zz in (-2, 2)]
    got = np.array([(M @ part @ np.array([k[0] * PX, k[1] * PX, k[2] * PX, 1]))[:3] * 16 for k in keys])
    e = next(e for e in g.elements if e["_group"] == "ref_hand_" + name); f, t = e["from"], e["to"]
    want = [(x, y, zz) for x in (f[0], t[0]) for y in (f[1], t[1]) for zz in (f[2], t[2])]
    for ax in range(3):
        if e["rotation"][ax]: want = [g._rot(p, ax, e["rotation"][ax], e["origin"]) for p in want]
    mism = max(min(np.linalg.norm(np.array(w) - q) for q in got) for w in want)
    print(f"{name}: mesh mismatch {mism:.4f}")
    for asp in (16 / 9, 4 / 3):
        sh = [ndc(p, asp) for p, k in zip(got, keys) if k[1] == -2]
        vis = sum(1 for n in sh if n and abs(n[0]) < 1 and abs(n[1]) < 1)
        c0 = ndc(np.array(h["hand_center"]), asp)
        cs = ndc(got[[i for i, k in enumerate(keys) if k[1] == -2]].mean(axis=0), asp)
        print(f"   aspect {asp:.2f}: shoulder corners on screen {vis}/4, hand at ndc {tuple(round(v, 2) for v in c0)}, "
              f"shoulder end at ndc {tuple(round(v, 2) for v in cs) if cs else 'behind camera'}")

# ---- 정조준 상태: 가늠자 점이 화면 중앙에 오도록 총이 옮겨진 뒤의 카메라 위치에서 다시 계산
aim = refs["aim"]
sight_cam = item + d["scale"][0] * (np.array(aim["sight_point"]) / 16 - 0.5)
shift = np.array([0, 0, -aim["eye_distance"]]) - sight_cam
cam = 8 - (item + shift) * 16 / d["scale"][0]
print("aim shift (blocks):", shift.round(3), " camera while aiming (model units):", cam.round(2))
fs = np.array(g.P(0, g.SIGHT_H, 5.25))
print("front sight ring centre at ndc", tuple(round(float(v), 3) for v in ndc(fs, 16 / 9)))
ring = g.RING_R / (TAN * (cam[2] - fs[2])); hole = g.NOTCH_W / (TAN * (cam[2] - aim["sight_point"][2]))
print(f"ring radius on screen {ring:.3f}, V notch half-width (at drum top) on screen {hole:.3f} (화면 높이의 절반 = 1)")
for name in ("left",):
    e = next(e for e in g.elements if e["_group"] == "ref_hand_" + name); f, t = e["from"], e["to"]
    pts = [(x, y, t[2]) for x in (f[0], t[0]) for y in (f[1], t[1])]
    for ax in range(3):
        if e["rotation"][ax]: pts = [g._rot(p, ax, e["rotation"][ax], e["origin"]) for p in pts]
    for asp in (16 / 9, 4 / 3):
        n = [ndc(np.array(p), asp) for p in pts]
        print(f"   aiming, aspect {asp:.2f}: left shoulder corners on screen",
              sum(1 for v in n if v and abs(v[0]) < 1 and abs(v[1]) < 1), "/ 4")
