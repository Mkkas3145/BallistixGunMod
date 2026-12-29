package com.ballistic.client.render;

import com.ballistic.Ballistic;
import com.ballistic.RuinDetailBlock;
import com.ballistic.RuinDetailBlock.Kind;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadAtlas;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.LightLayer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Random;

/** Prefabricated fragments. Expensive cross products and bends run once per atlas reload. */
final class RuinMeshes {
	private record Face(float[] vertices, int tint, ChunkSectionLayer layer) {}
	private final EnumMap<Kind,Face[][]> library=new EnumMap<>(Kind.class);
	private final ArrayList<Face> faces=new ArrayList<>();
	private final TextureAtlasSprite cast, core, aggregate, rust, wood, foliage, sprays, rush;
	private final Random rng = new Random(62541);
	private Kind kind;

	RuinMeshes(ModelBaker baker) {
		cast=tile(baker,"building_icon/fair_concrete");
		// The terrain texture is a 9 x 9 atlas. Its standalone tile has the same
		// 32 texels/metre as the street and concrete, including on tiny fragments.
		core=tile(baker,"building_icon/pebble_wash");
		aggregate=tile(baker,"river_gravel_particle");
		rust=tile(baker,"rusted_steel");
		wood=tile(baker,"pine_bark");
		foliage=tile(baker,"oak_leaves_branches");
		sprays=tile(baker,"oak_leaves_sprays");
		rush=tile(baker,"ruins/rushes");
		for (Kind k:Kind.values()) {
			kind=k;
			Face[][] variants=new Face[16][];
			for (int i=0;i<variants.length;i++) {
				switch (kind) {
					case REBAR, SLAB -> fracture();
					case SAPLING -> sapling();
					case SCRUB, BRAMBLE, WEEDS, ROOTS -> thicket();

					case DEBRIS -> rubble();
					default -> {}
				}
				variants[i]=faces.toArray(Face[]::new);
				faces.clear();
			}
			if (variants[0].length>0) library.put(k,variants);
		}
	}

	private static TextureAtlasSprite tile(ModelBaker baker,String name) {
		return baker.materials().get(new Material(Ballistic.id("block/"+name)),()->name).sprite();
	}

	void emit(QuadEmitter out,BlockState state,BlockPos pos,BlockAndTintGetter level) {
		var detail=state.getValue(RuinDetailBlock.KIND);
		var variants=library.get(detail);
		if (variants==null) return;
		Direction facing=state.getValue(BlockStateProperties.HORIZONTAL_FACING);
		int nx=facing.getStepX(),nz=facing.getStepZ();
		int index=(int)RandomSupport.mixStafford13(pos.asLong())&(variants.length-1);
		// Keep one root in the save. Sample the three vertical cells separately,
		// and fit the whole crown under a low ceiling instead of cutting the tips off.
		boolean tall=detail==Kind.SAPLING || detail==Kind.BRAMBLE;
		float scale=1;
		int low=0,mid=0,high=0;
		if (tall) {
			var above=pos.above();
			var top=above.above();
			if (level.getBlockState(above).canOcclude()) scale=.33f;
			else if (level.getBlockState(top).canOcclude()) scale=.66f;
			low=light(level,pos);
			mid=light(level,above);
			high=light(level,top);
		}
		for (var face:variants[index]) {
			out.atlas(QuadAtlas.BLOCK).chunkLayer(face.layer);
			boolean leaves=face.layer==ChunkSectionLayer.CUTOUT;
			if (leaves) out.ambientOcclusion(TriState.FALSE).shadeDirectionOverride(Direction.UP);
			var v=face.vertices;
			for (int i=0;i<4;i++) {
				int j=i*5;
				float x=v[j]-.5f,z=v[j+2]-.5f;
				float height=v[j+1]*scale;
				if (tall) out.lightmap(i,height>=2?high:height>=1?mid:low);
				out.pos(i,.5f-nz*x-nx*z,height,.5f+nx*x-nz*z)
						.uv(i,v[j+3],v[j+4]).color(i,leaves && (i==0 || i==3)?rootTint(face.tint):face.tint);
			}
			out.emit();
		}
	}

	private static int light(BlockAndTintGetter level,BlockPos pos) {
		return LightCoordsUtil.pack(level.getBrightness(LightLayer.BLOCK,pos),level.getBrightness(LightLayer.SKY,pos));
	}

