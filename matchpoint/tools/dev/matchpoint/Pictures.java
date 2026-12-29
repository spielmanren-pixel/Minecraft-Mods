package dev.matchpoint;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;

/**
 * Makes the picture of every map that the menu shows. It draws the map with the same code as the game does, then looks
 * at it from above with a sun in the sky. It needs no Minecraft, only the drawing classes:
 *
 * <pre>
 * cd matchpoint
 * mkdir -p build/pictures
 * javac -d build/pictures -sourcepath tools:src/main/java tools/dev/matchpoint/Pictures.java
 * java -cp build/pictures dev.matchpoint.Pictures src/client/resources/assets/matchpoint/textures/maps
 * </pre>
 *
 * Run it again after changing how a map looks.
 */
public final class Pictures {
	/** Twice as big with -Dbig=2, for a closer look. */
	private static final int BIG = Integer.getInteger("big", 1), WIDTH = 256 * BIG, HEIGHT = 160 * BIG, SMOOTH = 3;
	private static final int RADIUS = 40, PLAYERS = 6;
	/** Where the light comes from. */
	private static final double[] SUN = unit(0.45, 0.8, 0.25);

	private static final Map<String, Integer> COLORS = new HashMap<>();
	private static final Set<String> UNKNOWN = new TreeSet<>();

	private static void color(int rgb, String... names) {
		for (String name : names) COLORS.put(name, rgb);
	}

