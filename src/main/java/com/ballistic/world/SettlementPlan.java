package com.ballistic.world;

import com.google.common.cache.CacheBuilder;
import com.google.common.cache.CacheLoader;
import com.google.common.cache.LoadingCache;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.PriorityQueue;
import java.util.Set;

import static com.ballistic.world.HighlandTerrain.*;

/** One immutable layout per island. All roads and lots use world coordinates, including negative chunks. */
record SettlementPlan(long seed, int ox, int oz, List<Town> towns, OutpostPlan outposts, GarrisonPlan base) {
	// Includes the shared road, pavements and setback on either side.
	private static final int CITY_PITCH = 44;
	private static final int VILLAGE_PITCH = 36;
	// Coalesce requests from terrain workers, retaining the hot island per thread.
	private record Region(long seed, int x, int z) {}
	private static final LoadingCache<Region, SettlementPlan> PLANS = CacheBuilder.newBuilder()
			.maximumSize(12).build(new CacheLoader<>() {
				@Override public SettlementPlan load(Region r) { return build(r.seed,r.x,r.z); }
			});
	private static final ThreadLocal<SettlementPlan> LAST = new ThreadLocal<>();

	static SettlementPlan at(long seed, int x, int z) {
		int ox = Math.floorDiv(x + REGION/2, REGION)*REGION;
		int oz = Math.floorDiv(z + REGION/2, REGION)*REGION;
		var plan = LAST.get();
		if (plan == null || plan.seed != seed || plan.ox != ox || plan.oz != oz) {
			plan = PLANS.getUnchecked(new Region(seed, ox, oz));
			LAST.set(plan);
		}
		return plan;
	}

	enum Use { HOUSE, FLATS, MARKET, DEPOT, CHECKPOINT, YARD, SCHOOL, PARK, HOSPITAL }

	record Parcel(int i,int j) {}
	record Street(int x1,int z1,int x2,int z2) {}

	// Query at most the surrounding parcels per column, independent of city size.
	private static final class Grid {
		private static final int LOT=1, EAST=2, SOUTH=4, JUNCTION=8;
		private final int p, cx, cz, stride;
		private final byte[] cells;
		private java.util.Map<Parcel,Facility> facilities;

		Grid(int pitch, int width, int depth, List<Parcel> lots, List<Street> roads) {
			p=pitch;
			cx=width/p;
			cz=depth/p;
			stride=2*cx+1;
			cells=new byte[stride*(2*cz+1)];
			for (var c:lots) cells[index(c.i/p,c.j/p)]|=LOT;
			for (var s:roads) {
				cells[index(s.x1/p,s.z1/p)]|=JUNCTION | (s.x1==s.x2?SOUTH:EAST);
				cells[index(s.x2/p,s.z2/p)]|=JUNCTION;
			}
		}

		int index(int i,int j) {return (j+cz)*stride+i+cx;}
		int flags(int i,int j) {
			return Math.abs(i)>cx || Math.abs(j)>cz ? 0 : cells[index(i,j)];
		}
		boolean lot(int i,int j) {return (flags(i,j)&LOT)!=0;}

		int margin(int x,int z) {
			int i=Math.floorDiv(x,p),j=Math.floorDiv(z,p);
			int u=x-i*p,v=z-j*p;
			if (lot(i,j)) {
				// A shared boundary is interior, even where the road has been
				// removed. Don't let a one-block strip of highway resurface.
				if (u==0 && lot(i-1,j) && (v!=0 || lot(i-1,j-1) && lot(i,j-1))) return -1;
				if (v==0 && u!=0 && lot(i,j-1)) return -1;
				return -Math.min(Math.min(u,p-u),Math.min(v,p-v));
			}
			int best=9999;
			// Grading extends 46 m and outpost exclusion extends 96 m.
			for (int a=Math.max(-cx,i-3);a<=Math.min(cx,i+3);a++) {
				int dx=Math.abs(x-a*p-p/2)-p/2;
				if (dx>=best) continue;
				for (int b=Math.max(-cz,j-3);b<=Math.min(cz,j+3);b++)
					if (lot(a,b)) best=Math.min(best,Math.max(dx,Math.abs(z-b*p-p/2)-p/2));
			}
			return best;
		}

