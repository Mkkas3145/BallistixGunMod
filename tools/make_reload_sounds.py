"""HK416 재장전 소리를 합성한다 (녹음을 잘라 쓰지 않는다).

기준 소리(SOUND_SOURCES.md 참고)에서는 공진 주파수, 감쇠 시간, 대역별 세기만 재서 가져왔고,
소리 자체는 전부 여기서 만든다. 소리 안의 작은 사건들(버튼 딸깍, 긁힘, 걸림)은
ReloadAnim 의 키프레임 시각에 맞춰 놓는다.

사용: python tools/make_reload_sounds.py <출력 폴더(wav)>
"""
import json
import sys
from pathlib import Path

import numpy as np
import soundfile as sf

SR = 44100
RELOAD_SECONDS = 46 / 20.0  # GunStats.reloadTicks

# ReloadAnim 의 진행도 (0~1)
MAG_OUT, MAG_IN, MAG_TAP, BOLT_RELEASE = 0.20, 0.61, 0.70, 0.80


def at(progress, anchor):
    """애니메이션 진행도를 기준 사건으로부터의 초로 바꾼다."""
    return (progress - anchor) * RELOAD_SECONDS


# 기준 소리(사용자가 고른 재장전 녹음)에서 잰 공진 주파수 (Hz). 사건 네 개(A~D)를 따로 쟀다.
CATCH_MODES = [1507, 1808, 2454, 2756, 2971, 3229, 3531, 4349, 5297, 5512]  # A: 작은 딸깍
SLIDE_MODES = [1076, 1507, 1765, 2411, 2627, 3057, 4134, 5038, 7536]  # B: 길게 남는 울림
TAP_MODES = [1248, 1593, 2024, 2239, 2497, 2713, 3316, 3962, 4392, 4651, 6459]  # C: 날카로운 틱
SEAT_MODES = [1722, 2325, 3660, 4091, 4694, 5038, 5598, 6718, 7665, 8397, 8656]  # D: 가장 큰 충돌
BOLT_MODES = SEAT_MODES
# 기준 소리에는 700Hz 아래가 거의 없다 (1% 미만). 총몸 저음은 아주 조금만 남긴다.
BODY_MODES = [230, 340, 480, 640, 800, 1010]

# 기준 소리의 1/12 옥타브 세기 (사건 A~D). 잡음을 이 모양으로 깎아서 충돌음의 몸통으로 쓴다.
TEXTURE = json.loads((Path(__file__).parent / "reload_texture.json").read_text())


def color_of(freqs):
    return "A" if freqs is CATCH_MODES else "B" if freqs is SLIDE_MODES else "C" if freqs is TAP_MODES else "D"

# 기준 소리의 1/3 옥타브 대역 레벨 (dB, 가장 큰 대역 = 0). 합성한 소리의 음색을 여기에 맞춘다.
CENTERS = [200, 252, 317, 400, 504, 635, 800, 1008, 1270, 1600, 2016, 2540, 3200, 4032, 5080, 6400, 8063, 10159, 12800, 16127]
PROFILES = {
    "A": [-38.3, -34.8, -29.6, -25.3, -26.4, -22.6, -21.5, -17.0, -10.4, -8.4, -5.8, -1.4, 0.0, -5.8, -6.0, -7.6, -9.8, -6.5, -18.0, -32.0],
    "B": [-30.8, -36.3, -29.8, -30.1, -27.8, -22.0, -18.1, -15.2, -9.5, -5.2, -5.9, -0.2, 0.0, -7.2, -7.7, -13.2, -10.3, -14.4, -21.6, -30.4],
    "C": [-33.4, -35.8, -31.7, -26.4, -21.6, -13.3, -13.6, -4.8, -2.8, -4.2, 0.0, -1.2, -4.0, -1.3, -2.3, -3.3, -0.6, -9.5, -16.2, -22.2],
    "D": [-37.2, -29.4, -25.9, -24.2, -24.0, -15.9, -18.8, -8.5, -9.4, -3.0, -5.1, -3.3, -6.6, -3.0, 0.0, -2.5, -2.8, -8.4, -11.8, -16.0],
    "ALL": [-30.4, -31.6, -23.2, -22.0, -20.3, -14.8, -13.4, -8.2, -5.2, -1.6, -2.0, -0.9, -3.1, -0.3, 0.0, -0.1, -0.3, -6.3, -9.6, -13.3],
}