	static {
		// The dyes, for each thing that comes in every color.
		String[] dyes = {"white", "light_gray", "gray", "black", "brown", "red", "orange", "yellow", "lime", "green", "cyan", "light_blue", "blue", "purple", "magenta", "pink"};
		int[] wool = {0xEAEDED, 0x8E8E87, 0x3F4448, 0x15151A, 0x734829, 0xA12823, 0xF17614, 0xF9C628, 0x70B91A, 0x556E1C, 0x158A91, 0x3AAFD9, 0x353A9E, 0x7A2AAD, 0xBE45B4, 0xED8DAC};
		int[] concrete = {0xCFD5D6, 0x7D7D73, 0x373A3E, 0x080A0F, 0x603C20, 0x8E2121, 0xE06101, 0xF1AF15, 0x5EA919, 0x495B24, 0x157788, 0x2489C7, 0x2D2F8F, 0x64209C, 0xA9309F, 0xD6658F};
		int[] terracotta = {0xD1B2A1, 0x876B62, 0x3A2A24, 0x251610, 0x4D3323, 0x8F3D2F, 0xA25426, 0xBA8523, 0x677535, 0x4C532A, 0x575B5B, 0x716D8A, 0x4A3C5B, 0x764656, 0x95586D, 0xA24E4F};
		for (int i = 0; i < dyes.length; i++) {
			color(wool[i], dyes[i] + "_wool", dyes[i] + "_carpet", dyes[i] + "_bed", dyes[i] + "_banner", dyes[i] + "_wall_banner", dyes[i] + "_candle", dyes[i] + "_stained_glass");
			color(concrete[i], dyes[i] + "_concrete");
			color(terracotta[i], dyes[i] + "_terracotta");
		}
		color(0x7E7E7E, "stone", "observer", "furnace", "blast_furnace", "grindstone", "cauldron", "lava_cauldron", "brewing_stand");
		color(0x7A7A7A, "stone_bricks", "cracked_stone_bricks", "chiseled_stone_bricks");
		color(0x737969, "mossy_stone_bricks");
		color(0x6E775E, "mossy_cobblestone");
		color(0x80807F, "cobblestone");
		color(0x9E9E9E, "smooth_stone");
		color(0x888988, "andesite", "polished_andesite");
		color(0xBDBDBD, "diorite");
		color(0x6D6E67, "tuff");
		color(0x847F7F, "gravel");
		color(0xA0A6B3, "clay");
		color(0xE0E1DD, "calcite", "bone_block");
		color(0x515153, "deepslate", "cobbled_deepslate", "polished_deepslate", "chiseled_deepslate");
		color(0x474747, "deepslate_bricks", "cracked_deepslate_bricks", "deepslate_tiles", "cracked_deepslate_tiles", "deepslate_tile");
		color(0x4A4A4F, "basalt", "polished_basalt", "smooth_basalt");
		color(0x2B2529, "blackstone", "polished_blackstone", "chiseled_polished_blackstone", "polished_blackstone_bricks", "cracked_polished_blackstone_bricks", "polished_blackstone_brick");
		color(0x3A2C28, "gilded_blackstone");
		color(0x110C1A, "obsidian");
		color(0x2C1050, "crying_obsidian");
		color(0x966253, "bricks", "brick", "flower_pot", "decorated_pot");
		color(0x2D171B, "nether_bricks", "nether_brick", "cracked_nether_bricks", "chiseled_nether_bricks");
		color(0x460709, "red_nether_bricks", "red_nether_brick");
		color(0x632727, "netherrack");
		color(0x741010, "nether_wart_block");
		color(0x167B7D, "warped_wart_block", "warped_fungus", "warped_roots", "nether_sprouts");
		color(0x832020, "crimson_nylium");
		color(0x65314A, "crimson", "crimson_stem", "crimson_planks");
		color(0x986043, "terracotta");
		color(0xDBCFA3, "sand", "sandstone", "suspicious_sand");
		color(0xE0D6AA, "smooth_sandstone", "cut_sandstone", "chiseled_sandstone");
		color(0xBE6721, "red_sand");
		color(0xB6611D, "red_sandstone", "smooth_red_sandstone", "cut_red_sandstone", "chiseled_red_sandstone");
		color(0xECE6DF, "smooth_quartz", "quartz", "quartz_pillar", "chiseled_quartz_block");
		color(0x639C97, "prismarine", "prismarine_bricks", "prismarine_brick");
		color(0x335B4B, "dark_prismarine");
		color(0xACC7BE, "sea_lantern");
		color(0x866043, "dirt");
		color(0x77553B, "coarse_dirt");
		color(0x90674C, "rooted_dirt");
		color(0x5B3F18, "podzol");
		color(0x94793F, "dirt_path");
		color(0x51301A, "farmland");
		color(0x6F6265, "mycelium");
		color(0x3C393D, "mud");
		color(0x8E6A4F, "packed_mud");
		color(0x443A30, "muddy_mangrove_roots", "mangrove_roots");
		color(0x866B5C, "dripstone_block", "pointed_dripstone");
		color(0x77A146, "grass_block", "short_grass", "tall_grass", "fern", "large_fern", "vine", "sugar_cane", "seagrass", "kelp", "kelp_plant", "hanging_roots");
		color(0x596E2D, "moss_block", "moss_carpet", "azalea", "flowering_azalea", "big_dripleaf", "lily_pad", "cave_vines", "mangrove_propagule", "firefly_bush");
		color(0xF9FEFE, "snow", "snow_block");
		color(0x91B7FD, "ice");
		color(0x8DB4FA, "packed_ice");
		color(0x74A8FD, "blue_ice");
		color(0x9A6E4D, "jungle_log", "jungle_wood");
		color(0x554419, "jungle");
		color(0xA07351, "jungle_planks", "stripped_jungle_log");
		color(0x6D5532, "oak_log", "oak_wood");
		color(0xA2834F, "oak_planks", "oak", "stripped_oak_log", "ladder", "chest", "barrel", "composter", "crafting_table", "loom", "lectern", "cartography_table", "bookshelf", "chiseled_bookshelf", "daylight_detector", "rail");
		color(0x3B2612, "spruce_log", "spruce_wood");
		color(0x735531, "spruce_planks", "spruce", "stripped_spruce_log", "stripped_spruce_wood", "campfire", "smithing_table");
		color(0xD8D7D2, "birch_log", "birch_wood");
		color(0xC0AF79, "birch_planks", "birch", "stripped_birch_log");
		color(0x3C2F1A, "dark_oak_log", "dark_oak_wood");
		color(0x432B14, "dark_oak_planks", "dark_oak", "stripped_dark_oak_log");
		color(0x676157, "acacia_log", "acacia_wood");
		color(0x54433A, "mangrove_log", "mangrove_wood");
		color(0x763631, "mangrove_planks", "mangrove", "stripped_mangrove_log");
		color(0x37212C, "cherry_log", "cherry_wood");
		color(0xE8E3DC, "pale_oak_log", "pale_oak_wood");
		color(0x5E912C, "bamboo_block", "bamboo");
		color(0xC1AD50, "bamboo_planks", "bamboo_mosaic", "bamboo_slab");
		color(0x4F7F2A, "oak_leaves");
		color(0x3E7A2A, "jungle_leaves");
		color(0x3F5F40, "spruce_leaves");
		color(0x65813F, "birch_leaves");
		color(0x4B6B26, "mangrove_leaves");
		color(0x5F7A32, "flowering_azalea_leaves");
		color(0xE8AFCB, "cherry_leaves", "pink_petals", "pink_tulip", "peony", "lilac", "allium", "potted_allium");
		color(0xCB2E2C, "poppy", "potted_poppy", "red_tulip", "potted_red_tulip", "rose_bush", "red_mushroom", "tnt", "redstone_block", "target");
		color(0xF5D53A, "dandelion", "cactus_flower");
		color(0xE8E8E8, "oxeye_daisy", "potted_oxeye_daisy", "cobweb", "cake", "skeleton_skull");
		color(0x4A6FE0, "cornflower", "blue_orchid");
		color(0xC82F2D, "red_mushroom_block");
		color(0x957051, "brown_mushroom_block", "brown_mushroom");
		color(0xCBC4B9, "mushroom_stem");
		color(0x557F2B, "cactus");
		color(0xA5862D, "hay_block", "wheat", "bee_nest");
		color(0x9C8A5A, "short_dry_grass", "tall_dry_grass", "dead_bush");
		color(0xC57618, "pumpkin", "carved_pumpkin", "carrots");
		color(0x6F901E, "melon", "beetroots", "cocoa");
		color(0x6FC05B, "slime_block");
		color(0x32382A, "dried_kelp_block");
		color(0xA9C14A, "sea_pickle", "wet_sponge");
		color(0x8661BF, "amethyst_block", "budding_amethyst", "amethyst_cluster", "large_amethyst_bud", "medium_amethyst_bud");
		color(0x3157CE, "tube_coral_block", "tube_coral_fan");
		color(0xCF5B9F, "brain_coral_block", "brain_coral_fan");
		color(0xA51AA2, "bubble_coral_block", "bubble_coral_fan");
		color(0xA3232E, "fire_coral_block", "fire_coral_fan");
		color(0xD8C842, "horn_coral_block", "horn_coral_fan");
		color(0xF6D03D, "gold_block", "raw_gold_block", "bell", "beacon", "conduit");
		color(0xDCDCDC, "iron_block", "iron", "iron_bars", "iron_chain", "lightning_rod", "anvil");
		color(0x2ACB57, "emerald_block");
		color(0xC06B4F, "waxed_copper_block");
		color(0x52A284, "waxed_oxidized_copper", "waxed_oxidized_cut_copper");
		color(0x6C996E, "waxed_weathered_cut_copper");
		color(0x3A3A3A, "coal_ore", "wither_skeleton_skull");
		color(0xC4DDE0, "glass", "glass_pane");
		color(0x62EDE4, "diamond_block");
		color(0x14202A, "ender_chest");
		color(0xE2B3AC, "cherry_planks", "cherry", "stripped_cherry_wood");
		color(0xA85A32, "acacia");
		color(0xDCDE9E, "end_stone", "end_stone_bricks");
		color(0xA97DA9, "purpur_block", "purpur_pillar", "purpur", "chorus_flower", "chorus_plant");
		color(0xE8E4DC, "end_rod");
		color(0xF08A24, "fire");
		// These shine.
		color(0xFFC873, "glowstone", "shroomlight", "lantern", "wall_torch", "ochre_froglight");
		color(0xF5EFF0, "pearlescent_froglight");
		color(0xE5F4E4, "verdant_froglight");
		color(0x7FE4EA, "soul_lantern");
		color(0xE8762A, "lava");
		color(0x9A4A20, "magma_block");
		color(0x3A66D8, "water");
	}

