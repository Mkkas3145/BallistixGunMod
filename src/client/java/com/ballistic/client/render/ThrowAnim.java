package com.ballistic.client.render;

import com.ballistic.client.mixin.ItemStackRenderStateAccessor;
import com.ballistic.gun.PosePayload;
import com.ballistic.client.mixin.LayerRenderStateAccessor;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import com.ballistic.gun.ThrowAction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import com.ballistic.item.GrenadeItem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import java.util.HashMap;
import java.util.Map;
import static com.ballistic.gun.ThrowAction.*;

/** The first-person rig and remote arm pose share one timeline, sampled between ticks. */
public final class ThrowAnim {
	private static final Map<Integer,Motion> poses=new HashMap<>();
	private static ClientLevel world;
	private static int clock, slot=-1;
	private static boolean clicked;
	private static boolean waitForUp;
	private static final int NEVER=1_000_000_000;

	private static final class Motion {
		final int equipped=clock;
		GrenadeItem.Kind kind;
		Vector3f tossAt;
		Quaternionf tossRot;
		float tossScale;
		int pin=NEVER, draw=NEVER, release=NEVER, cancel=NEVER;
		void act(int action) {
			switch(action) {
				case PIN -> pin=Math.max(clock+SPOON_LEAD,equipped+PIN_OUT);
				case DRAW -> draw=clock;
				case RELEASE -> release=Math.max(clock,equipped+(kind==null?0:pullTicks(kind)));
			}
		}
		boolean finished() {
			return clock>=cancel+5 || clock>=release+12 || pin!=NEVER && kind!=null && clock>=pin+kind.fuse && clock<release+SWING_TICKS;
		}
	}

	public static boolean active(int id) { return poses.containsKey(id); }
	public static boolean holding(LocalPlayer p) {
		return p!=null && (p.getMainHandItem().getItem() instanceof GrenadeItem || p.getMainHandItem().isEmpty() && active(p.getId()));
	}
	public static void click() { clicked=true; }
	public static void remote(PosePayload msg) {
		int id=msg.entityId(), action=msg.value()%4;
		if (action==CANCEL) {
			var m=poses.get(id);
			if (m!=null) m.cancel=clock;
		}
		else {
			if (action==DRAW && poses.containsKey(id) && poses.get(id).cancel!=NEVER) poses.remove(id);
			var m=poses.computeIfAbsent(id,k->new Motion());
			if (action==PIN || action==DRAW) m.kind=GrenadeItem.Kind.values()[msg.value()/4];
			m.act(action);
		}
	}

	private static void send(Motion motion,int action) {
		if (!ClientPlayNetworking.canSend(ThrowAction.TYPE)) return;
		ClientPlayNetworking.send(new ThrowAction(action,slot));
		motion.act(action);
	}

	public static void tick(Minecraft mc,boolean pin) {
		clock++;
		boolean tap=clicked, down=mc.options.keyAttack.isDown();
		clicked=false;
		if (world!=mc.level) { poses.clear(); waitForUp=false; world=mc.level; }
		var p=mc.player;
		if (world==null || p==null) return;
		int id=p.getId();
		poses.entrySet().removeIf(e->e.getKey()!=id && (e.getValue().finished() || world.getEntity(e.getKey())==null));
		Motion m=poses.get(id);
		var item=p.getMainHandItem().getItem() instanceof GrenadeItem g?g:null;
		int selected=p.getInventory().getSelectedSlot();
		boolean blocked=mc.gui.screen()!=null || !p.isAlive() || p.isSpectator() || p.isUsingItem() || !mc.isWindowActive();
		if (item!=null && item.kind==GrenadeItem.Kind.MOLOTOV) pin=false;
		if (!down) waitForUp=false;
		if (m!=null) {
			boolean empty=p.getMainHandItem().isEmpty() && (m.pin!=NEVER || clock>=m.release);
			if (m.finished()) {
				poses.remove(id);
				waitForUp=down;
				return;
			}
			if (m.cancel!=NEVER) return;
			boolean changed=slot!=selected || !empty && (item==null || m.kind!=item.kind);
			boolean cancel=mc.options.keyUse.isDown() && m.pin==NEVER && m.release==NEVER;
			if (blocked || changed || cancel) {
				if (clock<m.release+SWING_TICKS) send(m,CANCEL);
				m.cancel=clock;
				waitForUp=down;
				if (!p.isAlive() || p.isSpectator() || m.pin!=NEVER) poses.remove(id);
				return;
			}
		}
		if (blocked || waitForUp) return;
		if (m==null) {
			if (item==null || !(down || tap || pin) || !ClientPlayNetworking.canSend(ThrowAction.TYPE)) return;
			slot=selected;
			m=new Motion();
			m.kind=item.kind;
			poses.put(id,m);
		}
		if (m.release!=NEVER) return;
		if (m.draw==NEVER && (down || tap)) send(m,DRAW);
		if (pin && m.pin==NEVER) send(m,PIN);
		if (m.draw!=NEVER && !down) send(m,RELEASE);
	}

