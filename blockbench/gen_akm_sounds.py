"""AKM 의 소리: 원본 녹음(이 폴더의 akm_*.wav)을 게임이 읽는 형식(ogg)으로 바꾼다.

실행:  python gen_akm_sounds.py
결과:  sounds/gun/akm_fire_stereo.ogg, akm_fire_suppressed_stereo.ogg  쏜 본인에게 들리는 소리 (원본 그대로)
       sounds/gun/akm_fire.ogg, akm_fire_suppressed.ogg                다른 사람에게 들리는 소리 (모노)

akm_fire 는 보통 총성, akm_fire_suppressed 는 소음기를 달았을 때의 총성이다.

소리는 손대지 않는다: 자르지도, 키우지도 않는다.
다른 사람에게 들리는 쪽만 좌우를 합쳐 모노로 만든다. 게임은 모노 소리만 쏜 위치에서 방향과 거리가 느껴지게 들려준다.
"""
import os

import soundfile as sf

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "src", "main", "resources", "assets", "ballistic", "sounds", "gun")

if __name__ == "__main__":
    # 조정간을 돌리는 소리 (모든 총이 같이 쓴다). 돌리는 본인에게만 들리므로 원본 그대로 하나만 만든다
    wave, rate = sf.read(os.path.join(HERE, "fire_selector.wav"))
    sf.write(os.path.join(OUT, "fire_selector.ogg"), wave, rate, format="OGG", subtype="VORBIS")
    print("fire_selector", wave.shape, rate, "%.2fs" % (len(wave) / rate), "peak %.2f" % abs(wave).max())
    # 재장전: 노리쇠 후퇴(장전손잡이를 당김), 노리쇠 전진(놓음). 탄창을 빼고 끼우는 소리는 HK416 의 것을 같이 쓴다
    # scar_fire, scar_fire_suppressed: FN SCAR 의 총성 (보통, 소음기)
    for name in ("akm_fire", "akm_fire_suppressed", "akm_bolt_pull", "akm_bolt_release", "scar_fire", "scar_fire_suppressed",
                 "aug_fire", "aug_fire_suppressed",           # 슈타이어 AUG 의 총성 (보통, 소음기)
                 "g36c_fire", "g36c_fire_suppressed",         # HK G36C 의 총성 (보통, 소음기)
                 "mp5_fire", "mp5_fire_suppressed",           # HK MP5 의 총성 (보통, 소음기)
                 "vector_fire", "vector_fire_suppressed",     # KRISS 벡터의 총성 (보통, 소음기)
                 "ump45_fire", "ump45_fire_suppressed",
                 "beretta_fire", "beretta_fire_suppressed"):  # 베레타 92 의 총성 (보통, 소음기)      # HK UMP45 의 총성 (보통, 소음기)
        wave, rate = sf.read(os.path.join(HERE, name + ".wav"))
        sf.write(os.path.join(OUT, name + "_stereo.ogg"), wave, rate, format="OGG", subtype="VORBIS")
        mono = wave.mean(axis=1) if wave.ndim > 1 else wave
        sf.write(os.path.join(OUT, name + ".ogg"), mono, rate, format="OGG", subtype="VORBIS")
        print(name, wave.shape, rate, "%.2fs" % (len(wave) / rate), "peak %.2f" % abs(wave).max())
