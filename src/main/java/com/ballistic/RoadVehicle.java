package com.ballistic;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Local X runs from bonnet to rear. Use the same quarter-turn for mesh, cell and solid. */
public enum RoadVehicle {
	SEDAN(VehicleGeometry.SEDAN,3,2,"road_prop"),
	SUV(VehicleGeometry.SUV,4,2,"road_suv"),
	PICKUP(VehicleGeometry.PICKUP,4,2,"road_pickup"),
	VAN(VehicleGeometry.VAN,4,3,"road_van"),
	AMBULANCE(VehicleGeometry.AMBULANCE,4,3,"road_ambulance"),
	PATROL(VehicleGeometry.PATROL,4,2,"road_patrol");

	public static final int CELL_COUNT=VehicleGeometry.COUNT;
	private static final Part[] PARTS=new Part[CELL_COUNT];
	static {
		for (var model:values()) {
			int id=model.first;
			for (int y=0;y<model.height;y++) for (int z=0;z<2;z++) {
				int start=y==0?0:1, end=y==0?5:1+model.cabin;
				for (int x=start;x<end;x++) PARTS[id++]=new Part(model,x,y,z);
			}
		}
	}

	private final int first,cabin,height;
	private final String texture;
	RoadVehicle(int first,int cabin,int height,String texture) {
		this.first=first;
		this.cabin=cabin;
		this.height=height;
		this.texture=texture;
	}

	private int end() {return first+10+2*cabin*(height-1);}

	public static String texture(int part) {
		return PARTS[part]==null ? "road_prop" : PARTS[part].model.texture;
	}

	static Part part(int id) {return PARTS[id];}

	public void place(Writer writer,int x,int y,int z,boolean alongZ,boolean reverse) {
		for (int i=first;i<end();i++) {
			Part p=PARTS[i];
			writer.put(x+p.dx(alongZ,reverse),y+p.y,z+p.dz(alongZ,reverse),state(i,alongZ,reverse));
		}
	}

	@FunctionalInterface
	public interface Writer {
		void put(int x,int y,int z,BlockState state);
	}

	private static BlockState state(int part,boolean alongZ,boolean reverse) {
		return RoadPropBlock.cell(part,reverse).setValue(RoadPropBlock.ALONG_Z,alongZ);
	}

	record Part(RoadVehicle model,int x,int y,int z) {
		int dx(boolean alongZ,boolean reverse) {
			return alongZ ? (reverse?z:1-z) : (reverse?2-x:x-2);
		}

		int dz(boolean alongZ,boolean reverse) {
			return alongZ ? (reverse?2-x:x-2) : (reverse?1-z:z);
		}

		void removeNeighbors(ServerLevel level, BlockPos pos,boolean alongZ,boolean reverse) {
			for (int i=model.first;i<model.end();i++) {
				var p=PARTS[i];
				if (Math.abs(x-p.x)+Math.abs(y-p.y)+Math.abs(z-p.z)!=1) continue;
				var at=pos.offset(p.dx(alongZ,reverse)-dx(alongZ,reverse),p.y-y,p.dz(alongZ,reverse)-dz(alongZ,reverse));
				if (level.getBlockState(at)==state(i,alongZ,reverse)) level.removeBlock(at,false);
			}
		}

		VoxelShape shape(boolean alongZ,boolean reverse) {
			var shape=Shapes.empty();
			for (double[] b:VehicleGeometry.HULLS[model.ordinal()]) {
				double u=Math.max(0,b[0]-x), v=Math.max(0,b[2]-z), lo=Math.max(0,b[1]-y);
				double a=Math.min(1,b[3]-x), c=Math.min(1,b[5]-z), hi=Math.min(1,b[4]-y);
				if (u>=a || v>=c || lo>=hi) continue;
				if (reverse) {
					double old=u; u=1-a; a=1-old;
					old=v; v=1-c; c=1-old;
				}
				shape=Shapes.or(shape,alongZ?Shapes.box(1-c,lo,u,1-v,hi,a):Shapes.box(u,lo,v,a,hi,c));
			}
			return shape;
		}
	}
}