def match(x, profile, floor=-40.0):
    """소리의 대역별 세기를 기준 소리의 것에 맞춘다 (음색 맞추기)."""
    n = len(x)
    spectrum = np.fft.rfft(x)
    freq = np.fft.rfftfreq(n, 1 / SR)
    power = np.abs(spectrum) ** 2
    own = np.array([10 * np.log10(power[(freq >= c / 2 ** (1 / 6)) & (freq < c * 2 ** (1 / 6))].sum() + 1e-12) for c in CENTERS])
    target = np.array(PROFILES[profile], dtype=float)
    # floor: 250~1000Hz 가 이 값(dB)보다 작아지지 않게 한다. 기준 소리에는 없는 대역이지만,
    # 이게 없으면 힘 없이 빈 소리가 된다.
    target[1:8] = np.maximum(target[1:8], floor)
    gain = target - (own - own.max())
    gain = np.clip(gain - np.median(gain[9:16]), -30, 12)
    curve = np.interp(np.log(np.maximum(freq, 1)), np.log(CENTERS), gain)
    curve[freq < 150] = -40
    return np.fft.irfft(spectrum * 10 ** (curve / 20), n)


def cluster(rng, make, count, span, falloff=0.75):
    """큰 충돌은 한 번이 아니라 수십 ms 안에 여러 번 부딪힌다 (기준 소리의 가장 큰 사건이 그렇다)."""
    first = make()
    out = np.zeros(len(first) + int(span * SR) + 1)
    out[: len(first)] += first
    for k in range(1, count):
        hit = make()
        start = int(span * (k + rng.uniform(-0.25, 0.25)) / count * SR)
        out[start:start + len(hit)] += hit * falloff ** k * rng.uniform(0.7, 1.0)
    return out


def seconds(n):
    return np.arange(n) / SR


def bandpass_noise(rng, duration, low, high):
    n = int(duration * SR)
    spectrum = np.fft.rfft(rng.standard_normal(n))
    freq = np.fft.rfftfreq(n, 1 / SR)
    # 가장자리를 부드럽게 깎아서 울림(링잉)이 생기지 않게 한다
    gain = 1 / (1 + (low / np.maximum(freq, 1)) ** 6) / (1 + (freq / high) ** 6)
    out = np.fft.irfft(spectrum * gain, n)
    return out / (np.abs(out).max() + 1e-9)


def textured_noise(rng, duration, key):
    n = int(duration * SR)
    spectrum = np.fft.rfft(rng.standard_normal(n))
    freq = np.fft.rfftfreq(n, 1 / SR)
    curve = np.interp(np.log(np.maximum(freq, 1)), np.log(TEXTURE["centers"]), TEXTURE[key])
    curve[freq < 140] = -60
    out = np.fft.irfft(spectrum * 10 ** (curve / 20), n)
    return out / (np.abs(out).max() + 1e-9)


def modes(rng, freqs, duration, tau, tilt=0.5, spread=0.012, bright=1.0):
    """충격으로 울리는 금속: 감쇠하는 사인파의 합. 높은 음일수록 빨리 사라진다."""
    n = int(duration * SR)
    t = seconds(n)
    out = np.zeros(n)
    base = freqs[0]
    for f in freqs:
        f = f * (1 + rng.uniform(-spread, spread))
        decay = tau * (base / f) ** tilt * rng.uniform(0.8, 1.25)
        amp = rng.uniform(0.5, 1.0) * (f / base) ** (-0.12 / bright)
        # 가까운 두 음을 겹쳐서 순수한 사인파처럼 들리지 않게 한다 (맥놀이)
        for detune in (1.0, 1 + rng.uniform(0.004, 0.012)):
            out += amp * 0.5 * np.exp(-t / decay) * np.sin(2 * np.pi * f * detune * t + rng.uniform(0, 2 * np.pi))
    out *= 1 - np.exp(-t / 0.00025)
    return out / (np.abs(out).max() + 1e-9)


