"""가늠자 후보들을 실제 정조준 시점(원근, 손 시야각 70도)으로 그려 한 장에 모은다.
python preview_sights.py   ->  hk416_sight_options.png
"""
import importlib, json, math, os
import numpy as np
from PIL import Image, ImageDraw, ImageFont

OPTIONS = [("drum", "A  HK 드럼"), ("u_notch", "B  낮은 U 홈 (현재)"), ("ears", "C  양쪽 귀 + V 홈"),
           ("window", "D  큰 네모 창"), ("ring", "E  작은 고리"), ("nubs", "F  낮은 돌기 두 개")]
W, H = 1600, 900                    # 16:9 전체 화면
CROP = (440, 190, 1160, 730)        # 가운데 부분만 잘라서 보여줌
TAN = math.tan(math.radians(35))
NEAR = 0.05 * 16 / 0.7              # 근평면 (모델 단위)


def clip_near(poly, cam_z):
    out = []
    for i in range(len(poly)):
        p, q = poly[i], poly[(i + 1) % len(poly)]
        dp, dq = cam_z - p[2] - NEAR, cam_z - q[2] - NEAR
        if dp >= 0:
            out.append(p)
        if (dp >= 0) != (dq >= 0):
            t = dp / (dp - dq)
            out.append(tuple(p[k] + t * (q[k] - p[k]) for k in range(3)))
    return out


def render(g, cam):
    img = Image.new("RGB", (W, H), (126, 172, 255))
    d = ImageDraw.Draw(img)
    for y in range(H // 2):                       # 하늘 그라데이션
        t = y / (H / 2)
        d.line([(0, y), (W, y)], fill=(int(120 + 70 * t), int(165 + 50 * t), 255))
    d.rectangle([0, H // 2, W, H], fill=(86, 132, 58))
    faces = []
    for e in g.elements:
        if e["_mat"] == "ref":
            continue
        f, t = e["from"], e["to"]
        cs = [(x, y, z) for x in (f[0], t[0]) for y in (f[1], t[1]) for z in (f[2], t[2])]
        for ax in range(3):
            if e["rotation"][ax]:
                cs = [g._rot(p, ax, e["rotation"][ax], e["origin"]) for p in cs]
        cen = np.mean(cs, axis=0)
        col = g.MATS[e["_mat"]]
        for idx in g.FACE_CORNERS.values():
            q = [cs[i] for i in idx]
            fc = np.mean(q, axis=0)
            n = fc - cen
            n = n / (np.linalg.norm(n) or 1)
            if np.dot(n, cam - fc) <= 0:
                continue
            q = clip_near(q, cam[2])
            if len(q) < 3:
                continue
            sh = 0.75 + 0.6 * max(0.0, n[1] * 0.8 + n[2] * 0.45 - n[0] * 0.2)
            pts = [(W / 2 + (p[0] - cam[0]) / (TAN * (cam[2] - p[2])) * H / 2,
                    H / 2 - (p[1] - cam[1]) / (TAN * (cam[2] - p[2])) * H / 2) for p in q]
            faces.append((np.linalg.norm(fc - cam), pts, tuple(min(255, int(c * sh)) for c in col)))
    for _, pts, col in sorted(faces, key=lambda f: -f[0]):
        d.polygon(pts, fill=col)
    return img.crop(CROP)


def main():
    import gen_hk416 as g
    here = g.HERE
    refs = json.load(open(os.path.join(here, "hk416_refs.json"), encoding="utf-8"))
    dsp = refs["display"]["firstperson_righthand"]; s = dsp["scale"][0]
    item = np.array([0.56, -0.52, -0.72]) + np.array(dsp["translation"]) / 16 + np.array(refs["firstperson_offset"])
    sight = item + s * (np.array(refs["aim"]["sight_point"]) / 16 - 0.5)
    shift = np.array([0, 0, -refs["aim"]["eye_distance"]]) - sight
    cam = 8 - (item + shift) * 16 / s
    try:
        font = ImageFont.truetype("C:/Windows/Fonts/malgunbd.ttf", 30)
    except OSError:
        font = ImageFont.load_default()
    tw, th = CROP[2] - CROP[0], CROP[3] - CROP[1]
    sheet = Image.new("RGB", (tw * 3 + 40, (th + 56) * 2 + 20), (24, 26, 30))
    for i, (key, label) in enumerate(OPTIONS):
        os.environ["HK416_REAR"] = key
        g = importlib.reload(g)
        tile = render(g, cam)
        x, y = 10 + (i % 3) * (tw + 10), 10 + (i // 3) * (th + 56)
        sheet.paste(tile, (x, y + 46))
        ImageDraw.Draw(sheet).text((x + 8, y + 4), label, fill=(240, 240, 240), font=font)
    os.environ.pop("HK416_REAR", None)
    sheet.save(os.path.join(here, "hk416_sight_options.png"))


if __name__ == "__main__":
    main()
