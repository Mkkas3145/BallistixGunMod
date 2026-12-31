package com.ballistic.gun;

import com.ballistic.DamagedPane;
import com.ballistic.ModBlocks;
import com.ballistic.item.BatItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import com.ballistic.PaneData;
import com.ballistic.PaneFracture;
import com.ballistic.PaneFracture.Blast;
import com.ballistic.GlassChip;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.BlockGetter;
import org.jspecify.annotations.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StainedGlassBlock;
import net.minecraft.world.level.block.StainedGlassPaneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;

/** Window damage is decided from the server's own swing or flight, never from client coordinates. */
public final class WindowImpact {
	private static final Map<ServerPlayer,Long> NEXT_SWING=new WeakHashMap<>();
	private WindowImpact() {}

	public static boolean glass(BlockState state) {
		return DamagedPane.window(state) || state.is(Blocks.GLASS) || state.is(Blocks.GLASS_PANE)
				|| state.is(Blocks.TINTED_GLASS) || state.getBlock() instanceof StainedGlassBlock
				|| state.getBlock() instanceof StainedGlassPaneBlock;
	}

	private static boolean allowed(ServerLevel level,ServerPlayer player,BlockPos pos) {
		if (player.isSpectator() || !level.hasChunkAt(pos)
				|| !level.getWorldBorder().isWithinBounds(pos) || !player.mayInteract(level,pos)) return false;
		// Adventure grants an interaction with our breakable prop, never general block destruction.
		if (player.gameMode.getGameModeForPlayer()==net.minecraft.world.level.GameType.ADVENTURE)
			return DamagedPane.window(level.getBlockState(pos));
		return player.mayBuild() && !player.blockActionRestricted(level,pos,player.gameMode());
	}

	// Same jamb, sill and lintel dimensions as the rendered Highlands window.
	public static boolean paneHit(Level level,BlockHitResult hit) {
		BlockPos pos=hit.getBlockPos();
		var state=level.getBlockState(pos);
		if (!glass(state)) return false;
		int axis=DamagedPane.axis(state);
		if (axis<0) return true;
		Vec3 point=hit.getLocation();
		double u=DamagedPane.across(axis,pos,point),v=point.y-pos.getY();
		if (DamagedPane.remnant(state)) return v>.069;
		Direction along=axis==0?Direction.EAST:Direction.SOUTH;
		return !(u<.075 && !DamagedPane.window(level.getBlockState(pos.relative(along.getOpposite())))
				|| u>(DamagedPane.window(level.getBlockState(pos.relative(along)))?.951:.925)
				|| v<.085 && !DamagedPane.window(level.getBlockState(pos.below()))
				|| v>.92 && !DamagedPane.window(level.getBlockState(pos.above())));
	}

	public static void swing(ServerPlayer player) {
		var weapon=player.getMainHandItem();
		if (!(weapon.getItem() instanceof BatItem bat) || !bat.timing.breaksGlass() || player.isUsingItem()
				|| player.cannotAttackWithItem(weapon,0)) return;
		long now=player.level().getGameTime();
		if (now<NEXT_SWING.getOrDefault(player,0L)) return;
		var hit=swingTarget(player,bat.timing);
		if (!chipsInPath(player,player.getEyePosition(),hit.getLocation(),true)
				&& (hit.getType()!=HitResult.Type.BLOCK || !breakAt(player,hit,true,player.getLookAngle()))) return;
		NEXT_SWING.put(player,now+bat.timing.swingTicks-2);
		weapon.hurtAndBreak(1,player,InteractionHand.MAIN_HAND);
		player.resetAttackStrengthTicker();
	}

	public static BlockHitResult swingTarget(Player player,BatItem.Timing timing) {
		double reach=switch (timing) {
			case SLEDGEHAMMER, FIRE_AXE, FIELD_SHOVEL -> 3.05;
			case CROWBAR, STEEL_PIPE -> 2.45;
			default -> 2.80;
		};
		Vec3 eye=player.getEyePosition();
		Vec3 end=eye.add(player.getLookAngle().scale(Math.min(reach,player.blockInteractionRange())));
		return trace(player.level(),eye,end,null,player);
	}

	private static final VoxelShape X_PLANE=Shapes.box(0,0,.4999,1,1,.5001);
	private static final VoxelShape Z_PLANE=Shapes.box(.4999,0,0,.5001,1,1);

