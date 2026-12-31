package com.ballistic.client.render;

import com.ballistic.Ballistic;
import com.ballistic.DamagedPane;
import com.ballistic.UtilityLineBlock;
import com.ballistic.world.MeadowField;
import com.ballistic.world.Reclamation;
import com.ballistic.ModBlocks;
import com.ballistic.RuinDetailBlock;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadAtlas;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.RandomSupport;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Predicate;

/** Static detail baked into Highlands chunk meshes. No extra collision, ticks or save data. */
final class RuinsModel extends WrapperBlockStateModel {
	private enum Surface { WALL, GLASS, PAVING, SIDEWALK, GRAVEL, CRACK, ROAD, DETAIL, LINE, TURF, SOIL }
	private static final Identifier HIGHLANDS = Ballistic.id("highlands");
	private static final Direction[] SIDES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
	private static final Direction[] FACES = Direction.values();
	private static final ModelBaker.SharedOperationKey<Palette> PALETTE = Palette::new;
	private final Palette art;
	private final WildGrassModel.Tuft[] ground;
	private final Surface kind;

	private static final class Palette {
		final RuinMeshes meshes;
		final ConcreteSpall spall;
		final PavingJoints joints, sidewalk;
		final Map<Block, Surface> types = new IdentityHashMap<>();
		final TextureAtlasSprite asphalt, enamel;
		final TextureAtlasSprite ivy, tips, runoff, rushes, trim, glass, reflection, leaves;
		final boolean[] covered = new boolean[256];

		Palette(ModelBaker baker) {
			meshes = new RuinMeshes(baker);
			spall = new ConcreteSpall(baker);
			sidewalk = new PavingJoints(baker.materials().get(
					new Material(Ballistic.id("block/building/sidewalk")), () -> "sidewalk").sprite());
			types.put(ModBlocks.SIDEWALK,Surface.SIDEWALK);
			joints = new PavingJoints(baker.materials().get(
					new Material(Ballistic.id("block/building/flagstone")), () -> "flagstone").sprite());
			for (var set : ModBlocks.BUILDINGS) {
				switch (set.id()) {
					case "red_bricks", "buff_bricks", "limewashed_bricks", "reclaimed_bricks", "white_stucco",
							"cinder_blocks", "board_concrete", "fair_concrete", "basalt_ashlar", "fieldstone" ->
							types.put(set.block(), Surface.WALL);
					case "flagstone" -> types.put(set.block(), Surface.PAVING);
				}
			}
			types.put(ModBlocks.RUSTED_STEEL, Surface.WALL);
			types.put(ModBlocks.OLIVE_STEEL, Surface.WALL);
			types.put(ModBlocks.DUSTY_GLASS, Surface.GLASS);
			types.put(ModBlocks.DAMAGED_PANE, Surface.GLASS);
			types.put(ModBlocks.MEADOW_GRASS, Surface.TURF);
			types.put(ModBlocks.DRY_GRASS, Surface.TURF);
			types.put(net.minecraft.world.level.block.Blocks.GRASS_BLOCK, Surface.SOIL);
			types.put(ModBlocks.SOIL, Surface.SOIL);
			types.put(ModBlocks.MOSSY_SOIL, Surface.SOIL);
			types.put(ModBlocks.FOREST_FLOOR, Surface.SOIL);
			types.put(ModBlocks.WET_MUD, Surface.SOIL);
			types.put(ModBlocks.RIVER_GRAVEL, Surface.GRAVEL);
			types.put(ModBlocks.CRACKED_ASPHALT, Surface.CRACK);
			types.put(ModBlocks.ASPHALT, Surface.ROAD);
			types.put(ModBlocks.MANHOLE, Surface.ROAD);
			types.put(ModBlocks.ROAD_PAINT, Surface.ROAD);
			types.put(ModBlocks.STRIPE_X, Surface.ROAD);
			types.put(ModBlocks.STRIPE_Z, Surface.ROAD);
			asphalt=baker.materials().get(new Material(Ballistic.id("block/asphalt")),()->"asphalt").sprite();
			enamel=baker.materials().get(new Material(Ballistic.id("block/road_enamel")),()->"road_enamel").sprite();
			types.put(ModBlocks.RUIN_DETAIL, Surface.DETAIL);
			types.put(ModBlocks.UTILITY_LINE, Surface.LINE);
			ivy = sprite(baker,"ivy");
			tips = sprite(baker,"tips");
			runoff = sprite(baker,"runoff");
			rushes = sprite(baker,"rushes");
			trim = sprite(baker,"trim");
			glass = sprite(baker,"glass");
			reflection=baker.materials().get(new Material(Ballistic.id("block/furniture/linen")),()->"linen").sprite();
			leaves=baker.materials().get(new Material(Ballistic.id("block/oak_leaves_branches")),()->"leaves").sprite();
			// Empty atlas cells need no geometry. Recompute once per resource reload.
			var sheet = ivy.contents();
			for (int y=0; y<sheet.height(); y++) for (int x=0; x<sheet.width(); x++) {
				int cell = (y*16/sheet.height())*16 + x*16/sheet.width();
				if (!covered[cell] && !sheet.isTransparent(0,x,y)) covered[cell] = true;
			}
		}

