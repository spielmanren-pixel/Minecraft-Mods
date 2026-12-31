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
		RANDOM("Random", "Random islands every round."),
		BLOSSOM("Cherry blossom", "Pink trees, red gates and paper lanterns."),
		OASIS("Desert temple", "Sandstone, palms and a pyramid with gold on top."),
		FROST("Frozen peaks", "Snowy pines and a spire of ice."),
		RUINS("Jungle ruins", "Mossy stone, vines and an old temple."),
		EMBER("Ember keep", "Black stone and basalt over glowing lava."),
		ENDLESS("The end", "Pale stone, purple towers and crystals."),
		CANDY("Candy land", "Lollipops, frosting and a giant cake."),
		PUMPKIN("Pumpkin hollow", "Crooked houses, bare trees and a pumpkin as big as a house."),
		NEON("Neon city", "Dark towers with glowing edges, high above the clouds."),
		COVE("Pirate cove", "Sandy islands, plank huts and a wreck full of holes."),
		COPPER("Clockwork", "Brick, copper roofs, big gears and a clock tower."),
		OWN("Your own map", "");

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

	/** The ones to pick from. */
	public static final List<Theme> THEMES = java.util.Arrays.stream(Theme.values()).filter(t -> t != Theme.OWN).toList();
	/** The ones that come with the mod. */
	public static final List<Theme> BUILT = THEMES.stream().filter(t -> t != Theme.RANDOM).toList();

	/** Everything a team has, and where that is on an island, sideways and towards the middle. */
	enum Spot {
		FORGE(0, -9), SPAWN(0, -3), SHOP(-6, -4), UPGRADES(6, -4), CHEST(-3, -6), ENDER(3, -6), FOOT(0, 4), HEAD(0, 5);

		final int x, z;

		Spot(int x, int z) {
			this.x = x;
			this.z = z;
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

		int[] at(int px, int pz) {
			return new int[] {atX(px, pz), atZ(px, pz)};
		}
	}

	/** How far an island goes back and forth from its middle. */
	static final int BACK = 14, FRONT = 11;

	final int teams;
	final Theme theme;
	final boolean bridges;
	/** From the middle of the map to the middle of an island. */
	final double ring;
	/** How wide the island in the middle is. */
	final double middle;
	final List<Base> bases = new ArrayList<>();
	/** Where they come out of the ground, counted from the middle. */
	final List<int[]> diamonds = new ArrayList<>(), emeralds = new ArrayList<>();
	/** Read out of a map somebody built, or null. */
	final BedOwn own;

	/** On a map somebody built. */
	BedPlan(BedOwn own) {
		this.own = own;
		teams = own.teams.size();
		theme = Theme.OWN;
		bridges = false;
		ring = own.teams.stream().mapToDouble(t -> Math.hypot(t.home()[0], t.home()[2])).average().orElse(20);
		middle = ring / 3;
		diamonds.addAll(own.diamonds);
		emeralds.addAll(own.emeralds);
	}

	/** Whether the same islands would be drawn for both. */
	static boolean same(BedPlan a, BedPlan b) {
		if (a == null || b == null) return a == b;
		return a.teams == b.teams && a.theme == b.theme && a.bridges == b.bridges && a.ring == b.ring && a.middle == b.middle && (a.own == null ? null : a.own.map) == (b.own == null ? null : b.own.map);
	}

	/** Where something of a team's is, counted from the middle of the map. */
	int[] at(int team, Spot spot) {
		if (own != null) return own.teams.get(team).spots.get(spot);
		Base base = bases.get(team);
		return new int[] {base.atX(spot.x, spot.z), 0, base.atZ(spot.x, spot.z)};
	}

	/** Where someone of a team starts. */
	int[] start(int team, int who) {
		if (own != null) {
			List<int[]> all = own.teams.get(team).starts;
			return all.get(who % all.size());
		}
		Base base = bases.get(team);
		int x = who % 5 == 0 ? 0 : who % 2 == 0 ? -(who % 5) / 2 - 1 : (who % 5 + 1) / 2 + 1, z = Spot.SPAWN.z + who / 5;
		return new int[] {base.atX(x, z), 0, base.atZ(x, z)};
	}

	/** The middle of what belongs to a team. */
	int[] home(int team) {
		return own != null ? own.teams.get(team).home() : new int[] {bases.get(team).x, 0, bases.get(team).z};
	}

	/** Whether somebody may build this far from the middle. */
	boolean inside(double dx, double dz) {
		return own != null ? Math.abs(dx) <= own.map.size && Math.abs(dz) <= own.map.size : dx * dx + dz * dz <= (double) radius() * radius();
	}

	/** How much higher and lower than the middle the teams are. */
	int highest() {
		return own == null ? 0 : own.teams.stream().mapToInt(t -> t.home()[1]).max().orElse(0);
	}

	int lowest() {
		return own == null ? 0 : Math.min(0, own.teams.stream().mapToInt(t -> t.home()[1]).min().orElse(0));
	}

	BedPlan(int teams, Theme theme, double size, boolean bridges) {
		own = null;
		this.teams = Math.clamp(teams, 2, 10);
		this.theme = theme;
		this.bridges = bridges;
		middle = this.teams <= 3 ? 12 : this.teams <= 5 ? 14 : 16;
		double wide = switch (this.teams) {
			case 2, 3 -> 37;
			case 4 -> 40;
			case 5 -> 42;
			case 6 -> 45;
			case 7 -> 48;
			case 8 -> 53;
			case 9 -> 56;
			default -> 60;
		};
		ring = Math.max(wide * size, this.teams <= 3 ? 32 : wide * 0.91);
		for (int i = 0; i < this.teams; i++) {
			double angle = Math.TAU * i / this.teams;
			int x = (int) Math.round(Math.cos(angle) * ring), z = (int) Math.round(Math.sin(angle) * ring);
			bases.add(new Base(x, z, Drawn.lookIn(x, z)));
		}
		// As many as there are gaps, or one for every two teams once there are a lot of them.
		int stops = this.teams >= 6 && this.teams % 2 == 0 ? this.teams / 2 : this.teams;
		double first = Math.PI / this.teams;
		for (int i = 0; i < stops; i++) diamonds.add(spot(first + Math.TAU * i / stops, ring * (this.teams <= 3 ? 0.72 : this.teams <= 5 ? 0.76 : 0.71)));
		int gems = Math.min(4, this.teams);
		for (int i = 0; i < gems; i++) emeralds.add(spot(first + Math.TAU * i / gems, middle - 4.5));
	}

	private static int[] spot(double angle, double far) {
		return new int[] {(int) Math.round(Math.cos(angle) * far), 0, (int) Math.round(Math.sin(angle) * far)};
	}

	/** From the middle to the edge of it all. */
	int radius() {
		return own != null ? own.map.size : (int) Math.ceil(ring) + BACK + 5;
	}

	/** Half as wide as the island is, this far from its own middle. Outside of it, less than 0. */
	static double wide(int pz) {
		if (pz < -BACK || pz > FRONT) return -1;
		double[][] shape = {{-14, 5.4}, {-12, 8}, {-8, 9.8}, {-3, 10.6}, {2, 10}, {6, 7.8}, {9, 5}, {11, 3.2}};
		for (int i = 1; i < shape.length; i++) if (pz <= shape[i][0]) {
			double t = (pz - shape[i - 1][0]) / (shape[i][0] - shape[i - 1][0]);
			return shape[i - 1][1] + (shape[i][1] - shape[i - 1][1]) * t;
		}
		return -1;
	}
}