	// Project the ray onto the actual glass, even at grazing angles. The player
	// movement grid must not turn a tiny open notch into a bullet stop.
	static BlockHitResult trace(Level level,Vec3 from,Vec3 end,@Nullable BlockPos passed,@Nullable Player melee) {
		return level.clip(new ClipContext(from,end,melee==null?ClipContext.Block.COLLIDER:ClipContext.Block.OUTLINE,
				ClipContext.Fluid.NONE,melee==null?CollisionContext.empty():CollisionContext.of(melee)) {
			@Override public VoxelShape getBlockShape(BlockState state,BlockGetter world,BlockPos pos) {
				if(pos.equals(passed)) return Shapes.empty();
				if(!DamagedPane.window(state)) return super.getBlockShape(state,world,pos);
				int axis=DamagedPane.axis(state);
				if(axis<0) return super.getBlockShape(state,world,pos);
				double delta=axis==0?end.z-from.z:end.x-from.x;
				if(Math.abs(delta)<1e-8) return super.getBlockShape(state,world,pos);
				double t=(axis==0?pos.getZ()+.5-from.z:pos.getX()+.5-from.x)/delta;
				if(t<0 || t>1) return Shapes.empty();
				Vec3 pt=from.lerp(end,t);
				double u=DamagedPane.across(axis,pos,pt),v=pt.y-pos.getY();
				if(u<0 || u>1 || v<0 || v>1) return Shapes.empty();
				var hit=new BlockHitResult(pt,Direction.UP,pos,false);
				if(paneHit(level,hit)) {
					PaneFracture sheet=state.is(ModBlocks.DAMAGED_PANE) && world.getBlockEntity(pos) instanceof PaneData data
							?data.fracture():DamagedPane.remnant(state)?PaneFracture.remnant(pos,axis):null;
					if(sheet!=null && !sheet.contains(u,v)) return Shapes.empty();
				}
				return axis==0?X_PLANE:Z_PLANE;
			}
		});
	}

	public static boolean canStrike(Player player,BlockHitResult hit) {
		return hit.getType()==HitResult.Type.BLOCK && paneHit(player.level(),hit)
				|| chipsInPath(player,player.getEyePosition(),hit.getLocation(),true);
	}

	static boolean chipsInPath(Player player,Vec3 from,Vec3 end,boolean melee) {
		if(from.distanceToSqr(end)<1e-12) return false;
		var level=player.level();
		var nearby=level.getEntitiesOfClass(GlassChip.class,new AABB(from,end).inflate(.32));
		boolean touched=false;
		for(var chip:nearby) {
			if(chip.tickCount<2 || chip.isRemoved()) continue;
			if(!chip.intersects(from,end,melee)) continue;
			if(level.isClientSide()) return true;
			if(player instanceof ServerPlayer server && chip.mayStrike(server)) {
				chip.split(server.level(),end.subtract(from).normalize());
				touched=true;
			}
		}
		return touched;
	}

	private static boolean connected(ServerLevel level,ServerPlayer player,BlockPos at,int axis) {
		if(!allowed(level,player,at)) return false;
		var state=level.getBlockState(at);
		return !DamagedPane.remnant(state) && DamagedPane.axis(state)==axis && state.getFluidState().isEmpty();
	}

	// Called only after movement has actually stopped against a block face. The
	// projectile's normal speed, not its tangential rolling speed, breaks glass.
	static boolean thrown(ServerLevel level, ServerPlayer player, Vec3 contact, Direction face, Vec3 velocity) {
		BlockPos pos=BlockPos.containing(contact);
		BlockState state=level.getBlockState(pos);
		if (!DamagedPane.window(state) || !state.getFluidState().isEmpty()) return false;
		int axis=DamagedPane.axis(state);
		if (axis>=0 && face.getAxis()!=(axis==0?Direction.Axis.Z:Direction.Axis.X)) return false;
		double speed=Math.abs(face.getAxis()==Direction.Axis.Z?velocity.z:velocity.x);
		Vec3 pt=switch (axis) {
			case 0 -> new Vec3(contact.x,contact.y,pos.getZ()+.5);
			case 1 -> new Vec3(pos.getX()+.5,contact.y,contact.z);
			default -> contact; // Corner and isolated panes use the same whole-block break as bullets.
		};
		var hit=new BlockHitResult(pt,face,pos,false);
		return strike(level,player,hit,true,velocity,.42+Math.min(.35,speed*.36),false);
	}

	private record Shock(BlockHitResult hit,double radius) {
		BlockPos pos() { return hit.getBlockPos(); }
		Vec3 point() { return hit.getLocation(); }
	}