		// Only the four corners and bounding segments can lie within a street's verge.
		int street(int x,int z) {
			int i=Math.floorDiv(x,p),j=Math.floorDiv(z,p);
			int u=x-i*p,v=z-j*p, best=9999;
			for (int a=0;a<=1;a++) for (int b=0;b<=1;b++) {
				int bits=flags(i+a,j+b);
				if ((bits&JUNCTION)==0) continue;
				int dx=a==0 ? u : p-u, dz=b==0 ? v : p-v;
				if (a==0 && (bits&EAST)!=0) best=Math.min(best,dz);
				if (b==0 && (bits&SOUTH)!=0) best=Math.min(best,dx);
				best=Math.min(best,Math.max(dx,dz));
			}
			return best;
		}
	}

	record Town(int x, int z, int y, int width, int depth, int pitch, long salt,
				List<Parcel> lots, List<Street> roads, Grid grid) {
		boolean city() { return pitch == CITY_PITCH; }

		boolean hospital(int i,int j) {
			return city() && i>=0 && i<2*pitch && j>=0 && j<2*pitch;
		}

		int margin(int a, int b) {
			int dx=a-x, dz=b-z;
			int bound=Math.max(Math.abs(dx)-width,Math.abs(dz)-depth);
			if (bound>96) return bound;
			if (hospital(dx,dz)) return Math.max(Math.abs(dx-pitch),Math.abs(dz-pitch))-pitch;
			return grid.margin(dx,dz);
		}

		int street(int a,int b) {return grid.street(a-x,b-z);}

		boolean contains(int i,int j) {return grid.lot(i/pitch,j/pitch);}

		double radius(int i,int j) {
			return Math.hypot(i+pitch*.5,j+pitch*.5)/(pitch*Math.sqrt(lots.size()/Math.PI));
		}

		Facility facility(int i,int j) {
			return grid.facilities.get(new Parcel(i,j));
		}

		Use use(int i,int j) {
			if (hospital(i,j)) return Use.HOSPITAL;
			if (i==-pitch && j==-pitch) return Use.SCHOOL;
			if (i==-pitch && j==0) return city()?Use.MARKET:Use.PARK;
			if (i==0 && j==-pitch) return city()?Use.PARK:Use.HOUSE;
			if (i==0 && j==0) return Use.MARKET;
			double r=radius(i,j), roll=random(salt+36,i,j);
			double district=noise(salt+81,x+i,z+j,pitch*3.25);
			boolean avenue=i==0 || j==0 || i==-pitch || j==-pitch;
			if (r>.65 && district>.32 && roll<.82)
				return roll<.17 ? Use.YARD : Use.DEPOT;
			if (r>1.05 && avenue && roll<.11) return Use.CHECKPOINT;
			if (roll<.07) return Use.PARK;
			if (avenue && roll<(city()?.39:.21) || city() && r<.48 && roll<.25)
				return Use.MARKET;
			if (!city()) return roll>.95 ? Use.DEPOT : Use.HOUSE;
			if (r>.62 && district<-.48 && roll>.87) return Use.SCHOOL;
			// Older low-rise streets survive between apartment blocks. Use
			// a neighbourhood field so houses appear in groups, not a checkerboard.
			double lowRise=noise(salt+838,x+i,z+j,pitch*2.4);
			if (r+.30*district>.87 && roll<.76 || lowRise+.42*(roll-.5)>.35) return Use.HOUSE;
			return Use.FLATS;
		}

		int storeys(int i,int j,Use use) {
			double age=random(salt+515,i,j);
			return switch (use) {
				case SCHOOL -> city()?3:2;
				case HOSPITAL -> 7;
				case FLATS -> (int)Math.clamp(9-7*radius(i,j)+age*7,3,13);
				case HOUSE -> age<.35 ? 1 : 2;
				case PARK, YARD -> 0;
				default -> 1;
			};
		}

		boolean sharedEdge(int a,int b,boolean alongX) {
			int i=Math.floorDiv(a-x+(alongX?0:pitch/2),pitch);
			int j=Math.floorDiv(b-z+(alongX?pitch/2:0),pitch);
			return grid.lot(i,j) && (alongX ? grid.lot(i,j-1) : grid.lot(i-1,j));
		}

		boolean crossing(int a,int b,boolean alongX) {
			// Is there a real side street at the nearest junction?
			int i=Math.floorDiv(a-x+pitch/2,pitch), j=Math.floorDiv(b-z+pitch/2,pitch);
			return alongX ? ((grid.flags(i,j)|grid.flags(i,j-1))&Grid.SOUTH)!=0
					: ((grid.flags(i,j)|grid.flags(i-1,j))&Grid.EAST)!=0;
		}

		boolean mainRoad(int a,int b) {
			int dx=Math.abs(a-x),dz=Math.abs(b-z);
			int p=2*pitch;
			return city() && (Math.min(dx%p,p-dx%p)<=4 || Math.min(dz%p,p-dz%p)<=4);
		}

		Land grade(Land base, int a, int b) {
			int distance = margin(a,b);
			// Combine signed distances to the two pavement edges before adding shoulders.
			// Redirect the highway only inside occupied parcels. A village street is two blocks narrower.
			double road = distance >= 0 ? base.road() : 9999;
			if (distance <= 5) road = Math.min(road, street(a,b) + (mainRoad(a,b) ? 0 : 1));
			double t = Math.clamp((distance - 7)/39.0, 0, 1);
			// Center the plateau in its height bin. A tiny downward slope mustn't make an
			// immediate one-block step across the mouth of an intersection.
			double h = y+.5 + (base.height()-y-.5)*t*t*(3-2*t);
			return new Land(h,road,distance<=3 ? 9999 : base.track(),base.river(),
					distance>9 && base.field(),distance<=5);
		}
	}

