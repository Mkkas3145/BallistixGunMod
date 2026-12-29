package com.ballistic.gun;

import java.util.HashMap;
import java.util.Map;
import com.ballistic.Ballistic;
import com.ballistic.ModSounds;
import com.ballistic.item.GrenadeItem;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

/** The server owns the selected stack, wind-up clock, launch vector and fuse. */
public record ThrowAction(int action,int slot) implements CustomPacketPayload {
	public static final int CANCEL=0, PIN=1, DRAW=2, RELEASE=3;
	public static final int SWING_TICKS=3, FULL_DRAW=13;
	/** 핀이 빠지는 시점과 소리 시점 (동작 시작 기준 틱). */
	public static final int PIN_OUT=13, PIN_SOUND=11;
	/** 손잡이 녹음(grenade.pin)은 '탁' 소리가 시작 0.2초 뒤에 있어, 손잡이는 소리를 튼 뒤 이만큼 지나서 튕겨 나간다. */
	public static final int SPOON_LEAD=4;
	/** 던지기 전에 끝나야 하는 준비 동작 길이. 수류탄은 핀을 뽑는 1초, 화염병은 불 붙이는 시간. */
	public static int pullTicks(GrenadeItem.Kind kind) { return kind==GrenadeItem.Kind.MOLOTOV?7:20; }
	/** 팔을 젖히기 시작하는 틱. 핀을 다 뽑은 뒤부터다. */
	public static int windStart(GrenadeItem.Kind kind,int start,int draw) { return kind==GrenadeItem.Kind.MOLOTOV?draw:Math.max(draw,start+PIN_OUT); }
	public static final Type<ThrowAction> TYPE=new Type<>(Ballistic.id("throw_action"));
	public static final StreamCodec<RegistryFriendlyByteBuf,ThrowAction> CODEC=StreamCodec.composite(
			ByteBufCodecs.VAR_INT,ThrowAction::action,ByteBufCodecs.VAR_INT,ThrowAction::slot,ThrowAction::new);
	@Override public Type<ThrowAction> type() { return TYPE; }

	private static final Map<ServerPlayer,Hold> HELD=new HashMap<>();
	private static final class Hold {
		final ItemStack stack;
		final GrenadeItem.Kind kind;
		final int slot, start;
		int pin=-1, draw=-1, release=-1;
		/** 손잡이 소리를 트는 틱. 미리 놓았으면 그때, 아니면 던지는 순간. */
		int spoon=Integer.MAX_VALUE;
		boolean clicked, prepared;
		Hold(ServerPlayer p,int now) {
			stack=p.getMainHandItem();
			kind=((GrenadeItem)stack.getItem()).kind;
			slot=p.getInventory().getSelectedSlot();
			start=now;
		}
		boolean valid(ServerPlayer p) {
			return !p.isRemoved() && p.isAlive() && !p.isSpectator() && !p.isUsingItem()
					&& slot==p.getInventory().getSelectedSlot()
					&& (stack.isEmpty()?pin>=0 && p.getMainHandItem().isEmpty():p.getMainHandItem()==stack);
		}

		void pinSound(ServerPlayer p) {
			handSound(p,ModSounds.GRENADE_PIN_LOCAL,ModSounds.GRENADE_PIN,.55f);
		}
	}

