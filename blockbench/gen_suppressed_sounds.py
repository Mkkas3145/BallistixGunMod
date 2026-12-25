"""소음기를 단 총성: 원본 녹음(이 폴더의 suppressed_shot.wav)을 게임이 읽는 형식(ogg)으로 바꾼다.

실행:  python gen_suppressed_sounds.py
결과:  sounds/gun/hk416_fire_suppressed_stereo.ogg  쏜 본인에게 들리는 소리 (원본 그대로)
       sounds/gun/hk416_fire_suppressed.ogg         다른 사람에게 들리는 소리 (모노)

소리는 손대지 않는다: 자르지도, 키우지도 않는다.
다른 사람에게 들리는 쪽만 좌우를 합쳐 모노로 만든다. 게임은 모노 소리만 쏜 위치에서 방향과 거리가 느껴지게 들려준다.
"""
import os

import soundfile as sf

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "src", "main", "resources", "assets", "ballistic", "sounds", "gun")

if __name__ == "__main__":
    wave, rate = sf.read(os.path.join(HERE, "suppressed_shot.wav"))
    sf.write(os.path.join(OUT, "hk416_fire_suppressed_stereo.ogg"), wave, rate, format="OGG", subtype="VORBIS")
    mono = wave.mean(axis=1) if wave.ndim > 1 else wave
    sf.write(os.path.join(OUT, "hk416_fire_suppressed.ogg"), mono, rate, format="OGG", subtype="VORBIS")
    print("원본", wave.shape, rate, "%.2fs" % (len(wave) / rate), "peak %.2f" % abs(wave).max())
