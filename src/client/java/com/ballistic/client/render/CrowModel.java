package com.ballistic.client.render;

import com.ballistic.world.FlockPayload.Bird;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;

/** Camera-relative frame extracted at submit time. Local +Z points along the beak. */
final class CrowModel {
	private final Vec3 origin, right, up, forward;
	private final int light;
	private final boolean detail;
	private final double time, phase, flight, open, stroke, glide, peck, headSin, headCos;
	private static final double[] COS = {1,.5,-.5,-1,-.5,.5,1};
	private static final double[] SIN = {0,.866,.866,0,-.866,-.866,0};

	CrowModel(Vec3 at, Bird bird, double time, double age, int light, boolean detail) {
		this.time = time;
		this.light = light;
		this.detail = detail;
		phase = bird.phase();
		flight = age-bird.delay();
		double remaining=bird.end()-age;
		double flare=bird.end()==0 ? 0 : smooth(1-remaining/.72);
		open=bird.end()==0 ? 0 : smooth((flight+.055)*4.5)*smooth((remaining+.17)*3.1);
		// Independent pauses, alert turns, pecking and short hops within the supporting block.
		double idle=1-open;
		double look=Math.sin(.87*time+phase*5)+.38*Math.sin(1.69*time+phase);
		double yaw=phase+.23*Math.tanh(2.5*look);
		double forage=.46*time+phase*3;
		peck=idle*smooth((Math.cos(forage)-.81)*5.3)*smooth(.5+.6*Math.cos(10*time+phase));
		double hop=idle*smooth((-Math.cos(forage)-.995)*200);
		double scan=idle*(1-peck)*.82*Math.tanh(4*Math.sin(2.28*time+phase*7)+look);
		headSin=Math.sin(scan);
		headCos=Math.cos(scan);
		double pitch=.35-.87*peck;
		double roll=0;
		// Keep facing down the approach while the feet touch down, then turn and settle.
		double steering=bird.end()==0 ? 0 : smooth((flight+.055)*4.5)*smooth(1+remaining/.94);
		if (steering>0) {
			Vec3 dir=bird.heading(Math.clamp(age,bird.delay()+.06,bird.end()-.06));
			double turn=Math.atan2(dir.x,dir.z)-yaw;
			yaw+=steering*Math.atan2(Math.sin(turn),Math.cos(turn));
			double incline=Math.atan2(dir.y,dir.horizontalDistance());
			pitch+=open*(.09+.39*incline+.68*flare-pitch);
			roll=open*(1-flare)*(.17*Math.sin(1.7*flight+phase)+.05*Math.cos(4*flight+phase));
		}
		double scale = bird.scale();
		double s = Math.sin(yaw), c = Math.cos(yaw);
		forward = new Vec3(s*Math.cos(pitch), Math.sin(pitch), c*Math.cos(pitch)).scale(scale);
		Vec3 lateral = new Vec3(c,0,-s);
		Vec3 dorsal = forward.cross(lateral).normalize();
		right = lateral.scale(Math.cos(roll)).add(dorsal.scale(Math.sin(roll))).scale(scale);
		up = dorsal.scale(Math.cos(roll)).subtract(lateral.scale(Math.sin(roll))).scale(scale);
		origin = at.add(.085*hop*s,.19*scale+.116*hop,.085*hop*c);
		glide = (1-flare)*smooth((flight-1.6)*1.3)*smooth((Math.sin(flight*2.7+phase)-.25)*1.65);
		stroke = flight*(22+Math.sin(phase)*2.1)+3.2*(1-Math.exp(-Math.max(0,flight)*3))+.6;
	}

	private static double smooth(double v) {
		double t = Math.clamp(v,0,1);
		return t*t*(3-2*t);
	}

	void draw(PoseStack.Pose pose, VertexConsumer out) {
		double nod = .064*peck+(1-open)*.027*Math.pow(Math.max(0,Math.cos(time*3+phase)),8);
		var mesh = new Mesh(pose,out);
		mesh.section(-.19,.004,.028,.032,-.04,0,.082,.086,0x242832);
		mesh.section(-.04,0,.082,.086,.10,.005,.065,.074,0x222633);
		mesh.section(.10,.005,.065,.074,.16,.039-nod,.052,.05,0x212632);
		mesh.section(.16,.039-nod,.052,.05,.205,.036-nod,.038,.033,0x272b37);
		mesh.section(.205,.036-nod,.038,.025,.287,.014-nod,.002,.002,0x15171b);
		double tail = .045+open*.065;
		mesh.quad(0x171b24, -.048,0,-.12, .048,0,-.12, tail,.014,-.34, -tail,.014,-.34);
		for (int side=-1;side<=1;side+=2) {
			if (detail) {
				double x = side*.05;
				mesh.quad(0x07090c,x,.04-nod,.161,x,.056-nod,.161,x,.056-nod,.178,x,.04-nod,.178);
				if (open<.8) {
					double foot = side*.031;
					double y = -.202*(1-open);
					mesh.quad(0x27272a,foot,-.05,-.031,foot,-.05,-.015,foot,y,.003,foot,y,-.012);
					mesh.quad(0x191b1e,foot-.008,y,0,foot+.008,y,0,foot+.012,y,.057,foot-.006,y,.057);
				}
			}
			mesh.wing(side);
		}
	}

