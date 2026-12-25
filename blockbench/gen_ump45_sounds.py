"""UMP45 의 총성을 소리 묶음(Gamemaster Audio 의 Guns 폴더)의 재료를 섞어 만든다.

지금 게임은 이 스크립트의 결과를 쓰지 않는다: ump45_fire.wav 와 ump45_fire_suppressed.wav 는 따로 받은 녹음이다.
이 스크립트를 그대로 돌리면 그 녹음을 덮어쓰지 않도록 결과를 다른 이름(ump45_mix_*.wav)으로 낸다.

실행:  python gen_ump45_sounds.py "<Guns 폴더>"
결과:  이 폴더의 ump45_mix_fire.wav (보통), ump45_mix_fire_suppressed.wav (소음기)

재료와 섞는 법 (모두 소총(AR)의 소리로 만든다: gun_semi_auto_rifle_*, gun_rifle_*):
 보통 총성 = 반자동 소총 한 발(꼬리까지 있는 것)을 낮춘 것 (총 자체의 소리: 터지는 소리와 기계음)
           + 소총 한 발을 더 낮춰 낮은 소리만 남긴 것 (.45 의 묵직한 "쿵" 과 긴 울림)
           + 반자동 소총 한 발의 중간 높이만 (터지는 순간의 날카로움)
 소음기   = 소총 한 발을 낮추고 높은 소리를 걷어 낸 것 (소음기는 터지는 소리의 높은 쪽을 먹는다). 첫머리도 무디게 한다
           + 반자동 소총 한 발의 높은 소리만 작게 (노리쇠가 움직이는 금속음: 소음기를 달아도 이 소리는 남는다)
           + 반자동 소총의 꼬리만 (멀리 퍼지는 울림)
음높이는 길이를 늘이는 방식으로 낮춘다 (느리게 틀면 낮아진다). .45 는 9mm 보다 낮고 굵게 들려야 한다.
"""
import os
import sys

import numpy as np
import soundfile as sf
from scipy import signal

HERE = os.path.dirname(os.path.abspath(__file__))
RATE = 44100
LENGTH = 0.56          # 결과의 길이 (초). 다른 총의 총성과 비슷하게
LEAD = 0.020           # 맨 앞에서 터지는 순간까지 (초)


def load(folder, name, pitch=1.0):
    """재료 하나를 읽어 RATE 로 맞추고 음높이를 pitch 배로 바꾼다 (1 보다 작으면 낮고 길어진다). 스테레오 (n, 2)."""
    wave, rate = sf.read(os.path.join(folder, name))
    if wave.ndim == 1:
        wave = np.stack([wave, wave], axis=1)
    # rate 에서 RATE 로 바꾸면서, pitch 만큼 더 길게(느리게) 만든다
    up, down = int(round(RATE / pitch)), rate
    g = np.gcd(up, down)
    return signal.resample_poly(wave, up // g, down // g, axis=0)


def band(wave, low=None, high=None, order=2):
    if low:
        wave = signal.sosfilt(signal.butter(order, low, "highpass", fs=RATE, output="sos"), wave, axis=0)
    if high:
        wave = signal.sosfilt(signal.butter(order, high, "lowpass", fs=RATE, output="sos"), wave, axis=0)
    return wave


def place(wave, gain):
    """가장 큰 순간이 LEAD 에 오도록 놓고 LENGTH 로 자른다."""
    out = np.zeros((int(RATE * LENGTH), 2))
    peak = int(np.abs(wave.mean(axis=1)).argmax())
    start = peak - int(RATE * LEAD)
    piece = wave[max(start, 0):max(start, 0) + len(out)]
    offset = max(-start, 0)
    piece = piece[:len(out) - offset]
    out[offset:offset + len(piece)] = piece * gain
    return out


def finish(wave, peak, fade_from, drive):
    """앞은 짧게, 뒤는 fade_from 부터 끝까지 부드럽게 줄이고, 가장 큰 값을 peak 로 맞춘다.
    그 전에 drive 만큼 키워 부드럽게 눌러 준다 (큰 순간은 눌리고 울림은 따라 올라온다). 재료를 그냥 더하면 터지는 순간만
    크고 뒤가 금방 꺼져서, 다른 총의 총성보다 가늘고 작게 들린다."""
    wave = np.tanh(wave / np.abs(wave).max() * drive)
    n = len(wave)
    envelope = np.ones(n)
    head = int(RATE * 0.002)
    envelope[:head] = np.linspace(0.0, 1.0, head)
    start = int(RATE * fade_from)
    envelope[start:] = np.cos(np.linspace(0.0, np.pi / 2, n - start)) ** 2
    wave = wave * envelope[:, None]
    return wave * (peak / np.abs(wave).max())


if __name__ == "__main__":
    folder = sys.argv[1]
    # ---- 보통 총성
    gun = load(folder, "gun_semi_auto_rifle_shot_00_last_with_tail_01.wav", pitch=0.78)
    thump = band(load(folder, "gun_rifle_shot_02.wav", pitch=0.7), high=1500)
    crack = band(load(folder, "gun_semi_auto_rifle_shot_04.wav", pitch=0.84), low=1200, high=8000)
    # (낮은 소리를 너무 많이 얹으면 다른 총보다 크고 둔하게 들린다. 평균 세기와 음색이 다른 총과 비슷한 선에 오도록 맞춘 비율이다)
    shot = place(gun, 1.0) + place(thump, 0.45) + place(crack, 0.8)
    shot = finish(shot, 1.0, 0.30, 1.9)
    sf.write(os.path.join(HERE, "ump45_mix_fire.wav"), shot, RATE, subtype="PCM_16")
    # ---- 소음기
    muffled = band(load(folder, "gun_rifle_shot_02.wav", pitch=0.74), low=120, high=2400, order=3)
    action = band(load(folder, "gun_semi_auto_rifle_shot_04.wav", pitch=0.9), low=2200, high=7500)
    tail = band(load(folder, "gun_semi_auto_rifle_shot_00_tail_only_01.wav", pitch=0.8), high=4500)
    quiet = place(muffled, 1.0) + place(action, 0.22)
    # 꼬리는 터지는 순간이 따로 없으므로 맨 앞부터 그대로 얹는다
    quiet[:len(tail)] += tail[:len(quiet)] * 1.2
    # 첫머리를 무디게: 터지는 순간까지 조금 더 천천히 올라온다
    soft = int(RATE * 0.012)
    quiet[:soft] *= np.linspace(0.0, 1.0, soft)[:, None] ** 2
    quiet = finish(quiet, 0.6, 0.28, 2.4)
    sf.write(os.path.join(HERE, "ump45_mix_fire_suppressed.wav"), quiet, RATE, subtype="PCM_16")
    for name, wave in (("ump45_fire", shot), ("ump45_fire_suppressed", quiet)):
        mono = wave.mean(axis=1)
        at = int(np.abs(mono).argmax())
        spectrum = np.abs(np.fft.rfft(mono[at:at + int(RATE * 0.15)]))
        freq = np.fft.rfftfreq(len(mono[at:at + int(RATE * 0.15)]), 1 / RATE)
        print(name, "%.2fs" % (len(wave) / RATE), "peak %.2f at %dms" % (np.abs(wave).max(), at * 1000 / RATE),
              "centroid %dHz" % ((spectrum * freq).sum() / spectrum.sum()), "rms %.3f" % np.sqrt((mono ** 2).mean()))