	private void quad(TextureAtlasSprite sprite,int color,Vec3 a,Vec3 b,Vec3 c,Vec3 d) {
		// Tile continuous UVs across the fragments of the intact outer skin.
		boolean wall=sprite==cast || sprite==core || sprite==aggregate;
		var n=b.subtract(a).cross(c.subtract(a));
		double x=Math.abs(n.x),y=Math.abs(n.y),z=Math.abs(n.z);
		float[] v=new float[20];
		int j=0;
		for (var p:new Vec3[]{a,b,c,d}) {
			v[j++]=(float)p.x;
			v[j++]=(float)(kind==Kind.SLAB?1-p.y:p.y);
			v[j++]=(float)(kind==Kind.SLAB?1-p.z:p.z);
			boolean top=y>Math.max(x,z);
			double u=!top && x>z?p.z:p.x, t=top?p.z:p.y;
			if (sprite==wood && !top) t=(t-a.y)*.72+.18;
			v[j++]=sprite.getU(wall?(float)Math.clamp(u,.001,.999):(float)(.08+.84*Math.clamp(u,0,1)));
			v[j++]=sprite.getV(wall?(float)Math.clamp(1-t,.001,.999):(float)(.92-.84*Math.clamp(t,0,1)));
		}
		faces.add(new Face(v,color,ChunkSectionLayer.SOLID));
	}

	private void rubble() {
		// Break the box silhouette. Each chip has its own chamfered shoulder and
		// rough cut, with UVs projected at street scale, not stretched to fit.
		double phase=rng.nextDouble(Math.PI);
		for (int k=0;k<7;k++) {
			double angle=phase+k*Math.PI/3, reach=k==0?0:rng.nextDouble(.315,.367);
			double x=.5+reach*Math.cos(angle), z=.5+reach*Math.sin(angle);
			double r=k==0?.232:rng.nextDouble(.046,.123), h=r*rng.nextDouble(.69,1.13);
			var apex=new Vec3(x,h,z);
			Vec3 last=null;
			for (int i=0;i<=5;i++) {
				double a=angle+i*2*Math.PI/5;
				var edge=new Vec3(x+r*Math.cos(a),h*(.47+.24*Math.sin(a*3)),z+.84*r*Math.sin(a));
				if (last!=null) {
					quad(k%3==0?aggregate:cast,0xffada99e,last,edge,edge.multiply(1,0,1),last.multiply(1,0,1));
					quad(cast,k%2==0?0xffb9b7ad:0xff9f9889,apex,edge,last,apex);
				}
				last=edge;
			}
		}
		tube(new Vec3(.47,.06,.5),new Vec3(.81,.24,.39),.017,rust,0xffbf8151);
		tube(new Vec3(.81,.24,.39),new Vec3(.96,.22,.45),.016,rust,0xffb27853);
	}

	private void fracture() {
		double slope=rng.nextDouble(-.32,.32);
		Vec3[] last=null;
		for (int i=0;i<=7;i++) {
			double x=i==0 || i==7 ? i/7.0 : (i+rng.nextDouble(-.31,.31))/7;
			double h=.33+slope*(x-.5);
			h=Math.clamp(h+rng.nextDouble(-.105,.105),.12,.88);
			Vec3[] ring={new Vec3(x,0,0),new Vec3(x,0,1),
					new Vec3(x,h-.06,1),new Vec3(x,h+.04,.85),
					new Vec3(x,h+rng.nextDouble(-.08,.1),rng.nextDouble(.39,.67)),
					new Vec3(x,h+rng.nextDouble(-.065,.095),.14),new Vec3(x,h-.07,0)};
			if (last!=null) for (int j=0;j<ring.length;j++) {
				int k=(j+1)%ring.length;
				boolean skin=j<2 || j==6;
				int shade=rng.nextInt(148,228);
				quad(skin?cast:core,skin?0xffcac6b9:0xff000000|shade*0x010101,
						last[j],ring[j],ring[k],last[k]);
			}
			if (i==0 || i==7) for (int j=1;j<ring.length;j++) {
				Vec3 center=new Vec3(x,0,.5);
				if (i==0) quad(cast,0xffbdb9aa,center,ring[j],ring[(j+1)%ring.length],center);
				else quad(cast,0xffbdb9aa,center,ring[(j+1)%ring.length],ring[j],center);
			}
			last=ring;
		}
		for (int i=0;i<3;i++) {
			double x=.18+.32*i, y=.56+slope*(x-.5), z=.20+rng.nextDouble(-.03,.03);
			Vec3 start=new Vec3(x,.08,z);
			Vec3 elbow=new Vec3(x,y,z);
			Vec3 tip=elbow.add(rng.nextDouble(-.14,.14),rng.nextDouble(.10,.28),rng.nextDouble(-.18,.18));
			tube(start,elbow,.023,rust,0xffa96e4c);
			tube(elbow,tip,.021,rust,0xffc68557);
			for (int j=0;j<3;j++) {
				Vec3 p=elbow.lerp(tip,.17+j*.28);
				tube(p,p.add(tip.subtract(elbow).normalize().scale(.012)),.026,rust,0xff7f513a);
			}
		}
		double y=.495;
		tube(new Vec3(.055,y-.45*slope,.166),new Vec3(.94,y+.45*slope,.166),.014,rust,0xffcf9366);
		// A second torn reinforcement mat is visible from inside the breach.
		tube(new Vec3(.27,.08,.81),new Vec3(.34,.64,.77),.02,rust,0xffab7850);
		tube(new Vec3(.73,.09,.83),new Vec3(.66,.55,.89),.019,rust,0xffac6c49);
	}

