"""베레타 92 모델 생성기. 9mm 권총: 윗면이 트여 총열이 드러난 슬라이드, 손잡이 속으로 들어가는 탄창.

실행:  python gen_beretta.py   (그다음 python gui_fit.py 로 인벤토리 아이콘 배치를 다시 계산한다)
결과:  models/item/beretta.json           몸통 (총열, 틀, 방아쇠울과 방아쇠, 손잡이, 공이치기)
       models/item/beretta_slide.json     슬라이드 (쏠 때 뒤로 움직인다)
       models/item/beretta_iron_sights.json  가늠쇠·가늠자 (슬라이드와 같이 움직인다. 조준기 파츠를 달면 숨긴다)
       models/item/beretta_magazine.json  탄창 (손잡이 속에 들어 있고 바닥판만 보인다. 재장전 때 뽑혀 나온다)
       models/item/beretta_ext_magazine.json  대용량 탄창 (탄창 파츠를 달았을 때 기본 탄창 대신 보인다. 손잡이 밑으로 길게 나온다)
       models/item/ext_magazine_pistol.json, items/..., part/...  대용량 탄창 (권총) 아이템의 모델
       textures/item/beretta.png, items/beretta.json, gun/beretta.json

좌표계와 도구는 gen_red_dot.py 와 같다: (x, H, L) = (좌우, 높이, 길이). 뒤로 갈수록 L 이 커진다.
소총들과 같은 좌표계에서, 소총의 권총손잡이가 있는 바로 그 자리(L 28.5~31)에 이 권총의 손잡이를 둔다. 그래서 오른손의 자리가
소총과 같다. 권총은 그 손잡이 위에 슬라이드가 얹힌 것이 전부이므로 총열 축이 낮다 (H = BORE_H).
소총과 다른 것은 기준점 데이터(gun/beretta.json)에 적는다:
 - 드는 자리: 두 팔을 뻗어 드는 총이라 소총보다 앞에 든다 (firstperson_offset). 조준할 때도 눈에서 더 멀다 (aim.eye_distance)
 - 받치는 손: 손잡이를 쥔 오른손을 감싼다 (hands.left)
 - 탄창: 손잡이 속. 손잡이의 기울기를 따라 비스듬히 뽑히고 꽂힌다 (reload_offset, reload_tilt)
 - 발사 모드: 단발뿐이다 (조정간이 없다. ModItems 에서 단발 전용으로 등록한다)
파츠는 총구(소음기), 조준기(레드도트와 홀로그램 사이트; 권총용의 모델로 보인다), 탄창(대용량 탄창 (권총))을 달 수 있다.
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


# ================================================================ 몸통: 총열과 틀. 슬라이드가 물러나도 이것들은 제자리에 있다
group("beretta")
# ---- 총열: 슬라이드의 트인 윗면으로 드러난다. 총구는 앞머리 밖으로 조금 나온다
g.HC = BORE_H
ring("barrel", "steel", MUZZLE_L, OPEN_R + 0.3, BARREL_R, BARREL_R)
ring("muzzle_crown", "steel_dark", MUZZLE_L - 0.02, MUZZLE_L + 0.12, BARREL_R, 0.24)
ring("bore", "dark", MUZZLE_L - 0.04, MUZZLE_L + 0.3, 0.4, 0.4)
g.HC = -1.93
ring("guide_rod", "steel_dark", SLIDE_F - 0.05, SLIDE_F + 0.6, 0.2, 0.2)          # 총열 밑의 복좌 용수철 막대 끝 (앞머리의 앞면에 점으로 보인다)
g.HC = 0.0
# 총열 밑: 슬라이드의 두 팔 사이를 채운다 (비워 두면 위에서 내려다볼 때 총열 양옆과 아래로 속이 뚫려 보인다)
sym("barrel_bed", "frame_dark", SLIDE_F + 0.3, OPEN_R + 0.3, SLIDE_LOW + 0.02, BORE_H - 0.16, ARM_IN * 2 - 0.02)

# ---- 틀과 손잡이: 한 덩어리. 옆모습의 윤곽을 변으로 잇는다 (반시계 방향; 위는 슬라이드 밑에 닿는다)
_A, _B = strap(0, 0), strap(0, GRIP_LEN)                        # 손잡이 앞면의 위끝, 아래끝
_C = strap(3.3, GRIP_LEN)                                       # 뒤꿈치 (손잡이의 밑은 앞면과 직각이라 뒤로 갈수록 올라간다)
FRAME = [
    (32.6, SLIDE_LOW), (19.1, SLIDE_LOW),                   # 윗면: 슬라이드 뒤끝의 조금 뒤에서 앞끝까지
    (19.1, -2.65), (19.75, -3.2),                           # 앞끝: 밑이 비스듬히 깎여 있다
    (24.0, -3.2), (24.3, -3.5),                             # 총열 밑의 받침, 방아쇠 앞에서 조금 두꺼워진다
    (28.05, -3.5), _A,                                      # 방아쇠 위, 손잡이 앞면으로 꺾여 내려간다
    _B, _C,                                                 # 손잡이의 앞면과 밑
    strap(3.42, 4.6), strap(3.5, 2.8), strap(3.4, 1.2), strap(3.25, 0.35),   # 뒷등: 앞면과 거의 나란하다. 손바닥이 닿는 가운데만 아주 조금 불룩하고, 꼬리 밑에서 오목하게 들어간다
    (32.6, -3.3), (33.35, -3.1), (33.35, -2.7), (32.95, -2.35),  # 꼬리: 손아귀 위로 뻗은 턱 (틀과 한 덩어리다. 가는 막대를 따로 붙이면 레버처럼 보인다)
]
profile("frame", "frame", FRAME, -FRAME_W / 2, FRAME_W / 2, t=0.42)
# 틀의 옆면: 슬라이드가 타는 홈, 분해 레버(왼쪽)와 그 단추(오른쪽), 슬라이드 멈치(왼쪽), 핀
_FX = FRAME_W / 2
plate("frame_rail", "frame_dark", 19.4, 32.3, SLIDE_LOW - 0.2, SLIDE_LOW - 0.12, _FX)
octa("takedown_axis", "steel_dark", "x", (0, -2.78, 24.7), 0.4, -_FX - 0.1, -_FX + 0.01)
box("takedown", "steel_dark", 24.7, 25.6, -2.9, -2.66, -_FX - 0.16, -_FX + 0.01)
octa("takedown_button", "steel_dark", "x", (0, -2.75, 25.0), 0.36, _FX, _FX + 0.09)
box("slide_stop", "steel_dark", 25.9, 28.9, -2.66, -2.44, -_FX - 0.12, -_FX + 0.01)
box("slide_stop_pad", "steel_dark", 28.2, 28.9, -2.72, -2.38, -_FX - 0.24, -_FX - 0.1)
for _i, (_l, _h) in enumerate(((27.25, -3.08), (32.1, -2.95))):                 # 방아쇠 핀, 공이치기 핀
    octa(f"frame_pin_r_{_i}", "steel_light", "x", (0, _h, _l), 0.24, _FX, _FX + 0.04)
    octa(f"frame_pin_l_{_i}", "steel_light", "x", (0, _h, _l), 0.24, -_FX - 0.04, -_FX)
# ---- 공이치기: 슬라이드 뒤끝에 붙어 선 작은 몸통 위에, 구멍 뚫린 둥근 머리. 머리가 몸통에 걸쳐 있어 한 덩어리로 보인다
_HAMMER = (0, -1.08, SLIDE_R + 0.32)
sym("hammer_body", "steel_dark|flat", SLIDE_R - 0.02, SLIDE_R + 0.3, SLIDE_LOW, -1.25, 0.36)
octa("hammer_head", "steel_dark|flat", "x", _HAMMER, 0.7, -0.18, 0.18)
octa("hammer_hole_r", "dark", "x", _HAMMER, 0.26, 0.15, 0.2)
octa("hammer_hole_l", "dark", "x", _HAMMER, 0.26, -0.2, -0.15)
# ---- 방아쇠울: 둥그스름한 큰 울. 짧은 대를 이어 휘고, 이음마다 둥근 마디로 덮는다
_GT, _GW = 0.46, 0.9                                        # 대의 굵기, 폭
GUARD = [(24.4, -3.4), (24.15, -4.45), (24.45, -5.15), (25.1, -5.58), (27.65, -5.58), (28.3, -5.2), (28.75, -4.6)]
for _i, (_a, _b) in enumerate(zip(GUARD, GUARD[1:])):
    bar(f"guard_{_i}", "frame|flat", _a, _b, _GT, -_GW / 2, _GW / 2)
for _i, (_l, _h) in enumerate(GUARD[1:-1]):
    octa(f"guard_knee_{_i}", "frame|flat", "x", (0, _h, _l), _GT * 1.1, -_GW / 2, _GW / 2)
curved_trigger(27.0, -3.45)
# ---- 손잡이 옆판: 손잡이의 윤곽을 안으로 조금 들인 모양으로 도드라져 있다. 마름모꼴 그물 무늬, 가운데에 매끈한 둥근 표식, 나사 둘
_q0, _q1 = strap(0.33, 0.18), strap(0.33, GRIP_LEN - 0.4)
PANEL = [(_q0[0] + 0.28, _q0[1] + 0.02), (_q0[0], _q0[1] - 0.22), _q1, strap(2.95, GRIP_LEN - 0.4),
         strap(3.05, 4.6), strap(3.12, 2.8), strap(3.02, 1.2), strap(2.9, 0.55)]
for _side, _x0, _x1 in (("r", _FX - 0.02, PANEL_W / 2), ("l", -PANEL_W / 2, -_FX + 0.02)):
    profile(f"panel_{_side}", "poly", PANEL, _x0, _x1, t=0.5)
    _f0, _f1 = (PANEL_W / 2 - 0.004, PANEL_W / 2 + 0.024) if _side == "r" else (-PANEL_W / 2 - 0.024, -PANEL_W / 2 + 0.004)
    for _slope in (1, -1):
        hatch(f"panel_{_side}_hatch{'a' if _slope > 0 else 'b'}", "poly_dark", PANEL, _f0, _f1, _slope, 0.4, 0.07, 0.16)
    _m0, _m1 = (PANEL_W / 2, PANEL_W / 2 + 0.06) if _side == "r" else (-PANEL_W / 2 - 0.06, -PANEL_W / 2)
    octa(f"panel_{_side}_medal", "poly_mid|flat", "x", (0, strap(1.7, GRIP_LEN / 2 + 0.2)[1], strap(1.7, GRIP_LEN / 2 + 0.2)[0]), 1.0, _m0, _m1)
    for _i, (_l, _h) in enumerate((strap(0.9, 0.8), strap(2.55, GRIP_LEN - 0.95))):
        octa(f"panel_{_side}_screw_{_i}", "steel_light|flat", "x", (0, _h, _l), 0.34, _m0, _m1)
# 탄창 멈치: 방아쇠울과 손잡이가 만나는 곳의 둥근 단추 (양쪽)
octa("mag_button_r", "steel_dark", "x", (0, -4.75, 28.95), 0.56, _FX - 0.02, PANEL_W / 2 + 0.1)
octa("mag_button_l", "steel_dark", "x", (0, -4.75, 28.95), 0.56, -PANEL_W / 2 - 0.1, -_FX + 0.02)
# 손잡이 밑: 탄창이 빠진 뒤에 보이는 구멍의 입, 뒤꿈치의 끈 고리
sym("grip_well", "dark", STRAP[0] + 0.35, STRAP[0] + 2.35, STRAP[1] - GRIP_LEN - 0.03, STRAP[1] - GRIP_LEN + 0.07, 1.1, rot=_strap)
sym("lanyard", "steel_dark", STRAP[0] + 2.9, STRAP[0] + 3.3, STRAP[1] - GRIP_LEN - 0.3, STRAP[1] - GRIP_LEN + 0.05, 0.5, rot=_strap)

# ================================================================ 슬라이드: 쏠 때 통째로 뒤로 갔다 온다.
# 뒤쪽은 통짜이고 윗면이 둥글다. 앞쪽은 윗면이 트여 양옆의 낮은 팔과 총구를 감싼 앞머리만 있고, 그 사이로 총열이 드러난다
group("beretta_slide")
rounded("slide_rear", "slide", OPEN_R, SLIDE_R, SLIDE_LOW, SLIDE_TOP, SLIDE_W, ROUND)
rounded("slide_nose", "slide", SLIDE_F, OPEN_F, SLIDE_LOW, SLIDE_TOP, SLIDE_W, ROUND)
both("slide_arm", "slide", OPEN_F - 0.02, OPEN_R + 0.02, SLIDE_LOW, ARM_TOP, ARM_IN, _SIDE)
# 미끄럼 방지 골: 뒤쪽 통짜 부분의 옆면 아래쪽. 조금 누워 있다
for _i in range(10):
    plate(f"slide_groove_{_i}", "frame_dark", 27.3 + _i * 0.28, 27.42 + _i * 0.28, SLIDE_LOW + 0.15, -1.2, _SIDE,
          rot=("x", -10, (0, SLIDE_LOW + 0.15, 27.36 + _i * 0.28)))
# 안전 레버: 뒤쪽 양옆. 둥근 축에서 앞으로 뻗은 짧은 날개. 그 밑에 붉은 점
_SAFETY = (0, -0.98, 31.35)
octa("safety_axis_r", "steel_dark", "x", _SAFETY, 0.5, _SIDE, _SIDE + 0.1)
octa("safety_axis_l", "steel_dark", "x", _SAFETY, 0.5, -_SIDE - 0.1, -_SIDE)
both("safety", "steel_dark", _SAFETY[2] - 1.0, _SAFETY[2], _SAFETY[1] - 0.15, _SAFETY[1] + 0.15, _SIDE, _SIDE + 0.2,
     rot=("x", -8, _SAFETY))
plate("safety_dot", "red", 30.55, 30.71, -1.55, -1.39, _SIDE)
# 왼쪽 옆면의 각인: 글자만 그린 얇은 판 (바탕은 비운다)
box("mark", "mark:BERETTA 92", 20.8, 25.0, -1.87, -1.12, -_SIDE - 0.012, -_SIDE + 0.01, only=("west",))
box("port", "dark", OPEN_R + 0.1, OPEN_R + 1.7, -1.2, -0.56, _SIDE - 0.02, _SIDE + 0.022)        # 탄피가 나오는 구멍 (오른쪽)
box("extractor", "steel_dark", OPEN_R + 1.7, OPEN_R + 2.7, -1.0, -0.78, _SIDE - 0.01, _SIDE + 0.035)

# ================================================================ 기계식 조준기: 슬라이드 위에 붙어 있어 슬라이드와 같이 움직인다.
# 따로 떼어 낸 모델이다: 조준기 파츠(레드도트)를 달면 숨긴다 (그대로 두면 도트 사이트의 창 안에 가늠쇠와 가늠자가 겹쳐 보인다)
# 가늠쇠: 앞머리 위의 낮은 날.  가늠자: 뒤쪽에 가로로 얹힌 받침과 그 위의 두 기둥 (그 사이로 본다). 흰 점 셋
group("beretta_iron_sights")
FRONT_SIGHT_L = SLIDE_F + 0.6
# 가늠쇠의 윗변은 흰 점 바로 위에서 끝난다: 점 위로 날이 더 솟아 있으면 조준할 때 겨눈 곳을 가린다
sym("front_sight", "slide", FRONT_SIGHT_L - 0.3, FRONT_SIGHT_L + 0.3, SLIDE_TOP - 0.03, DOT_H + 0.1, 0.22)
box("front_dot", "white", FRONT_SIGHT_L + 0.3, FRONT_SIGHT_L + 0.322, DOT_H - 0.075, DOT_H + 0.075, -0.06, 0.06)
SIGHT_L = 31.0
sym("rear_sight_base", "slide", SIGHT_L - 0.45, SIGHT_L + 0.4, SLIDE_TOP - 0.03, SLIDE_TOP + 0.12, 1.06)
both("rear_sight", "slide", SIGHT_L - 0.32, SIGHT_L + 0.3, SLIDE_TOP + 0.1, SIGHT_H, 0.15, 0.5)
both("rear_dot", "white", SIGHT_L + 0.3, SIGHT_L + 0.322, DOT_H - 0.07, DOT_H + 0.07, 0.26, 0.38)

# ================================================================ 탄창: 손잡이의 앞쪽 속에 손잡이와 같은 기울기로 들어 있다.
# 평소에는 바닥판만 보인다. 재장전 때 손잡이의 축을 따라 뽑혀 나오면 몸통과 맨 위의 탄이 보인다
_MU0, _MU1 = 0.35, 2.35                                     # 탄창의 앞면, 뒷면 (손잡이 앞면에서 뒤로)
_MV = GRIP_LEN                                                  # 손잡이의 밑 (앞면의 위끝에서 아래로)


def _mag(name, mat, u0, u1, v0, v1, w, **kw):
    """손잡이의 기운 좌표로 놓는 상자: 앞면에서 뒤로 u0..u1, 앞면의 위끝에서 아래로 v0..v1."""
    sym(name, mat, STRAP[0] + u0, STRAP[0] + u1, STRAP[1] - v1, STRAP[1] - v0, w, rot=_strap, **kw)


def magazine(tag, extra):
    """탄창 하나. extra = 손잡이 밑으로 더 내려온 길이 (기본 탄창은 0: 바닥판만 보인다)."""
    low = _MV + extra
    _mag(f"{tag}body", "mag", _MU0, _MU1, -0.55, low, 1.1)
    _mag(f"{tag}front", "mag_shade", _MU0 - 0.05, _MU0 + 0.17, -0.53, low - 0.02, 0.74)
    _mag(f"{tag}back", "mag_shade", _MU1 - 0.17, _MU1 + 0.05, -0.53, low - 0.02, 0.74)
    for i in range(5 + int(extra / 0.9)):                   # 남은 탄을 보는 구멍
        for side in (-1, 1):
            box(f"{tag}hole_{i}_{'l' if side < 0 else 'r'}", "dark", STRAP[0] + _MU1 - 0.6, STRAP[0] + _MU1 - 0.38,
                STRAP[1] - low + 0.9 + i * 0.9, STRAP[1] - low + 1.18 + i * 0.9, *sorted((side * 0.54, side * 0.572)), rot=_strap)
    _mag(f"{tag}round", "brass", _MU0 + 0.3, _MU1 - 0.15, -0.6, -0.38, 0.5)
    _mag(f"{tag}round_tip", "copper", _MU0, _MU0 + 0.4, -0.58, -0.4, 0.42)
    if extra:
        # 손잡이 밑으로 드러난 부분: 손잡이와 같은 굵기의 덧씌우개가 감싸고 있다 (가는 탄창만 삐죽 나오지 않게)
        _mag(f"{tag}sleeve", "poly", 0.05, 3.25, _MV + 0.02, low - 0.05, FRAME_W - 0.06)
        for i in range(int(extra / 0.45)):
            for side in (-1, 1):
                box(f"{tag}sleeve_line_{i}_{'l' if side < 0 else 'r'}", "poly_dark", STRAP[0] + 0.3, STRAP[0] + 3.0,
                    STRAP[1] - low + 0.25 + i * 0.45, STRAP[1] - low + 0.37 + i * 0.45,
                    *sorted((side * ((FRAME_W - 0.06) / 2 - 0.01), side * ((FRAME_W - 0.06) / 2 + 0.024))), rot=_strap)
    _mag(f"{tag}floor", "poly_dark", -0.06, 3.36, low - 0.03, low + 0.32, FRAME_W + 0.1)
    _mag(f"{tag}floor_toe", "poly_dark", -0.3, 0.0, low + 0.1, low + 0.32, FRAME_W - 0.3)      # 바닥판 앞으로 내민 턱


group("beretta_magazine")
magazine("mag_", 0.0)

# ================================================================ 대용량 탄창: 손잡이 밑으로 길게 나온다
# 탄창 파츠(대용량 탄창 (권총))를 달면 기본 탄창 대신 이것이 보인다
MAG_EXTRA = 2.4
group("beretta_ext_magazine")
magazine("ext_", MAG_EXTRA)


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
    tex.save(os.path.join(RES, "textures", "item", "beretta.png"))
    bounds = GROUPS + [(None, len(every))]
    for (name, start), (_, end) in zip(bounds, bounds[1:]):
        g.elements[:] = every[start:end]
        dump(g.model(pos, [0, 0, 0], copy.deepcopy(display), "beretta"), "models", "item", name + ".json", indent=None)
        print(name, end - start, "elements")
    g.elements[:] = every
    # 같은 평면에 겹친 면(깜빡임의 원인)을 찾아 살짝 물린다. 한 총을 이루는 모델들을 함께 본다
    import check_coplanar
    check_coplanar.fix([name for name, _ in GROUPS])

    # ---- 아이템 모델: 1인칭은 레이어 순서가 gun/beretta.json 의 anim.layers 와 같아야 한다 (GunAnim 이 번호로 찾는다)
    def model(name):
        return {"type": "minecraft:model", "model": "ballistic:item/" + name}

    def parts(side=""):
        # 탄창 파츠를 달면 전용의 긴 탄창으로 바꿔 그린다
        return [model(f"beretta{side}"), model(f"beretta{side}_slide"),
                {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:magazine",
                 "on_true": model(f"beretta{side}_ext_magazine"), "on_false": model(f"beretta{side}_magazine")}]

    def sights(side=""):                           # 조준기 파츠를 달면 기계식 조준기를 숨긴다
        return {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:sight",
                "on_true": {"type": "minecraft:empty"}, "on_false": model(f"beretta{side}_iron_sights")}

    # 기계식 조준기는 이름 붙은 레이어들의 바로 뒤에 둔다 (숨기면 레이어가 하나 줄어들기 때문에 그 사이에 끼울 수 없다).
    # 슬라이드와 같이 움직여야 하므로 기준점 데이터의 slide_extras 로 알려 준다 (GunAnim)
    first_person = parts() + [model("hk416_casing")] * 4 + [model("hk416_muzzle_flash"), sights()]
    normal = {"type": "minecraft:select", "property": "minecraft:display_context",
              "cases": [{"when": ["firstperson_righthand", "firstperson_lefthand"],
                         "model": {"type": "minecraft:composite", "models": first_person}}],
              "fallback": {"type": "minecraft:composite", "models": parts() + [sights()]}}
    showcase = {"type": "minecraft:composite", "models": parts("_side") + [sights("_side")]}
    dump({"model": {"type": "minecraft:condition", "property": "minecraft:has_component", "component": "ballistic:showcase",
                    "on_true": showcase, "on_false": normal}}, "items", "beretta.json")

    # ---- 기준점 데이터: HK416 의 것을 바탕으로 (오른손의 자리가 같다) 다른 것만 바꾼다
    def P(x, H, L):                                # 작성 좌표 -> 키운 뒤의 모델 좌표
        return g.P(*Z(x, H, L))
    # 두 팔을 뻗어 드는 총이라 눈에서 멀다: 조준하면 소총보다 작게 보인다
    refs["aim"] = {"sight_point": P(0, DOT_H, SIGHT_L), "eye_distance": 0.46, "fov_scale": 0.85}
    # 드는 자리: 소총보다 앞, 조금 위, 조금 가운데 쪽 {오른쪽, 위, 뒤} (블록)
    refs["firstperson_offset"] = [-0.16, 0.04, -0.2]
    refs["muzzle"] = P(0, BORE_H, MUZZLE_L)
    # 단발로 쏘는 총이라 한 발마다 총구가 크게 들려야 쏜 느낌이 난다. 어깨에 대지 않으므로 조준한 채로도 들린다
    # (소총의 들림은 1도 남짓이다. 2.4배로는 3도가 안 되어 티가 나지 않았다. 권총은 8도쯤 들려야 들린 것으로 보인다)
    refs["muzzle_flip"] = 7.0
    refs["aim_flip"] = 0.45
    # 손목으로 받는 들림: 5도 남짓 더 들렸다가 0.2초 안에 채듯이 돌아온다 (느리게 스르르 내려오면 안 된다)
    refs["flip_hold"] = 270.0
    # 도는 중심: 손목 (손잡이 바로 뒤 아래). 소총처럼 어깨 자리에 두면 총이 통째로 떠오를 뿐 총구가 들려 보이지 않는다
    refs["flip_pivot"] = [0.0, -0.14, 0.16]
    # 달리기 자세: 두 손으로 쥔 채 몸 가까이 당겨 총구를 앞 아래로 숙인다 (소총처럼 몸 앞에 가로질러 들 만큼 길지 않다).
    # 가벼운 총이라 발걸음에 맞춰 흔들리는 폭은 소총보다 작다
    refs["sprint"] = {"yaw": 20.0, "pitch": -36.0, "roll": -6.0, "shift": [-0.04, -0.27, 0.1],
                      "sway": 0.07, "bounce": 0.04, "nod": 2.0, "lean": 4.0}
    refs["ejection_port"] = {"position": P(_SIDE + 0.1, -0.85, OPEN_R + 0.9), "direction": [1.0, 0.6, 0.2]}
    refs.pop("selector", None)                     # 조정간이 없다 (단발 전용)
    refs["anim"] = {"layers": ["body", "bolt", "magazine", "casing", "casing", "casing", "casing", "muzzle_flash"],
                    "bolt_travel": round(SLIDE_TRAVEL * SCALE, 3), "muzzle": P(0, BORE_H, MUZZLE_L),
                    "casing_center": refs["anim"]["casing_center"],        # 탄피 모델(hk416_casing)이 놓인 자리
                    "eject_position": P(_SIDE, -0.85, OPEN_R + 0.9)}
    refs.pop("parts", None)
    # 재장전은 SCAR 와 같은 방식 ("press"): 꽂은 뒤 당겨 보고, 빈 총이면 손이 그대로 올라가 엄지로 슬라이드 멈치를 누른다
    refs["reload"] = "press"
    # 탄창은 손잡이 속에 있다. 삽입구의 입은 손잡이의 밑이다 (HK416: 삽입구의 아랫면 H -4.4, 가운데 L 21.9).
    # 탄창을 쥐는 손은 바닥판을 손바닥으로 받치는 자리에 온다 (HK416 의 손은 삽입구에서 5 아래를 쥔다; 여기서는 2.5 아래)
    _tilt = _T
    _well = strap((_MU0 + _MU1) / 2, _MV)                    # 탄창 바닥의 가운데 (길이, 높이)
    _, _well_h, _well_l = Z(0, _well[1], _well[0])           # 키운 뒤의 자리
    refs["reload_offset"] = [0.0, round(_well_h + 4.4 + 2.5, 3), round(_well_l + 2.5 * math.sin(_tilt) - 21.9, 3)]
    refs["reload_tilt"] = GRIP_TILT                # 손잡이의 기울기를 따라 비스듬히 뽑고 꽂는다
    _, _catch_h, _catch_l = Z(0, -2.55, 28.55)               # 슬라이드 멈치의 엄지 받침
    refs["reload_catch_offset"] = [0.0, round(_catch_h, 3), round(_catch_l - 25.0, 3)]       # (HK416 의 노리쇠 멈치: H 0, L 25)
    refs["own_magazine"] = True                    # 탄창 파츠를 달아도 파츠의 모델을 붙이지 않는다 (위의 parts 가 그린다)
    # 받치는 손: 손잡이를 쥔 오른손을 앞 아래에서 감싼다
    _left = refs["hands"]["left"]
    _center = P(-1.5, -7.4, 28.5)
    _left["hand_center"] = [round(v, 3) for v in _center]
    _left["rotation"] = [25, -30, 0]
    if "box" in _left:
        _left["box"] = {"from": [round(_center[0] - 4, 3), round(_center[1] - 4, 3), round(_center[2] - 4, 3)],
                        "to": [round(_center[0] + 4, 3), round(_center[1] + 4, 3), round(_center[2] + 20, 3)]}
    # 조준기(권총용 도트 사이트)는 슬라이드 윗면, 가늠자 바로 앞에 올린다. 슬라이드에 붙은 것이라 쏠 때 슬라이드와 같이 움직인다
    refs["mounts"] = {"muzzle": P(0, BORE_H, MUZZLE_L + 0.2), "sight": P(0, SLIDE_TOP, SIGHT_L - 1.55)}
    refs["sight_on_slide"] = True
    # 이름 붙은 레이어 뒤에 붙은 총의 조건부 레이어 가운데 앞의 이만큼은 슬라이드와 같이 움직인다 (기계식 조준기)
    refs["slide_extras"] = 1
    # 레드도트를 달면 권총용의 작은 모델과 그 기준점으로 바꿔 읽는다 (다른 조준기는 달 수 없다: SightItem.fits)
    refs["part_alias"] = {"ballistic:red_dot": "ballistic:pistol_red_dot", "ballistic:holo_sight": "ballistic:pistol_holo"}
    refs.pop("mount_rotations", None)
    refs["_comment"] = "좌표는 모델 단위(1/16 블록). blockbench/gen_beretta.py 가 만든다. 오른손의 자리는 HK416 과 같다."
    dump(refs, "gun", "beretta.json")

    # ---- 대용량 탄창 (권총) 아이템: 인벤토리에서 보이는 모델. 이 총의 긴 탄창을 그대로 쓰되, 소총용 대용량 탄창(ext_magazine)의
    # 자리로 옮겨서 그 배치(display)를 같이 쓴다. 총에 끼웠을 때의 모습은 위의 beretta_ext_magazine 이 그린다 (own_magazine)
    def span(elements):
        return ([min(e["from"][i] for e in elements) for i in range(3)], [max(e["to"][i] for e in elements) for i in range(3)])

    with open(os.path.join(RES, "models", "item", "ext_magazine.json"), encoding="utf-8") as f:
        rifle = json.load(f)
    with open(os.path.join(RES, "models", "item", "beretta_ext_magazine.json"), encoding="utf-8") as f:
        item = json.load(f)
    (a0, a1), (b0, b1) = span(rifle["elements"]), span(item["elements"])
    move = [(a0[i] + a1[i]) / 2 - (b0[i] + b1[i]) / 2 for i in range(3)]
    for e in item["elements"]:
        for key in ("from", "to"):
            e[key] = [round(v + d, 4) for v, d in zip(e[key], move)]
        if "rotation" in e:
            e["rotation"]["origin"] = [round(v + d, 4) for v, d in zip(e["rotation"]["origin"], move)]
    item["display"] = copy.deepcopy(rifle["display"])
    dump(item, "models", "item", "ext_magazine_pistol.json", indent=None)
    dump({"model": model("ext_magazine_pistol")}, "items", "ext_magazine_pistol.json")
    dump({"_comment": "좌표는 파츠 모델(models/item/ext_magazine_pistol.json) 기준, 모델 단위(1/16 블록). blockbench/gen_beretta.py 가 만든다.",
          "slot": "magazine", "mount": [round(v + d, 3) for v, d in zip(P(0, -3.5, 29.8), move)]}, "part", "ext_magazine_pistol.json")
    print("texture", g.TEX, "sight", refs["aim"]["sight_point"], "offset", refs["reload_offset"], "left", _left["hand_center"])
