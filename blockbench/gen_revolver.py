"""리볼버 모델 생성기. .357 회전식 권총: 굵은 실린더, 구멍 뚫린 턱이 달린 드러난 총열, 나무 손잡이. 6발.

실행:  python gen_revolver.py   (그다음 python gui_fit.py 로 인벤토리 아이콘 배치를 다시 계산한다)
결과:  models/item/revolver.json, revolver_cylinder.json, revolver_round.json, revolver_rounds.json, revolver_iron_sights.json,
       textures/item/revolver.png, items/revolver.json, gun/revolver.json

만드는 방법, 좌표계, 도구, 기준점 데이터의 짜임은 gen_beretta.py 와 같다 (같은 도구를 그대로 옮겨 왔다).
다른 권총과 다른 점:
 - 슬라이드가 없다: 노리쇠 레이어가 없고, 쏠 때 탄피가 나오지 않는다
 - 탄창 레이어가 실린더다: 쏠 때마다 한 칸씩 돌고, 재장전할 때 왼쪽으로 젖혀진다 (기준점 데이터의 cylinder; ReloadAnim)
 - 파츠를 달 수 없다
"""
import copy
import json
import math
import os

import bevel_steps
import gen_red_dot as g

g.elements.clear()                 # 레드도트의 부품을 비우고 새로 쌓는다
box, sym, octa, ring = g.box, g.sym, g.octa, g.ring
g.HC = 0.0
g.MATS.update({
    "slide":       ((47, 50, 59, 255), 10),      # 슬라이드: 푸른 기가 도는 검은 쇠
    "frame":       ((63, 64, 67, 255), 9),       # 틀: 슬라이드보다 조금 밝은 잿빛 (재질이 다르다)
    "frame_dark":  ((30, 31, 35, 255), 6),       # 골, 그늘
    "frame_light": ((78, 80, 86, 255), 7),       # 모서리의 닳은 자리
    "poly":        ((37, 35, 35, 255), 8),       # 손잡이 옆판의 플라스틱
    "poly_dark":   ((17, 16, 17, 255), 6),       # 옆판의 그물 무늬 골
    "poly_mid":    ((56, 55, 57, 255), 6),       # 옆판의 매끈한 표식
    "steel":       ((76, 79, 86, 255), 9),       # 총열: 닳아서 밝은 쇠
    "steel_dark":  ((27, 28, 32, 255), 7),       # 조작부
    "steel_light": ((96, 98, 104, 255), 8),      # 닳은 쇠: 약실, 핀
    "mag":         ((40, 41, 45, 255), 8),       # 탄창: 검게 입힌 쇠
    "mag_shade":   ((26, 27, 30, 255), 5),
    "brass":       ((196, 160, 74, 255), 6),
    "copper":      ((176, 104, 62, 255), 5),
    "red":         ((176, 44, 40, 255), 4),
})

FONT = {  # 3x5 픽셀 글꼴
    "G": "111100101101111", "L": "100100100100111", "O": "111101101101111", "C": "111100100100111", "K": "101101110101101",
    "1": "010110010010111", "7": "111001010010010",
    "B": "110101110101110", "E": "111100110100111", "R": "110101110101101", "T": "111010010010010", "A": "010101111101101",
    "9": "111101111001111", "2": "111001111100111", " ": "00000",
}
_paint = g.paint


