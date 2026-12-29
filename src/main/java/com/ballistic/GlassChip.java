package com.ballistic;

import net.minecraft.core.Registry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Physical slivers, hit separately from normal attack targets so they never stop a shot. */
public final class GlassChip extends Entity {
	private static final EntityDataAccessor<Float> WIDTH=SynchedEntityData.defineId(GlassChip.class,EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Boolean> FLAT=SynchedEntityData.defineId(GlassChip.class,EntityDataSerializers.BOOLEAN);
	private static final int LIMIT=48;
	public static final EntityType<GlassChip> TYPE=register();
	private int life;
	private BlockPos source;
	public BlockPos source() { return source; }
	public boolean mayStrike(ServerPlayer player) {
		ServerLevel server=player.level();
		BlockPos at=blockPosition();
		if(player.isSpectator() || !player.isAlive() || !server.getWorldBorder().isWithinBounds(at)
				|| !player.mayInteract(server,at)) return false;
		return player.mayBuild() || player.gameMode.getGameModeForPlayer()==net.minecraft.world.level.GameType.ADVENTURE && source!=null;
	}
	private float settling;
	public float air(float partial) { return flat()?1-Math.clamp((settling-1+partial)/3f,0,1):1; }
	public float heading() { return (getUUID().hashCode() & 1023)*360f/1024; }
	public float tip() { return ((getUUID().hashCode()>>>12)&15)/20f-.375f; }
	public float breadth() { return .19f+((getUUID().hashCode()>>>19)&15)*.011f; }

	// A settled sliver is a thin triangular prism. Test its footprint in its local axes.
	public boolean intersects(Vec3 from,Vec3 end,boolean melee) {
		AABB box=target().inflate(melee?.125:.012);
		if(!box.contains(from) && box.clip(from,end).isEmpty()) return false;
		if(melee || !flat()) return true;
		float rotation=(float)-Math.toRadians(heading());
		Vec3 a=from.subtract(position()).yRot(rotation).scale(1/width());
		Vec3 b=end.subtract(position()).yRot(rotation).scale(1/width());
		double low=0,high=1;
		double[] x={-.57,tip(),.53},z={breadth(),-breadth(),breadth()*.45};
		for(int side=0;side<5;side++) {
			double nx=0,ny=0,nz=0,c;
			if(side<3) {
				int j=(side+1)%3;
				nx=z[side]-z[j]; nz=x[j]-x[side];
				c=-(nx*x[side]+nz*z[side])+.014;
			} else {
				ny=side==3?1:-1;
				c=side==3?0:.017/width();
			}
			double fa=nx*a.x+ny*a.y+nz*a.z+c,fb=nx*b.x+ny*b.y+nz*b.z+c;
			if(fa<0 && fb<0) return false;
			if(fa<0) low=Math.max(low,fa/(fa-fb));
			if(fb<0) high=Math.min(high,fa/(fa-fb));
			if(low>high) return false;
		}
		return true;
	}

	private static EntityType<GlassChip> register() {
		var key=ResourceKey.create(Registries.ENTITY_TYPE,Ballistic.id("glass_chip"));
		return Registry.register(BuiltInRegistries.ENTITY_TYPE,key,EntityType.Builder.<GlassChip>of(GlassChip::new,MobCategory.MISC)
				.sized(.055f,.025f).clientTrackingRange(4).updateInterval(1).noSummon().build(key));
	}
	public static void init() {}
	public GlassChip(EntityType<? extends GlassChip> type,Level level) { super(type,level); }

	// Predict the same short flight on the client. Vanilla interpolates server
	// corrections relative to that movement, retaining the previous frame position.
	@Override public MoveSimulationType getMoveSimulationType() {
		return MoveSimulationType.SERVER_AND_CLIENT;
	}
	@Override protected InterpolationHandler createInterpolationHandler() {
		return LinearInterpolationHandler.create(this,2);
	}

	@Override protected void defineSynchedData(SynchedEntityData.Builder data) {
		data.define(WIDTH,.14f);
		data.define(FLAT,false);
	}
	@Override public boolean shouldRenderAtSqrDistance(double distance) { return distance<32*32; }
	public float width() { return entityData.get(WIDTH); }
	public boolean flat() { return entityData.get(FLAT); }
	public AABB target() {
		double radius=width()*.70;
		return getBoundingBox().inflate(radius,flat()?.025:radius,radius);
	}
	public static void shed(ServerLevel level,Vec3 point,Vec3 direction,int count,float scale) {
		BlockPos at=BlockPos.containing(point);
		shed(level,point,direction,count,scale,DamagedPane.window(level.getBlockState(at))?at:null);
	}
	private static void shed(ServerLevel level,Vec3 point,Vec3 direction,int count,float scale,BlockPos source) {
		int room=LIMIT-level.getEntitiesOfClass(GlassChip.class,new AABB(point,point).inflate(5)).size();
		var rng=level.getRandom();
		for(int i=0;i<Math.min(count,room);i++) {
			GlassChip chip=new GlassChip(TYPE,level);
			chip.source=source;
			float size=scale*(i==0?1:.30f+.58f*rng.nextFloat());
			chip.entityData.set(WIDTH,size);
			double spread=scale>.10f?.085:.047;
			boolean backward=i%4==2;
			double push=(backward?-1:1)*(.10+rng.nextDouble()*.17);
			Vec3 velocity=direction.scale(push).add(-direction.z*rng.nextGaussian()*spread,
					.035+rng.nextDouble()*spread*2,direction.x*rng.nextGaussian()*spread);
			chip.setPos(point.add(direction.scale(backward?-.12:.12)).add(0,.018,0));
			chip.setDeltaMovement(velocity);
			level.addFreshEntity(chip);
		}
	}

	public void split(ServerLevel level,Vec3 direction) {
		if(isRemoved()) return;
		discard();
		level.playSound(null,getX(),getY(),getZ(),SoundEvents.GLASS.breakSound().orElseThrow().value(),
				SoundSource.BLOCKS,.27f,1.62f+random.nextFloat()*.27f);
		if(width()>.085f) shed(level,position(),direction,3,Math.min(.083f,width()*.51f),source);
	}

	@Override public void tick() {
		super.tick();
		boolean client=level().isClientSide();
		if(client) {
			settling=flat()?Math.min(4,settling+1):0;
			if(flat()) return;
		} else {
			life++;
			if(source!=null) {
				if(life%40==0 && level().hasChunkAt(source) && !level().getBlockState(source).is(ModBlocks.DAMAGED_PANE)) {
					discard();
					return;
				}
			} else if(life>(width()>.085f?2400:380)) { discard(); return; }
			if(flat()) {
				if(tickCount%10!=0 || !level().noCollision(this,getBoundingBox().move(0,-.03,0))) return;
				entityData.set(FLAT,false);
			}
		}
		Vec3 v=getDeltaMovement().add(0,-.041,0);
		move(MoverType.SELF,v);
		if(onGround() && v.y<0) {
			if(v.y>-.128 && v.horizontalDistanceSqr()<.005) {
				if(!client) entityData.set(FLAT,true);
				setDeltaMovement(Vec3.ZERO);
				return;
			}
			if(!client && v.y<-.24 && width()>.14f)
				level().playSound(null,getX(),getY(),getZ(),SoundEvents.GLASS.hitSound().orElseThrow().value(),SoundSource.BLOCKS,.16f,1.6f);
			v=v.multiply(.48,-.26,.48);
		}
		if(horizontalCollision) {
			Vec3 actual=getDeltaMovement();
			v=v.multiply(actual.x==0?-.29:1,1,actual.z==0?-.29:1);
		}
		if(verticalCollision && !onGround() && v.y>0) v=v.multiply(1,-.17,1);
		setDeltaMovement(v.scale(.975));
	}
	@Override public boolean hurtServer(ServerLevel level,DamageSource source,float amount) { return false; }
	@Override protected void addAdditionalSaveData(ValueOutput out) {
		if(source!=null) out.putLong("pane",source.asLong());
		out.putFloat("width",width()); out.putBoolean("flat",flat()); out.putInt("life",life);
	}
	@Override protected void readAdditionalSaveData(ValueInput in) {
		entityData.set(WIDTH,Math.clamp(in.getFloatOr("width",.14f),.02f,.32f));
		entityData.set(FLAT,in.getBooleanOr("flat",false));
		life=in.getIntOr("life",0);
		source=in.getLong("pane").map(BlockPos::of).orElse(null);
	}
}