	private void tube(Vec3 a,Vec3 b,double radius,TextureAtlasSprite material,int color) {
		Vec3 axis=b.subtract(a).normalize();
		Vec3 x=axis.cross(Math.abs(axis.y)>.9?new Vec3(1,0,0):new Vec3(0,1,0)).normalize().scale(radius);
		Vec3 y=axis.cross(x);
		Vec3 prev=x;
		for (int i=1;i<=5;i++) {
			double angle=i*Math.PI*.4;
			Vec3 next=x.scale(Math.cos(angle)).add(y.scale(Math.sin(angle)));
			quad(material,color,a.add(prev),a.add(next),b.add(next),b.add(prev));
			if (i>=2 && i<5) quad(material,0xff8c7766,b.add(x),b.add(prev),b.add(next),b.add(x));
			prev=next;
		}
	}

	private static int rootTint(int rgb) {
		return 0xff000000|((rgb>>16&255)*68/100<<16)|((rgb>>8&255)*76/100<<8)|(rgb&255)*72/100;
	}

	private static final int[] TIPS={0xffe7ecbb,0xfffff4b8,0xffcfeacd,0xffe1f6cc,0xfff5f4d9};

	// Shared horizontal rings join the trunk segments without a flat cap at every fork.
	private void stem(Vec3 base,Vec3 tip,double radius,double endRadius) {
		Vec3 prev=new Vec3(1,0,0);
		for (int i=1;i<=5;i++) {
			double a=-i*Math.PI*.4;
			Vec3 next=new Vec3(Math.cos(a),0,Math.sin(a));
			quad(wood,0xffbcb698,base.add(prev.scale(radius)),base.add(next.scale(radius)),
					tip.add(next.scale(endRadius)),tip.add(prev.scale(endRadius)));
			prev=next;
		}
	}

	private void sapling() {
		double height=rng.nextDouble(2.24,2.89);
		double phase=rng.nextDouble(2*Math.PI);
		Vec3 base=new Vec3(.5,-.035,.5);
		Vec3 heel=base.add(.027,.20,.018);
		Vec3 elbow=new Vec3(.5+rng.nextDouble(-.12,.12),height*.39,.48);
		Vec3 leader=elbow.add(rng.nextDouble(-.14,.17),height*.42,rng.nextDouble(-.14,.14));
		stem(base,heel,.082,.054);
		stem(heel,elbow,.054,.036);
		stem(elbow,leader,.036,.008);
		for (int i=0;i<10;i++) {
			double t=i/9.0;
			double a=phase+i*2.40+rng.nextDouble(-.26,.26), x=Math.cos(a), z=Math.sin(a);
			Vec3 joint=t<.3?heel.lerp(elbow,.57+t*1.4):elbow.lerp(leader,(t-.3)*1.28);
			double reach=(.72-.39*t)*rng.nextDouble(.82,1.10);
			Vec3 end=joint.add(x*reach,height*(.19+.06*t),z*reach);
			Vec3 bend=joint.lerp(end,.56).add(0,-.06,0);
			stem(joint,bend,.022-.009*t,.007);
			spray(i%4==0?foliage:sprays,joint.lerp(bend,.48).add(0,-.09,0),end,x,z,.38-.12*t);
			spray(sprays,bend.add(-.1*x,-.12,-.1*z),end.add(z*.18,-.085,-x*.18),z,-x,.29);
			if (i%3==0) spray(sprays,joint.add(0,-.06,0),bend.add(-z*.17,.26,x*.17),-z,x,.25);
		}
		spray(foliage,leader.add(0,-.24,0),new Vec3(leader.x+.07,height,leader.z-.06),1,0,.24);
	}

