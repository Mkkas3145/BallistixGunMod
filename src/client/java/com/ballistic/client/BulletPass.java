package com.ballistic.client;

import com.ballistic.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 남이 쏜 탄이 내 머리 가까이를 스쳐 지나가면 "쉭" 소리가 난다.
 * 탄이 날아가는 동안 지나간 토막(선분)마다, 거기서 내 눈에 가장 가까운 점을 찾아, 그 점이 충분히 가깝고 사이에 벽이 없으면
 * 그 점에서 소리를 낸다. 가까울수록 크다. 같은 소리가 연달아 나지 않게 세 가지를 번갈아 쓴다.
 * 내가 쏜 탄과 나를 맞힌 탄은 소리가 없다 (맞은 탄은 스친 것이 아니다).
 */
public final class BulletPass {
	/** 이 거리 안으로 지나가야 들린다 (블록). */
	private static final double RADIUS = 3.0;
	/** 가장 가까이 스쳤을 때 / 가장 멀리 스쳤을 때의 크기. */
	private static final float NEAR_VOLUME = 0.90F;
	private static final float FAR_VOLUME = 0.22F;
	/** 탄이 이만큼 내 몸 가까이에서 멈췄으면 나를 맞힌 것으로 본다 (블록). */
	private static final double HIT_MARGIN = 0.35;

	private static int previous = -1;

	private BulletPass() {
	}

	public static void onShot(Minecraft minecraft, int shooterId, Vec3 from, Vec3 to) {
		LocalPlayer player = minecraft.player;
		if (player == null || minecraft.level == null || player.getId() == shooterId || !player.isAlive() || player.isSpectator()) {
			return;
		}
		Vec3 travel = to.subtract(from);
		double lengthSquared = travel.lengthSqr();
		if (lengthSquared < 1.0E-8 || player.getBoundingBox().inflate(HIT_MARGIN).contains(to)) {
			return;
		}
		Vec3 eye = player.getEyePosition();
		double along = eye.subtract(from).dot(travel) / lengthSquared;
		if (along < 0.0 || along > 1.0) {
			return;         // 탄이 내 옆을 지나가지 않았다 (나보다 앞에서 멈췄거나, 내 뒤에서 쐈다)
		}
		Vec3 closest = from.add(travel.scale(along));
		double distanceSquared = eye.distanceToSqr(closest);
		if (distanceSquared > RADIUS * RADIUS) {
			return;
		}
		// 벽 너머로 지나간 탄은 들리지 않는다
		if (minecraft.level.clip(new ClipContext(eye, closest, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player))
				.getType() != HitResult.Type.MISS) {
			return;
		}
		int count = ModSounds.BULLET_PASS.length;
		int sample = player.getRandom().nextInt(previous < 0 ? count : count - 1);
		if (previous >= 0 && sample >= previous) {
			sample++;
		}
		previous = sample;
		float fraction = (float) (Math.sqrt(distanceSquared) / RADIUS);
		minecraft.level.playLocalSound(closest.x, closest.y, closest.z, ModSounds.BULLET_PASS[sample], SoundSource.PLAYERS,
				Mth.lerp(fraction, NEAR_VOLUME, FAR_VOLUME), 1.0F, false);
	}
}
