package com.ballistic;

import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.Registry;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import java.util.ArrayList;
import java.util.HashSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** Immutable mask snapshots are safe to read while rebuilding the chunk on a worker. */
public final class PaneData extends BlockEntity {
	public static final BlockEntityType<PaneData> TYPE=Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
			Ballistic.id("pane_data"),FabricBlockEntityTypeBuilder.create(PaneData::new,ModBlocks.DAMAGED_PANE).build());
	private static final int COOLDOWN=10*60*20;
	private long due;
	private BlockState original;
	public static void init() {
		ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((entity,level)->{
			if(entity instanceof PaneData pane && pane.original!=null) pane.schedule(level,pane.due);
		});
	}
	private volatile PaneFracture fracture;
	PaneData(BlockPos pos,BlockState state) {
		super(TYPE,pos,state);
		fracture=new PaneFracture(pos,DamagedPane.axis(state),new int[0]);
	}
	public PaneFracture fracture() { return fracture; }
	public void apply(ServerLevel server,BlockState previous,PaneFracture next) {
		if (original==null && !previous.is(ModBlocks.DAMAGED_PANE)) original=previous;
		fracture=next;
		due=server.getGameTime()+COOLDOWN;
		setChanged();
		schedule(server,due);
	}
	private void schedule(ServerLevel server,long time) {
		server.scheduleTick(worldPosition,ModBlocks.DAMAGED_PANE,Math.clamp(time-server.getGameTime(),1,COOLDOWN));
	}

	// A single scheduled tick can restore all connected damaged sections. Never replace a changed block.
	void tryRepair(ServerLevel server) {
		if(original==null) return;
		long now=server.getGameTime();
		if(now<due) { schedule(server,due); return; }
		int axis=DamagedPane.axis(getBlockState());
		Direction across=axis==0?Direction.EAST:Direction.SOUTH;
		var group=new ArrayList<PaneData>();
		var positions=new HashSet<BlockPos>();
		group.add(this);
		positions.add(worldPosition);
		long deadline=due;
		for(int i=0;i<group.size() && group.size()<64;i++) {
			for(Direction side:new Direction[]{Direction.UP,Direction.DOWN,across,across.getOpposite()}) {
				BlockPos neighbor=group.get(i).worldPosition.relative(side);
				if(positions.contains(neighbor) || !server.hasChunkAt(neighbor)
						|| !(server.getBlockEntity(neighbor) instanceof PaneData other)
						|| other.original==null || DamagedPane.axis(other.getBlockState())!=axis) continue;
				positions.add(neighbor);
				group.add(other);
				deadline=Math.max(deadline,other.due);
			}
		}
		if(deadline>now) { schedule(server,deadline); return; }
		for(var pane:group) {
			if(pane.watchedOrOccupied(server,axis)) {
				schedule(server,now+40);
				return;
			}
		}
		AABB area=new AABB(worldPosition);
		for(var pane:group) {
			BlockPos at=pane.worldPosition;
			if(server.getBlockEntity(at)!=pane) continue;
			area=area.minmax(new AABB(at));
			server.setBlock(at,pane.original,Block.UPDATE_CLIENTS);
		}
		for(var chip:server.getEntitiesOfClass(GlassChip.class,area.inflate(12))) {
			if(positions.contains(chip.source())) chip.discard();
		}
	}

	private boolean watchedOrOccupied(ServerLevel server,int axis) {
		Vec3 center=Vec3.atCenterOf(worldPosition);
		AABB space=AABB.ofSize(center,axis==0?1:.22,1,axis==0?.22:1);
		if(!server.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,space,
				e->e.isAlive() && !e.isSpectator()).isEmpty()) return true;
		double range=(server.getServer().getPlayerList().getViewDistance()+1)*16.0;
		for(var player:server.players()) {
			Vec3 eye=player.getEyePosition();
			if(!player.isAlive() || center.distanceToSqr(eye)>range*range) continue;
			for(int i=0;i<5;i++) {
				double u=i==0?0:i%2==0?.36:-.36,v=i==0?0:i<=2?.36:-.36;
				Vec3 sample=center.add(axis==0?u:0,v,axis==0?0:u);
				if(sample.subtract(eye).normalize().dot(player.getLookAngle())<.40) continue;
				var hit=server.clip(new ClipContext(eye,sample,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,player));
				if(hit.getType()==HitResult.Type.MISS || hit.getBlockPos().equals(worldPosition)) return true;
			}
		}
		return false;
	}
	@Override public Object getRenderData() { return fracture; }
	@Override protected void saveAdditional(ValueOutput out) {
		super.saveAdditional(out);
		out.putIntArray("contours",fracture.data());
		if(original!=null) out.store("original",BlockState.CODEC,original);
		out.putLong("due",due);
	}
	@Override protected void loadAdditional(ValueInput in) {
		super.loadAdditional(in);
		fracture=new PaneFracture(worldPosition,DamagedPane.axis(getBlockState()),in.getIntArray("contours").orElseGet(()->new int[0]));
		original=in.read("original",BlockState.CODEC).filter(s->DamagedPane.window(s) && !s.is(ModBlocks.DAMAGED_PANE)).orElse(null);
		due=in.getLongOr("due",0);
		if(level!=null && level.isClientSide()) level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),2);
	}
	@Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
	@Override public CompoundTag getUpdateTag(HolderGetter.Provider provider) { return saveWithoutMetadata(provider); }
}
