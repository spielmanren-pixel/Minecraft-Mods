package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;

/**
 * Where everything is in a game of Bed Wars: one island for every team, small ones with diamonds between them and a
 * big one with emeralds in the middle. Worked out before anything is drawn, so the drawing and the rules agree.
 *
 * <p>Like a map, 0, 0, 0 is the first open air in the middle.
 */
public final class BedPlan {
	/** What the islands look like. */
	public enum Theme implements Settings.Named {
		RANDOM("Surprise me", "Different islands every round."),
		BLOSSOM("Cherry blossom", "Pink trees, red gates and paper lanterns."),
		OASIS("Desert temple", "Sandstone, palms and a pyramid with gold on top."),
		FROST("Frozen peaks", "Snowy pines and a spire of ice."),
		RUINS("Jungle ruins", "Mossy stone, vines and a temple the jungle took back."),
		EMBER("Ember keep", "Black stone and basalt over glowing lava."),
		ENDLESS("The end", "Pale stone, purple towers and crystals."),
		CANDY("Candy land", "Lollipops, frosting and a giant cake.");

		final String label, help;

		Theme(String label, String help) {
			this.label = label;
			this.help = help;
		}

		@Override
		public String label() {
			return label;
		}

		@Override
		public String help() {
			return help;
		}
	}

	/** One team's island. Its own south side looks at the middle of the map. */
	record Base(int x, int z, int turn) {
		int atX(int px, int pz) {
			return x + switch (turn) {
				case 1 -> -pz;
				case 2 -> -px;
				case 3 -> pz;
				default -> px;
			};
		}

		int atZ(int px, int pz) {
			return z + switch (turn) {
				case 1 -> px;
				case 2 -> -pz;
				case 3 -> -px;
				default -> pz;
			};
		}

		int[] at(int[] spot) {
			return new int[] {atX(spot[0], spot[1]), atZ(spot[0], spot[1])};
		}
	}

	/** Spots on an island, sideways and towards the middle. */
	static final int[] FORGE = {0, -9}, SPAWN = {0, -3}, SHOP = {-6, -4}, UPGRADES = {6, -4}, CHEST = {-3, -6}, ENDER = {3, -6}, FOOT = {0, 4}, HEAD = {0, 5};
	/** How far an island goes back and forth from its middle. */
	static final int BACK = 13, FRONT = 11;

	final int teams;
	final Theme theme;
	final boolean bridges;
	/** From the middle of the map to the middle of an island. */
	final double ring;
	/** How wide the island in the middle is. */
	final double middle;
	final List<Base> bases = new ArrayList<>();
	final List<int[]> diamonds = new ArrayList<>(), emeralds = new ArrayList<>();

	BedPlan(int teams, Theme theme, double size, boolean bridges) {
		this.teams = Math.clamp(teams, 2, 10);
		this.theme = theme;
		this.bridges = bridges;
		middle = this.teams <= 3 ? 10 : this.teams <= 5 ? 12 : 14;
		double wide = switch (this.teams) {
			case 2, 3 -> 35;
			case 4, 5 -> 38;
			case 6 -> 41;
			case 7 -> 44;
			case 8 -> 48;
			case 9 -> 53;
			default -> 58;
		};
		ring = Math.max(wide * size, this.teams <= 3 ? 30 : wide * 0.86);
		for (int i = 0; i < this.teams; i++) {
			double angle = Math.TAU * i / this.teams;
			int x = (int) Math.round(Math.cos(angle) * ring), z = (int) Math.round(Math.sin(angle) * ring);
			bases.add(new Base(x, z, Drawn.lookIn(x, z)));
		}
		// As many as there are gaps, or one for every two teams once there are a lot of them.
		int stops = this.teams >= 6 && this.teams % 2 == 0 ? this.teams / 2 : this.teams;
		double first = Math.PI / this.teams;
		for (int i = 0; i < stops; i++) diamonds.add(spot(first + Math.TAU * i / stops, ring * (this.teams <= 3 ? 0.72 : this.teams <= 5 ? 0.82 : 0.84)));
		int gems = Math.min(4, this.teams);
		for (int i = 0; i < gems; i++) emeralds.add(spot(first + Math.TAU * i / gems, middle - 4.5));
	}

	private static int[] spot(double angle, double far) {
		return new int[] {(int) Math.round(Math.cos(angle) * far), (int) Math.round(Math.sin(angle) * far)};
	}

	/** From the middle to the edge of it all. */
	int radius() {
		return (int) Math.ceil(ring) + BACK + 5;
	}

	/** Half as wide as the island is, this far from its own middle. Outside of it, less than 0. */
	static double wide(int pz) {
		if (pz < -BACK || pz > FRONT) return -1;
		double[][] shape = {{-13, 3.6}, {-11, 6.4}, {-8, 8.2}, {-3, 9.2}, {2, 8.8}, {6, 6.6}, {9, 4.2}, {11, 2.6}};
		for (int i = 1; i < shape.length; i++) if (pz <= shape[i][0]) {
			double t = (pz - shape[i - 1][0]) / (shape[i][0] - shape[i - 1][0]);
			return shape[i - 1][1] + (shape[i][1] - shape[i - 1][1]) * t;
		}
		return -1;
	}
}
