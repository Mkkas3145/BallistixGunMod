package com.ballistic.gun;

import com.ballistic.ModBlocks;
import com.ballistic.item.GrenadeItem.Kind;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** World-space angular velocity (radians/tick) and contact impulses per unit mass. */
final class GrenadeMotion {
	private static final Vec3 UP = new Vec3(0,1,0);
	final Quaternionf attitude = new Quaternionf();
	Vec3 omega = Vec3.ZERO;

	private record Surface(double rebound, double grip, double rollingResistance) {}
	private static final Surface STONE = new Surface(.58,.62,.30);
	private static final Surface METAL = new Surface(.65,.47,.22);
	private static final Surface TIMBER = new Surface(.44,.65,.42);
	private static final Surface SOIL = new Surface(.27,.83,.66);
	private static final Surface SAND = new Surface(.12,.94,.87);
	private static final Surface ICE = new Surface(.52,.045,.024);
	private static final Surface RUBBER = new Surface(.74,.86,.45);
	private static final Surface BODY = new Surface(.16,.75,.62);

	private static Surface surface(BlockState state, boolean body) {
		if (body) return BODY;
		if (state.is(ModBlocks.RUBBER_BLOCK)) return RUBBER;
		if (state.getBlock().getFriction()>.85) return ICE;
		var sound=state.getSounds().orElse(null);
		if (sound==BlockSoundSets.SAND || sound==BlockSoundSets.SNOW || sound==BlockSoundSets.MUD) return SAND;
		if (ModBlocks.TERRAIN.contains(state.getBlock()) || sound==BlockSoundSets.GRASS ||
				sound==BlockSoundSets.GRAVEL || sound==BlockSoundSets.MOSS) return SOIL;
		if (sound==BlockSoundSets.METAL || sound==BlockSoundSets.IRON || sound==BlockSoundSets.COPPER) return METAL;
		if (sound==BlockSoundSets.WOOD || sound==BlockSoundSets.CHERRY_WOOD) return TIMBER;
		return STONE;
	}

	void launch(Vec3 direction, float draw, boolean dropped) {
		Vec3 right=UP.cross(direction).normalize();
		if (right.lengthSqr()<.5) right=new Vec3(1,0,0);
		omega=dropped ? Vec3.ZERO : right.scale(.46+.42*draw).add(direction.scale(.18));
		attitude.rotationAxis(.34f,(float)right.x,0,(float)right.z);
		if (!dropped) attitude.rotateAxis(.28f,(float)direction.x,(float)direction.y,(float)direction.z);
	}

	void advance(double dt, boolean wet) {
		double speed=omega.length();
		if (speed<1e-6) return;
		attitude.premul(new Quaternionf().rotationAxis((float)(speed*dt),
				(float)(omega.x/speed),(float)(omega.y/speed),(float)(omega.z/speed))).normalize();
		omega=omega.scale(1/(1+(wet?.35:.004)*dt));
	}

	Vec3 contact(Kind kind, Vec3 v, Vec3 normal, BlockState state, boolean body, boolean wet, double dt) {
		Surface material=surface(state,body);
		double speed=-v.dot(normal);
		if (speed<=0) return v;
		Vec3 tangent=v.add(normal.scale(speed));
		Vector3f axis=attitude.transformPositiveY(new Vector3f());
		double alignment=axis.x*normal.x+axis.y*normal.y+axis.z*normal.z;
		double end=Math.abs(alignment);
		boolean round=kind==Kind.FRAG;
		double radius=round ? .048+.018*end : .034+.034*end;
		double inertia=round ? .0011 : .0017;
		double restitution=material.rebound*(round ? 1-.09*end : .95-.27*end);
		if (wet) restitution*=.22;

		// On an oblique strike the rounded shoulder or canister rim redirects part of
		// the tangential energy into a skip. Remove that energy from the tangent.
		double bounce=0;
		if (speed>.035) {
			double lateral=tangent.length();
			double rim=round ? .12 : .08+.15*4*end*(1-end);
			double lift=Math.min(lateral*.30,Math.sqrt(speed*lateral*rim))*restitution;
			bounce=Math.hypot(speed*restitution,lift);
			if (bounce<.024) bounce=0;
			else if (lateral>0) tangent=tangent.scale(Math.sqrt(1-lift*lift/(lateral*lateral)));
		}

		// Coulomb friction acts at the contact patch. It changes both translation
		// and spin, including backspin after a wall strike.
		if (bounce>0) {
			// A tipped shell lands off-centre. Spend some of the impact energy
			// on a change of spin, bounded by the energy lost along the normal.
			Vec3 offset=new Vec3(axis.x,axis.y,axis.z).scale(-alignment*(round?.021:.045));
			Vec3 torque=offset.cross(normal).scale((speed+bounce)/inertia);
			double limit=Math.sqrt(omega.lengthSqr()+.5*speed*speed*(1-restitution*restitution)/inertia);
			omega=omega.add(torque);
			if (omega.lengthSqr()>limit*limit) omega=omega.normalize().scale(limit);
		}
		Vec3 arm=normal.scale(-radius);
		Vec3 slip=tangent.add(omega.cross(arm));
		double impulse=Math.min(material.grip*(speed+bounce),slip.length()/(1+radius*radius/inertia));
		Vec3 friction=slip.normalize().scale(-impulse);
		tangent=tangent.add(friction);
		omega=omega.add(arm.cross(friction).scale(1/inertia));
		if (omega.lengthSqr()>8.41) omega=omega.normalize().scale(2.9);

		if (bounce>0) {
			// Deformation and tumbling dissipate energy on each impact, even if
			// the contact patch is already rolling without slip.
			double loss=material.rollingResistance*(speed+bounce);
			double keep=1-Math.min(.34,loss/Math.max(.001,tangent.length()));
			tangent=tangent.scale(keep);
			omega=omega.scale(keep);
		}
		if (normal.y>0 && bounce==0) {
			// Dissipation while rolling on a rough surface, even when slip reaches zero.
			double resistance=material.rollingResistance*(.024525+.16*tangent.length())*dt;
			double keep=Math.max(0,1-resistance/Math.max(1e-8,tangent.length()));
			tangent=tangent.scale(keep);
			omega=omega.scale(keep/(1+.22*dt));
			if (tangent.lengthSqr()<.000025) {
				omega=Vec3.ZERO;
				tangent=Vec3.ZERO;
			}
			if (tangent.lengthSqr()<.0036) settle(axis,dt);
		}
		return tangent.add(normal.scale(bounce));
	}

	// A resting canister lies on its side unless it landed squarely on its base.
	private void settle(Vector3f axis,double dt) {
		Vector3f target=new Vector3f(axis.x,0,axis.z);
		if (axis.y>.96f) target.set(0,1,0);
		else if (target.lengthSquared()<1e-7f) target.set(1,0,0);
		else target.normalize();
		float angle=axis.angle(target);
		if (angle<.0001f) return;
		Quaternionf correction=new Quaternionf().rotationTo(axis,target);
		attitude.premul(new Quaternionf().slerp(correction,(float)Math.min(1,.3*dt/angle))).normalize();
	}
}
