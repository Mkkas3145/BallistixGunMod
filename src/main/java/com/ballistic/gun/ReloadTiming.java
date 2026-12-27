package com.ballistic.gun;

import java.util.List;

import net.minecraft.sounds.SoundEvent;

/**
 * 재장전 중 소리가 나는 순간. 클라이언트의 모션(ReloadAnim)과 서버의 소리 재생이 같은 값을 쓴다.
 * 맨 위의 상수들은 AR 계열(HK416)의 값이다. 총마다 다른 시간표는 Profile 로 정한다 (ModItems 에서 만든다).
 * 진행도는 재장전 전체를 0~1 로 본 값이고, LEAD 는 소리 파일 안에서 그 순간이 나오기까지의 시간(초)이다.
 * 소리 파일을 바꾸면 LEAD 도 다시 재야 한다.
 */
public final class ReloadTiming {
	public static final float MAG_OUT = 0.20F;
	public static final float MAG_IN = 0.61F;
	public static final float MAG_TAP = 0.70F;
	public static final float BOLT_RELEASE = 0.80F;

	public static final float MAG_OUT_LEAD = 0.028F;
	public static final float MAG_IN_LEAD = 0.105F;
	public static final float MAG_TAP_LEAD = 0.007F;
	public static final float BOLT_RELEASE_LEAD = 0.023F;

	/** 탄창 바닥 치기는 탄창 꽂기 소리의 뒷부분을 더 작고 조금 높게 튼다. */
	public static final float MAG_TAP_VOLUME = 0.55F;
	public static final float MAG_TAP_PITCH = 1.08F;

	/**
	 * 재장전 중에 나는 소리 하나. progress 는 그 순간의 진행도, lead 는 소리 파일 안에서 그 순간이 나오기까지의 시간(초):
	 * 그만큼 일찍 틀기 시작한다. sound 는 다른 사람에게 들리는 것(모노), soundLocal 은 본인에게 들리는 것(스테레오).
	 * emptyOnly 면 빈 총에서 시작한 재장전에서만 난다.
	 */
	public record Cue(float progress, float lead, SoundEvent sound, SoundEvent soundLocal, float volume, float pitch, boolean emptyOnly) {
	}

	/**
	 * 재장전 한 가지의 시간표. 총마다, 그리고 빈 총인지에 따라 다를 수 있다 (GunStats).
	 * 진행도는 그 재장전 전체를 0~1 로 본 값이다: 탄창이 빠지기 시작 / 새 탄창이 꽂힘(이때 탄이 들어간다) /
	 * 꽂은 뒤의 확인 동작 / 노리쇠가 전진. cues 는 그동안 나는 소리들.
	 */
	public record Profile(float magOut, float magIn, float magTap, float boltRelease, List<Cue> cues) {
	}

	/*
	 * 화염 방사기의 연료통 교체 (진행도 0~1, 전체 TANK_TICKS). 통을 돌려 풀고 -> 내려 빼고 -> 새 통을 밀어 올리고 -> 돌려 잠근다.
	 * 1인칭 모션(ReloadAnim)이 이 값으로 키프레임을 잡는다. 새 통이 자리에 들어가는 순간(TANK_IN)에 연료가 찬다.
	 */
	public static final int TANK_TICKS = 60;
	public static final float TANK_UNLOCK = 0.215F;
	public static final float TANK_OUT = 0.25F;
	public static final float TANK_IN = 0.62F;
	public static final float TANK_LOCK = 0.72F;

	/*
	 * AKM 의 시간표 (초). 탄창을 다루는 부분은 탄이 남았든 비었든 같은 빠르기이고, 빈 총이었으면 그 뒤에
	 * 장전손잡이를 당기는 동작이 제 시간만큼 더 붙는다 (같은 시간 안에 구겨 넣지 않는다).
	 * 1인칭 모션(ReloadAnim)이 이 값으로 키프레임을 잡는다.
	 */
	/** 탄이 남은 채 하는 재장전 / 빈 총의 재장전에 걸리는 시간 (틱). */
	public static final int AK_TICKS = 52;
	public static final int AK_EMPTY_TICKS = 74;
	/** 빈 총 재장전: 탄창을 다 다룬 시각 / 손이 장전손잡이에 닿아 당기기 시작 / 끝까지 당김 / 놓음 / 노리쇠가 닫힘 / 손을 떼고 총이 가라앉음. */
	public static final float AK_MAG_DONE = 1.92F;
	public static final float AK_PULL_START = 2.37F;
	public static final float AK_PULL_END = 2.67F;
	public static final float AK_RELEASE = 2.75F;
	public static final float AK_CLOSED = 2.92F;
	public static final float AK_SETTLED = 3.2F;