def thump(f0, f1, tau, duration=0.12):
    """묵직한 저음: 음이 떨어지면서 사라진다."""
    n = int(duration * SR)
    t = seconds(n)
    freq = f1 + (f0 - f1) * np.exp(-t / (tau * 0.6))
    phase = 2 * np.pi * np.cumsum(freq) / SR
    return np.sin(phase) * np.exp(-t / tau) * (1 - np.exp(-t / 0.0008))


def impact(rng, freqs, tau, crack=0.6, body=0.5, body_tau=0.022, bright=1.0, crack_tau=0.003):
    """금속 충돌 한 번: 순간 잡음 + 금속 울림 + 총몸 저음."""
    n = int(0.25 * SR)
    out = np.zeros(n)
    ring = modes(rng, freqs, 0.25, tau, bright=bright)
    out[: len(ring)] += ring
    # 몸통: 기준 소리의 음색으로 깎은 잡음. 사인파 몇 개만으로는 소리가 성겨서 비어 들린다.
    t = seconds(int(0.12 * SR))
    envelope = (0.7 * np.exp(-t / crack_tau) + 0.3 * np.exp(-t / (crack_tau * 4))) * (1 - np.exp(-t / 0.0002))
    burst = textured_noise(rng, 0.12, color_of(freqs)) * envelope
    out *= 0.45
    out[: len(burst)] += 1.5 * crack * burst
    if body > 0:
        low = modes(rng, BODY_MODES, 0.2, body_tau, tilt=0.3)
        out[: len(low)] += body * low
    return out


def scrape(rng, duration, low=1500, high=7000, rise=True):
    """금속이 금속을 타고 미끄러지는 소리: 걸렸다 풀렸다 하는 잡음."""
    n = int(duration * SR)
    noise = bandpass_noise(rng, duration, low, high)
    # 걸림-풀림: 수백 Hz 로 들쭉날쭉한 세기
    grains = np.interp(np.arange(n), np.arange(0, n, 90), rng.uniform(0.15, 1.0, len(range(0, n, 90))))
    shape = np.sin(np.linspace(0, np.pi, n)) ** 0.7
    if rise:
        shape *= np.linspace(0.45, 1.0, n)
    ring = np.convolve(noise * grains, modes(rng, SLIDE_MODES, 0.02, 0.004), "full")[:n]
    ring /= np.abs(ring).max() + 1e-9
    return (0.55 * noise * grains + 0.45 * ring) * shape


def handling(rng, duration=0.05, low=180, high=1300):
    """손이 닿는 둔한 소리."""
    n = int(duration * SR)
    return bandpass_noise(rng, duration, low, high) * np.hanning(n)


def spring(rng, duration=0.26):
    """완충 스프링이 떠는 소리 (노리쇠가 전진한 뒤 개머리판 쪽에서 남는 울림)."""
    n = int(duration * SR)
    t = seconds(n)
    out = np.zeros(n)
    for f in (640, 905, 1180, 1530, 1990, 2480):
        f = f * (1 + rng.uniform(-0.03, 0.03))
        freq = f * (1 + 0.22 * np.exp(-t / 0.035))
        out += rng.uniform(0.5, 1.0) * np.sin(2 * np.pi * np.cumsum(freq) / SR + rng.uniform(0, 6.28))
    out *= np.exp(-t / 0.065) * (1 - np.exp(-t / 0.004)) * (0.75 + 0.25 * np.sin(2 * np.pi * 57 * t))
    return out / (np.abs(out).max() + 1e-9)