	private static float ease(float t,float a,float b) {
		float x=Math.clamp((t-a)/(b-a),0,1);
		return x*x*(3-2*x);
	}

	/** 핀이 손을 떠나는 시점, 화면에 남아 있는 시간(틱), 중력(블록/틱², 9.8 m/s²). */
	private static final float PIN_TOSS=PIN_OUT+1.5f, PIN_AIR=14, PIN_GRAVITY=.0245f;

	/** 손가락에 걸려 뽑혀 나오는 동안의 핀 (모델 공간). */
	private static Matrix4f pinHeld(float pull) {
		return new Matrix4f().translation(-.87f*pull,.10f*pull,0)
				.translate(.28f,.75f,.5f).rotateZ(-.6f*pull).translate(-.28f,-.75f,-.5f);
	}

	/** 빠르게 출발해 천천히 멈춘다. */
	private static float out(float t,float a,float b) {
		float x=1-Math.clamp((t-a)/(b-a),0,1);
		return 1-x*x*x;
	}

	/** 점점 빨라져서 끝에서 탁 멈춘다. */
	private static float in(float t,float a,float b) {
		return (float)Math.pow(Math.clamp((t-a)/(b-a),0,1),2.4);
	}

	private static float bump(float t,float a,float b) {
		return (float)Math.sin(Math.PI*Math.clamp((t-a)/(b-a),0,1));
	}

	/** 충격 뒤에 남는 감쇠 떨림. 0에서 출발하므로 끊김이 없다. */
	private static float hit(float ticks,float hertz,float decay) {
		if (ticks<=0 || ticks>40) return 0;
		return (float)(Math.exp(-decay*ticks/20)*Math.sin(2*Math.PI*hertz*ticks/20));
	}

	/**
	 * coil: 던지기 직전 한 번 더 젖히는 예비 동작, snap: 놓는 순간의 손목 꺾임, pop: 핀이 빠지는 충격,
	 * strain: 오래 당기고 있을 때의 떨림, settle: 꺼내 든 직후의 출렁임.
	 */
	private record Frame(float equip,float reach,float pull,float wind,float swing,float drop,float back,float since,
			float coil,float snap,float pop,float strain,float settle) {
		static Frame sample(Motion m,float partial) {
			float now=Math.min(clock+partial,m.cancel), p=now-m.equipped, t=now-m.release;
			float weight=1-ease(clock+partial-m.cancel,0,5);
			boolean bottle=m.kind==GrenadeItem.Kind.MOLOTOV;
			float pullTime=bottle?p-3:p;
			float arm=ease(p,0,3)*(1-ease(p,4,8));
			// 수류탄: 반대 손이 고리에 손가락을 걸고, 버티다가 뽑아내고, 물러난다. 1초에 걸친다.
			if (!bottle) arm=ease(p,0,5)*(1-ease(p,14.5f,19));
			// 핀은 버티다가 한 번에 빠진다.
			float pull=bottle?ease(pullTime,.6f,2.6f):.12f*ease(p,5,10.5f)+.88f*out(p,10.5f,14);
			float pop=bottle?.5f*hit(pullTime-1.2f,4,9):hit(p-PIN_SOUND,5,10);
			// 팔을 빠르게 젖힌 뒤 끝까지는 천천히 더 당긴다.
			float d=Math.min(now,m.release)-(bottle || m.draw==NEVER?m.draw:Math.max(m.draw,m.equipped+PIN_OUT));
			float wind=(.6f*ease(d,1,10)+.4f*ease(d,6,FULL_DRAW)+.04f*hit(d-10,2.2f,7))*weight;
			float carry=1-ease(t,5.5f,11);
			return new Frame(weight*ease(p,0,5),arm*weight,pull,
					wind*(1-ease(t,.4f,2.6f)),(in(t,0,3.3f)+.11f*hit(t-3.3f,3,8))*carry,out(t,3,8.5f),ease(t,6,11),t,
					.5f*wind*bump(t,0,2.2f),out(t,2.1f,3.4f)*(1-ease(t,3.6f,7.5f)),pop*weight,
					ease(d,10,26)*wind*(1-ease(t,0,1)),hit(p-4.5f,2.6f,7)*weight);
		}
	}

