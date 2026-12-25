package com.ballistic.client.render;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import com.ballistic.client.AimState;
import com.ballistic.client.BulletPass;
import com.ballistic.client.impact.BlockImpactEffects;
import com.ballistic.gun.Ballistics;
import com.ballistic.gun.HitPayload;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;

/**
 * 날아가는 탄. 내가 쏜 탄과 남이 쏜 탄을 모두 이 화면에서 실제로 날린다 (탄도 계산은 Ballistics).
 * <ul>
 * <li>내가 쏜 탄: 무엇에 맞는지를 여기서 정한다. 엔티티에 맞으면 서버에 알리고(서버가 검증한다), 블록에 맞으면 탄착 효과를 낸다.</li>
 * <li>남이 쏜 탄: 보여 주기만 한다. 블록에 맞으면 탄착 효과를 내고, 내 머리 가까이를 지나가면 스치는 소리가 난다.</li>
 * </ul>
 * 탄은 예광탄으로 보인다: 앞이 뾰족하고 뒤로 가늘어지는 육각 방추형의 빛줄기. 밝은 심과 주황빛 겉껍질 두 겹이고 스스로 빛난다.
 * 탄이 워낙 빨라서, 한 순간의 탄체가 아니라 눈에 남는 잔상 길이만큼 길게 그린다.
 */
public final class BulletFlight {
	/** 빛줄기의 길이: 이 시간(초) 동안 탄이 날아가는 거리, 다만 이 범위 안 (블록). */
	private static final double STREAK_SECONDS = 0.011;
	private static final double STREAK_MIN = 3.0;
	private static final double STREAK_MAX = 11.0;
	/** 앞쪽 뾰족한 부분의 길이 (블록). */
	private static final double NOSE = 0.25;
	private static final int SIDES = 6;
	private static final float CORE_RADIUS = 0.022F;
	private static final float GLOW_RADIUS = 0.06F;
	private static final int CORE_COLOR = ARGB.color(255, 255, 244, 196);
	private static final int GLOW_COLOR = ARGB.color(120, 255, 140, 36);
	/** 탄은 눈에서 떠나지만 빛줄기는 총구 쪽에서 시작해 보인다. 이 거리(블록)를 날아가는 동안 실제 궤적으로 합쳐진다. */
	private static final double MUZZLE_BLEND = 25.0;
	/** 떠난 뒤 이만큼(블록) 날아간 다음부터 보인다 (총 안에서 빛나지 않게). */
	private static final double VISIBLE_FROM = 1.3;
	/** 한 프레임에 진행시키는 토막 수의 한도 (화면이 오래 멈췄다 돌아온 경우). */
	private static final int MAX_STEPS = 400;

	private static final class Flying {
		final Ballistics.Bullet bullet;
		final int shooterId;
		/** 내가 쏜 탄의 번호. 남의 탄은 -1. */
		final int shotId;
		/** 눈에서 총구 쪽으로 옮겨 보이는 양. */
		final Vec3 muzzleOffset;
		Vec3 previous;
		double previousTravelled;
		long lastNanos;
		/** 다음 토막까지 남겨 둔 시간 (초). */
		double carry;
		/** 멈춘 시각 (0 이면 아직 날아가는 중) 과 그때의 속력. */
		long stoppedNanos;
		double stoppedSpeed;

		Flying(Ballistics.Bullet bullet, int shooterId, int shotId, Vec3 muzzleOffset, long now) {
			this.bullet = bullet;
			this.shooterId = shooterId;
			this.shotId = shotId;
			this.muzzleOffset = muzzleOffset;
			this.previous = bullet.position;
			this.lastNanos = now;
		}
	}

	private static final List<Flying> BULLETS = new ArrayList<>();

	private BulletFlight() {
	}