class Clip:
    def __init__(self, duration, lead, profile, floor=-14.0, drive=2.2):
        self.profile = profile
        self.floor = floor
        self.drive = drive
        self.data = np.zeros(int(duration * SR))
        self.lead = lead

    def add(self, time, signal, gain=1.0):
        """time: 기준 사건(탄창이 빠지는·꽂히는 순간)으로부터의 초."""
        start = int((self.lead + time) * SR)
        if start < 0:
            signal = signal[-start:]
            start = 0
        end = min(len(self.data), start + len(signal))
        self.data[start:end] += gain * signal[: end - start]

    def finish(self, rng, peak):
        x = self.data
        # 작은 방의 짧은 울림: 완전히 마른 합성음처럼 들리지 않게 한다
        n = int(0.2 * SR)
        room = bandpass_noise(rng, 0.2, 900, 8000) * np.exp(-seconds(n) / 0.033)
        room[: int(0.004 * SR)] = 0
        wet = np.convolve(x, room, "full")[: len(x)]
        x = x + 0.10 * wet * (np.abs(x).max() / (np.abs(wet).max() + 1e-9))
        x = match(x, self.profile, self.floor)
        x = np.tanh(self.drive * x / np.abs(x).max()) / np.tanh(self.drive)
        fade = int(0.02 * SR)
        x[-fade:] *= np.linspace(1, 0, fade)
        return x * peak


def mag_out(rng):
    clip = Clip(0.55, 0.10, "A")
    # 0.17: 손이 탄창을 쥔다
    clip.add(at(0.17, MAG_OUT) - 0.02, handling(rng), 0.10)
    clip.add(at(0.17, MAG_OUT) + 0.012, impact(rng, TAP_MODES, 0.004, crack=0.3, body=0.2), 0.10)
    # 0.20: 탄창 멈치 버튼 → 걸쇠가 풀리는 딸깍
    clip.add(0.0, impact(rng, CATCH_MODES, 0.007, crack=0.7, body=0.25), 0.80)
    clip.add(0.011, impact(rng, CATCH_MODES, 0.004, crack=0.4, body=0.0), 0.28)
    # 0.20~0.235: 탄창이 삽입구를 타고 빠진다
    slide = at(0.235, MAG_OUT)
    clip.add(0.012, scrape(rng, slide, rise=False), 0.34)
    # 삽입구를 벗어나며 벽을 한 번 친다 + 빈 삽입구의 낮은 울림
    clip.add(slide, impact(rng, SEAT_MODES, 0.006, crack=0.5, body=0.3, body_tau=0.025), 0.42)
    clip.add(slide + 0.004, thump(260, 170, 0.022), 0.05)
    return clip.finish(rng, 0.5)


def mag_in(rng):
    clip = Clip(0.70, 0.18, "ALL", floor=-8.0, drive=3.0)
    # 0.575: 탄창 끝이 삽입구 입구에 닿는다
    aligned = at(0.575, MAG_IN)
    # 기준 소리처럼 작은 딸깍 세 번이 점점 커지다가 마지막에 크게 걸린다
    clip.add(at(0.54, MAG_IN), impact(rng, CATCH_MODES, 0.008, crack=0.6, body=0.2), 0.30)
    clip.add(aligned, impact(rng, SLIDE_MODES, 0.010, crack=0.6, body=0.3), 0.40)
    clip.add(-0.035, impact(rng, TAP_MODES, 0.006, crack=0.7, body=0.2), 0.48)
    # 0.575~0.61: 밀어 올린다
    clip.add(aligned + 0.006, scrape(rng, -aligned - 0.004), 0.36)
    # 0.61: 끝까지 들어가 멈치가 걸린다. 탄창이 총몸을 치는 묵직한 소리 + 멈치의 딸깍
    clip.add(0.0, cluster(rng, lambda: impact(rng, SEAT_MODES, 0.011, crack=1.3, body=0.6, body_tau=0.02, crack_tau=0.007), 5, 0.045, 0.9), 1.0)
    clip.add(0.0, thump(260, 150, 0.03), 0.45)
    clip.add(0.007, impact(rng, CATCH_MODES, 0.008, crack=0.6, body=0.0), 0.5)
    # 0.64: 눌렸던 탄창이 제자리로 내려앉는다 + 안의 탄이 떠는 소리
    settle = at(0.64, MAG_IN)
    clip.add(settle, impact(rng, CATCH_MODES, 0.004, crack=0.35, body=0.2), 0.16)
    clip.add(0.02, bandpass_noise(rng, 0.06, 3500, 9000) * np.exp(-seconds(int(0.06 * SR)) / 0.014), 0.07)
    return clip.finish(rng, 0.95)


