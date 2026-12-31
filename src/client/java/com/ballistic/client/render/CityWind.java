package com.ballistic.client.render;

import com.ballistic.ModSounds;
import com.ballistic.world.CrowFlocks;
import java.util.ArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

public final class CityWind {
	private static ClientLevel world;
	private static final ArrayList<Step> trail = new ArrayList<>();
	private static final float[] steps = new float[24 * 4];
	private static final Layer breeze = new Layer(ModSounds.WIND_BREEZE);
	private static final Layer gale = new Layer(ModSounds.WIND_GALE);
	private static float exposure, shelter;

	private CityWind() {}

	private record Step(Vec3 pos, long tick) {}

	private static WindField sample(ClientLevel level, double partial, Vec3 eye) {
		return WindField.at(level.getGameTime() + partial, level.dimension().identifier().toString().hashCode(), eye.x, eye.z);
	}

	public static void tick(Minecraft mc) {
		var level = mc.level;
		if (level != null && (!CrowFlocks.contains(level) || mc.player == null)) level = null;
		boolean changed = world != level;
		if (changed) {
			world = level;
			trail.clear();
			breeze.clear(mc);
			gale.clear(mc);
		}
		if (level == null || mc.isPaused()) return;
		long now = level.getGameTime();
		Vec3 eye = mc.getCameraEntity() == null ? mc.player.getEyePosition() : mc.getCameraEntity().getEyePosition();
		var wind = sample(level, 0, eye);
		if (changed || now % 5 == 0) {
			// Sample windward openings as well as the roof. Closed glass blocks the breeze.
			float open = .08f + .26f * clear(eye, 0, 12, 0);
			for (int i = -1; i <= 1; i++) {
				open += .22f * clear(eye, -8 * wind.dx() + i * 5 * wind.dz(), .6, -8 * wind.dz() - i * 5 * wind.dx());
			}
			shelter = open;
			if (changed) exposure = open;
		}
		exposure += .14f * (shelter - exposure);
		float force = wind.strength();
		float gust = Math.max(0, (force - .24f) / .76f);
		breeze.update(mc, exposure * (.012f + .19f * force) * (1 - .48f * gust), .91f + .10f * force);
		gale.update(mc, exposure * .52f * gust * gust, .90f + .13f * gust);

		// Vanilla already replicates player movement. Leave short, fading impressions on that path.
		trail.removeIf(step -> now - step.tick >= 16 || step.tick > now);
		if (now % 3 == 0) {
			for (var player : level.players()) {
				if (player.isSpectator() || player.isInvisible() || !player.isAlive() || player.distanceToSqr(eye) > 48 * 48) continue;
				var pos = player.position();
				if (pos.distanceToSqr(player.getPosition(0)) > .0001) trail.add(new Step(pos, now));
			}
		}
	}

	private static float clear(Vec3 start, double x, double y, double z) {
		var end = start.add(x, y, z);
		var hit = world.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER,
				ClipContext.Fluid.NONE, CollisionContext.empty()));
		return hit.getType() == HitResult.Type.MISS ? 1 : (float)(start.distanceTo(hit.getLocation()) / start.distanceTo(end)) * .48f;
	}

	public static void frame() {
		var mc = Minecraft.getInstance();
		if (mc.level == null || !CrowFlocks.contains(mc.level)) {
			WindShader.disable();
			return;
		}
		var camera = mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
		Vec3 eye = camera.pos;
		float partial = camera.cameraEntityPartialTicks;
		int count = 0;
		if (world == mc.level) {
			double now = world.getGameTime() + partial;
			for (var player : world.players()) {
				if (player.isSpectator() || player.isInvisible() || !player.isAlive() || player.distanceToSqr(eye) > 48 * 48) continue;
				count = step(count, player.getPosition(partial), eye, 1);
			}
			for (int i = trail.size() - 1; i >= 0 && count < steps.length / 4; i--) {
				var mark = trail.get(i);
				float age = (float)Math.clamp((now - mark.tick) / 16, 0, 1);
				count = step(count, mark.pos, eye, 1 - age * age * (3 - 2 * age));
			}
		}
		WindShader.apply(mc, sample(mc.level, partial, eye), eye, steps, count);
	}

	private static int step(int count, Vec3 pos, Vec3 eye, float weight) {
		int i = count * 4;
		if (i >= steps.length) return count;
		steps[i] = (float)(pos.x - eye.x);
		steps[i + 1] = (float)(pos.y - eye.y);
		steps[i + 2] = (float)(pos.z - eye.z);
		steps[i + 3] = weight;
		return count + 1;
	}

	private static final class Layer {
		private final SoundEvent event;
		private Loop loop;
		private int retry;

		Layer(SoundEvent event) { this.event = event; }

		void clear(Minecraft mc) {
			if (loop != null) mc.getSoundManager().stop(loop);
			loop = null;
			retry = 0;
		}

		void update(Minecraft mc, float volume, float pitch) {
			var manager = mc.getSoundManager();
			if (--retry <= 0) {
				retry = 20;
				if (loop == null || !manager.isActive(loop)) {
					loop = new Loop(event, pitch);
					manager.play(loop);
				}
			}
			loop.target = volume;
			loop.rate = pitch;
		}
	}

	private static final class Loop extends AbstractTickableSoundInstance {
		private float target, rate;

		Loop(SoundEvent event, float initialPitch) {
			super(event, SoundSource.AMBIENT, RandomSource.create());
			relative = looping = true;
			attenuation = SoundInstance.Attenuation.NONE;
			pitch = rate = initialPitch;
			volume = 0;
		}

		@Override public boolean canStartSilent() { return true; }

		@Override public void tick() {
			volume += (target - volume) * (target > volume ? .16f : .095f);
			pitch += (rate - pitch) * .065f;
		}
	}
}