	/**
	 * 탄 하나를 날린다. from 은 떠난 자리(눈), velocity 는 떠난 속도 (블록/초), drag 는 공기저항.
	 * shotId 는 내가 쏜 탄이면 그 번호, 남의 탄이면 -1.
	 */
	public static void spawn(Minecraft minecraft, int shooterId, int shotId, Vec3 from, Vec3 velocity, double drag) {
		LocalPlayer player = minecraft.player;
		if (minecraft.level == null || player == null || velocity.lengthSqr() < 1.0) {
			return;
		}
		Vec3 forward = velocity.normalize();
		Vec3 right = forward.cross(new Vec3(0.0, 1.0, 0.0));
		right = right.lengthSqr() < 1.0E-6 ? new Vec3(1.0, 0.0, 0.0) : right.normalize();
		Vec3 up = right.cross(forward);
		Vec3 offset;
		if (shooterId == player.getId() && minecraft.options.getCameraType().isFirstPerson()) {
			// 내가 쏜 탄: 화면에 보이는 총구 근처에서 시작한다
			float aim = AimState.progress(1.0F);
			double side = (player.getMainArm() == HumanoidArm.LEFT ? -0.2 : 0.2) * (1.0F - aim);
			offset = right.scale(side).add(up.scale(Mth.lerp(aim, -0.2, -0.07)));
		} else {
			offset = up.scale(-0.15);
		}
		if (BULLETS.size() < 512) {
			BULLETS.add(new Flying(new Ballistics.Bullet(from, velocity, drag), shooterId, shotId, offset, System.nanoTime()));
		}
	}