	/** AKM 빈 총 재장전에서, 초를 진행도로. */
	public static float akEmpty(float seconds) {
		return seconds * 20.0F / AK_EMPTY_TICKS;
	}

	/*
	 * MP5 의 시간표 (초). 탄이 남았으면 AR 처럼 탄창만 간다 (MP5_TICKS). 빈 총이면 먼저 장전손잡이를 당겨 홈에 걸고,
	 * 탄창을 갈고(AR 과 같은 빠르기), 손잡이를 쳐서 내린다. 앞뒤로 동작이 붙는 만큼 더 오래 걸린다.
	 */
	public static final int MP5_TICKS = 46;
	public static final int MP5_EMPTY_TICKS = 62;
	/** 빈 총 재장전: 손잡이를 당기기 시작 / 끝까지 당김(여기서 위로 돌려 건다) / 탄창을 다루기 시작 / 손잡이를 침 / 노리쇠가 닫힘. */
	public static final float MP5_PULL_START = 0.22F;
	public static final float MP5_PULL_END = 0.40F;
	public static final float MP5_MAG_START = 0.40F;
	public static final float MP5_SLAP = 2.47F;
	public static final float MP5_CLOSED = 2.53F;

	/** MP5 빈 총 재장전에서, 초를 진행도로. */
	public static float mp5Empty(float seconds) {
		return seconds * 20.0F / MP5_EMPTY_TICKS;
	}

	/** MP5 빈 총 재장전에서, 탄창을 다루는 부분의 진행도(탄이 남은 채 하는 재장전의 진행도)를 전체의 진행도로. */
	public static float mp5Mag(float progress) {
		return mp5Empty(MP5_MAG_START + progress * MP5_TICKS / 20.0F);
	}

	/*
	 * ---- 한 발씩 넣는 재장전 (회전식 권총). 넣을 탄 수 n 에 따라 길이가 달라진다 (초):
	 *   여는 부분(ROUNDS_OPEN): 총을 당겨 와 실린더를 젖히고(ROUNDS_SWING 에 여는 소리, ROUNDS_SPIN 에 돌아가는 소리),
	 *                           밀대를 쳐서 빈 탄피를 털고(ROUNDS_EJECT), 총구를 숙인다
	 *   한 발마다(ROUNDS_EACH): 손이 탄을 가져와 밀어 넣는다. 시작하고 ROUNDS_SEAT 뒤에 탄이 들어간다 (이때 장탄수가 하나 는다)
	 *   닫는 부분(ROUNDS_CLOSE): 실린더를 밀어 닫고(ROUNDS_SHUT 에 딸깍) 다시 겨눈다
	 * 묶음 장전 (bulk): 빈 총이고 실린더를 다 채울 만큼 탄약이 있으면, 한 발씩 넣는 대신 여섯 발을 문 묶음(스피드로더)을 한 번에
	 * 밀어 넣는다. 한 발마다의 부분이 ROUNDS_BULK 하나로 바뀌고, 그 안의 ROUNDS_BULK_SEAT 에 여섯 발이 한꺼번에 들어간다.
	 */
	public static final float ROUNDS_OPEN = 1.25F;
	public static final float ROUNDS_EACH = 0.42F;
	public static final float ROUNDS_CLOSE = 0.85F;
	public static final float ROUNDS_SWING = 0.46F;
	public static final float ROUNDS_SPIN = 0.60F;
	public static final float ROUNDS_EJECT = 0.84F;
	public static final float ROUNDS_SEAT = 0.27F;
	public static final float ROUNDS_SHUT = 0.26F;
	public static final float ROUNDS_BULK = 1.15F;
	public static final float ROUNDS_BULK_SEAT = 0.42F;

