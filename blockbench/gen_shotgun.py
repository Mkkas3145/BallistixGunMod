"""펌프 샷건 모델 생성기. 12게이지 펌프액션 산탄총: 굵은 총열과 그 밑의 관 탄창, 앞뒤로 움직이는 나무 펌프, 나무 손잡이와 개머리판. 6발.

실행:  python gen_shotgun.py   (그다음 python gui_fit.py 로 인벤토리 아이콘 배치를 다시 계산한다)
결과:  models/item/shotgun.json              몸통 (총열, 관 탄창, 총몸, 개머리판)
       models/item/shotgun_pump.json         펌프와 거기 이어진 노리쇠 (쏜 뒤와 빈 총 재장전의 끝에 뒤로 갔다 온다)
       models/item/shotgun_shell.json        셸 하나 (재장전할 때 손에 들려 와 장전구로 들어간다)
       models/item/shotgun_casing.json       쏘고 난 빈 셸 (펌프를 당길 때 튀어나온다)
       models/item/shotgun_iron_sights.json  가늠쇠 구슬
       textures/item/shotgun.png, items/shotgun.json, gun/shotgun.json

좌표계와 도구는 gen_akm.py 와 같다: (x, H, L) = (좌우, 높이, 길이). 총열 축이 H = 0, 총구 끝이 L = 0, 뒤로 갈수록 L 이 커진다.
배치는 HK416 과 같다. 권총손잡이가 없어서 오른손은 개머리판의 손목을 쥔다 (기준점 데이터의 hands.right). 덩어리를 만드는 도구는 gen_revolver.py 의 것을 옮겨 왔다.
다른 총과 다른 점:
 - 탄창이 없다: 총열 밑의 관에 셸을 한 발씩 밀어 넣는다 (ReloadAnim 의 셸 재장전; 기준점 데이터의 pump)
 - 한 발 쏠 때마다 펌프를 당겼다 민다. 받치는 손이 펌프를 쥐고 같이 움직인다 (GunAnim.pump)
 - 총몸 오른쪽의 탄피 구멍은 실제로 뚫려 있다: 그 안의 노리쇠가 펌프와 함께 뒤로 가면 속이 보인다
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
g.MATS.update({
    "wood":        ((122, 70, 38, 255), 12),     # 호두나무: 펌프, 손잡이, 개머리판
    "wood_dark":   ((80, 45, 25, 255), 8),
    "steel":       ((46, 48, 56, 255), 11),      # 총열, 총몸: 푸른 기가 도는 검은 쇠
    "steel_dark":  ((30, 31, 37, 255), 8),       # 윗대, 방아쇠울, 덧쇠
    "steel_light": ((96, 98, 104, 255), 8),      # 노리쇠, 방아쇠, 핀
    "rubber":      ((22, 22, 24, 255), 5),       # 어깨받이
    "hull":        ((170, 40, 36, 255), 6),      # 셸의 붉은 몸통
    "hull_dark":   ((116, 26, 24, 255), 4),      # 셸의 오므린 앞끝
    "brass":       ((196, 160, 74, 255), 6),
})
_paint_plain = g.paint


def paint_grained(mat, w, h, shade):
    """재질의 결을 그려 넣는다. 나무는 긴 쪽으로 흐르는 나뭇결(밝고 어두운 줄, 드문드문 짙은 줄)과 잔 얼룩,
    쇠는 긴 쪽으로 난 가는 손질 자국과 잔 얼룩. 같은 타일은 언제나 같은 무늬가 나오게 씨앗을 타일에서 만든다.
    밋밋한 재질(|flat)은 건드리지 않는다: 면끼리 겹치는 자리에 쓰는 것이라 무늬가 있으면 이음매가 비친다."""
    img = _paint_plain(mat, w, h, shade)
    base = mat.split("|")[0]
    kind = "wood" if base.startswith("wood") else "steel" if base.startswith("steel") else None
    if kind is None or mat.endswith("|flat") or min(w, h) < 2:
        return img
    import random
    rng = random.Random(f"{mat}/{w}/{h}/{shade}")
    along_x = w >= h                                    # 결은 긴 쪽으로 흐른다
    lines = h if along_x else w
    length = w if along_x else h
    px = img.load()
    drift = 0.0
    for i in range(lines):
        if kind == "wood":
            drift = max(-9.0, min(9.0, drift * 0.55 + rng.uniform(-6.0, 6.0)))
            knots = []                                  # 짙은 줄: 줄의 한 토막만
            if rng.random() < 0.3:
                a = rng.randrange(length)
                knots.append((a, a + rng.randrange(max(2, length // 3), max(3, length))))
        else:
            drift = rng.uniform(-2.5, 2.5)
            knots = []
        for j in range(length):
            d = drift + rng.uniform(-2.0, 2.0) * (1.0 if kind == "wood" else 0.8)
            if any(a <= j < b for a, b in knots):
                d -= 13.0
            x, y = (j, i) if along_x else (i, j)
            r, gg, b, al = px[x, y]
            k = (1.0, 0.62, 0.36) if kind == "wood" else (1.0, 1.0, 1.05)       # 나무는 붉은 쪽이 더 크게 흔들린다
            px[x, y] = tuple(max(0, min(255, int(round(c + d * m)))) for c, m in zip((r, gg, b), k)) + (al,)
    return img


g.paint = paint_grained
WOOD, GRAIN = "wood|flat", "wood_dark|flat"     # 비스듬히 겹쳐 쌓는 나무 부품은 음영 없는 재질로 (겹친 자리에 줄이 생기지 않게)
BARREL_R = 0.52                    # 총열의 반지름 (12게이지라 소총보다 굵다)
TUBE_H = -1.22                     # 관 탄창 축의 높이 (총열 바로 밑)
TUBE_R = 0.5
RIB_TOP = 1.0                      # 총열 위 윗대의 윗면 (총몸의 윗면과 한 줄이다)
RECV_F, RECV_R = 17.35, 27.6       # 총몸의 앞끝, 뒤끝
RECV_LOW, RECV_TOP = -1.9, 0.8
RECV_W = 1.5
PORT_F, PORT_R = 19.5, 22.5        # 오른쪽 면의 탄피 구멍
PORT_LOW, PORT_TOP = -0.3, 0.46
LOAD_F, LOAD_R = 20.3, 24.2        # 밑면의 장전구
PUMP_F, PUMP_R = 5.6, 12.4         # 펌프 (앞에 있을 때)
PUMP_TRAVEL = 4.4                  # 펌프를 당기는 거리: 길게, 총몸 앞까지 끝까지 당긴다
SIGHT_H = 0.96                     # 조준선의 높이: 가늠쇠 구슬의 가운데 (총몸의 윗면 바로 위로 보인다)
TUBE_F = 3.7                       # 관 탄창의 앞끝 (마개): 총열보다 짧다
_SIDE = RECV_W / 2

# ================================================================ 몸통
group("shotgun")
g.HC = 0.0
# ---- 총열: 앞끝은 속이 빈 고리, 그 뒤는 통짜
ring("muzzle", "steel", 0.0, 0.6, BARREL_R, 0.15)
ring("bore", "dark", 0.12, 0.3, BARREL_R - 0.14, BARREL_R - 0.14)
ring("barrel", "steel", 0.55, RECV_F + 0.2, BARREL_R, BARREL_R)
# ---- 관 탄창: 총열 밑. 총열보다 짧고, 앞끝의 굵은 마개가 총열의 고리와 맞물린다
g.HC = TUBE_H
ring("tube", "steel", TUBE_F + 0.7, RECV_F + 0.2, TUBE_R, TUBE_R)
ring("tube_cap", "steel_dark", TUBE_F, TUBE_F + 0.95, TUBE_R + 0.09, TUBE_R + 0.09)
for _i in range(3):
    ring(f"tube_cap_groove_{_i}", "dark", TUBE_F + 0.16 + _i * 0.22, TUBE_F + 0.22 + _i * 0.22, TUBE_R + 0.094, 0.04)
g.HC = 0.0
ring("barrel_band", "steel_dark", TUBE_F + 0.95, TUBE_F + 1.6, BARREL_R + 0.08, 0.12)
sym("band_web", "steel_dark", TUBE_F + 0.97, TUBE_F + 1.58, TUBE_H - 0.1, -0.3, 0.5)
# ---- 총몸: 깎아 만든 쇳덩이. 오른쪽 면의 탄피 구멍은 실제로 뚫려 있다 (앞 덩이, 뒤 덩이, 구멍 밑, 구멍 왼쪽으로 나눠 쌓는다)
_C = 0.32                          # 윗모서리를 깎는 깊이 (윗면이 둥글어 보이게 크게)
sym("recv_front", "steel", RECV_F, PORT_F, RECV_LOW, RECV_TOP - _C, RECV_W)
sym("recv_rear", "steel", PORT_R, RECV_R, RECV_LOW, RECV_TOP - _C, RECV_W)
sym("recv_mid", "steel", PORT_F, PORT_R, RECV_LOW, PORT_LOW, RECV_W)
box("recv_mid_left", "steel", PORT_F, PORT_R, PORT_LOW, RECV_TOP - _C, -_SIDE, 0.2)
sym("recv_top", "steel", RECV_F, RECV_R, RECV_TOP - _C - 0.01, RECV_TOP, RECV_W - 2 * _C)
bevel("recv_top_bevel", "steel", RECV_F, RECV_R, RECV_TOP, RECV_W, _C)
# 구멍 속: 어둡다 (노리쇠가 뒤로 가면 드러난다)
box("port_back", "dark", PORT_F, PORT_R, PORT_LOW, PORT_TOP, 0.19, 0.215)
box("port_floor", "dark", PORT_F, PORT_R, PORT_LOW - 0.005, PORT_LOW + 0.02, 0.2, _SIDE - 0.01)
box("port_front", "dark", PORT_F - 0.005, PORT_F + 0.02, PORT_LOW, PORT_TOP, 0.2, _SIDE - 0.01)
box("port_rear", "dark", PORT_R - 0.02, PORT_R + 0.005, PORT_LOW, PORT_TOP, 0.2, _SIDE - 0.01)
box("port_roof", "dark", PORT_F, PORT_R, PORT_TOP - 0.02, PORT_TOP + 0.005, 0.2, _SIDE - 0.01)
# 총열이 박힌 앞머리의 테, 옆면의 핀
sym("recv_collar", "steel_dark", RECV_F - 0.12, RECV_F + 0.3, TUBE_H - TUBE_R - 0.12, BARREL_R + 0.14, 1.3)
for _i, (_l, _h) in enumerate(((24.4, -0.95), (26.3, -0.35))):
    octa(f"recv_pin_r_{_i}", "steel_light|flat", "x", (0, _h, _l), 0.22, _SIDE, _SIDE + 0.03)
    octa(f"recv_pin_l_{_i}", "steel_light|flat", "x", (0, _h, _l), 0.22, -_SIDE - 0.03, -_SIDE)
# 밑면의 장전구: 셸을 밀어 넣는 긴 구멍과 그 속의 받침판
sym("load_port", "dark", LOAD_F, LOAD_R, RECV_LOW - 0.02, RECV_LOW + 0.01, 1.04)
sym("lifter", "steel_dark", LOAD_F + 0.5, LOAD_R - 0.2, RECV_LOW - 0.035, RECV_LOW - 0.015, 0.7)
# ---- 방아쇠울과 방아쇠, 안전 단추
sym("trigger_plate", "steel_dark", 24.35, 28.5, RECV_LOW - 0.2, RECV_LOW + 0.02, 1.2)
GUARD = [(24.6, -2.05), (24.5, -3.0), (24.85, -3.6), (25.5, -3.82), (27.5, -3.82), (28.15, -3.5), (28.4, -2.05)]
for _i, (_a, _b) in enumerate(zip(GUARD, GUARD[1:])):
    bar(f"guard_{_i}", "steel_dark|flat", _a, _b, 0.2, -0.28, 0.28)
for _i, (_l, _h) in enumerate(GUARD[1:-1]):
    octa(f"guard_knee_{_i}", "steel_dark|flat", "x", (0, _h, _l), 0.22, -0.28, 0.28)
curved_trigger(26.75, -2.05)
octa("safety", "steel_light|flat", "x", (0, -1.55, 27.0), 0.3, -_SIDE - 0.03, _SIDE + 0.03)      # 가로지르는 안전 단추: 총몸 뒤쪽
# ---- 개머리판: 한 덩어리의 나무. 총몸 뒤에서 손으로 쥐는 가는 손목으로 내려갔다가, 뒤로 가며 깊어져 어깨받이에 이른다.
# 권총손잡이가 따로 없다: 손목 밑이 아래로 휘어 내려간 자리(반권총손잡이)를 쥔다
STOCK = [
    (RECV_R - 0.05, 0.2), (RECV_R + 0.25, 0.5), (28.5, 0.15), (29.6, -0.55), (30.7, -0.8),           # 총몸 뒤에서 손목으로 내려간다
    (32.2, -0.62), (33.2, -0.4), (43.0, -1.3),                                   # 윗등: 손목 뒤에서 조금 솟았다가 어깨받이로 내려간다
    (43.0, -5.85), (42.65, -6.13),                                               # 어깨받이의 아래끝 (모서리를 조금 친다)
    (36.8, -4.95), (33.9, -4.6), (33.2, -4.25),                                  # 밑변, 반권총손잡이의 불룩한 끝
    (32.4, -3.5), (30.9, -2.95), (28.6, -2.45), (RECV_R - 0.05, -2.1),           # 손목 밑: 방아쇠울 뒤로 올라간다
]
profile("stock", "wood", STOCK, -0.68, 0.68, t=0.5)
sym("stock_cap", "steel_dark", RECV_R - 0.1, RECV_R + 0.12, RECV_LOW - 0.22, 0.56, RECV_W - 0.04)
# 나뭇결: 개머리판을 따라 흐르는 가는 줄 (덩어리는 밋밋한 한 색이라 무늬 대신 줄을 얹는다)
for _i, (_a, _b) in enumerate((((34.2, -0.95), (42.6, -1.75)), ((33.4, -1.5), (39.5, -2.2)), ((35.5, -2.3), (42.7, -3.2)),
                               ((33.6, -2.7), (41.0, -3.75)), ((36.0, -3.6), (42.7, -4.7)), ((34.2, -3.9), (38.6, -4.55)),
                               ((29.2, -1.3), (32.6, -1.9)), ((29.8, -2.1), (32.4, -2.7)))):
    for _side, _x0, _x1 in (("r", 0.675, 0.695), ("l", -0.695, -0.675)):
        bar(f"stock_grain_{_i}_{_side}", GRAIN, _a, _b, 0.06, _x0, _x1)
# 어깨받이: 검은 고무판과 그 앞의 얇은 사이판
sym("butt_spacer", "steel_dark", 42.92, 43.06, -6.26, -1.26, 1.4)
sym("butt_pad", "rubber", 43.05, 43.7, -6.3, -1.22, 1.44)
# 멜빵 고리: 개머리판 밑, 관 마개 앞
sym("sling_rear", "steel_light", 39.2, 39.6, -5.95, -5.35, 0.26)
sym("sling_front", "steel_light", TUBE_F + 0.3, TUBE_F + 0.65, TUBE_H - TUBE_R - 0.5, TUBE_H - TUBE_R - 0.05, 0.26)

# ================================================================ 펌프: 관을 감싼 나무 손잡이와, 거기 이어진 대·노리쇠. 뒤로 PUMP_TRAVEL 만큼 움직인다
group("shotgun_pump")
capped("pump", "wood", PUMP_F, PUMP_R, TUBE_H - 0.98, -0.28, 1.76, 0.5, bottom=True)
sym("pump_top", "wood", PUMP_F + 0.02, PUMP_R - 0.02, -0.3, -0.02, 1.5)
for _i in range(10):               # 옆면의 가로 홈 (손이 미끄러지지 않게)
    both(f"pump_groove_{_i}", "wood_dark", PUMP_F + 0.45 + _i * 0.62, PUMP_F + 0.63 + _i * 0.62, TUBE_H - 0.42, -0.42, 0.875, 0.895)
g.HC = TUBE_H
ring("pump_nose", "steel_dark", PUMP_F - 0.3, PUMP_F + 0.05, TUBE_R + 0.16, 0.18)
ring("pump_tail", "steel_dark", PUMP_R - 0.05, PUMP_R + 0.3, TUBE_R + 0.16, 0.18)
g.HC = 0.0
# 펌프와 노리쇠를 잇는 대: 관 양옆을 지나 총몸 속으로 들어간다
both("action_bar", "steel_dark", PUMP_R - 0.1, PORT_F - 0.3, TUBE_H + 0.12, TUBE_H + 0.42, TUBE_R + 0.02, TUBE_R + 0.16)
# 노리쇠: 탄피 구멍을 메우고 있다가 펌프와 함께 뒤 덩이 속으로 들어간다
box("bolt", "steel_light", PORT_F + 0.05, PORT_R - 0.05, PORT_LOW + 0.05, PORT_TOP - 0.05, 0.25, _SIDE - 0.05)
box("bolt_extractor", "steel_dark", PORT_F + 0.05, PORT_F + 0.9, 0.0, 0.2, _SIDE - 0.055, _SIDE - 0.035)
box("bolt_line", "steel_dark", PORT_F + 1.6, PORT_F + 1.68, PORT_LOW + 0.06, PORT_TOP - 0.06, _SIDE - 0.055, _SIDE - 0.035)

# ================================================================ 셸: 재장전할 때 손에 들려 온다. 장전구에 닿은 자리(밑면에 반쯤 묻힌 채)에 그려 둔다
def shell(tag, ch, L0, used=False):
    """앞끝이 L0 인 셸 하나 (축의 높이 ch): 붉은 몸통, 놋쇠 밑동과 테, 뇌관. used 면 쏘고 난 것: 앞끝이 벌어져 속이 보인다."""
    rod(f"{tag}hull", "hull", L0 + 0.1, L0 + 1.12, 0.0, ch, 0.36, n=8)
    rod(f"{tag}base", "brass", L0 + 1.1, L0 + 1.55, 0.0, ch, 0.375, n=8)
    rod(f"{tag}rim", "brass", L0 + 1.52, L0 + 1.62, 0.0, ch, 0.43, n=8)
    rod(f"{tag}primer", "steel_light", L0 + 1.6, L0 + 1.635, 0.0, ch, 0.13, n=8)
    if used:
        rod(f"{tag}mouth", "hull", L0, L0 + 0.12, 0.0, ch, 0.37, n=8)
        rod(f"{tag}hollow", "dark", L0 - 0.012, L0 + 0.04, 0.0, ch, 0.28, n=8)
    else:
        rod(f"{tag}crimp", "hull_dark", L0, L0 + 0.12, 0.0, ch, 0.3, n=8)


SHELL_L, SHELL_H = 21.5, RECV_LOW - 0.08       # 장전구에 닿은 셸의 앞끝과 축의 높이
group("shotgun_shell")
shell("shell_", SHELL_H, SHELL_L)
# 쏘고 난 빈 셸: 탄피 모델(hk416_casing)과 같은 자리에 그린다 (GunAnim 이 그 자리를 기준으로 날린다)
group("shotgun_casing")
shell("casing_", 0.0, 19.5 - 0.81, used=True)

# ================================================================ 기계식 조준기: 총열 앞끝의 놋쇠 구슬 하나
group("shotgun_iron_sights")
sym("bead_base", "steel_dark", 0.45, 1.05, BARREL_R - 0.06, SIGHT_H - 0.12, 0.3)
rod("bead", "brass", 0.5, 0.95, 0.0, SIGHT_H, 0.16, n=8)
SIGHT_L = RECV_R - 0.6


# ================================================================ 내보내기
RES = g.RES


def dump(data, *path, indent="\t"):
    with open(os.path.join(RES, *path), "w", encoding="utf-8") as f:
        json.dump(data, f, indent=indent, ensure_ascii=False)


if __name__ == "__main__":
    with open(os.path.join(RES, "models", "item", "hk416.json"), encoding="utf-8") as f:
        display = json.load(f)["display"]          # 배치는 HK416 과 같다 (손의 자리를 맞춰 두었으므로). gui 는 gui_fit.py 가 다시 계산한다
    with open(os.path.join(RES, "gun", "hk416.json"), encoding="utf-8") as f:
        refs = json.load(f)

    every = list(g.elements)
    while True:                                    # 텍스처가 모자라면 키운다
        try:
            tex, pos = g.build()
            break
        except AssertionError:
            g.TEX *= 2
    tex.save(os.path.join(RES, "textures", "item", "shotgun.png"))
    bounds = GROUPS + [(None, len(every))]
    for (name, start), (_, end) in zip(bounds, bounds[1:]):
        g.elements[:] = every[start:end]
        dump(g.model(pos, [0, 0, 0], copy.deepcopy(display), "shotgun"), "models", "item", name + ".json", indent=None)
        print(name, end - start, "elements")
    g.elements[:] = every
    # 같은 평면에 겹친 면(깜빡임의 원인)을 찾아 살짝 물린다. 한 총을 이루는 모델들을 함께 본다
    import check_coplanar
    check_coplanar.fix([name for name, _ in GROUPS])

    # ---- 아이템 모델: 1인칭은 레이어 순서가 gun/shotgun.json 의 anim.layers 와 같아야 한다 (GunAnim 이 번호로 찾는다)
    def model(name):
        return {"type": "minecraft:model", "model": "ballistic:item/" + name}

    first_person = [model("shotgun"), model("shotgun_pump"), model("shotgun_shell")] + [model("shotgun_casing")] * 4 \
        + [model("hk416_muzzle_flash"), model("shotgun_iron_sights")]
    normal = {"type": "minecraft:select", "property": "minecraft:display_context",
              "cases": [{"when": ["firstperson_righthand", "firstperson_lefthand"],
                         "model": {"type": "minecraft:composite", "models": first_person}}],
              "fallback": {"type": "minecraft:composite",
                           "models": [model("shotgun"), model("shotgun_pump"), model("shotgun_iron_sights")]}}
    showcase = {"type": "minecraft:composite",
                "models": [model("shotgun_side"), model("shotgun_side_pump"), model("shotgun_side_iron_sights")]}
    dump({"model": {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:showcase",
                    "on_true": showcase, "on_false": normal}}, "items", "shotgun.json")

    # ---- 기준점 데이터: HK416 의 것을 바탕으로 (배치와 손의 자리가 같다) 다른 것만 바꾼다
    P = g.P
    # 가늠자가 없다: 총몸의 윗면 너머로 윗대 끝의 구슬을 본다
    # 눈은 다른 소총보다 조준점에 가깝다: 개머리판의 윗등이 조준선 바로 밑이라, 눈이 뒤에 있으면 그 나무가 화면 아래를 다 덮는다
    refs["aim"] = {"sight_point": P(0, SIGHT_H, SIGHT_L), "eye_distance": 0.36, "fov_scale": 0.8}
    refs["muzzle"] = P(0, 0, 0)
    refs["ejection_port"] = {"position": P(_SIDE, 0.4, 21.0), "direction": [1.0, 0.35, 0.25]}
    refs.pop("selector", None)                     # 조정간이 없다 (한 발씩만 쏜다)
    # 빈 셸은 쏠 때가 아니라 펌프를 끝까지 당겼을 때 튀어나온다 (casing_delay_ms)
    # 총구가 들렸다 내려온 뒤에(0.35초 남짓) 당기기 시작한다: 들리는 중에 당기면 반동을 받기도 전에 펌프질하는 것으로 보인다
    _delay, _back, _hold, _return = 380.0, 95.0, 45.0, 105.0
    refs["anim"] = {"layers": ["body", "pump", "shell", "casing", "casing", "casing", "casing", "muzzle_flash"],
                    "bolt_travel": 0.0, "muzzle": P(0, 0, 0),
                    "casing_center": refs["anim"]["casing_center"],
                    "eject_position": P(_SIDE - 0.1, 0.1, 21.0), "casing_delay_ms": _delay + _back * 0.8}
    # 펌프: 쏘고 delay 뒤에 back 동안 travel 만큼 당기고, hold 동안 머물렀다가, return 동안 민다 (밀리초, 모델 단위).
    # port = 셸을 장전구에 밀어 넣는 순간의 왼손 자리, shell = 그때 셸의 가운데 (셸 모델이 그려진 자리)
    refs["pump"] = {"travel": PUMP_TRAVEL, "delay_ms": _delay, "back_ms": _back, "hold_ms": _hold, "return_ms": _return,
                    "port": P(-0.5, SHELL_H - 4.2, SHELL_L + 1.2), "shell": P(0, SHELL_H, SHELL_L + 0.8),
                    # eject = 빈 총의 첫 셸을 탄피 구멍에 떨어뜨리는 순간의 왼손 자리 (총 위를 넘어온다), eject_shell = 구멍 안에 놓인 셸의 가운데
                    "eject": P(-1.5, 3.1, 24.2), "eject_shell": P(0.45, 0.08, (PORT_F + PORT_R) / 2)}
    # 어깨에 대고 쏘지만 한 발이 세다: 소총보다 크게 들린다
    refs["muzzle_flip"] = 1.5
    # 총구가 들릴 때 도는 중심: 눈 바로 앞 (손목 자리). 어깨 쪽에 두면 눈앞의 손목과 개머리판이 함께 솟아 화면을 덮는다.
    # 여기를 중심으로 돌면 총구만 들리고 개머리판은 아래로 내려간다
    refs["flip_pivot"] = [0.0, -0.1, 0.28]
    # 오른손: 권총손잡이가 없다. 손목 밑의 휘어 내려간 자리를 밑에서 감아쥔다 (손의 윗면이 개머리판의 윗등보다 낮아야 조준선을 가리지 않는다)
    _right = refs["hands"]["right"]
    _rc = P(0.3, -6.3, 30.7)
    _right["rotation"] = [40, 10, 0]              # 팔이 밑에서 가파르게 올라온다 (눕히면 정조준할 때 팔이 눈앞을 가린다)
    _right["hand_center"] = [round(v, 3) for v in _rc]
    if "box" in _right:
        _right["box"] = {"from": [round(_rc[0] - 4, 3), round(_rc[1] - 4, 3), round(_rc[2] - 4, 3)],
                         "to": [round(_rc[0] + 4, 3), round(_rc[1] + 4, 3), round(_rc[2] + 20, 3)]}
    # 한 발의 충격 전체를 키운다: 총이 어깨를 세게 밀고 화면이 크게 차인다 (muzzle_flip 은 그 위에 총구 들림만 더 키운다).
    # flip_slow 는 천천히 올라가 천천히 내려오는 들림: 무게가 실린 것처럼 보인다
    refs["kick"] = 3.3
    refs["flip_slow"] = 150.0
    refs.pop("parts", None)
    refs.pop("reload", None)
    refs["mounts"] = {}
    refs.pop("mount_rotations", None)
    # 받치는 손: 펌프의 가운데를 밑에서 쥔다
    _left = refs["hands"]["left"]
    _center = P(-1.5, TUBE_H - 3.7, (PUMP_F + PUMP_R) / 2 + 0.4)
    _left["hand_center"] = [round(v, 3) for v in _center]
    if "box" in _left:
        _left["box"] = {"from": [round(_center[0] - 4, 3), round(_center[1] - 4, 3), round(_center[2] - 4, 3)],
                        "to": [round(_center[0] + 4, 3), round(_center[1] + 4, 3), round(_center[2] + 20, 3)]}
    refs["_comment"] = "좌표는 모델 단위(1/16 블록). blockbench/gen_shotgun.py 가 만든다. 배치와 오른손의 자리는 HK416 과 같다."
    dump(refs, "gun", "shotgun.json")
    print("texture", g.TEX, "sight", refs["aim"]["sight_point"], "left", _left["hand_center"], "pump", refs["pump"])
