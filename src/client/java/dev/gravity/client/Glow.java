package dev.gravity.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Shapes made of light, for the vanilla additive "lightning" render type. A whole beam costs fewer vertices than a chicken. */
final class Glow {
	private final PoseStack.Pose pose;
	private final VertexConsumer buffer;
	private final Vector3f first = new Vector3f();
	private final Vector3f second = new Vector3f();
	private final Vector3f third = new Vector3f();
	private final Vector3f fourth = new Vector3f();

	Glow(final PoseStack.Pose pose, final VertexConsumer buffer) {
		this.pose = pose;
		this.buffer = buffer;
	}

	static int color(final int rgb, final float alpha) {
		return ARGB.color(Math.clamp((int)(alpha * 255.0F), 0, 255), rgb);
	}

	private Vector3f place(final Vec3 at, final Vector3f into) {
		return this.pose.pose().transformPosition((float)at.x, (float)at.y, (float)at.z, into);
	}

	private void vertex(final Vector3f at, final int color) {
		this.buffer.addVertex(at.x, at.y, at.z).setColor(color);
	}

	/** Visible from both sides. The game hides the backs of things, so this draws whichever side the camera, at zero here, is on. */
	void quad(final Vec3 a, final int colorA, final Vec3 b, final int colorB, final Vec3 c, final int colorC, final Vec3 d, final int colorD) {
		if (((colorA | colorB | colorC | colorD) & 0xFF000000) == 0) {
			return;
		}

		Vector3f p = this.place(a, this.first);
		Vector3f q = this.place(b, this.second);
		Vector3f r = this.place(c, this.third);
		Vector3f s = this.place(d, this.fourth);
		float ux = r.x - p.x;
		float uy = r.y - p.y;
		float uz = r.z - p.z;
		float vx = s.x - q.x;
		float vy = s.y - q.y;
		float vz = s.z - q.z;
		if ((uy * vz - uz * vy) * p.x + (uz * vx - ux * vz) * p.y + (ux * vy - uy * vx) * p.z < 0.0F) {
			this.vertex(p, colorA);
			this.vertex(q, colorB);
			this.vertex(r, colorC);
			this.vertex(s, colorD);
		} else {
			this.vertex(s, colorD);
			this.vertex(r, colorC);
			this.vertex(q, colorB);
			this.vertex(p, colorA);
		}
	}

	/** A line of light turned to face the camera at {@code eye}, brightest along its middle. */
	void ribbon(final Vec3 from, final Vec3 to, final Vec3 eye, final double widthFrom, final double widthTo, final int colorFrom, final int colorTo) {
		Vec3 side = to.subtract(from).cross(eye.subtract(from));
		if (side.lengthSqr() < 1.0E-8) {
			return;
		}

		side = side.normalize();
		Vec3 a = side.scale(widthFrom);
		Vec3 b = side.scale(widthTo);
		int clearFrom = colorFrom & 0xFFFFFF;
		int clearTo = colorTo & 0xFFFFFF;
		this.quad(from.add(a), clearFrom, from, colorFrom, to, colorTo, to.add(b), clearTo);
		this.quad(from, colorFrom, from.subtract(a), clearFrom, to.subtract(b), clearTo, to, colorTo);
	}

	/** A piece of a flat band, from one angle to another. */
	void arc(final Vec3 center, final Vec3 u, final Vec3 v, final double inner, final double outer, final double from, final double to, final int colorInner, final int colorOuter, final int segments) {
		Vec3 last = u.scale(Math.cos(from)).add(v.scale(Math.sin(from)));
		for (int i = 1; i <= segments; i++) {
			double angle = from + (to - from) * i / segments;
			Vec3 next = u.scale(Math.cos(angle)).add(v.scale(Math.sin(angle)));
			this.quad(
				center.add(last.scale(inner)), colorInner, center.add(last.scale(outer)), colorOuter, center.add(next.scale(outer)), colorOuter, center.add(next.scale(inner)), colorInner
			);
			last = next;
		}
	}

	/** A flat band around {@code center}, spanned by two axes. */
	void ring(final Vec3 center, final Vec3 u, final Vec3 v, final double inner, final double outer, final int colorInner, final int colorOuter, final int segments) {
		Vec3 last = u;
		for (int i = 1; i <= segments; i++) {
			double angle = Math.PI * 2.0 * i / segments;
			Vec3 next = u.scale(Math.cos(angle)).add(v.scale(Math.sin(angle)));
			this.quad(
				center.add(last.scale(inner)), colorInner, center.add(last.scale(outer)), colorOuter, center.add(next.scale(outer)), colorOuter, center.add(next.scale(inner)), colorInner
			);
			last = next;
		}
	}
}