		private static TextureAtlasSprite sprite(ModelBaker baker, String name) {
			return baker.materials().get(new Material(Ballistic.id("block/ruins/"+name)), () -> name).sprite();
		}
	}

	static BlockStateModel wrap(BlockStateModel base, ModelBaker baker, Block block) {
		var art = baker.compute(PALETTE);
		var kind = art.types.get(block);
		// Keep shared bakes independent. Nested cache writes can fail during parallel reloads.
		return kind == null ? base : new RuinsModel(base,art,kind,baker.compute(WildGrassModel.SHORT));
	}

	private RuinsModel(BlockStateModel base, Palette art, Surface kind, WildGrassModel.Tuft[] ground) {
		super(base);
		this.ground = ground;
		this.art = art;
		this.kind = kind;
	}

	@Override
	public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
		return null;
	}

	@Override
	public int materialFlags() {
		return super.materialFlags() | BakedQuad.FLAG_TRANSLUCENT;
	}

	@Override
	public boolean hasMaterialFlag(int flag) {
		return (materialFlags() & flag) != 0;
	}

	@Override
	public int materialFlags(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
		return materialFlags();
	}

	@Override
	public boolean hasMaterialFlag(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, int flag) {
		return hasMaterialFlag(flag);
	}

	@Override
	public void emitQuads(QuadEmitter out, BlockAndTintGetter level, BlockPos pos, BlockState state,
			RandomSource random, Predicate<Direction> cullTest) {
		var world = Minecraft.getInstance().level;
		boolean highlands = world != null && world.dimension().identifier().equals(HIGHLANDS);
		if (kind==Surface.LINE) {
			int half=state.getValue(UtilityLineBlock.SHORT)?9:11;
			int center=state.getValue(UtilityLineBlock.POSITION)-half;
			boolean alongX=state.getValue(BlockStateProperties.HORIZONTAL_AXIS)==Direction.Axis.X;
			bend(out,level,pos,state,random,cullTest,alongX?Direction.EAST:Direction.SOUTH,center,half,0,.85f);
			return;
		}
		if (kind==Surface.GLASS && window(out,level,pos,state)) return;
		if (kind==Surface.DETAIL) {
			var part=state.getValue(RuinDetailBlock.KIND);
			if (part==RuinDetailBlock.Kind.CABLE || part==RuinDetailBlock.Kind.CABLE_END) {
				cable(out,level,pos,state,random,cullTest);
				return;
			}
		}
		boolean legacy=kind==Surface.DETAIL && ConcreteSpall.legacy(state);
		if (legacy || highlands && kind==Surface.WALL) {
			wall(out,level,pos,state,random,cullTest,highlands,legacy);
			return;
		}
		if (kind==Surface.ROAD && !cullTest.test(Direction.UP)) {
			// Reflect and turn the grain, never the geometry of a marking. Both
			// shoulders sample the same transform, even at negative chunk coordinates.
			int pattern=(int)RandomSupport.mixStafford13(pos.asLong());
			out.pushTransform(q -> {
				if (q.cullFace()!=Direction.UP) return true;
				var sprite=contains(art.asphalt,q.u(0),q.v(0))?art.asphalt:art.enamel;
				if (sprite==art.enamel && !contains(sprite,q.u(0),q.v(0))) return true;
				float inset=.5f/sprite.contents().width();
				for (int i=0;i<4;i++) {
					float u=q.posByIndex(i,0),v=q.posByIndex(i,2);
					if ((pattern&1)!=0) { float temp=u; u=v; v=temp; }
					if ((pattern&2)!=0) u=1-u;
					if ((pattern&4)!=0) v=1-v;
					// Vary which slice of the enamel is exposed, not just the direction of the chips.
					if (sprite==art.enamel) {
						if (u>0 && u<1) u+=((pattern>>>3&15)-7.5f)/32;
						if (v>0 && v<1) v+=((pattern>>>7&15)-7.5f)/32;
					}
					q.uv(i,sprite.getU(inset+u*(1-2*inset)),sprite.getV(inset+v*(1-2*inset)));
				}
				return true;
			});
			try {
				wrapped.emitQuads(out,level,pos,state,random,cullTest);
			} finally {
				out.popTransform();
			}
		} else wrapped.emitQuads(out, level, pos, state, random, cullTest);
		if (kind==Surface.DETAIL) {
			detail(out,state,pos,level);
			if (DamagedPane.remnant(state)) {
				int axis=DamagedPane.axis(state);
				new PaneMesh(out,art.glass,art.reflection,pos,axis==0).draw(com.ballistic.PaneFracture.remnant(pos,axis));
			}
			if (DamagedPane.remnant(state) && Reclamation.wear(pos.getX(),pos.getZ())>.42f) {
				var normal=state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING);
				sprig(out,pos,normal,-.43f);
				sprig(out,pos,normal.getOpposite(),-.45f);
			}
			return;
		}
		if (!highlands || kind==Surface.GLASS) return;
		// The wet film belongs to the road even when a prop occupies the cell above.
		int corners=paved(kind)?15:wetCorners(level,pos);
		if (corners!=0) puddle(out,pos,corners);
		if (kind!=Surface.SOIL && !cullTest.test(Direction.UP)) groundCover(out,level,pos);
	}

	// In RuinedTown the cable ends face outwards. The middle three cells
	// share a low point, so either orientation meets at exactly the same
	// height and we only need the two-block neighbourhood of the chunk mesh.
	private static int spanOffset(BlockAndTintGetter level, BlockPos pos, BlockState state, Direction along) {
		var end=state.setValue(RuinDetailBlock.KIND,RuinDetailBlock.Kind.CABLE_END);
		if (state==end) return 4;
		if (level.getBlockState(pos.relative(along))==end) return 3;
		if (level.getBlockState(pos.relative(along,2))==end) return 2;
		return 1;
	}

	private void cable(QuadEmitter out, BlockAndTintGetter level, BlockPos pos, BlockState state,
			RandomSource random, Predicate<Direction> cullTest) {
		Direction along=state.getValue(BlockStateProperties.HORIZONTAL_FACING).getClockWise();
		int offset=spanOffset(level,pos,state,along);
		bend(out,level,pos,state,random,cullTest,along,offset,5,1.5f,.29f);
	}

	private void bend(QuadEmitter out,BlockAndTintGetter level,BlockPos pos,BlockState state,
			RandomSource random,Predicate<Direction> cullTest,Direction along,int offset,int half,float flat,float sag) {
		// Rise smoothly from the central section to the insulator, including
		// the last half-block inside each pole. Adjacent edges sample the same t.
		out.pushTransform(q -> {
			for (int i=0;i<4;i++) {
				float x=q.posByIndex(i,0), y=q.posByIndex(i,1), z=q.posByIndex(i,2);
				float d=offset+(x-.5f)*along.getStepX()+(z-.5f)*along.getStepZ();
				float t=Math.max(0,Math.abs(d)-flat)/(half-flat);
				q.pos(i,x,y-sag*(1-t*t),z);
			}
			return true;
		});
		try {
			wrapped.emitQuads(out,level,pos,state,random,cullTest);
		} finally {
			out.popTransform();
		}
	}

	private void wall(QuadEmitter out,BlockAndTintGetter level,BlockPos pos,BlockState state,RandomSource random,
			Predicate<Direction> cullTest,boolean highlands,boolean legacy) {
		int replaced=0;
		if (highlands) for (Direction side:SIDES) {
			if (cullTest.test(side)) continue;
			var at=pos.relative(side);
			var adj=level.getBlockState(at);
			if (!adj.isAir() && !adj.is(ModBlocks.WILD_GRASS) && !adj.is(ModBlocks.TALL_WILD_GRASS)
					&& !ModBlocks.PLANTS.containsKey(adj.getBlock())) continue;
			if (art.spall.emit(out,level,pos,state,side)) replaced|=1<<side.ordinal();
			if (level.getBrightness(LightLayer.SKY,at)>=10) facade(out,level,pos,side);
		}
		if (legacy) {
			for (Direction face:FACES)
				if ((replaced & 1<<face.ordinal())==0 && !cullTest.test(face))
					art.spall.intact(out,pos,face);
			return;
		}
		// Filter both the original skin and its material-blend strips, which would
		// otherwise bridge the recessed area. Ivy remains in front of the cavity.
		int mask=replaced;
		if (mask!=0) out.pushTransform(q -> (mask & 1<<q.lightFace().ordinal())==0);
		try {
			wrapped.emitQuads(out,level,pos,state,random,cullTest);
		} finally {
			if (mask!=0) out.popTransform();
		}
	}

	private void detail(QuadEmitter out,BlockState state,BlockPos pos,BlockAndTintGetter level) {
		art.meshes.emit(out,state,pos,level);
		var plant=state.getValue(RuinDetailBlock.KIND);
		boolean weeds=plant==RuinDetailBlock.Kind.WEEDS;
		if (weeds || plant==RuinDetailBlock.Kind.BRAMBLE || plant==RuinDetailBlock.Kind.SCRUB || plant==RuinDetailBlock.Kind.SAPLING) {
			int tint=WildGrassModel.groundTint(level,pos);
			MeadowField.scatter(pos.getX(),pos.getZ(),1,1,(x,z,id)->{
				if (weeds || (id & 1)==0)
					WildGrassModel.emitRoot(out,ground,pos,x,z,id,tint,0,weeds?.64f:.45f,0);
			});
		}
	}

	private void groundCover(QuadEmitter out, BlockAndTintGetter level, BlockPos pos) {
		BlockPos above = pos.above();
		if (!level.getBlockState(above).isAir()) return;
		int sky = level.getBrightness(LightLayer.SKY, above);
		if (sky < 12) return;

		// These blades belong to the opaque ground mesh. Flat lighting would
		// otherwise sample inside the soil, even with an upward shade direction.
		int light = LightCoordsUtil.pack(level.getBrightness(LightLayer.BLOCK, above), sky);
		out.pushTransform(quad -> {
			quad.lightmap(light, light, light, light).ambientOcclusion(TriState.FALSE)
					.shadeDirectionOverride(Direction.UP);
			return true;
		});
		try {
			if (kind == Surface.TURF) {
				int tint = WildGrassModel.groundTint(level,above);
				MeadowField.scatter(pos.getX(),pos.getZ(),1,1,(x,z,id) ->
						WildGrassModel.emitRoot(out,ground,pos,x,z,id,tint,0,.32f,1));
			} else {
				if (kind!=Surface.ROAD) verge(out,pos);
			}
		} finally {
			out.popTransform();
		}
	}

	// Blend shallow water into the road with shared world-space corner samples.
	// Keep the original collision and drainage. Nothing flows into adjacent cells.
	private static final ThreadLocal<int[]> WATER_COLORS=ThreadLocal.withInitial(()->new int[25]);

	private static boolean contains(TextureAtlasSprite sprite,float u,float v) {
		return u>=sprite.getU0() && u<=sprite.getU1() && v>=sprite.getV0() && v<=sprite.getV1();
	}

	private static boolean paved(Surface s) {
		return s==Surface.PAVING || s==Surface.SIDEWALK || s==Surface.CRACK || s==Surface.ROAD || s==Surface.GRAVEL;
	}

	// Each corner belongs to all four cells touching it. Include diagonals so a
	// pool wrapping a pavement corner has identical edges on both soil tiles.
	private int wetCorners(BlockAndTintGetter level,BlockPos pos) {
		int mask=0;
		var at=pos.mutable();
		for (int dz=-1;dz<=1;dz++) for (int dx=-1;dx<=1;dx++) {
			if (dx==0 && dz==0) continue;
			at.set(pos.getX()+dx,pos.getY(),pos.getZ()+dz);
			if (paved(art.types.get(level.getBlockState(at).getBlock())))
				mask|=(dx<0?5:dx>0?10:15)&(dz<0?3:dz>0?12:15);
		}
		return mask;
	}

	private void puddle(QuadEmitter out,BlockPos pos,int corners) {
		int x=pos.getX(), z=pos.getZ();
		int[] colors=WATER_COLORS.get();
		// Neighboring blocks sample exactly the same edge, including across chunk borders.
		for (int i=0;i<25;i++) {
			double u=(i%5)*.25,v=(i/5)*.25;
			double a=x+u,b=z+v;
			double north=(corners&1)*(1-u)+((corners>>1)&1)*u;
			double south=((corners>>2)&1)*(1-u)+((corners>>3)&1)*u;
			double wet=north*(1-v)+south*v;
			wet=wet*wet*(3-2*wet);
			double ripples=Reclamation.ripple(a,b);
			double h=Reclamation.pool(a,b)+.6*Reclamation.damp(a,b)+ripples-.86;
			h-=.32*(1-wet);
			int alpha=(int)(wet*Math.clamp(h*1230,0,195));
			int shimmer=(int)(Math.max(0,1-Math.abs(h-.12)*21)*44+16+130*ripples);
			int color=h<.08?0x18232b:0x425b6a+0x010101*shimmer;
			colors[i]=alpha<<24|color;
		}
		int tag=PuddleMaterials.tag();
		for (int i=0;i<19;i++) {
			if (i%5==4 || ((colors[i]|colors[i+1]|colors[i+5]|colors[i+6])>>>24)==0) continue;
			if (tag!=0) {
				waterCell(out,colors,i,tag);
				continue;
			}
			out.atlas(QuadAtlas.BLOCK).chunkLayer(ChunkSectionLayer.TRANSLUCENT)
					.ambientOcclusion(TriState.FALSE).shadeDirectionOverride(Direction.UP);
			for (int j=0;j<4;j++) {
				int n=i+(j>=2?1:0)+(j==1 || j==2?5:0);
				float u=n%5*.25f,v=n/5*.25f;
				out.pos(j,u,1.009f,v).uv(j,art.reflection.getU(u),art.reflection.getV(v)).color(j,colors[n]);
			}
			out.emit();
		}
	}

	// Packs can discard vertex alpha for water. Clip the shoreline in geometry
	// using the same wetness samples on both sides of every block boundary.
	private static final int[] LOOP = {0,5,6,1};
	// A clipped cell has at most six vertices. Keep the road tint and opacity even
	// when a pack uses the material ID for reflections but samples the base texture.
	private static final class Shore {
		final float[] points = new float[12];
		final int[] colors = new int[6];
	}
	private static final ThreadLocal<Shore> SHORE = ThreadLocal.withInitial(Shore::new);

	private void waterCell(QuadEmitter out,int[] colors,int cell,int tag) {
		var shore=SHORE.get();
		float[] points=shore.points;
		int count=0;
		int prev=cell+1;
		for (int offset: LOOP) {
			int next=cell+offset;
			int a=colors[prev]>>>24, b=colors[next]>>>24;
			if ((a>=45)!=(b>=45)) {
				// Interpolate from the drier end for identical coordinates in reverse order.
				int low=a<b?prev:next, high=a<b?next:prev;
				float t=(44.5f-Math.min(a,b))/Math.abs(a-b);
				shore.colors[count]=ARGB.srgbLerp(t,colors[low],colors[high]);
				points[count*2]=(low%5+(high%5-low%5)*t)*.25f;
				points[count*2+1]=(low/5+(high/5-low/5)*t)*.25f;
				count++;
			}
			if (b>=45) {
				shore.colors[count]=colors[next];
				points[count*2]=next%5*.25f;
				points[count*2+1]=next/5*.25f;
				count++;
			}
			prev=next;
		}
		for (int i=1;i+1<count;i+=2) {
			out.atlas(QuadAtlas.BLOCK).chunkLayer(ChunkSectionLayer.TRANSLUCENT)
					.ambientOcclusion(TriState.FALSE).shadeDirectionOverride(Direction.UP).tag(tag);
			for (int j=0;j<4;j++) {
				int n=j==0?0:Math.min(i+j-1,count-1);
				float u=points[2*n],v=points[2*n+1];
				out.pos(j,u,1.009f,v).uv(j,art.reflection.getU(u),art.reflection.getV(v)).color(j,shore.colors[n]);
			}
			out.emit();
		}
	}

	private void facade(QuadEmitter out, BlockAndTintGetter level, BlockPos pos, Direction side) {
		int nx = side.getStepX(), nz = side.getStepZ();
		int plane = pos.getX()*nx + pos.getZ()*nz;
		int offset = (int)RandomSupport.mixStafford13(plane*31L + side.ordinal());
		int u = (pos.getX()*nz - pos.getZ()*nx + offset) & 15;
		int v = (-pos.getY() + (offset >>> 8)) & 15;
		float wet=Reclamation.damp(pos.getX(),pos.getZ());
		if (level.getBlockState(pos.above()).is(ModBlocks.DUSTY_GLASS) || wet>.74 && (u&3)==1) {
			panel(out, side, art.runoff, u&3, v&3, 4, .006f, .006f, ChunkSectionLayer.TRANSLUCENT);
		}
		if (!art.covered[16*v+u] || wet<.2f) return;
		if (wet>.52f && ((u+3*v)&3)!=0) sprig(out,pos,side,0);
		panel(out, side, art.ivy, u,v,16, .025f,.025f, ChunkSectionLayer.CUTOUT);
		panel(out, side, art.tips, u,v,16, (v&1)==0?.13f:.055f, (v&1)==0?.055f:.13f, ChunkSectionLayer.CUTOUT);
	}

	// A bent, two-sided leaf spray projects off the wall or through the frame.
	private void sprig(QuadEmitter out,BlockPos pos,Direction side,float inset) {
		int bits=(int)RandomSupport.mixStafford13(pos.asLong()+side.ordinal());
		int nx=side.getStepX(), nz=side.getStepZ();
		float center=((bits>>5&15)-7)*.041f;
		float drop=.48f+(bits>>9&15)*.038f;
		for (int sign=-1;sign<=1;sign+=2) for (int face=0;face<2;face++) {
			out.atlas(QuadAtlas.BLOCK).chunkLayer(ChunkSectionLayer.CUTOUT);
			for (int i=0;i<4;i++) {
				int j=face==0?i:3-i;
				float w=j>=2?sign:0, v=j==1 || j==2?1:0;
				float across=center+.38f*w+.09f*v;
				float depth=.56f+inset+v*(.38f-.23f*Math.abs(w));
				out.pos(i,.5f+nx*depth+nz*across,.93f-drop*v,.5f+nz*depth-nx*across)
						.uv(i,art.leaves.getU(((bits&3)+.5f+w*.49f)/4),
								art.leaves.getV(((bits>>2&3)+.01f+v*.98f)/4)).color(i,0xff98aa76);
			}
			out.emit();
		}
	}

	private static void panel(QuadEmitter out, Direction side, TextureAtlasSprite sprite, int u, int v,
			int tiles, float bottom, float top, ChunkSectionLayer layer) {
		int nx = side.getStepX(), nz = side.getStepZ();
		out.atlas(QuadAtlas.BLOCK).chunkLayer(layer);
		for (int i=0; i<4; i++) {
			float x = i==1 || i==2 ? 1 : 0, y = i>=2 ? 1 : 0;
			float depth = .5f + (i>=2 ? top : bottom);
			out.pos(i, .5f+nx*depth+nz*(x-.5f), y, .5f+nz*depth-nx*(x-.5f))
					.uv(i,sprite.getU((u+x)/tiles),sprite.getV((v+1-y)/tiles)).color(i,0xffffffff);
		}
		out.emit();
	}

	private void verge(QuadEmitter out, BlockPos pos) {
		var field = MeadowField.at(pos.getX(),pos.getZ());
		float green = Math.clamp(Reclamation.wear(pos.getX(),pos.getZ()) + (field.height()-.945f)*5,0,1);
		// Expected tufts per square metre before local clustering.
		float density = switch (kind) {
			case GRAVEL -> .28f+.52f*green;
			case PAVING, SIDEWALK -> .10f+.66f*green;
			default -> .03f+.36f*green;
		};
		MeadowField.scatter(pos.getX(),pos.getZ(),1,1,(px,pz,id) -> {
			double roll=(id&65535)*0x1p-16*MeadowField.ROOTS_PER_BLOCK;
			if (roll>=density*Reclamation.verge(px,pz)) return;
			float x=(float)(px-pos.getX()), z=(float)(pz-pos.getZ());
			if (kind==Surface.PAVING || kind==Surface.SIDEWALK) {
				int joint=(kind==Surface.SIDEWALK?art.sidewalk:art.joints).nearest(pos,x,z);
				x=(joint%PavingJoints.TILE+.5f)/PavingJoints.TILE;
				z=(joint/PavingJoints.TILE+.5f)/PavingJoints.TILE;
			}
			long seed=RandomSupport.mixStafford13(id ^ ((long)pos.getY()<<32));
			float size=.36f+.60f*(seed&255)/255f;
			float height=size*(kind==Surface.CRACK ? .13f+.39f*green : .28f+.60f*green);
			if (kind==Surface.SIDEWALK) height*=.75f;
			double phase=Math.TAU*((seed>>>8)&255)/256;
			int fans=height>.47f ? 3 : 2;
			for (int j=0;j<fans;j++) {
				int bits=(int)(seed >>> (16+16*j));
				double angle=phase+j*2.10+((bits>>>12)&15)*.043;
				float h=height*(j==0 ? 1 : .56f+((bits>>>4)&15)*.026f);
				float reach=h*(.33f+((bits>>>8)&15)*.023f);
				rush(out,field,x,z,h,reach,angle,bits&15);
			}
		});
	}

	private void rush(QuadEmitter out, MeadowField field, float x, float z, float height,
			float reach, double angle, int tile) {
		float dx=(float)Math.cos(angle), dz=(float)Math.sin(angle);
		float bendX=dx*reach+field.leanX()*height, bendZ=dz*reach+field.leanZ()*height;
		float radius=Math.min(.50f,height*.82f);
		int tint=field.tint(0xffffffff);
		for (int side=0;side<2;side++) {
			out.atlas(QuadAtlas.BLOCK).chunkLayer(ChunkSectionLayer.CUTOUT);
			for (int i=0;i<4;i++) {
				boolean right=(i==1 || i==2)==(side==0), tip=i>=2;
				float d=right ? radius : -radius;
				float u=(tile&3)+(right ? .985f : .015f), v=(tile>>2)+(tip ? .015f : .985f);
				out.pos(i,x-dz*d+(tip?bendX:0),.99f+(tip?height:0),z+dx*d+(tip?bendZ:0))
						.uv(i,art.rushes.getU(u/4),art.rushes.getV(v/4)).color(i,tint);
			}
			out.emit();
		}
	}

	private boolean window(QuadEmitter out, BlockAndTintGetter level, BlockPos pos, BlockState state) {
		int axis=DamagedPane.axis(state);
		if (axis<0) return false;
		boolean alongX=axis==0;
		if (state.is(ModBlocks.DAMAGED_PANE) && level.getBlockEntityRenderData(pos) instanceof com.ballistic.PaneFracture pane) {
			new PaneMesh(out,art.glass,art.reflection,pos,alongX).draw(pane);
		} else {
			Direction normal = alongX ? Direction.SOUTH : Direction.EAST;
			int u = (alongX ? pos.getX() : -pos.getZ()) & 3, v = -pos.getY() & 3;
			panel(out,normal,art.glass,u,v,4,-.455f,-.455f,ChunkSectionLayer.TRANSLUCENT);
			panel(out,normal.getOpposite(),art.glass,3-u,v,4,-.455f,-.455f,ChunkSectionLayer.TRANSLUCENT);
		}
		if (DamagedPane.remnant(state)) {
			trim(out,alongX,0,0,.40625f,1,.06875f,.59375f);
			return true;
		}
		Direction across = alongX ? Direction.EAST : Direction.SOUTH;
		boolean sill = !DamagedPane.window(level.getBlockState(pos.below()));
		boolean lintel = !DamagedPane.window(level.getBlockState(pos.above()));
		float low = sill ? .085f : 0, high = lintel ? .92f : 1;
		if (!DamagedPane.window(level.getBlockState(pos.relative(across.getOpposite()))))
			trim(out,alongX,0,low,.405f,.075f,high,.595f);
		float edge = DamagedPane.window(level.getBlockState(pos.relative(across))) ? .951f : .925f;
		trim(out,alongX,edge,low,.405f,1,high,.595f);
		if (lintel) trim(out,alongX,0,high,.39f,1,1,.61f);
		if (sill) trim(out,alongX,0,0,-.04f,1,low,1.04f);
		return true;
	}

	private void trim(QuadEmitter out, boolean alongX, float a, float y, float b, float c, float top, float d) {
		float x = alongX?a:b, z = alongX?b:a, endX = alongX?c:d, endZ = alongX?d:c;
		for (Direction face : FACES) {
			out.atlas(QuadAtlas.BLOCK).chunkLayer(ChunkSectionLayer.SOLID);
			switch (face) {
				case SOUTH -> out.square(face,x,y,endX,top,1-endZ);
				case NORTH -> out.square(face,1-endX,y,1-x,top,z);
				case WEST -> out.square(face,z,y,endZ,top,x);
				case EAST -> out.square(face,1-endZ,y,1-z,top,1-endX);
				case UP -> out.square(face,x,1-endZ,endX,1-z,1-top);
				case DOWN -> out.square(face,x,z,endX,endZ,y);
			}
			out.cullFace(null);
			for (int i=0;i<4;i++) {
				float u = face.getAxis()==Direction.Axis.X ? out.z(i) : out.x(i);
				float v = face.getAxis()==Direction.Axis.Y ? out.z(i) : out.y(i);
				out.uv(i,art.trim.getU((u+.1f)*.8f),art.trim.getV((v+.1f)*.8f)).color(i,0xffffffff);
			}
			out.emit();
		}
	}
}