	// Resolve visibility against the intact scene first. Breaking the near sheet
	// must not expose another window to the same blast later in the scan.
	static void blast(ServerLevel level,ServerPlayer player,Vec3 origin,double range) {
		int reach=(int)Math.ceil(range);
		BlockPos center=BlockPos.containing(origin);
		var isolated=new ArrayList<Shock>();
		var exposed=new LinkedHashMap<BlockPos,Shock>();
		for (BlockPos cursor:BlockPos.betweenClosed(center.offset(-reach,-reach,-reach),center.offset(reach,reach,reach))) {
			if (cursor.distSqr(center)>(range+1)*(range+1) || !level.hasChunkAt(cursor)) continue;
			var state=level.getBlockState(cursor);
			if (!DamagedPane.window(state) || !state.getFluidState().isEmpty() || !allowed(level,player,cursor)) continue;
			int axis=DamagedPane.axis(state);
			var pos=cursor.immutable();
			PaneFracture sheet=level.getBlockEntity(pos) instanceof PaneData pane?pane.fracture():
					DamagedPane.remnant(state)?PaneFracture.remnant(pos,axis):null;
			for (double[] sample:BLAST_SAMPLES) {
				double u=sample[0],v=sample[1];
				if (sheet!=null && !sheet.contains(u,v)) continue;
				Vec3 pt=Vec3.atBottomCenterOf(pos).add(axis==0?u-.5:0,v,axis==1?u-.5:0);
				Vec3 delta=pt.subtract(origin);
				double distance=delta.length();
				if (distance>=range || distance<1e-5) continue;
				var hit=trace(level,origin,pt.add(delta.scale(.02/distance)),null,null);
				if (hit.getType()!=HitResult.Type.BLOCK || !hit.getBlockPos().equals(pos) || !paneHit(level,hit)) continue;
				var shock=new Shock(hit,.32+.83*(1-distance/range));
				if(axis<0 || DamagedPane.remnant(state)) isolated.add(shock);
				else exposed.put(pos,shock);
				break;
			}
		}
		var audible=new ArrayList<Vec3>();
		while(!exposed.isEmpty()) {
			Shock first=exposed.pollFirstEntry().getValue();
			int axis=DamagedPane.axis(level.getBlockState(first.pos()));
			Direction across=axis==0?Direction.EAST:Direction.SOUTH;
			Direction[] sides={Direction.UP,Direction.DOWN,across,across.getOpposite()};
			var group=new ArrayList<Shock>();
			group.add(first);
			for(int i=0;i<group.size();i++) {
				for(Direction side:sides) {
					BlockPos next=group.get(i).pos().relative(side);
					if(exposed.containsKey(next) && DamagedPane.axis(level.getBlockState(next))==axis)
						group.add(exposed.remove(next));
				}
			}
			blastWindow(level,origin,group,axis,across,audible);
		}
		for(var shock:isolated) {
			if(strike(level,player,shock.hit,true,shock.point().subtract(origin),shock.radius,true))
				blastSound(level,shock.point(),audible);
		}
	}

	private static void blastWindow(ServerLevel level,Vec3 origin,ArrayList<Shock> group,int axis,Direction across,
			ArrayList<Vec3> audible) {
		BlockPos base=group.getFirst().pos();
		var front=new Blast(level.getRandom().nextInt());
		var cells=new LinkedHashMap<BlockPos,Blast.Hit>();
		for(var hit:group) {
			cells.put(hit.pos(),new Blast.Hit(DamagedPane.across(axis,base,hit.point()),hit.point().y-base.getY(),hit.radius));
		}
		cells.forEach((pos,hit)->{
			BlockPos right=pos.relative(across);
			front.add(hit,cells.get(right),cells.get(pos.above()),cells.get(right.above()));
		});
		// Uprights support the surviving shards. Horizontal block seams inside a column do not.
		for(var hit:group) {
			BlockPos bottom=hit.pos();
			if(cells.containsKey(bottom.below())) continue;
			int count=1;
			while(cells.containsKey(bottom.above(count))) count++;
			int x=axis==0?bottom.getX()-base.getX():bottom.getZ()-base.getZ();
			int y=bottom.getY()-base.getY();
			double removed=cutColumn(level,bottom,axis,count,(panes,fallen)->front.cut(panes,x,y,fallen));
			if(removed<=0) continue;
			for(int i=0;i<count;i++) {
				var local=cells.get(bottom.above(i));
				Vec3 pt=Vec3.atBottomCenterOf(base).add(axis==0?local.x()-.5:0,local.y(),axis==1?local.x()-.5:0);
				GlassChip.shed(level,pt,pt.subtract(origin).normalize(),2+(int)(removed*4/count),.179f);
				blastSound(level,pt,audible);
			}
		}
	}

	private static void blastSound(ServerLevel level,Vec3 pt,ArrayList<Vec3> audible) {
		if(audible.stream().noneMatch(p->p.distanceToSqr(pt)<9)) {
			sound(level,pt,true);
			audible.add(pt);
		}
	}