def paint(mat, w, h, shade):
    """"mark:글자" 재질은 글자만 그린 투명한 판이다 (각인). 나머지는 gen_red_dot 의 칠하기 그대로."""
    if not mat.startswith("mark:"):
        return _paint(mat, w, h, shade)
    from PIL import Image
    text = mat[5:]
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    x = (w - (sum(len(FONT[c]) // 5 + 1 for c in text) - 1)) // 2
    y = (h - 5) // 2
    for c in text:
        cw = len(FONT[c]) // 5
        for i, bit in enumerate(FONT[c]):
            if bit == "1":
                img.putpixel((x + i % cw, y + i // cw), (128, 131, 138, 255))
        x += cw + 1
    return img


g.paint = paint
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


# 이 총은 실물 사진의 윤곽을 따라 그리지 않는다. 게임 안에서 보이는 모습(1인칭으로 뒤에서 내려다본 모습, 파츠 화면의 옆모습,
# 손에 쥔 모습)이 권총답게 보이도록 덩어리를 잡는다. 베레타 92 를 알아보게 하는 것만 지킨다:
#  - 윗면이 트인 슬라이드와 그 사이로 드러난 굵은 총열
#  - 윗면이 둥근 슬라이드 (그래서 트인 곳에서도 뒤쪽보다 아주 조금만 가늘어 보인다)
#  - 둥그스름한 큰 방아쇠울, 뒷등이 불룩한 손잡이와 그 위로 뻗은 꼬리, 구멍 뚫린 둥근 공이치기
# 크기: 블록 팔에 쥐는 총이라 실물 비례보다 크게 만든다 (아래에서 다 쌓은 뒤 SCALE 배로 키운다).
BARREL_R = 0.8                     # 총열의 반지름 (뒤에서 내려다보면 슬라이드 뒤쪽보다 아주 조금만 가늘어 보여야 한다)
BORE_H = -0.82                     # 총열 축의 높이 (윗변이 슬라이드 윗면과 거의 같다)
MUZZLE_L = 17.45                   # 총구 끝
SLIDE_F, SLIDE_R = 18.0, 32.3      # 슬라이드의 앞끝, 뒤끝
SLIDE_LOW, SLIDE_TOP = -2.2, 0.0
SLIDE_W = 1.9
ROUND = 0.5                        # 슬라이드 윗모서리의 둥글기 (반지름)
FRAME_W = 1.9
PANEL_W = FRAME_W + 0.3            # 손잡이 옆판까지의 폭
OPEN_F, OPEN_R = SLIDE_F + 1.0, 26.85      # 슬라이드의 트인 윗면 (그 앞은 앞머리, 그 뒤는 통짜)
ARM_TOP = -0.72                    # 트인 곳 양옆에 남은 팔의 윗변 (총열의 가운데 높이 바로 위: 팔과 총열이 한 덩어리로 이어져 보인다)
ARM_IN = 0.7                       # 팔의 안쪽 면 (팔의 두께 0.25)
SIGHT_H = SLIDE_TOP + 0.36         # 가늠자의 윗변
DOT_H = SIGHT_H - 0.15             # 조준선의 높이: 흰 점 셋의 가운데. 눈이 이 높이에 와야 가까운 가늠자의 점과 먼 가늠쇠의 점이
                                   # 한 줄에 놓인다 (눈이 그보다 높으면 먼 쪽의 점이 화면에서 더 높이 보인다)
SLIDE_TRAVEL = 2.8                 # 쏠 때 슬라이드가 물러나는 거리
_SIDE = SLIDE_W / 2
GRIP_TILT = 13.5                   # 손잡이의 앞면이 뒤로 기운 각도 (탄창도 이 각도로 꽂힌다)
_T = math.radians(GRIP_TILT)
STRAP = (28.45, -4.0)              # 손잡이 앞면의 위끝 (길이, 높이). 손잡이 속의 것들은 이 점을 기준으로 기운다
_strap = ("x", -GRIP_TILT, (0, STRAP[1], STRAP[0]))
GRIP_LEN = 6.2                     # 손잡이의 길이 (앞면을 따라). 앞뒤 두께는 3.3 남짓: 손에 쥘 수 있는 굵기여야 한다


def strap(u, v):
    """손잡이의 기운 좌표 (앞면에서 뒤로 u, 앞면의 위끝에서 아래로 v) -> (길이, 높이)."""
    return (STRAP[0] + u * math.cos(_T) + v * math.sin(_T), STRAP[1] + u * math.sin(_T) - v * math.cos(_T))


def plate(name, mat, L0, L1, H0, H1, x, depth=0.012, **kw):
    """양쪽 옆면에 붙는 얇은 판 (옆면 자리 x 에서 depth 만큼 도드라진다)."""
    both(name, mat, L0, L1, H0, H1, x - 0.01, x + depth, **kw)


def curved_trigger(L, top):
    """방아쇠: 아래로 갈수록 앞으로 휘는 날. 짧은 마디 셋을 끝과 끝이 이어지게 놓고 조금씩 더 기울인다."""
    joint = (0, top, L)
    for k, (length, angle, thick) in enumerate(((0.62, 5, 0.48), (0.56, 14, 0.44), (0.52, 26, 0.38))):
        sym(f"trigger_{k}", "steel_dark", joint[2] - thick / 2, joint[2] + thick / 2, joint[1] - length - 0.04, joint[1] + 0.06, 0.5,
            rot=("x", angle, joint))
        joint = (0, joint[1] - length * math.cos(math.radians(angle)), joint[2] - length * math.sin(math.radians(angle)))


# ================================================================ 덩어리를 만드는 도구
def rod(name, mat, L0, L1, cx, ch, r, n=16, shade=None):
    """길이 방향의 꽉 찬 원기둥 (n각형). 중심 (cx, ch) 는 총열 축이 아니어도 된다. gen_red_dot.ring 과 같은 방식:
    중심에서 바깥면까지의 조각 n 개를 돌려 놓는다. 끝면은 따로 떼어 밋밋한 한 색으로 칠한다 (겹쳐도 티가 나지 않게).
    shade(맨 위에서 벌어진 각도) = 그 조각의 밝기 차이."""
    half = r * math.tan(math.pi / n) + 0.004
    for i in range(n):
        rot = ("z", i * 360 / n, (cx, ch, (L0 + L1) / 2))
        box(f"{name}_{i}", mat + "|flat", L0, L1, ch, ch + r, cx - half, cx + half, rot=rot, only=("east", "west", "up", "down"),
            shade=shade(min(i, n - i) * 360 / n) if shade else 0)
        box(f"{name}_{i}_end", mat + "|flat", L0, L1, ch, ch + r, cx - half, cx + half, rot=rot, only=("north", "south"))
    return half


def rounded(name, mat, L0, L1, H0, H1, W, r):
    """윗모서리 둘이 둥근 몸통 (길이 방향으로 뻗는다). 옆면은 곧고, 윗면은 가운데가 평평하고 양 모서리가 반지름 r 로 둥글다.
    아랫몸통 + 가운데의 윗몸통 + 두 모서리의 원기둥. 바깥으로 드러나는 면끼리는 맞닿기만 하고 겹치지 않게 나눈다.
    앞뒤 끝면은 모두 밋밋한 한 색으로 따로 칠한다 (원기둥의 끝면과 겹치기 때문에)."""
    cx, ch = W / 2 - r, H1 - r
    n = 12
    half = r * math.tan(math.pi / n) + 0.004
    # 게임은 면이 향한 쪽(위 1.0, 옆 0.6)으로만 밝기를 매긴다: 그대로 두면 둥근 모서리가 윗면의 밝기와 옆면의 밝기 둘로 딱 갈린다.
    # 조각마다 색을 조금씩 달리해서 위에서 옆으로 밝기가 차츰 넘어가게 한다 (30도 조각은 조금 어둡게, 60도 조각은 조금 밝게).
    # 조각이 정확히 45도에 놓이면 어느 쪽 밝기를 받을지 알 수 없으므로 12조각으로 나눈다 (30도 간격)
    base = sum(g.MATS[mat][0][:3]) / 3
    soft = lambda a: {30: -0.1 * base, 60: 0.17 * base}.get(round(a), 0)
    for tag, (h0, h1, w, m) in {"low": (H0, ch - half, W, mat), "mid": (ch - half - 0.02, H1, (cx - half) * 2, mat + "|flat")}.items():
        box(f"{name}_{tag}", m, L0, L1, h0, h1, -w / 2, w / 2, only=("east", "west", "up", "down"))
        box(f"{name}_{tag}_end", mat + "|flat", L0, L1, h0, h1, -w / 2, w / 2, only=("north", "south"))
    for side, tag in ((-1, "l"), (1, "r")):
        rod(f"{name}_round_{tag}", mat, L0, L1, side * cx, ch, r, n=n, shade=soft)


def _edge_box(name, mat, a, b, h0, h1, x0, x1, more_a=0.0, more_b=0.0, **kw):
    """a 에서 b 로 가는 선(옆모습의 (길이, 높이))을 따라 놓인 상자. 그 선에서 왼쪽으로 h0..h1 만큼 (가는 방향을 보고 왼쪽이 +).
    more_a, more_b 는 양 끝을 선의 방향으로 더 늘이는 길이.
    눕혀 만들지 세워 만들지는 선의 기울기를 보고 고른다 (돌리는 각도가 45도를 넘지 않게)."""
    dl, dh = b[0] - a[0], b[1] - a[1]
    length = math.hypot(dl, dh)
    phi = math.degrees(math.atan2(dh, dl))                  # 선의 방향 (뒤쪽이 0도, 위쪽이 90도)
    if abs(dl) >= abs(dh):                                  # 누운 선: 길이 방향으로 긴 상자를 돌린다
        if dl < 0:                                          # 앞을 향하면 뒤집어 본다 (왼쪽과 오른쪽이 바뀐다)
            return _edge_box(name, mat, b, a, -h1, -h0, x0, x1, more_b, more_a, **kw)
        box(name, mat, a[0] - more_a, a[0] + length + more_b, a[1] + h0, a[1] + h1, x0, x1, rot=("x", -phi, (0, a[1], a[0])), **kw)
    else:                                                   # 선 선: 위아래로 긴 상자를 돌린다
        if dh > 0:                                          # 위를 향하면 뒤집어 본다
            return _edge_box(name, mat, b, a, -h1, -h0, x0, x1, more_b, more_a, **kw)
        # 아래를 향한 선의 왼쪽은 뒤쪽(+길이)이다
        box(name, mat, a[0] + h0, a[0] + h1, a[1] - length - more_b, a[1] + more_a, x0, x1,
            rot=("x", -math.degrees(math.atan2(dl, -dh)), (0, a[1], a[0])), **kw)


def bar(name, mat, a, b, thick, x0, x1, **kw):
    """a 에서 b 로 가는 대 (가운데 선 기준, 굵기 thick)."""
    _edge_box(name, mat, a, b, -thick / 2, thick / 2, x0, x1, **kw)


def _inside(pts, L, H):
    hit = False
    for (l0, h0), (l1, h1) in zip(pts, pts[1:] + pts[:1]):
        if (h0 > H) != (h1 > H) and L < l0 + (H - h0) * (l1 - l0) / (h1 - h0):
            hit = not hit
    return hit


def _spans(pts, H):
    """높이 H 에서 윤곽 안쪽에 든 길이 구간들."""
    xs = sorted(l0 + (H - h0) * (l1 - l0) / (h1 - h0) for (l0, h0), (l1, h1) in zip(pts, pts[1:] + pts[:1]) if (h0 > H) != (h1 > H))
    return list(zip(xs[::2], xs[1::2]))


def profile(name, mat, pts, x0, x1, t=0.55, step=0.3):
    """옆모습의 윤곽 pts [(길이, 높이), ...] 를 x0..x1 의 두께로 뽑아낸 덩어리. 곡선은 짧은 변 여러 개로 잇는다.
    상자는 한 축으로만 돌릴 수 있어서 이런 덩어리를 상자 하나로는 못 만든다. 그래서:
     - 변마다, 바깥면이 그 변에 놓이고 안쪽으로 t 만큼 두꺼운 판을 하나씩 놓는다 (겉모습은 이 판들이 만든다)
     - 속은 높이를 얇게 저민 곧은 상자들로 채운다 (계단진 가장자리는 판 속에 묻힌다. 저미는 두께가 t 보다 얇아야 한다)
    조각들의 옆면이 한 평면에 겹치므로 모두 밋밋한 한 색으로 칠한다 (음영이나 모서리 강조가 있으면 이음매가 비친다).
    볼록한 모서리는 안쪽 각이 90도 이상이어야 한다 (더 뾰족하면 판의 끝이 이웃한 변 밖으로 삐져나온다)."""
    area = sum(l0 * h1 - l1 * h0 for (l0, h0), (l1, h1) in zip(pts, pts[1:] + pts[:1]))
    if area < 0:
        pts = pts[::-1]                                     # 반시계 방향으로 맞춘다: 그러면 안쪽이 언제나 가는 방향의 왼쪽이다
    n = len(pts)
    flat = mat + "|flat"

    def turn(i):                                            # i 번째 꼭짓점에서 꺾이는 각도 (왼쪽이 +, 오목한 모서리는 -)
        a, b, c = pts[i - 1], pts[i], pts[(i + 1) % n]
        d = math.degrees(math.atan2(c[1] - b[1], c[0] - b[0]) - math.atan2(b[1] - a[1], b[0] - a[0]))
        return (d + 180) % 360 - 180

    for i in range(n):
        assert turn(i) <= 90.5, (name, i, pts[i], turn(i))
        a, b = pts[i], pts[(i + 1) % n]
        # 오목한 모서리에서는 판의 끝이 서로 벌어져 틈이 난다. 그 끝을 조금 더 늘여 맞물린다
        more = [t * math.tan(math.radians(-turn(j)) / 2) + 0.02 if turn(j) < 0 else 0.0 for j in (i, (i + 1) % n)]
        # 옆면과 가장자리 면을 따로 그린다: 옆면은 모두 같은 색이어야 이음매가 비치지 않고, 가장자리 면은 향한 쪽에 따라
        # 밝기를 조금 달리해야 굴곡이 읽힌다 (위를 향할수록 밝다)
        up = -(b[0] - a[0]) / math.hypot(b[0] - a[0], b[1] - a[1])
        _edge_box(f"{name}_edge_{i}", flat, a, b, 0.0, t, x0, x1, more[0], more[1], only=("east", "west"))
        _edge_box(f"{name}_rim_{i}", flat, a, b, 0.0, t, x0, x1, more[0], more[1], only=("north", "south", "up", "down"), shade=5 * up)
    # 속: 꼭짓점의 높이마다, 그리고 그 사이를 step 이하로 저민다 (한 켜 안에서는 윤곽이 곧은 선뿐이다)
    levels = sorted({round(h, 4) for _, h in pts})
    cuts = []
    for h0, h1 in zip(levels, levels[1:]):
        k = max(1, math.ceil((h1 - h0) / step))
        cuts += [h0 + (h1 - h0) * j / k for j in range(k)]
    cuts.append(levels[-1])
    for k, (h0, h1) in enumerate(zip(cuts, cuts[1:])):
        low, high = _spans(pts, h0 + 1e-4), _spans(pts, h1 - 1e-4)
        if len(low) != len(high):
            continue
        for j, ((a0, a1), (b0, b1)) in enumerate(zip(low, high)):
            l0, l1 = max(a0, b0) + 0.01, min(a1, b1) - 0.01
            if l1 - l0 > 0.05:
                box(f"{name}_fill_{k}_{j}", flat, l0, l1, h0, h1, x0 + 0.01, x1 - 0.01)


def hatch(name, mat, pts, x0, x1, slope, spacing, width, margin):
    """윤곽 pts 안을 비스듬한 가는 줄로 채운다 (slope = +1 이면 뒤로 갈수록 올라가는 45도, -1 이면 내려가는 45도).
    줄마다 윤곽과 만나는 두 점 사이를, 양 끝에서 margin 만큼 줄여 그린다."""
    r = math.sqrt(0.5)
    d, m = (r, slope * r), (-slope * r, r)                  # 줄의 방향, 줄과 줄 사이의 방향
    ks = [l * m[0] + h * m[1] for l, h in pts]
    k, i = min(ks) + spacing / 2, 0
    while k < max(ks):
        cuts = []
        for (l0, h0), (l1, h1) in zip(pts, pts[1:] + pts[:1]):
            s0, s1 = l0 * m[0] + h0 * m[1] - k, l1 * m[0] + h1 * m[1] - k
            if (s0 > 0) != (s1 > 0):
                f = s0 / (s0 - s1)
                cuts.append((l0 + (l1 - l0) * f) * d[0] + (h0 + (h1 - h0) * f) * d[1])
        cuts.sort()
        for j, (c0, c1) in enumerate(zip(cuts[::2], cuts[1::2])):
            c0, c1 = c0 + margin, c1 - margin
            if c1 - c0 > 0.12:
                a = (k * m[0] + c0 * d[0], k * m[1] + c0 * d[1])
                b = (k * m[0] + c1 * d[0], k * m[1] + c1 * d[1])
                bar(f"{name}_{i}_{j}", mat, a, b, width, x0, x1)
        k, i = k + spacing, i + 1


# ================================================================ 치수와 색
# 회전식 권총을 알아보게 하는 것: 틀보다 굵은 둥근 실린더(홈 여섯), 그 위를 지나는 가는 윗대, 슬라이드가 없는 드러난 총열과
# 그 위의 구멍 뚫린 긴 턱·밑의 굵은 덧대, 뒤 위로 솟은 공이치기, 밑이 벌어진 나무 손잡이
g.MATS.update({
    "slide":       ((44, 47, 56, 255), 10),      # 총열과 실린더: 푸른 기가 도는 검은 쇠
    "frame":       ((40, 43, 51, 255), 9),       # 틀
    "frame_dark":  ((19, 20, 25, 255), 6),       # 홈, 그늘
    "poly":        ((118, 70, 38, 255), 8),      # 손잡이: 나무
    "poly_dark":   ((66, 37, 20, 255), 6),
    "steel":       ((60, 63, 72, 255), 9),
    "steel_dark":  ((24, 25, 30, 255), 7),       # 조작부, 공이치기
    "steel_light": ((132, 134, 140, 255), 8),    # 밀대, 나사, 표식
})
BARREL_R = 0.5
BORE_H = -0.75
MUZZLE_L = 17.0
BARREL_R_END = 23.5                # 총열의 뒤끝 (틀의 앞머리)
CYL_F, CYL_R = 23.92, 27.42        # 실린더의 앞끝, 뒤끝
CYL_RAD = 1.25                     # 실린더의 반지름 (틀의 폭 1.5 보다 굵다)
CYL_H = -1.5                       # 실린더 축의 높이. 맨 위 약실이 총열과 한 줄이다
CHAMBER = 0.75                     # 축에서 약실까지의 거리
TOP = 0.0                          # 윗대의 윗면
FRAME_W = 1.5
PANEL_W = FRAME_W + 0.5            # 나무 손잡이의 폭
SIGHT_H = TOP + 0.36
DOT_H = SIGHT_H - 0.15             # 조준선의 높이 (흰 점의 가운데. gen_beretta 참고)
_SIDE = FRAME_W / 2
GRIP_TILT = 17.0
_T = math.radians(GRIP_TILT)
STRAP = (28.4, -4.2)               # 손잡이 앞면의 위끝
_strap = ("x", -GRIP_TILT, (0, STRAP[1], STRAP[0]))
GRIP_LEN = 5.8
CRANE = (-0.45, CYL_H - 1.3)       # 실린더가 옆으로 젖혀질 때 도는 축 (x, 높이): 실린더의 왼쪽 아래
SWING = 86.0                       # 젖혀지는 각도


def spoke(name, mat, L0, L1, r0, r1, half, angle, cx=0.0, ch=CYL_H, **kw):
    """실린더 축 둘레의 한 조각: 축에서 r0..r1 떨어진 폭 2*half 의 상자를 angle 만큼 돌려 놓는다 (0 = 맨 위)."""
    box(name, mat, L0, L1, ch + r0, ch + r1, cx - half, cx + half, rot=("z", angle, (cx, ch, (L0 + L1) / 2)), **kw)


# ================================================================ 몸통: 총열, 틀, 손잡이
group("revolver")
g.HC = BORE_H
ring("barrel", "slide", MUZZLE_L, BARREL_R_END + 0.1, BARREL_R, BARREL_R)
ring("bore", "dark", MUZZLE_L - 0.03, MUZZLE_L + 0.3, 0.3, 0.3)
g.HC = 0.0
# 총열 위의 긴 턱: 기둥 사이사이가 뚫려 있다
sym("rib", "slide", MUZZLE_L + 0.1, BARREL_R_END + 0.1, TOP - 0.1, TOP, 0.42)
for _i in range(7):
    sym(f"rib_post_{_i}", "slide", MUZZLE_L + 0.1 + _i * 1.0, MUZZLE_L + 0.5 + _i * 1.0, BORE_H + BARREL_R - 0.06, TOP - 0.09, 0.3)
# 총열 밑의 굵은 덧대 (그 속에 실린더의 밀대가 들어간다). 앞끝은 비스듬히 깎였다
sym("lug", "slide", MUZZLE_L + 0.9, BARREL_R_END + 0.1, -2.05, BORE_H - 0.2, 0.8)
sym("lug_nose", "slide", MUZZLE_L + 0.55, MUZZLE_L + 1.25, -2.0, BORE_H - 0.2, 0.78, rot=("x", -28, (0, -2.05, MUZZLE_L + 0.9)))
# 틀의 앞머리 (총열이 박힌 곳)와 윗대
sym("frame_front", "frame", BARREL_R_END, CYL_F - 0.04, -2.84, TOP, FRAME_W - 0.1)
sym("top_strap", "frame", BARREL_R_END, 28.6, TOP - 0.24, TOP, 0.9)
# ---- 틀의 아래와 뒤, 손잡이: 한 덩어리. 실린더가 들어앉는 자리가 위로 트여 있다
_A, _B = strap(0, 0), strap(0, GRIP_LEN)
_C = strap(3.3, GRIP_LEN)
FRAME = [
    (28.6, TOP), (CYL_R + 0.04, TOP),                       # 실린더 뒤의 막이: 윗면
    (CYL_R + 0.04, -2.84), (BARREL_R_END, -2.84),           # 막이의 앞면, 실린더 밑
    (BARREL_R_END, -3.25), (BARREL_R_END + 0.25, -3.45),
    (28.0, -3.45), _A,
    _B, _C,                                                 # 손잡이의 앞면과 밑 (밑이 벌어진다)
    strap(3.5, GRIP_LEN - 0.25), strap(3.3, 4.2), strap(3.15, 2.6), strap(3.05, 1.0),    # 뒷등 (밑에서 뒤로 불거진다)
    (31.3, -3.0), (30.6, -1.9), (29.5, -0.7),               # 공이치기 뒤로 비스듬히 올라가는 등
]
profile("frame", "frame", FRAME, -FRAME_W / 2, FRAME_W / 2, t=0.42)
_FX = FRAME_W / 2
# 실린더 멈치 (왼쪽, 실린더 바로 뒤의 단추), 옆판 나사, 핀
box("latch", "steel_dark", 27.75, 28.55, -1.75, -1.25, -_FX - 0.12, -_FX + 0.01)
for _i, (_l, _h) in enumerate(((28.9, -2.6), (26.2, -3.1), (30.3, -2.9))):
    octa(f"frame_screw_{_i}", "steel_light|flat", "x", (0, _h, _l), 0.24, _FX, _FX + 0.03)
# 공이치기: 틀의 뒤 위로 솟아 있고 꼬리가 뒤로 뻗는다
sym("hammer_body", "steel_dark|flat", 28.55, 29.2, -1.3, -0.1, 0.4)
sym("hammer_spur", "steel_dark|flat", 29.0, 29.9, -0.62, -0.3, 0.46, rot=("x", -18, (0, -0.45, 29.1)))
# ---- 방아쇠울: 둥글다
_GT, _GW = 0.42, 0.8
# 뒤끝은 손잡이의 앞면 속으로 들어가 끝난다 (앞면에서 멈추면 끝이 토막처럼 튀어나와 보인다)
GUARD = [(24.7, -3.4), (24.5, -4.3), (24.75, -5.15), (25.4, -5.65), (26.9, -5.65), (27.8, -5.3), strap(0.35, 0.95)]
for _i, (_a, _b) in enumerate(zip(GUARD, GUARD[1:])):
    bar(f"guard_{_i}", "frame|flat", _a, _b, _GT, -_GW / 2, _GW / 2)
for _i, (_l, _h) in enumerate(GUARD[1:-1]):
    octa(f"guard_knee_{_i}", "frame|flat", "x", (0, _h, _l), _GT * 1.1, -_GW / 2, _GW / 2)
curved_trigger(26.9, -3.4)
# ---- 나무 손잡이: 틀을 양옆에서 감싼 두툼한 판. 그물 무늬와 둥근 표식
_q0, _q1 = strap(0.15, 0.5), strap(0.15, GRIP_LEN - 0.1)
PANEL = [_q0, _q1, strap(3.2, GRIP_LEN - 0.1), strap(3.4, GRIP_LEN - 0.3), strap(3.2, 4.2), strap(3.05, 2.6), strap(2.95, 0.5)]
for _side, _x0, _x1 in (("r", _FX - 0.02, PANEL_W / 2), ("l", -PANEL_W / 2, -_FX + 0.02)):
    profile(f"panel_{_side}", "poly", PANEL, _x0, _x1, t=0.5)
    _f0, _f1 = (PANEL_W / 2 - 0.004, PANEL_W / 2 + 0.02) if _side == "r" else (-PANEL_W / 2 - 0.02, -PANEL_W / 2 + 0.004)
    HATCH = [strap(0.5, 2.0), strap(0.5, GRIP_LEN - 0.6), strap(3.0, GRIP_LEN - 0.6), strap(2.75, 2.0)]
    for _slope in (1, -1):
        hatch(f"panel_{_side}_hatch{'a' if _slope > 0 else 'b'}", "poly_dark", HATCH, _f0, _f1, _slope, 0.42, 0.08, 0.1)
    _m0, _m1 = (PANEL_W / 2 - 0.01, PANEL_W / 2 + 0.05) if _side == "r" else (-PANEL_W / 2 - 0.05, -PANEL_W / 2 + 0.01)
    _s = strap(1.6, 1.15)
    octa(f"panel_{_side}_medal", "steel_light|flat", "x", (0, _s[1], _s[0]), 0.62, _m0, _m1)

# ================================================================ 실린더: 재장전할 때 왼쪽으로 젖혀진다 (탄창 레이어)
group("revolver_cylinder")
rod("cyl", "slide", CYL_F, CYL_R, 0.0, CYL_H, CYL_RAD, n=12)
_mid = (CYL_F + CYL_R) / 2
for _i in range(6):
    # 약실과 약실 사이의 긴 홈
    spoke(f"flute_{_i}", "frame_dark", CYL_F - 0.01, CYL_F + 2.1, CYL_RAD - 0.3, CYL_RAD + 0.012, 0.27, 30 + 60 * _i,
          only=("up", "north"))
    # 멈춤 홈 (뒤쪽의 작은 네모)
    spoke(f"notch_{_i}", "frame_dark", CYL_R - 0.75, CYL_R - 0.45, CYL_RAD - 0.1, CYL_RAD + 0.012, 0.1, 60 * _i, only=("up",))
    # 약실: 앞뒤로 뚫린 구멍 (탄이 들면 뒷면의 구멍은 탄의 밑에 가려진다)
    _a = math.radians(60 * _i)
    _cx, _ch = -CHAMBER * math.sin(_a), CYL_H + CHAMBER * math.cos(_a)
    rod(f"hole_{_i}", "dark", CYL_F - 0.015, CYL_F + 0.1, _cx, _ch, 0.28, n=8)
    rod(f"mouth_{_i}", "dark", CYL_R - 0.1, CYL_R + 0.012, _cx, _ch, 0.27, n=8)
# 가운데의 밀대: 평소에는 총열 밑의 덧대 속에 있다가 실린더와 함께 젖혀져 나온다
rod("ejector", "steel_light", 21.3, CYL_F + 0.05, 0.0, CYL_H, 0.13, n=8)
rod("ejector_tip", "steel_light", 21.1, 21.45, 0.0, CYL_H, 0.2, n=8)
rod("ratchet", "steel_dark", CYL_R - 0.02, CYL_R + 0.05, 0.0, CYL_H, 0.3, n=8)
# 실린더를 틀에 매단 팔: 도는 축에서 실린더 앞면의 가운데로
bar("crane", "frame|flat", (CYL_F - 0.3, CRANE[1]), (CYL_F - 0.3, CYL_H), 0.3, CRANE[0] - 0.15, 0.15)

# ================================================================ 탄: 낱개 (맨 위 약실에 든 것 하나). 1인칭에서는 이것을 여섯 번 그린다
def cartridge(tag, angle, used=False):
    """angle 자리의 약실에 든 탄 하나: 놋쇠 탄피(밑의 테와 뇌관), 앞쪽의 구리 탄두. 몸통은 실린더 속에 묻힌다.
    used 면 쏘고 남은 빈 탄피다: 탄두가 없고 뇌관 가운데가 공이에 찍혀 검게 패어 있다."""
    a = math.radians(angle)
    cx, ch = -CHAMBER * math.sin(a), CYL_H + CHAMBER * math.cos(a)
    rod(f"{tag}case", "brass", CYL_R - 1.9, CYL_R + 0.02, cx, ch, 0.25, n=8)
    rod(f"{tag}rim", "brass", CYL_R + 0.005, CYL_R + 0.075, cx, ch, 0.31, n=8)
    rod(f"{tag}primer", "copper", CYL_R + 0.06, CYL_R + 0.095, cx, ch, 0.12, n=8)
    if used:
        rod(f"{tag}dent", "dark", CYL_R + 0.08, CYL_R + 0.108, cx, ch, 0.07, n=8)
    else:
        rod(f"{tag}bullet", "copper", CYL_R - 2.6, CYL_R - 1.88, cx, ch, 0.23, n=8)
        rod(f"{tag}nose", "copper", CYL_R - 2.85, CYL_R - 2.58, cx, ch, 0.15, n=8)


group("revolver_round")
cartridge("round_", 0)
group("revolver_spent")
cartridge("spent_", 0, used=True)
# 탄 묶음 (스피드로더): 탄 여섯 발의 밑을 무는 둥근 몸통과 뒤의 손잡이. 묶음 장전 때만 보인다
group("revolver_loader")
rod("loader_body", "steel_dark", CYL_R + 0.1, CYL_R + 0.7, 0.0, CYL_H, CHAMBER + 0.36, n=12)
rod("loader_knob", "steel_dark", CYL_R + 0.68, CYL_R + 1.5, 0.0, CYL_H, 0.42, n=8)
rod("loader_cap", "steel_light", CYL_R + 1.48, CYL_R + 1.56, 0.0, CYL_H, 0.3, n=8)
# 여섯 발이 다 든 모습 (인벤토리 아이콘, 남이 든 총, 파츠 화면에서 쓴다)
group("revolver_rounds")
for _i in range(6):
    cartridge(f"round{_i}_", 60 * _i)

# ================================================================ 기계식 조준기 (움직이지 않는다)
group("revolver_iron_sights")
FRONT_SIGHT_L = MUZZLE_L + 0.75
sym("front_sight", "slide", FRONT_SIGHT_L - 0.35, FRONT_SIGHT_L + 0.3, TOP - 0.03, DOT_H + 0.1, 0.24)
sym("front_ramp", "slide", FRONT_SIGHT_L - 0.75, FRONT_SIGHT_L - 0.3, TOP - 0.03, DOT_H - 0.02, 0.24, rot=("x", 24, (0, TOP, FRONT_SIGHT_L - 0.3)))
box("front_dot", "white", FRONT_SIGHT_L + 0.3, FRONT_SIGHT_L + 0.322, DOT_H - 0.075, DOT_H + 0.075, -0.07, 0.07)
SIGHT_L = 28.2
sym("rear_sight_base", "slide", SIGHT_L - 0.8, SIGHT_L + 0.4, TOP - 0.03, TOP + 0.1, 1.0)
both("rear_sight", "slide", SIGHT_L - 0.35, SIGHT_L + 0.3, TOP + 0.08, SIGHT_H, 0.16, 0.5)
both("rear_dot", "white", SIGHT_L + 0.3, SIGHT_L + 0.322, DOT_H - 0.07, DOT_H + 0.07, 0.26, 0.4)


# ================================================================ 전체를 키운다
# 위의 치수는 손잡이를 소총의 권총손잡이 크기에 맞춘 것이다. 그래도 화면에서는 작아 보여서, 다 쌓은 뒤에 통째로 키운다.
# 손잡이의 가운데(오른손이 쥐는 자리)를 기준으로 키우므로 오른손의 자리는 그대로다.
# 기준점 데이터(총구, 조준선, 장착 자리 등)도 같은 식으로 옮겨야 한다: 아래에서 좌표를 낼 때 Z 를 거친다
SCALE = 1.2
_PIVOT = (0.0, -6.0, 29.9)


def Z(x, H, L):
    """작성 좌표의 한 점을 키운 뒤의 자리로."""
    return (x * SCALE, _PIVOT[1] + (H - _PIVOT[1]) * SCALE, _PIVOT[2] + (L - _PIVOT[2]) * SCALE)


for _e in g.elements:
    _e["f"], _e["t"] = Z(*_e["f"]), Z(*_e["t"])
    if _e.get("rot"):
        _e["rot"] = (_e["rot"][0], _e["rot"][1], Z(*_e["rot"][2]))


# ================================================================ 내보내기
RES = g.RES


def dump(data, *path, indent="\t"):
    with open(os.path.join(RES, *path), "w", encoding="utf-8") as f:
        json.dump(data, f, indent=indent, ensure_ascii=False)


if __name__ == "__main__":
    with open(os.path.join(RES, "models", "item", "hk416.json"), encoding="utf-8") as f:
        display = json.load(f)["display"]          # 배치는 HK416 과 같다 (손잡이의 자리를 맞춰 두었으므로). gui 는 gui_fit.py 가 다시 계산한다
    with open(os.path.join(RES, "gun", "hk416.json"), encoding="utf-8") as f:
        refs = json.load(f)

    every = list(g.elements)
    while True:                                    # 텍스처가 모자라면 키운다
        try:
            tex, pos = g.build()
            break
        except AssertionError:
            g.TEX *= 2
    tex.save(os.path.join(RES, "textures", "item", "revolver.png"))
    bounds = GROUPS + [(None, len(every))]
    for (name, start), (_, end) in zip(bounds, bounds[1:]):
        g.elements[:] = every[start:end]
        dump(g.model(pos, [0, 0, 0], copy.deepcopy(display), "revolver"), "models", "item", name + ".json", indent=None)
        print(name, end - start, "elements")
    g.elements[:] = every
    # 같은 평면에 겹친 면(깜빡임의 원인)을 찾아 살짝 물린다. 한 총을 이루는 모델들을 함께 본다
    import check_coplanar
    check_coplanar.fix([name for name, _ in GROUPS])

    # ---- 아이템 모델: 1인칭은 레이어 순서가 gun/revolver.json 의 anim.layers 와 같아야 한다 (GunAnim 이 번호로 찾는다)
    def model(name):
        return {"type": "minecraft:model", "model": "ballistic:item/" + name}

    def parts(side=""):
        return [model(f"revolver{side}"), model(f"revolver{side}_cylinder")]

    def rounds(side=""):
        return model(f"revolver{side}_rounds")

    def sights(side=""):
        return model(f"revolver{side}_iron_sights")

    # 기계식 조준기는 이름 붙은 레이어들의 바로 뒤에 둔다 (숨기면 레이어가 하나 줄어들기 때문에 그 사이에 끼울 수 없다).
    # 슬라이드와 같이 움직여야 하므로 기준점 데이터의 slide_extras 로 알려 준다 (GunAnim)
    first_person = (parts() + [model("revolver_round")] * 6 + [model("revolver_spent")] * 6 + [model("revolver_loader")]
                    + [model("hk416_casing")] * 4) + [model("hk416_muzzle_flash"), sights()]
    normal = {"type": "minecraft:select", "property": "minecraft:display_context",
              "cases": [{"when": ["firstperson_righthand", "firstperson_lefthand"],
                         "model": {"type": "minecraft:composite", "models": first_person}}],
              "fallback": {"type": "minecraft:composite", "models": parts() + [rounds(), sights()]}}
    showcase = {"type": "minecraft:composite", "models": parts("_side") + [rounds("_side"), sights("_side")]}
    dump({"model": {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:showcase",
                    "on_true": showcase, "on_false": normal}}, "items", "revolver.json")

    # ---- 기준점 데이터: HK416 의 것을 바탕으로 (오른손의 자리가 같다) 다른 것만 바꾼다
    def P(x, H, L):                                # 작성 좌표 -> 키운 뒤의 모델 좌표
        return g.P(*Z(x, H, L))
    # 두 팔을 뻗어 드는 총이라 눈에서 멀다: 조준하면 소총보다 작게 보인다
    refs["aim"] = {"sight_point": P(0, DOT_H, SIGHT_L), "eye_distance": 0.62, "fov_scale": 0.85}
    # 드는 자리: 소총보다 앞, 조금 위, 조금 가운데 쪽 {오른쪽, 위, 뒤} (블록)
    refs["firstperson_offset"] = [-0.16, 0.04, -0.2]
    refs["muzzle"] = P(0, BORE_H, MUZZLE_L)
    # 단발로 쏘는 총이라 한 발마다 총구가 크게 들려야 쏜 느낌이 난다. 어깨에 대지 않으므로 조준한 채로도 들린다
    # (소총의 들림은 1도 남짓이다. 2.4배로는 3도가 안 되어 티가 나지 않았다. 권총은 8도쯤 들려야 들린 것으로 보인다)
    refs["muzzle_flip"] = 10.5
    refs["aim_flip"] = 0.45
    # 손목으로 받는 들림: 5도 남짓 더 들렸다가 0.2초 안에 채듯이 돌아온다 (느리게 스르르 내려오면 안 된다)
    refs["flip_hold"] = 430.0
    # 도는 중심: 손목 (손잡이 바로 뒤 아래). 소총처럼 어깨 자리에 두면 총이 통째로 떠오를 뿐 총구가 들려 보이지 않는다
    # 회전식 권총: 총열이 손보다 한참 위에 있어서 총이 손안에서 뒤로 구르듯 크게 들린다. 도는 중심을 손잡이 아래쪽에 둔다
    refs["flip_pivot"] = [0.0, -0.22, 0.13]
    # 달리기 자세: 두 손으로 쥔 채 몸 가까이 당겨 총구를 앞 아래로 숙인다 (소총처럼 몸 앞에 가로질러 들 만큼 길지 않다).
    # 가벼운 총이라 발걸음에 맞춰 흔들리는 폭은 소총보다 작다
    refs["sprint"] = {"yaw": 20.0, "pitch": -36.0, "roll": -6.0, "shift": [-0.04, -0.27, 0.1],
                      "sway": 0.07, "bounce": 0.04, "nod": 2.0, "lean": 4.0}
    refs.pop("ejection_port", None)                # 쏠 때 탄피가 나오지 않는다
    refs.pop("selector", None)                     # 조정간이 없다 (단발 전용)
    # 노리쇠 레이어가 없다. 실린더(탄창 레이어) 뒤에 탄 여섯, 빈 탄피 여섯, 탄 묶음이 낱개의 레이어로 온다
    # (ReloadAnim.round, loader).
    # 탄피 레이어는 다른 총과 같은 짜임을 위해 두되 언제나 숨긴다 (GunAnim: cylinder 가 있으면)
    refs["anim"] = {"layers": ["body", "magazine"] + ["round"] * 6 + ["spent"] * 6 + ["loader"] + ["casing"] * 4 + ["muzzle_flash"],
                    "bolt_travel": 0.0, "muzzle": P(0, BORE_H, MUZZLE_L),
                    "casing_center": refs["anim"]["casing_center"], "eject_position": P(_SIDE, BORE_H, CYL_R)}
    refs.pop("parts", None)
    # 재장전: 실린더를 왼쪽으로 젖혀 빈 탄피를 털고 새 탄을 넣은 뒤 닫는다 (ReloadAnim 의 회전식 재장전).
    # axis = 실린더의 축, crane = 젖혀질 때 도는 축 (둘 다 {x, y}; z 는 쓰지 않는다), swing = 젖혀지는 각도,
    # hand = 실린더를 다루는 왼손의 자리 (실린더의 왼쪽 아래)
    refs.pop("reload", None)
    refs["cylinder"] = {"axis": P(0, CYL_H, _mid), "crane": P(CRANE[0], CRANE[1], _mid), "swing": SWING,
                        "hand": P(-1.9, CYL_H - 2.3, _mid + 0.4)}
    refs["reload_offset"] = [0.0, 0.0, 0.0]
    # 받치는 손: 손잡이를 쥔 오른손을 앞 아래에서 감싼다
    _left = refs["hands"]["left"]
    _center = P(-1.5, -7.4, 28.5)
    _left["hand_center"] = [round(v, 3) for v in _center]
    _left["rotation"] = [25, -30, 0]
    if "box" in _left:
        _left["box"] = {"from": [round(_center[0] - 4, 3), round(_center[1] - 4, 3), round(_center[2] - 4, 3)],
                        "to": [round(_center[0] + 4, 3), round(_center[1] + 4, 3), round(_center[2] + 20, 3)]}
    refs["mounts"] = {"muzzle": P(0, BORE_H, MUZZLE_L + 0.2)}
    refs.pop("sight_on_slide", None)
    refs.pop("slide_extras", None)
    refs.pop("part_alias", None)
    refs.pop("own_magazine", None)
    refs.pop("mount_rotations", None)
    refs["_comment"] = "좌표는 모델 단위(1/16 블록). blockbench/gen_revolver.py 가 만든다. 오른손의 자리는 HK416 과 같다."
    dump(refs, "gun", "revolver.json")

    print("texture", g.TEX, "sight", refs["aim"]["sight_point"], "offset", refs["reload_offset"], "left", _left["hand_center"])
