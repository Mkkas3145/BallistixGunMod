package com.ballistic.gun;

import com.ballistic.item.ModItems;
import com.ballistic.world.SpawnZone;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A temporary, killable target. Only the summoner receives the practice shots. */
public final class ShootingBot extends Mannequin {
	private final ServerPlayer target;
	private final GunStats stats;

	private ShootingBot(ServerPlayer target) {
		super(target.level());
		this.target = target;
		ItemStack gun = new ItemStack(ModItems.HK416);
		setItemSlot(EquipmentSlot.MAINHAND, gun);
		stats = GunStats.get(gun).orElseThrow();
	}

	public static int summon(CommandSourceStack source) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		ServerLevel level = player.level();
		if (SpawnZone.contains(level) || player.isSpectator()) {
			source.sendFailure(Component.translatable("ballistic.bot.combat_required"));
			return 0;
		}
		ShootingBot bot = new ShootingBot(player);
		Vec3 forward = Vec3.directionFromRotation(0, player.getYRot());
		for (int distance = 15; distance >= 5; distance--) {
			Vec3 spot = player.position().add(forward.scale(distance));
			if (!level.hasChunkAt(BlockPos.containing(spot))) continue;
			var ground = level.clip(new ClipContext(spot.add(0, 2, 0), spot.add(0, -4, 0),
					ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
			if (ground.getType() != HitResult.Type.BLOCK) continue;
			bot.snapTo(ground.getLocation(), player.getYRot() + 180, 0);
			if (!level.noCollision(bot) || !level.isUnobstructed(bot) || level.containsAnyLiquid(bot.getBoundingBox())
					|| !bot.hasLineOfSight(player)) continue;
			bot.faceTarget();
			if (level.addFreshEntity(bot)) {
				ServerPlayNetworking.send(player, new PosePayload(bot.getId(), PosePayload.AIM, 1));
				return 1;
			}
		}
		source.sendFailure(Component.translatable("ballistic.bot.no_space"));
		return 0;
	}

	@Override public boolean shouldBeSaved() { return false; }
	@Override protected void dropEquipment(ServerLevel level) {}

	private void faceTarget() {
		Vec3 delta = target.getEyePosition().subtract(getEyePosition());
		float yaw = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
		setYRot(yaw);
		setYHeadRot(yaw);
		yBodyRot = yaw;
		setXRot((float) -Math.toDegrees(Math.atan2(delta.y, delta.horizontalDistance())));
	}

	@Override
	public void tick() {
		super.tick();
		if (!isAlive()) return;
		if (!target.isAlive() || target.isSpectator() || target.level() != level() || distanceToSqr(target) > 48 * 48) {
			discard();
			return;
		}
		faceTarget();
		if (tickCount < 20) return;
		int phase = (tickCount - 20) % 40;
		if (phase != 0 && phase != 3 && phase != 6 && phase != 20) return;
		if (!hasLineOfSight(target)) return;

		// Three shots past alternating shoulders, then one center-mass shot.
		Vec3 eye = getEyePosition();
		Vec3 look = getLookAngle();
		Vec3 side = new Vec3(-look.z, 0, look.x).normalize();
		Vec3 aim = phase == 20 ? target.getBoundingBox().getCenter()
				: target.getEyePosition().add(side.scale(phase == 3 ? -.65 : .65));
		Vec3 from = Ballistics.clearMuzzle(level(), this, eye, eye.add(look.scale(.65)).add(0, -.13, 0));
		Vec3 velocity = aim.subtract(from).normalize().scale(stats.muzzleVelocity());
		var bullet = new Ballistics.Bullet(from, velocity, stats.drag());
		double distance = from.distanceTo(aim);
		Ballistics.Impact impact = null;
		while (!bullet.spent && bullet.travelled < distance) {
			impact = Ballistics.step(level(), this, bullet);
		}
		if (impact != null && impact.entity() != target && bullet.travelled < distance) return;
		BarrelHeat.fire(getMainHandItem(), stats, level().getGameTime());
		com.ballistic.world.CrowFlocks.noise(target.level(), from, 66);
		ServerPlayNetworking.send(target, new TracerPayload(getId(), eye, from, velocity, stats.drag(),
				BuiltInRegistries.ITEM.getKey(ModItems.HK416), false, false));
		if (impact != null && impact.entity() == target) {
			Vec3 outward = velocity.normalize().scale(-1);
			ServerPlayNetworking.send(target, new BloodPayload(impact.end().add(outward.scale(.055)),
					outward, getRandom().nextLong(), target.getId()));
		}
	}
}