	private final class Mesh {
		final PoseStack.Pose pose;
		final VertexConsumer out;

		Mesh(PoseStack.Pose pose, VertexConsumer out) {
			this.pose = pose;
			this.out = out;
		}

		void wing(int side) {
			double beat = (1-glide)*.94;
			double arm = beat*Math.sin(stroke)+.14;
			double hand = beat*1.12*Math.sin(stroke-.86)+.04;
			double elbow = .073 + open*.197*Math.cos(arm);
			double lift = .038 + open*.197*Math.sin(arm);
			double wrist = elbow + open*.273*Math.cos(hand)-.04*(1-open);
			double tip = lift + open*.273*Math.sin(hand)-.05*(1-open);
			double lead = .047 + open*(.062+.035*Math.cos(stroke)*beat);
			double sweep = -.24 + open*(.22+.035*Math.cos(stroke-.8)*beat);
			double edge = lead-.216;
			if (open<.3) {
				quad(0x262b37,side*.077,.041,.047,side*.054,.027,-.218,
						side*.063,-.021,-.15,side*.079,-.018,.03);
			}
			// A rounded leading edge and a thinner trailing edge keep the wing continuous edge-on.
			double twist = open*beat*.054*Math.cos(stroke-.38);
			double back = lift-.027-twist;
			double trailing = tip-.017-twist*.54;
			double ex = elbow+.019*open*Math.sin(arm);
			double ey = lift-.032*Math.cos(arm);
			double wx = wrist+.015*open*Math.sin(hand);
			double wy = tip-.018*Math.cos(hand);
			quad(0x2b303c,side*.042,.044,.075,side*elbow,lift,lead,
					side*elbow,back,edge,side*.056,.02,-.151);
			quad(0x20242e,side*elbow,lift,lead,side*wrist,tip,sweep,
					side*wrist,trailing,sweep-.078,side*elbow,back,edge);
			quad(0x212631,side*.042,.044,.075,side*elbow,lift,lead,
					side*ex,ey,lead-.012,side*.042,0,.068);
			quad(0x1b202a,side*elbow,lift,lead,side*wrist,tip,sweep,
					side*wx,wy,sweep-.012,side*ex,ey,lead-.012);
			quad(0x1d222c,side*.042,0,.068,side*ex,ey,lead-.012,
					side*elbow,back,edge,side*.056,.02,-.151);
			quad(0x171b23,side*ex,ey,lead-.012,side*wx,wy,sweep-.012,
					side*wrist,trailing,sweep-.078,side*elbow,back,edge);
			if (!detail || open<.25) return;
			for (int i=0;i<6;i++) {
				double t = i*.167;
				double along = .7-.55*t;
				double root = elbow+(wrist-elbow)*along;
				double h = lift+(tip-lift)*along-.012-twist*.28;
				double z = lead+(sweep-lead)*along-.032-.074*t;
				double end = wrist+open*(.048-.167*t*t);
				double endY = tip+(lift-tip)*.55*t-twist*t;
				double endZ = sweep+.019-t*.202;
				quad(i%2==0 ? 0x181c26 : 0x1c202b,side*root,h,z,side*end,endY,endZ,
						side*(end-.021),endY-.008,endZ-.023,side*root,h-.01,z-.07);
			}
		}

		void section(double z,double y,double w,double h,double end,double cy,double ew,double eh,int color) {
			for (int i=0;i<6;i++) {
				int j=i+1;
				quad(color-(i>=3 ? 0x080809 : i==1 ? 0 : 0x030304),
						COS[i]*w,y+SIN[i]*h,z,COS[j]*w,y+SIN[j]*h,z,
						COS[j]*ew,cy+SIN[j]*eh,end,COS[i]*ew,cy+SIN[i]*eh,end);
			}
		}

		void quad(int color, double x,double y,double z, double bx,double by,double bz,
				double cx,double cy,double cz, double dx,double dy,double dz) {
			vertex(color,x,y,z);
			vertex(color,bx,by,bz);
			vertex(color,cx,cy,cz);
			vertex(color,dx,dy,dz);
		}

		void vertex(int color,double x,double y,double z) {
			// Neck, bill and eyes rotate together. The shoulder ring stays attached.
			if (z>=.16) {
				double dx=x*headCos+(z-.128)*headSin;
				z=.128+(z-.128)*headCos-x*headSin;
				x=dx;
			}
			out.addVertex(pose,
					(float)(origin.x+x*right.x+y*up.x+z*forward.x),
					(float)(origin.y+x*right.y+y*up.y+z*forward.y),
					(float)(origin.z+x*right.z+y*up.z+z*forward.z))
					.setColor(0xff000000|color).setUv(.5f,.5f).setOverlay(OverlayTexture.NO_OVERLAY)
					.setLight(light).setNormal(pose,(float)up.x,(float)up.y,(float)up.z);
		}
	}
}