	private record Candidate(Parcel cell,double cost) implements Comparable<Candidate> {
		@Override public int compareTo(Candidate other) {
			int c=Double.compare(cost,other.cost);
			if (c==0) c=Integer.compare(cell.i,other.cell.i);
			return c==0 ? Integer.compare(cell.j,other.cell.j) : c;
		}
	}

	// All sites claim their centres before any one suburb can consume another town.
	// Give cities three connected parcels per round and villages one, following valleys and existing roads.
	private static final class Growth {
		final Site site;
		final long seed;
		final int target,p;
		final Set<Parcel> lots=new LinkedHashSet<>(), seen=new HashSet<>();
		final PriorityQueue<Candidate> fringe=new PriorityQueue<>();
		int width, depth;

		Growth(long seed, Site site, boolean capital) {
			this.site=site;
			this.seed=seed;
			p=site.pitch;
			var rng=new Random(site.salt);
			target=capital ? rng.nextInt(360,461) : p==CITY_PITCH ? rng.nextInt(235,321) : rng.nextInt(55,86);
			int end=p==CITY_PITCH ? p : 0;
			for (int i=-p;i<=end;i+=p) for (int j=-p;j<=end;j+=p) claim(new Parcel(i,j));
		}

		private void claim(Parcel cell) {
			lots.add(cell);
			int i=cell.i,j=cell.j;
			width=Math.max(width,Math.abs(i+p/2)+p/2);
			depth=Math.max(depth,Math.abs(j+p/2)+p/2);
			offer(i-p,j);
			offer(i+p,j);
			offer(i,j-p);
			offer(i,j+p);
		}

		private void offer(int i,int j) {
			var cell=new Parcel(i,j);
			if (!seen.add(cell)) return;
			int u=i+p/2,v=j+p/2;
			int x=site.x+u,z=site.z+v;
			double radius=Math.hypot(u,v)/p;
			if (radius>Math.sqrt(target)*1.02 || nearLanding(x,z,p+50)) return;
			double maxRise=0;
			var ground=natural(seed,x,z);
			for (int dx=-p/2;dx<=p/2;dx+=p/2) for (int dz=-p/2;dz<=p/2;dz+=p/2) {
				var sample=dx==0 && dz==0 ? ground : natural(seed,x+dx,z+dz);
				if (sample.river()<44 || sample.height()<67) return;
				maxRise=Math.max(maxRise,Math.abs(sample.height()-site.y));
			}
			if (maxRise>34) return;
			double cost=radius*3.4+maxRise*.48+Math.min(ground.road(),150)*.044
					+noise(site.salt+28,x,z,125)*5+random(site.salt+30,i,j)*3.4;
			fringe.add(new Candidate(cell,cost));
		}

