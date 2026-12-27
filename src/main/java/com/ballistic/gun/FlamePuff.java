package com.ballistic.gun;

import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jspecify.annotations.Nullable;

/**
 * 화염 방사기가 뿜은 불줄기의 한 마디. 분사하는 동안 틱마다 하나씩 분사구를 떠나고, 이웃한 마디끼리 이어져 한 줄기의 불이 된다.
 * 서버와 클라이언트가 같은 계산으로 따로 날린다: 서버의 것은 무엇을 태울지 정하고, 클라이언트의 것은 불길을 그린다.
 * <p>
 * 움직임: 빠르게 나가서 공기에 금세 느려진다 (약 12블록). 처음에는 아직 덜 탄 연료라 조금 처지고, 타오르면 뜨거운 공기가 되어 떠오른다.
 * 블록에 부딪히면 그 면을 따라 퍼지며 타오른다. 물에 닿으면 꺼진다.
 */
public final class FlamePuff {
	/** 사라지기까지의 시간 (틱). 뒤쪽은 불이 다 타고 남은 연기다. */
	public static final int LIFE = 22;
	/** 이 나이(틱)까지가 불이다: 닿으면 타고, 불이 붙는다. */
	public static final int BURN = 15;
	/** 분사구를 떠나는 빠르기 (블록/틱) 와, 틱마다 남는 비율. */
	public static final double SPEED = 1.5;
	private static final double DRAG = 0.9;
	/** 마디마다 흩어지는 정도 (블록/틱). */
	private static final double SCATTER = 0.07;
	/** 면에 부딪힐 때, 들이받던 빠르기 가운데 면 위로 퍼지는 빠르기가 되는 비율. */
	private static final double SPLASH = 0.45;
	/** 처음 몇 틱은 처지고 (덜 탄 연료), 그 뒤로는 떠오른다 (블록/틱²). */
	private static final int DROOP_TICKS = 4;
	private static final double DROOP = -0.014;
	private static final double LIFT = 0.021;

	public Vec3 position;
	public Vec3 previous;
	public Vec3 velocity;
	/** 분사구를 떠난 뒤 지난 틱 수. 떠나는 틱에 이미 한 걸음 나아가므로 1 에서 시작한다. */
	public int age;
	/** 마디마다 다른 값 (0~1): 불길의 무늬가 마디마다 다르게 일렁인다. */
	public final float seed;
	/** 분사구를 떠난 틱 (클라이언트가 적는다: 불길의 무늬를 떠난 시각에 묶는다). */
	public long born;
	/** 바로 앞서 나온 마디와 이어져 있는가 (방아쇠를 놓았다 다시 당기면 줄기가 끊긴다). */
	public final boolean linked;
	/** 블록에 부딪혀 그 면에 붙었는가. */
	public boolean landed;
	/** 이번 틱에 부딪힌 자리 (그 틱에만 있다). 서버가 그 자리에 불을 놓는다. */
	public @Nullable BlockHitResult landing;

	public FlamePuff(Vec3 nozzle, Vec3 direction, Vec3 carrier, float seed, boolean linked) {
		this.position = this.previous = nozzle;
		// 쏘는 사람이 움직이던 속도도 조금 실린다
		// 마디마다 조금씩 다른 쪽으로 흩어진다: 줄기가 곧은 막대가 아니라 일렁이며 나간다
		double a = seed * 97.13, b = seed * 53.71, c = seed * 71.37;
		Vec3 scatter = new Vec3(a - Math.floor(a) - 0.5, b - Math.floor(b) - 0.5, c - Math.floor(c) - 0.5).scale(SCATTER);
		this.velocity = direction.scale(SPEED / DRAG).add(carrier.scale(0.6)).add(scatter);
		this.seed = seed;
		this.linked = linked;
	}

	/** 한 틱 나아간다. 다 탔거나 물에 꺼졌으면 false. */
	public boolean step(Level level) {
		this.landing = null;
		if (++this.age > LIFE) {
			return false;
		}
		this.previous = this.position;
		this.velocity = this.velocity.scale(DRAG).add(0.0, this.age <= DROOP_TICKS ? DROOP : LIFT, 0.0);
		Vec3 next = this.position.add(this.velocity);
		BlockHitResult hit = level.clip(new ClipContext(this.position, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY,
				CollisionContext.empty()));
		if (hit.getType() == HitResult.Type.MISS) {
			this.position = next;
			return true;
		}
		if (!level.getFluidState(hit.getBlockPos()).isEmpty()) {
			return false;
		}
		// 면에 부딪혔다: 면 바로 앞에 붙고, 면을 따라 흐르던 속도만 조금 남는다
		Vec3 normal = hit.getDirection().getUnitVec3();
		this.position = hit.getLocation().add(normal.scale(0.08));
		// 면을 따라 흐르던 속도는 조금 남고, 면으로 들이받던 속도는 면 위에서 사방으로 퍼지는 속도가 된다 (마디마다 다른 쪽으로):
		// 벽에 뿜으면 불이 한 점에 뭉치지 않고 벽을 타고 넓게 번진다
		double into = Math.abs(this.velocity.dot(normal));
		Vec3 across = normal.cross(Math.abs(normal.y) > 0.9 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0)).normalize();
		double angle = (this.seed * 29.0 + this.age * 0.37) * Math.PI * 2.0;
		Vec3 spread = across.scale(Math.cos(angle)).add(normal.cross(across).scale(Math.sin(angle))).scale(into * SPLASH);
		this.velocity = this.velocity.subtract(normal.scale(this.velocity.dot(normal))).scale(0.45).add(spread).add(normal.scale(0.03));
		if (this.age <= BURN) {
			this.landing = hit;
		}
		this.landed = true;
		return true;
	}

	/** 불줄기의 굵기 (반지름, 블록). age 는 틱 (틱 사이의 값도 받는다). 멀리 갈수록 부풀고, 면에 붙으면 더 넓게 퍼진다. */
	public static float radius(float age, boolean landed) {
		float radius = 0.08F + 0.118F * Math.min(age, 19.0F);
		return landed ? radius * 1.2F : radius;
	}
}
