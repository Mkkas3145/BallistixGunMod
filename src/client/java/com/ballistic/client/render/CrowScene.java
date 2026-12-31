package com.ballistic.client.render;

import com.ballistic.Ballistic;
import com.ballistic.ModSounds;
import com.ballistic.world.CrowFlocks;
import com.ballistic.world.FlockPayload;
import com.ballistic.world.FlockPayload.Bird;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

public final class CrowScene {
	private static final Map<Long, Flock> flocks = new HashMap<>();
	private static ClientLevel world;

	public static void init() {
		ClientPlayNetworking.registerGlobalReceiver(FlockPayload.TYPE, (data, context) -> {
			ClientLevel level = context.client().level;
			if (level==null || !CrowFlocks.contains(level) || !data.dimension().equals(level.dimension().identifier())) return;
			bind(level);
			if (data.perches().isEmpty()) flocks.remove(data.cell());
			else flocks.put(data.cell(), new Flock(data));
		});
		ClientTickEvents.END_CLIENT_TICK.register(CrowScene::tick);
		LevelRenderEvents.COLLECT_SUBMITS.register(CrowScene::submit);
	}

	private static void bind(ClientLevel level) {
		if (world==level) return;
		flocks.clear();
		world = level;
	}

	private record Cue(int tick, Bird bird, SoundEvent event, float volume, float pitch) {}

	private static final class Flock {
		final FlockPayload data;
		final Bird[] birds;
		final Cue[] calls;
		int next;
		long lastCall=Long.MIN_VALUE;

		Flock(FlockPayload data) {
			this.data = data;
			birds = data.birds();
			Random rng = new Random(data.seed()^data.launch());
			calls = data.launch()<0 ? new Cue[0] : !data.alarmed() ? new Cue[]{
					new Cue(0,birds[0],ModSounds.CROW_WINGS,.55f,.96f+rng.nextFloat()*.14f)
			} : new Cue[]{
					new Cue(0,birds[0],ModSounds.CROW_WINGS,.94f,.92f+rng.nextFloat()*.18f),
					new Cue(3+rng.nextInt(10),birds[1],ModSounds.CROW_CAW,.74f+rng.nextFloat()*.16f,.91f+rng.nextFloat()*.21f),
					new Cue(17+rng.nextInt(22),birds[2],ModSounds.CROW_REPLY,.58f+rng.nextFloat()*.2f,.88f+rng.nextFloat()*.23f),
					new Cue(53+rng.nextInt(30),birds[3],ModSounds.CROW_CAW,.65f,.8f+rng.nextFloat()*.19f)
			};
		}

		void perched(Minecraft mc,long now) {
			// Pick one bird and one moment per irregular interval on the shared world clock.
			long period=860+Math.floorMod(data.seed(),670);
			long clock=now+Math.floorMod(data.seed()>>>16,period);
			long slot=clock/period;
			if (slot==lastCall || clock%period>6) return;
			Random rng=new Random(data.seed()^slot);
			Bird bird=birds[rng.nextInt(birds.length)];
			Vec3 at=bird.perch().add(0,.23,0);
			Vec3 ear=mc.gameRenderer.mainCamera().position();
			double distance=ear.distanceTo(at);
			long delay=Math.round(distance*20/343);
			if (clock%period<delay || distance>75) return;
			lastCall=slot;
			Cue cue=new Cue(0,bird,rng.nextBoolean()?ModSounds.CROW_CAW:ModSounds.CROW_REPLY,
					.39f,.87f+rng.nextFloat()*.23f);
			play(mc,cue,ear,at,delay);
		}

		private void play(Minecraft mc,Cue cue,Vec3 ear,Vec3 origin,long delay) {
			boolean muffled=world.clip(new ClipContext(ear,origin,ClipContext.Block.COLLIDER,
					ClipContext.Fluid.NONE,CollisionContext.empty())).getType()!=HitResult.Type.MISS;
			mc.getSoundManager().play(new Call(this,cue,origin,delay,muffled));
		}

		void sound(Minecraft mc, long age) {
			Vec3 ear = mc.gameRenderer.mainCamera().position();
			while (next < calls.length) {
				Cue cue = calls[next];
				if (age < cue.tick || cue.tick+12>=data.duration()) break;
				Vec3 origin = cue.bird.position(cue.tick*.05).add(0,.23,0);
				double distance = ear.distanceTo(origin);
				long delay = Math.round(distance*20/343);
				if (age < cue.tick+delay) break;
				next++;
				// Don't replay the takeoff when an observer enters halfway through a flight.
				if (age > cue.tick+delay+3 || distance > (cue.tick==0 ? 48 : 100)) continue;
				play(mc,cue,ear,origin,delay);
			}
		}
	}

	// Mono samples move with individual birds. OpenAL handles panning and distance falloff.
	private static final class Call extends AbstractTickableSoundInstance {
		private final Flock flock;
		private final Bird bird;
		private final long departure;

		Call(Flock flock, Cue cue, Vec3 origin, long travel, boolean muffled) {
			super(cue.event, SoundSource.AMBIENT, RandomSource.create());
			this.flock = flock;
			bird = cue.bird;
			departure = flock.data.launch()+travel;
			volume = cue.volume*(muffled ? .36f : 1f);
			pitch = cue.pitch;
			x = origin.x;
			y = origin.y;
			z = origin.z;
		}

		@Override public void tick() {
			if (world==null || flocks.get(flock.data.cell())!=flock) {
				stop();
				return;
			}
			Vec3 at = bird.position((world.getGameTime()-departure)*.05);
			x = at.x;
			y = at.y+.23;
			z = at.z;
		}
	}

	private static void tick(Minecraft mc) {
		bind(mc.level);
		if (world==null || flocks.isEmpty() || mc.isPaused()) return;
		long now = world.getGameTime();
		for (var entry:flocks.entrySet()) {
			Flock flock=entry.getValue();
			var data=flock.data;
			if (data.launch()<0) {
				flock.perched(mc,now);
				continue;
			}
			long age=now-data.launch();
			if (age>=data.duration()) {
				entry.setValue(new Flock(FlockPayload.resting(data.dimension(),data.cell(),data.seed(),data.landing())));
			} else if (age>=0) flock.sound(mc,age);
		}
	}

	private static void submit(LevelSubmitContext ctx) {
		var mc = Minecraft.getInstance();
		if (world==null || world!=mc.level || flocks.isEmpty()) return;
		var camera = mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
		Vec3 eye = camera.pos;
		double now = world.getGameTime()+(double)camera.cameraEntityPartialTicks;
		var visible = new ArrayList<CrowModel>();
		for (Flock flock : flocks.values()) {
			var data = flock.data;
			double age = data.launch()<0 ? -1 : now-data.launch();
			for (Bird bird : flock.birds) {
				Vec3 at = bird.position(age*.05);
				double dist = eye.distanceToSqr(at);
				if (dist > 180*180 || !camera.cullFrustum.isVisible(new AABB(at,at).inflate(.9))) continue;
				var block = BlockPos.containing(at);
				if (!world.hasChunkAt(block)) continue;
				int light = LightCoordsUtil.getLightCoords(world,block);
				visible.add(new CrowModel(at.subtract(eye),bird,now*.05,age*.05,light,dist<45*45));
			}
		}
		if (visible.isEmpty()) return;
		ctx.submitNodeCollector().submitCustomGeometry(ctx.poseStack(),
				RenderTypes.entityTranslucent(Ballistic.id("textures/item/reticle_white.png")),
				(pose, out) -> {
					for (var crow : visible) crow.draw(pose,out);
				});
	}
}
