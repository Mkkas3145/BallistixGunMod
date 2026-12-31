package com.ballistic;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

import java.awt.geom.*;
import java.util.*;

/** Cut a continuous sheet in pane coordinates. Only the Minecraft collision grid is discretized.
 * Saved contours, render spans and the outlines for the glint all describe the same boundary. */
public final class PaneFracture {
	public record Point(float x,float y) {
		public Point towards(Point b,float t) { return new Point(x+(b.x-x)*t,y+(b.y-y)*t); }
	}
	public record Edge(Point a,Point b) {
		public float x(float y) { return a.x+(b.x-a.x)*((y-a.y)/(b.y-a.y)); }
		public boolean border() {
			return (a.x==b.x && (a.x==0 || a.x==1)) || (a.y==b.y && (a.y==0 || a.y==1));
		}
	}
	public record Strip(Point a,Point b,Point c,Point d) {}
	private static final int RES=32, SCALE=16384, END=-1;
	private final boolean alongX;
	private final Area glass;
	private final int[] encoded;
	private final List<Edge> edges;
	private final List<Strip> strips;
	private final VoxelShape shape;
	private final double fraction;

	// A few shards are already standing in abandoned frames at world generation.
	private static final class Remnants {
		static final PaneFracture[][] CACHE=new PaneFracture[2][16];
		static {
			for(int i=0;i<16;i++) {
				Random rng=new Random(5431+i*769);
				var path=new Path2D.Float();
				path.moveTo(0,0);
				for(int n=0;n<6;n++) {
					path.lineTo((n+rng.nextFloat(.14f,.85f))/6,rng.nextFloat(.17f,.48f));
					path.lineTo((n+1)/6f,rng.nextFloat(.057f,.105f));
				}
				path.lineTo(1,0);
				path.closePath();
				for(int axis=0;axis<2;axis++) CACHE[axis][i]=new PaneFracture(axis==0,new Area(path));
			}
		}
	}
	public static PaneFracture remnant(BlockPos pos,int axis) {
		return Remnants.CACHE[axis][pos.hashCode()&15];
	}

	public PaneFracture(BlockPos pos,int axis,int[] bits) {
		this(axis==0,bits.length==0?new Area(new Rectangle2D.Double(0,0,1,1)):decode(bits));
	}
	private PaneFracture(boolean alongX,Area area) {
		this.alongX=alongX;
		encoded=encode(area);
		glass=decode(encoded);
		List<Edge> lines=new ArrayList<>();
		Point first=null,prev=null;
		for(int p:encoded) {
			Point next=p==END?first:unpack(p);
			if(prev!=null && !prev.equals(next)) lines.add(new Edge(prev,next));
			if(first==null) first=next;
			prev=next;
			if(p==END) first=prev=null;
		}
		edges=List.copyOf(lines);
		strips=sweep(lines);
		fraction=strips.stream().mapToDouble(q->.5*(q.b.x-q.a.x+q.c.x-q.d.x)*(q.c.y-q.a.y)).sum();
		shape=buildShape();
	}
	public int[] data() { return encoded.clone(); }
	public double remaining() { return fraction; }
	public List<Edge> edges() { return edges; }
	public List<Strip> strips() { return strips; }
	public VoxelShape shape() { return shape; }
	public boolean contains(double x,double y) { return glass.contains(x,y); }

	// The impact defines angular splinters rather than selecting cells from a pane-wide pattern.
	public PaneFracture strike(double u,double v,double radius,int seed) {
		PaneFracture[] panes={this};
		strikeColumn(panes,u,v,radius,seed,p->{});
		return panes[0];
	}
	public static void strikeColumn(PaneFracture[] panes,double u,double v,double radius,int seed,
			java.util.function.Consumer<Point> fallen) {
		cutColumn(panes,new Area(notch(u,v,radius,seed)),fallen);
	}