	public static float[] shake(int id,float partial) {
		Motion m=poses.get(id);
		if (m==null) return null;
		Frame f=Frame.sample(m,partial);
		float jerk=(float)Math.sin(Math.PI*f.pull)*f.equip;
		float snap=f.swing*(1-f.drop);
		float seconds=(clock+partial)/20f;
		float rebound=hit(f.since-3.3f,2.2f,6);
		float back=f.wind+.3f*f.coil;
		return new float[]{
				-.3f*jerk+.55f*f.pop-.8f*back+1.9f*snap+.5f*f.snap-.45f*rebound+.2f*f.settle+.22f*f.strain*ReloadAnim.noise(seconds,1.3f),
				-.25f*jerk-.35f*f.pop+.5f*back-.5f*snap+.25f*rebound+.18f*f.strain*ReloadAnim.noise(seconds,4.7f),
				.4f*jerk+.3f*f.pop+.8f*back-1.2f*snap+.4f*rebound+.15f*f.strain*ReloadAnim.noise(seconds,7.9f)};
	}

	public static void submit(PoseStack pose,SubmitNodeCollector out,int light,AvatarRenderState avatar,
			ItemStackRenderState visible,float partial,float equip) {
		var m=poses.get(avatar.id);
		if (m==null) return;
		Frame f=Frame.sample(m,partial);
		float side=avatar.mainArm==HumanoidArm.RIGHT?1:-1;
		var displayLayers=(ItemStackRenderStateAccessor)visible;
		var display=displayLayers.ballistic$activeLayerCount()==0?ItemTransform.NO_TRANSFORM:
				((LayerRenderStateAccessor)displayLayers.ballistic$layers()[0]).ballistic$itemTransform();
		var shift=display.translation();
		var angles=display.rotation();
		float rad=(float)(Math.PI/180);
		boolean swapped=m.cancel!=NEVER && slot!=Minecraft.getInstance().player.getInventory().getSelectedSlot();
		float seconds=(clock+partial)/20f;
		float bob=(float)Math.sin((clock+partial)*.14)*.005f+.0025f*ReloadAnim.noise(seconds*.5f,2.1f);
		float shiverX=ReloadAnim.noise(seconds*1.6f,3.3f)*f.strain, shiverY=ReloadAnim.noise(seconds*1.6f,8.2f)*f.strain;
		// 팔은 직선이 아니라 머리 옆을 지나는 호를 그리며 넘어간다.
		float arc=bump(f.since,0,3.9f);
		float x=.268f-.15f*f.reach+.108f*f.wind-.21f*f.swing+.03f*f.coil+.016f*f.pop+.004f*shiverX;
		float y=-.17f+.051f*f.reach+.18f*f.wind+.205f*f.swing-.44f*f.drop+bob-.11f*(1-f.equip)
				+.035f*f.coil+.07f*arc-.045f*f.snap-.012f*f.pop-.022f*f.settle+.005f*shiverY;
		float z=-.59f-.055f*f.reach+.105f*f.wind-.25f*f.swing+.03f*f.coil-.06f*f.snap;
		var center=new Vector3f(side*(.56f+shift.x()),-.52f-.6f*equip+shift.y(),-.72f+shift.z());
		if (swapped) center.set(side*.45f,-.69f,-.7f);
		center.lerp(new Vector3f(side*x,y,z),f.equip);
		var rot=new Quaternionf().rotationYXZ(-side*.24f,
				.12f+.55f*f.wind-.98f*f.swing+.14f*f.coil-.5f*f.snap+.05f*f.settle+.02f*shiverY,
				side*(.11f+.13f*f.reach-.48f*f.wind+.36f*f.swing-.1f*f.coil+.22f*f.snap+.09f*f.pop+.025f*shiverX));
		rot=new Quaternionf().rotationXYZ(angles.x()*rad,side*angles.y()*rad,side*angles.z()*rad).slerp(rot,f.equip);
		float usedScale=m.kind==GrenadeItem.Kind.MOLOTOV?.239f:.208f;
		float scale=swapped?usedScale:display.scale().x()+(usedScale-display.scale().x())*f.equip;
		var grip=rot.transform(new Vector3f(.078f*side,-.138f,.025f)).add(center);
		if (!avatar.isInvisible) {
			PainkillerAnim.arm(pose,out,light,avatar,side,grip,f.equip*(1-f.back),-.32f+.6f*f.swing,rot);
			if (f.reach>0 || f.wind>0 || f.swing>0) {
				// 핀이 빠지는 순간 당기던 손이 바깥으로 튕겨 나간다.
				var hand=rot.transform(new Vector3f(-side*(.177f+.25f*f.pull+.045f*f.pop),.015f+.028f*f.pull+.02f*f.pop,.04f)).add(center);
				float brace=Math.min(1,f.wind+f.swing)*(1-f.reach);
				// 반대 손은 젖힐 때 앞으로 뻗어 균형을 잡고, 던질 때 몸 쪽으로 당겨진다.
				hand.lerp(new Vector3f(-side*(.30f-.03f*f.coil),-.236f+.03f*f.wind-.26f*f.swing+.004f*shiverY,
						-.68f-.05f*f.wind+.3f*f.swing-.03f*f.coil),brace);
				PainkillerAnim.arm(pose,out,light,avatar,-side,hand,f.equip*Math.max(f.reach,brace),.28f-.63f*f.pull,rot);
			}
		}
		if (f.since>=SWING_TICKS) {
			if (f.back>0 && Minecraft.getInstance().player.getMainHandItem().is(m.kind.item())) {
				MedicalAnim.draw(visible,pose,out,light,new Vector3f(side*.56f,-.52f-.53f*(1-f.back),-.72f),new Quaternionf(),1,0);
			}
			return;
		}
		var model=new ItemStackRenderState();
		var mc=Minecraft.getInstance();
		mc.getItemModelResolver().updateForLiving(model,new ItemStack(m.kind.item()),ItemDisplayContext.NONE,mc.player);
		var parts=(ItemStackRenderStateAccessor)model;
		if (m.kind==GrenadeItem.Kind.MOLOTOV) {
			GrenadeMesh.flame(model,clock+partial,ease(clock+partial-m.equipped,2,5)*f.equip);
		} else if (parts.ballistic$activeLayerCount()>=3) {
			float held=Math.min(clock+partial,m.cancel)-m.equipped;
			if (m.pin!=NEVER) {
				float t=ease(clock+partial-m.pin,0,6);
				parts.ballistic$layers()[1].setLocalTransform(t>=1?DrinkAnim.HIDDEN:
						new Matrix4f().translate(.42f+1.5f*t,.9f+1.4f*t-2.6f*t*t,.5f)
								.rotateZ(5*t).translate(-.42f,-.9f,-.5f));
			}
			if (held<PIN_TOSS) {
				parts.ballistic$layers()[2].setLocalTransform(pinHeld(f.pull*f.equip));
			} else {
				// 손을 떠난 핀은 수류탄이나 손을 따라가지 않고, 놓인 자리에서 혼자 날아가 떨어진다.
				parts.ballistic$layers()[2].setLocalTransform(DrinkAnim.HIDDEN);
				if (m.tossAt==null) {
					m.tossAt=new Vector3f(center);
					m.tossRot=new Quaternionf(rot);
					m.tossScale=scale;
				}
				float air=clock+partial-m.equipped-PIN_TOSS;
				if (air<PIN_AIR) {
					var pin=new ItemStackRenderState();
					mc.getItemModelResolver().updateForLiving(pin,new ItemStack(m.kind.item()),ItemDisplayContext.NONE,mc.player);
					var loose=((ItemStackRenderStateAccessor)pin).ballistic$layers();
					loose[0].setLocalTransform(DrinkAnim.HIDDEN);
					loose[1].setLocalTransform(DrinkAnim.HIDDEN);
					// 뽑던 방향(바깥쪽)으로 살짝 떠올랐다가 중력으로 떨어지며 빙글빙글 돈다.
					loose[2].setLocalTransform(new Matrix4f().translate(-.59f,.85f,.5f).rotateZ(-.85f*air).rotateX(.55f*air)
							.translate(.59f,-.85f,-.5f).mul(pinHeld(1)));
					var at=new Vector3f(m.tossAt).add(-side*.045f*air,.04f*air-.5f*PIN_GRAVITY*air*air,-.012f*air);
					MedicalAnim.draw(pin,pose,out,light,at,m.tossRot,m.tossScale,0);
				}
			}
		}
		MedicalAnim.draw(model,pose,out,light,center,rot,scale,0);
	}