	// Only the thrower hears the stereo recording. Other listeners localize the mono source.
	private static void handSound(ServerPlayer p,SoundEvent local,SoundEvent nearby,float volume) {
		p.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(local),
				SoundSource.PLAYERS,p.getX(),p.getEyeY(),p.getZ(),volume,1,p.getRandom().nextLong()));
		p.level().playSound(p,p.getX(),p.getEyeY(),p.getZ(),nearby,SoundSource.PLAYERS,volume,1);
	}

	public static void init() {
		Grenade.init();
		PayloadTypeRegistry.serverboundPlay().register(TYPE,CODEC);
		ServerPlayNetworking.registerGlobalReceiver(TYPE,(msg,ctx)->msg.apply(ctx.player()));
		ServerTickEvents.END_SERVER_TICK.register(ThrowAction::tick);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> HELD.clear());
	}

	private void apply(ServerPlayer p) {
		int now=p.level().getServer().getTickCount();
		Hold h=HELD.get(p);
		if (action==CANCEL) {
			if (h!=null) {
				HELD.remove(p);
				drop(p,h,now);
			}
			return;
		}
		if (slot!=p.getInventory().getSelectedSlot()) return;
		if (h==null) {
			if ((action!=DRAW && action!=PIN) || !(p.getMainHandItem().getItem() instanceof GrenadeItem)) return;
			h=new Hold(p,now);
		}
		if (!h.valid(p) || h.release>=0) return;
		if (action==PIN && h.kind==GrenadeItem.Kind.MOLOTOV) return;
		if (action==DRAW && h.draw<0) {
			if (h.kind==GrenadeItem.Kind.MOLOTOV) p.level().playSound(null,p.getX(),p.getEyeY(),p.getZ(),
					net.minecraft.sounds.SoundEvents.FLINTANDSTEEL_USE,SoundSource.PLAYERS,.4f,1);
			h.draw=now;
		} else if (action==PIN && h.pin<0) {
			// Reserve it immediately. Dropping the stack or switching slots cannot defuse a live grenade.
			h.pin=Math.max(now+SPOON_LEAD,h.start+PIN_OUT);
			h.spoon=h.pin-SPOON_LEAD;
			if (!p.isCreative()) h.stack.shrink(1);
		} else if (action==RELEASE && h.draw>=0) {
			h.release=Math.max(h.start+pullTicks(h.kind),now);
			h.spoon=Math.min(h.spoon,h.release);
		} else return;
		HELD.put(p,h);
		PosePayload.broadcast(p,PosePayload.THROW,(action==PIN || action==DRAW)?action+h.kind.ordinal()*4:action);
	}

	private static void drop(ServerPlayer p,Hold h,int now) {
		if (h.pin>=0) Grenade.launch(p,h.kind,0,Math.max(0,now-h.pin),true);
		if (!p.isRemoved()) PosePayload.broadcast(p,PosePayload.THROW,CANCEL);
	}

	private static void tick(MinecraftServer server) {
		int now=server.getTickCount();
		for (var it=HELD.entrySet().iterator();it.hasNext();) {
			var entry=it.next();
			ServerPlayer p=entry.getKey();
			Hold h=entry.getValue();
			if (!h.valid(p) || h.pin>=0 && now-h.pin>=h.kind.fuse) {
				it.remove();
				drop(p,h,now);
				continue;
			}
			// 핀이 빠지는 순간의 '딸깍'.
			if (!h.prepared && h.kind!=GrenadeItem.Kind.MOLOTOV && now>=h.start+PIN_SOUND) {
				h.prepared=true;
				handSound(p,ModSounds.GRENADE_PREPARE_LOCAL,ModSounds.GRENADE_PREPARE,.5f);
			}
			// 손잡이가 튕겨 나가는 소리.
			if (!h.clicked && h.kind!=GrenadeItem.Kind.MOLOTOV && now>=h.spoon) {
				h.clicked=true;
				h.pinSound(p);
			}
			if (h.release<0 || now<h.release+SWING_TICKS) continue;
			it.remove();
			float draw=Math.clamp((h.release-windStart(h.kind,h.start,h.draw))/(float)FULL_DRAW,0,1);
			if (Grenade.launch(p,h.kind,draw,h.pin<0?0:now-h.pin,false)) {
				if (h.pin<0 && !p.isCreative()) h.stack.shrink(1);
				handSound(p,ModSounds.GRENADE_THROW_LOCAL,ModSounds.GRENADE_THROW,.6f);
			}
		}
	}
}
