package dev.matchpoint;

/** What the maps are drawn with: directions, and the things that turn up on more than one of them. */
abstract class Drawn {
	final Sketch s;
	/** How far from the middle the edge is. */
	final int r;

	Drawn(Sketch s) {
		this.s = s;
		this.r = s.radius;
	}

	// Directions

	/** The side of a block that points this way. */
	static String facing(double dx, double dz) {
		return Math.abs(dx) > Math.abs(dz) ? dx > 0 ? "east" : "west" : dz > 0 ? "south" : "north";
	}

	static String opposite(String facing) {
		return switch (facing) {
			case "north" -> "south";
			case "south" -> "north";
			case "east" -> "west";
			default -> "east";
		};
	}

	static String stairs(String block, String facing) {
		return block + "_stairs[facing=" + facing + "]";
	}

	static String under(String block, String facing) {
		return block + "_stairs[facing=" + facing + ",half=top]";
	}

	static double angle(int x, int z) {
		return Math.atan2(z, x);
	}

	/** How far this is along a circle from the nearest of so many evenly spaced spots, in blocks. */
	static double beside(int x, int z, int spots, double turn) {
		double a = (angle(x, z) + Math.TAU - turn) / Math.TAU * spots;
		double off = Math.abs(a - Math.round(a));
		return off / spots * Math.TAU * Math.hypot(x, z);
	}

	// Shared pieces

	/** A column with a foot and a head. Short ones are broken off. */
	void column(int x, int y, int z, int height) {
		boolean whole = height >= 5;
		for (int[] side : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
			s.set(x + side[0], y, z + side[1], stairs("smooth_quartz", facing(-side[0], -side[1])));
			if (whole) s.set(x + side[0], y + height, z + side[1], under("smooth_quartz", facing(-side[0], -side[1])));
		}
		s.column(x, y, y + height - 1, z, "quartz_pillar");
		if (whole) s.set(x, y + height, z, "chiseled_quartz_block");
		else {
			s.set(x, y + height, z, "quartz_slab");
			s.set(x + s.pick(1, -1), y, z + s.pick(1, -1), "quartz_slab");
			s.set(x + 2, y, z + s.pick(1, 0, -1), "quartz_pillar[axis=x]");
		}
	}

	void brazier(int x, int y, int z, String foot, String post) {
		s.set(x, y, z, foot);
		s.set(x, y + 1, z, post);
		s.set(x, y + 2, z, "campfire");
		s.light(x, y + 3, z, 14);
	}

	interface Rock {
		String at(int height, int y, double noise);
	}

	/** Steep slopes behind the edge, higher the further back. */
	void mountains(Rock rock, double high, double scale) {
		s.ring(r, r + 13, (x, z, d) -> {
			double peak = Math.pow(Sketch.clamp((s.rough(x, z, scale * 1.8, 50) + 0.9) / 1.6, 0, 1.2), 1.4);
			int h = (int) Math.round(3 + Sketch.smooth(d, r - 1, r + 10) * high * peak + (d - r) * 0.35 + s.noise(x, z, 3, 51));
			for (int y = s.bottom; y < h; y++) if (y >= h - 4 || d < r + 2 || d > r + 12) s.add(x, y, z, rock.at(h, y, s.noise(x + y, z - y, 4, 52)));
		});
	}

	interface Where {
		boolean is(int x, int z, double distance);
	}

	interface Block {
		String at(int x, int y, int z);
	}

	/** Water or lava with its top level with the ground at this height. */
	void fill(double size, Where where, int level, int deep, String fluid, Block bed) {
		s.disc(size, (x, z, d) -> {
			if (!where.is(x, z, d)) return;
			s.open(x, z, level - deep);
			for (int y = 1; y <= deep; y++) s.set(x, level - y, z, fluid);
			s.set(x, level - deep - 1, z, bed.at(x, level - deep - 1, z));
			for (int y = level - deep - 2; y >= s.bottom; y--) if (s.empty(x, y, z)) s.set(x, y, z, bed.at(x, y, z));
			s.floor(x, z, level);
		});
	}

