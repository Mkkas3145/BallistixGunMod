package com.ballistic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Locale;
import java.util.Optional;

/** Small static scenery. Only substantial objects impede movement. */
public final class RuinDetailBlock extends Block {
	public enum Kind implements StringRepresentable {
		SCRUB, BRAMBLE, SAPLING, WEEDS, ROOTS, DEBRIS, REBAR, SPALL, SLAB, BROKEN_PANE, PENNANT,
		CASE, REFUSE, CART, CHAIR_DOWN, BEDROLL, POSTER, SIGN, FENCE, LAMP, MAST, WIRE, CABLE, CABLE_END;

		@Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
	}

	public static final EnumProperty<Kind> KIND=EnumProperty.create("kind",Kind.class);
	private static final EnumProperty<Direction> FACING=BlockStateProperties.HORIZONTAL_FACING;
	private static final VoxelShape SILL=box(0,0,0,16,6,16), SOFFIT=box(0,10,0,16,16,16);
	private static final VoxelShape LOW=box(1,0,1,15,5,15);
	private static final VoxelShape BUSH=box(1,0,1,15,14,15);
	private static final VoxelShape STEM=box(5,0,5,11,16,11);
	private static final VoxelShape NS=box(0,0,6,16,16,10), EW=box(6,0,0,10,16,16);
	private static final VoxelShape CART_NS=box(3,0,0,13,14,16), CART_EW=box(0,0,3,16,14,13);

	RuinDetailBlock(Properties properties) {
		super(properties.noOcclusion().noLootTable().pushReaction(PushReaction.POPPED).strength(.35f));
	}

	public static BlockState detail(Kind kind,Direction facing) {
		return ModBlocks.RUIN_DETAIL.defaultBlockState().setValue(KIND,kind).setValue(FACING,facing);
	}

	@Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
		b.add(KIND,FACING);
	}

	// Roadside vegetation, rubble and props share a block id. A copied plank
	// base also makes footstep mods treat every variant as wooden flooring.
	@Override protected Optional<ResourceKey<BlockSoundSet>> getSounds(BlockState state) {
		return Optional.of(switch (state.getValue(KIND)) {
			case SCRUB, BRAMBLE, SAPLING, WEEDS, ROOTS -> BlockSoundSets.GRASS;
			case DEBRIS, REBAR, SPALL, SLAB -> BlockSoundSets.STONE;
			case BROKEN_PANE -> BlockSoundSets.GLASS;
			case FENCE, CART, SIGN, LAMP, WIRE, CABLE, CABLE_END -> BlockSoundSets.METAL;
			case PENNANT, REFUSE, BEDROLL, POSTER -> BlockSoundSets.WOOL;
			case CASE, CHAIR_DOWN, MAST -> BlockSoundSets.WOOD;
		});
	}

	@Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
		boolean ns=state.getValue(FACING).getAxis()==Direction.Axis.Z;
		return switch (state.getValue(KIND)) {
			case REBAR -> SILL;
			case SLAB -> SOFFIT;
			case SPALL -> Shapes.block();
			case FENCE, BROKEN_PANE -> ns ? NS : EW;
			case CART -> ns ? CART_NS : CART_EW;
			case MAST, SIGN, SAPLING -> STEM;
			case WEEDS, SCRUB, BRAMBLE, REFUSE, CHAIR_DOWN -> BUSH;
			case POSTER, PENNANT, WIRE, CABLE, CABLE_END -> Shapes.empty();
			default -> LOW;
		};
	}

	@Override protected VoxelShape getCollisionShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
		return switch (state.getValue(KIND)) {
			case FENCE, CART, MAST, REBAR, SLAB, SPALL -> getShape(state,level,pos,context);
			case BROKEN_PANE -> context instanceof net.minecraft.world.phys.shapes.EntityCollisionContext entity
					&& entity.getEntity() instanceof com.ballistic.gun.Grenade
					? PaneFracture.remnant(pos,DamagedPane.axis(state)).shape() : Shapes.empty();
			default -> Shapes.empty();
		};
	}
}
