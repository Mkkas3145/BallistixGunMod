# 소리 출처

| 파일 | 출처 |
|---|---|
| `hk416_fire.ogg`, `hk416_fire_stereo.ogg` | 사용자 제공 `hk416_shot.wav` |
| `hk416_mag_out.ogg` | 사용자 제공 `2.wav` 전체 |
| `hk416_mag_in.ogg` | 사용자 제공 `1.wav` 전체 |
| `hk416_bolt_release.ogg` | 사용자 제공 `3.wav` 전체 |
| `hk416_mag_tap.ogg` | 사용자 제공 `1.wav` 의 0.098초 이후 (마지막 큰 소리만). 게임에서 더 작고 조금 높게 튼다 |

재장전 소리는 각각 두 벌이다: `*_stereo.ogg` 는 본인이 듣는 스테레오 원본, 이름만 있는 것은 다른 사람이 듣는 모노.

소리 파일 안에서 기준이 되는 순간까지의 시간은 `ReloadTiming` 의 `*_LEAD` 에 적혀 있다. 파일을 바꾸면 그 값도 다시 잰다.

`tools/make_reload_sounds.py` 는 예전에 쓰던 합성 스크립트이고 지금은 쓰지 않는다.
`sound_candidates/` 폴더는 비교해 들어 본 후보들이며 게임에는 포함되지 않는다.
