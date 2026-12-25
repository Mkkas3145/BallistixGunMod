"""같은 평면에 같은 방향으로 겹친 면(깜빡임 원인)을 찾는다.  python check_zfight.py"""
import math, itertools
import gen_hk416 as g

def rotkey(e):
    for i in range(3):
        if e["rotation"][i]:
            return (i, round(e["rotation"][i], 4), tuple(e["origin"]))
    return None

def poly(e, a):
    """축 a 에 수직인 면을 2D 다각형으로 (회전축이 a 인 경우 회전 적용)"""
    u, v = [i for i in range(3) if i != a]
    f, t = e["from"], e["to"]
    pts = [(f[u], f[v]), (t[u], f[v]), (t[u], t[v]), (f[u], t[v])]
    rk = rotkey(e)
    if rk and rk[0] == a:
        out = []
        for pu, pv in pts:
            p = [0, 0, 0]; p[u], p[v], p[a] = pu, pv, f[a]
            q = g._rot(p, a, rk[1], rk[2])
            out.append((q[u], q[v]))
        pts = out
    return pts

def clip(subj, clipp):
    def area(p): return sum(p[i][0]*p[(i+1)%len(p)][1]-p[(i+1)%len(p)][0]*p[i][1] for i in range(len(p)))/2
    if area(clipp) < 0: clipp = clipp[::-1]
    out = subj
    for i in range(len(clipp)):
        a, b = clipp[i], clipp[(i+1) % len(clipp)]
        inp, out = out, []
        if not inp: break
        def inside(p): return (b[0]-a[0])*(p[1]-a[1])-(b[1]-a[1])*(p[0]-a[0]) >= -1e-9
        def inter(p, q):
            d1 = (b[0]-a[0])*(p[1]-a[1])-(b[1]-a[1])*(p[0]-a[0]); d2 = (b[0]-a[0])*(q[1]-a[1])-(b[1]-a[1])*(q[0]-a[0])
            t = d1/(d1-d2); return (p[0]+t*(q[0]-p[0]), p[1]+t*(q[1]-p[1]))
        for j in range(len(inp)):
            p, q = inp[j], inp[(j+1) % len(inp)]
            if inside(q):
                if not inside(p): out.append(inter(p, q))
                out.append(q)
            elif inside(p): out.append(inter(p, q))
    return abs(area(out)) if len(out) >= 3 else 0

def find():
    els = [e for e in g.elements if e["_mat"] != "ref"]
    hits = []
    for e1, e2 in itertools.combinations(els, 2):
        k1, k2 = rotkey(e1), rotkey(e2)
        for a in range(3):
            if k1 == k2:
                ok = True            # 같은 로컬 좌표계
            else:
                ok = all(k is None or k[0] == a for k in (k1, k2))
            if not ok: continue
            for side in ("from", "to"):
                if abs(e1[side][a] - e2[side][a]) > 1e-4: continue
                if k1 == k2:
                    u, v = [i for i in range(3) if i != a]
                    ar = max(0, min(e1["to"][u], e2["to"][u]) - max(e1["from"][u], e2["from"][u])) * \
                         max(0, min(e1["to"][v], e2["to"][v]) - max(e1["from"][v], e2["from"][v]))
                else:
                    ar = clip(poly(e1, a), poly(e2, a))
                if ar > 0.004:
                    hits.append((round(ar, 3), "xyz"[a], side, e1["name"], e2["name"]))
    return sorted(hits, reverse=True)

if __name__ == "__main__":
    h = find()
    for x in h: print(*x)
    print(len(h), "overlaps")