		boolean advance(List<Growth> towns) {
			while (lots.size()<target && !fringe.isEmpty()) {
				var cell=fringe.remove().cell;
				if (lots.contains(cell)) continue;
				boolean clear=true;
				int x=site.x+cell.i+p/2,z=site.z+cell.j+p/2;
				for (var g:towns) {
					if (g==this) continue;
					int dx=x-g.site.x,dz=z-g.site.z;
					int buffer=94+p/2;
					if (Math.abs(dx)>g.width+buffer || Math.abs(dz)>g.depth+buffer) continue;
					int limit=buffer+g.p/2;
					for (var other:g.lots) {
						if (Math.abs(dx-other.i-g.p/2)<limit && Math.abs(dz-other.j-g.p/2)<limit) {
							clear=false;
							break;
						}
					}
					if (!clear) break;
				}
				if (clear) {
					claim(cell);
					return true;
				}
			}
			return false;
		}
	}

	private record Site(int x,int z,int y,int width,int depth,int pitch,long salt) {
		Town finish(long seed,Growth growth) {
			int p=pitch;
			var lots=growth.lots;
			// Streets shared by two lots form the side streets. At open edges keep only
			// the segments which meet an existing highway, leaving gardens against the fields.
			var roads=new java.util.LinkedHashSet<Street>();
			for (var c:lots) {
				int i=c.i,j=c.j;
				for (int k : new int[]{0,p}) {
					if (lots.contains(new Parcel(i+2*k-p,j)) || meetsRoad(seed,i+k,j,0,1))
						roads.add(new Street(i+k,j,i+k,j+p));
					if (lots.contains(new Parcel(i,j+2*k-p)) || meetsRoad(seed,i,j+k,1,0))
						roads.add(new Street(i,j+k,i+p,j+k));
				}
			}
			for (var c:lots) {
				int i=c.i,j=c.j;
				Street west=new Street(i,j,i,j+p),east=new Street(i+p,j,i+p,j+p);
				Street north=new Street(i,j,i+p,j),south=new Street(i,j+p,i+p,j+p);
				if (roads.contains(west) && roads.contains(east) && !roads.contains(north) && !roads.contains(south))
					roads.add(j<0?south:north);
				if (roads.contains(north) && roads.contains(south) && !roads.contains(west) && !roads.contains(east))
					roads.add(i<0?east:west);
			}
			if (p==CITY_PITCH) for (int k=0;k<=p;k+=p) {
				roads.remove(new Street(p,k,p,k+p));
				roads.remove(new Street(k,p,k+p,p));
				for (int edge=0;edge<=2*p;edge+=2*p) {
					roads.add(new Street(edge,k,edge,k+p));
					roads.add(new Street(k,edge,k+p,edge));
				}
			}
			joinPlots(lots,roads);
			var parcels=List.copyOf(lots);
			var streets=List.copyOf(roads);
			var grid=new Grid(p,growth.width,growth.depth,parcels,streets);
			var town=new Town(x,z,y,growth.width,growth.depth,p,salt,parcels,streets,grid);
			grid.facilities=Facility.plan(town);
			return town;
		}

		// Fold neighbouring plots into larger blocks. Keep the two through routes,
		// the hospital ring and every connection to the countryside. An edge can
		// disappear only while a three-sided detour still joins its endpoints.
		private void joinPlots(Set<Parcel> lots, Set<Street> roads) {
			int p=pitch;
			for (var c:lots) {
				int i=c.i,j=c.j;
				double district=noise(salt+316,x+i,z+j,3.2*p);
				for (int axis=0;axis<2;axis++) {
					boolean east=axis==0;
					int a=i+(east?p:0), b=j+(east?0:p);
					if (!lots.contains(new Parcel(a,b)) || (east?a:b)==0) continue;
					if (p==CITY_PITCH && (inHospital(i,j) || inHospital(a,b))) continue;
					// Favour longer blocks along a common axis within a neighbourhood.
					double chance=(p==CITY_PITCH?.45:.62)+(east?district:-district)*.42;
					if (random(salt+317+axis,i,j)>=chance) continue;
					int here=frontages(roads,i,j), there=frontages(roads,a,b);
					if (Math.min(here,there)<2 || Math.max(here,there)<4) continue;
					roads.remove(new Street(a,b,a+(east?0:p),b+(east?p:0)));
				}
			}
		}

		private boolean inHospital(int i,int j) {
			return i>=0 && i<2*pitch && j>=0 && j<2*pitch;
		}