	/*
	 * ---- 한 발씩 넣는 재장전 (펌프 샷건). 짜임은 회전식 권총과 같되 시간이 다르고 묶음 장전이 없다:
	 *   (빈 총이면 먼저, SHELL_PORT_EXTRA 동안) 펌프를 당겨 열고(SHELL_PORT_BACK), 첫 셸을 탄피 구멍으로 바로 약실에 넣고(SHELL_PORT_SEAT),
	 *                 펌프를 밀어 닫는다(SHELL_PORT_FORWARD). 이것으로 곧바로 한 발을 쏠 수 있게 된다
	 *   여는 부분: 총을 뒤집듯 눕혀 밑면의 장전구가 위로 오게 하고, 왼손이 셸을 꺼내 온다
	 *   한 발마다: 셸을 장전구에 대고 엄지로 앞으로 밀어 넣는다
	 *   닫는 부분: 총을 바로 세우고 손이 펌프로 돌아가 다시 겨눈다
	 */
	public static final float SHELL_OPEN = 0.60F;
	public static final float SHELL_EACH = 0.50F;
	public static final float SHELL_CLOSE = 0.55F;
	public static final float SHELL_SEAT = 0.30F;
	public static final float SHELL_PORT_EXTRA = 1.05F;
	public static final float SHELL_PORT_BACK = 0.06F;
	public static final float SHELL_PORT_SEAT = 0.62F;
	public static final float SHELL_PORT_FORWARD = 0.80F;

	/**
	 * 한 발씩 넣는 재장전의 시간 (초): 여는 부분, 한 발마다, 닫는 부분, 한 발을 넣는 동작에서 탄이 들어가는 순간,
	 * 빈 총에서 시작했을 때 맨 앞에 더 붙는 시간 (그 안에서 첫 발이 들어간다), 묶음 장전을 할 수 있는가.
	 */
	public record RoundTimes(float open, float each, float close, float seat, float emptyExtra, boolean bulk) {
		/** 빈 총이면 첫 발을 맨 앞의 덧붙은 시간 안에 따로 넣는가. */
		public boolean portLoad(boolean fromEmpty) {
			return fromEmpty && this.emptyExtra > 0.0F;
		}
	}

	public static final RoundTimes REVOLVER_TIMES = new RoundTimes(ROUNDS_OPEN, ROUNDS_EACH, ROUNDS_CLOSE, ROUNDS_SEAT, 0.0F, true);
	public static final RoundTimes SHELL_TIMES = new RoundTimes(SHELL_OPEN, SHELL_EACH, SHELL_CLOSE, SHELL_SEAT, SHELL_PORT_EXTRA, false);

	/** 한 발씩 넣는 총의 소리: 실린더를 여는 소리, 도는 소리, 탄을 넣는 소리, 닫는 소리 (각각 남에게 들리는 것 / 본인에게 들리는 것). */
	public record RoundSounds(SoundEvent open, SoundEvent openLocal, SoundEvent spin, SoundEvent spinLocal, SoundEvent insert,
			SoundEvent insertLocal, SoundEvent close, SoundEvent closeLocal) {
	}

	/** 펌프 샷건의 소리: 셸을 넣는 소리, 펌프를 당기는 소리, 미는 소리 (각각 남에게 들리는 것 / 본인에게 들리는 것). */
	public record ShellSounds(SoundEvent insert, SoundEvent insertLocal, SoundEvent pumpBack, SoundEvent pumpBackLocal,
			SoundEvent pumpForward, SoundEvent pumpForwardLocal) {
	}

	private static final java.util.Map<net.minecraft.world.item.Item, RoundSounds> ROUNDS = new java.util.HashMap<>();
	private static final java.util.Map<net.minecraft.world.item.Item, ShellSounds> SHELLS = new java.util.HashMap<>();
	private static final java.util.Map<net.minecraft.world.item.Item, ShellSounds> BOLTS = new java.util.HashMap<>();