	/** 월드 렌더링 중 호출 (LevelRenderEvents.COLLECT_SUBMITS): 탄들을 지금 시각까지 날리고 그린다. */
	public static void submit(LevelSubmitContext context) {
		if (BULLETS.isEmpty()) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		ClientLevel level = minecraft.level;
		if (level == null) {
			BULLETS.clear();
			return;
		}
		long now = System.nanoTime();
		Vec3 camera = context.gameRenderer().mainCamera().position();
		PoseStack poseStack = context.poseStack();
		Iterator<Flying> iterator = BULLETS.iterator();
		while (iterator.hasNext()) {
			Flying flying = iterator.next();
			if (flying.stoppedNanos == 0L) {
				fly(minecraft, level, flying, now);
			}
			Ballistics.Bullet bullet = flying.bullet;
			double speed = flying.stoppedNanos == 0L ? bullet.velocity.length() : flying.stoppedSpeed;
			double streak = Math.clamp(speed * STREAK_SECONDS, STREAK_MIN, STREAK_MAX);
			// 머리의 자리: 날아가는 중이면 두 토막 사이를 시간으로 잇고, 멈췄으면 멈춘 자리
			double between = flying.stoppedNanos == 0L ? Math.clamp(flying.carry / Ballistics.STEP, 0.0, 1.0) : 1.0;
			Vec3 head = flying.previous.lerp(bullet.position, between);
			double travelled = Mth.lerp(between, flying.previousTravelled, bullet.travelled);
			double length = Math.min(streak, travelled - VISIBLE_FROM);
			if (flying.stoppedNanos != 0L) {
				// 멈춘 뒤에는 꼬리가 따라와서 사라진다
				length -= (now - flying.stoppedNanos) / 1.0E9 * speed;
				if (length <= 0.0) {
					iterator.remove();
					continue;
				}
			} else if (bullet.spent) {
				iterator.remove();          // 아무것에도 맞지 않고 수명이 다했다
				continue;
			}
			if (length <= 0.05) {
				continue;
			}
			Vec3 direction = bullet.position.subtract(flying.previous);
			direction = direction.lengthSqr() < 1.0E-8 ? bullet.velocity.normalize() : direction.normalize();
			Vec3 sideA = direction.cross(new Vec3(0.0, 1.0, 0.0));
			sideA = sideA.lengthSqr() < 1.0E-6 ? new Vec3(1.0, 0.0, 0.0) : sideA.normalize();
			Vec3 sideB = sideA.cross(direction);
			Vec3 shown = head.add(flying.muzzleOffset.scale(Math.max(0.0, 1.0 - travelled / MUZZLE_BLEND)));
			Vec3 tail = shown.subtract(direction.scale(length)).subtract(camera);
			double ring = Math.max(length - NOSE, 0.0);
			// 막 떠났거나 멈춰서 짧아진 만큼 굵기도 줄인다
			float thickness = (float) Math.min(1.0, ring / (streak * 0.25));
			if (thickness <= 0.0F) {
				continue;
			}
			Vec3 forward = direction;
			double nose = length;
			Vec3 a = sideA;
			Vec3 b = sideB;
			context.submitNodeCollector().submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, buffer) -> {
				spindle(pose, buffer, forward, a, b, tail, ring, nose, GLOW_RADIUS * thickness, GLOW_COLOR);
				spindle(pose, buffer, forward, a, b, tail, ring, nose, CORE_RADIUS * thickness, CORE_COLOR);
			});
		}
	}

	/** 탄 하나를 지금 시각까지 날린다. 맞으면 그 자리에서 멈춘다. */
	private static void fly(Minecraft minecraft, ClientLevel level, Flying flying, long now) {
		flying.carry += Math.min((now - flying.lastNanos) / 1.0E9, MAX_STEPS * Ballistics.STEP);
		flying.lastNanos = now;
		Ballistics.Bullet bullet = flying.bullet;
		LocalPlayer player = minecraft.player;
		boolean mine = flying.shotId >= 0;
		Entity shooter = level.getEntity(flying.shooterId);
		while (flying.carry >= Ballistics.STEP && !bullet.spent) {
			flying.carry -= Ballistics.STEP;
			flying.previous = bullet.position;
			flying.previousTravelled = bullet.travelled;
			double speed = bullet.velocity.length();
			Ballistics.Impact impact = Ballistics.step(level, shooter, bullet);
			if (!mine && !bullet.spent || !mine && impact != null) {
				// 남의 탄이 지나간 토막: 내 머리 가까이였으면 스치는 소리
				BulletPass.onShot(minecraft, flying.shooterId, flying.previous, bullet.position);
			}
			if (impact != null) {
				flying.stoppedNanos = now;
				flying.stoppedSpeed = speed;
				if (impact.entity() == null) {
					BlockImpactEffects.bulletHit(level, impact.block());
				} else if (mine && player != null && ClientPlayNetworking.canSend(HitPayload.TYPE)) {
					// 내 탄이 맞았다: 서버에 알린다. 피해는 서버가 검증한 뒤에 준다
					ClientPlayNetworking.send(new HitPayload(flying.shotId, impact.entity().getId(), impact.end()));
				}
			}
		}
	}

	/** 꼬리 끝(점) - 가장 굵은 고리 - 코끝(점)을 잇는 육각 방추. tail 은 꼬리 끝의 자리, ring / nose 는 거기서부터의 거리. */
	private static void spindle(PoseStack.Pose pose, VertexConsumer buffer, Vec3 direction, Vec3 sideA, Vec3 sideB, Vec3 tail,
			double ring, double nose, float radius, int color) {
		Vec3 nosePoint = tail.add(direction.scale(nose));
		Vec3 center = tail.add(direction.scale(ring));
		int tailColor = ARGB.color(0, ARGB.red(color), ARGB.green(color), ARGB.blue(color));
		Vec3 previous = null;
		for (int i = 0; i <= SIDES; i++) {
			double angle = Math.PI * 2.0 * i / SIDES;
			Vec3 point = center.add(sideA.scale(Math.cos(angle) * radius)).add(sideB.scale(Math.sin(angle) * radius));
			if (previous != null) {
				// 면이 어느 쪽을 향하든 보이도록 양쪽 감는 방향으로 모두 넣는다
				quad(pose, buffer, tail, tailColor, previous, color, point, color);
				quad(pose, buffer, tail, tailColor, point, color, previous, color);
				quad(pose, buffer, nosePoint, color, point, color, previous, color);
				quad(pose, buffer, nosePoint, color, previous, color, point, color);
			}
			previous = point;
		}
	}

	/** 삼각형을 사각형(첫 꼭짓점을 두 번)으로 넣는다. */
	private static void quad(PoseStack.Pose pose, VertexConsumer buffer, Vec3 a, int colorA, Vec3 b, int colorB,
			Vec3 c, int colorC) {
		vertex(pose, buffer, a, colorA);
		vertex(pose, buffer, a, colorA);
		vertex(pose, buffer, b, colorB);
		vertex(pose, buffer, c, colorC);
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, Vec3 point, int color) {
		buffer.addVertex(pose, (float) point.x, (float) point.y, (float) point.z).setColor(color);
	}
}