	private static final Set<String> SHINES = Set.of("glowstone", "shroomlight", "lantern", "wall_torch", "ochre_froglight", "pearlescent_froglight", "verdant_froglight", "soul_lantern", "lava", "sea_lantern", "magma_block", "end_rod", "fire");

	/** One kind of block: its color, how much light it lets through, and the boxes it's made of. */
	private record Kind(int color, double solid, boolean shines, boolean rough, double[][] boxes) {
	}

	private static final double[][] CUBE = {{0, 0, 0, 1, 1, 1}};

	private static String material(String name) {
		if (COLORS.containsKey(name)) return name;
		for (String shape : new String[] {"_stairs", "_slab", "_wall", "_fence", "_trapdoor", "_door", "_pressure_plate", "_button"}) {
			if (!name.endsWith(shape)) continue;
			String base = name.substring(0, name.length() - shape.length());
			for (String full : new String[] {base, base + "s", base + "_planks", base + "_block"}) if (COLORS.containsKey(full)) return full;
		}
		UNKNOWN.add(name);
		return "stone";
	}

	private static Kind kind(String block) {
		String name = Sketch.name(block);
		if (name.equals("air") || name.equals("barrier") || name.equals("light")) return null;
		String material = material(name);
		double solid = name.equals("water") ? 0.62 : name.contains("glass") ? 0.45 : name.equals("ice") ? 0.85 : name.equals("cobweb") ? 0.4 : 1;
		boolean top = block.contains("half=top") || block.contains("type=top");
		double[][] boxes = CUBE;
		if (name.endsWith("_slab") && !block.contains("type=double")) boxes = new double[][] {top ? new double[] {0, 0.5, 0, 1, 1, 1} : new double[] {0, 0, 0, 1, 0.5, 1}};
		else if (name.endsWith("_stairs")) {
			double[] flat = top ? new double[] {0, 0.5, 0, 1, 1, 1} : new double[] {0, 0, 0, 1, 0.5, 1};
			double[] step = block.contains("facing=east") ? new double[] {0.5, 0, 0, 1, 1, 1} : block.contains("facing=west") ? new double[] {0, 0, 0, 0.5, 1, 1}
				: block.contains("facing=south") ? new double[] {0, 0, 0.5, 1, 1, 1} : new double[] {0, 0, 0, 1, 1, 0.5};
			boxes = new double[][] {flat, step};
		} else if (name.endsWith("_carpet") || name.equals("pink_petals") || name.equals("lily_pad") || name.equals("rail") || name.endsWith("_pressure_plate") || name.equals("snow")) boxes = new double[][] {{0, 0, 0, 1, 0.1, 1}};
		else if (name.endsWith("_trapdoor")) boxes = new double[][] {top ? new double[] {0, 0.8, 0, 1, 1, 1} : new double[] {0, 0, 0, 1, 0.2, 1}};
		else if (name.endsWith("_fence") || name.equals("iron_bars") || name.equals("glass_pane")) {
			java.util.List<double[]> parts = new java.util.ArrayList<>();
			parts.add(new double[] {0.37, 0, 0.37, 0.63, 1, 0.63});
			if (block.contains("east=true")) parts.add(new double[] {0.6, 0.35, 0.42, 1, 0.95, 0.58});
			if (block.contains("west=true")) parts.add(new double[] {0, 0.35, 0.42, 0.4, 0.95, 0.58});
			if (block.contains("south=true")) parts.add(new double[] {0.42, 0.35, 0.6, 0.58, 0.95, 1});
			if (block.contains("north=true")) parts.add(new double[] {0.42, 0.35, 0, 0.58, 0.95, 0.4});
			boxes = parts.toArray(double[][]::new);
		} else if (name.endsWith("_wall")) boxes = new double[][] {{0.2, 0, 0.2, 0.8, 1, 0.8}};
		else if (name.endsWith("_bed")) boxes = new double[][] {{0, 0, 0, 1, 0.56, 1}};
		else if (name.endsWith("chain") || name.endsWith("torch") || name.equals("lightning_rod") || name.equals("end_rod") || name.equals("bamboo") || name.equals("sugar_cane") || name.endsWith("_candle")) boxes = new double[][] {{0.38, 0, 0.38, 0.62, 1, 0.62}};
		else if (name.endsWith("lantern") && !name.startsWith("sea")) boxes = new double[][] {{0.28, 0, 0.28, 0.72, 0.6, 0.72}};
		else if (name.contains("grass") && !name.equals("grass_block") || name.contains("fern") || name.contains("tulip") || name.contains("roots") && !name.contains("mangrove") || name.contains("sprouts") || name.contains("pot") || name.endsWith("_fan") || name.endsWith("bud")
			|| name.endsWith("cluster") || name.equals("poppy") || name.equals("dandelion") || name.equals("allium") || name.equals("cornflower") || name.equals("blue_orchid") || name.equals("oxeye_daisy") || name.endsWith("_mushroom") || name.equals("dead_bush") || name.endsWith("bush")
			|| name.equals("lilac") || name.equals("peony") || name.startsWith("kelp") || name.equals("sea_pickle") || name.equals("pointed_dripstone") || name.endsWith("fungus") || name.endsWith("propagule") || name.endsWith("skull")) boxes = new double[][] {{0.25, 0, 0.25, 0.75, 0.8, 0.75}};
		else if (name.equals("ladder") || name.equals("vine") || name.endsWith("_wall_banner") || name.endsWith("_door") || name.endsWith("_button")) {
			boxes = new double[][] {block.contains("facing=east") || block.contains("west=true") ? new double[] {0, 0, 0, 0.15, 1, 1} : block.contains("facing=west") || block.contains("east=true") ? new double[] {0.85, 0, 0, 1, 1, 1}
				: block.contains("facing=south") || block.contains("north=true") ? new double[] {0, 0, 0, 1, 1, 0.15} : new double[] {0, 0, 0.85, 1, 1, 1}};
		} else if (name.equals("water") || name.equals("lava")) boxes = new double[][] {{0, 0, 0, 1, 0.9, 1}};
		else if (name.equals("cactus")) boxes = new double[][] {{0.07, 0, 0.07, 0.93, 1, 0.93}};
		return new Kind(COLORS.get(material), solid, SHINES.contains(material), !name.contains("concrete") && !name.contains("glass") && !name.equals("water") && !name.startsWith("smooth_"), boxes);
	}