	/*
	 * ---- 볼트액션의 재장전 (Kar98k). 짜임은 회전식 권총과 같다 (초):
	 *   여는 부분(BOLT_ROUNDS_OPEN): 노리쇠를 당겨 열고(BOLT_OPEN) 총을 당겨 와 트인 윗면을 본다
	 *   한 발마다(BOLT_EACH): 탄 하나를 트인 윗면에 얹고 눌러 넣는다. 시작하고 BOLT_EACH_SEAT 뒤에 들어간다
	 *   닫는 부분(BOLT_CLOSE): 노리쇠를 밀어 닫고(BOLT_SHUT_IN 에 밀기 시작, BOLT_CLOSED_IN 에 닫힘) 다시 겨눈다
	 * 묶음 장전: 빈 총이고 다섯 발을 다 채울 만큼 탄약이 있으면, 한 발씩 넣는 대신 다섯 발 묶음을 한 번에 눌러 넣는다 (BOLT_BULK;
	 * 그 안의 BOLT_BULK_SEAT 에 다섯 발이 한꺼번에 들어간다). 아래의 BOLT_CLIP ~ BOLT_CLOSED 는 그 묶음 장전을 처음부터 잰 시각이다.
	 */
	public static final float BOLT_ROUNDS_OPEN = 0.82F;
	public static final float BOLT_EACH = 0.55F;
	public static final float BOLT_EACH_SEAT = 0.33F;
	public static final float BOLT_CLOSE = 0.98F;
	public static final float BOLT_SHUT_IN = 0.36F;
	public static final float BOLT_CLOSED_IN = 0.54F;
	public static final float BOLT_BULK = 0.70F;
	public static final float BOLT_BULK_SEAT = 0.50F;
	public static final float BOLT_OPEN = 0.22F;
	public static final float BOLT_CLIP = BOLT_ROUNDS_OPEN + 0.33F;
	public static final float BOLT_SEAT = BOLT_ROUNDS_OPEN + BOLT_BULK_SEAT;
	public static final float BOLT_SHUT = BOLT_ROUNDS_OPEN + BOLT_BULK + BOLT_SHUT_IN;
	public static final float BOLT_CLOSED = BOLT_ROUNDS_OPEN + BOLT_BULK + BOLT_CLOSED_IN;
	/** 묶음 장전에 걸리는 시간 (틱). */
	public static final int BOLT_TICKS = Math.round((BOLT_ROUNDS_OPEN + BOLT_BULK + BOLT_CLOSE) * 20.0F);
	public static final RoundTimes BOLT_TIMES = new RoundTimes(BOLT_ROUNDS_OPEN, BOLT_EACH, BOLT_CLOSE, BOLT_EACH_SEAT, 0.0F, true);

	/** 볼트액션의 소리를 등록한다 (노리쇠를 당기는 소리, 미는 소리, 탄 묶음을 눌러 넣는 소리). 쏜 뒤의 노리쇠 소리도 이것을 쓴다. */
	public static void registerBolt(net.minecraft.world.item.Item gun, ShellSounds sounds) {
		BOLTS.put(gun, sounds);
	}


	public static void registerRounds(net.minecraft.world.item.Item gun, RoundSounds sounds) {
		ROUNDS.put(gun, sounds);
	}

	public static void registerShells(net.minecraft.world.item.Item gun, ShellSounds sounds) {
		SHELLS.put(gun, sounds);
	}

	/*
	 * 탄창을 가는 볼트액션 (AWM) 의 시간표. 탄이 남았으면 탄창만 간다 (MAG_BOLT_TICKS; SCAR 와 같은 동작, 같은 빠르기).
	 * 빈 총이었으면 약실이 비어 있으므로, 탄창을 간 뒤에 노리쇠를 한 번 조작하는 동작이 제 시간만큼 더 붙는다.
	 */
	public static final int MAG_BOLT_TICKS = 46;
	public static final int MAG_BOLT_EMPTY_TICKS = 58;
	/** 빈 총 재장전: 노리쇠 손잡이를 올리기 시작하는 시각 / 밀어 닫기 시작하는 시각 (초). 뒤의 것은 그 총의 노리쇠 시간(기준점 데이터의 pump)과 맞아야 한다. */
	public static final float MAG_BOLT_CYCLE = 2.20F;
	public static final float MAG_BOLT_FORWARD = MAG_BOLT_CYCLE + 0.26F;
	/** 빈 총 재장전에서 탄창을 다루는 부분이 차지하는 비율. */
	public static final float MAG_BOLT_SCALE = (float) MAG_BOLT_TICKS / MAG_BOLT_EMPTY_TICKS;

	/** 탄창을 가는 볼트액션의 빈 총 재장전에서, 초를 진행도로. */
	public static float magBoltEmpty(float seconds) {
		return seconds * 20.0F / MAG_BOLT_EMPTY_TICKS;
	}

	private static final java.util.Map<net.minecraft.world.item.Item, ShellSounds> CYCLES = new java.util.HashMap<>();

	/** 탄창을 가는 볼트액션의 노리쇠 소리를 등록한다 (쏜 뒤의 조작에 쓴다; 탄을 넣는 소리는 쓰이지 않는다). 한 발씩 넣는 총이 되지는 않는다. */
	public static void registerCycle(net.minecraft.world.item.Item gun, ShellSounds sounds) {
		CYCLES.put(gun, sounds);
	}

	/** 펌프 샷건의 소리 (그런 총이 아니면 null). 쏜 뒤의 펌프 소리도 이것을 쓴다. */
	public static ShellSounds shells(net.minecraft.world.item.Item gun) {
		ShellSounds sounds = SHELLS.get(gun);
		if (sounds == null) {
			sounds = BOLTS.get(gun);
		}
		return sounds != null ? sounds : CYCLES.get(gun);
	}

