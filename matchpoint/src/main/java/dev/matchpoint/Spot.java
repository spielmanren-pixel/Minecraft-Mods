package dev.matchpoint;

import java.util.ArrayList;
import java.util.List;

/** Somewhere in the lobby that the owner can go to right away. */
record Spot(String key, String label, String icon) {
	private static final String[] HOMES = {"Inn", "Library", "Bakery"}, SIGNS = {"red_bed", "bookshelf", "cake"};

	static List<Spot> all() {
		List<Spot> all = new ArrayList<>(List.of(new Spot("tree", "Parkour", "lily_pad"), new Spot("treenext", "Next checkpoint", "light_weighted_pressure_plate"), new Spot("sky", "Hard parkour", "ender_pearl"),
			new Spot("ring", "Pit", "iron_sword"), new Spot("dropper", "Dropper", "water_bucket"), new Spot("soccer", "Soccer", "slime_ball")));
		for (Lane lane : Lane.values()) all.add(new Spot("dock" + lane.name(), lane.label, icon(lane)));
		for (int i = 0; i < HOMES.length; i++) all.add(new Spot("home" + i, HOMES[i], SIGNS[i]));
		return all;
	}

	private static String icon(Lane lane) {
		return switch (lane) {
			case BRIDGING -> "white_wool";
			case FIREBALLS -> "fire_charge";
			case BOW -> "bow";
			case BEDS -> "red_bed";
			default -> "ladder";
		};
	}
}