	/** How far a spot is from a line between two others. */
	static double fromLine(double x, double z, double x0, double z0, double x1, double z1) {
		double dx = x1 - x0, dz = z1 - z0, length = dx * dx + dz * dz;
		double t = length == 0 ? 0 : Sketch.clamp(((x - x0) * dx + (z - z0) * dz) / length, 0, 1);
		return Math.hypot(x - x0 - dx * t, z - z0 - dz * t);
	}

	/** New ground along a line, as wide as this on both sides. */
	void path(double x0, double z0, double x1, double z1, double half, Block top) {
		for (int x = (int) Math.floor(Math.min(x0, x1) - half - 1); x <= Math.max(x0, x1) + half + 1; x++) for (int z = (int) Math.floor(Math.min(z0, z1) - half - 1); z <= Math.max(z0, z1) + half + 1; z++) {
			if (fromLine(x, z, x0, z0, x1, z1) > half + s.noise(x, z, 3, 70) * 0.5) continue;
			int y = s.floor(x, z);
			if (s.solid(x, y - 1, z)) s.set(x, y - 1, z, top.at(x, y - 1, z));
		}
	}

	/** Planks that hang between two spots, half a block at a time, so nobody has to jump. */
	void hangingBridge(double x0, double y0, double z0, double x1, double y1, double z1, int half, double sag, String wood, boolean rails) {
		double length = Math.hypot(x1 - x0, z1 - z0);
		if (length < 1) return;
		double dx = (x1 - x0) / length, dz = (z1 - z0) / length;
		java.util.Set<Long> done = new java.util.HashSet<>();
		for (int pass = 0; pass < 2; pass++) for (double along = 0; along <= length; along += 0.4) {
			double t = along / length;
			int halves = (int) Math.round((y0 + (y1 - y0) * t - sag * 4 * t * (1 - t)) * 2);
			int y = Math.floorDiv(halves - 1, 2);
			String slab = wood + "_slab[type=" + (Math.floorMod(halves, 2) == 0 ? "top" : "bottom") + "]";
			if (pass == 0) for (double side = -half; side <= half; side += 0.5) {
				int x = (int) Math.round(x0 + dx * along - dz * side), z = (int) Math.round(z0 + dz * along + dx * side);
				if (!done.add((long) x << 32 | z & 0xFFFFFFFFL)) continue;
				if (s.solid(x, y, z) || s.solid(x, y + 1, z)) continue;
				s.set(x, y, z, slab);
				s.clear(x, y + 1, z);
				s.clear(x, y + 2, z);
			} else if (rails) for (int side : new int[] {-half - 1, half + 1}) {
				int x = (int) Math.round(x0 + dx * along - dz * side), z = (int) Math.round(z0 + dz * along + dx * side);
				if (done.contains((long) x << 32 | z & 0xFFFFFFFFL) || !s.empty(x, y, z)) continue;
				s.set(x, y, z, wood + "_fence");
				if (s.empty(x, y + 1, z)) s.set(x, y + 1, z, wood + "_fence");
			}
		}
	}

	/** Small plants, thicker in some places than in others. */
	void meadow(double chance, double from, double to, String... plants) {
		s.sprinkle(1, from, to, (x, y, z) -> {
			if (s.random.nextDouble() > chance * (1 + 1.4 * s.noise(x, z, 6, 33))) return;
			String ground = Sketch.name(s.get(x, y - 1, z));
			if (!(ground.equals("grass_block") || ground.equals("moss_block") || ground.equals("podzol") || ground.endsWith("dirt") || ground.equals("mud"))) return;
			String plant = plants[s.random.nextInt(plants.length)];
			if (plant.equals("tall_grass") || plant.equals("large_fern") || plant.equals("lilac") || plant.equals("peony") || plant.equals("rose_bush") || plant.equals("sunflower")) s.tall(x, y, z, plant);
			else s.set(x, y, z, plant);
		});
	}

	/** Whatever hangs under leaves and ledges. */
	void hang(double chance, double size, int from, String kind, int longest) {
		s.disc(size, (x, z, d) -> {
			if (s.random.nextDouble() >= chance) return;
			for (int y = Sketch.CEILING - 2; y > from; y--) {
				if (s.empty(x, y + 1, z) || !s.empty(x, y, z)) continue;
				int far = 1 + s.random.nextInt(longest);
				for (int down = 0; down < far && s.empty(x, y - down, z) && y - down > s.floor(x, z) + 1; down++) s.set(x, y - down, z, kind);
				return;
			}
		});
	}