	private static Path2D.Double notch(double u,double v,double radius,int seed) {
		Random rng=new Random(seed*1031L);
		Path2D.Double cut=new Path2D.Double();
		int teeth=5+rng.nextInt(3);
		double phase=rng.nextDouble()*Math.TAU,step=Math.TAU/teeth;
		for(int i=0;i<teeth;i++) {
			double angle=phase+i*step;
			for(int j=0;j<2;j++) {
				double theta=angle+(j==0?rng.nextDouble(-.14,.14):rng.nextDouble(.32,.68))*step;
				double r=radius*(j==0?rng.nextDouble(.86,1.17):rng.nextDouble(.56,.79));
				double x=u+r*Math.cos(theta),y=v+r*Math.sin(theta);
				if(i+j==0) cut.moveTo(x,y); else cut.lineTo(x,y);
			}
		}
		cut.closePath();
		return cut;
	}

	/** A single pressure front in the plane of a window. Coordinates are relative to the first hit. */
	public static final class Blast {
		public record Hit(double x,double y,double radius) {}

		// All paths wind counterclockwise. Resolve their union once, after adding the whole window.
		private final Path2D.Double cuts=new Path2D.Double(Path2D.WIND_NON_ZERO);
		private final Random random;
		private @Nullable Area opening;

		public Blast(int seed) { random=new Random(seed); }

		public void add(Hit hit,@Nullable Hit right,@Nullable Hit up,@Nullable Hit diagonal) {
			cuts.append(notch(hit.x,hit.y,hit.radius,random.nextInt()),false);
			if(right!=null) join(hit,right);
			if(up!=null) join(hit,up);
			// A fully exposed interior corner is not a support for four symmetric shards.
			if(right!=null && up!=null && diagonal!=null) {
				cuts.moveTo(hit.x,hit.y);
				cuts.lineTo(right.x,right.y);
				cuts.lineTo(diagonal.x,diagonal.y);
				cuts.lineTo(up.x,up.y);
				cuts.closePath();
			}
			opening=null;
		}

		// Vary both lips independently, even when the two cuts are too small to overlap.
		private void join(Hit a,Hit b) {
			double dx=b.x-a.x,dy=b.y-a.y,length=Math.hypot(dx,dy);
			if(length<1e-6) return;
			double nx=-dy/length,ny=dx/length;
			cuts.moveTo(a.x-nx*a.radius*.45,a.y-ny*a.radius*.45);
			lip(a,b,-nx,-ny);
			cuts.lineTo(b.x-nx*b.radius*.45,b.y-ny*b.radius*.45);
			cuts.lineTo(b.x+nx*b.radius*.45,b.y+ny*b.radius*.45);
			lip(b,a,nx,ny);
			cuts.lineTo(a.x+nx*a.radius*.45,a.y+ny*a.radius*.45);
			cuts.closePath();
		}

		private void lip(Hit a,Hit b,double nx,double ny) {
			double t=random.nextDouble(.32,.68);
			double width=(a.radius+(b.radius-a.radius)*t)*random.nextDouble(.50,.91);
			cuts.lineTo(a.x+t*(b.x-a.x)+nx*width,a.y+t*(b.y-a.y)+ny*width);
		}

		public void cut(PaneFracture[] panes,int x,int y,java.util.function.Consumer<Point> fallen) {
			if(opening==null) opening=new Area(cuts);
			Area local=opening.createTransformedArea(AffineTransform.getTranslateInstance(-x,-y));
			cutColumn(panes,local,fallen);
		}
	}

	private static void cutColumn(PaneFracture[] panes,Area notch,java.util.function.Consumer<Point> fallen) {
		Area sheet=new Area();
		for(int i=0;i<panes.length;i++)
			sheet.add(panes[i].glass.createTransformedArea(AffineTransform.getTranslateInstance(0,i)));
		notch.intersect(sheet);
		if(notch.isEmpty()) return;
		sheet.subtract(notch);
		removeIslands(sheet,panes.length,fallen);
		for(int i=0;i<panes.length;i++) {
			Area section=sheet.createTransformedArea(AffineTransform.getTranslateInstance(0,-i));
			section.intersect(new Area(new Rectangle2D.Double(0,0,1,1)));
			if(!section.equals(panes[i].glass)) panes[i]=new PaneFracture(panes[i].alongX,section);
		}
	}

