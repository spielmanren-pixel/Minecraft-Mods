package dev.matchpoint;

import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** The pictures of the maps that come with the mod. It paints them itself, so none of them have to be in its file. */
public final class Pictures {
	public static final int WIDE = 512, HIGH = 320;
	/**
	 * What's on them: the name, how big the map is, for how many players, how far out they start, the time of day, where
	 * the eye is and what it looks at, how wide it sees, and the colors of grass, leaves, water and the sky.
	 */
	private static final Map<String, String[]> SCENES = new LinkedHashMap<>();

	static {
		"""
		colosseum 40 6 0.65 6000 27,24,33,0,1,-2 55 79C05A,59AE30,3F76E4
		frozen_lake 40 6 0.7 6000 24,17,32,-3,5,-2 52 80B497,60A17B,3D57D6
		sky_islands 40 6 0.8 1500 32,24,34,0,2,-2 54 B6DB61,B6DB61,5DB7EF
		jungle 40 6 0.7 6000 25,21,32,-2,4,-3 55 59C93C,30BB0B,3F76E4
		maze 40 6 0.7 6000 30,28,36,0,-1,-2 52 79C05A,59AE30,3F76E4
		canyon 40 6 0.75 6000 28,22,32,-3,2,-4 55 90814D,9E814D,3F76E4
		town 40 6 0.75 6000 28,24,34,0,3,0 55 79C05A,59AE30,3F76E4
		volcano 40 6 0.8 11000 -34,34,40,0,3,0 48 8EB971,71A74D,43D5EE
		cherry_grove 40 6 0.72 1500 -30,24,34,0,5,0 52 B6DB61,B6DB61,5DB7EF
		desert 40 6 0.75 11000 -32,22,34,0,3,0 52 8EB971,71A74D,45ADF2
		castle 40 6 0.82 11000 30,20,44,-2,7,-2 52 79C05A,59AE30,3F76E4
		harbor 40 6 0.78 11000 30,22,34,-1,4,-3 55 8EB971,71A74D,43D5EE
		rooftops 40 6 0.75 13000 28,24,34,0,3,0 55 91BD59,77AB2F,3F76E4
		giants_room 40 6 0.75 6000 29,24,34,0,3,0 55 91BD59,77AB2F,3F76E4
		winter_village 40 6 0.8 12300 25,19,33,0,5,-1 52 80B497,60A17B,3D57D6
		haunted_manor 40 6 0.8 12300 22,14,34,-2,6,0 52 778272,878D76,76889D
		stage 14 2 .7 6000 24,13,30,0,2,-2 50 79C05A,59AE30,3F76E4
		ring 9 2 .7 6000 14,11,17,-3,1,-6 62 79C05A,59AE30,3F76E4
		snow_tower 12 2 .7 6000 0,27,42,0,-4,-3 50 79C05A,59AE30,3F76E4
		plots 24 4 .7 6000 -26,20,32,0,0,-3 55 79C05A,59AE30,3F76E4
		stadium 24 2 .7 6000 34,16,1,-4,-1,0 60 79C05A,59AE30,3F76E4
		anvil_yard 9 2 .7 6000 27,22,8,0,1,-2 58 79C05A,59AE30,3F76E4
		glass_bridge 30 6 .7 18000 31,5,0,0,1,0 66 79C05A,59AE30,3F76E4
		bridge_isles 38 2 .7 6000 -30,14,26,4,-2,-8 60 79C05A,59AE30,3F76E4
		sky_ring 38 8 .7 6000 30,20,32,0,-1,-3 58 79C05A,59AE30,3F76E4
		bed_blossom 14 4 0 1500 44,29,44,0,1.5,0 50 B6DB61,B6DB61,5DB7EF
		bed_candy 14 4 0 1500 44,29,44,0,1.5,0 50 B6DB61,B6DB61,5DB7EF
		bed_ember 14 4 0 13000 44,29,44,0,1.5,0 50 BFB755,AEA42A,905957,200808,330303
		bed_endless 14 4 0 18000 44,29,44,0,1.5,0 50 8EB971,71A74D,3F76E4,000000,000000
		bed_frost 14 4 0 6000 44,29,44,0,1.5,0 50 80B497,60A17B,3D57D6
		bed_oasis 14 4 0 11000 44,29,44,0,1.5,0 50 8EB971,71A74D,45ADF2
		bed_ruins 14 4 0 6000 44,29,44,0,1.5,0 50 59C93C,30BB0B,3F76E4
		bed_pumpkin 14 4 0 12600 44,29,44,0,1.5,0 50 778272,878D76,76889D
		bed_neon 14 4 0 13000 44,29,44,0,1.5,0 50 79C05A,59AE30,3F76E4
		bed_cove 14 4 0 6000 44,29,44,0,1.5,0 50 8EB971,71A74D,3F76E4
		bed_copper 14 4 0 6000 44,29,44,0,1.5,0 50 79C05A,59AE30,3F76E4
		""".lines().map(line -> line.split(" ")).forEach(scene -> SCENES.put(scene[0], scene));
	}

	private Pictures() {
	}

	public static Collection<String> names() {
		return SCENES.keySet();
	}

	/** One of them, as a file. That takes about half a second. */
	public static byte[] paint(String name) {
		String[] scene = SCENES.get(name);
		double[] eye = Arrays.stream(scene[5].split(",")).mapToDouble(Double::parseDouble).toArray();
		int[] tint = Arrays.stream(scene[7].split(",")).mapToInt(c -> Integer.parseInt(c, 16)).toArray();
		int[] seen = new Painter(blocks(scene), Double.parseDouble(scene[4]), tint).paint(WIDE, HIGH, eye, Double.parseDouble(scene[6]), 2);
		for (int i = 0; i < seen.length; i++) seen[i] |= 0xFF000000;
		return Png.of(seen, WIDE, HIGH);
	}

	private static Map<Long, String> blocks(String[] scene) {
		int size = Integer.parseInt(scene[1]), players = Integer.parseInt(scene[2]);
		String name = scene[0].toUpperCase(Locale.ROOT);
		if (name.startsWith("BED_")) {
			BedPlan plan = new BedPlan(players, BedPlan.Theme.valueOf(name.substring(4)), 1, false);
			Sketch sketch = new Sketch((int) plan.ring + size, players, plan.ring, 7);
			BedMaps.draw(sketch, plan);
			return sketch.finish();
		}
		Sketch sketch = new Sketch(size, players, size * Double.parseDouble(scene[3]), 7);
		if (ArenaMap.valueOf(name).special()) {
			sketch.ownStarts = PartyMaps.starts(name, players);
			PartyMaps.draw(name, sketch, name.endsWith("TOWER") ? 3 : 1);
		} else Maps.draw(name, sketch);
		return sketch.finish();
	}
}