	/** 한 발씩 넣는 총인가. */
	public static boolean perRound(net.minecraft.world.item.Item gun) {
		return ROUNDS.containsKey(gun) || SHELLS.containsKey(gun) || BOLTS.containsKey(gun);
	}

	/** 이 총의 한 발씩 넣는 재장전의 시간. */
	public static RoundTimes times(net.minecraft.world.item.Item gun) {
		return SHELLS.containsKey(gun) ? SHELL_TIMES : BOLTS.containsKey(gun) ? BOLT_TIMES : REVOLVER_TIMES;
	}

	/** 묶음 장전에서 탄을 넣는 부분의 길이 / 그 안에서 탄이 들어가는 순간 (초). */
	public static float bulkSeconds(net.minecraft.world.item.Item gun) {
		return BOLTS.containsKey(gun) ? BOLT_BULK : ROUNDS_BULK;
	}

	public static float bulkSeat(net.minecraft.world.item.Item gun) {
		return BOLTS.containsKey(gun) ? BOLT_BULK_SEAT : ROUNDS_BULK_SEAT;
	}

	/** 묶음으로 한 번에 넣는가: 빈 총이고(loaded 0), 넣을 탄 수가 실린더를 다 채운다 (rounds = capacity). */
	public static boolean bulk(net.minecraft.world.item.Item gun, int loaded, int rounds, int capacity) {
		return times(gun).bulk() && loaded <= 0 && rounds >= capacity && rounds > 1;
	}

	/** 탄을 넣는 부분에서 넣는 동작의 수 (묶음이면 한 번. 빈 총의 첫 발을 따로 넣는 총은 그 한 발을 뺀다). */
	public static int roundSteps(net.minecraft.world.item.Item gun, int rounds, boolean bulk, boolean fromEmpty) {
		return bulk ? 1 : Math.max(0, rounds - (times(gun).portLoad(fromEmpty) ? 1 : 0));
	}

	/** 탄을 넣는 부분의 길이 (초). */
	public static float roundsLoading(net.minecraft.world.item.Item gun, int rounds, boolean bulk, boolean fromEmpty) {
		return bulk ? bulkSeconds(gun) : roundSteps(gun, rounds, false, fromEmpty) * times(gun).each();
	}

	/** 여는 부분의 길이 (초): 빈 총이면 맨 앞에 덧붙는 시간까지. */
	public static float roundsOpen(net.minecraft.world.item.Item gun, boolean fromEmpty) {
		RoundTimes times = times(gun);
		return times.open() + (fromEmpty ? times.emptyExtra() : 0.0F);
	}

	/** n 발을 넣는 재장전에 걸리는 시간 (초 / 틱). fromEmpty 는 빈 총에서 시작하는가. */
	public static float roundsSeconds(net.minecraft.world.item.Item gun, int rounds, boolean bulk, boolean fromEmpty) {
		return roundsOpen(gun, fromEmpty) + roundsLoading(gun, rounds, bulk, fromEmpty) + times(gun).close();
	}

	public static int roundsTicks(net.minecraft.world.item.Item gun, int rounds, boolean bulk, boolean fromEmpty) {
		return Math.round(roundsSeconds(gun, rounds, bulk, fromEmpty) * 20.0F);
	}

	/** k 번째(0부터) 탄이 들어가는 시각 (초). 묶음이면 모두 같은 순간이다. */
	public static float roundSeat(net.minecraft.world.item.Item gun, int index, boolean bulk, boolean fromEmpty) {
		RoundTimes times = times(gun);
		float open = roundsOpen(gun, fromEmpty);
		if (bulk) {
			return open + bulkSeat(gun);
		}
		if (times.portLoad(fromEmpty)) {
			return index == 0 ? SHELL_PORT_SEAT : open + (index - 1) * times.each() + times.seat();
		}
		return open + index * times.each() + times.seat();
	}

