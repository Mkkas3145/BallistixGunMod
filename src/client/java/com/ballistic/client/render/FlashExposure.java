package com.ballistic.client.render;

import com.ballistic.ModSounds;
import com.ballistic.gun.Grenade;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/** Separate visual and auditory exposure. No edits to user volume settings. */
public final class FlashExposure {
	private static ClientLevel level;
	private static long start,visualStart;
	private static float cx,cy;
	private static float eye,ear;
	private static Ring tone;
	private static volatile float gain=1;

	public static boolean trigger(Grenade grenade) {
		var mc=Minecraft.getInstance();
		var p=mc.player;
		if (p==null || p.isSpectator()) return false;
		var delta=grenade.getBoundingBox().getCenter().subtract(p.getEyePosition());
		double distance=delta.length();
		if (distance>=21) return false;
		boolean clear=grenade.visible(p.getEyePosition());
		var camera=mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
		var clip=new org.joml.Vector4f((float)delta.x,(float)delta.y,(float)delta.z,1);
		if (camera.projectionMatrix!=null) clip.mul(camera.viewRotationMatrix).mul(camera.projectionMatrix);
		boolean inView=camera.projectionMatrix!=null && clip.w>0 && Math.abs(clip.x)<clip.w && Math.abs(clip.y)<clip.w;
		float facing=smooth((float)p.getLookAngle().dot(delta.normalize()),.32f,.83f);
		float flash=clear && inView && !GrenadeEffects.hides(grenade.position())
				?(1-smooth((float)distance,4,20))*(.25f+.75f*facing):0;
		float hearing=(clear?1:.20f)*(1-smooth((float)distance,4,21));
		if (Math.max(flash,hearing)<.025f) return false;
		long now=System.nanoTime();
		if (flash>.025f && (flash>=eye || opacity(now)<flash)) {
			eye=flash;
			visualStart=now;
			cx=.5f+.5f*clip.x/clip.w;
			cy=.5f+.5f*clip.y/clip.w;
			RetinalImage.expose();
		}
		ear=Math.max(hearing,1-gain);
		level=mc.level;
		start=now;
		if (tone!=null) mc.getSoundManager().stop(tone);
		// Head-relative tinnitus is independent of player effects, but still follows the master slider.
		tone=new Ring(ear);
		mc.getSoundManager().play(tone);
		return flash>.025f;
	}

	private static float smooth(float x,float a,float b) {
		float u=Math.clamp((x-a)/(b-a),0,1);
		return u*u*(3-2*u);
	}
	// Hearing and tinnitus share a recovery curve, including partial exposure behind cover.
	private static float remaining(float seconds) {
		return 1-smooth(seconds,.15f+2.45f*ear,.8f+4.4f*ear);
	}

	private static final class Ring extends AbstractTickableSoundInstance {
		private final float peak;

		Ring(float strength) {
			super(ModSounds.GRENADE_RING,SoundSource.MASTER,RandomSource.create());
			relative=true;
			attenuation=SoundInstance.Attenuation.NONE;
			peak=.82f*(float)Math.sqrt(strength);
			volume=peak;
		}

		@Override public void tick() {
			float envelope=remaining((System.nanoTime()-start)*1e-9f);
			volume=peak*envelope;
			if (this!=tone || envelope<=0) stop();
		}
	}

	private static float hold() { return 3f*eye; }
	private static float opacity(long now) {
		float t=(now-visualStart)*1e-9f;
		return Math.min(1,eye*1.42f)*(1-smooth(t,hold(),hold()+.65f+2.2f*eye));
	}
	public static void tick(Minecraft mc) {
		if (level==null) return;
		float t=(System.nanoTime()-start)*1e-9f;
		if (level!=mc.level || mc.player==null || !mc.player.isAlive() || t>6f) {
			if (tone!=null) mc.getSoundManager().stop(tone);
			tone=null;
			level=null;
			eye=ear=0;
			gain=1;
			return;
		}
		gain=1-Math.min(1,ear*1.8f)*remaining(t);
	}
	public static float gain() { return gain; }
	public static float flashGain() {
		return level==null ? 1 : Math.max(gain,1-smooth((System.nanoTime()-start)*1e-9f,.075f,.16f));
	}
	public static float gain(SoundInstance sound) {
		if (sound==tone || sound.getIdentifier().equals(ModSounds.GRENADE_RING.location())) return 1;
		if (sound.getIdentifier().equals(ModSounds.GRENADE_FLASH.location())) return flashGain();
		return gain;
	}
	public static void refocus() {
		float progress=((System.nanoTime()-visualStart)*1e-9f-hold())/(.65f+2.2f*eye);
		RetinalImage.render(eye,progress,cx,cy);
	}

	public static void draw(GuiGraphicsExtractor gui) {
		if (level==null || level!=Minecraft.getInstance().level) return;
		long now=System.nanoTime();
		float a=opacity(now);
		if (a<.003f) return;
		int w=gui.guiWidth(),h=gui.guiHeight();
		gui.nextStratum();
		if (a>=1) {
			gui.fill(0,0,w,h,0xffffffff);
			return;
		}
		// The post pass brings back the scene. Only the initial white veil should cover the HUD.
		float elapsed=(now-visualStart)*1e-9f-hold();
		int alpha=(int)(255*a*(1-smooth(elapsed,0,.28f+.53f*eye)));
		if (alpha>0) gui.fill(0,0,w,h,(alpha<<24)|0xffffff);
	}
}