	/** Vines on whatever side of a tree or a wall is still bare. */
	void vines(double chance, double size, int longest) {
		int[][] sides = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
		String[] names = {"north", "east", "south", "west"};
		s.disc(size, (x, z, d) -> {
			for (int y = Sketch.CEILING - 2; y > s.floor(x, z); y--) {
				if (!s.empty(x, y, z) || s.random.nextDouble() >= chance) continue;
				for (int i = 0; i < 4; i++) {
					String wall = s.get(x + sides[i][0], y, z + sides[i][1]);
					if (wall == null || !(Sketch.full(wall) || wall.contains("_leaves"))) continue;
					int far = 1 + s.random.nextInt(longest);
					for (int down = 0; down < far && s.empty(x, y - down, z) && y - down >= s.floor(x, z); down++) s.set(x, y - down, z, "vine[" + names[i] + "=true]");
					break;
				}
			}
		});
	}

	/** A few crates, barrels and sacks on top of each other. */
	void crates(int x, int y, int z) {
		String[] kinds = {"barrel", "barrel[facing=up]", "spruce_planks", "hay_block", "barrel[facing=east]", "composter"};
		s.set(x, y, z, s.pick(kinds));
		s.set(x + 1, y, z, s.pick(kinds));
		if (s.random.nextInt(3) > 0) s.set(x, y, z + 1, s.pick(kinds));
		if (s.random.nextInt(3) > 0) s.set(x, y + 1, z, s.pick("barrel[facing=up]", "spruce_slab", "white_wool"));
	}

	/** A giant tree that needs four blocks of trunk, with roots to climb over. */
	void giantTree(int x, int y, int z, String kind, int height, double crown) {
		String log = kind + "_log", leaves = kind + "_leaves[persistent=true]";
		s.blob(x + 0.5, y + height, z + 0.5, crown, crown * 0.5, crown, 0.4, (a, b, c) -> leaves, false);
		for (int i = 0; i < 5; i++) {
			double a = Math.TAU * (i + s.random.nextDouble() * 0.5) / 5, far = crown * 0.8, up = y + height - 3 + s.random.nextInt(4);
			double bx = x + 0.5 + Math.cos(a) * far, bz = z + 0.5 + Math.sin(a) * far;
			s.blob(bx, up, bz, crown * 0.5, crown * 0.28, crown * 0.5, 0.4, (p, q, t) -> leaves, false);
			s.line(x + 0.5, up - 3, z + 0.5, bx, up, bz, 0.5, kind + "_wood");
		}
		for (int a = 0; a < 2; a++) for (int c = 0; c < 2; c++) s.column(x + a, y - 2, y + height, z + c, log);
		for (int i = 0; i < 6; i++) {
			double a = Math.TAU * (i + s.random.nextDouble() * 0.6) / 6, far = 2.2 + s.random.nextDouble() * 1.4;
			double ex = x + 0.5 + Math.cos(a) * far, ez = z + 0.5 + Math.sin(a) * far;
			s.line(x + 0.5, y + 2 + s.random.nextInt(2), z + 0.5, ex, s.floor((int) ex, (int) ez) - 0.6, ez, 0.5, kind + "_wood");
		}
	}

	/** A piece of the map that can be turned: a house, a ship, a tower. Its own north ends up at one of the four sides. */
	final class Place {
		final int x, y, z, turn;

		/** @param turn quarter turns to the right */
		Place(int x, int y, int z, int turn) {
			this.x = x;
			this.y = y;
			this.z = z;
			this.turn = Math.floorMod(turn, 4);
		}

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

		void set(int px, int py, int pz, String block) {
			s.set(atX(px, pz), y + py, atZ(px, pz), turned(block));
		}

		void add(int px, int py, int pz, String block) {
			s.add(atX(px, pz), y + py, atZ(px, pz), turned(block));
		}

		void clear(int px, int py, int pz) {
			s.clear(atX(px, pz), y + py, atZ(px, pz));
		}