	private void thicket() {
		boolean tall=kind==Kind.BRAMBLE, roots=kind==Kind.ROOTS, grass=kind==Kind.WEEDS;
		int amount=tall?9:roots?4:grass?2:5;
		double phase=rng.nextDouble(Math.PI*2);
		double height=tall?rng.nextDouble(1.24,2.53):rng.nextDouble(.58,.94);
		Vec3 base=new Vec3(.5,0,.5);
		for (int j=0;j<amount;j++) {
			double angle=phase+2.4*j+rng.nextDouble(.6),x=Math.cos(angle),z=Math.sin(angle);
			if (roots) {
				Vec3 knee=base.add(x*.23,.12,z*.23);
				tube(base.add(-x*.18,-.02,-z*.18),knee,.078,wood,0xff938e79);
				tube(knee,base.add(x*.59,-.025,z*.59),.052,wood,0xffa8a189);
				continue;
			}
			double order=(j+rng.nextDouble())/amount;
			double h=height*(grass?.34+.35*order:.32+.68*order);
			double reach=grass?.46:.67-.42*order;
			Vec3 start=base.add(x*.16,0,z*.16);
			Vec3 end=base.add(x*reach+.10*h,h,z*reach-.045*h);
			if (tall && order>.37) {
				// Overlap two separate leaf clusters along each long shoot.
				Vec3 bend=start.lerp(end,.54).add(-z*.1,0,x*.1);
				stem(start,bend,.016,.005);
				spray(sprays,start,bend.add(.11*x,.16,.11*z),x,z,.31);
				if (h>1.28) {
					spray(sprays,bend.add(0,-.25,0),bend.add(-z*.38,.37,x*.38),-z,x,.34);
					Vec3 twig=bend.lerp(end,.46).add(z*.27,-.05,-x*.27);
					spray(sprays,bend.add(0,-.07,0),twig,z,-x,.28);
					start=bend.lerp(end,.24);
				} else start=bend.add(0,-.15,0);
			}
			double width=(tall?.33:grass?.25:.32)*rng.nextDouble(.73,1.13);
			spray(grass?rush:j%3==0?foliage:sprays,start,end,x,z,width);
		}
	}

	private void spray(TextureAtlasSprite sprite,Vec3 start,Vec3 end,double x,double z,double width) {
		Vec3 span=new Vec3(z*width,rng.nextDouble(-.10,.10),-x*width);
		Vec3 fold=new Vec3(x*.09,-.04,z*.09);
		int tile=rng.nextInt(16);
		int tint=sprite==rush?0xfff6f0ce:TIPS[rng.nextInt(TIPS.length)];
		for (int sign:new int[]{-1,1}) {
			var wing=span.scale(sign).add(fold);
			leaf(sprite,tile,tint,start,end,end.add(wing),start.add(wing),sign);
		}
	}

	private void leaf(TextureAtlasSprite sprite,int tile,int tint,Vec3 a,Vec3 b,Vec3 c,Vec3 d,int sign) {
		int columns=sprite==sprays?2:4;
		tile%=columns*columns;
		for (int back=0;back<2;back++) {
			float[] v=new float[20];
			int n=0;
			Vec3[] points={a,b,c,d};
			for (int i=0;i<4;i++) {
				int j=back==0?i:3-i;
				var p=points[j];
				v[n++]=(float)p.x; v[n++]=(float)p.y; v[n++]=(float)p.z;
				v[n++]=sprite.getU(((tile%columns)+.5f+(j>1?.492f*sign:0))/columns);
				v[n++]=sprite.getV(((tile/columns)+(j==1 || j==2?.008f:.992f))/columns);
			}
			faces.add(new Face(v,tint,ChunkSectionLayer.CUTOUT));
		}
	}

}