	public static void main(String[] args) throws Exception {
		File folder = new File(args[0]);
		folder.mkdirs();
		String[] maps = args.length > 1 ? java.util.Arrays.copyOfRange(args, 1, args.length) : ArenaNames.ALL;
		for (String map : maps) {
			Sketch sketch;
			if (map.startsWith("BED_")) {
				// Bed Wars islands, with four teams.
				BedPlan plan = new BedPlan(Integer.getInteger("teams", 4), BedPlan.Theme.valueOf(map.substring(4)), 1, true);
				sketch = new Sketch((int) plan.ring + 14, plan.teams, plan.ring, 7);
				BedMaps.draw(sketch, plan);
			} else {
				sketch = new Sketch(RADIUS, PLAYERS, RADIUS * 0.75, 7);
				Maps.draw(map, sketch);
			}
			ImageIO.write(new Pictures(sketch.finish(), map).picture(), "png", new File(folder, map.toLowerCase(java.util.Locale.ROOT) + ".png"));
			System.out.println(map);
		}
		if (!UNKNOWN.isEmpty()) System.out.println("No color yet for " + UNKNOWN);
	}

	private final Kind[][][] world;
	private final int low, tall, size;
	private final String map;
	/** Which way each pixel looks, and right and up on the picture. */
	private final double[] view, right, up;
	private final double zoom;

