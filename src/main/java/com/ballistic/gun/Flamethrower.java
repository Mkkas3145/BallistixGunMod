package com.ballistic.gun;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import com.ballistic.ModDamage;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * 화염 방사기 (서버). 탄을 쏘지 않는다: 방아쇠를 당기고 있는 동안 연료를 쓰면서 불줄기를 뿜는다.
 * <ul>
 * <li>클라이언트는 연료 한 단위를 쓸 때마다 사격 패킷을 보낸다 (다른 총의 한 발과 같은 길: 연료 차감과 속도 제한이 그대로 걸린다).
 * 그 패킷이 오는 동안 서버는 틱마다 불줄기의 마디(FlamePuff)를 하나씩 내보낸다.</li>
 * <li>마디에 닿은 생물은 화염 피해를 입고 불이 붙는다. 마디가 블록에 부딪히면 그 자리에 불이 붙을 수 있다.</li>
 * <li>불길을 그리는 것은 각 클라이언트가 한다: 서버는 "이 사람이 뿜고 있다"만 알린다 (FlamePayload).</li>
 * </ul>
 */
public final class Flamethrower {
	/** 마지막 사격 패킷 뒤로 이 틱 동안은 계속 뿜는다 (패킷은 2틱에 한 번 온다). */
	private static final int HOLD_TICKS = 3;
	/** 불에 닿아 있는 동안 틱마다 입는 피해 (하트 반 칸 = 1). 초당 12. */
	private static final float DAMAGE_PER_TICK = 0.6F;
	/** 불이 붙어 있는 시간 (초). 닿을 때마다 다시 이만큼으로 늘어난다. */
	private static final float IGNITE_SECONDS = 5.0F;
	/** 피해를 주는 굵기: 보이는 불길의 굵기에 대한 비율 (가장자리의 옅은 불꽃에는 데지 않는다). */
	private static final float BURN_RADIUS = 0.75F;
	/** 블록에 불을 놓는 간격 (틱) 과, 부딪힌 마디 하나가 불을 놓을 확률. */
	private static final int BLOCK_FIRE_INTERVAL = 3;
	private static final float BLOCK_FIRE_CHANCE = 0.5F;

	private static final Set<Item> ITEMS = new HashSet<>();
	private static final Map<ServerPlayer, Stream> STREAMS = new WeakHashMap<>();

	private static final class Stream {
		final List<FlamePuff> puffs = new ArrayList<>();
		long until;
		long lastEmit = Long.MIN_VALUE;
		long nextBlockFire;
	}

	private Flamethrower() {
	}

	public static void register(Item item) {
		ITEMS.add(item);
	}

	public static boolean is(ItemStack stack) {
		return ITEMS.contains(stack.getItem());
	}

	/**
	 * 분사구의 자리: 눈에서 본 방향으로 조금 앞, 주 손 쪽으로 조금 옆, 조금 아래 (허리께에 든 방사기의 끝).
	 * side 는 오른손잡이면 +1, 왼손잡이면 -1. 1인칭의 본인 화면은 실제로 그려진 분사구의 자리를 쓴다 (클라이언트의 FlameStream).
	 */
	public static Vec3 nozzle(Level level, Vec3 eye, Vec3 forward, double side) {
		Vec3 right = forward.cross(new Vec3(0.0, 1.0, 0.0));
		right = right.lengthSqr() < 1.0e-6 ? new Vec3(1.0, 0.0, 0.0) : right.normalize();
		Vec3 nozzle = eye.add(forward.scale(1.0)).add(right.scale(side * 0.26)).add(0.0, -0.24, 0.0);
		// 분사구가 벽 속에 들어가면 벽 바로 앞으로 당긴다
		BlockHitResult wall = level.clip(new ClipContext(eye, nozzle, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
				CollisionContext.empty()));
		return wall.getType() == HitResult.Type.BLOCK ? wall.getLocation().add(eye.subtract(nozzle).normalize().scale(0.1)) : nozzle;
	}

	/** 불줄기가 향하는 방향: 분사구에서, 조준선 위로 이만큼 떨어진 곳을 향한다 (분사구가 눈 옆에 있어도 조준한 곳에 닿는다). */
	public static Vec3 direction(Vec3 eye, Vec3 forward, Vec3 nozzle) {
		return eye.add(forward.scale(10.0)).subtract(nozzle).normalize();
	}