	public static boolean thirdPerson(HumanoidModel<?> model,AvatarRenderState avatar) {
		if (avatar.isSpectator || avatar.isVisuallySwimming || avatar.isFallFlying) return false;
		Motion m=poses.get(avatar.id);
		if (m==null) return false;
		if (avatar.getMainHandItemStack().isEmpty() && m.kind!=null && clock<m.release+SWING_TICKS) {
			var mc=Minecraft.getInstance();
			if (mc.level.getEntity(avatar.id) instanceof net.minecraft.world.entity.LivingEntity actor)
				mc.getItemModelResolver().updateForLiving(avatar.getMainHandItemState(),new ItemStack(m.kind.item()),
						avatar.mainArm==HumanoidArm.RIGHT?ItemDisplayContext.THIRD_PERSON_RIGHT_HAND:ItemDisplayContext.THIRD_PERSON_LEFT_HAND,actor);
		}
		var f=Frame.sample(m,Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
		boolean right=avatar.mainArm==HumanoidArm.RIGHT;
		float s=right?1:-1;
		var parts=(ItemStackRenderStateAccessor)avatar.getMainHandItemState();
		if (avatar.getMainHandItemStack().is(com.ballistic.item.ModItems.MOLOTOV) && f.since<SWING_TICKS) {
			GrenadeMesh.flame(avatar.getMainHandItemState(),clock,f.pull);
		} else if (parts.ballistic$activeLayerCount()>=3 && (f.pull>.6f || f.since>=SWING_TICKS)) {
			parts.ballistic$layers()[2].setLocalTransform(DrinkAnim.HIDDEN);
			if (m.pin!=NEVER) parts.ballistic$layers()[1].setLocalTransform(DrinkAnim.HIDDEN);
			if (f.since>=SWING_TICKS) {
				parts.ballistic$layers()[0].setLocalTransform(DrinkAnim.HIDDEN);
				parts.ballistic$layers()[1].setLocalTransform(DrinkAnim.HIDDEN);
			}
		}
		var main=right?model.rightArm:model.leftArm;
		var off=right?model.leftArm:model.rightArm;
		main.xRot+=f.equip*(-1.04f-1.78f*f.wind-.83f*f.swing-.32f*f.reach+.83f*f.drop+model.head.xRot*.55f-main.xRot);
		main.yRot=f.equip*s*(-.19f-.48f*f.reach+.68f*f.wind-.35f*f.swing);
		main.zRot=f.equip*s*(.12f+.55f*f.wind);
		off.xRot-=1.22f*f.reach+1.44f*f.wind+.31f*f.swing;
		off.yRot+=s*(f.reach*(.83f-.52f*f.pull)+.22f*f.wind);
		model.body.yRot+=s*(-.42f*f.wind+.27f*f.swing);
		return true;
	}
}