	private Pictures(Map<Long, String> plan, String map) {
		this.map = map;
		int far = 0, low = 0, high = 0;
		for (long key : plan.keySet()) {
			far = Math.max(far, Math.max(Math.abs(Sketch.x(key)), Math.abs(Sketch.z(key))));
			low = Math.min(low, Sketch.y(key));
			high = Math.max(high, Sketch.y(key));
		}
		this.low = low;
		tall = high - low + 1;
		size = far * 2 + 1;
		world = new Kind[size][tall][size];
		Map<String, Kind> kinds = new HashMap<>();
		plan.forEach((key, block) -> world[Sketch.x(key) + size / 2][Sketch.y(key) - this.low][Sketch.z(key) + size / 2] = kinds.computeIfAbsent(block, Pictures::kind));
		// Places inside a hole are looked at from higher up.
		double pitch = Math.toRadians(map.equals("CRYSTAL_CAVERN") ? 62 : map.equals("MAZE") || map.equals("GIANTS_ROOM") || map.startsWith("BED_") ? 48 : 38), yaw = Math.toRadians(35);
		view = unit(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), -Math.cos(yaw) * Math.cos(pitch));
		right = unit(Math.cos(yaw), 0, -Math.sin(yaw));
		up = new double[] {right[1] * view[2] - right[2] * view[1], right[2] * view[0] - right[0] * view[2], right[0] * view[1] - right[1] * view[0]};
		if (up[1] < 0) for (int i = 0; i < 3; i++) up[i] = -up[i];
		// As close as it gets with everything in view.
		zoom = (map.startsWith("BED_") ? 124 : RADIUS * 2 + 18) / (double) WIDTH;
	}

	private BufferedImage picture() {
		double[][][] light = new double[HEIGHT * SMOOTH][WIDTH * SMOOTH][];
		double middle = Math.min(8, Sketch.CEILING) / 3.0;
		IntStream.range(0, HEIGHT * SMOOTH).parallel().forEach(py -> {
			for (int px = 0; px < WIDTH * SMOOTH; px++) {
				double a = ((px + 0.5) / SMOOTH - WIDTH / 2.0) * zoom, b = (HEIGHT / 2.0 - (py + 0.5) / SMOOTH) * zoom;
				double[] from = new double[3];
				double[] look = {0, middle, 0};
				for (int i = 0; i < 3; i++) from[i] = look[i] + right[i] * a + up[i] * b - view[i] * 200;
				light[py][px] = shade(from, view);
			}
		});
		BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < HEIGHT; y++) for (int x = 0; x < WIDTH; x++) {
			double[] sum = new double[4];
			for (int i = 0; i < SMOOTH; i++) for (int j = 0; j < SMOOTH; j++) {
				double[] c = light[y * SMOOTH + i][x * SMOOTH + j];
				for (int k = 0; k < 3; k++) sum[k] += c[k] * c[3];
				sum[3] += c[3];
			}
			int alpha = (int) Math.round(sum[3] * 255 / (SMOOTH * SMOOTH)), rgb = 0;
			if (sum[3] > 0) for (int k = 0; k < 3; k++) rgb = rgb << 8 | (int) Math.max(0, Math.min(255, sum[k] / sum[3]));
			image.setRGB(x, y, alpha << 24 | rgb);
		}
		return image;
	}

	/** What a ray hits: how far, which side of which block. */
	private record Hit(double far, int side, int x, int y, int z, Kind kind) {
	}

	private Kind at(int x, int y, int z) {
		return x < 0 || y < 0 || z < 0 || x >= size || y >= tall || z >= size ? null : world[x][y][z];
	}

	/** The first thing along a ray that isn't the kind it's already in. */
	private Hit hit(double[] from, double[] way, Kind inside, double limit) {
		// Into the box around the map first.
		double[] p = {from[0] + size / 2 + 0.5, from[1] - low, from[2] + size / 2 + 0.5};
		double enter = 0, leave = limit;
		double[] ends = {size, tall, size};
		for (int i = 0; i < 3; i++) {
			if (Math.abs(way[i]) < 1e-9) {
				if (p[i] < 0 || p[i] > ends[i]) return null;
				continue;
			}
			double t0 = -p[i] / way[i], t1 = (ends[i] - p[i]) / way[i];
			enter = Math.max(enter, Math.min(t0, t1));
			leave = Math.min(leave, Math.max(t0, t1));
		}
		if (enter >= leave) return null;
		double t = enter + 1e-6;
		int[] cell = new int[3];
		int[] step = new int[3];
		double[] next = new double[3], each = new double[3];
		for (int i = 0; i < 3; i++) {
			double at = p[i] + way[i] * t;
			cell[i] = (int) Math.floor(at);
			step[i] = way[i] > 0 ? 1 : -1;
			each[i] = Math.abs(way[i]) < 1e-9 ? 1e9 : Math.abs(1 / way[i]);
			next[i] = Math.abs(way[i]) < 1e-9 ? 1e9 : t + ((way[i] > 0 ? cell[i] + 1 - at : at - cell[i]) * each[i]);
		}
		while (t < leave) {
			Kind kind = at(cell[0], cell[1], cell[2]);
			if (kind != null && kind != inside) {
				double best = 1e9;
				int side = 0;
				for (double[] box : kind.boxes) {
					double in = -1e9, out = 1e9;
					int where = 0;
					for (int i = 0; i < 3 && in <= out; i++) {
						double lo = cell[i] + box[i], hi = cell[i] + box[i + 3];
						if (Math.abs(way[i]) < 1e-9) {
							if (p[i] < lo || p[i] > hi) out = -1e9;
							continue;
						}
						double t0 = (lo - p[i]) / way[i], t1 = (hi - p[i]) / way[i];
						if (Math.min(t0, t1) > in) {
							in = Math.min(t0, t1);
							where = i;
						}
						out = Math.min(out, Math.max(t0, t1));
					}
					if (in <= out && out > 1e-6 && in < best) {
						best = Math.max(in, 0);
						side = where;
					}
				}
				if (best < 1e9 && best < limit) return new Hit(best, side, cell[0], cell[1], cell[2], kind);
			}
			int i = next[0] < next[1] ? next[0] < next[2] ? 0 : 2 : next[1] < next[2] ? 1 : 2;
			t = next[i];
			next[i] += each[i];
			cell[i] += step[i];
		}
		return null;
	}

	private double[] shade(double[] from, double[] way) {
		double[] color = new double[4];
		double left = 1;
		Kind inside = null;
		double[] at = from.clone();
		for (int depth = 0; depth < 6 && left > 0.04; depth++) {
			Hit hit = hit(at, way, inside, 600);
			if (hit == null) break;
			double[] spot = new double[3];
			for (int i = 0; i < 3; i++) spot[i] = at[i] + way[i] * hit.far;
			double[] c = light(hit, spot, way);
			for (int k = 0; k < 3; k++) color[k] += c[k] * left * hit.kind.solid;
			left *= 1 - hit.kind.solid;
			inside = hit.kind.solid < 1 ? hit.kind : null;
			at = spot;
			for (int i = 0; i < 3; i++) at[i] += way[i] * 1e-4;
		}
		double alpha = 1 - left;
		if (left <= 0.04) alpha = 1;
		if (alpha > 0) for (int k = 0; k < 3; k++) color[k] /= 1 - left;
		color[3] = alpha;
		return color;
	}

	private double[] light(Hit hit, double[] spot, double[] way) {
		double[] normal = new double[3];
		normal[hit.side] = way[hit.side] > 0 ? -1 : 1;
		int rgb = hit.kind.color;
		// A little unevenness, the way blocks have pixels.
		double grain = 1;
		if (hit.kind.rough) {
			int u = (int) Math.floor((hit.side == 0 ? spot[2] : spot[0]) * 4 + 4000.5 * 4), v = (int) Math.floor((hit.side == 1 ? spot[2] : spot[1]) * 4 + 4000.5 * 4);
			grain = 0.93 + 0.14 * noise(u, v, hit.side * 7 + hit.x + hit.y * 31 + hit.z * 57);
		}
		double bright;
		if (hit.kind.shines) bright = 1.12;
		else {
			double facing = Math.max(0, normal[0] * SUN[0] + normal[1] * SUN[1] + normal[2] * SUN[2]);
			double[] off = {spot[0] + normal[0] * 1e-3, spot[1] + normal[1] * 1e-3, spot[2] + normal[2] * 1e-3};
			double sun = 1;
			if (facing > 0) {
				double[] at = off;
				Kind inside = null;
				for (int i = 0; i < 4 && sun > 0.05; i++) {
					Hit shadow = hit(at, SUN, inside, 90);
					if (shadow == null) break;
					sun *= 1 - shadow.kind.solid * 0.95;
					inside = shadow.kind;
					double[] on = new double[3];
					for (int k = 0; k < 3; k++) on[k] = at[k] + SUN[k] * (shadow.far + 1e-3);
					at = on;
				}
			}
			// Corners get less of the sky.
			double open = 0;
			for (double[] sky : SKY) {
				double[] to = turn(sky, normal);
				if (hit(off, to, null, 7) == null) open += 1.0 / SKY.length;
			}
			bright = 0.2 + 0.36 * open * (0.75 + 0.25 * normal[1]) + 0.78 * facing * sun;
		}
		double depth = Math.max(0, -3 - spot[1]) * 0.012;
		bright *= grain * (1 - Math.min(0.45, depth));
		return new double[] {(rgb >> 16 & 255) * bright, (rgb >> 8 & 255) * bright, (rgb & 255) * Math.min(1.2, bright * 1.03)};
	}

	private static final double[][] SKY = {unit(0, 1, 0), unit(0.8, 0.6, 0), unit(-0.8, 0.6, 0.1), unit(0.1, 0.6, 0.8), unit(-0.1, 0.6, -0.8), unit(0.5, 0.8, -0.5), unit(-0.5, 0.8, 0.5)};

	/** A direction in the half that a side looks at. */
	private static double[] turn(double[] way, double[] normal) {
		if (normal[1] != 0) return new double[] {way[0], way[1] * normal[1], way[2]};
		if (normal[0] != 0) return new double[] {way[1] * normal[0], way[0], way[2]};
		return new double[] {way[0], way[2], way[1] * normal[2]};
	}

	private static double noise(int a, int b, int c) {
		int h = a * 374761393 + b * 668265263 + c * 1274126177;
		h = (h ^ h >>> 13) * 1274126177;
		return ((h ^ h >>> 16) & 1023) / 1023.0;
	}

	private static double[] unit(double x, double y, double z) {
		double long_ = Math.sqrt(x * x + y * y + z * z);
		return new double[] {x / long_, y / long_, z / long_};
	}

	/** The maps that can be chosen, by name. */
	private static final class ArenaNames {
		static final String[] ALL = {"COLOSSEUM", "FROZEN_LAKE", "SKY_ISLANDS", "LAVA_BRIDGES", "JUNGLE", "MAZE", "CANYON", "TOWN", "MUSHROOMS", "VOLCANO", "CHERRY_GROVE", "DESERT", "HARBOR", "CASTLE", "SWAMP", "CRYSTAL_CAVERN", "SUNKEN_CITY", "ROOFTOPS", "MOON", "GIANTS_ROOM",
			"BED_BLOSSOM", "BED_OASIS", "BED_FROST", "BED_RUINS", "BED_EMBER", "BED_ENDLESS", "BED_CANDY"};
	}
}
