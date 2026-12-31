package dev.matchpoint;

/** Where a boat is, and how it lies. In here u runs from the stern to the bow, h up from the water and v across. */
final class Berth {
	final double x, y, z;
	private final double ca, sa, ce, se, cq, sq;

	/**
	 * @param towards where its bow points
	 * @param heel how far it leans over to one side, @param pitch how far its bow is up
	 */
	Berth(double x, double y, double z, double towards, double heel, double pitch) {
		this.x = x;
		this.y = y;
		this.z = z;
		ca = Math.cos(towards);
		sa = Math.sin(towards);
		ce = Math.cos(heel);
		se = Math.sin(heel);
		cq = Math.cos(pitch);
		sq = Math.sin(pitch);
	}

	/** From the world to the ship. */
	double[] in(double wx, double wy, double wz) {
		double px = wx - x, h = wy - y, pz = wz - z, u = px * ca + pz * sa, v = -px * sa + pz * ca, v2 = v * ce + h * se, h2 = -v * se + h * ce;
		return new double[] {u * cq + h2 * sq, -u * sq + h2 * cq, v2};
	}

	/** From the ship to the world. */
	double[] out(double u, double h, double v) {
		double u1 = u * cq - h * sq, h1 = u * sq + h * cq, v1 = v * ce - h1 * se, h2 = v * se + h1 * ce;
		return new double[] {x + u1 * ca - v1 * sa, y + h2, z + u1 * sa + v1 * ca};
	}
}