	/** n 발을 넣는 재장전의 시간표. lead 는 소리 파일(blockbench/revolver_*.wav) 안에서 그 순간이 나오기까지의 시간이다. */
	public static Profile roundsProfile(net.minecraft.world.item.Item gun, int rounds, boolean bulk, boolean fromEmpty) {
		float seconds = roundsSeconds(gun, rounds, bulk, fromEmpty);
		java.util.List<Cue> cues = new java.util.ArrayList<>();
		ShellSounds shells = SHELLS.get(gun);
		if (shells != null) {
			// 펌프 샷건: 빈 총이면 먼저 펌프를 당기고 미는 소리, 그리고 셸을 넣을 때마다
			cues.add(new Cue(SHELL_PORT_BACK / seconds, 0.005F, shells.pumpBack(), shells.pumpBackLocal(), 1.0F, 1.0F, true));
			cues.add(new Cue(SHELL_PORT_FORWARD / seconds, 0.0F, shells.pumpForward(), shells.pumpForwardLocal(), 1.0F, 1.0F, true));
			for (int i = 0; i < rounds; i++) {
				cues.add(new Cue(roundSeat(gun, i, false, fromEmpty) / seconds, 0.14F, shells.insert(), shells.insertLocal(), 1.0F, 1.0F, false));
			}
			// 탄창을 뽑거나 바닥을 치는 순간은 없다 (2 = 오지 않는 시각). 노리쇠가 닫히는 순간은 펌프를 다 민 때다
			return new Profile(2.0F, roundSeat(gun, 0, false, fromEmpty) / seconds, 2.0F, (SHELL_PORT_FORWARD + 0.13F) / seconds, cues);
		}
		ShellSounds bolt = BOLTS.get(gun);
		if (bolt != null) {
			// 볼트액션: 노리쇠를 당기는 소리, 탄(또는 묶음)을 넣을 때마다, 노리쇠를 미는 소리
			float closing = BOLT_ROUNDS_OPEN + roundsLoading(gun, rounds, bulk, fromEmpty);
			cues.add(new Cue(BOLT_OPEN / seconds, 0.005F, bolt.pumpBack(), bolt.pumpBackLocal(), 1.0F, 1.0F, false));
			for (int i = 0; i < (bulk ? 1 : rounds); i++) {
				cues.add(new Cue(roundSeat(gun, i, bulk, fromEmpty) / seconds, 0.14F, bolt.insert(), bolt.insertLocal(), 1.0F, 1.0F, false));
			}
			cues.add(new Cue((closing + BOLT_SHUT_IN) / seconds, 0.0F, bolt.pumpForward(), bolt.pumpForwardLocal(), 1.0F, 1.0F, false));
			return new Profile(2.0F, roundSeat(gun, 0, bulk, fromEmpty) / seconds, 2.0F, (closing + BOLT_CLOSED_IN) / seconds, cues);
		}
		RoundSounds sounds = ROUNDS.get(gun);
		cues.add(new Cue(ROUNDS_SWING / seconds, 0.09F, sounds.open(), sounds.openLocal(), 1.0F, 1.0F, false));
		// 실린더가 도는 소리(sounds.spin)는 틀지 않는다
		for (int i = 0; i < (bulk ? 1 : rounds); i++) {
			cues.add(new Cue(roundSeat(gun, i, bulk, fromEmpty) / seconds, 0.14F, sounds.insert(), sounds.insertLocal(), 1.0F, 1.0F, false));
		}
		float shut = (ROUNDS_OPEN + roundsLoading(gun, rounds, bulk, fromEmpty) + ROUNDS_SHUT) / seconds;
		cues.add(new Cue(shut, 0.03F, sounds.close(), sounds.closeLocal(), 1.0F, 1.0F, false));
		return new Profile(ROUNDS_EJECT / seconds, roundSeat(gun, 0, bulk, fromEmpty) / seconds, shut, shut, cues);
	}

	/*
	 * ---- 꺾는 재장전 (더블배럴 샷건). 길이는 언제나 같다 (초): 총열이 꺾여 열리기 시작(BREAK_OPEN), 쏜 셸이 튀어나옴(BREAK_EJECT),
	 * 새 셸이 약실에 들어감(BREAK_SEAT; 이때 장탄수가 찬다), 총열을 올려 닫기 시작(BREAK_CLOSE), 닫힘(BREAK_SHUT).
	 */
	public static final int BREAK_TICKS = 52;
	public static final float BREAK_OPEN = 0.36F;
	public static final float BREAK_EJECT = 0.50F;
	public static final float BREAK_SEAT = 1.45F;
	public static final float BREAK_CLOSE = 1.96F;
	public static final float BREAK_SHUT = 2.06F;

	private ReloadTiming() {
	}

	/** 재장전을 시작한 뒤 이 소리를 틀어야 하는 틱. */
	public static int tick(float progress, float leadSeconds, int reloadTicks) {
		return Math.max(0, Math.round(progress * reloadTicks - leadSeconds * 20.0F));
	}
}
