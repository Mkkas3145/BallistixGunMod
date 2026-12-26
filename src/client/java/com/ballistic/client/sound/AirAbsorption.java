package com.ballistic.client.sound;

/**
 * 소리가 먼 거리를 지나오면서 주파수마다 얼마나 줄어드는가.
 * <p>
 * 소리는 멀리 갈수록 작아지기만 하는 것이 아니라 높은 소리부터 사라진다.
 * <ul>
 * <li><b>공기 흡수</b> (ISO 9613-1): 공기 분자(산소, 질소)의 진동 완화로 소리가 흡수된다. 주파수가 높을수록 훨씬 많이 흡수된다.
 * 20도, 습도 50%, 1기압에서 100m 를 가면 1 kHz 는 약 0.5 dB, 4 kHz 는 약 3 dB, 8 kHz 는 약 10 dB 가 준다.</li>
 * <li><b>지면과 초목</b> (ISO 9613-2 의 초목 감쇠): 땅을 스치고 나무·풀을 지나면서 중·고음이 더 깎인다.
 * 길이 전부가 숲은 아니므로 표의 값의 일부만 쓰고, 초목을 지나는 거리는 200m 까지만 친다.</li>
 * </ul>
 * 그래서 가까이서는 "탕!" 하고 날카롭던 총성이 멀리서는 높은 소리가 다 빠진 "툭" 으로 들린다.
 */
public final class AirAbsorption {
	private static final double TEMPERATURE = 293.15;      // 20도
	private static final double HUMIDITY = 50.0;           // 상대 습도 (%)
	private static final double PRESSURE = 101.325;        // kPa
	/**
	 * 음색을 따질 때 한 블록을 몇 미터로 치는가. 게임의 거리는 실제보다 짧게 느껴진다 (100블록이면 이미 먼 곳이다).
	 * 실제 값(1)으로는 100블록에서 4 kHz 가 6 dB 밖에 안 줄어 가까운 총성과 거의 같게 들린다. 그래서 거리를 늘려서 친다.
	 */
	private static final double METRES_PER_BLOCK = 6.0;
	/** 길 가운데 초목을 지나는 몫, 초목 감쇠를 치는 가장 긴 거리 (미터). */
	private static final double FOLIAGE_SHARE = 0.35;
	private static final double FOLIAGE_MAX = 200.0;
	/** 초목을 지날 때의 감쇠 (dB/m): 옥타브의 중심 주파수와 그 값 (ISO 9613-2 표 A.1). */
	private static final double[] FOLIAGE_HZ = {63.0, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0};
	private static final double[] FOLIAGE_DB = {0.02, 0.03, 0.04, 0.05, 0.06, 0.08, 0.09, 0.12};

	private AirAbsorption() {
	}

	/** 공기 흡수 계수 (dB/m), ISO 9613-1. */
	public static double air(double f) {
		double t = TEMPERATURE / 293.15;
		double pa = PRESSURE / 101.325;
		double saturation = Math.pow(10.0, -6.8346 * Math.pow(273.16 / TEMPERATURE, 1.261) + 4.6151);
		double h = HUMIDITY * saturation / pa;                                        // 수증기의 몰 농도 (%)
		double oxygen = pa * (24.0 + 4.04e4 * h * (0.02 + h) / (0.391 + h));              // 산소의 완화 주파수
		double nitrogen = pa * Math.pow(t, -0.5) * (9.0 + 280.0 * h * Math.exp(-4.170 * (Math.pow(t, -1.0 / 3.0) - 1.0)));
		return 8.686 * f * f * (1.84e-11 / pa * Math.sqrt(t) + Math.pow(t, -2.5) * (
				0.01275 * Math.exp(-2239.1 / TEMPERATURE) / (oxygen + f * f / oxygen)
						+ 0.1068 * Math.exp(-3352.0 / TEMPERATURE) / (nitrogen + f * f / nitrogen)));
	}

	/** 초목을 지날 때의 감쇠 (dB/m). 옥타브 값 사이는 주파수의 로그로 잇는다. */
	public static double foliage(double f) {
		if (f <= FOLIAGE_HZ[0]) {
			return FOLIAGE_DB[0] * Math.max(f, 0.0) / FOLIAGE_HZ[0];        // 아주 낮은 소리는 거의 깎이지 않는다
		}
		for (int i = 1; i < FOLIAGE_HZ.length; i++) {
			if (f <= FOLIAGE_HZ[i]) {
				double t = Math.log(f / FOLIAGE_HZ[i - 1]) / Math.log(FOLIAGE_HZ[i] / FOLIAGE_HZ[i - 1]);
				return FOLIAGE_DB[i - 1] + (FOLIAGE_DB[i] - FOLIAGE_DB[i - 1]) * t;
			}
		}
		return FOLIAGE_DB[FOLIAGE_DB.length - 1];
	}

	/** 주파수 f 의 소리가 blocks 블록을 지나오면서 줄어드는 양 (dB). */
	public static double loss(double f, double blocks) {
		double distance = blocks * METRES_PER_BLOCK;
		return air(f) * distance + foliage(f) * FOLIAGE_SHARE * Math.min(distance, FOLIAGE_MAX);
	}
}