	// Area emits exterior loops clockwise, and interior voids counterclockwise.
	private static void removeIslands(Area area,int height,java.util.function.Consumer<Point> fallen) {
		Path2D.Double loop=new Path2D.Double();
		double[] p=new double[6];
		double startX=0,startY=0,x=0,y=0,winding=0;
		boolean supported=false;
		Area debris=new Area();
		for(var it=area.getPathIterator(null);!it.isDone();it.next()) {
			int op=it.currentSegment(p);
			if(op==PathIterator.SEG_MOVETO) {
				startX=x=p[0]; startY=y=p[1]; supported=false; winding=0;
				loop.reset(); loop.moveTo(x,y);
				continue;
			}
			boolean close=op==PathIterator.SEG_CLOSE;
			double a=close?startX:p[0],b=close?startY:p[1];
			winding+=x*b-a*y;
			if(x==a && (a==0 || a==1) && Math.abs(y-b)>.014
					|| y==b && (b==0 || b==height) && Math.abs(x-a)>.014) supported=true;
			if(close) {
				loop.closePath();
				if(!supported && winding<0) {
					debris.add(new Area(loop));
					if(winding<-.004) {
						var box=loop.getBounds2D();
						fallen.accept(new Point((float)box.getCenterX(),(float)box.getCenterY()));
					}
				}
			} else loop.lineTo(a,b);
			x=a; y=b;
		}
		area.subtract(debris);
	}
	private static int[] encode(Area area) {
		var list=new ArrayList<Integer>();
		double[] p=new double[6];
		for(var it=area.getPathIterator(null);!it.isDone();it.next()) {
			if(it.currentSegment(p)==PathIterator.SEG_CLOSE) list.add(END);
			else {
				int x=Math.clamp(Math.round(p[0]*SCALE),0,SCALE);
				int y=Math.clamp(Math.round(p[1]*SCALE),0,SCALE);
				int code=(x<<16)|y;
				if(list.isEmpty() || list.getLast()!=code) list.add(code);
			}
		}
		if(list.isEmpty()) return new int[]{END};
		return list.stream().mapToInt(i->i).toArray();
	}
	private static Point unpack(int p) { return new Point((p>>>16)/(float)SCALE,(p&65535)/(float)SCALE); }
	private static Area decode(int[] data) {
		Path2D.Float path=new Path2D.Float(Path2D.WIND_EVEN_ODD);
		boolean start=true;
		for(int p:data) {
			if(p==END) {
				if(!start) path.closePath();
				start=true;
			} else {
				var at=unpack(p);
				if(start) path.moveTo(at.x,at.y); else path.lineTo(at.x,at.y);
				start=false;
			}
		}
		return new Area(path);
	}

	// Horizontal sweep: between consecutive corner heights every surviving span is a trapezoid.
	private static List<Strip> sweep(List<Edge> edges) {
		var levels=new TreeSet<Float>();
		for(Edge e:edges) levels.add(e.a.y);
		List<Strip> result=new ArrayList<>();
		List<Edge> active=new ArrayList<>();
		float lo=0;
		for(float hi:levels) {
			float mid=(lo+hi)*.5f;
			active.clear();
			for(Edge line:edges) if((line.a.y<mid)!=(line.b.y<mid)) active.add(line);
			active.sort(Comparator.comparingDouble(e->e.x(mid)));
			for(int i=1;i<active.size();i+=2) {
				Edge left=active.get(i-1),right=active.get(i);
				result.add(new Strip(new Point(left.x(lo),lo),new Point(right.x(lo),lo),
						new Point(right.x(hi),hi),new Point(left.x(hi),hi)));
			}
			lo=hi;
		}
		return List.copyOf(result);
	}

	private VoxelShape buildShape() {
		if(glass.isRectangular() && fraction>.99999)
			return alongX?Shapes.box(0,0,.455,1,1,.545):Shapes.box(.455,0,0,.545,1,1);
		List<VoxelShape> runs=new ArrayList<>();
		for(int y=0;y<RES;y++) {
			int start=-1;
			for(int x=0;x<=RES;x++) {
				boolean filled=x<RES && glass.contains((x+.5)/RES,(y+.5)/RES);
				if(filled && start<0) start=x;
				if(!filled && start>=0) {
					double a=(double)start/RES,b=(double)x/RES,c=(double)y/RES,d=(double)(y+1)/RES;
					runs.add(alongX?Shapes.box(a,c,.455,b,d,.545):Shapes.box(.455,c,a,.545,d,b));
					start=-1;
				}
			}
		}
		return Shapes.or(Shapes.empty(),runs.toArray(VoxelShape[]::new));
	}
}