		private int frontages(Set<Street> roads,int i,int j) {
			int p=pitch;
			return (roads.contains(new Street(i,j,i+p,j))?1:0)
					+(roads.contains(new Street(i,j+p,i+p,j+p))?1:0)
					+(roads.contains(new Street(i,j,i,j+p))?1:0)
					+(roads.contains(new Street(i+p,j,i+p,j+p))?1:0);
		}

		private boolean meetsRoad(long seed,int i,int j,int du,int dv) {
			for (int a=0;a<=pitch;a+=4)
				if (natural(seed,x+i+du*a,z+j+dv*a).road()<6) return true;
			return false;
		}
	}

	Town near(int x, int z, int margin) {
		for (int i=0;i<towns.size();i++) {
			var town = towns.get(i);
			if (town.margin(x,z)<=margin) return town;
		}
		return null;
	}

	private static SettlementPlan build(long seed, int ox, int oz) {
		var sites = new ArrayList<Site>();
		var rng = new Random(Double.doubleToLongBits(random(seed+8001,ox,oz)));
		int cities = 2 + rng.nextInt(2), villages = 7 + rng.nextInt(3);
		// Reserve a smaller stop on the cross-island route within walking distance of arrival.
		for (int index=0;index<cities+villages;index++) {
			boolean city = index>0 && index<=cities;
			int pitch = city ? CITY_PITCH : VILLAGE_PITCH;
			int w = (city ? 3 : 2)*pitch, d = (city ? 2+rng.nextInt(2) : 1)*pitch;
			if (index!=0 && rng.nextBoolean()) { int swap=w; w=d; d=swap; }
			Site best = null;
			double bestScore = Double.MAX_VALUE;
			for (int trial=0;trial<96;trial++) {
				int x,z;
				if (index==0 || (trial%5==0 && index>1)) {
					x = ox + (index==0 ? -rng.nextInt(140,214) : rng.nextInt(-521,521));
					z = oz + (int)Math.round(117 + 65*noise(seed+57,x,0,260) - 22*noise(seed+62,x,0,121));
				} else {
					double angle = rng.nextDouble()*Math.TAU;
					double dx = Math.cos(angle), dz = Math.sin(angle);
					double lo=370, hi=1020;
					for (int i=0;i<11;i++) {
						double r = (lo+hi)*.5;
						if (ring(seed,ox+(int)(dx*r),oz+(int)(dz*r))>0) hi=r;
						else lo=r;
					}
					x=ox+(int)(dx*lo);
					z=oz+(int)(dz*lo);
				}
				boolean occupied = false;
				for (Site prev : sites) {
					if (Math.abs(x-prev.x)<w+prev.width+prev.pitch+pitch+94 && Math.abs(z-prev.z)<d+prev.depth+prev.pitch+pitch+94) {
						occupied = true;
						break;
					}
				}
				if (occupied || Math.abs(x-ox)<w+pitch+30 && Math.abs(z-oz)<d+pitch+30) continue;
				var center = natural(seed,x,z);
				if (center.road()>2 || center.river()<w+72) continue;
				int y = (int)Math.round(center.height());
				double score = rng.nextDouble()*14;
				for (int a=-1;a<=1;a++) for (int b=-1;b<=1;b++) {
					var sample = natural(seed,x+a*(w+12),z+b*(d+12));
					if (sample.height()<66 || sample.river()<42) score=Double.MAX_VALUE;
					score += Math.abs(sample.height()-y)*.45;
				}
				if (score<bestScore) {
					bestScore=score;
					best=new Site(x,z,y,w,d,pitch,rng.nextLong());
				}
				if (trial>=16 && bestScore<17) break;
			}
			if (best!=null) sites.add(best);
		}
		var expansions=new ArrayList<Growth>();
		boolean capital=true;
		for (var site:sites) {
			boolean city=site.pitch==CITY_PITCH;
			expansions.add(new Growth(seed,site,capital && city));
			if (city) capital=false;
		}
		boolean growing;
		do {
			growing=false;
			for (var growth:expansions) {
				for (int i=0; i<(growth.p==CITY_PITCH ? 3 : 1); i++)
					growing |= growth.advance(expansions);
			}
		} while (growing);
		var towns=expansions.stream().map(g -> g.site.finish(seed,g)).toList();
		var base=GarrisonPlan.find(seed,ox,oz,towns);
		return new SettlementPlan(seed,ox,oz,towns,new OutpostPlan(seed,ox,oz,towns,base),base);
	}
}