	/** 연료 한 단위를 썼다 (GunFire 가 연료와 속도 제한을 이미 처리했다). */
	public static void spray(ServerPlayer player, long now) {
		Stream stream = STREAMS.computeIfAbsent(player, p -> new Stream());
		stream.until = now + HOLD_TICKS;
		FlamePayload payload = new FlamePayload(player.getId());
		// 거리로 자르지 않는다: 이 사람이 보이는 (이 사람의 청크를 받고 있는) 플레이어 모두에게 보낸다
		for (ServerPlayer viewer : net.fabricmc.fabric.api.networking.v1.PlayerLookup.tracking(player)) {
			if (viewer != player) {
				ServerPlayNetworking.send(viewer, payload);
			}
		}
	}

	public static void tick(MinecraftServer server) {
		if (STREAMS.isEmpty()) {
			return;
		}
		for (Iterator<Map.Entry<ServerPlayer, Stream>> iterator = STREAMS.entrySet().iterator(); iterator.hasNext();) {
			Map.Entry<ServerPlayer, Stream> entry = iterator.next();
			ServerPlayer player = entry.getKey();
			Stream stream = entry.getValue();
			ServerLevel level = player.level();
			if (com.ballistic.world.SpawnZone.contains(level)) {
				iterator.remove();
				continue;
			}
			long now = level.getGameTime();
			if (now <= stream.until && !player.isRemoved() && player.isAlive() && !player.isSpectator() && is(player.getMainHandItem())
					&& !player.isUnderWater()) {
				Vec3 eye = player.getEyePosition();
				Vec3 forward = player.getLookAngle();
				Vec3 nozzle = nozzle(level, eye, forward, player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT ? 1.0 : -1.0);
				stream.puffs.add(new FlamePuff(nozzle, direction(eye, forward, nozzle), player.getKnownMovement(),
						player.getRandom().nextFloat(), stream.lastEmit == now - 1));
				stream.lastEmit = now;
			}
			stream.puffs.removeIf(puff -> !puff.step(level));
			if (stream.puffs.isEmpty()) {
				if (now > stream.until) {
					iterator.remove();
				}
				continue;
			}
			burn(level, player, stream, now);
		}
	}

	/** 불줄기에 닿은 것을 태운다. */
	private static void burn(ServerLevel level, ServerPlayer player, Stream stream, long now) {
		Set<Entity> burned = null;
		for (FlamePuff puff : stream.puffs) {
			if (puff.age > FlamePuff.BURN) {
				continue;
			}
			double reach = FlamePuff.radius(puff.age, puff.landed) * BURN_RADIUS;
			AABB swept = new AABB(puff.previous, puff.position).inflate(reach + 0.5);
			for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, swept,
					entity -> entity != player && entity.isAlive() && !entity.isSpectator())) {
				if (burned != null && burned.contains(target)) {
					continue;
				}
				AABB body = target.getBoundingBox().inflate(reach);
				if (!body.contains(puff.position) && !body.contains(puff.previous) && body.clip(puff.previous, puff.position).isEmpty()) {
					continue;
				}
				if (burned == null) {
					burned = new HashSet<>();
				}
				burned.add(target);        // 한 틱에 한 번만 (여러 마디에 겹쳐 닿아도)
				// 화염 피해 유형은 넉백이 없고 피해 쿨다운을 무시한다 (ModDamage 참고). 불에 타지 않는 것은 피해도 받지 않는다
				target.hurtServer(level, level.damageSources().source(ModDamage.FLAME, player), DAMAGE_PER_TICK);
				if (!target.fireImmune()) {
					target.igniteForSeconds(IGNITE_SECONDS);
				}
			}
			BlockHitResult landing = puff.landing;
			if (landing != null && now >= stream.nextBlockFire && player.getRandom().nextFloat() < BLOCK_FIRE_CHANCE) {
				// 부딪힌 면 바로 앞의 빈 자리에 불을 놓는다 (불이 붙을 수 없는 자리면 놓이지 않는다. 타지 않는 블록 위의 불은 곧 꺼진다)
				BlockPos at = landing.getBlockPos().relative(landing.getDirection());
				if (player.mayBuild() && level.mayInteract(player, at) && level.getBlockState(at).isAir()
						&& BaseFireBlock.canBePlacedAt(level, at, landing.getDirection())) {
					level.setBlock(at, BaseFireBlock.getState(level, at), 11);
					stream.nextBlockFire = now + BLOCK_FIRE_INTERVAL;
				}
			}
		}
	}
}