		boolean empty(int px, int py, int pz) {
			return s.empty(atX(px, pz), y + py, atZ(px, pz));
		}

		String get(int px, int py, int pz) {
			return s.get(atX(px, pz), y + py, atZ(px, pz));
		}

		void column(int px, int from, int to, int pz, String block) {
			for (int py = from; py <= to; py++) set(px, py, pz, block);
		}

		void box(int x0, int y0, int z0, int x1, int y1, int z1, Block paint) {
			for (int px = x0; px <= x1; px++) for (int pz = z0; pz <= z1; pz++) for (int py = y0; py <= y1; py++) {
				String block = paint.at(px, py, pz);
				if (block != null) set(px, py, pz, block);
			}
		}

		void box(int x0, int y0, int z0, int x1, int y1, int z1, String block) {
			box(x0, y0, z0, x1, y1, z1, (a, b, c) -> block);
		}

		void open(int x0, int y0, int z0, int x1, int y1, int z1) {
			for (int px = x0; px <= x1; px++) for (int pz = z0; pz <= z1; pz++) for (int py = y0; py <= y1; py++) clear(px, py, pz);
		}

		void floor(int x0, int z0, int x1, int z1, int py) {
			for (int px = x0; px <= x1; px++) for (int pz = z0; pz <= z1; pz++) s.floor(atX(px, pz), atZ(px, pz), y + py);
		}

		private String turned(String block) {
			if (turn == 0 || block.indexOf('[') < 0) return block;
			String facing = Sketch.value(block, "facing", ""), axis = Sketch.value(block, "axis", "");
			String[] sides = {"north", "east", "south", "west"};
			for (int i = 0; i < 4; i++) if (sides[i].equals(facing)) block = block.replace("facing=" + facing, "facing=" + sides[(i + turn) % 4]);
			if (turn % 2 == 1 && !axis.equals("y") && !axis.isEmpty()) block = block.replace("axis=" + axis, "axis=" + (axis.equals("x") ? "z" : "x"));
			for (int i = 0; i < 4; i++) if (block.contains("[" + sides[i] + "=true")) return block.replace("[" + sides[i] + "=true", "[" + sides[(i + turn) % 4] + "=true");
			return block;
		}
	}

	/** The turn that makes a thing's south side look at the middle of the map. */
	static int lookIn(int x, int z) {
		return switch (facing(-x, -z)) {
			case "south" -> 0;
			case "west" -> 1;
			case "north" -> 2;
			default -> 3;
		};
	}

	/** A roof with two slopes over a box, its ridge from north to south. */
	void gable(Place p, int x0, int z0, int x1, int z1, int y, String tiles, String wall) {
		int half = (x1 - x0) / 2;
		for (int row = 0; row <= half + 1; row++) for (int z = z0 - 1; z <= z1 + 1; z++) {
			int left = x0 - 1 + row, right = x1 + 1 - row;
			if (left > right) continue;
			if (left == right) p.set(left, y + row, z, tiles + "_slab");
			else {
				p.set(left, y + row, z, stairs(tiles, "east"));
				p.set(right, y + row, z, stairs(tiles, "west"));
			}
			if (z == z0 || z == z1) for (int x = left + 1; x < right; x++) p.set(x, y + row, z, wall);
		}
	}

	/** A table, a bed, a chest: whatever makes a room look lived in. */
	void furnish(Place p, int x0, int z0, int x1, int z1, int y) {
		String[][] things = {{"barrel[facing=up]"}, {"crafting_table"}, {"bookshelf", "bookshelf"}, {"chest[facing=south]"}, {"furnace[facing=south]"}, {"cartography_table"}, {"loom[facing=south]"}, {"flower_pot"}, {"smithing_table"}, {"lectern[facing=south]"}, {"composter"}};
		int[][] corners = {{x0, z0}, {x1, z0}, {x0, z1}, {x1, z1}};
		for (int[] c : corners) {
			if (s.random.nextInt(4) == 0 || !p.empty(c[0], y, c[1])) continue;
			String[] stack = things[s.random.nextInt(things.length)];
			for (int i = 0; i < stack.length; i++) p.set(c[0], y + i, c[1], stack[i]);
		}
	}
}
