package com.ballistic.gun;

import com.ballistic.Ballistic;
import com.ballistic.ModSounds;
import com.ballistic.item.GrenadeItem.Kind;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.util.ExtraCodecs;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import java.util.UUID;
import java.util.List;
import net.minecraft.world.phys.shapes.Shapes;
import java.util.function.Consumer;

/** Dedicated, tracked projectile. Velocity is in blocks per tick. */
public final class Grenade extends Entity {
	private static final double GLASS_SPEED=.18;
	private static final ResourceKey<EntityType<?>> KEY=ResourceKey.create(Registries.ENTITY_TYPE,Ballistic.id("grenade"));
	public static final EntityType<Grenade> TYPE=Registry.register(BuiltInRegistries.ENTITY_TYPE,KEY,
			EntityType.Builder.<Grenade>of(Grenade::new,MobCategory.MISC).sized(.16f,.16f)
					.clientTrackingRange(10).updateInterval(1).noSummon().build(KEY));
	private static final EntityDataAccessor<Quaternionfc> ROTATION=SynchedEntityData.defineId(Grenade.class,EntityDataSerializers.QUATERNION);
	private static final EntityDataAccessor<Integer> KIND=SynchedEntityData.defineId(Grenade.class,EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> COOKED=SynchedEntityData.defineId(Grenade.class,EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Long> BURST=SynchedEntityData.defineId(Grenade.class,EntityDataSerializers.LONG);
	public static final int SMOKE_TICKS=380, FIRE_TICKS=140;
	public static Consumer<Grenade> effects=g->{};
	private UUID owner;
	private int bodyCooldown;
	private boolean rolling;
	private int age;
	private boolean notified;
	private final GrenadeMotion motion=new GrenadeMotion();
	private final Quaternionf previous=new Quaternionf(), current=new Quaternionf();

	public static void init() {}
	public Grenade(EntityType<? extends Grenade> type,Level world) { super(type,world); }
	@Override protected void defineSynchedData(SynchedEntityData.Builder data) {
		data.define(ROTATION,new Quaternionf());
		data.define(KIND,0);
		data.define(COOKED,false);
		data.define(BURST,-1L);
	}
	// The server resolves each contact once. Clients interpolate the resulting flight and orientation.
	@Override protected InterpolationHandler createInterpolationHandler() { return LinearInterpolationHandler.create(this,1); }
	@Override public boolean hurtServer(ServerLevel level,DamageSource damage,float amount) { return false; }
	@Override public boolean shouldRenderAtSqrDistance(double d) { return d<128*128; }
	public Kind kind() { return Kind.values()[entityData.get(KIND)]; }
	public void rotation(float partial, Quaternionf out) { previous.slerp(current,partial,out); }
	public boolean cooked() { return entityData.get(COOKED); }
	public boolean active() { return entityData.get(BURST)>=0; }
	public int elapsed() { return (int)Math.max(0,level().getGameTime()-entityData.get(BURST)); }

	static boolean launch(ServerPlayer thrower,Kind kind,float draw,int elapsed,boolean dropped) {
		var level=thrower.level();
		var g=new Grenade(TYPE,level);
		g.owner=thrower.getUUID();
		g.age=elapsed;
		g.entityData.set(COOKED,elapsed>0 || dropped);
		g.entityData.set(KIND,kind.ordinal());
		Vec3 direction=thrower.getLookAngle();
		g.motion.launch(direction,draw,dropped);
		g.entityData.set(ROTATION,new Quaternionf(g.motion.attitude));
		if (dropped && elapsed<kind.fuse) {
			// A live grenade put down on a slot change starts at rest at the player's feet.
			// If airborne, let gravity take over without snapping through a floor.
			g.setPos(thrower.position());
		} else {
			// A normal throw or a fuse expiring in hand still originates at the hand.
			g.setPos(thrower.getEyePosition().add(0,dropped?-.32:-.1,0));
			g.move(MoverType.SELF,direction.scale(.32));
			if (!dropped) g.setDeltaMovement(direction.scale(.45+.62*draw).add(0,.055,0)
					.add(thrower.getDeltaMovement().multiply(1,.65,1)));
		}
		if (!level.addFreshEntity(g)) return false;
		if (elapsed>=kind.fuse) g.burst(level);
		return true;
	}

	@Override public void tick() {
		super.tick();
		if (level().isClientSide()) {
			previous.set(current);
			current.set(entityData.get(ROTATION));
			if (tickCount<=1) previous.set(current);
		}
		if (active()) {
			if (level().isClientSide()) {
				if (!notified) {
					notified=true;
					if (kind()==Kind.SMOKE || kind()==Kind.MOLOTOV || elapsed()<5) effects.accept(this);
				}
			} else if (kind()==Kind.MOLOTOV) {
				if (elapsed()>=FIRE_TICKS) discard();
				else if (elapsed()%5==0) burn((ServerLevel)level());
			} else if (elapsed()>=(kind()==Kind.SMOKE?SMOKE_TICKS:5)) discard();
			return;
		}
		if (level().isClientSide()) return;
		if (kind()==Kind.MOLOTOV && isInWater()) {
			discard();
			return;
		}
		integrate();
		entityData.set(ROTATION,new Quaternionf(motion.attitude));
		age++;
		// Keep the canister moving through a high lob. The persistent field starts on landing.
		if (!cooked() && kind()==Kind.SMOKE && (!onGround() || getDeltaMovement().lengthSqr()>.0025) && age<kind().fuse+95 && !isInWater()) return;
		if (!active() && level() instanceof ServerLevel server && age>=kind().fuse) burst(server);
	}

	private void burst(ServerLevel server) {
		setDeltaMovement(Vec3.ZERO);
		entityData.set(BURST,server.getGameTime());
		com.ballistic.world.CrowFlocks.noise(server, position(), switch (kind()) {
			case FRAG -> 112;
			case FLASH -> 80;
			case SMOKE -> 34;
			case MOLOTOV -> 24;
		});
		// Apply the pressure wave before evaluating fragment cover and flash visibility.
		if (kind()==Kind.FRAG || kind()==Kind.FLASH) {
			var thrower=windowOwner(server);
			if (thrower!=null) WindowImpact.blast(server,thrower,getBoundingBox().getCenter(),kind()==Kind.FRAG?5.5:2.5);
		}
		switch (kind()) {
			case FRAG -> {
				var event=new BlastPayload(getBoundingBox().getCenter());
				for (var listener:server.players()) {
					if (listener.getEyePosition().distanceToSqr(event.origin())<=ModSounds.BLAST_RANGE*ModSounds.BLAST_RANGE)
						ServerPlayNetworking.send(listener,event);
				}
				blast(server);
			}
			case MOLOTOV -> {
				server.playSound(null,getX(),getY(),getZ(),ModSounds.GRENADE_MOLOTOV,SoundSource.PLAYERS,1,1);
				burn(server);
			}
			case FLASH -> server.playSound(null,getX(),getY(),getZ(),ModSounds.GRENADE_FLASH,SoundSource.PLAYERS,1,1);
			case SMOKE -> server.playSound(null,getX(),getY(),getZ(),ModSounds.GRENADE_HISS,SoundSource.PLAYERS,1,1);
		}
	}

	private ServerPlayer windowOwner(ServerLevel server) {
		if (owner==null || com.ballistic.world.SpawnZone.contains(server)) return null;
		// A respawn can replace the player entity or send it to another dimension.
		return server.getServer().getPlayerList().getPlayer(owner);
	}

	private boolean breakWindow(Vec3 step,Vec3 moved,Vec3 velocity) {
		boolean x=Math.abs(velocity.x)>=GLASS_SPEED && blocked(step.x,moved.x)!=0;
		boolean z=Math.abs(velocity.z)>=GLASS_SPEED && blocked(step.z,moved.z)!=0;
		if (!x && !z) return false;
		var server=(ServerLevel)level();
		var player=windowOwner(server);
		if (player==null) return false;
		var box=getBoundingBox();
		Vec3 center=box.getCenter();
		if (x && WindowImpact.thrown(server,player,center.add(Math.copySign(box.getXsize()*.5+.001,step.x),0,0),
				step.x>0?Direction.WEST:Direction.EAST,velocity)) return true;
		return z && WindowImpact.thrown(server,player,center.add(0,0,Math.copySign(box.getZsize()*.5+.001,step.z)),
				step.z>0?Direction.NORTH:Direction.SOUTH,velocity);
	}

	private void integrate() {
		Vec3 v=getDeltaMovement();
		boolean wet=isInWater();
		// Gather moving obstacles once per tick. The thrower's own body is clear by the fourth tick.
		if (bodyCooldown>0) bodyCooldown--;
		var bodies=bodyCooldown==0 && v.lengthSqr()>.006
				? level().getEntitiesOfClass(LivingEntity.class,getBoundingBox().expandTowards(v).inflate(.15),
						e->e.isAlive() && !e.isSpectator() && (tickCount>=4 || !e.getUUID().equals(owner)))
				: List.<LivingEntity>of();
		int steps=Math.clamp((int)Math.ceil(v.length()/.065),4,32);
		double dt=1.0/steps,hardest=0;
		boolean groundContact=false;
		for (int i=0;i<steps;i++) {
			// Quadratic air resistance. Substeps bound the deflection at contact.
			v=v.scale(1/(1+(wet?.6:.009)*v.length()*dt)).add(0,-(wet?.011:.024525)*dt,0);
			motion.advance(dt,wet);
			Vec3 wanted=v.scale(dt), before=position();
			Vec3 step=wanted;
			if (bodyCooldown==0) for (var body:bodies) {
				var bounds=body.getBoundingBox();
				if (bounds.intersects(getBoundingBox())) continue;
				if (bounds.intersects(getBoundingBox().expandTowards(step)))
					step=Entity.collideBoundingBox(this,step,getBoundingBox(),level(),List.of(Shapes.create(bounds)));
			}
			move(MoverType.SELF,step);
			Vec3 moved=position().subtract(before);
			if (breakWindow(step,moved,v)) {
				// Re-test only the blocked part against the new hole. The remaining
				// frame, bodies and walls still take part in normal contact resolution.
				v=v.scale(.76);
				move(MoverType.SELF,step.subtract(moved));
				moved=position().subtract(before);
			}
			double nx=blocked(wanted.x,moved.x), ny=blocked(wanted.y,moved.y), nz=blocked(wanted.z,moved.z);
			if (nx!=0 || ny!=0 || nz!=0) {
				if (kind()==Kind.MOLOTOV) {
					setDeltaMovement(Vec3.ZERO);
					if (level() instanceof ServerLevel server) burst(server);
					return;
				}
				// Resolve corner contacts per face so a floor never cancels a wall rebound.
				if (nx!=0) {
					hardest=Math.max(hardest,Math.abs(v.x));
					v=collide(v,new Vec3(nx,0,0),step.x!=wanted.x,wet,dt);
				}
				if (nz!=0) {
					hardest=Math.max(hardest,Math.abs(v.z));
					v=collide(v,new Vec3(0,0,nz),step.z!=wanted.z,wet,dt);
				}
				if (ny!=0) {
					hardest=Math.max(hardest,Math.abs(v.y));
					v=collide(v,new Vec3(0,ny,0),step.y!=wanted.y,wet,dt);
					groundContact=ny>0 && step.y==wanted.y && v.y==0;
				}
			}
		}
		if (hardest>.04)
			level().playSound(null,getX(),getY(),getZ(),ModSounds.GRENADE_BOUNCE,SoundSource.PLAYERS,
					(float)Math.min(.85,Math.sqrt(hardest)*.92),1.1f-(float)hardest*.2f);
		double speed=v.horizontalDistance();
		if (groundContact && speed>.025 && !wet && !rolling)
			level().playSound(null,getX(),getY(),getZ(),ModSounds.GRENADE_ROLL,SoundSource.PLAYERS,
					(float)Math.min(.62,.12+speed*1.8),1);
		rolling=groundContact && !wet && speed>.025;
		setDeltaMovement(v);
	}

	private Vec3 collide(Vec3 velocity,Vec3 normal,boolean hitBody,boolean wet,double dt) {
		if (hitBody) bodyCooldown=3;
		var contact=BlockPos.containing(getBoundingBox().getCenter().subtract(normal.scale(.085)));
		return motion.contact(kind(),velocity,normal,level().getBlockState(contact),hitBody,wet,dt);
	}

	private static double blocked(double intended,double moved) {
		return Math.abs(intended-moved)>1e-6 ? -Math.signum(intended) : 0;
	}

	public boolean visible(Vec3 point) {
		return level().clip(new ClipContext(getBoundingBox().getCenter(),point,ClipContext.Block.COLLIDER,
				ClipContext.Fluid.NONE,this)).getType()==HitResult.Type.MISS;
	}

	// Sample the impact surface, then spread from the nearest wet patch over connected terrain.
	public record Patch(Vec3 point,float ignition,float end) {}
	private List<Patch> pool;
	public List<Patch> firePoints() {
		if (pool!=null) return pool;
		var cells=new Vec3[13*13];
		var time=new float[cells.length];
		java.util.Arrays.fill(time,Float.POSITIVE_INFINITY);
		var center=getBoundingBox().getCenter();
		int start=-1;
		double closest=Double.POSITIVE_INFINITY;
		for (int x=-5;x<=5;x++) for (int z=-5;z<=5;z++) {
			if (x*x+z*z>31) continue;
			var top=center.add(x*.5,.32,z*.5);
			if (!visible(top)) continue;
			var hit=level().clip(new ClipContext(top,top.add(0,-2.3,0),ClipContext.Block.COLLIDER,ClipContext.Fluid.ANY,this));
			if (hit.getType()!=HitResult.Type.BLOCK || hit.getDirection()!=net.minecraft.core.Direction.UP
					|| !level().getFluidState(hit.getBlockPos()).isEmpty()) continue;
			int i=x+6+13*(z+6);
			cells[i]=hit.getLocation();
			double d=cells[i].distanceToSqr(center);
			if (d<closest) { closest=d; start=i; }
		}
		pool=new java.util.ArrayList<>();
		if (start<0) return pool;
		time[start]=0;
		var rng=new java.util.Random(getUUID().getLeastSignificantBits());
		var visited=new boolean[cells.length];
		int[] edges={1,-1,13,-13,12,-12,14,-14};
		while (true) {
			int i=-1;
			for (int j=0;j<cells.length;j++) if (!visited[j] && time[j]<24 && (i<0 || time[j]<time[i])) i=j;
			if (i<0) break;
			visited[i]=true;
			var point=cells[i];
			float distance=(float)point.distanceTo(center);
			float end=FIRE_TICKS-Math.max(0,distance-1)*12-rng.nextFloat()*26;
			if (distance<2.1 || rng.nextFloat()>.35) pool.add(new Patch(point,time[i],end));
			for (int edge:edges) {
				int j=i+edge;
				if (cells[j]==null || visited[j] || cells[j].y-point.y>.35) continue;
				float delay=(.48f+3.3f*rng.nextFloat())*(float)point.distanceTo(cells[j])*1.6f;
				time[j]=Math.min(time[j],time[i]+delay);
			}
		}
		return pool;
	}

	private void burn(ServerLevel server) {
		if (com.ballistic.world.SpawnZone.contains(server)) return;
		for (var target:server.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(3.5))) {
			if (target.fireImmune() || target.isInWater() || target.isSpectator()) continue;
			var box=target.getBoundingBox().inflate(.29,.08,.29);
			for (var patch:firePoints()) {
				if (elapsed()<patch.ignition || elapsed()>=patch.end) continue;
				var point=patch.point;
				if (!box.contains(point.add(0,.1,0)) && !box.contains(point.add(0,.57,0))) continue;
				if (target.hurtServer(server,server.damageSources().inFire(),3)) target.igniteForSeconds(2);
				break;
			}
		}
	}

	private void blast(ServerLevel level) {
		var damage=level.damageSources().explosion(this,owner==null?null:level.getEntity(owner));
		FragBurst.apply(level,this,damage);
	}

	@Override protected void addAdditionalSaveData(ValueOutput out) {
		out.putInt("kind",kind().ordinal());
		out.putInt("age",age);
		out.store("attitude",ExtraCodecs.QUATERNIONF,motion.attitude);
		out.store("spin",Vec3.CODEC,motion.omega);
		out.putBoolean("cooked",cooked());
		out.putLong("burst",entityData.get(BURST));
		if (owner!=null) { out.putLong("ownerHigh",owner.getMostSignificantBits()); out.putLong("ownerLow",owner.getLeastSignificantBits()); }
	}
	@Override protected void readAdditionalSaveData(ValueInput in) {
		entityData.set(KIND,Math.clamp(in.getIntOr("kind",0),0,Kind.values().length-1));
		age=in.getIntOr("age",0);
		in.read("attitude",ExtraCodecs.QUATERNIONF).ifPresent(motion.attitude::set);
		motion.omega=in.read("spin",Vec3.CODEC).orElse(Vec3.ZERO);
		entityData.set(ROTATION,new Quaternionf(motion.attitude));
		entityData.set(COOKED,in.getBooleanOr("cooked",false));
		entityData.set(BURST,in.getLongOr("burst",-1));
		in.getLong("ownerHigh").ifPresent(hi -> owner=new UUID(hi,in.getLongOr("ownerLow",0)));
	}
}