	private static final double[][] BLAST_SAMPLES={
			{.5,.5},{.23,.23},{.77,.77},{.23,.77},{.77,.23},{.5,.14},{.5,.86}
	};

	static boolean breakAt(ServerPlayer player,BlockHitResult hit,boolean smash,Vec3 direction) {
		boolean heavy=smash && player.getMainHandItem().getItem() instanceof BatItem bat
				&& (bat.timing==BatItem.Timing.SLEDGEHAMMER || bat.timing==BatItem.Timing.FIRE_AXE);
		double radius=heavy?.735:smash?.56:Math.clamp(.135+direction.length()*.00019,.17,.30);
		// A live attacker is required only for direct actions, never for an in-flight grenade.
		return player.isAlive() && strike(player.level(),player,hit,smash,direction,radius,false);
	}

	private static boolean strike(ServerLevel level,ServerPlayer player,BlockHitResult hit,boolean smash,Vec3 direction,
			double radius,boolean blast) {
		BlockPos pos=hit.getBlockPos();
		if (!allowed(level,player,pos) || !paneHit(level,hit)) return false;
		BlockState state=level.getBlockState(pos);
		int axis=DamagedPane.axis(state);
		Vec3 pt=hit.getLocation();
		double removed=0;
		if (axis<0 || !state.getFluidState().isEmpty()) {
			// Replace directly, avoiding the vanilla block-destruction particle cloud.
			if(!level.setBlock(pos,state.getFluidState().createLegacyBlock(),Block.UPDATE_ALL)) return false;
			removed=1;
		} else {
			double u=DamagedPane.across(axis,pos,pt),v=pt.y-pos.getY();
			int seed=level.getRandom().nextInt(8192);
			// Uprights stop a fracture. Vertical sections share a single continuous sheet.
			int low=!blast && !DamagedPane.remnant(state) && connected(level,player,pos.below(),axis)?-1:0;
			int high=!blast && !DamagedPane.remnant(state) && connected(level,player,pos.above(),axis)?1:0;
			removed=cutColumn(level,pos.above(low),axis,high-low+1,
					(panes,fallen)->PaneFracture.strikeColumn(panes,u,v-low,radius,seed,fallen));
		}
		if(removed<=0) return false;
		float size=smash?.179f:.133f;
		GlassChip.shed(level,pt,direction.normalize(),blast?2+(int)(removed*4):Math.min(18,9+(int)(removed*8)),size);
		if (!blast) sound(level,pt,smash);
		return true;
	}

	@FunctionalInterface
	private interface ColumnCut {
		void apply(PaneFracture[] panes,java.util.function.Consumer<PaneFracture.Point> fallen);
	}

	private static double cutColumn(ServerLevel level,BlockPos bottom,int axis,int count,ColumnCut cut) {
		double removed=0;
		PaneFracture[] sections=new PaneFracture[count];
		for(int i=0;i<sections.length;i++) {
			BlockPos at=bottom.above(i);
			sections[i]=level.getBlockEntity(at) instanceof PaneData data?data.fracture():
					DamagedPane.remnant(level.getBlockState(at))?PaneFracture.remnant(at,axis):new PaneFracture(at,axis,new int[0]);
		}
		var original=sections.clone();
		cut.apply(sections,center->{
			Vec3 loc=Vec3.atBottomCenterOf(bottom).add(axis==0?center.x()-.5:0,center.y(),axis==0?0:center.x()-.5);
			GlassChip.shed(level,loc,axis==0?new Vec3(0,0,.45):new Vec3(.45,0,0),1,.196f);
		});
		for(int i=0;i<sections.length;i++) {
			var after=sections[i];
			var before=original[i];
			if(after==before) continue;
			BlockPos at=bottom.above(i);
			var old=level.getBlockState(at);
			BlockState damaged=DamagedPane.damage(axis).setValue(DamagedPane.REMNANT,DamagedPane.remnant(old));
			if(!old.is(ModBlocks.DAMAGED_PANE) && !level.setBlock(at,damaged,Block.UPDATE_CLIENTS)) continue;
			if(level.getBlockEntity(at) instanceof PaneData pane) {
				pane.apply(level,old,after);
				level.sendBlockUpdated(at,old,damaged,Block.UPDATE_CLIENTS);
				removed+=before.remaining()-after.remaining();
			}
		}
		return removed;
	}

	private static void sound(ServerLevel level,Vec3 pt,boolean smash) {
		level.playSound(null,pt.x,pt.y,pt.z,SoundEvents.GLASS.breakSound().orElseThrow().value(),
				SoundSource.BLOCKS,smash?1f:.55f,smash?.91f:1.33f);
	}
}