def mag_tap(rng):
    clip = Clip(0.34, 0.02, "C", floor=-9.0, drive=2.6)
    # 손바닥이 탄창 바닥을 친다: 둔한 살 소리 + 탄창이 멈치에 부딪혀 떠는 금속음
    clip.add(-0.003, handling(rng, 0.035, 150, 900), 0.16)
    clip.add(0.0, thump(240, 150, 0.028), 0.45)
    clip.add(0.002, impact(rng, TAP_MODES, 0.007, crack=0.6, body=0.3), 0.8)
    clip.add(0.016, impact(rng, CATCH_MODES, 0.005, crack=0.3, body=0.0), 0.22)
    clip.add(0.031, impact(rng, CATCH_MODES, 0.003, crack=0.25, body=0.0), 0.09)
    return clip.finish(rng, 0.75)


def bolt_release(rng):
    clip = Clip(0.62, 0.02, "D", floor=-8.0, drive=3.0)
    # 0.80: 손바닥이 노리쇠 멈치를 친다
    clip.add(-0.003, handling(rng, 0.03, 200, 1200), 0.10)
    clip.add(0.0, impact(rng, CATCH_MODES, 0.005, crack=0.6, body=0.3), 0.40)
    # 노리쇠 뭉치가 스프링에 밀려 달려 나간다
    travel = 0.034
    run = scrape(rng, travel, 900, 5000)
    clip.add(0.004, run, 0.30)
    # 약실을 닫으며 꽝: 이 소리가 가장 크고 길게 울린다
    clip.add(travel, cluster(rng, lambda: impact(rng, BOLT_MODES, 0.013, crack=1.4, body=0.6, body_tau=0.02, bright=1.3, crack_tau=0.007), 5, 0.045, 0.9), 1.0)
    clip.add(travel, thump(250, 140, 0.04, 0.2), 0.5)
    clip.add(travel + 0.006, impact(rng, SEAT_MODES, 0.009, crack=0.5, body=0.0), 0.40)
    # 높은 쇳소리 여운 + 완충 스프링
    clip.add(travel + 0.002, modes(rng, [4371, 6100, 7800, 10300], 0.2, 0.03, tilt=0.4), 0.16)
    clip.add(travel + 0.012, spring(rng), 0.15)
    return clip.finish(rng, 0.97)


SOUNDS = {"mag_out": mag_out, "mag_in": mag_in, "mag_tap": mag_tap, "bolt_release": bolt_release}
VARIANTS = 3

if __name__ == "__main__":
    out = Path(sys.argv[1])
    out.mkdir(parents=True, exist_ok=True)
    for index, (name, make) in enumerate(SOUNDS.items()):
        for variant in range(1, VARIANTS + 1):
            rng = np.random.default_rng(416 + index * 100 + variant)
            sf.write(out / f"hk416_{name}_{variant}.wav", make(rng), SR, subtype="PCM_16")
    # 한 번의 재장전을 통째로 들어 보는 미리듣기 (빈 총 재장전)
    rng = np.random.default_rng(1)
    preview = np.zeros(int((RELOAD_SECONDS + 0.5) * SR))
    for name, anchor, lead in (("mag_out", MAG_OUT, 0.10), ("mag_in", MAG_IN, 0.18), ("mag_tap", MAG_TAP, 0.02),
                               ("bolt_release", BOLT_RELEASE, 0.02)):
        clip = SOUNDS[name](rng)
        start = int((anchor * RELOAD_SECONDS - lead) * SR)
        preview[start:start + len(clip)] += clip
    sf.write(out / "reload_preview.wav", np.clip(preview, -1, 1), SR, subtype="PCM_16")
